#!/usr/bin/env python3
"""Rebuild Vendere roster, selection, and listing acknowledgement."""

import argparse
import html
import os
from dataclasses import dataclass
from itertools import pairwise
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw

from manager_preview_league import MANAGED_CLUB, league_faces, recorded_league
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, inline_preview
from preview_manager_cash import CASH_BLUE, INDIGO, PALE_BLUE, RED, frame
from preview_manager_decisions import bevel, mask_disabled
from preview_manager_hub import BLACK, DARK_GREEN, FRAME, GREEN, PAPER, SHADOW, WHITE, YELLOW
from preview_manager_hub import header, rect, stipple, turn_card
from preview_manager_purchase import (
    CAPTIONS, GOLD, center, funds, market_snapshot, market_turn, millions, offer_arrow, safe_icon,
)
from preview_manager_roster import ROLE_NAMES
from preview_manager_tactics import sprite, with_dialog
from preview_manager_tactics_screen import dialog_button, dialog_frame
from reconstruct_manager_visuals import ASSETS, MANIFEST, VIEWPORT, read_json, require
from verify_manager_reference import STATES

TITLE = "VENDITA GIOCATORE"
TEAL = "#006179"
COLUMNS = tuple(pairwise((31, 146, 166, 186, 206, 226, 246, 266, 296, 357)))
CASES = (
    ("entry", "Entry: no player selected", 16, None, False),
    ("selected", "Peruzzi selected at his valuation", 1, 1, False),
    ("listing-confirmed", "Peruzzi listed for sale, not sold", None, 1, True),
)


@dataclass(frozen=True)
class SalePlayer:
    name: str
    full_name: str
    foreign: bool
    role: int
    ratings: tuple
    price: int
    double_yellow: bool


def recorded_roster(league, stock_reference):
    (fixtures, clubs, listings), source = market_snapshot(stock_reference / "states", STATES, "after-round")
    turn = market_turn(fixtures, source, MANAGED_CLUB, league.clubs)
    require(not any(club == MANAGED_CLUB for club, *_ in listings), "Juventus already has an active listing")
    account, players, _, _ = clubs[MANAGED_CLUB]
    names = source["teams"][MANAGED_CLUB]["players"]
    roster = {}
    for player, meta in zip(players, names, strict=True):
        _, _, position, _, foreign, mean, role, energy, status, _, _, _, speed, stamina, skill, quality, price = player
        surname = meta["surname"].replace("K\u00f7hler", "K\u00f6hler")
        require(position not in roster, "Duplicate sale roster position")
        roster[position] = SalePlayer(surname, meta["full_name"], bool(foreign), role,
                                      (speed, stamina, skill, quality, energy, mean), price, status == 3)
    require(set(roster) == set(range(1, 21)) and roster[1].name == "Peruzzi", "Unexpected Juventus sale roster")
    return turn, account[1], roster


def scrollbar(draw, scene):
    rect(draw, (359, 91, 23, 378), SHADOW)
    rect(draw, (359, 91, 19, 376), BLACK)
    rect(draw, (359, 92, 18, 374), WHITE)
    rect(draw, (359, 93, 17, 372), BLACK)
    bevel(draw, (360, 112, 15, 334), PAPER, SHADOW)
    for y, direction in ((94, 1), (448, -1)):
        bevel(draw, (360, y, 15, 16), PAPER, SHADOW)
        draw.line([(363, y + 8 + direction * 2), (367, y + 8 - direction * 2),
                   (371, y + 8 + direction * 2)], fill=BLACK, width=2)
        mask_disabled(scene, (361, y + 1, 13, 14))


def roster_table(draw, scene, roster, hovered, selected):
    frame(draw, (5, 63, 355, 404))
    rect(draw, (7, 65, 351, 27), TEAL)
    rect(draw, (7, 92, 351, 1), WHITE)
    rect(draw, (7, 111, 351, 1), WHITE)
    for (left, right), title in zip(((7, 29), *COLUMNS), ("N\u00ba", *CAPTIONS)):
        rect(draw, (left + 1, 94, right - left - 1, 16), GREEN if title in ("GIOCATORE", "POS.") else DARK_GREEN)
        center(scene, title, (left + 1, 97, right - left - 1, 9),
               face="bold" if title in ("GIOCATORE", "PREZZO") else "label", shadow=BLACK)
    rect(draw, (30, 94, 1, 371), WHITE)
    scene.text(TITLE, (56, 72, 240, 13), face="heading", tracking=0.45)

    tones = ((WHITE, PALE_BLUE), (PALE_BLUE,), (CASH_BLUE, PALE_BLUE), (CASH_BLUE,))
    for slot in range(1, 23):
        player = roster.get(slot)
        y = 113 + 16 * (slot - 1)
        stipple(draw, (8, y, 21, 15), DARK_GREEN, GREEN)
        center(scene, str(slot), (8, y + 3, 21, 10), shadow=BLACK)
        tint = (WHITE,) if hovered == slot else (INDIGO,) if player is None else tones[player.role]
        for col, (left, right) in enumerate(COLUMNS):
            cell = (left + 1, y, right - left - 1, 15)
            if col in (0, 7, 8):
                if len(tint) == 1:
                    rect(draw, cell, tint[0])
                else:
                    stipple(draw, cell, *tint)
            elif player is None:
                stipple(draw, cell, BLACK, INDIGO)
            else:
                rect(draw, cell, CASH_BLUE if hovered == slot else INDIGO)
        if player is None:
            continue
        if player.foreign:
            draw.ellipse((33, y + 6, 37, y + 10), fill=RED)
        scene.text(player.name, (39, y + 3, 104, 9), face="label",
                   color=YELLOW if selected == slot else BLACK, fixed_cap_height=True,
                   shadow=BLACK if selected == slot else None)
        for (left, right), value in zip(COLUMNS[1:7], player.ratings):
            center(scene, str(value), (left + 1, y + 4, right - left - 1, 9), face="score",
                   color=WHITE if hovered == slot else PAPER, shadow=BLACK)
        if player.double_yellow:
            rect(draw, (267, y, 29, 15), FRAME)
            for x in (271, 283):
                rect(draw, (x + 1, y + 3, 8, 12), SHADOW)
                rect(draw, (x, y + 2, 8, 12), YELLOW)
        else:
            center(scene, ROLE_NAMES[player.role], (267, y + 3, 29, 10), color=BLACK)
        center(scene, millions(player.price), (298, y + 5, 58, 8), face="tile", color=BLACK)
    scrollbar(draw, scene)


def asking_panel(draw, scene, player):
    frame(draw, (386, 197, 247, 90))
    rect(draw, (389, 200, 241, 84), PAPER)
    rect(draw, (392, 203, 236, 79), BLACK)
    stipple(draw, (393, 223, 234, 21), PAPER, PALE_BLUE)
    rect(draw, (393, 245, 234, 35), FRAME)
    center(scene, "Vendita di:", (393, 208, 234, 9))
    if player is not None:
        center(scene, player.name, (393, 227, 234, 13), face="heavy", color=BLACK)
    scene.text("PER", (405, 259, 24, 10), face="label", shadow=BLACK)
    rect(draw, (434, 253, 173, 22), BLACK)
    rect(draw, (455, 254, 131, 20), RED)
    for x, direction in ((434, -1), (586, 1)):
        offer_arrow(draw, x, direction, y=253)
    if player is not None:
        center(scene, millions(player.price), (455, 256, 131, 14), face="heavy")


def best_offer(draw, scene):
    frame(draw, (386, 295, 248, 126))
    rect(draw, (389, 298, 242, 23), INDIGO)
    rect(draw, (389, 322, 242, 47), SHADOW)
    stipple(draw, (389, 370, 242, 48), BLACK, INDIGO)
    scene.text("Migliore offerta", (414, 302, 190, 16), face="heavy", align="center", shadow=BLACK)
    for x, width, title, tip_color, direction in ((408, 88, "Accetta", YELLOW, 1), (514, 96, "Rifiuta", RED, -1)):
        rect(draw, (x, 380, width, 28), BLACK)
        bevel(draw, (x + 1, 381, width - 2, 26), PAPER)
        draw.polygon(((x + 14, 394 - direction * 5), (x + 6, 394 + direction * 4),
                      (x + 22, 394 + direction * 4)), fill=tip_color, outline=SHADOW)
        scene.text(title, (x + 28, 388, width - 32, 10), face="label", color=BLACK,
                   align="center", hotkey=(0, RED))
        mask_disabled(scene, (x, 380, width, 28))


def listing_dialog(viewport, scene, player):
    dialog_frame(viewport, scene, (200, 183, 240, 114), "PC Calcio - VENDITA GIOCATORE",
                 (214, 193, 212, 10))
    scene.text(player.full_name, (224, 224, 192, 10), face="position", color=RED)
    scene.text("\u00e8 stato inserito nella lista delle vendite.", (224, 238, 196, 10), face="position", color=BLACK)
    dialog_button(viewport, scene, (299, 266, 43, 22), "Ok")


def render(path, faces, turn, cash, roster, back, case, *, draw_safe=safe_icon):
    _, title, hovered, selected, confirmed = case
    viewport = Image.new("RGB", VIEWPORT, WHITE)
    draw = ImageDraw.Draw(viewport)
    scene = Scene(faces)
    rect(draw, (1, 1, 638, 478), FRAME, BLACK)
    header(viewport, scene, turn, day_face="matchday", club_tone=GOLD)
    turn_card(viewport, scene, (411, 63), turn, center_manager=True, turn_face="turn")
    roster_table(draw, scene, roster, hovered, selected)
    funds(draw, scene, cash, origin=(386, 142), draw_safe=draw_safe)
    asking_panel(draw, scene, roster.get(selected))
    best_offer(draw, scene)
    draw.ellipse((389, 448, 393, 452), fill=RED)
    scene.text("Straniero", (398, 445, 83, 9), color=BLACK, face="label", fixed_cap_height=True)
    viewport.paste(back, (547, 438), back)
    scene.text("Ritorna", (571, 446, 44, 9), face="label", color=BLACK, align="center", hotkey=(0, RED))
    bounds = (0, 0, *VIEWPORT)
    if confirmed:
        viewport, scene, bounds = with_dialog((viewport, scene, bounds),
                                              lambda image, text: listing_dialog(image, text, roster[selected]))
    scene.save(path, viewport, bounds, f"Vendere: {title}")


def compare(output, captures):
    fonts, sections = {}, []
    for key, title, *_ in CASES:
        reference = captures / f"vendere-{key}.png"
        with Image.open(reference) as image:
            require(image.size == tuple(VIEWPORT), f"Invalid native capture: {reference}")
        source = quote(Path(os.path.relpath(reference, output)).as_posix(), safe="/")
        candidate = inline_preview(output / f"vendere-{key}.svg", fonts)
        title = html.escape(title)
        sections.append(f"""
<section><h2>{title}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{source}" width="640" height="480" alt="Original: {title}"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate}</figure>
</div></section>""")
    (output / "vendere-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Vendere V1 - Screen comparison</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Vendere: Juventus roster and listing confirmation</h1>
<p>Names, attributes, and valuations are live SVG text from the verified Juventus save.
The bright row shows the recorded pointer position; the yellow name marks the selected player.
Peruzzi is listed for sale, not sold: cash does not change and there is no bid to accept or reject.
The revised safe is shared with Comprare.
This visual proof does not test Android touch or scrolling.</p>
{COMPARE_SCALE_INPUT}
<main>{"".join(sections)}</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--fixture", type=Path, required=True, help="Verified engine-match.tsv export")
    parser.add_argument("--stock-reference", type=Path, required=True, help="Pinned stock saves directory root")
    parser.add_argument("--stock-captures", type=Path, required=True, help="Stock Juventus capture directory")
    parser.add_argument("--font-dir", type=Path, required=True)
    parser.add_argument("--enhanced-art", action="store_true", help="Use the approved market safe finish")
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    turn, cash, roster = recorded_roster(recorded_league(args.fixture), args.stock_reference)
    resources = {r["id"]: r for r in read_json(ASSETS / MANIFEST)["resources"]}
    back = sprite(ASSETS, resources, "tattiche.control.900.primary")
    faces = league_faces(args.font_dir)
    draw_safe = safe_icon
    if args.enhanced_art:
        from manager_preview_modern_art import market_safe

        draw_safe = market_safe
    output.mkdir(parents=True, exist_ok=True)
    for case in CASES:
        render(output / f"vendere-{case[0]}.svg", faces, turn, cash, roster, back, case, draw_safe=draw_safe)
    compare(output, args.stock_captures.resolve())


if __name__ == "__main__":
    main()
