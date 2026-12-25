#!/usr/bin/env python3
"""Compare observed Manager registration states with a touch-only setup preview."""

import argparse
import base64
import html
import os
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw

from manager_preview_badges import BADGES as ORIGINAL_BADGES, badge_svg
from manager_preview_league import league_faces
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, Scene, inline_preview, measure_font
from preview_manager_hub import BLACK, DARK_GREEN, DEEP_BLUE, FRAME, GREEN, LIME, PAPER, SHADOW, WHITE, YELLOW, rect
from preview_manager_results import results_wordmark
from reconstruct_manager_visuals import ASSETS, BADGES, VIEWPORT, draw_control_frame, require
from verify_manager_career import OPENING_SNAPSHOTS
from verify_manager_reference import ARCHIVE_PREFIX, STATES, project_fixture, read_verified

TEAL, SELECTED_TEAL, SELECTED_BLUE, RED = "#005961", "#6da6aa", "#6996be", "#ef2000"
CLUB_COUNT = len(BADGES)
BUTTONS = ((336, 97, "Carica", "disk"), (456, 74, "Ritorna", "back"), (544, 74, "Continua", "forward"))


@dataclass(frozen=True)
class Setup:
    key: str
    title: str
    reference: Path
    managers: tuple[tuple[str, int], ...] = ()
    pending_name: str = ""
    loaded: bool = False
    entry_caret: bool = True


def saved_setup(root, snapshots, key):
    offset, checksum = snapshots[key]
    archive = read_verified(root / f"{key}.liga", checksum, skip=ARCHIVE_PREFIX)
    state = project_fixture(archive, offset)
    managers = tuple((manager["name"], manager["team_word_1"])
                     for manager in state["managers"] if manager["name"])
    return tuple(club["short_name"] for club in state["teams"][:CLUB_COUNT]), managers


def comparisons(stock, replay):
    clubs, juventus = saved_setup(stock / "states", STATES, "after-round")
    replay_clubs, two = saved_setup(replay, OPENING_SNAPSHOTS, "opening-home")
    require(clubs == replay_clubs and len(set(clubs)) == CLUB_COUNT, "Club order differs between setup fixtures")
    require(len(juventus) == 1 and len(two) == 2, "Unexpected number of registered managers")
    captures = stock / "captures"
    rec = replay / "captures"
    return clubs, (
        Setup("blank", "Blank on re-entry, despite an existing archive", captures / "56-blank-despite-archive.png"),
        Setup("name-entered", "First name entered; waiting for a club", captures / "26-manager-team-selection.png",
              pending_name=juventus[0][0]),
        Setup("one-manager", "Juventus assigned; the next manager row is ready",
              captures / "27-manager-juventus-selected.png", juventus),
        Setup("second-name-entered", "Second name entered; Continua remains unstippled",
              rec / "head-to-head-selection.png", (("juv", juventus[0][1]),), "bre"),
        Setup("two-managers", "Two managers in registration order: Bari, then Lazio", rec / "f-two-profiles.png", two),
        Setup("reverse-order", "Reverse registration order: Lazio, then Bari", rec / "f-reverse-two-profiles.png",
              two[::-1]),
    )


def shade(scene, pattern, bounds, part):
    x, y, w, h = bounds
    scene.elements.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="url(#{pattern})" '
                          f'data-muted="{part}" shape-rendering="crispEdges" aria-hidden="true"/>')


def columns(draw, scene, proof, pattern):
    for index, title in enumerate(("INTRODUCI IL TUO NOME", "SELEZIONA UNA SQUADRA")):
        x = 1 + index * 320
        rect(draw, (x, 1, 318, 478), FRAME, BLACK)
        rect(draw, (x + 1, 6, 316, 32), SHADOW)
        rect(draw, (x + 1, 6, 316, 1), LIME)
        rect(draw, (x + 1, 7, 316, 27), GREEN)
        rect(draw, (x + 1, 34, 316, 1), DARK_GREEN)
        rect(draw, (x + 1, 35, 316, 1), BLACK)
        scene.text(title, (x + 1 + index * 5, 13, 316, 14), face="label", tracking=0.15, align="center",
                   fixed_cap_height=True)
        if bool(index) != bool(proof.pending_name):
            shade(scene, pattern, (x + 1, 7, 316, 27), "club-heading" if index else "name-heading")


def manager_rows(draw, scene, clubs, proof):
    current = len(proof.managers)
    for index in range(CLUB_COUNT):
        y = 62 + index * 17
        selected = index == current and not proof.loaded
        assigned = index < current
        name, club = proof.managers[index] if assigned else (proof.pending_name if selected else "", None)
        name_fill, club_fill = (SELECTED_TEAL, SELECTED_BLUE) if selected else (
            (DEEP_BLUE, TEAL) if assigned or proof.loaded else (TEAL, DEEP_BLUE))
        if selected:
            rect(draw, (9, y - 2, 301, 19), WHITE)
        rect(draw, (11, y, 23, 15), PAPER if selected else BLACK)
        rect(draw, (34, y, 116, 15), name_fill)
        rect(draw, (150, y, 1, 15), BLACK)
        rect(draw, (151, y, 157, 15), club_fill)
        ink = BLACK if selected else WHITE
        scene.elements.append(f'<g data-manager-row="{index + 1}" data-current="{str(selected).lower()}">')
        if not proof.loaded or assigned:
            scene.text(str(index + 1), (11, y + 3, 23, 9), face="label", color=ink, align="center")
        if name:
            scene.text(name, (35, y + 3, 114, 9), face="label", color=ink, align="center", fixed_cap_height=True)
        if club is not None:
            scene.text(clubs[club], (152, y + 3, 155, 9), face="label", color=ink, align="center",
                       fixed_cap_height=True)
        scene.elements.append("</g>")


def player_card(draw, scene, proof):
    rect(draw, (8, 390, 304, 76), BLACK)
    rect(draw, (9, 391, 302, 74), WHITE)
    rect(draw, (11, 393, 298, 70), BLACK)
    rect(draw, (11, 418, 298, 21), TEAL)
    rect(draw, (11, 440, 298, 23), DEEP_BLUE)
    number = str(1 if proof.loaded else len(proof.managers) + 1)
    face = measure_font(scene.faces["matchday"])
    left, top, right, bottom = face.getbbox(number)
    number_width = (right - left) * 18 / (bottom - top)
    label_width, gap = 190, 8
    start = (320 - label_width - gap - number_width) / 2
    scene.text("GIOCATORE", (start, 396, label_width, 18), face="heading", align="center")
    scene.text(number, (start + label_width + gap, 396, number_width, 18), face="matchday",
               align="center", color=RED)
    if proof.pending_name:
        scene.text(proof.pending_name, (12, 421, 296, 14), face="label", color=YELLOW, align="center")
    elif not proof.managers and proof.entry_caret:
        rect(draw, (162, 424, 4, 12), SELECTED_TEAL)


def club_grid(draw, scene, clubs, taken, pattern, original_badges, supplied_crests):
    tile_width = 48
    for index, name in enumerate(clubs):
        row, column = divmod(index, 4)
        x, y = 358 + column * 64, 49 + row * 77
        height = 65 if index == 3 else 64
        rect(draw, (x + 2, y + 2, tile_width, height), SHADOW)
        rect(draw, (x, y, tile_width, height), WHITE)
        scene.elements.append(f'<g data-club-tile="{index}" data-taken="{str(index in taken).lower()}">')
        if supplied_crests:
            scene.elements.append(
                f'<image href="{supplied_crests[index]}" x="{x}" y="{y}" width="{tile_width}" height="{height}" '
                f'image-rendering="pixelated" role="img" aria-label="{html.escape(name)}"/>'
            )
        elif original_badges:
            scene.elements.append(badge_svg(name, tile_width, x=x, y=y + (height - tile_width) / 2))
        else:
            scene.text(name, (x + 1, y + 27, tile_width - 2, 9), face="label", color=BLACK, align="center")
        if index in taken:
            shade(scene, pattern, (x, y, tile_width, height), "assigned-club")
        scene.elements.append("</g>")


def control_board(viewport, scene, proof, pattern):
    draw = ImageDraw.Draw(viewport)
    for x, width, label, symbol in BUTTONS:
        y = 437
        button = draw_control_frame(width, 29, PAPER, SHADOW)
        viewport.paste(button, (x, y), button)
        draw.polygon(((x + 3, y + 3), (x + 28, y + 3), (x + 20, y + 24), (x + 3, y + 24)), fill=GREEN)
        for i in range(3):
            draw.line((x + 4 + i * 5, y + 23, x + 13 + i * 5, y + 4), fill="#c6d486")
        if symbol == "disk":
            rect(draw, (x + 7, y + 5, 16, 16), "#0000cf", DEEP_BLUE)
            rect(draw, (x + 9, y + 5, 11, 5), PAPER)
            rect(draw, (x + 17, y + 6, 2, 3), SHADOW)
        else:
            direction = -1 if symbol == "back" else 1
            draw.polygon([(x + 13 + direction * u, y + v) for u, v in
                          ((8, 12), (0, 5), (0, 9), (-7, 9), (-7, 15), (0, 15), (0, 19))], fill=WHITE)
        scene.text(label, (x + 27, y + 9, width - 32, 9), face="label", color=BLACK, align="center",
                   hotkey=(0, RED))
        if symbol == "forward" and (not proof.managers or proof.loaded):
            shade(scene, f"{pattern}-control", (x, y, width - 2, 28), "continue")


def setup_scene(faces, clubs, proof, *, original_badges=False, supplied_crests=()):
    viewport = Image.new("RGB", VIEWPORT, WHITE)
    draw, scene = ImageDraw.Draw(viewport), Scene(faces)
    pattern = f"setup-stipple-{proof.key}"
    stencils = "".join(
        f'<pattern id="{key}" width="2" height="2" patternUnits="userSpaceOnUse">'
        f'<path d="M0 0h1v1H0zM1 1h1v1H1z" fill="{ink}" shape-rendering="crispEdges"/></pattern>'
        for key, ink in ((pattern, BLACK), (f"{pattern}-control", SHADOW))
    )
    scene.elements.append(f"<defs>{stencils}</defs>")
    columns(draw, scene, proof, pattern)
    manager_rows(draw, scene, clubs, proof)
    player_card(draw, scene, proof)
    taken = set() if proof.loaded else {club for _, club in proof.managers}
    club_grid(draw, scene, clubs, taken, pattern, original_badges, supplied_crests)
    results_wordmark(viewport, scene, offset=(450, 314))
    control_board(viewport, scene, proof, pattern)
    return viewport, scene


def render(path, faces, clubs, proof, *, original_badges=False, supplied_crests=()):
    viewport, scene = setup_scene(faces, clubs, proof, original_badges=original_badges,
                                  supplied_crests=supplied_crests)
    scene.save(path, viewport, (0, 0, *VIEWPORT), f"Campionato Manager setup: {proof.title}")


def badge_gallery(output, clubs):
    directory = output / "badges"
    directory.mkdir(exist_ok=True)
    cards = []
    for club in clubs:
        asset = directory / f"{club.lower()}.svg"
        asset.write_text(badge_svg(club, 256) + "\n", encoding="utf-8")
        url = asset.relative_to(output).as_posix()
        name, motif = html.escape(club), html.escape(ORIGINAL_BADGES[club].motif)
        cards.append(f'<figure><a href="{url}" aria-label="{name}: open the SVG">'
                     f'<img src="{url}" width="112" height="112" alt="{motif}"></a>'
                     f'<figcaption><strong>{name}</strong><br>{motif}</figcaption></figure>')
    return f'<section><h2>Draft artwork used in the layout preview</h2><div class="badge-gallery">{"".join(cards)}</div></section>'


def supplied_crest_urls():
    urls = []
    for index in range(CLUB_COUNT):
        source = ASSETS / "crests" / f"team-{index:02}.png"
        with Image.open(source) as image:
            require(image.mode == "RGBA" and image.size == (48, 65 if index == 3 else 64),
                    f"Unexpected crest dimensions or transparency: {source}")
        urls.append("data:image/png;base64," + base64.b64encode(source.read_bytes()).decode("ascii"))
    return tuple(urls)


def supplied_crest_gallery(clubs, urls):
    cards = []
    for club, url in zip(clubs, urls, strict=True):
        name = html.escape(club)
        cards.append(f'<figure><img src="{url}" width="48" alt="{name} crest">'
                     f'<figcaption><strong>{name}</strong></figcaption></figure>')
    return f'<section><h2>Supplied Android crests</h2><div class="badge-gallery">{"".join(cards)}</div></section>'


def compare(output, proofs, *, gallery="", supplied_crests=False):
    fonts, sections = {}, []
    for proof in proofs:
        with Image.open(proof.reference) as reference:
            require(reference.size == tuple(VIEWPORT), f"Invalid native capture: {proof.reference}")
        source = (proof.reference.resolve().as_uri() if supplied_crests else
                  quote(Path(os.path.relpath(proof.reference, output)).as_posix(), safe="/"))
        candidate = inline_preview(output / f"setup-{proof.key}.svg", fonts)
        title = html.escape(proof.title)
        sections.append(f"""
<section><h2>{title}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{source}" width="640" height="480" alt="Original: {title}"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate}</figure>
</div></section>""")
    if supplied_crests:
        crest_note = ("Team tiles use the same supplied PNGs as the Android build, without added labels. "
                      "These are the supplied variants, not a claim that they match the historical DOS artwork.")
    elif gallery:
        crest_note = ("Team tiles show only the badge, without an added club name. The artwork here is draft "
                      "art used to verify the layout, not the official club crests.")
    else:
        crest_note = ("Period crest artwork is pending; the candidate labels the exact 18 club positions "
                      "without copying crests.")
    (output / "setup-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Campionato Manager V1 - Setup</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
.badge-gallery {{ display:grid; grid-template-columns:repeat(auto-fill, minmax(140px, 1fr));
                  gap:12px; max-width:980px; margin-bottom:28px }}
.badge-gallery figure {{ text-align:center; background:#28272b; border-radius:8px; padding:8px 4px }}
.badge-gallery img {{ image-rendering:auto; display:block; margin:auto }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Campionato Manager: career setup</h1>
<p>Six DOS snapshots show registration from a blank slate through two managers. A typed name does not yet
assign a club. Already assigned clubs are stippled. In the captured second-name state, Continua is not
stippled even though the second club has not been chosen; the result of pressing it there is not shown.</p>
<p>{crest_note} DOS mouse pointers and hover hints stay on the reference side. The bar in the blank name field
is a text-entry caret, not a mouse pointer. These are visual states, not tests of Android input or navigation.</p>
{COMPARE_SCALE_INPUT}
<main>{gallery}{"".join(sections)}</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--stock-reference", type=Path, required=True)
    parser.add_argument("--replay", type=Path, required=True)
    parser.add_argument("--font-dir", type=Path, required=True)
    badges = parser.add_mutually_exclusive_group()
    badges.add_argument("--original-badges", action="store_true", help="Render and export the original club-inspired badges")
    badges.add_argument("--supplied-crests", action="store_true", help="Use the crest PNGs from the Android assets")
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    clubs, proofs = comparisons(args.stock_reference.resolve(), args.replay.resolve())
    if args.original_badges:
        require(set(clubs) == set(ORIGINAL_BADGES), "Original badges must cover the verified setup clubs")
    crests = supplied_crest_urls() if args.supplied_crests else ()
    faces = league_faces(args.font_dir) | {
        "wordmark": args.font_dir.resolve() / "barlowcondensed" / "BarlowCondensed-BlackItalic.ttf",
    }
    output.mkdir(parents=True, exist_ok=True)
    for proof in proofs:
        render(output / f"setup-{proof.key}.svg", faces, clubs, proof, original_badges=args.original_badges,
               supplied_crests=crests)
    gallery = (supplied_crest_gallery(clubs, crests) if crests else
               badge_gallery(output, clubs) if args.original_badges else "")
    compare(output, proofs, gallery=gallery, supplied_crests=bool(crests))


if __name__ == "__main__":
    main()
