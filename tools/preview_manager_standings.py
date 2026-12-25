#!/usr/bin/env python3
"""Compare the V1 Classifica screen with the observed stock standings."""

import argparse
import os
from itertools import pairwise
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw

from manager_preview_league import MANAGED_CLUB, league_faces, recorded_league
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene
from preview_manager_hub import BLACK, DARK_GREEN, FRAME, GREEN, PAPER, SHADOW, WHITE, YELLOW
from preview_manager_hub import header, paint_crest, rect, stipple, turn_card
from preview_manager_tactics import sprite
from reconstruct_manager_visuals import ASSETS, MANIFEST, VIEWPORT, read_json, require

INDIGO, SAND = "#202896", "#b6aa96"
COLUMNS = tuple(pairwise((74, 101, 117, 245, 292, 321, 350, 379, 408, 445, 481)))
CAPTIONS = ("N\u00ba", "", "SQUADRA", "Punti", "P.G.", "P.V.", "P.P.", "P.PE.", "R.F.", "R.S.")


def movement_icon(draw, y, rank, previous):
    if rank == previous:
        rect(draw, (105, y + 3, 9, 9), PAPER, BLACK)
        return
    up = rank < previous
    outline = ((0, -5), (5, 0), (3, 0), (3, 4), (-3, 4), (-3, 0), (-5, 0))
    draw.polygon([(109 + x, y + 7 + (offset if up else -offset)) for x, offset in outline],
                 fill=WHITE if up else "#ff0000", outline=BLACK)


def standings_table(draw, scene, league, *, managed_club=MANAGED_CLUB, figures_by_club=None):
    require([entry[0] for entry in league.standings] == list(range(1, 19)), "Expected 18 published standings")
    require({entry[1] for entry in league.standings} == league.previous_ranks.keys(), "Missing opening ranks")
    rect(draw, (75, 126, 412, 312), SHADOW)
    rect(draw, (72, 123, 412, 312), WHITE, BLACK)
    rect(draw, (74, 125, 408, 18), BLACK)
    rect(draw, (74, 144, 408, 289), BLACK)
    for index, ((left, right), title) in enumerate(zip(COLUMNS, CAPTIONS)):
        box = (left + 1, 126, right - left - 1, 16)
        if index in (1, 5, 9):
            stipple(draw, box, DARK_GREEN, GREEN)
        else:
            rect(draw, box, DARK_GREEN if index in (0, 3) else GREEN)
        if title:
            scene.text(title, (left + 2, 129, right - left - 4, 9),
                       face="label" if index == 3 else "bold", align="center", shadow=BLACK,
                       tracking=1.5 if index == 2 else 0)
    for rank, club, wins, draws, losses, goals_for, goals_against in league.standings:
        y = 145 + (rank - 1) * 16
        points, games = ((3 * wins + draws, wins + draws + losses) if figures_by_club is None
                         else figures_by_club[club])
        figures = (points, games, wins, draws, losses, goals_for, goals_against)
        values = (str(rank), "", league.clubs[club], *(str(value) for value in figures))
        for index, ((left, right), value) in enumerate(zip(COLUMNS, values)):
            box = (left + 1, y, right - left - 1, 15)
            if index == 2:
                stipple(draw, box, SAND, INDIGO)
                scene.text(value, (123, y + 3, 119, 9), face="label", fixed_cap_height=True,
                           color=YELLOW if club == managed_club else PAPER, shadow=BLACK)
            elif index == 1:
                rect(draw, box, FRAME)
                movement_icon(draw, y, rank, league.previous_ranks[club])
            else:
                if index in (5, 7, 9):
                    stipple(draw, box, FRAME, SAND)
                else:
                    rect(draw, box, {0: INDIGO, 3: "#4d4d4d"}.get(index, SAND))
                ink = (76, y + 3, 14, 9) if index == 0 else (left + 1, y + 3, right - left - 1, 9)
                scene.text(value, ink, face="score", align="center", fixed_cap_height=True,
                           shadow=None if index == 3 else BLACK)


def render(path, faces, league, *, managed_club=MANAGED_CLUB, figures_by_club=None,
           title="Classifica: standings through Giornata 1"):
    viewport = Image.new("RGB", VIEWPORT, WHITE)
    draw = ImageDraw.Draw(viewport)
    scene = Scene(faces)
    rect(draw, (1, 1, 638, 478), FRAME, BLACK)
    header(viewport, scene, league.state, day_face="matchday", club_tone=SAND)
    turn = league.state | {"home": league.state.get("club", league.state["home"])}
    turn_card(viewport, scene, (401, 49), turn, center_manager=True, turn_face="turn")
    rect(draw, (38, 73, 339, 25), SHADOW)
    stipple(draw, (36, 71, 339, 25), BLACK, INDIGO)
    scene.text("CLASSIFICA GENERALE", (61, 77, 272, 12), face="heading", tracking=0.8)
    standings_table(draw, scene, league, managed_club=managed_club, figures_by_club=figures_by_club)
    rect(draw, (531, 216, 73, 18), BLACK)
    scene.text("LEADER", (533, 220, 69, 9), align="center")
    rect(draw, (542, 240, 48, 64), WHITE)
    paint_crest(scene, league.clubs[league.standings[0][1]], (542, 240, 48, 64))
    resources = {r["id"]: r for r in read_json(ASSETS / MANIFEST)["resources"]}
    back = sprite(ASSETS, resources, "tattiche.control.900.primary")
    viewport.paste(back, (542, 430), back)
    scene.text("Ritorna", (566, 438, 43, 9), face="label", color=BLACK,
               align="center", hotkey=(0, "#ef2000"))
    scene.save(path, viewport, (0, 0, *VIEWPORT), title)


def compare(output, candidate, reference):
    with Image.open(reference) as image:
        require(image.size == tuple(VIEWPORT), f"Invalid native capture: {reference}")
    source = quote(Path(os.path.relpath(reference, output)).as_posix(), safe="/")
    (output / "classifica-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Classifica V1 - Screen comparison</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
main {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
</style>
<h1>Classifica: first published standings</h1>
<p>Names and statistics are live SVG text populated from the verified stock Manager match export.
The competition banner shows the active turn on Giornata 2; only the completed matchday counts in the table.
This is a static preview, not an Android touch test.</p>
{COMPARE_SCALE_INPUT}
<main>
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{source}" width="640" height="480" alt="Original Classifica Generale"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate.read_text(encoding="utf-8")}</figure>
</main>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--fixture", type=Path, required=True, help="Verified engine-match.tsv export")
    parser.add_argument("--reference", type=Path, required=True)
    parser.add_argument("--font-dir", type=Path, required=True)
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    output.mkdir(parents=True, exist_ok=True)
    candidate = output / "classifica.svg"
    render(candidate, league_faces(args.font_dir), recorded_league(args.fixture))
    compare(output, candidate, args.reference.resolve())


if __name__ == "__main__":
    main()
