#!/usr/bin/env python3
"""Compare the season-end V1 candidates with local, pinned DOS evidence."""

import argparse
import html
from decimal import Decimal
from pathlib import Path

from PIL import Image, ImageDraw, ImageOps

from manager_preview_league import LeagueSnapshot
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, inline_preview
from preview_manager_archive import alert_copy, button, frame, menu_wordmark
from preview_manager_arrival import lineup_preflight
from preview_manager_decisions import mask_disabled
from preview_manager_hub import BLACK, DARK_GREEN, FRAME, GREEN, LIME, PAPER, SHADOW, WHITE, club_ids, hub_scene
from preview_manager_hub import paint_ball, paint_crest, rect, stipple
from preview_manager_report import Club, Gate, Report, render as render_report, report_faces
from preview_manager_standings import render as render_standings
from preview_manager_tactics import with_dialog
from reconstruct_manager_visuals import ASSETS, SPEC, VIEWPORT, read_json, require
from verify_manager_reference import read_verified


def champion_art(scene, colors):
    light, dark = colors
    scene.elements.append(f'''
<g role="img" aria-label="Champion ribbon">
  <path d="M86 92C72 77 65 56 82 40c15-14 33-6 48-5 15 1 31-3 47-2 35 1 63 11 75 25
           -32-9-37 3-68 1-14-1-30-4-42 1-13 6-24-8-37-3-11 3-13 16-8 34Z
           M70 218c19 38 1 74 11 111l10-23 12 23c-9-37 11-73-4-113Z"
        fill="{dark}" stroke="#686868" stroke-width="4"/>
  <path d="M93 92C67 67 79 43 98 42c17-1 28 6 44 6s26-10 47-8c30 0 46 4 59 18
           M97 92C78 72 85 49 101 49c16 0 28 9 43 8s27-10 43-10c23-1 41 0 56 13
           M102 93C89 76 88 56 103 55s29 10 40 10c18-1 30-12 46-10 27 2 42 0 57 16
           M76 221c16 34 2 70 7 96m0-98c18 38 4 67 12 96m-4-96c17 39 7 65 11 92"
        fill="none" stroke="{light}" stroke-width="3"/>
  <path d="M136 40c-16-5-8-11 14-14 17-3 42-2 55 2 7 4-1 8-15 10
           l-4 26c21 6 43-5 60 6l5 7c-28-5-50 3-67-2-9-3-5-13-15-13-10-1-17 5-27 4Z"
        fill="{dark}" stroke="#686868" stroke-width="3"/>
  <path d="M134 32c22-5 48-5 68-1m-63 7c19-2 41-2 60-3m-59 10c16-3 31-4 47-2
           m-46 9c13-4 31-5 44-3m-44 9c15-3 32-6 43-2m2 4c25 7 41-7 56 5
           m-56 3c23 6 39-5 57 2"
        fill="none" stroke="{light}" stroke-width="2.4"/>
</g>''')


def scudetto(scene):
    scene.elements.append('''
<g transform="translate(473 112)" role="img" aria-label="Italian tricolor shield">
  <defs><clipPath id="finale-shield">
    <path d="M3 4H136V70c0 48-30 104-65 119C35 175 3 119 3 70Z"/>
  </clipPath></defs>
  <path d="M10 10H143V76c0 48-30 104-65 119C42 181 10 125 10 76Z" fill="#717171"/>
  <g clip-path="url(#finale-shield)">
    <path d="M0 0H47V195H0Z" fill="#419600"/>
    <path d="M47 0H91V195H47Z" fill="#fff"/>
    <path d="M91 0H139V195H91Z" fill="#f70000"/>
    <path d="M10 10v60c0 47 26 91 61 114" fill="none" stroke="#354700" stroke-opacity=".35" stroke-width="4"/>
  </g>
  <path d="M3 4H136V70c0 48-30 104-65 119C35 175 3 119 3 70Z"
        fill="none" stroke="#e5ad12" stroke-width="5"/>
  <path d="M5 6H134" stroke="#fff093" stroke-width="2"/>
</g>''')


def final_menu(path, faces, values):
    image = Image.new("RGB", VIEWPORT, FRAME)
    draw, scene = ImageDraw.Draw(image), Scene(faces)
    rect(draw, (0, 0, *VIEWPORT), FRAME, BLACK)
    champion_art(scene, values["ribbonColors"])
    x, y, w, h = values.get("crestBounds", (39, 83, 99, 162))
    crest = ASSETS / "crests" / f"team-{club_ids()[values['champion'].casefold()]:02}.png"
    with Image.open(crest) as source:
        art = source.convert("RGBA")
        art = ImageOps.contain(art.crop(art.getbbox()), (w, h), Image.Resampling.LANCZOS)
    scene.image(art, x + (w - art.width) // 2, y + (h - art.height) // 2)
    scudetto(scene)
    stipple(draw, (288, 35, 331, 37), "#419600", "#0000f7")
    scene.elements.append('<g transform="translate(447 0) scale(1.10 1) translate(-447 0)">')
    scene.text("ALBO D ORO", (307, 43, 280, 20), face="heading", color="#f7db18",
               shadow=BLACK, align="center", tracking=1)
    scene.elements.append("</g>")
    for y, text in ((146, "CAMPIONE DEL"), (168, "CAMPIONATO")):
        scene.text(text, (174, y, 296, 18), face="heading", tracking=.6, align="center")
    for y, label in ((219, "champion"), (263, "city")):
        rect(draw, (174, y, 296, 28), "#f70000")
        caption = values.get("championLabel", values["champion"]) if label == "champion" else values["city"]
        scene.text(caption.upper(), (181, y + 4, 281, 19), face="heading",
                   align="center", shadow=BLACK)
    for x, rank, club in ((15, 2, values["runnerUp"]), (337, 3, values["third"])):
        rect(draw, (x + 2, 346, 281, 67), "#419600")
        rect(draw, (x, 343, 281, 67), WHITE)
        stipple(draw, (x + 52, 345, 227, 21), "#618eb6", "#a6b6cb")
        stipple(draw, (x + 52, 367, 227, 42), "#618eb6", "#0000f7")
        paint_crest(scene, club, (x + 3, 348, 44, 57))
        scene.text(f"{rank}\u00ba CLASSIFICATO", (x + 55, 348, 221, 16), face="heavy",
                   color=BLACK, align="center")
        scene.text(club, (x + 55, 378, 221, 15), face="label", align="center", shadow=BLACK)
    for (x, y, w, h), text, icon in (
        ((36, 432, 123, 28), "Classifica", "table"),
        ((256, 432, 132, 28), "Prossima stagione", "ball"),
        ((500, 432, 118, 28), "Menu principale", "menu"),
    ):
        rect(draw, (x + 2, y + 2, w, h), SHADOW)
        rect(draw, (x, y, w, h), PAPER, BLACK)
        draw.line((x + 1, y + h - 2, x + 1, y + 1, x + w - 2, y + 1), fill=WHITE)
        draw.line((x + 2, y + h - 2, x + w - 2, y + h - 2, x + w - 2, y + 2), fill=SHADOW)
        draw.polygon(((x + 5, y + 3), (x + 28, y + 3), (x + 19, y + 24), (x + 4, y + 24)),
                     fill="#e8a31e" if icon == "menu" else "#00bd30")
        if icon == "ball":
            paint_ball(image, x + 15, y + 13, 17)
        else:
            rect(draw, (x + 8, y + 5, 13, 17), WHITE)
            for dy in range(8, 20, 3):
                draw.line((x + 10, y + dy, x + 18, y + dy), fill=SHADOW)
        scene.text(text, (x + 25, y + 8, w - 30, 10), face="label", color=BLACK,
                   align="right", hotkey=(0, "#ef2000"))
    scene.save(path, image, (0, 0, *VIEWPORT), "Season finale: Albo d'oro")


def final_standings(path, faces, values):
    ids = club_ids()
    clubs, rows, previous, figures = {}, [], {}, {}
    for rank, (name, points, games, wins, draws, losses, gf, ga, change) in enumerate(values["rows"], 1):
        club = ids[name.casefold()]
        require(club not in clubs and 1 <= rank + change <= 18, "Invalid final-table row")
        clubs[club], previous[club], figures[club] = name, rank + change, (points, games)
        rows.append((rank, club, wins, draws, losses, gf, ga))
    require(set(clubs) == set(ids.values()), "Expected all 18 clubs in final standings")
    league = LeagueSnapshot(values["turn"], clubs, [], {}, rows, previous)
    render_standings(path, faces, league, managed_club=ids[league.state["club"].casefold()],
                     figures_by_club=figures, title="Classifica: final standings")


def rollover(path, faces, values, tile):
    bounds = read_json(ASSETS / "visual" / "layout" / "hub.json")["rectangles"]
    image, scene = hub_scene(faces, bounds, tile, values["turn"], day_face="matchday", turn_face="turn")
    mask_disabled(scene, bounds["hub.tile.classifica"])
    scene.save(path, image, (0, 0, *VIEWPORT), "First Hub of the next season")


def playoff_hub(path, faces, values, tile, preflight=None):
    bounds = read_json(ASSETS / "visual" / "layout" / "hub.json")["rectangles"]
    image, scene = hub_scene(faces, bounds, tile, values["turn"], day_face="matchday", turn_face="turn")
    draw = ImageDraw.Draw(image)
    rect(draw, (263, 42, 117, 24), SHADOW)
    rect(draw, (262, 40, 117, 24), GREEN, DARK_GREEN)
    draw.line((262, 40, 377, 40), fill=LIME)
    scene.text("Spareggio", (264, 43, 113, 15), face="label", align="center", shadow=BLACK)
    for role in values["disabledTiles"]:
        mask_disabled(scene, bounds[f"hub.tile.{role}"], color="#004975")
    area = (0, 0, *VIEWPORT)
    if preflight:
        image, scene, area = with_dialog((image, scene, area),
                                         lambda image, scene: lineup_preflight(image, scene, preflight))
    scene.save(path, image, area, "Spareggio: managed fixture")


def match_lineups(path, faces, values, title):
    image = Image.new("RGB", VIEWPORT, BLACK)
    draw, scene = ImageDraw.Draw(image), Scene(faces)
    scene.elements.append('<g transform="translate(167 -7) scale(.49)">')
    menu_wordmark(scene)
    scene.elements.append("</g>")
    scene.elements.append('<g transform="translate(320 0) scale(1.26 1) translate(-320 0)">')
    scene.text(values["stadium"], (206, 162, 228, 12), face="heavy", align="center")
    scene.elements.append("</g>")
    require(len(values["clubs"]) == 2, "Expected two match lineups")
    for club, crest_x, banner_x, number_x, name_x, align in zip(
        values["clubs"], (24, 568), (72, 388), (52, 562), (92, 344), ("left", "right"), strict=True,
    ):
        rect(draw, (crest_x, 92, 48, 65), WHITE)
        paint_crest(scene, club["name"], (crest_x, 92, 48, 65))
        stipple(draw, (banner_x, 123, 180, 34), "#211603", "#4b3009")
        scene.text(club["coach"], (banner_x, 135, 180, 12), face="heavy", align="center", color="#dfdad3")
        require(len(club["lineup"]) == 11, f"Expected 11 players for {club['name']}")
        for slot, name in enumerate(club["lineup"], 1):
            y = 186 + 26 * (slot - 1)
            scene.text(str(slot), (number_x, y, 25, 11), face="heavy", align="right" if align == "left" else "left",
                       color="#929292", fixed_cap_height=True)
            scene.text(name, (name_x, y + 1, 203, 11), face="heavy", align=align, fixed_cap_height=True)
    scene.save(path, image, (0, 0, *VIEWPORT), title)


def playoff_report(path, faces, values, reference, notice=None):
    gate = Gate(values["attendance"], Decimal(values["percentage"]), values["tickets"], values["gate"],
                values["advertisingPercent"], values["advertising"])
    clubs = tuple(Club(**club) for club in values["clubs"])
    report = Report("playoff", "Spareggio", reference, values["stadium"], gate, clubs)

    def overlay(image, scene):
        draw = ImageDraw.Draw(image)
        x, y, w, h = notice["bounds"]
        frame(draw, (x, y, w, h))
        rect(draw, (x + 7, y + 6, w - 14, 17), WHITE)
        stipple(draw, (x + 8, y + 7, w - 16, 16), "#353535", "#626262")
        scene.text("Spareggio", (x + 8, y + 8, w - 16, 12), face="label", align="center", shadow=BLACK)
        copy_left = notice.get("copyLeftInset", 23)
        for i, line in enumerate(notice["lines"]):
            alert_copy(scene, line, x + copy_left, notice["firstLineY"] + 14 * i, w - copy_left - 10, align="left",
                       color="#ef2000")
        button(draw, scene, notice["button"], "Ok")

    render_report(path, faces, report, playoff=True, overlay=overlay if notice else None)


def compare(output, captures, proofs):
    fonts, sections = {}, []
    for key, title, values in proofs:
        reference = values.get("directory", captures) / values["capture"]
        read_verified(reference, values["sha256"])
        with Image.open(reference) as image:
            require(image.size == tuple(VIEWPORT), f"Invalid native capture: {reference}")
        candidate = inline_preview(output / f"finale-{key}.svg", fonts)
        title = html.escape(title)
        caption = html.escape(values.get("provenance", "Original DOS reference"))
        sections.append(f'''<section id="{key}"><h2>{title}</h2><div class="pair">
<figure><figcaption>{caption}</figcaption><img class="native-view"
src="{html.escape(reference.as_uri(), quote=True)}" width="640" height="480" alt="Original: {title}"></figure>
<figure><figcaption>Independent V1 candidate</figcaption>{candidate}</figure></div></section>''')
    (output / "finale-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Campionato Manager V1 - Season finale</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }} .pair {{ display:flex; flex-wrap:wrap; gap:16px }}
img {{ image-rendering:pixelated }} {COMPARE_SCALE_CSS} {"".join(fonts)}
</style>
<h1>Campionato Manager: season finale</h1>
<p>Recorded in the normally started DOS game. Candidate labels, numbers, and controls are drawn
independently; the supplied crests are used instead of DOS artwork. This is not an Android runtime test.</p>
<p>The outright title comes from an unmodified 34-matchday career. The playoff comes from a separate
score-only test save loaded normally in DOS. The penalties comparison uses a separately controlled
run: the debugger retained the simulated 0&ndash;0 by skipping the automatic winning goal.
This shows the original dialog, not an outcome reachable in stock Risultato.</p>
{COMPARE_SCALE_INPUT}
<main>{"".join(sections)}</main>""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("output", "captures", "font-dir", "hub-tiles"):
        parser.add_argument(f"--{name}", type=Path, required=True)
    parser.add_argument("--regular-captures", type=Path, help="Include the pinned regular-match lineups")
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    output.mkdir(parents=True, exist_ok=True)
    fonts = args.font_dir.resolve()
    faces = report_faces(fonts) | {
        "alert-copy": fonts / "rajdhani" / "Rajdhani-Medium.ttf",
    }

    def tile(_identifier, role, _bounds):
        with Image.open(args.hub_tiles / f"{role}.png") as image:
            return image.convert("RGB")

    visual_spec = read_json(SPEC)
    finale = visual_spec["seasonFinale"]
    spec = finale["regularSeason"]
    captures = args.captures.resolve()
    proofs = [
        ("menu", "Outright title: Albo d'oro", spec["finalMenu"]),
        ("standings", "Final Classifica", spec["finalStandings"]),
        ("rollover", "Prossima stagione: new season opens at matchday one", spec["rollover"]),
    ]
    if args.regular_captures:
        regular = visual_spec["regularMatchLineups"]
        title = "Regular match: pre-match lineups"
        match_lineups(output / "finale-regular-lineups.svg", faces, regular, title)
        proofs.insert(0, ("regular-lineups", title, regular | {"directory": args.regular_captures.resolve()}))
    final_menu(output / "finale-menu.svg", faces, spec["finalMenu"])
    final_standings(output / "finale-standings.svg", faces, spec["finalStandings"])
    rollover(output / "finale-rollover.svg", faces, spec["rollover"], tile)
    managed_playoff = finale["managedPlayoff"]
    playoff = managed_playoff.get("observed")
    if playoff:
        hub = playoff["hub"]
        for key, title, variant in (
            ("playoff-hub", "Spareggio: market and finance tiles are disabled", None),
            ("playoff-goalkeeper", "Spareggio: unavailable goalkeeper blocks kickoff", "goalkeeperBlock"),
            ("playoff-preflight", "Spareggio: proceed without unavailable outfield starters", "unavailableStarters"),
        ):
            proof = playoff[key]
            playoff_hub(output / f"finale-{key}.svg", faces, hub, tile,
                        visual_spec["lineupPreflight"][variant] if variant else None)
            proofs.append((key, title, proof))
        lineups = playoff["playoff-lineups"]
        title = "Spareggio: pre-match lineups"
        match_lineups(output / "finale-playoff-lineups.svg", faces, lineups, title)
        proofs.append(("playoff-lineups", title, lineups))
        for key, title, notice in (
            ("playoff-winner", "Spareggio: title notice over the report", playoff["playoff-winner"]),
            ("playoff-report", "Spareggio: final report after acknowledging the notice", None),
        ):
            proof = playoff[key]
            playoff_report(output / f"finale-{key}.svg", faces, playoff["playoff-report"],
                           captures / proof["capture"], notice)
            proofs.append((key, title, proof))
        if penalties := managed_playoff.get("controlledPenalties"):
            key, title = "playoff-penalties", "Spareggio: 5-4 penalties notice (controlled DOS capture)"
            report = playoff["playoff-report"]
            clubs = [club | changes for club, changes in
                     zip(report["clubs"], penalties["clubReportOverrides"], strict=True)]
            playoff_report(output / f"finale-{key}.svg", faces, report | {"clubs": clubs},
                           captures / penalties["capture"], penalties)
            proofs.append((key, title, penalties))
        for key, title, draw in (
            ("playoff-finale", "Albo d'oro after the managed playoff", final_menu),
            ("playoff-standings", "Classifica after the managed playoff", final_standings),
        ):
            proof = playoff[key]
            draw(output / f"finale-{key}.svg", faces, proof)
            proofs.append((key, title, proof))
    compare(output, captures, proofs)


if __name__ == "__main__":
    main()
