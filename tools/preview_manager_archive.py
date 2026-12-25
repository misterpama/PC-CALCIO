#!/usr/bin/env python3
"""Rebuild the observed Manager archive and exit screens for comparison with DOS."""

import argparse
import html
import os
import struct
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw

from manager_preview_league import MANAGED_CLUB, league_faces
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, VariableFont, inline_preview
from preview_manager_decisions import mask_disabled
from preview_manager_hub import BLACK, DEEP_BLUE, FRAME, GREEN, LIME, PAPER, SHADOW, WHITE, YELLOW
from preview_manager_hub import hub_scene, paint_ball, rect, stipple
from preview_manager_purchase import market_turn
from preview_manager_setup import RED, Setup, setup_scene, supplied_crest_urls
from preview_manager_tactics import with_dialog
from reconstruct_manager_visuals import ASSETS, BADGES, SPEC, VIEWPORT, read_json, require
from verify_manager_career import project
from verify_manager_reference import ARCHIVE_PREFIX, STATES, digest, project_fixture

SLOT_BLUE, SLOT_TEAL, SLOT_SKY = "#0000ff", "#6da6aa", "#6996be"
SAVE_STIPPLE = "#10698e"
EXIT_LIME = "#aad700"
ARCHIVE_TITLE = {"save": "Memorizzazione Campionato", "load": "Caricamento Campionato"}
ARCHIVE_SLOT = {"save": 0, "load": 3}
MAIN_ENTRIES = ("Storia", "Archivio", "Seguire il Campionato", "Partita amichevole",
                "Gioco del Campionato", "Campionato Allenatore", "Campionato Manager")


@dataclass(frozen=True)
class ArchiveInfo:
    date: str
    time: str
    manager: str
    day: int


@dataclass(frozen=True)
class Proof:
    key: str
    title: str
    reference: Path
    surface: str
    archive: str = ""
    modal: str = ""


def saved_turn(stock, key):
    offset, expected = STATES[key]
    archive = (stock / "states" / f"{key}.liga").read_bytes()
    payload = archive[ARCHIVE_PREFIX:]
    require(digest(payload) == expected, f"Unexpected Manager archive: {key}")
    state = project_fixture(payload, offset)
    clubs = tuple(team["short_name"] for team in state["teams"][:len(BADGES)])
    managers = tuple((m["name"], m["team_word_1"]) for m in state["managers"] if m["name"])
    turn = market_turn(project(payload, offset)[0], state, MANAGED_CLUB, clubs)
    year, month, day, _, second, minute, hour = struct.unpack_from("<7H", archive)
    # DOS prints the stored year as an offset from 1900, including three-digit offsets.
    info = ArchiveInfo(f"{day:02d}/{month:02d}/{year - 1900}", f"{hour:02d}:{minute:02d}:{second:02d}",
                       turn["manager"], turn["day"])
    return clubs, managers, turn, info


def comparisons(stock, followup):
    captures = stock / "captures"
    return (
        Proof("save-open", "Memorizza: select an archive slot", captures / "30-save-archive.png", "opening", "save"),
        Proof("save-confirm", "Confirm saving to slot 0", captures / "31-save-confirm.png", "opening", "save",
              "confirm"),
        Proof("save-stays-open", "After saving, the archive stays open", captures / "32-save-stays-open.png",
              "opening", "save"),
        Proof("load-open", "Carica: occupied and unavailable slots", followup / "archive-list.png", "setup", "load"),
        Proof("load-confirm", "Confirm loading slot 3", followup / "archive-confirm.png", "setup", "load", "confirm"),
        Proof("load-ack", "Load completed; acknowledge before entering the Hub",
              followup / "archive-acknowledgement.png", "loaded", modal="ack"),
        Proof("load-warning", "Restored matchday two and the conditional lineup warning",
              followup / "load-lineup-warning.png", "round", modal="lineup"),
        Proof("exit-confirm", "Menu principale: stay in the career or leave it",
              followup / "menu-exit-confirmation.png", "round", modal="exit"),
        Proof("exit-menu", "After confirming exit, back at the main menu", followup / "exit-main-menu.png", "menu"),
    )


def frame(draw, bounds):
    x, y, w, h = bounds
    rect(draw, (x + 4, y + 4, w, h), BLACK)
    rect(draw, bounds, PAPER, BLACK)
    rect(draw, (x + 1, y + 1, w - 2, h - 2), WHITE)
    rect(draw, (x + 3, y + 3, w - 4, h - 4), PAPER)
    rect(draw, (x + 2, y + h - 3, w - 3, 2), SHADOW)
    rect(draw, (x + w - 3, y + 3, 2, h - 4), SHADOW)


def text(scene, value, bounds, *, color=BLACK, face="label", align="center", **style):
    scene.text(value, bounds, color=color, face=face, align=align, **style)


def button(draw, scene, bounds, caption, *, green=False):
    x, y, w, h = bounds
    rect(draw, bounds, BLACK)
    rect(draw, (x + 1, y + 1, w - 2, h - 2), WHITE)
    rect(draw, (x + 2, y + 2, w - 3, h - 3), SHADOW)
    stipple(draw, (x + 2, y + 2, w - 4, h - 4), GREEN if green else PAPER,
            "#aebed3" if green else "#b1b1b1")
    text(scene, caption, (x + 2, y + (h - 11) // 2, w - 4, 9), hotkey=(0, RED))


def archive_slots(draw, scene, selected, available, accent):
    for slot in range(10):
        x, y = 202 + slot % 5 * 30, 182 + slot // 5 * 30
        enabled, active = slot in available, slot == selected
        rect(draw, (x + 2, y + 2, 26, 23), BLACK)
        rect(draw, (x, y, 26, 24), BLACK if active else WHITE)
        stipple(draw, (x + 1, y + 1, 24, 22), LIME if active else SLOT_BLUE, SLOT_SKY if active else accent)
        scene.elements.append(f'<g data-slot="{slot}" data-selected="{str(active).lower()}" '
                              f'data-available="{str(enabled).lower()}">')
        text(scene, str(slot), (x + 2, y + 5, 23, 14), face="turn" if slot == 1 else "heavy",
             color=BLACK if active else WHITE, shadow=WHITE if active else BLACK, shadow_offset=(-1, -1))
        if not enabled:
            mask_disabled(scene, (x, y, 26, 24), phase=1)
        scene.elements.append("</g>")


def archive_details(draw, scene, info):
    for x, y, w, caption in (
        (193, 249, 164, "Ultima registrazione"), (370, 249, 72, "Campionato"),
        (193, 299, 164, "Giocatore"), (370, 299, 54, "Giorn."),
    ):
        rect(draw, (x, y, w, 17), DEEP_BLUE)
        rect(draw, (x, y + 22, w, 17), BLACK)
        text(scene, caption, (x + 1 - (5 if caption == "Giorn." else 0), y + 4, w - 2, 8 if y == 249 else 9),
             color=LIME, fixed_cap_height=True, shadow=BLACK)
    if info:
        for value, bounds, face, alignment in (
            (info.date, (198, 274, 78, 9), "score", "left"),
            (info.time, (286, 274, 63, 9), "score", "center"),
            ("MANAGER", (370, 274, 72, 9), "label", "center"),
            (info.manager, (193, 324, 164, 9), "label", "center"),
            (f"{info.day:02d}", (370, 324, 54, 9), "score", "center"),
        ):
            text(scene, value, bounds, color=WHITE, face=face, align=alignment, fixed_cap_height=True)


def archive_dialog(image, scene, proof, info):
    saving = proof.archive == "save"
    accent = SAVE_STIPPLE if saving else SLOT_TEAL
    draw = ImageDraw.Draw(image)
    frame(draw, (184, 125, 272, 229))
    rect(draw, (191, 131, 259, 19), WHITE)
    rect(draw, (192, 132, 257, 17), RED)
    text(scene, ARCHIVE_TITLE[proof.archive].upper(), (192, 136, 257, 9), color=WHITE, shadow=BLACK,
         tracking=.35)
    if proof.modal == "confirm":
        mask_disabled(scene, (192, 132, 257, 17))
    rect(draw, (195, 158, 164, 16), SHADOW)
    stipple(draw, (193, 156, 164, 16), SHADOW, accent)
    text(scene, "Numero archivio", (187, 159, 166, 9), color=YELLOW, shadow=BLACK)
    archive_slots(draw, scene, ARCHIVE_SLOT[proof.archive], range(10 if saving else 4), accent)
    button(draw, scene, (370, 195, 74, 19), "Memorizza" if saving else "Carica", green=True)
    button(draw, scene, (370, 217, 74, 19), "Annulla", green=True)
    archive_details(draw, scene, None if saving else info)


def modal_title(draw, scene, bounds, title):
    x, y, w, _ = bounds
    frame(draw, bounds)
    stipple(draw, (x + 7, y + 7, w - 14, 17), "#353535", "#626262")
    text(scene, f"PC Calcio - {title}", (x + 9, y + 10, w - 18, 10), color=WHITE, shadow=BLACK,
         tracking=.3)


def alert_copy(scene, line, x, y, width, **style):
    text(scene, line, (x, y + 2, width, 8), face="alert-copy", fixed_cap_height=True, **style)


def modal(image, scene, proof):
    draw = ImageDraw.Draw(image)
    if proof.modal == "confirm":
        saving = proof.archive == "save"
        modal_title(draw, scene, (184, 190, 272, 99) if saving else (192, 190, 256, 99),
                    ARCHIVE_TITLE[proof.archive])
        request = "MEMORIZZARE nell'archivio" if saving else "CARICARE l'archivio"
        prompt = f"Desideri {request} n\u00b0 {ARCHIVE_SLOT[proof.archive]} ?"
        alert_copy(scene, prompt, 197, 230, 246, color=RED)
        no, yes = (203, 379) if saving else (211, 371)
        button(draw, scene, (no, 260, 58, 20), "No")
        button(draw, scene, (yes, 260, 58, 20), "S\u00ec")
    elif proof.modal == "ack":
        modal_title(draw, scene, (176, 190, 288, 99), ARCHIVE_TITLE["load"].upper())
        prompt = "Campionato caricato, premi 'Ok' per continuare"
        ok = prompt.index("'Ok'")
        alert_copy(scene, prompt, 184, 230, 272, emphasis=(ok, ok + 4, RED))
        button(draw, scene, (299, 260, 42, 20), "Ok")
    elif proof.modal == "lineup":
        notice = read_json(SPEC)["arrivalNotices"]["lineup"]
        modal_title(draw, scene, notice["bounds"], "Formazione")
        prompt = "Attenzione !! Ci sono delle defezioni nell'undici iniziale."
        alert_copy(scene, prompt, 168, 224, 304, align="left", emphasis=(0, 13, RED))
        alert_copy(scene, "Controlla la tua formazione.", 168, 238, 304, align="left")
        button(draw, scene, notice["button"], "Ok")
    else:
        modal_title(draw, scene, (152, 155, 336, 169), "Abbandono del Campionato")
        alert_copy(scene, "Sei sicuro che vuoi abbandonare il Campionato attuale ?", 160, 196, 320)
        for x, y, line, mark in (
            (178, 225, "Seleziona:", None),
            (184, 239, "S\u00ec- Per abbandonare il Campionato attuale.", (0, 3, RED)),
            (205, 253, "(e tornare al Menu Principale)", None),
            (184, 267, "No- Per continuare il Campionato attuale.", (0, 3, RED)),
        ):
            alert_copy(scene, line, x, y - 1, 470 - x, align="left", emphasis=mark)
        button(draw, scene, (171, 295, 58, 20), "No")
        button(draw, scene, (411, 295, 58, 20), "S\u00ec")


def menu_wordmark(scene):
    scene.elements.append('''<defs><linearGradient id="menu-gold" gradientUnits="userSpaceOnUse"
x1="0" x2="0" y1="32" y2="112">
<stop stop-color="#f7b600"/><stop offset=".33" stop-color="#f7b600"/>
<stop offset=".48" stop-color="#cf8e00"/><stop offset=".70" stop-color="#cf8e00"/>
<stop offset=".86" stop-color="#9e6900"/><stop offset="1" stop-color="#9e6900"/></linearGradient>
<linearGradient id="menu-glints" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="32" y2="112">
<stop stop-color="#ffef24"/><stop offset=".18" stop-color="#ffef24"/>
<stop offset=".37" stop-color="#ffc409"/><stop offset=".54" stop-color="#f7b600"/>
<stop offset=".71" stop-color="#cf8e00"/><stop offset=".89" stop-color="#b47b00"/>
<stop offset="1" stop-color="#9e6900"/></linearGradient>
<linearGradient id="menu-depth" x2="0%" y2="100%">
<stop stop-color="#ffcf24"/><stop offset=".34" stop-color="#9e6400"/>
<stop offset=".65" stop-color="#5d2800"/><stop offset="1" stop-color="#795100"/></linearGradient>
<pattern id="menu-metal-grain" width="4" height="4" patternUnits="userSpaceOnUse">
<path d="M0 0h1v1H0zM2 0h1v1H2zM1 1h1v1H1zM0 2h1v1H0zM2 2h1v1H2zM3 3h1v1H3z" fill="white"/></pattern>
<mask id="menu-dither" maskUnits="userSpaceOnUse" x="48" y="28" width="540" height="90">
<rect x="48" y="28" width="540" height="90" fill="url(#menu-metal-grain)"/></mask>
<g id="menu-wordmark-shape">''')
    text(scene, "PC CALCIO", (64, 33, 512, 80), color="inherit", face="wordmark", tracking=3.2)
    scene.elements.append('</g></defs><g role="img" aria-label="PC CALCIO" '
                          'transform="matrix(1.095 0 -.095 1 -29 2)">')
    scene.elements.append('<use href="#menu-wordmark-shape" transform="translate(14 7)" fill="#6d6d6d" '
                          'stroke="#6d6d6d" stroke-width="2"/>')
    for depth in range(12, 0, -1):
        scene.elements.append(f'<use href="#menu-wordmark-shape" transform="translate({depth} {depth * .16:.2f})" '
                              'fill="url(#menu-depth)" stroke="#795100" stroke-width=".28"/>')
    scene.elements.append('<use href="#menu-wordmark-shape" fill="url(#menu-gold)" '
                          'stroke="#c48200" stroke-width="1" paint-order="stroke"/>'
                          '<use href="#menu-wordmark-shape" fill="url(#menu-glints)" mask="url(#menu-dither)"/></g>')


def menu_banner(image, draw, scene):
    rect(draw, (3, 438, 634, 25), "#6d6d6d")
    for x in (32, 609):
        draw.ellipse((x - 13, 455, x + 17, 468), fill="#555555")
        paint_ball(image, x, 449, 34)
    scene.elements.append('''<defs><linearGradient id="menu-season" x2="0%" y2="100%">
<stop offset=".43" stop-color="#ffef24"/><stop offset=".52" stop-color="#f7b600"/>
<stop offset="1" stop-color="#cf8e00"/></linearGradient>
<linearGradient id="menu-multimedia">
<stop offset="0" stop-color="#ffef24"/><stop offset=".18" stop-color="#f7b600"/>
<stop offset=".27" stop-color="#aad700"/><stop offset=".4" stop-color="#79b6e7"/>
<stop offset=".58" stop-color="#0045ef"/><stop offset=".73" stop-color="#b63f71"/>
<stop offset=".82" stop-color="#ff0000"/><stop offset="1" stop-color="#cf8e00"/></linearGradient></defs>''')
    for x in (61, 468):
        text(scene, "SCUDETTO 94-95", (x, 445, 111, 9), face="score", color="url(#menu-season)",
             tracking=.65, outline=(BLACK, 1), shadow="#4d4d4d")
    scene.elements.append('<g transform="translate(135 0) skewX(-17)">')
    text(scene, "DINAMIC", (183, 441, 117, 18), face="heading", color="#0045ef", tracking=.8,
         outline=(BLACK, 1.7), shadow="#4d4d4d")
    scene.elements.append("</g>")
    scene.elements.append('<g transform="translate(-61 0) scale(1.16 1)">')
    text(scene, "MULTIMEDIA", (308, 441, 147, 18), face="turn", color="url(#menu-multimedia)",
         tracking=1.1, outline=(BLACK, 1.7), shadow="#4d4d4d")
    scene.elements.append("</g>")
    text(scene, "ver. 1.00", (541, 468, 59, 7), face="tile", color=RED)


def main_menu(faces, clubs):
    image = Image.new("RGB", VIEWPORT, WHITE)
    draw, scene = ImageDraw.Draw(image), Scene(faces)
    rect(draw, (2, 2, 636, 476), FRAME, BLACK)
    menu_wordmark(scene)
    for index, (club, (_, label, base, accent)) in enumerate(zip(clubs, BADGES, strict=True)):
        x = 56 + 29 * index
        rect(draw, (x, 134, 17, 17), base, accent)
        scene.elements.append(f'<g aria-label="{html.escape(club, quote=True)}">')
        text(scene, label, (x + 1, 137, 15, 9), color=WHITE, shadow=BLACK)
        scene.elements.append("</g>")
    for index, entry in enumerate(MAIN_ENTRIES):
        y = 195 + index * 24 + (31 if index > 2 else 0)
        stipple(draw, (208, y, 26, 19), "#92b8d5" if index < 3 else "#adc934", WHITE)
        text(scene, str(index + 1), (208, y + 3, 26, 13), color=WHITE, face="score", outline=(BLACK, 3.2))
        rect(draw, (242, y, 392, 18), PAPER)
        text(scene, entry, (254, y + 3, 372, 11), face="menu-entry", align="left", fixed_cap_height=True)
    for (x, y, w), label, inset in (((43, 330, 112), "CONFIGURAZIONE", 20), ((59, 368, 78), "USCITA", 29)):
        rect(draw, (x, y, w, 22), BLACK)
        rect(draw, (x + 1, y + 1, w - 2, 20), WHITE)
        stipple(draw, (x + 2, y + 2, w - 4, 18), SHADOW, "#555555")
        text(scene, label, (x + inset, y + 7, w - inset - 4, 8), face="tile", color=WHITE, align="left",
             shadow=BLACK)
    rect(draw, (49, 333, 13, 12), PAPER, SHADOW)
    rect(draw, (51, 334, 9, 7), "#eceeef", BLACK)
    rect(draw, (53, 335, 5, 4), SLOT_BLUE)
    scene.elements.append(
        f'<path d="M71 376v-3h12v12H71v-3" fill="none" stroke="{EXIT_LIME}" stroke-width="1.7"/>'
        f'<path d="m64 379 4-4v3h8v2h-8v3z" fill="{EXIT_LIME}"/>'
    )
    menu_banner(image, draw, scene)
    return image, scene


def render(path, faces, clubs, managers, opening, turn, info, hub_bounds, load_art, proof):
    if proof.surface in ("setup", "loaded"):
        loaded = proof.surface == "loaded"
        setup = Setup(proof.key, proof.title, proof.reference, managers if loaded else (),
                      loaded=loaded, entry_caret=False)
        image, scene = setup_scene(faces, clubs, setup, supplied_crests=supplied_crest_urls())
    elif proof.surface == "menu":
        image, scene = main_menu(faces, clubs)
    else:
        state = opening if proof.surface == "opening" else turn
        image, scene = hub_scene(faces, hub_bounds, load_art, state, day_face="matchday", turn_face="turn")
        if state["day"] == 1:
            mask_disabled(scene, tuple(hub_bounds["hub.tile.classifica"]))
    base = image, scene, (0, 0, *VIEWPORT)
    if proof.archive:
        base = with_dialog(base, lambda image, scene: archive_dialog(image, scene, proof, info))
    if proof.modal:
        base = with_dialog(base, lambda image, scene: modal(image, scene, proof))
    image, scene, bounds = base
    scene.save(path, image, bounds, f"Campionato Manager: {proof.title}")


def compare(output, proofs):
    fonts, sections = {}, []
    for proof in proofs:
        with Image.open(proof.reference) as reference:
            require(reference.size == tuple(VIEWPORT), f"Invalid native capture: {proof.reference}")
        source = quote(Path(os.path.relpath(proof.reference, output)).as_posix(), safe="/")
        candidate = inline_preview(output / f"archive-{proof.key}.svg", fonts)
        title = html.escape(proof.title)
        sections.append(f"""
<section><h2>{title}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{source}" width="640" height="480" alt="Original: {title}"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate}</figure>
</div></section>""")
    (output / "archive-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Campionato Manager V1 - Career archive and exit</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Campionato Manager: career archive and exit</h1>
<p>Memorizza returns to the open archive. Carica is explicit: select an occupied slot, confirm, then
acknowledge before returning to the saved turn. Slot 3 metadata comes from the pinned save; the original
three-digit year is kept. The lineup warning is conditional. No leaves the career open; S&igrave; returns to the main menu.</p>
<p>DOS pointers remain on the reference side. The last comparison
shows the original launcher as the exit destination; it is not an implemented Android menu. Only
Campionato Manager is in scope. Its career Carica is separate from the launcher's Archivio.</p>
{COMPARE_SCALE_INPUT}
<main>{"".join(sections)}</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--stock-reference", type=Path, required=True)
    parser.add_argument("--stock-captures", type=Path, required=True)
    parser.add_argument("--hub-tiles", type=Path, required=True)
    parser.add_argument("--font-dir", type=Path, required=True)
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    clubs, managers, turn, info = saved_turn(args.stock_reference, "after-round")
    opening_clubs, _, opening, _ = saved_turn(args.stock_reference, "before-formation")
    require(clubs == opening_clubs, "The club order differs across saves")
    require((opening["day"], turn["day"], len(managers)) == (1, 2, 1), "Unexpected archive fixture")
    faces = league_faces(args.font_dir) | {
        "wordmark": args.font_dir.resolve() / "barlowcondensed" / "BarlowCondensed-BlackItalic.ttf",
        "menu-entry": VariableFont(args.font_dir.resolve() / "exo2" / "Exo2[wght].ttf", 750),
        "alert-copy": args.font_dir.resolve() / "rajdhani" / "Rajdhani-Medium.ttf",
    }
    hub_bounds = read_json(ASSETS / "visual" / "layout" / "hub.json")["rectangles"]

    def load_art(_ident, role, _bounds):
        with Image.open(args.hub_tiles / f"{role}.png") as art:
            return art.convert("RGB")

    proofs = comparisons(args.stock_reference.resolve(), args.stock_captures.resolve())
    output.mkdir(parents=True, exist_ok=True)
    for proof in proofs:
        render(output / f"archive-{proof.key}.svg", faces, clubs, managers, opening, turn, info,
               hub_bounds, load_art, proof)
    compare(output, proofs)


if __name__ == "__main__":
    main()
