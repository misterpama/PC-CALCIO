#!/usr/bin/env python3
"""Rebuild the V1 Risultati view from the verified Manager match export."""

import argparse
import html
import math
import os
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw

from manager_preview_league import MANAGED_CLUB, MATCHES_PER_DAY, league_faces, recorded_league
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, inline_preview
from preview_manager_hub import BLACK, DARK_GREEN, FRAME, GREEN, PAPER, SHADOW, WHITE, YELLOW
from preview_manager_hub import header, paint_ball, rect, stipple, turn_card
from preview_manager_tactics import sprite
from reconstruct_manager_visuals import ASSETS, MANIFEST, VIEWPORT, read_json, require

DAY_DIGITS = (430, 161, 41, 18)
ARROW_ORIGINS = (409, 473)
CASES = (
    (2, "Current matchday: unpublished scores", "risultati-current.png"),
    (1, "Previous matchday: published scores", "risultati-previous.png"),
    (1, "Clicking the managed score leaves the same view", "risultati-managed-score-selected.png"),
)


def recorded_results(path):
    league = recorded_league(path)
    pages = {}
    for index, (day, home, away) in enumerate(league.fixtures[:2 * MATCHES_PER_DAY]):
        score = league.scores[index] if day * MATCHES_PER_DAY <= len(league.scores) else None
        pages.setdefault(day, []).append((league.clubs[home], league.clubs[away], score, MANAGED_CLUB in (home, away)))
    return league.state, {day: sorted(rows, key=lambda row: row[0]) for day, rows in pages.items()}


def step_arrow(draw, x, direction):
    y = 160
    rect(draw, (x, y, 19, 20), PAPER)
    draw.line(((x, y + 18), (x, y), (x + 17, y)), fill=WHITE)
    draw.line(((x + 18, y), (x + 18, y + 19), (x, y + 19)), fill=FRAME)
    center = x + 9
    draw.polygon([(center + direction * u, y + v)
                  for u, v in ((5, 9), (-1, 4), (-1, 7), (-5, 7),
                               (-5, 12), (-1, 12), (-1, 15))], fill=SHADOW)


def results_wordmark(viewport, scene, offset=(0, 0)):
    draw = ImageDraw.Draw(viewport)
    dx, dy = offset
    colors = (GREEN, WHITE, "#ef2000")
    for index, color in enumerate(colors):
        start = 71 + index * 26
        top, bottom = [], []
        for x in range(start, start + 27):
            wave = math.sin((x - 71) * math.tau / 64)
            top.append((x + dx, round(85 - 4 * wave) + dy))
            bottom.append((x - 4 + dx, round(105 - 4 * wave) + dy))
        draw.polygon(top + bottom[::-1], fill=color)
    paint_ball(viewport, 57 + dx, 93 + dy, 34)
    scene.text("PC CALCIO", (64 + dx, 86 + dy, 91, 16), face="wordmark", color=YELLOW,
               tracking=0.6, align="center", outline=(BLACK, 2.4), shadow=BLACK)


def results_table(draw, scene, day, rows):
    rect(draw, (63, 158, 437, 262), SHADOW)
    rect(draw, (61, 156, 437, 262), BLACK)
    rect(draw, (62, 157, 435, 26), DARK_GREEN)
    scene.text("PARTITE DELLA GIORNATA", (89, 164, 316, 12), face="heading", tracking=1.3)
    stipple(draw, DAY_DIGITS, BLACK, "#1071aa")
    scene.text(str(day), (431, 164, 39, 12), face="matchday", color=YELLOW, align="center")
    for x, direction in zip(ARROW_ORIGINS, (-1, 1)):
        step_arrow(draw, x, direction)
    for index, (home, away, score, managed) in enumerate(rows):
        y = 184 + 26 * index
        for x, club in ((62, home), (280, away)):
            bounds = (x, y, 186, 25)
            if managed:
                stipple(draw, bounds, "#1071aa", "#0000ff")
            else:
                rect(draw, bounds, ("#00559a", "#1071aa")[index % 2])
            scene.text(club, (x + 12, y + 7, 158, 11), face="label", align="right",
                       color=YELLOW if managed else PAPER, shadow=BLACK, fixed_cap_height=True)
        for side, x in enumerate((249, 467)):
            rect(draw, (x, y, 30, 25), SHADOW)
            if score is not None:
                scene.text(str(score[side]), (x, y + 7, 29, 11), face="score", align="center",
                           color=WHITE if managed else PAPER, shadow=BLACK, fixed_cap_height=True)


def render(output, faces, state, pages):
    resources = {r["id"]: r for r in read_json(ASSETS / MANIFEST)["resources"]}
    back = sprite(ASSETS, resources, "tattiche.control.900.primary")
    output.mkdir(parents=True, exist_ok=True)
    for day, rows in pages.items():
        scene = Scene(faces)
        viewport = Image.new("RGB", VIEWPORT, WHITE)
        draw = ImageDraw.Draw(viewport)
        rect(draw, (1, 1, 638, 478), FRAME, BLACK)
        header(viewport, scene, state, day_face="matchday")
        turn_card(viewport, scene, (401, 63), state, center_manager=True, turn_face="turn")
        results_wordmark(viewport, scene)
        results_table(draw, scene, day, rows)
        viewport.paste(back, (544, 424), back)
        scene.text("Ritorna", (568, 432, 43, 9), face="label", color=BLACK,
                   align="center", hotkey=(0, "#ef2000"))
        scene.save(output / f"results-day-{day}.svg", viewport, (0, 0, *VIEWPORT), f"Risultati: Giornata {day}")


def compare(output, captures):
    fonts, sections = {}, []
    for day, label, name in CASES:
        reference = captures / name
        with Image.open(reference) as image:
            require(image.size == tuple(VIEWPORT), f"Invalid native capture: {reference}")
        source = quote(Path(os.path.relpath(reference, output)).as_posix(), safe="/")
        candidate = inline_preview(output / f"results-day-{day}.svg", fonts)
        sections.append(f"""
<section><h2>{label}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{html.escape(source)}" width="640" height="480" alt="Original: {label}"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate}</figure>
</div></section>""")
    (output / "risultati-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Risultati V1 - Screen comparison</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Risultati: current and previous matchday</h1>
<p>Names and scores are live SVG text populated from the verified stock Manager match export.
The competition banner stays on Giornata 2 while the table shows either matchday.
The logo area uses independent art and the supplied Juventus crest.
Arrows and Ritorna are static previews, not Android touch tests.</p>
{COMPARE_SCALE_INPUT}
<main>{"".join(sections)}</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--fixture", type=Path, required=True, help="Verified engine-match.tsv export")
    parser.add_argument("--captures", type=Path, required=True)
    parser.add_argument("--font-dir", type=Path, required=True)
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    state, pages = recorded_results(args.fixture)
    fonts = args.font_dir.resolve()
    faces = league_faces(fonts) | {"wordmark": fonts / "barlowcondensed" / "BarlowCondensed-BlackItalic.ttf"}
    render(output, faces, state, pages)
    compare(output, args.captures.resolve())


if __name__ == "__main__":
    main()
