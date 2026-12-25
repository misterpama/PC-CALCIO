#!/usr/bin/env python3
"""Rebuild Avversari from the two pinned fixtures and observed selections."""

import argparse
import html
import os
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageColor, ImageDraw

from manager_preview_league import league_faces, recorded_league
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, inline_preview
from preview_manager_hub import BLACK, DARK_GREEN, FRAME, SHADOW, WHITE, YELLOW, header, paint_crest, rect
from preview_manager_roster import roster_heading, roster_row, squad_rating
from preview_manager_tactics import cell, sprite, tactic_rows
from reconstruct_manager_visuals import ASSETS, MANIFEST, VIEWPORT, draw_pitch, draw_player_marker_shape, read_json, require
from verify_manager_career import FIXTURES_PER_DAY, OPENING_SNAPSHOTS, project
from verify_manager_reference import ARCHIVE_PREFIX, STATES, project_fixture, read_verified

BLUE, PALE_BLUE, SELECTION_BLUE = "#00457d", "#aebed3", "#6996be"
ORANGE = "#ffa620"


@dataclass(frozen=True)
class Squad:
    club: str
    manager: str
    starters: tuple
    tactic: dict


@dataclass(frozen=True)
class Comparison:
    key: str
    title: str
    reference: Path
    match: dict
    squads: tuple
    side: int = 0
    slot: int = 1
    row_highlight: bool = False


def recorded_match(directory, snapshots, key, expected, league):
    offset, checksum = snapshots[key]
    archive = read_verified(directory / f"{key}.liga", checksum, skip=ARCHIVE_PREFIX)
    fixtures, clubs, _ = project(archive, offset)
    source = project_fixture(archive, offset)
    turn, (home, away, _, _) = next((i, game) for i, game in enumerate(fixtures) if game[2:] == (255, 255))
    require((home, away) == expected, f"Unexpected Avversari fixture for {key}")
    managers = {manager["team_word_1"]: manager["name"] for manager in source["managers"] if manager["name"]}
    squads = []
    for club in (home, away):
        _, roster, matrix, _ = clubs[club]
        ordered = {}
        for data, meta in zip(roster, source["teams"][club]["players"], strict=True):
            _, _, slot, _, foreign, _, role, energy, status, _, _, _, speed, stamina, skill, quality, _ = data
            if 1 <= slot <= 11:
                require(slot not in ordered, f"Duplicate starting position for {league.clubs[club]}")
                ordered[slot] = {"surname": meta["surname"], "nationality": foreign, "role": role,
                                 "attributes": (speed, stamina, skill, quality, energy), "status": status}
        require(len(ordered) == 11, f"Missing starter for {league.clubs[club]}")
        squads.append(Squad(league.clubs[club], managers.get(club, "COMPUTER"),
                            tuple(ordered[i] for i in range(1, 12)), tactic_rows(matrix)))
    match = {"home": squads[0].club, "away": squads[1].club, "day": turn // FIXTURES_PER_DAY + 1}
    return match, tuple(squads)


def comparisons(league, stock_reference, stock_capture, replay):
    stock, stock_squads = recorded_match(stock_reference / "states", STATES, "after-round", (1, 15), league)
    opening, opening_squads = recorded_match(replay, OPENING_SNAPSHOTS, "opening-home", (15, 3), league)
    captures = replay / "captures"
    return (
        Comparison("juventus-bari", "Matchday 2: Juventus vs Bari", stock_capture, stock, stock_squads),
        Comparison("bari-lazio-entry", "Matchday 1: Bari vs Lazio on entry", captures / "f-opponents-entry.png",
                   opening, opening_squads),
        Comparison("bari-selection", "Home lineup: Montanari's positions", captures / "f-opponents-home-selection.png",
                   opening, opening_squads, side=0, slot=2, row_highlight=True),
        Comparison("lazio-selection", "Away lineup: Negro's positions", captures / "f-opponents-away-selection.png",
                   opening, opening_squads, side=1, slot=2, row_highlight=True),
    )


def roster(draw, scene, squad, y, selected):
    rect(draw, (12, y + 3, 291, 200), SHADOW)
    rect(draw, (9, y, 291, 200), WHITE, BLACK)
    roster_heading(draw, scene, y)
    for slot, player in enumerate(squad.starters, 1):
        roster_row(draw, scene, y + 21 + (slot - 1) * 16, slot, player,
                   selected=selected == slot, selected_stats_fill=SELECTION_BLUE,
                   double_yellow=player["status"] == 3)


def squad_card(draw, scene, squad, y):
    rect(draw, (342, y + 3, 267, 67), SHADOW)
    rect(draw, (339, y, 268, 68), BLACK)
    rect(draw, (340, y + 22, 215, 21), WHITE)
    rect(draw, (340, y + 43, 106, 24), BLUE)
    rect(draw, (556, y + 1, 48, 64), WHITE)
    scene.text(squad.manager, (340, y + 3, 215, 14), face="label", color=PALE_BLUE, align="center")
    scene.text(squad.club, (340, y + 26, 215, 13), face="label", color=BLACK, align="center")
    scene.text("MEDIA SQUAD.", (351, y + 49, 85, 11), color=PALE_BLUE, face="heading")
    average = squad_rating(squad.starters)
    rect(draw, (451, y + 53, 100, 5), BLUE)
    rect(draw, (451, y + 53, average, 5), ORANGE)
    scene.text(str(average), (451, y + 51, 17, 9), face="score", color=WHITE, align="center",
               outline=(BLACK, 0.9), fixed_cap_height=True)
    paint_crest(scene, squad.club, (556, y + 1, 48, 64))


def oriented_tactic(grid, words, side):
    x, y, width, height, dx, dy, ax, ay = words
    if side == 0:
        # The upper lineup plays toward the left goal in the DOS pitch view.
        columns, rows = grid["columns"], grid["rows"]
        return (columns - x - width, rows - y - height, width, height,
                columns - dx - 1, rows - dy - 1, columns - ax - 1, rows - ay - 1)
    return words


def home_marker(scene, x, y, attacking):
    mark = f'<path d="M-5 0 0-5v2.5h5v5H0V5z" fill="{YELLOW}"/>' if attacking else (
        f'<circle cy="-.3" r="5.7" fill="{ORANGE}"/>')
    scene.elements.append(f'''<g transform="translate({x} {y})">
<circle cx="2" cy="2" r="8" fill="{SHADOW}"/>
<circle r="7.5" fill="{BLACK}" stroke="{WHITE}" stroke-width="1.5"/>{mark}</g>''')


def tactics_pitch(viewport, scene, layout, side, slot, tactic):
    grid = layout["pitchGrid"]
    x, y, width, height, dx, dy, ax, ay = oriented_tactic(grid, tactic, side)
    left, top, w, h = layout["rectangles"]["pitch"]
    rect(ImageDraw.Draw(viewport), (left - 2, top - 2, w + 4, h + 4), SHADOW)
    normal = draw_pitch(w, h)
    x1, y1 = cell(grid, (x, y), corner=True)
    x2, y2 = cell(grid, (x + width, y + height), corner=True)
    bounds = (x1 - left, y1 - top, x2 - left, y2 - top)
    palette = layout["palette"]
    # Avversari reverses the checkerboard tones inside the highlighted zone.
    colors = {ImageColor.getcolor(palette[f"pitch{base}"], "RGBA"):
              ImageColor.getcolor(palette[f"pitchSelection{tint}"], "RGBA")
              for base, tint in (("Light", "Dark"), ("Dark", "Light"))}
    fragment = normal.crop(bounds)
    fragment.putdata([colors.get(pixel, pixel) for pixel in fragment.get_flattened_data()])
    normal.paste(fragment, bounds)
    viewport.paste(normal, (left, top))
    markers = (("defense", cell(grid, (dx, dy))), ("attack", cell(grid, (ax, ay))))
    for phase, (mx, my) in markers:
        if side == 0:
            home_marker(scene, mx - 1, my, phase == "attack")
        else:
            scene.image(draw_player_marker_shape(20, 20, phase), mx - 10, my - 10)
            scene.text(str(slot), (mx - 7, my - 5, 12, 8), face="heavy", color=BLACK, align="center")


def render(path, faces, layout, back, proof):
    viewport = Image.new("RGB", VIEWPORT)
    draw = ImageDraw.Draw(viewport)
    scene = Scene(faces)
    rect(draw, (0, 0, *VIEWPORT), FRAME, BLACK)
    header(viewport, scene, proof.match, day_face="matchday", club_tone=DARK_GREEN)
    for side, (squad, roster_y, card_y) in enumerate(zip(proof.squads, (58, 268), (69, 345), strict=True)):
        roster(draw, scene, squad, roster_y, proof.slot if proof.row_highlight and proof.side == side else None)
        squad_card(draw, scene, squad, card_y)
    tactics_pitch(viewport, scene, layout, proof.side, proof.slot, proof.squads[proof.side].tactic[proof.slot])
    viewport.paste(back, (542, 440), back)
    scene.text("Ritorna", (566, 448, 43, 9), face="label", color=BLACK, align="center", hotkey=(0, "#ff0000"))
    scene.save(path, viewport, (0, 0, *VIEWPORT), f"Avversari: {proof.title}")


def compare(output, reports):
    fonts, sections = {}, []
    for proof in reports:
        with Image.open(proof.reference) as image:
            require(image.size == tuple(VIEWPORT), f"Invalid native capture: {proof.reference}")
        source = quote(Path(os.path.relpath(proof.reference, output)).as_posix(), safe="/")
        candidate = inline_preview(output / f"avversari-{proof.key}.svg", fonts)
        title = html.escape(proof.title)
        sections.append(f"""
<section><h2>{title}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{source}" width="640" height="480" alt="Original: {title}"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate}</figure>
</div></section>""")
    (output / "avversari-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Avversari V1 - Screen comparison</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Avversari: both lineups and tactical positions</h1>
<p>Names, ratings and markers come from the verified match saves. The pitch opens on the upper goalkeeper
without highlighting a row. The Montanari and Negro examples show how selecting a player changes the
highlighted zone and the attack and defence markers. This is a visual proof, not an Android touch test.</p>
{COMPARE_SCALE_INPUT}
<main>{"".join(sections)}</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--stock-reference", type=Path, required=True, help="Pinned stock saves directory root")
    parser.add_argument("--stock-capture", type=Path, required=True)
    parser.add_argument("--replay", type=Path, required=True, help="Two-manager saves, captures and league export")
    parser.add_argument("--font-dir", type=Path, required=True)
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    reports = comparisons(recorded_league(args.replay / "engine-match.tsv"), args.stock_reference,
                          args.stock_capture.resolve(), args.replay.resolve())
    resources = {r["id"]: r for r in read_json(ASSETS / MANIFEST)["resources"]}
    layout = read_json(ASSETS / resources["tattiche.layout"]["recreatedPath"])
    back = sprite(ASSETS, resources, "tattiche.control.900.primary")
    faces = league_faces(args.font_dir)
    output.mkdir(parents=True, exist_ok=True)
    for proof in reports:
        render(output / f"avversari-{proof.key}.svg", faces, layout, back, proof)
    compare(output, reports)


if __name__ == "__main__":
    main()
