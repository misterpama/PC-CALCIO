#!/usr/bin/env python3
"""Rebuild observed Decisioni screens as independent art and live SVG text."""

import argparse
import html
import os
from collections import Counter
from dataclasses import dataclass, replace
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw, ImageOps

from manager_preview_league import MANAGED_CLUB, league_faces, recorded_league
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, inline_preview
from preview_manager_cash import ACCOUNT_BLUE, CASH_BLUE, INDIGO, PALE_BLUE, RED, amount, frame, stock_account
from preview_manager_finance_art import cash_stacks, perimeter_board, ticket
from preview_manager_hub import BLACK, DARK_GREEN, FRAME, GREEN, PAPER, SHADOW, WHITE, YELLOW
from preview_manager_hub import header, paint_crest, rect, stipple
from preview_manager_results import results_wordmark
from preview_manager_tactics import sprite
from reconstruct_manager_visuals import ASSETS, MANIFEST, VIEWPORT, read_json, require

TITLE = "DECISIONI ECONOMICHE"
BLUE = "#0000ff"
PORTRAIT_SIZE = (31, 41)


@dataclass(frozen=True)
class Account:
    cash: float
    credit: float
    weeks: int
    tickets: int
    advertising: int
    position: int
    win: float = 0
    draw: float = 0


@dataclass(frozen=True)
class Side:
    club: str
    manager: str
    position: int


@dataclass(frozen=True)
class DecisionProof:
    key: str
    title: str
    reference: Path
    day: int
    home: Side
    away: Side
    home_turn: bool
    account: Account
    bonuses: tuple = (0, 0)

    @property
    def managed(self):
        return self.home if self.home_turn else self.away


def recorded_decisions(league, stock_reference, stock_capture, replay):
    fixed = stock_account(stock_reference, "after-round")
    values = fixed["double_fields"]
    ranks = {club: rank for rank, club, *_ in league.standings}
    juve = Account(values["team_0x100"], values["team_0x110"], 1,
                   int(values["team_0x140"]), int(values["team_0x128"]), ranks[MANAGED_CLUB])
    require(juve.credit == 0, "The pinned Juventus decision screen has no credit")
    stock = DecisionProof("juventus", "Juventus: reconciled funds and home prices", stock_capture,
                          league.state["day"], Side(league.state["home"], league.state["manager"], juve.position),
                          Side(league.state["away"], "COMPUTER", ranks[15]), True, juve)

    fixtures, accounts, played = [], {}, Counter()
    for line in (replay / "engine-career.tsv").read_text(encoding="ascii").splitlines():
        tag, *fields = line.split("\t")
        if tag == "fixture":
            fixtures.append(tuple(map(int, fields)))
        elif tag == "score":
            played[fields[0]] += 1
        elif tag == "account":
            snapshot, club, _, cash, _, credit, weeks, _, tickets, advertising, win, draw, _, _, rank = fields
            accounts[snapshot, int(club)] = Account(float(cash), float(credit), int(weeks), int(tickets),
                                                    int(advertising), int(rank) + 1, float(win), float(draw))

    def replay_case(snapshot, key, title, capture, managers, turn_club):
        day, home, away = fixtures[played[snapshot]]
        require(turn_club in (home, away), f"Unexpected managed turn for {snapshot}")
        sides = (Side(league.clubs[club], manager, accounts[snapshot, club].position)
                 for club, manager in zip((home, away), managers))
        return DecisionProof(key, title, replay / "captures" / capture, day, *sides,
                             home == turn_club, accounts[snapshot, turn_club])

    bari = replay_case("opening-home", "bari", "Bari: both clubs have human managers",
                       "f-home-decision-controls.png", ("bar", "laz"), 15)
    away = replay_case("credit", "inter-away", "Inter away: credit and bonuses, no price edits",
                       "decisioni-changes.png", ("COMPUTER", "bre"), 12)
    home = replay_case("unsaved-price-draft", "inter-home", "Inter home: draft prices, reset bonuses",
                       "home-prices-edited.png", ("bre", "COMPUTER"), 12)
    require(not away.home_turn and home.home_turn and bari.home_turn, "Unexpected replay home/away roles")
    submitted = accounts["next-round", 12]
    away = replace(away, bonuses=(submitted.win, submitted.draw))
    # The capture records one increase of each price; the matching save retains the base prices.
    home = replace(home, account=replace(home.account, tickets=home.account.tickets + 5_000,
                                        advertising=home.account.advertising + 500_000))
    return stock, bari, away, home


def label(scene, text, bounds, *, color=WHITE, face="bold"):
    scene.text(text, bounds, face=face, color=color, align="center", fixed_cap_height=True)


def block_text(scene, lines, bounds, *, face="bold"):
    x, y, w, h = bounds
    top = y + (h - (12 * len(lines) - 3)) // 2
    for i, text in enumerate(lines):
        label(scene, text, (x + 1, top + i * 12, w - 2, 9), face=face)


def bevel(draw, bounds, fill, shade=FRAME):
    x, y, w, h = bounds
    rect(draw, bounds, shade)
    rect(draw, (x, y, w - 1, h - 1), WHITE)
    rect(draw, (x + 2, y + 2, w - 4, h - 4), fill)


def arrow(draw, bounds, direction, *, small=False):
    x, y, w, h = bounds
    bevel(draw, bounds, PALE_BLUE if small else PAPER, CASH_BLUE if small else FRAME)
    cx, cy = x + w // 2, y + (h - 1) // 2
    head, stem = (6, 2) if small else (11, 5)
    shape = ((0, -5), (head, 0), (stem, 0), (stem, 4), (-stem, 4), (-stem, 0), (-head, 0))
    draw.polygon([(cx + u, cy + direction * v) for u, v in shape], fill=BLACK)


def step_readout(draw, scene, x, y, text, *, fill, color, face="label", height=13):
    rect(draw, (x, y, 104, 24), fill)
    if text is not None:
        label(scene, text, (x + 1, y + 5, 102, height), color=color, face=face)
    for offset, direction in ((0, 1), (53, -1)):
        arrow(draw, (x + offset, y + 25, 51, 16), direction)


def mask_disabled(scene, bounds, *, phase=0, color="#000000"):
    x, y, w, h = bounds
    mask = Image.new("RGBA", (w, h))
    draw = ImageDraw.Draw(mask)
    for line in range(h):
        draw.point([(column, line) for column in range((x + y + line + phase) % 2, w, 2)],
                   fill=color)
    scene.image(mask, x, y)


def identity_and_credit(draw, scene, proof):
    rect(draw, (56, 92, 52, 68), SHADOW)
    rect(draw, (54, 90, 52, 68), WHITE)
    paint_crest(scene, proof.managed.club, (54, 90, 52, 68))
    for y, fill, text, color in ((119, BLACK, proof.managed.manager, PALE_BLUE),
                                 (136, WHITE, proof.managed.club, BLACK)):
        rect(draw, (110, y, 168, 17), fill)
        label(scene, text, (110, y + 4, 168, 9), color=color, face="label")

    frame(draw, (345, 93, 258, 25), shadow=3)
    frame(draw, (345, 127, 258, 44), shadow=3)
    for y, title, value, tint in ((96, "DISPONIBILITA'", proof.account.cash, BLACK),
                                  (130, "CREDITO ATTUALE", proof.account.credit, RED)):
        rect(draw, (348, y, 123, 19), ACCOUNT_BLUE)
        rect(draw, (471, y, 129, 19), WHITE)
        scene.text(title, (360, y + 5, 110, 9), face="label", fixed_cap_height=True)
        amount(scene, value, (471, y + 5, 129, 9), color=tint)
    rect(draw, (348, 150, 103, 18), PAPER)
    rect(draw, (480, 150, 92, 18), GREEN)
    label(scene, "DA RESTITUIRE", (348, 155, 102, 9), color=BLACK)
    label(scene, f"{proof.account.weeks} SETTIMANE", (480, 155, 92, 9))
    for x, direction in ((452, 1), (573, -1)):
        arrow(draw, (x, 150, 27, 18), direction, small=True)


def prices(draw, scene, proof):
    for x in (16, 331):
        rect(draw, (x + 3, 202, 290, 43), SHADOW)
        rect(draw, (x, 199, 290, 43), BLACK)
    rect(draw, (17, 200, 67, 41), PALE_BLUE)
    ticket(draw, scene, 17, 189)
    perimeter_board(draw, scene, 526, 200)

    fill = DARK_GREEN if proof.home_turn else ACCOUNT_BLUE
    for caption_bounds, control, title, value in (
        ((85, 200, 115, 41), 201, ("PREZZO DEI", "BIGLIETTI"), proof.account.tickets),
        ((437, 200, 88, 41), 332, ("PREZZO PER", "CARTELLO", "PUBBLICITARIO"), proof.account.advertising),
    ):
        rect(draw, caption_bounds, INDIGO)
        block_text(scene, title, caption_bounds, face="label")
        price = f"L. {value:,}".replace(",", ".") if proof.home_turn else None
        step_readout(draw, scene, control, 200, price, fill=fill, color=WHITE)
    if not proof.home_turn:
        for bounds in ((85, 200, 220, 41), (332, 200, 193, 41)):
            mask_disabled(scene, bounds)


def adjust_credit(draw, scene):
    for x, art, label_x, control_x, increase, title in (
        (16, 17, 85, 201, True, ("AUMENTARE IL", "CREDITO DI")),
        (331, 553, 437, 332, False, ("RIDURRE IL", "CREDITO DI")),
    ):
        rect(draw, (x + 3, 268, 290, 43), SHADOW)
        rect(draw, (x, 265, 290, 43), BLACK)
        rect(draw, (art, 266, 67, 41), PALE_BLUE)
        cash_stacks(scene, art, 266, increase)
        bounds = (label_x, 266, 115, 41)
        rect(draw, bounds, INDIGO)
        block_text(scene, title, bounds)
        step_readout(draw, scene, control_x, 266, "0 ml.", fill=WHITE, color=RED, face="heavy", height=14)
        rect(draw, (control_x + 2, 309, 105, 20), SHADOW)
        rect(draw, (control_x - 1, 307, 106, 19), BLACK)
        bevel(draw, (control_x, 308, 104, 17), PAPER)
        scene.text("OK", (control_x + 2, 310, 100, 12), face="heading", color=BLACK,
                   align="center", tracking=3.5)


def bonuses(draw, scene, values, portrait):
    rect(draw, (67, 346, 499, 43), SHADOW)
    rect(draw, (64, 343, 499, 43), BLACK)
    scene.image(portrait, 298, 344, logical_size=PORTRAIT_SIZE if portrait.size != PORTRAIT_SIZE else None)
    for control, x, outcome, value in zip((65, 458), (170, 330), ("DI VITTORIA", "DI PAREGGIO"), values):
        rect(draw, (x, 344, 127, 41), INDIGO)
        rect(draw, (x, 372, 127, 9), ACCOUNT_BLUE)
        block_text(scene, ("PREMI SQUADRA", "IN CASO", outcome), (x, 344, 127, 41))
        step_readout(draw, scene, control, 344, f"{int(value / 1_000_000)} ml.",
                     fill=WHITE, color=BLUE, face="heavy", height=14)


def comparison_table(draw, scene, proof):
    rect(draw, (183, 412, 267, 58), SHADOW)
    rect(draw, (182, 411, 267, 58), BLACK)
    for x, side, title in ((183, proof.home, "IN CASA"), (316, proof.away, "OSPITE")):
        for y, h, fill, text, color in (
            (412, 13, INDIGO, title, WHITE), (426, 14, DARK_GREEN, side.club, YELLOW),
            (441, 13, BLACK, side.manager, WHITE), (455, 13, WHITE, f"POSIZIONE: {side.position}", SHADOW),
        ):
            rect(draw, (x, y, 132, h), fill)
            label(scene, text, (x + 2, y + 2, 128, 9),
                  color=color, face="label" if y in (426, 441) else "bold")
    rect(draw, (315, 440, 1, 15), WHITE)


def portrait_art(source, size=PORTRAIT_SIZE):
    thumbnail = ImageOps.fit(source.convert("RGB"), size, method=Image.Resampling.LANCZOS)
    # Match the limited palette used by the Comprare and Vendere illustrations.
    return thumbnail.quantize(colors=28).convert("RGB")


def render(path, faces, proof, back, portrait):
    viewport = Image.new("RGB", VIEWPORT, WHITE)
    draw = ImageDraw.Draw(viewport)
    scene = Scene(faces)
    rect(draw, (1, 1, 638, 478), FRAME, BLACK)
    header(viewport, scene, {"day": proof.day, "home": proof.home.club, "away": proof.away.club},
           day_face="matchday")
    stipple(draw, (589, 17, 39, 19), "#f3a255", BLACK)
    rect(draw, (2, 60, 636, 18), INDIGO)
    scene.text(TITLE, (182, 63, 276, 12), face="heading", shadow=BLACK)
    identity_and_credit(draw, scene, proof)
    prices(draw, scene, proof)
    adjust_credit(draw, scene)
    bonuses(draw, scene, proof.bonuses, portrait)
    comparison_table(draw, scene, proof)
    results_wordmark(viewport, scene, offset=(-16, 355))
    viewport.paste(back, (542, 430), back)
    scene.text("Ritorna", (566, 438, 43, 9), face="label", color=BLACK, align="center", hotkey=(0, RED))
    scene.save(path, viewport, (0, 0, *VIEWPORT), f"Decisioni: {proof.title}")


def compare(output, reports):
    fonts, sections = {}, []
    for proof in reports:
        with Image.open(proof.reference) as image:
            require(image.size == tuple(VIEWPORT), f"Invalid native capture: {proof.reference}")
        source = quote(Path(os.path.relpath(proof.reference, output)).as_posix(), safe="/")
        candidate = inline_preview(output / f"decisioni-{proof.key}.svg", fonts)
        label_text = html.escape(proof.title)
        sections.append(f"""
<section><h2>{label_text}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{source}" width="640" height="480" alt="Original: {label_text}"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate}</figure>
</div></section>""")
    (output / "decisioni-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Decisioni V1 - Screen comparison</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Decisioni economiche</h1>
<p>These are four recorded visual states with live text and independently drawn illustrations.
Only the home manager sees and can edit prices; the away price fields are blank and stippled.
The home price edit is an unsaved draft, and the next match's bonuses start at zero.
This is not an interactive or Android touch test.</p>
{COMPARE_SCALE_INPUT}
<main>{"".join(sections)}</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--fixture", type=Path, required=True, help="Verified engine-match.tsv export")
    parser.add_argument("--stock-reference", type=Path, required=True, help="Pinned stock saves directory root")
    parser.add_argument("--stock-capture", type=Path, required=True, help="Stock Juventus Decisioni capture")
    parser.add_argument("--replay", type=Path, required=True, help="Two-manager fixture and captures directory")
    parser.add_argument("--font-dir", type=Path, required=True)
    parser.add_argument("--portrait", type=Path, required=True, help="Independent footballer portrait source")
    parser.add_argument("--enhanced-art", action="store_true", help="Match the approved market portrait finish")
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    league = recorded_league(args.fixture)
    reports = recorded_decisions(league, args.stock_reference, args.stock_capture.resolve(), args.replay.resolve())
    fonts = args.font_dir.resolve()
    faces = league_faces(fonts) | {"wordmark": fonts / "barlowcondensed" / "BarlowCondensed-BlackItalic.ttf"}
    resources = {r["id"]: r for r in read_json(ASSETS / MANIFEST)["resources"]}
    back = sprite(ASSETS, resources, "tattiche.control.900.primary")
    draw_portrait = portrait_art
    if args.enhanced_art:
        from manager_preview_modern_art import bonus_portrait

        draw_portrait = bonus_portrait
    with Image.open(args.portrait) as source:
        portrait = draw_portrait(source, PORTRAIT_SIZE)
    output.mkdir(parents=True, exist_ok=True)
    for proof in reports:
        render(output / f"decisioni-{proof.key}.svg", faces, proof, back, portrait)
    compare(output, reports)


if __name__ == "__main__":
    main()
