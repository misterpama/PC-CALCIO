#!/usr/bin/env python3
"""Render the V1 Hub proof independently from the local DOS reference capture."""

from __future__ import annotations

import argparse
import html
import math
import os
from functools import lru_cache
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw, ImageOps

from manager_preview_league import league_faces
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, measure_font
from reconstruct_manager_visuals import ASSETS, VIEWPORT, read_json, require, write_json

STATE = {"manager": "REF", "home": "Juventus", "away": "Bari", "day": 2, "turn": 1}
PANEL_GROUPS = (
    ((270, 72, 345, 146), "ALLENATORE", (368, 80, 157, 12), (305, 404, 510)),
    ((20, 254, 270, 146), "CALCIOMERCATO", (61, 262, 197, 12), (55, 183)),
    ((343, 254, 272, 146), "FINANZE", (425, 262, 99, 12), (377, 505)),
)
FOOTER = (
    ((40, 435, 118, 28), "Menu principale", "menu", 92),
    ((184, 435, 95, 28), "Memorizza", "save", 63),
    ((352, 435, 81, 28), "Notizie", "news", 49),
    ((528, 435, 75, 28), "Gioca", "play", 40),
)
ART = {
    "classifica": (0, (0.50, 0.60), "Angled paper standings table"),
    "risultati": (1, (0.50, 0.24), "Stadium electronic scoreboard"),
    "formazione": (2, (0.50, 0.58), "Team group portrait on the pitch"),
    "tattiche": (None, None, "Marked pitch with player starting positions and directed runs"),
    "avversari": (None, None, "Contrasting halves; the blue arrow points into the opponent's half"),
    "comprare": (3, (0.50, 0.40), "Portrait and safe, red left arrow"),
    "vendere": (3, (0.50, 0.40), "Safe and portrait, yellow right arrow"),
    "cassa": (4, (0.50, 0.50), "Metal safe over a banknote pattern"),
    "decisioni": (5, (0.50, 0.88), "Three people meeting around an office table"),
}
WHITE, BLACK, FRAME, SHADOW = "#ffffff", "#000000", "#a2a2a2", "#717171"
PAPER, BLUE, DEEP_BLUE = "#cfcfcf", "#10698e", "#004975"
GREEN, DARK_GREEN, LIME, YELLOW = "#86aa1c", "#186914", "#a2d324", "#ffe320"
SCOREBOARD_CROP = (125, 55, 460, 248)


def rect(draw, bounds, fill, outline=None):
    x, y, w, h = bounds
    draw.rectangle((x, y, x + w - 1, y + h - 1), fill=fill, outline=outline)


def stipple(draw, bounds, first, second, period=2):
    rect(draw, bounds, first)
    x, y, w, h = bounds
    draw.point([(x + i, y + j) for j in range(h) for i in range((j % 2), w, period)],
               fill=second)


def paint_ball(image, x, y, diameter):
    sprite = match_ball(diameter)
    image.paste(sprite, (x - diameter // 2, y - diameter // 2), sprite)


def field_mark(image, x, y):
    scale = 4
    sprite = Image.new("RGBA", (43 * scale, 51 * scale))
    draw = ImageDraw.Draw(sprite)

    def project(u, v):
        return (scale * (20.5 + 0.16 * u + 0.33 * v),
                scale * (24.5 - 0.36 * u + 0.14 * v))

    lines = list(pitch_markings())
    corners = [project(*point) for point in lines[0][:-1]]
    draw.polygon([(px + 1.4 * scale, py + 1.8 * scale) for px, py in corners], fill=SHADOW)
    draw.polygon(corners, fill=LIME)
    for line in lines:
        draw.line([project(*point) for point in line], fill=WHITE, width=3)
    center_x, center_y = project(0, 0)
    draw.ellipse((center_x - 2, center_y - 2, center_x + 2, center_y + 2), fill=WHITE)
    sprite = sprite.resize((43, 51), Image.Resampling.LANCZOS)
    image.paste(sprite, (x, y), sprite)


def header(image, scene, state=STATE, *, day_face=None, club_tone=BLUE):
    day_face = day_face or ("matchday" if "matchday" in scene.faces else None)
    draw = ImageDraw.Draw(image)
    rect(draw, (1, 10, 637, 32), GREEN, BLACK)
    draw.line((2, 11, 637, 11), fill=PAPER)
    draw.line((2, 41, 637, 41), fill=WHITE)
    stipple(draw, (53, 20, 101, 15), GREEN, DARK_GREEN, period=4)
    field_mark(image, 18, 5)
    paint_ball(image, 114, 12, 15)
    scene.text("Campionato", (57, 14, 67, 10), face="label", shadow=DARK_GREEN)
    scene.text("Manager", (63, 27, 50, 10), face="label", shadow=DARK_GREEN)
    for x, key in ((168, "home"), (315, "away")):
        stipple(draw, (x, 17, 137, 19), GREEN, club_tone)
        draw.line((x, 17, x + 136, 17), fill=LIME)
        draw.line((x, 36, x + 136, 36), fill=LIME)
        scene.text(state[key], (x + 8, 22, 121, 9), face="label", align="center", shadow=BLACK)
    rect(draw, (463, 17, 120, 19), DARK_GREEN, BLACK)
    scene.text("GIORNATA", (466, 20, 114, 12), face="heading", align="center")
    stipple(draw, (589, 17, 39, 19), DEEP_BLUE, DARK_GREEN)
    day_ink = (590, 20, 37, 12) if day_face else (602, 20, 13, 12)
    scene.text(str(state["day"]), day_ink, color=YELLOW, face=day_face or "ariblk.ttf", align="center")


@lru_cache(maxsize=1)
def club_ids():
    league = read_json(ASSETS / "seasons" / "1994-95.json")
    return {team["name"].casefold(): team["id"] for team in league["teams"] if team["id"] < 18}


@lru_cache(maxsize=32)
def crest_image(index, width, height):
    with Image.open(ASSETS / "crests" / f"team-{index:02}.png") as crest:
        return ImageOps.contain(crest.convert("RGBA"), (width, height), Image.Resampling.LANCZOS)


def paint_crest(scene, club, bounds):
    x, y, width, height = bounds
    art = crest_image(club_ids()[club.casefold()], width, height)
    scene.image(art, x + (width - art.width) // 2, y + (height - art.height) // 2)


def turn_card(image, scene, origin=(21, 75), state=STATE, *, center_manager=False, turn_face=None):
    turn_face = turn_face or ("turn" if "turn" in scene.faces else None)
    draw = ImageDraw.Draw(image)
    x, y = origin
    rect(draw, (x + 3, y + 3, 198, 66), SHADOW)
    rect(draw, (x, y, 199, 67), BLACK)
    rect(draw, (x + 1, y + 22, 149, 21), PAPER)
    rect(draw, (x + 1, y + 22, 23, 21), "#ef2000")
    rect(draw, (x + 1, y + 44, 149, 22), SHADOW)
    rect(draw, (x + 150, y + 1, 48, 64), WHITE)
    scene.text("Turno di:", (x + 37, y + 4, 67, 14), face="label")
    turn_ink = (x + 1, y + 28, 23, 9) if turn_face else (x + 8, y + 28, 9, 11)
    scene.text(str(state["turn"]), turn_ink, face=turn_face or "ariblk.ttf", align="center")
    manager_ink = (x + 25, y + 28, 124, 9) if center_manager else (x + 30, y + 26, 23, 10)
    scene.text(state["manager"], manager_ink, color=BLACK, face="heavy",
               align="center" if center_manager else "left")
    scene.text(state["home"], (x + 1, y + 50, 149, 10), face="label", color=PAPER, align="center")
    paint_crest(scene, state["home"], (x + 150, y + 1, 48, 64))


def panel(image, scene, bounds, title, title_bounds, columns):
    x, y, w, h = bounds
    draw = ImageDraw.Draw(image)
    rect(draw, (x + 3, y + 3, w, h), SHADOW)
    rect(draw, bounds, BLUE, BLACK)
    rect(draw, (x + 1, y + 1, w - 2, h - 2), BLUE, WHITE)
    for left in columns:
        rect(draw, (left, y + 28, 66, 34), DEEP_BLUE)
        for line in range(y + 117, y + h - 3, 2):
            rect(draw, (left, line, 66, 1), DEEP_BLUE)
    stipple(draw, (x + 2, y + 2, w - 4, 25), DEEP_BLUE, "#0000ff")
    draw.line((x + 2, y + 27, x + w - 3, y + 27), fill=BLACK)
    paint_ball(image, x + 8, y + 14, 15)
    scene.text(title, title_bounds, face="heading", shadow=BLACK, align="center")


def pitch_arc(cx, cy, radius, start=0, stop=math.tau):
    angles = (start + (stop - start) * i / 40 for i in range(41))
    return [(cx + radius * math.cos(angle), cy + radius * math.sin(angle)) for angle in angles]


def pitch_markings():
    # Field coordinates in metres, with the origin on the centre spot.
    yield [(-52.5, -34), (52.5, -34), (52.5, 34), (-52.5, 34), (-52.5, -34)]
    yield [(0, -34), (0, 34)]
    yield pitch_arc(0, 0, 9.15)
    span = math.acos(5.5 / 9.15)
    for sign in (-1, 1):
        def side(points):
            return [(sign * x, y) for x, y in points]

        for depth, half_width in ((16.5, 20.16), (5.5, 9.16)):
            yield side([(52.5, -half_width), (52.5 - depth, -half_width),
                        (52.5 - depth, half_width), (52.5, half_width)])
        yield side(pitch_arc(41.5, 0, 9.15, math.pi - span, math.pi + span))


def pitch_art(size, opponents, *, density=1):
    scale = 4
    w, h = (dimension * scale for dimension in size)
    canvas = Image.new("RGB", (w, h), GREEN)
    draw = ImageDraw.Draw(canvas)

    def project(x, y):
        return (w * (0.46 + x * 0.0094 + y * 0.0040),
                h * (0.51 - x * 0.0030 + y * 0.0150))

    def path(points, color, width=1):
        draw.line([project(*p) for p in points], fill=color, width=round(width * scale))

    def marker(position, fill, radius=2.15):
        x, y = project(*position)
        radius *= scale
        draw.ellipse((x - radius, y - radius, x + radius, y + radius),
                     fill=fill, outline="#a56914", width=2)
        draw.point((x - scale / 3, y - scale / 2), fill="#fff5a2")

    def arrow(points, color, shaft=1.1, head=3.1):
        points = [project(*p) for p in points]
        tip = points[-1]
        dx, dy = tip[0] - points[-2][0], tip[1] - points[-2][1]
        length = math.hypot(dx, dy)
        dx, dy = dx / length, dy / length
        base = (tip[0] - dx * head * scale, tip[1] - dy * head * scale)
        half = head * 0.60 * scale
        draw.line(points[:-1] + [base], fill=color, width=round(shaft * scale), joint="curve")
        draw.polygon((tip, (base[0] - dy * half, base[1] + dx * half),
                      (base[0] + dy * half, base[1] - dx * half)), fill=color)

    if opponents:
        draw.polygon([project(x, y) for x, y in ((0, -90), (135, -90), (135, 90), (0, 90))],
                     fill="#8a8985")
    for start in range(-48, 50, 16):
        end = min(start + 8, 52.5)
        fill = "#90908b" if opponents and start >= 0 else "#8bae21"
        draw.polygon([project(x, y) for x, y in ((start, -34), (end, -34), (end, 34), (start, 34))],
                     fill=fill)
    for marking in pitch_markings():
        path(marking, "#f3f4d0", 0.82)
    for spot in ((0, 0), (-41.5, 0), (41.5, 0)):
        x, y = project(*spot)
        draw.ellipse((x - 1.6, y - 1.6, x + 1.6, y + 1.6), fill="#f3f4d0")

    if opponents:
        arrow(((8, -17), (-4, -19), (-19, -20)), "#ffe125", shaft=3.2, head=6)
        arrow(((-8, 24), (9, 23), (25, 16)), "#2424d7", shaft=3.4, head=6)
    else:
        runs = (
            ((-28, 6), (-21, -1), (-19, -13), (-13, -25)),
            ((10, -14), (18, -18), (30, -15), (43, -6)),
            ((8, 24), (19, 20), (28, 11), (33, 1)),
        )
        for run in runs:
            arrow(run, "#da5219")
        for position in [run[0] for run in runs] + [(-32, -20), (-11, 16), (27, -22)]:
            marker(position, "#ffda37")
    return canvas.resize(tuple(dimension * density for dimension in size), Image.Resampling.LANCZOS)


@lru_cache(maxsize=2)
def match_ball(diameter):
    scale = 5
    dim = diameter * scale
    radius = (dim - scale) / 2
    center = (dim - 1) / 2
    phi = (1 + math.sqrt(5)) / 2
    vertices = [(0, a, b * phi) for a in (-1, 1) for b in (-1, 1)]
    vertices += [(z, x, y) for x, y, z in vertices] + [(y, z, x) for x, y, z in vertices]

    def unit(v):
        length = math.hypot(*v)
        return tuple(component / length for component in v)

    def rotate(v):
        x, y, z = v
        x, z = x * math.cos(0.35) + z * math.sin(0.35), z * math.cos(0.35) - x * math.sin(0.35)
        return x, y * math.cos(0.24) - z * math.sin(0.24), z * math.cos(0.24) + y * math.sin(0.24)

    panels = Image.new("L", (dim, dim))
    draw = ImageDraw.Draw(panels)

    def projected(points):
        return [(center + radius * x, center - radius * y) for x, y, z in points]

    def corner(a, b):
        return rotate(unit(tuple(2 * x + y for x, y in zip(a, b))))

    pentagons = []
    for a in vertices:
        neighbors = [b for b in vertices if math.isclose(math.dist(a, b), 2)]
        for b in neighbors:
            edge = (corner(a, b), corner(b, a))
            if a < b and min(point[2] for point in edge) > 0:
                draw.line(projected(edge), fill=76, width=2)
        if rotate(a)[2] > 0:
            face = [p for b in neighbors if (p := corner(a, b))[2] > 0]
            if len(face) >= 3:
                mx, my = (sum(p[i] for p in face) / len(face) for i in (0, 1))
                pentagons.append(sorted(face, key=lambda p: math.atan2(p[1] - my, p[0] - mx)))
    for face in pentagons:
        draw.polygon(projected(face), fill=224)

    image = Image.new("RGBA", (dim, dim))
    pixels, seams = image.load(), panels.load()
    for iy in range(dim):
        y = (center - iy) / radius
        for ix in range(dim):
            x = (ix - center) / radius
            z_squared = 1 - x * x - y * y
            if z_squared < 0:
                continue
            z = math.sqrt(z_squared)
            light = max(0, -0.46 * x + 0.51 * y + 0.72 * z)
            value = round((147 + 105 * light) * (1 - 0.82 * seams[ix, iy] / 224))
            pixels[ix, iy] = (value, value, max(0, value - 5), 255)
    return image.resize((diameter, diameter), Image.Resampling.LANCZOS)


def atlas_cell(atlas, role):
    index = ART[role][0]
    column, row = index % 3, index // 3
    x, y = (0, 591, 1183, 1774), (0, 443, 887)
    cell = atlas.crop((x[column], y[row], x[column + 1], y[row + 1]))
    if role == "risultati":
        cell = cell.crop(SCOREBOARD_CROP)
    return cell


def transfer_arrow(image, role, size, *, density=1):
    draw = ImageDraw.Draw(image)
    cx, cy = size[0] // 2, size[1] // 2
    sign = -1 if role == "comprare" else 1
    points = ((7 * sign, 0), (0, -5), (0, -2), (-6 * sign, -2),
              (-6 * sign, 2), (0, 2), (0, 5))
    draw.polygon([((cx + u) * density, (cy + v) * density) for u, v in points],
                 fill="#ef2000" if sign == -1 else YELLOW, outline=BLACK, width=density)


def tile_art(atlas, role, size):
    index, center, _ = ART[role]
    if index is None:
        return pitch_art(size, role == "avversari")
    cell = atlas_cell(atlas, role)
    if role == "vendere":
        cell = ImageOps.mirror(cell)
    art = ImageOps.fit(cell, size, method=Image.Resampling.LANCZOS, centering=center)
    art = art.quantize(colors=28 if role in {"comprare", "vendere"} else 56).convert("RGB")
    if role in {"comprare", "vendere"}:
        transfer_arrow(art, role, size)
    return art


def tile_art_rect(role, bounds):
    x, y, width, _ = bounds
    margin, label_y = (2, 48) if role in ("classifica", "risultati") else (3, 42)
    return x + margin, y + margin, width - 2 * margin, label_y - margin


def paint_tile(image, scene, role, bounds, art):
    x, y, w, h = bounds
    art_x, art_y, art_w, art_h = tile_art_rect(role, bounds)
    label_y = art_y + art_h
    logical_size = art_w, art_h
    require(art.size in (logical_size, (2 * art_w, 2 * art_h)), f"Invalid {role} tile dimensions")
    draw = ImageDraw.Draw(image)
    rect(draw, (x + 2, y + 2, w, h), SHADOW)
    rect(draw, bounds, PAPER, BLACK)
    rect(draw, (x + 1, y + 1, w - 2, h - 2), PAPER, SHADOW)
    if art.size == logical_size:
        image.paste(art, (art_x, art_y))
    else:
        scene.image(art, art_x, art_y, logical_size=logical_size)
    rect(draw, (art_x, label_y + 1, art_w, y + h - label_y - 4),
         BLUE if role in ("classifica", "risultati") else "#6996be", DEEP_BLUE)
    draw.line((art_x + 1, label_y + 2, art_x + art_w - 2, label_y + 2), fill="#aebed3")
    scene.text(role.upper(), (art_x + 4, label_y + 5, art_w - 8, 9),
               face="tile", shadow=DEEP_BLUE, align="center")


def footer(image, scene, *, handoff=False):
    draw = ImageDraw.Draw(image)
    for (x, y, w, h), title, symbol, tw in FOOTER:
        rect(draw, (x + 2, y + 2, w, h), SHADOW)
        rect(draw, (x, y, w, h), PAPER, BLACK)
        draw.line((x + 1, y + h - 2, x + 1, y + 1, x + w - 2, y + 1), fill=WHITE)
        draw.line((x + 2, y + h - 2, x + w - 2, y + h - 2, x + w - 2, y + 2), fill=SHADOW)
        draw.polygon(((x + 5, y + 3), (x + 28, y + 3), (x + 19, y + 24), (x + 4, y + 24)),
                     fill=GREEN)
        if symbol == "play":
            if handoff:
                title, tw = "Avversario", 45
                draw.ellipse((x + 8, y + 5, x + 14, y + 11), fill=YELLOW, outline=BLACK)
                draw.ellipse((x + 16, y + 5, x + 22, y + 11), fill="#f3a255", outline=BLACK)
                draw.polygon(((x + 8, y + 12), (x + 14, y + 12), (x + 16, y + 19), (x + 6, y + 19)),
                             fill="#ef2000", outline=BLACK)
                draw.polygon(((x + 16, y + 12), (x + 22, y + 12), (x + 24, y + 19), (x + 14, y + 19)),
                             fill=BLUE, outline=BLACK)
                paint_ball(image, x + 15, y + 19, 8)
            else:
                paint_ball(image, x + 16, y + 12, 19)
        elif symbol == "save":
            rect(draw, (x + 7, y + 5, 14, 16), "#255ccc", DEEP_BLUE)
            rect(draw, (x + 9, y + 5, 8, 6), "#aebed3")
            rect(draw, (x + 10, y + 15, 9, 6), WHITE)
        else:
            rect(draw, (x + 6, y + 5, 16, 16), PAPER, WHITE)
            color = "#c6a314" if symbol == "menu" else SHADOW
            for line in range(y + 8, y + 19, 3):
                draw.line((x + 8, line, x + 18, line), fill=color)
        start = x + w - tw - 4
        scene.text(title, (start, y + 9, tw, 10), color=BLACK, face="label",
                   align="right", hotkey=(0, "#ef2000"))


def hub_scene(faces, bounds, load_art, state=STATE, *, day_face=None, turn_face=None):
    image = Image.new("RGB", VIEWPORT, FRAME)
    scene = Scene(faces)
    rect(ImageDraw.Draw(image), (0, 0, 640, 480), FRAME, BLACK)
    header(image, scene, state, day_face=day_face)
    turn_card(image, scene, state=state | {"home": state.get("club", state["home"])}, turn_face=turn_face)
    for group in PANEL_GROUPS:
        panel(image, scene, *group)
    for ident, placement in bounds.items():
        role = ident.rsplit(".", 1)[-1]
        art_box = tile_art_rect(role, placement)
        paint_tile(image, scene, role, placement, load_art(ident, role, art_box))
    footer(image, scene, handoff=state.get("handoff", False))
    return image, scene


def render(atlas, out, faces, draw_tile=tile_art):
    require(atlas.size == (1774, 887), "Unexpected contact-sheet grid")
    bounds = read_json(ASSETS / "visual" / "layout" / "hub.json")["rectangles"]
    require({ident.rsplit(".", 1)[-1] for ident in bounds} == ART.keys(), "Hub tile data changed")
    original = {r["id"]: r for r in read_json(ASSETS / "visual" / "manifest.json")["resources"]}
    resources = []

    def write_art(ident, role, art_box):
        art = draw_tile(atlas, role, art_box[2:])
        art_path = out / "tiles" / f"{role}.png"
        art_path.parent.mkdir(exist_ok=True)
        art.save(art_path, optimize=True)
        source = original[ident]
        resources.append({"id": ident, "frame": bounds[ident], "artRect": list(art_box),
                          "art": f"tiles/{role}.png", "subject": ART[role][2],
                          "originalFile": source["originalFile"], "internalId": source["internalId"],
                          "originalDimensions": source["originalDimensions"],
                          "illustrationDimensions": list(art.size), "status": "candidate",
                          "provenance": "independent generated illustration" if ART[role][0] is not None
                          else "independent geometric pitch illustration"})
        return art

    image, scene = hub_scene(faces, bounds, write_art)
    scene.save(out / "hub-preview.svg", image, (0, 0, *VIEWPORT), "Reconstructed Hub")
    write_json(out / "preview-manifest.json", {
        "viewport": VIEWPORT, "state": STATE, "ui": "V1 offline comparison only",
        "headingFont": measure_font(faces["heading"]).getname()[0],
        "textRendering": "Live SVG text over independent artwork.",
        "resources": resources,
    })


def comparison(reference, out):
    require(reference.is_file(), f"Reference capture not found: {reference}")
    with Image.open(reference) as image:
        require(image.size == tuple(VIEWPORT), "Reference must be the native 640x480 Hub capture")
    relative = quote(Path(os.path.relpath(reference, out)).as_posix(), safe="/")
    candidate = (out / "hub-preview.svg").read_text(encoding="utf-8")
    crops = []
    for tile in read_json(out / "preview-manifest.json")["resources"]:
        role = tile["id"].rsplit(".", 1)[-1].title()
        x, y, w, h = [value * 3 for value in tile["artRect"]]
        original_art = (
            f'<div class="crop" style="width:{w}px;height:{h}px">'
            f'<img src="{html.escape(relative)}" width="1920" height="1440" '
            f'style="left:-{x}px;top:-{y}px" alt="Original {role}"></div>'
        )
        new_art = (f'<img src="{html.escape(tile["art"])}" width="{w}" height="{h}" '
                   f'alt="Candidate {role}">')
        crops.append(f'<section><h3>{role}</h3><div class="pair">{original_art}{new_art}</div></section>')
    page = f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>PC Calcio V1 - Hub comparison</title>
<style>
body {{ font: 16px system-ui, sans-serif; background: #1b1b1b; color: #eee; margin: 20px; }}
main {{ display: flex; flex-wrap: wrap; gap: 16px; }}
figure {{ margin: 0; }}
figcaption {{ margin: 0 0 8px; }}
img {{ display: block; image-rendering: pixelated; }}
.pair {{ display: flex; flex-wrap: wrap; gap: 12px; }}
.crop {{ position: relative; overflow: hidden; }}
.crop img {{ position: absolute; max-width: none; }}
{COMPARE_SCALE_CSS}
</style>
<h1>Campionato Manager: Hub comparison</h1>
{COMPARE_SCALE_INPUT}
<main>
<figure><figcaption>Original DOS reference (local capture)</figcaption>
<img class="native-view" src="{html.escape(relative)}" width="640" height="480" alt="Original Hub"></figure>
<figure><figcaption>V1 candidate with the supplied Juventus crest</figcaption>
{candidate}</figure>
</main>
<p>The layout uses 640x480 logical coordinates. Candidate labels are live SVG text;
the original capture and illustrations remain raster images. This is not a playable build.</p>
<p>Non-identical details: original photo subjects and sprite textures are not reused.
The candidate uses the supplied Android crest, which differs from the original DOS art.</p>
<details><summary>Inspect all nine tile illustrations at 3x (original left, candidate right)</summary>
{"".join(crops)}
</details>
</html>
"""
    (out / "hub-comparison.html").write_text(page, encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--atlas", type=Path, required=True, help="Independent six-scene contact sheet")
    parser.add_argument("--output", type=Path, required=True, help="Separate local preview directory")
    parser.add_argument("--reference", type=Path, help="Link a local capture in the comparison page")
    parser.add_argument("--heading-font", type=Path, help="Local copy of a reusable display font")
    parser.add_argument("--font-dir", type=Path, help="Local directory with the shortlisted Manager fonts")
    parser.add_argument("--enhanced-art", action="store_true", help="Use the approved full-color Hub illustrations")
    args = parser.parse_args()
    out = args.output.resolve()
    require(not out.is_relative_to(ASSETS.resolve()), "The visual proof must not enter the APK")
    out.mkdir(parents=True, exist_ok=True)
    draw_tile = tile_art
    if args.enhanced_art:
        from manager_preview_modern_art import tile

        draw_tile = tile
    with Image.open(args.atlas) as atlas:
        heading_face = args.heading_font.resolve() if args.heading_font else None
        render(atlas.convert("RGB"), out, league_faces(args.font_dir, heading_face), draw_tile)
    if args.reference:
        comparison(args.reference.resolve(), out)


if __name__ == "__main__":
    main()
