#!/usr/bin/env python3
"""Rebuild observed Comprare screens from the pinned Manager market saves."""

import argparse
import html
import os
from dataclasses import dataclass, replace
from itertools import pairwise
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw

from manager_preview_league import MANAGED_CLUB, league_faces, recorded_league
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, inline_preview
from preview_manager_cash import CASH_BLUE, INDIGO, PALE_BLUE, RED, amount, frame
from preview_manager_decisions import bevel, mask_disabled
from preview_manager_hub import BLACK, DARK_GREEN, FRAME, GREEN, PAPER, SHADOW, WHITE, YELLOW
from preview_manager_hub import header, rect, stipple, turn_card
from preview_manager_roster import ROLE_NAMES
from preview_manager_tactics import sprite
from reconstruct_manager_visuals import ASSETS, MANIFEST, VIEWPORT, read_json, require
from verify_manager_career import FIXTURES_PER_DAY, SNAPSHOTS, project
from verify_manager_reference import ARCHIVE_PREFIX, STATES, project_fixture, read_verified

TITLE = "ACQUISTO GIOCATORE"
COLUMNS = tuple(pairwise((12, 127, 147, 167, 187, 207, 227, 247, 277, 338)))
CAPTIONS = ("GIOCATORE", "VE", "RE", "AG", "QU", "EN", "ME", "POS.", "PREZZO")
GOLD, WINE = "#d7aa45", "#692849"


@dataclass(frozen=True)
class Listing:
    club: str
    player: str
    role: int
    foreign: bool
    ratings: tuple
    price: int


@dataclass(frozen=True)
class PurchaseProof:
    key: str
    title: str
    reference: Path
    turn: dict
    cash: float
    rows: tuple
    offer: Listing | None = None
    accepted: bool = False


def market_snapshot(root, snapshots, name):
    offset, sha = snapshots[name]
    archive = read_verified(root / f"{name}.liga", sha, skip=ARCHIVE_PREFIX)
    return project(archive, offset), project_fixture(archive, offset)


def market_turn(fixtures, source, managed_club, club_names):
    turn_index, (home, away, _, _) = next((i, fixture) for i, fixture in enumerate(fixtures)
                                         if fixture[2:] == (255, 255))
    require(managed_club in (home, away), "Invalid managed market fixture")
    managers = [profile for profile in source["managers"] if profile["name"]]
    manager_index, profile = next((i, m) for i, m in enumerate(managers) if m["team_word_1"] == managed_club)
    return {"day": turn_index // FIXTURES_PER_DAY + 1, "home": club_names[home], "away": club_names[away],
            "turn": manager_index + 1, "manager": profile["name"], "club": club_names[managed_club]}


def recorded_market(root, snapshots, name, managed_club, club_names):
    (fixtures, clubs, listings), source = market_snapshot(root, snapshots, name)
    turn = market_turn(fixtures, source, managed_club, club_names)
    rows = []
    for club, player, price, _, _, _ in listings:
        _, attributes, _, _ = clubs[club]
        _, _, _, _, foreign, mean, role, energy, _, _, _, _, speed, stamina, skill, quality, _ = attributes[player]
        surname = source["teams"][club]["players"][player]["surname"]
        rows.append(Listing(club_names[club], surname, role, bool(foreign),
                            (speed, stamina, skill, quality, energy, mean), price))
    return turn, clubs[managed_club][0][1], tuple(rows)


def recorded_purchases(league, stock_reference, stock_captures, replay):
    stock, cash, rows = recorded_market(stock_reference / "states", STATES, "after-round", MANAGED_CLUB, league.clubs)
    require(len(rows) == 10 and rows[0].player == "D.Baggio", "Unexpected Juventus market list")
    idle = PurchaseProof("juventus-idle", "Juventus: no player selected", stock_captures / "comprare.png",
                         stock, cash, rows)
    selected = replace(idle, key="juventus-selected", title="Juventus: D.Baggio selected at the asking price",
                       reference=stock_captures / "comprare-selected.png", offer=rows[0])

    inter, before, listings = recorded_market(replay, SNAPSHOTS, "credit", 12, league.clubs)
    after_turn, after, remaining = recorded_market(replay, SNAPSHOTS, "purchase", 12, league.clubs)
    require(len(listings) == 5 and listings[0].player == "Negro", "Unexpected Inter market list")
    require(after_turn == inter and remaining == listings[1:] and before - after == listings[0].price,
            "Purchased listing or debit differs from the verified Inter purchase")
    offered = PurchaseProof("inter-selected", "Inter: Negro selected before purchase",
                            replay / "captures" / "market-selected.png", inter, before, listings, listings[0])
    accepted = replace(offered, key="inter-accepted", title="Inter: purchase accepted",
                       reference=replay / "captures" / "market-underbid.png", cash=after, rows=(None, *remaining),
                       accepted=True)
    return idle, selected, offered, accepted


def center(scene, text, bounds, *, face="label", color=WHITE, shadow=None):
    scene.text(text, bounds, face=face, color=color, align="center", fixed_cap_height=True, shadow=shadow)


def millions(value):
    return f"{value // 1_000_000:,} ml.".replace(",", ".")


def listing_table(draw, scene, proof):
    frame(draw, (10, 63, 331, 372))
    rect(draw, (12, 65, 327, 27), WINE)
    rect(draw, (12, 92, 327, 1), WHITE)
    scene.text(TITLE, (42, 72, 254, 13), face="heading", tracking=0.45)
    rect(draw, (12, 111, 327, 1), WHITE)
    for (left, right), title in zip(COLUMNS, CAPTIONS):
        bounds = (left + 1, 94, right - left - 1, 16)
        rect(draw, bounds, GREEN if title in ("GIOCATORE", "POS.") else DARK_GREEN)
        center(scene, title, (left + 1, 97, right - left - 1, 9),
               face="bold" if title in ("GIOCATORE", "PREZZO") else "label", shadow=BLACK)
    selected = proof.offer is not None and not proof.accepted
    tones = ((WHITE, PALE_BLUE), (PALE_BLUE,), (CASH_BLUE, PALE_BLUE), (CASH_BLUE,))
    for i in range(20):
        row = proof.rows[i] if i < len(proof.rows) else None
        y = 113 + 16 * i
        highlight = selected and row == proof.offer
        color = (WHITE,) if highlight else (INDIGO,) if row is None else tones[row.role]
        for column, (left, right) in enumerate(COLUMNS):
            bounds = (left + 1, y, right - left - 1, 15)
            if column in (0, 7, 8):
                if len(color) == 1:
                    rect(draw, bounds, color[0])
                else:
                    stipple(draw, bounds, *color)
            elif row is None:
                stipple(draw, bounds, BLACK, INDIGO)
            else:
                rect(draw, bounds, CASH_BLUE if highlight else INDIGO)
        if row is None:
            continue
        if row.foreign:
            draw.ellipse((14, y + 6, 18, y + 10), fill=RED)
        scene.text(row.player, (20, y + 3, 104, 9), face="label", color=BLACK, fixed_cap_height=True)
        for (left, right), value in zip(COLUMNS[1:7], row.ratings):
            center(scene, str(value), (left + 1, y + 4, right - left - 1, 9), face="score",
                   color=WHITE if highlight else PAPER, shadow=BLACK)
        center(scene, ROLE_NAMES[row.role], (248, y + 3, 29, 10), face="label", color=BLACK)
        center(scene, millions(row.price), (279, y + 5, 58, 8), face="tile", color=BLACK)
        if proof.accepted:
            mask_disabled(scene, (13, y, 325, 15))


def safe_icon(scene, x, y):
    scene.elements.append(f"""
<g transform="translate({x} {y})">
  <path d="M4 3h29l4 4v31l-4 3H4l-3-3V7z" fill="#737775"/>
  <path d="M2.5 1h29l3.5 3.5V37l-3.5 2H2.5L.5 37V4.5z" fill="#b6b9b6" stroke="#747876" stroke-width=".7"/>
  <path d="M1 36V4.5L3 1.5h28L34.5 5M3 38h28l3.5-2" fill="none" stroke="#f1f1ed" stroke-width="1.3"/>
  <rect x="4" y="5" width="27" height="30" rx="2.5" fill="#727976"/>
  <rect x="5.4" y="6.3" width="24" height="27.3" rx="1.5" fill="#c4c6c1"/>
  <path d="M5.7 32V7.2h22.7M7.5 33h20.8V8.6" fill="none" stroke="#e9e9e3" stroke-width="1"/>
  <path d="M9 10h15m-15 2h11m1 18h6" fill="none" stroke="#dde0da" stroke-width=".8"/>
  <path d="M30 9h3.2v5H30zm0 15.5h3.2v5H30z" fill="#858a86" stroke="#5d6663" stroke-width=".65"/>
  <path d="M30.6 9.5v3.7m0 11.8v3.7" fill="none" stroke="#f0efea" stroke-width=".88"/>
  <circle cx="14" cy="19.3" r="6.2" fill="#838b87" stroke="#ecebe4" stroke-width="1"/>
  <circle cx="14" cy="19.3" r="4.65" fill="#b4b8b2" stroke="#656d68" stroke-width=".8"/>
  <path d="M14 15.7v7.2m-3.6-3.6h7.2" stroke="#f0f1eb" stroke-width="1.15" stroke-linecap="round"/>
  <circle cx="14" cy="19.3" r="1.35" fill="#737e77" stroke="#e5e6df" stroke-width=".7"/>
  <rect x="21" y="24.8" width="4.7" height="4.1" rx="1" fill="#909790" stroke="#ebebe5" stroke-width=".7"/>
  <path d="M23.35 25.9v1.7" stroke="#535d56" stroke-width="1" stroke-linecap="round"/>
</g>""")


def funds(draw, scene, cash, origin=(376, 155), *, draw_safe=safe_icon):
    x, y = origin
    rect(draw, (x + 3, y + 3, 247, 46), SHADOW)
    rect(draw, (x, y, 248, 46), BLACK)
    rect(draw, (x + 1, y + 1, 39, 44), PAPER)
    draw_safe(scene, x + 2, y + 2)
    stipple(draw, (x + 41, y + 1, 206, 20), GOLD, YELLOW)
    stipple(draw, (x + 41, y + 22, 206, 23), INDIGO, BLACK)
    scene.text("Disponibilit\u00e0", (x + 97, y + 2, 94, 17), face="label", align="center", shadow=SHADOW)
    amount(scene, cash, (x + 41, y + 26, 206, 14), color=WHITE, large=True)


def offer_arrow(draw, x, direction, y=267):
    rect(draw, (x, y, 21, 22), BLACK)
    bevel(draw, (x + 1, y + 1, 19, 20), PAPER, SHADOW)
    draw.polygon([(x + 10 + direction * u, y + 11 + v) for u, v in
                  ((5, 0), (0, -6), (0, -3), (-4, -3), (-4, 3), (0, 3), (0, 6))],
                 fill=SHADOW, outline="#494949")


def offer_panel(draw, scene, proof):
    frame(draw, (376, 208, 247, 215))
    rect(draw, (379, 211, 241, 209), PAPER)
    rect(draw, (382, 214, 236, 203), BLACK)
    stipple(draw, (383, 234, 234, 21), PAPER, PALE_BLUE)
    stipple(draw, (383, 256, 234, 71), PALE_BLUE, FRAME)
    rect(draw, (383, 328, 234, 57), INDIGO)
    stipple(draw, (383, 386, 234, 30), BLACK, INDIGO)
    center(scene, "Acquisto di:", (383, 218, 234, 9))
    if proof.offer is not None:
        center(scene, proof.offer.player, (383, 237, 234, 13), color=BLACK)
    scene.text("PER", (395, 273, 24, 10), face="label", shadow=BLACK)
    rect(draw, (424, 267, 173, 22), BLACK)
    rect(draw, (445, 268, 132, 20), RED)
    for x, direction in ((424, -1), (577, 1)):
        offer_arrow(draw, x, direction)
    if proof.offer is not None:
        center(scene, millions(proof.offer.price), (446, 270, 130, 14), face="heavy")
    rect(draw, (468, 295, 74, 28), SHADOW)
    rect(draw, (466, 293, 72, 28), BLACK)
    bevel(draw, (467, 294, 70, 26), PAPER, SHADOW)
    scene.text("Compra", (469, 301, 66, 10), face="label", color=BLACK, hotkey=(0, RED), align="center")
    if proof.offer is None or proof.accepted:
        mask_disabled(scene, (466, 293, 72, 28))
    if proof.accepted:
        scene.text("OFFERTA ACCETTATA", (413, 336, 180, 14), face="heavy", align="center", shadow=BLACK)
        center(scene, "Giocatore comprato", (387, 361, 230, 13), face="heavy", color=YELLOW)


def footer(draw, scene, proof):
    frame(draw, (10, 444, 354, 21), shadow=3)
    stipple(draw, (13, 447, 114, 15), GOLD, YELLOW)
    rect(draw, (128, 447, 142, 15), WHITE)
    if proof.offer is not None:
        scene.text(proof.offer.player, (14, 450, 110, 9), color=BLACK, face="label", fixed_cap_height=True)
        center(scene, proof.offer.club, (129, 450, 140, 9), color=BLACK)
        center(scene, "STRANIERO" if proof.offer.foreign else "NAZIONALE", (271, 450, 90, 9), face="bold")
    draw.ellipse((383, 454, 387, 458), fill=RED)
    scene.text("Straniero", (391, 451, 84, 9), color=BLACK, face="label", fixed_cap_height=True)


def render(path, faces, proof, back, *, draw_safe=safe_icon):
    viewport = Image.new("RGB", VIEWPORT, WHITE)
    draw = ImageDraw.Draw(viewport)
    scene = Scene(faces)
    rect(draw, (1, 1, 638, 478), FRAME, BLACK)
    header(viewport, scene, proof.turn, day_face="matchday", club_tone=GOLD)
    turn_card(viewport, scene, (401, 63), proof.turn | {"home": proof.turn["club"]},
              center_manager=True, turn_face="turn")
    listing_table(draw, scene, proof)
    funds(draw, scene, proof.cash, draw_safe=draw_safe)
    offer_panel(draw, scene, proof)
    footer(draw, scene, proof)
    viewport.paste(back, (547, 438), back)
    scene.text("Ritorna", (571, 446, 44, 9), face="label", color=BLACK, align="center", hotkey=(0, RED))
    scene.save(path, viewport, (0, 0, *VIEWPORT), f"Comprare: {proof.title}")


def compare(output, reports):
    fonts, sections = {}, []
    for proof in reports:
        with Image.open(proof.reference) as image:
            require(image.size == tuple(VIEWPORT), f"Invalid native capture: {proof.reference}")
        source = quote(Path(os.path.relpath(proof.reference, output)).as_posix(), safe="/")
        candidate = inline_preview(output / f"comprare-{proof.key}.svg", fonts)
        title = html.escape(proof.title)
        sections.append(f"""
<section><h2>{title}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{source}" width="640" height="480" alt="Original: {title}"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate}</figure>
</div></section>""")
    (output / "comprare-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Comprare V1 - Screen comparison</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Comprare: player market and offers</h1>
<p>Names, attributes, prices and balances are live SVG text populated from the verified market saves.
When the offer is accepted, the bought player's row is removed, the offer stays on screen and the balance reflects the debit.
These are four visual states, not Android touch tests.</p>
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
    parser.add_argument("--replay", type=Path, required=True, help="Two-manager saves and captures directory")
    parser.add_argument("--font-dir", type=Path, required=True)
    parser.add_argument("--enhanced-art", action="store_true", help="Use the approved market safe finish")
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    league = recorded_league(args.fixture)
    reports = recorded_purchases(league, args.stock_reference, args.stock_captures.resolve(), args.replay.resolve())
    resources = {r["id"]: r for r in read_json(ASSETS / MANIFEST)["resources"]}
    back = sprite(ASSETS, resources, "tattiche.control.900.primary")
    faces = league_faces(args.font_dir)
    draw_safe = safe_icon
    if args.enhanced_art:
        from manager_preview_modern_art import market_safe

        draw_safe = market_safe
    output.mkdir(parents=True, exist_ok=True)
    for proof in reports:
        render(output / f"comprare-{proof.key}.svg", faces, proof, back, draw_safe=draw_safe)
    compare(output, reports)


if __name__ == "__main__":
    main()
