#!/usr/bin/env python3
"""Rebuild the final Risultato report from the recorded DOS fixtures."""

import argparse
import html
import os
from dataclasses import dataclass
from decimal import Decimal
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw

from manager_preview_league import league_faces
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, inline_preview
from preview_manager_decisions import bevel
from preview_manager_hub import BLACK, DARK_GREEN, FRAME, GREEN, LIME, PAPER, SHADOW, WHITE, YELLOW
from preview_manager_hub import paint_ball, paint_crest, rect, stipple
from preview_manager_purchase import market_snapshot
from preview_manager_results import results_wordmark
from preview_manager_tactics import with_dialog
from reconstruct_manager_visuals import ASSETS, VIEWPORT, draw_control_frame, require
from verify_manager_career import OPENING_SNAPSHOTS, SNAPSHOTS
from verify_manager_reference import STATES

PITCH_PANEL, LOWER_PANEL = "#869e8a", "#b2c7b6"
TEAM_BLUE, SKY_BLUE, PALE_BLUE = "#2c3c8e", "#6996be", "#aebed3"
RED = "#ef0000"
CARD_MARKS = {"yellow": ((7, YELLOW),), "double-yellow": ((3, YELLOW), (11, YELLOW)), "red": ((7, RED),)}


@dataclass(frozen=True)
class Gate:
    attendance: int
    percentage: Decimal
    tickets: int
    gate: int
    advertising_percent: int
    advertising: int


@dataclass(frozen=True)
class Club:
    name: str
    manager: str
    player: int | None
    score: int
    goals: tuple
    cards: tuple


@dataclass(frozen=True)
class Report:
    key: str
    title: str
    reference: Path
    stadium: str
    gate: Gate
    clubs: tuple


def report_gate(attendance, percentage, ticket_price, board_price):
    sold = Decimal(attendance) * percentage / 100
    return Gate(attendance, percentage, int(sold), int(sold * ticket_price), 100, board_price * 30)


def recorded_report(source, snapshots, key, title, reference, teams, attendance, percentage, goals, cards):
    (schedule, clubs, _), projected = market_snapshot(source, snapshots, key)
    home = teams[0]
    _, _, *scores = next(match for match in schedule[:9] if match[:2] == teams)
    require(scores == [len(side) for side in goals], f"Report goals do not match {key}")
    managers = {manager["team_word_1"]: (manager["manager_id"] + 1, manager["name"])
                for manager in projected["managers"] if manager["name"]}
    sides = []
    for club, score, scorers, booked in zip(teams, scores, goals, cards, strict=True):
        data = projected["teams"][club]
        roster = {p["surname"].replace("K\u00f7hler", "K\u00f6hler") for p in data["players"]}
        require(all(name in roster and 0 < minute <= 90 for name, minute, *_ in (*scorers, *booked)),
                f"Report event outside the pinned roster for {data['short_name']}")
        player, name = managers.get(club, (None, "COMPUTER"))
        sides.append(Club(data["short_name"], name, player, score, scorers, booked))
    account = clubs[home][0]
    gate = report_gate(attendance, Decimal(percentage), account[6], account[7])
    return Report(reference.stem, title, reference, projected["teams"][home]["stadium_name"],
                  gate, tuple(sides))


def comparisons(stock_reference, replay):
    caps = replay / "captures"
    stock = recorded_report(
        stock_reference / "states", STATES, "after-round", "Brescia vs Juventus: six goals and a CPU home side",
        stock_reference / "captures" / "74-direct-result-report.png", (16, 1), 23270, "100",
        ((("Adani", 39), ("Cadete", 54), ("Corini", 62)), (("Di Livio", 39), ("Conte", 54), ("Tacchinardi", 69))),
        ((("Ballotta", 15, "yellow"),), (("Ferrara", 17, "double-yellow"), ("K\u00f6hler", 22, "yellow"),
                                        ("Paulo Sousa", 33, "yellow"), ("Tacchinardi", 28, "yellow"))),
    )
    export = (replay / "engine-match.tsv").read_text(encoding="ascii").splitlines()
    gate_fields = next(line.split("\t")[1:] for line in export if line.startswith("gate-report\t"))
    require(tuple(map(int, gate_fields)) == (stock.gate.attendance, stock.gate.percentage, stock.gate.gate,
                                             stock.gate.advertising_percent, stock.gate.advertising),
            "Brescia receipts differ from the stock gate export")
    standard = recorded_report(
        replay, OPENING_SNAPSHOTS, "opening-after", "Bari vs Lazio: two managers and a sending-off",
        caps / "f-two-human-final-report.png", (15, 3), 59000, "100",
        ((("Protti", 34),), (("Boksic", 40), ("Winter", 46), ("Signori", 58))),
        ((), (("Negro", 17, "yellow"), ("Cravero", 22, "red"))),
    )
    priced = recorded_report(
        replay, OPENING_SNAPSHOTS, "opening-variant-after", "Bari vs Lazio: edited ticket and advertising prices",
        caps / "f-variant-final-report.png", (15, 3), 59000, "100",
        ((("Protti", 32),), (("Chamot", 31),)),
        ((("Fontana", 24, "yellow"), ("Manighetti", 15, "yellow"), ("Tovalieri", 25, "yellow")),
         (("Marchegiani", 23, "yellow"), ("Favalli", 16, "yellow"), ("Winter", 29, "yellow"))),
    )
    inter = recorded_report(
        replay, SNAPSHOTS, "next-round", "Torino vs Inter: partial ticket sales and an empty scoring list",
        caps / "inter-report.png", (7, 12), 71012, "96",
        ((("Scienza", 34), ("Rizzitelli", 44)), ()),
        ((), (("Pagliuca", 14, "red"), ("Bergkamp", 19, "yellow"))),
    )
    require(inter.gate.tickets == 68171 and inter.gate.gate == 1_704_288_000,
            "Torino's gate must use the fractional paid attendance before display rounding")
    return stock, standard, priced, inter


def number(value):
    return f"{value:,}".replace(",", ".")


def statistics(draw, scene, report):
    gate = report.gate
    left = (("STADIO", report.stadium), ("PUBBLICO", f"{number(gate.attendance)} spettatori"),
            ("BIGLIETTI", f"{number(gate.tickets)} spettatori"))
    right = (("INCASSO", f"L. {number(gate.gate)}"), ("CARTELLONI PUBBLIC.", f"{gate.advertising_percent:.1f}%"),
             ("INCASSO CARTELLONI", f"L. {number(gate.advertising)}"))
    for x, width, label_width, rows in ((19, 280, 80, left), (341, 278, 136, right)):
        for i, (label, value) in enumerate(rows):
            y = 55 + i * 22
            rect(draw, (x, y, width, 17), WHITE, BLACK)
            rect(draw, (x, y, label_width, 17), (PALE_BLUE if i == 2 else SKY_BLUE), BLACK)
            if i == 1:
                stipple(draw, (x + 1, y + 1, label_width - 2, 15), SKY_BLUE, PALE_BLUE)
            scene.text(label, (x + 6, y + 4, label_width - 9, 9), face="tile", color=BLACK)
            numeric = label != "STADIO"
            scene.text(value, (x + label_width + 5, y + 4, width - label_width - 9, 8 if numeric else 9),
                       face="report_figure" if numeric else "position", color=BLACK, fixed_cap_height=numeric)
    rect(draw, (260, 99, 39, 17), PAPER, BLACK)
    scene.text(f"{gate.percentage:.1f}%", (262, 104, 35, 7), face="report_figure", color=BLACK,
               align="center", fixed_cap_height=True)


def club_banner(draw, scene, club, side):
    home = side == 0
    crest_x, team_x, score_x = (2, 52, 267) if home else (588, 374, 322)
    rect(draw, (crest_x, 141, 48, 65), WHITE)
    paint_crest(scene, club.name, (crest_x, 141, 48, 65))
    rect(draw, (team_x, 141, 214, 22), TEAM_BLUE)
    rect(draw, (team_x, 163, 214, 20), BLACK)
    manager_x = 52 if home else 322
    stipple(draw, (manager_x, 183, 266, 24), TEAM_BLUE, "#0000ff")
    align = "left" if home else "right"
    scene.text(club.name.upper(), (team_x + 6, 144, 203, 15), face="label", color=PALE_BLUE,
               align=align, shadow=BLACK)
    if club.player is not None:
        scene.text(f"PLAYER {club.player}", (team_x + 7, 169, 202, 9), face="label", color=PALE_BLUE, align=align,
                   emphasis=(7, 8, RED))
    scene.text(club.manager, (manager_x + 3, 188, 260, 14), face="label", align="center", shadow=BLACK)
    rect(draw, (score_x, 141, 51, 41), FRAME)
    rect(draw, (score_x + 2, 143, 47, 37), BLACK, PAPER)
    stipple(draw, (score_x + 5, 146, 41, 31), BLACK, RED)
    scene.text(str(club.score), (score_x + 5, 152, 41, 14), face="score", align="center", shadow=BLACK)


def scroll_arrow(draw, x, y, direction):
    bevel(draw, (x, y, 15, 16), PAPER, SHADOW)
    cx = x + 7
    offsets = ((0, -5), (5, 0), (2, 0), (2, 4), (-2, 4), (-2, 0), (-5, 0))
    draw.polygon([(cx + dx, y + 8 + direction * dy) for dx, dy in offsets], fill=BLACK)


def card_illustration(scene, x, y):
    scene.elements.append(f'''<g transform="translate({x} {y})">
<path d="M2 5 13 0 20 18 9 23z" fill="{YELLOW}"/>
<path d="M22 0 33 4 27 22 16 18z" fill="{RED}"/>
<path d="m9 23 11-5m-4 0 11 4" stroke="{SHADOW}" fill="none"/></g>''')


def event_table(viewport, draw, scene, x, width, events, cards=False):
    title, fill, accent = ("Cartellini", TEAM_BLUE, SKY_BLUE) if cards else ("Reti", DARK_GREEN, GREEN)
    names = width - 49
    minutes = x + names
    scroll = minutes + 32
    rect(draw, (x + 2, 234, width, 126), DARK_GREEN)
    rect(draw, (x, 232, width, 126), BLACK)
    rect(draw, (x + 1, 233, names - 1, 16), fill)
    stipple(draw, (minutes + 1, 233, 31, 16), fill, accent)
    scene.text(title, (x + 34, 236, names - 34, 10), face="label", align="center", shadow=BLACK)
    scene.text("min.", (minutes + 2, 236, 29, 10), face="label", align="center", shadow=BLACK)
    if cards:
        card_illustration(scene, x + 1, 223)
    else:
        paint_ball(viewport, x + 15, 234, 24)
    scroll_arrow(draw, scroll + 1, 233, 1)
    scroll_arrow(draw, scroll + 1, 341, -1)
    for i in range(9):
        y = 250 + i * 12
        rect(draw, (x + 1, y, names - 1, 11), PAPER)
        rect(draw, (minutes + 1, y, 31, 11), WHITE)
        if i >= len(events):
            continue
        name, minute, *marks = events[i]
        inset = 19 if cards else 2
        if cards:
            for offset, color in CARD_MARKS[marks[0]]:
                rect(draw, (x + offset, y + 1, 7, 9), color, BLACK)
        scene.text(name, (x + inset, y + 1, names - inset - 2, 8), face="position", color=BLACK,
                   fixed_cap_height=True)
        scene.text(str(minute), (minutes + 1, y + 2, 31, 8), face="report_figure", color=BLACK, align="center",
                   fixed_cap_height=True)


def render(path, faces, report, *, playoff=False, overlay=None):
    viewport = Image.new("RGB", VIEWPORT, WHITE)
    draw, scene = ImageDraw.Draw(viewport), Scene(faces)
    rect(draw, (1, 1, 638, 478), FRAME, BLACK)
    rect(draw, (2, 11, 636, 24), GREEN)
    rect(draw, (2, 11, 636, 1), LIME)
    heading = (165, 16, 248, 13) if playoff else (214, 16, 248, 13)
    scene.text("FINE DELLA PARTITA", heading, face="heading", tracking=0.8, shadow=DARK_GREEN)
    if playoff:
        scene.text("(Spareggio)", (392, 16, 94, 15), face="label")
    rect(draw, (1, 45, 638, 94), PITCH_PANEL, BLACK)
    rect(draw, (2, 46, 636, 1), LOWER_PANEL)
    rect(draw, (2, 129, 636, 1), BLACK)
    rect(draw, (2, 130, 636, 8), FRAME)
    statistics(draw, scene, report)
    for side, (club, x) in enumerate(zip(report.clubs, (1, 321), strict=True)):
        rect(draw, (x, 140, 318, 286), PITCH_PANEL, BLACK)
        rect(draw, (x + 1, 378, 316, 47), LOWER_PANEL)
        rect(draw, (x + 1, 377, 316, 1), PAPER)
        club_banner(draw, scene, club, side)
        rect(draw, (x, 207, 318, 1), BLACK)
    home, away = report.clubs
    event_table(viewport, draw, scene, 7, 159, home.cards, cards=True)
    event_table(viewport, draw, scene, 173, 140, home.goals)
    event_table(viewport, draw, scene, 328, 140, away.goals)
    event_table(viewport, draw, scene, 474, 159, away.cards, cards=True)
    rect(draw, (1, 426, 638, 1), WHITE)
    results_wordmark(viewport, scene, offset=(-19, 363))
    button = draw_control_frame(74, 30, PAPER, SHADOW)
    viewport.paste(button, (542, 440), button)
    draw.polygon(((548, 443), (571, 443), (562, 463), (546, 463)), fill=GREEN)
    draw.polygon(((551, 448), (558, 448), (558, 444), (566, 451), (558, 458), (558, 454), (551, 454)), fill=WHITE)
    scene.text("Continua", (555, 448, 53, 9), face="label", color=BLACK, align="center", hotkey=(0, RED))
    area = (0, 0, *VIEWPORT)
    if overlay:
        viewport, scene, area = with_dialog((viewport, scene, area), overlay)
    scene.save(path, viewport, area, f"Risultato: {report.title}")


def compare(output, reports):
    fonts, sections = {}, []
    for report in reports:
        with Image.open(report.reference) as image:
            require(image.size == tuple(VIEWPORT), f"Invalid native capture: {report.reference}")
        source = quote(Path(os.path.relpath(report.reference, output)).as_posix(), safe="/")
        candidate = inline_preview(output / f"report-{report.key}.svg", fonts)
        title = html.escape(report.title)
        sections.append(f"""
<section><h2>{title}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{source}" width="640" height="480" alt="Original: {title}"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate}</figure>
</div></section>""")
    (output / "risultato-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Risultato V1 - Final match report</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Risultato: final match report</h1>
<p>Scores, managers, and prices use the pinned saves. Attendance and the exact scorer and card lists follow
the recorded DOS reports, not a separate simulation. Mouse cursors and hover tooltips in the references are
not part of the touch design. Scrolling, Continua, and Android touch are not tested by this proof.</p>
{COMPARE_SCALE_INPUT}
<main>{"".join(sections)}</main>
</html>
""", encoding="utf-8")


def report_faces(directory):
    fonts = Path(directory).resolve()
    return league_faces(fonts) | {
        "report_figure": fonts / "chakrapetch" / "ChakraPetch-Regular.ttf",
        "wordmark": fonts / "barlowcondensed" / "BarlowCondensed-BlackItalic.ttf",
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--stock-reference", type=Path, required=True)
    parser.add_argument("--replay", type=Path, required=True)
    parser.add_argument("--font-dir", type=Path, required=True)
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    reports = comparisons(args.stock_reference.resolve(), args.replay.resolve())
    faces = report_faces(args.font_dir)
    output.mkdir(parents=True, exist_ok=True)
    for report in reports:
        render(output / f"report-{report.key}.svg", faces, report)
    compare(output, reports)


if __name__ == "__main__":
    main()
