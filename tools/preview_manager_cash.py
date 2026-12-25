#!/usr/bin/env python3
"""Rebuild two observed V1 Cassa reports from verified Manager evidence."""

import argparse
import html
import os
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw

from manager_preview_league import MANAGED_CLUB, league_faces, recorded_league
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, inline_preview
from preview_manager_hub import BLACK, DARK_GREEN, FRAME, GREEN, LIME, PAPER, SHADOW, WHITE, YELLOW
from preview_manager_hub import header, paint_crest, rect
from preview_manager_results import results_wordmark
from preview_manager_tactics import sprite
from reconstruct_manager_visuals import ASSETS, MANIFEST, VIEWPORT, read_json, require
from verify_manager_reference import ARCHIVE_PREFIX, STATES, project_fixture, read_verified

INDIGO, ACCOUNT_BLUE, DIVIDER = "#304186", "#3861aa", "#5579b2"
PALE_BLUE, CASH_BLUE, RED = "#aebed3", "#6996be", "#ff0000"
TITLE = "RESOCONTO DI CASSA SETTIMANALE"
INCOME = ("BIGLIETTI E ABBONAM.", "PUBBLICITA'", "TRASMISSIONE TV", None, "VENDITA GIOCATORI")
EXPENSES = ("SPESE GENERALI", "PREMI", "INTERESSI", "RESTITUZIONE CREDITO", "ACQUISTO GIOCATORI")


@dataclass(frozen=True)
class CashProof:
    key: str
    title: str
    reference: Path
    club: str
    manager: str
    previous_cash: float
    operating_expense: float
    reported_cash: float
    tickets: int = 0
    advertising: int = 0
    television: int = 0

    @property
    def income(self):
        return self.tickets, self.advertising, self.television, None, 0


def stock_account(reference, name):
    offset, sha = STATES[name]
    payload = read_verified(reference / "states" / f"{name}.liga", sha, skip=ARCHIVE_PREFIX)
    return project_fixture(payload, offset)["teams"][MANAGED_CLUB]["fixed"]


def recorded_reports(league, stock_reference, stock_capture, replay):
    juve_before, juve_after = (stock_account(stock_reference, name)["double_fields"]
                              for name in ("after-reload", "after-round"))
    prior = juve_before["team_0x100"]
    reconciled = juve_after["team_0x100"]
    require(prior == juve_after["team_0x108"], "Unexpected Juventus opening cash")
    require(juve_before["team_0x110"] == juve_after["team_0x110"] == 0, "Expected no Juventus credit")
    # The stock screen retains the TV line after the save balance has reconciled it out.
    television = 850_000_000
    juve = CashProof("juventus", "Juventus: away match and TV rights", stock_capture,
                     league.state["home"], league.state["manager"], prior, prior - reconciled,
                     reconciled + television, television=television)

    prefix = "account\topening-variant-after\t15\t"
    records = [line.removeprefix(prefix).split("\t") for line in
               (replay / "engine-career.tsv").read_text(encoding="ascii").splitlines() if line.startswith(prefix)]
    require(len(records) == 1, "Expected one Bari account after the priced opening match")
    _, cash, prior, credit, _, _, ticket_price, board_price, win, draw, sold, bought, _ = map(float, records[0])
    require(not any((credit, win, draw, sold, bought)), "Unexpected additional Bari ledger entries")
    # The pinned match report shows 59,000 paid admissions and 100% of the 30 boards sold.
    tickets, advertising = 59_000 * int(ticket_price), 30 * int(board_price)
    bari = CashProof("bari", "Bari: home gate and advertising", replay / "captures" / "f-home-weekly-cash.png",
                     league.state["away"], "bar", prior, prior + tickets + advertising - cash,
                     cash, tickets=tickets, advertising=advertising)
    return juve, bari


def frame(draw, bounds, *, shadow=4):
    x, y, w, h = bounds
    rect(draw, (x + shadow, y + shadow, w, h), SHADOW)
    rect(draw, bounds, BLACK)
    rect(draw, (x + 1, y + 1, w - 2, h - 2), WHITE)
    rect(draw, (x + 2, y + 2, w - 4, h - 4), BLACK)


def amount(scene, value, bounds, *, color=BLACK, large=False, prefix=""):
    text = prefix + f"{int(value):,}".replace(",", ".")
    scene.text(text, bounds, face="heavy" if large else "score", color=color, align="center",
               fixed_cap_height=True, tracking=0 if large else 0.43)


def identity_and_opening(draw, scene, proof):
    rect(draw, (56, 92, 52, 68), SHADOW)
    rect(draw, (54, 90, 52, 68), WHITE)
    paint_crest(scene, proof.club, (54, 90, 52, 68))
    rect(draw, (119, 111, 168, 17), BLACK)
    rect(draw, (119, 128, 168, 17), WHITE)
    scene.text(proof.manager, (119, 115, 168, 9), face="label", color=PALE_BLUE, align="center")
    scene.text(proof.club, (119, 133, 168, 9), face="label", color=BLACK, align="center")
    for y, label, value in ((98, "CASSA PRECEDENTE", proof.previous_cash), (130, "CREDITO PRECEDENTE", 0)):
        frame(draw, (318, y, 296, 25), shadow=3)
        rect(draw, (321, y + 3, 159, 19), ACCOUNT_BLUE)
        rect(draw, (480, y + 3, 131, 19), WHITE)
        scene.text(label, (324, y + 8, 151, 9), tracking=0.15)
        amount(scene, value, (480, y + 8, 131, 9))


def ledger(draw, scene, proof):
    frame(draw, (21, 170, 593, 168))
    rect(draw, (317, 172, 1, 164), WHITE)
    rows = (193, 213, 237, 257, 281)
    for left, title, labels, values, tint in (
        (24, "ENTRATE", INCOME, proof.income, BLACK),
        (319, "USCITE", EXPENSES, (proof.operating_expense, 0, 0, 0, 0), RED),
    ):
        rect(draw, (left, 173, 292, 19), GREEN)
        rect(draw, (left, 173, 292, 1), LIME)
        rect(draw, (left, 191, 292, 1), DARK_GREEN)
        scene.text(title, (left, 175, 292, 14), face="label", align="center", color=YELLOW, shadow=BLACK)
        for y, label, value in zip(rows, labels, values):
            rect(draw, (left, y, 292, 19), PAPER)
            if label is not None:
                scene.text(label, (left + 2, y + 5, 148, 9), color=BLACK, align="right",
                           fixed_cap_height=True)
                rect(draw, (left + 160, y + 3, 126, 13), WHITE)
                amount(scene, value, (left + 160, y + 5, 126, 9), color=tint,
                       prefix="L " if label == "TRASMISSIONE TV" and value else "")
        for y, height, color in ((233, 3, DIVIDER), (277, 3, DIVIDER), (301, 8, INDIGO)):
            rect(draw, (left, y, 292, height), color)
        rect(draw, (left, 310, 292, 25), PALE_BLUE)
        scene.text("TOTALE", (left + 28, 315, 79, 14), face="label", align="center")
        rect(draw, (left + 107, 314, 179, 18), CASH_BLUE if tint == BLACK else WHITE)
        amount(scene, sum(value for value in values if value is not None), (left + 107, 316, 179, 14),
               color=tint, large=True)


def balance(draw, scene, proof):
    frame(draw, (145, 351, 340, 92))
    scene.text("BILANCIO", (148, 357, 334, 14), face="label", align="center")
    for label, y, height, panel, well, width, value in (
        ("DISPONIBILITA'", 374, 25, WHITE, PAPER, 174, proof.reported_cash),
        ("CREDITO", 401, 19, CASH_BLUE, PALE_BLUE, 123, 0),
        ("CASSA", 421, 19, PALE_BLUE, WHITE, 123, proof.reported_cash),
    ):
        large = height == 25
        h = 14 if large else 9
        text_y = y + 5
        rect(draw, (148, y, 334, height), panel)
        rect(draw, (305, y + 3, width, 18 if large else 13), well)
        scene.text(label, (156, text_y, 136, h), align="right",
                   face="label" if large else "bold", color=FRAME if large else BLACK)
        amount(scene, value, (305, text_y, width, h), large=large)


def render(path, faces, state, proof, back):
    viewport = Image.new("RGB", VIEWPORT, WHITE)
    draw = ImageDraw.Draw(viewport)
    scene = Scene(faces)
    rect(draw, (1, 1, 638, 478), FRAME, BLACK)
    header(viewport, scene, state, day_face="matchday")
    rect(draw, (2, 60, 636, 18), INDIGO)
    scene.text(TITLE, (107, 63, 445, 12), face="heading", tracking=0.75, shadow=BLACK)
    identity_and_opening(draw, scene, proof)
    ledger(draw, scene, proof)
    balance(draw, scene, proof)
    results_wordmark(viewport, scene, offset=(-16, 355))
    viewport.paste(back, (542, 430), back)
    scene.text("Ritorna", (566, 438, 43, 9), face="label", color=BLACK,
               align="center", hotkey=(0, RED))
    scene.save(path, viewport, (0, 0, *VIEWPORT), f"Cassa: {proof.title}")


def compare(output, reports):
    fonts, sections = {}, []
    for proof in reports:
        with Image.open(proof.reference) as image:
            require(image.size == tuple(VIEWPORT), f"Invalid native capture: {proof.reference}")
        source = quote(Path(os.path.relpath(proof.reference, output)).as_posix(), safe="/")
        candidate = inline_preview(output / f"cassa-{proof.key}.svg", fonts)
        label = html.escape(proof.title)
        sections.append(f"""
<section><h2>{label}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{source}" width="640" height="480" alt="Original: {label}"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate}</figure>
</div></section>""")
    (output / "cassa-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Cassa V1 - Screen comparison</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Cassa: weekly cash report</h1>
<p>Both reports use live SVG text. Juventus includes the television credit displayed by Cassa,
even though the reconciled save balance excludes it. Bari shows gate and advertising receipts
after a home match. Ritorna is a visual preview only.</p>
{COMPARE_SCALE_INPUT}
<main>{"".join(sections)}</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--fixture", type=Path, required=True, help="Verified engine-match.tsv export")
    parser.add_argument("--stock-reference", type=Path, required=True, help="Pinned stock saves directory root")
    parser.add_argument("--stock-capture", type=Path, required=True, help="Stock Juventus Cassa capture")
    parser.add_argument("--replay", type=Path, required=True, help="Two-manager fixture and captures directory")
    parser.add_argument("--font-dir", type=Path, required=True)
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    league = recorded_league(args.fixture)
    reports = recorded_reports(league, args.stock_reference, args.stock_capture.resolve(), args.replay.resolve())
    fonts = args.font_dir.resolve()
    faces = league_faces(fonts) | {"wordmark": fonts / "barlowcondensed" / "BarlowCondensed-BlackItalic.ttf"}
    resources = {r["id"]: r for r in read_json(ASSETS / MANIFEST)["resources"]}
    back = sprite(ASSETS, resources, "tattiche.control.900.primary")
    output.mkdir(parents=True, exist_ok=True)
    for proof in reports:
        render(output / f"cassa-{proof.key}.svg", faces, league.state, proof, back)
    compare(output, reports)


if __name__ == "__main__":
    main()
