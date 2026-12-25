#!/usr/bin/env python3
"""Compare independent Tattiche assets at the original 640x480 coordinates."""

import argparse
import html
import os
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageColor, ImageDraw, ImageOps

from manager_preview_league import league_faces
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, inline_preview
from preview_manager_hub import match_ball, stipple
from preview_manager_tactics_screen import (
    PRESET_NAME, draw_screen, load_dialog, overwrite_dialog, reference_team, saved_dialog,
)
from reconstruct_manager_visuals import (
    ASSETS, MANIFEST, VIEWPORT, draw_control_frame, draw_player_marker_shape, read_json, require,
)

PITCH_CROP = (311, 140, 633, 342)
TRAINING_CROP = (6, 390, 301, 451)
PRESETS_CROP = (311, 90, 634, 115)
EDITOR_CONTROLS_CROP = (311, 347, 634, 384)
ARCHIVE_CONTROLS_CROP = (330, 388, 625, 470)
FULL_SCREEN = (0, 0, *VIEWPORT)
DEFENSE_EDITOR = (5, (0, 2, 7, 4, 2, 3, 5, 3))
ATTACK_EDITOR = (2, (0, 3, 8, 5, 4, 3, 5, 5))


def sprite(assets, resources, identifier):
    with Image.open(assets / resources[identifier]["recreatedPath"]) as image:
        return image.convert("RGBA")


def cell(grid, point, corner=False):
    origin = grid["firstTileOrigin"] if corner else grid["firstCenter"]
    return tuple(start + step * value for start, step, value in zip(origin, grid["step"], point))


def highlight(image, layout, zone):
    grid = layout["pitchGrid"]
    x, y, w, h = zone
    left, top = cell(grid, (x, y), corner=True)
    right, bottom = cell(grid, (x + w, y + h), corner=True)
    bounds = (left, top, right, bottom)
    palette = layout["palette"]
    colors = {ImageColor.getrgb(palette[f"pitch{tone}"]):
              ImageColor.getrgb(palette[f"pitchSelection{tone}"]) for tone in ("Light", "Dark")}
    fragment = image.crop(bounds)
    fragment.putdata([colors.get(pixel, pixel) for pixel in fragment.get_flattened_data()])
    image.paste(fragment, bounds)
    hw, hh = layout["editZone"]["handleSize"]
    handle = Image.new("RGB", (hw, hh), palette["blue"])
    draw = ImageDraw.Draw(handle)
    draw.rectangle((0, 0, hw - 1, hh - 1), outline=palette["workspace"])
    for row in range(2, hh - 2):
        col = hw - 1 - row
        draw.line((max(2, col - 1), row, min(hw - 3, col + 1), row), fill=palette["paper"])
    mirrored = ImageOps.mirror(handle)
    image.paste(handle, (left - hw, top - hh))
    image.paste(mirrored, (right, top - hh))
    image.paste(ImageOps.flip(handle), (left - hw, bottom))
    image.paste(ImageOps.flip(mirrored), (right, bottom))


def pitch(assets, resources, layout, rows, faces, selected=None, viewport=None):
    palette = layout["palette"]
    if viewport is None:
        viewport = Image.new("RGB", VIEWPORT, palette["panel"])
    viewport.paste(sprite(assets, resources, "tattiche.pitch"), layout["rectangles"]["pitch"][:2])
    if selected:
        highlight(viewport, layout, rows[selected][:4])
    scene = Scene(faces)
    for starter, values in sorted(rows.items()):
        for phase, offset, dx, dy in (("defense", 4, 10, 9), ("attack", 6, 8, 10)):
            size = resources[f"tattiche.marker.{phase}.{starter:02d}"]["originalDimensions"]
            marker = draw_player_marker_shape(*size, phase)
            x, y = cell(layout["pitchGrid"], values[offset:offset + 2])
            scene.image(marker, x - dx, y - dy)
            cx = x - (1 if phase == "defense" else 2)
            scene.text(str(starter), (cx - 6, y - 4, 12, 8), face="heavy", color="#000000",
                       align="center")
    return viewport, scene


def training(assets, resources, layout, viewport=None):
    palette = layout["palette"]
    standalone = viewport is None
    if standalone:
        viewport = Image.new("RGB", VIEWPORT, palette["workspace"])
    draw = ImageDraw.Draw(viewport)
    draw.rectangle((8, 391, 298, 451 if standalone else 450), fill="#cfcfcf", outline=palette["ink"])
    draw.line((10, 393, 296, 393), fill=palette["paper"])
    if not standalone:
        stipple(draw, (107, 394, 101, 56), "#cfcfcf", palette["workspace"])
    ball = match_ball(19)
    for role, left in (("Defense", 37), ("Midfield", 132), ("Attack", 222)):
        draw.rectangle((left, 397, left + 16, 448), fill=palette["ink"])
        draw.rectangle((left + 2, 398, left + 14, 424), fill=palette["blue"])
        draw.rectangle((left + 2, 425, left + 14, 447), fill=palette["highlight"])
        viewport.paste(ball, (left - 1, 415), ball)
        for move, direction in (("Increase", "up"), ("Decrease", "down")):
            x, y, _, _ = layout["hitboxes"][f"training{role}{move}"]
            arrow = sprite(assets, resources, f"control.arrow.{direction}.normal")
            viewport.paste(arrow, (x, y), arrow)
    return viewport, Scene()


def command_controls(assets, resources, layout, faces, viewport=None):
    palette = layout["palette"]
    rects = layout["rectangles"]
    spec = layout["controlVisuals"]
    if viewport is None:
        viewport = Image.new("RGB", VIEWPORT, palette["panel"])
    presets = Scene(faces)
    for preset in spec["presets"]:
        x, y, w, h = rects["preset" + preset.replace("-", "")]
        frame = draw_control_frame(w, h, bevel="#717171")
        viewport.paste(frame, (x, y), frame)
        presets.text(preset, (x + 4, y + 4, w - 10, 8), color=palette["ink"], align="center")
    positions = Scene(faces)
    draw = ImageDraw.Draw(viewport)
    modes = spec["positionModes"]
    text_inset, right_margin = 24, 4
    text_width = min(rects[control["frame"]][2] for control in modes) - text_inset - right_margin
    for control in modes:
        x, y, w, h = rects[control["frame"]]
        draw.rectangle((x, y, x + w - 1, y + h - 1), outline="#a2a2a2")
        for row in range(y + 1, y + h - 1):
            draw.point([(col, row) for col in range(x + 1 + row % 2, x + w - 1, 2)],
                       fill=palette["blue"])
        icon = sprite(assets, resources, control["sprite"])
        viewport.paste(icon, tuple(control["origin"]), icon)
        center = x + (text_inset + w - right_margin) / 2
        left = center - text_width / 2
        positions.text("Posizione di", (left, y + 2, text_width, 10), color=palette["highlight"],
                       face="position", align="center")
        positions.text(control["phase"], (left, y + 13, text_width, 9), face="position", align="center")

    draw.rectangle((330, 388, 624, 469), fill=palette["workspace"])
    active = positions
    idle = positions.snapshot()
    archive = Scene(faces)
    disabled = spec["observedStates"]["idle"]["disabled"]
    for command in spec["commands"]:
        name = command["frame"]
        frame = sprite(assets, resources, command["sprite"])
        viewport.paste(frame, tuple(rects[name][:2]), frame)
        scenes = (active, idle) if name in {"cancel", "finish"} else (archive,)
        for scene in scenes:
            muted = scene is idle and name in disabled
            scene.text(command["caption"], command["inkBounds"], face="label", align="center",
                       color="#363636" if muted else palette["ink"],
                       hotkey=(0, "#862222" if muted else "#ff0000"))
    active_background = viewport.copy()
    for name in disabled:
        x, y, w, h = rects[name]
        for row in range(y + 1, y + h - 1):
            draw.point([(col, row) for col in range(x + 1 + row % 2, x + w - 1, 2)],
                       fill=palette["panel"])
    return {
        "presets-row": (active_background, presets, PRESETS_CROP),
        "editor-idle-controls": (viewport, idle, EDITOR_CONTROLS_CROP),
        "editor-active-controls": (active_background, active, EDITOR_CONTROLS_CROP),
        "archive-controls": (active_background, archive, ARCHIVE_CONTROLS_CROP),
    }


def full_screen(assets, resources, layout, faces, lineup, rows, tactic, selected=None):
    scene = Scene(faces)
    viewport = draw_screen(scene, layout, lineup, tactic, selected)
    viewport, markers = pitch(assets, resources, layout, rows, faces, selected, viewport)
    training(assets, resources, layout, viewport)
    controls = command_controls(assets, resources, layout, faces, viewport)
    editor = "editor-active-controls" if selected else "editor-idle-controls"
    scene.extend(markers)
    for key in ("presets-row", editor, "archive-controls"):
        scene.extend(controls[key][1])
    return controls[editor][0], scene, FULL_SCREEN


def with_dialog(base, paint_dialog):
    background, scene, bounds = base
    composed = scene.snapshot()
    overlay = Image.new("RGBA", VIEWPORT)
    text = Scene(scene.faces)
    paint_dialog(overlay, text)
    crop = overlay.getbbox()
    composed.image(overlay.crop(crop), *crop[:2])
    composed.extend(text)
    return background, composed, bounds


def tactic_rows(matrix):
    return {starter: matrix[(starter - 1) * 8:starter * 8] for starter in range(1, 12)}


def render(assets, output, faces):
    resources = {r["id"]: r for r in read_json(assets / MANIFEST)["resources"]}
    layout = read_json(assets / resources["tattiche.layout"]["recreatedPath"])
    preset = read_json(assets / "tactics" / "presets.json")["presets"]["3-4-3"]
    rows = tactic_rows(preset)
    images = {"preset": (*pitch(assets, resources, layout, rows, faces), PITCH_CROP)}
    for state, (starter, words) in (("defense", DEFENSE_EDITOR), ("attack", ATTACK_EDITOR)):
        images[state] = (*pitch(assets, resources, layout, {starter: words}, faces, starter), PITCH_CROP)
    images["training"] = (*training(assets, resources, layout), TRAINING_CROP)
    images.update(command_controls(assets, resources, layout, faces))
    lineup, default = reference_team(assets)
    idle = full_screen(assets, resources, layout, faces, lineup, rows, PRESET_NAME)
    images.update({
        "screen-default": full_screen(assets, resources, layout, faces, lineup, tactic_rows(default), "JUVENTUS"),
        "screen-preset": idle,
        "screen-load": with_dialog(idle, load_dialog),
        "screen-saved": with_dialog(idle, saved_dialog),
        "screen-overwrite": with_dialog(idle, overwrite_dialog),
    })
    for mode, (starter, words) in (("defense", DEFENSE_EDITOR), ("attack", ATTACK_EDITOR)):
        images[f"screen-{mode}"] = full_screen(assets, resources, layout, faces, lineup,
                                               {starter: words}, "JUVENTUS", starter)
    output.mkdir(parents=True, exist_ok=True)
    for name, (background, scene, bounds) in images.items():
        scene.save(output / f"{name}.svg", background, bounds, f"Candidate {name.replace('-', ' ')}")


def comparison(output, phase1, phase3):
    screens = (
        ("screen-default", "Full screen: Juventus default tactic", phase1 / "tattiche-original.png", FULL_SCREEN),
        ("screen-preset", "Full screen: preset 3-4-3", phase1 / "tattiche-343.png", FULL_SCREEN),
        ("screen-defense", "Full screen: defence editor", phase3 / "defense-mode-calibrated.png", FULL_SCREEN),
        ("screen-attack", "Full screen: attack editor", phase3 / "attack-editor.png", FULL_SCREEN),
        ("screen-load", "Carica: tactic archive", phase1 / "tattiche-archive-list.png", FULL_SCREEN),
        ("screen-saved", "Memorizza: save acknowledgement", phase1 / "tattiche-memorizza.png", FULL_SCREEN),
        ("screen-overwrite", "Memorizza: overwrite confirmation", phase1 / "tattiche-overwrite.png", FULL_SCREEN),
    )
    crops = (
        ("preset", "Preset 3-4-3", phase1 / "tattiche-343.png", PITCH_CROP),
        ("defense", "Defence editor: starter 5", phase3 / "defense-mode-calibrated.png", PITCH_CROP),
        ("attack", "Attack editor: starter 2", phase3 / "attack-editor.png", PITCH_CROP),
        ("training", "Training controls at 25 / 25 / 25", phase1 / "tattiche-original.png", TRAINING_CROP),
        ("presets-row", "Six tactic presets", phase1 / "tattiche-343.png", PRESETS_CROP),
        ("editor-idle-controls", "Position controls: Termina disabled",
         phase1 / "tattiche-original.png", EDITOR_CONTROLS_CROP),
        ("editor-active-controls", "Position controls: Termina enabled",
         phase3 / "attack-editor.png", EDITOR_CONTROLS_CROP),
        ("archive-controls", "Memorizza, Carica and Ritorna",
         phase1 / "tattiche-original.png", ARCHIVE_CONTROLS_CROP),
    )
    font_rules = {}

    def section(name, label, reference, bounds):
        x, y, right, bottom = bounds
        with Image.open(reference) as image:
            require(image.size == tuple(VIEWPORT), f"Invalid native capture: {reference}")
        source = html.escape(quote(Path(os.path.relpath(reference, output)).as_posix(), safe="/"))
        candidate = inline_preview(output / f"{name}.svg", font_rules)
        w, h = right - x, bottom - y
        return f"""
<section><h2>{label}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><div class="crop native-view"
style="width:{w}px;height:{h}px"><img src="{source}" width="640" height="480"
style="left:-{x}px;top:-{y}px" alt="Original {label}"></div></figure>
<figure><figcaption>Independent candidate</figcaption>
{candidate}</figure>
</div></section>"""

    complete = "".join(section(*item) for item in screens)
    detail = "".join(section(*item) for item in crops)
    (output / "tactics-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Tattiche V1 - Asset comparison</title>
<style>
body {{ font: 16px system-ui, sans-serif; background: #1b1b1b; color: #eee; margin: 20px; }}
figure {{ margin: 0; }} .pair {{ display: flex; flex-wrap: wrap; gap: 16px; }}
.crop {{ position: relative; overflow: hidden; }} .crop img {{ position: absolute; }}
img {{ display: block; image-rendering: pixelated; }}
{COMPARE_SCALE_CSS}
{"".join(font_rules)}
</style>
<h1>Tattiche: full screen and tactic archive</h1>
<p>Original references and independently composed 640x480 candidates with live vector text.
These are static previews of observed states, not playable screens or touch tests.
The Juventus crest is the one supplied for the Android build.</p>
{COMPARE_SCALE_INPUT}
<main>
{complete}
<details><summary>Inspect the individual pitch, training and button comparisons</summary>{detail}</details>
</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--phase1", type=Path, help="Local preset and training capture directory")
    parser.add_argument("--phase3", type=Path, help="Local editor capture directory")
    parser.add_argument("--font-dir", type=Path, help="Local directory with the shortlisted Manager fonts")
    args = parser.parse_args()
    if (args.phase1 is None) != (args.phase3 is None):
        parser.error("--phase1 and --phase3 must be supplied together")
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    render(ASSETS, output, league_faces(args.font_dir))
    if args.phase1:
        comparison(output, args.phase1.resolve(), args.phase3.resolve())


if __name__ == "__main__":
    main()
