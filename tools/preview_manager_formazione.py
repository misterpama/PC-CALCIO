#!/usr/bin/env python3
"""Compare independent Formazione screens against the recorded lineup replay."""

import argparse
import html
import os
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw

from manager_preview_league import league_faces
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, inline_preview
from preview_manager_hub import header, rect, stipple
from preview_manager_roster import juventus, ratings, roster_heading, roster_row, squad_rating
from reconstruct_manager_visuals import ASSETS, MANIFEST, VIEWPORT, read_json, require

OPENING_ORDER = (0, 4, 6, 5, 7, 13, 10, 11, 19, 16, 17, 2, 1, 15, 18, 14, 3, 8, 9, 12)
SWAP = (11, 14)
STAT_LABELS = (("VELOCITA'", 61), ("RESISTENZA", 73), ("AGGRESSIVITA'", 89),
               ("QUALITA'", 53), ("ENERGIA", 50), ("MEDIA", 34))
OPENING = {"day": 1, "home": "Brescia", "away": "Juventus"}
NEXT_ROUND = {"day": 2, "home": "Juventus", "away": "Bari"}
CASES = (
    ("opening", "Opening lineup", "34-formation-before.png"),
    ("swapped", "After the 11 / 14 swap: Ravanelli's details", "35-formation-swapped.png"),
    ("reloaded", "Reopened after loading the saved lineup", "64-restored-formation.png"),
    ("next-round", "Matchday 2: Ferrara's card indicator", "formazione.png"),
)


def observed_lineups(assets):
    players = {player["id"]: player for player in juventus(assets)["players"]}
    opening = [players[player_id] for player_id in OPENING_ORDER]
    swapped = opening.copy()
    left, right = (slot - 1 for slot in SWAP)
    swapped[left], swapped[right] = swapped[right], swapped[left]
    return opening, swapped


def section_label(draw, scene, y, width, caption, ink, dither=False):
    bounds = (10, y, width, 15)
    if dither:
        stipple(draw, bounds, "#000000", "#00457d")
    else:
        rect(draw, bounds, "#00457d")
    scene.text(caption, ink, color="#6996be" if dither else "#aebed3", align="center")


def roster_scroll(draw):
    rect(draw, (299, 378, 19, 82), "#cfcfcf", "#000000")
    rect(draw, (300, 397, 17, 42), "#a2a2a2", "#717171")
    for y, tip, base in ((379, 383, 391), (440, 454, 446)):
        stipple(draw, (300, y, 17, 18), "#a2a2a2", "#717171")
        draw.polygon(((308, tip), (302, base), (314, base)), fill="#000000")


def draw_roster(draw, scene, lineup, card_player):
    rect(draw, (10, 67, 294, 296), "#717171")
    rect(draw, (10, 364, 314, 101), "#717171")
    rect(draw, (8, 64, 292, 298), "#ffffff", "#000000")
    rect(draw, (8, 361, 312, 101), "#ffffff", "#000000")
    roster_heading(draw, scene, 65)
    section_label(draw, scene, 264, 288, "ALTRI GIOCATORI CONVOCATI", (63, 267, 174, 9))
    section_label(draw, scene, 363, 308, "GIOCATORI NON CONVOCATI", (72, 365, 171, 9), dither=True)
    for first, last, y in ((1, 11, 86), (12, 16, 280), (17, 21, 379)):
        for slot in range(first, last + 1):
            player = lineup[slot - 1] if slot <= len(lineup) else None
            roster_row(draw, scene, y + (slot - first) * 16, slot, player,
                       double_yellow=player is not None and player["id"] == card_player)
    roster_scroll(draw)
    draw.ellipse((328, 449, 331, 452), fill="#ff0000")
    scene.text("Stranieri", (337, 447, 60, 9), face="label")


def detail_box(draw, scene, player):
    rect(draw, (356, 319, 245, 107), "#717171")
    rect(draw, (353, 316, 246, 108), "#ffffff", "#000000")
    stipple(draw, (355, 318, 242, 18), "#000000", "#00457d")
    if player is not None:
        scene.text(player["fullName"], (356, 322, 240, 9), face="label", align="center", fixed_cap_height=True)
    for index, (label, width) in enumerate(STAT_LABELS):
        y = 337 + index * 14
        rect(draw, (355, y, 116, 14), "#00457d")
        rect(draw, (471, y, 126, 14), "#000000")
        draw.line((355, y + 13, 596, y + 13), fill="#6996be")
        scene.text(label, (373, y + 3, width, 9), face="position", color="#6996be")
    if player is None:
        return
    for index, value in enumerate(ratings(player)):
        y = 337 + index * 14
        scene.text(str(value), (474, y + 3, 17, 9), face="heading", align="center")
        if index == len(STAT_LABELS) - 1:
            rect(draw, (496, y + 4, value, 5), "#ffe320")
        else:
            red = min(49, value)
            rect(draw, (496, y + 4, red, 5), "#ff0000")
            if value > red:
                rect(draw, (496 + red, y + 4, value - red, 5), "#a2d324")


def render(assets, output, faces):
    opening, swapped = observed_lineups(assets)
    resources = {r["id"]: r["recreatedPath"] for r in read_json(assets / MANIFEST)["resources"]}
    with Image.open(assets / resources["tattiche.pitch"]) as image:
        pitch = image.convert("RGBA")
    with Image.open(assets / resources["tattiche.control.900.primary"]) as image:
        back = image.convert("RGBA")
    output.mkdir(parents=True, exist_ok=True)
    for name, _, _ in CASES:
        scene = Scene(faces)
        viewport = Image.new("RGB", VIEWPORT)
        draw = ImageDraw.Draw(viewport)
        lineup = opening if name == "opening" else swapped
        next_round = name == "next-round"
        rect(draw, (0, 0, *VIEWPORT), "#a2a2a2", "#000000")
        header(viewport, scene, NEXT_ROUND if next_round else OPENING)
        draw_roster(draw, scene, lineup, card_player=4 if next_round else None)
        rect(draw, (318, 65, 309, 28), "#000000")
        scene.text("FORMAZIONE", (396, 73, 151, 12), face="heading", align="center")
        rect(draw, (353, 100, 236, 18), "#ffffff", "#717171")
        rect(draw, (355, 102, 232, 14), "#000000")
        average = squad_rating(lineup[:11])
        scene.text("MEDIA SQUAD.", (359, 103, 87, 10), face="heading", color="#6996be")
        scene.text(str(average), (452, 104, 18, 9), face="heading", align="center")
        rect(draw, (481, 107, average, 4), "#cfcfcf")
        rect(draw, (318, 126, 309, 187), "#717171")
        viewport.paste(pitch, (321, 127), pitch)
        selected = lineup[SWAP[1] - 1] if name == "swapped" else None
        detail_box(draw, scene, selected)
        viewport.paste(back, (542, 440), back)
        scene.text("Ritorna", (566, 448, 43, 9), face="label", color="#000000", align="center",
                   hotkey=(0, "#ff0000"))
        scene.save(output / f"formation-{name}.svg", viewport, (0, 0, *VIEWPORT), f"Formazione {name}")


def compare(output, opening_captures, next_round_capture):
    font_rules, sections = {}, []
    for name, label, old_file in CASES:
        original = next_round_capture if name == "next-round" else opening_captures / old_file
        with Image.open(original) as image:
            require(image.size == tuple(VIEWPORT), f"Invalid native capture: {original}")
        source = html.escape(quote(Path(os.path.relpath(original, output)).as_posix(), safe="/"))
        candidate = inline_preview(output / f"formation-{name}.svg", font_rules)
        sections.append(f"""
<section><h2>{label}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{source}" width="640" height="480" alt="Original: {label}"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate}</figure>
</div></section>""")
    (output / "formazione-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Formazione V1 - Screen comparison</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
{"".join(font_rules)}
</style>
<h1>Formazione: lineup, player details and reload</h1>
<p>Independent 640x480 previews of recorded states. Names, ratings, and labels are live SVG text.
These comparisons are not playable and do not test swapping or loading in Android.</p>
{COMPARE_SCALE_INPUT}
<main>{"".join(sections)}</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--opening-captures", type=Path)
    parser.add_argument("--next-round-capture", type=Path)
    parser.add_argument("--font-dir", type=Path)
    args = parser.parse_args()
    if (args.opening_captures is None) != (args.next_round_capture is None):
        parser.error("--opening-captures and --next-round-capture must be supplied together")
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    render(ASSETS, output, league_faces(args.font_dir))
    if args.opening_captures:
        compare(output, args.opening_captures.resolve(), args.next_round_capture.resolve())


if __name__ == "__main__":
    main()
