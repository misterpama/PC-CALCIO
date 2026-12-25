#!/usr/bin/env python3
"""Compare observed Manager turn handoffs and notices with the V1 candidate."""

import argparse
import html
from pathlib import Path

from PIL import Image, ImageDraw

from manager_preview_league import league_faces, recorded_league
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, inline_preview
from preview_manager_archive import Proof, alert_copy, button, frame, modal, modal_title
from preview_manager_decisions import mask_disabled
from preview_manager_hub import BLACK, FOOTER, hub_scene, rect, stipple
from preview_manager_tactics import with_dialog
from reconstruct_manager_visuals import ASSETS, SPEC, VIEWPORT, read_json, require
from verify_manager_career import OPENING_SNAPSHOTS
from verify_manager_reference import ARCHIVE_PREFIX, project_fixture, read_verified


def camera_art(scene):
    scene.elements.append('''
<g transform="translate(134 118)" role="img" aria-label="Television camera illustration">
<path d="M1 15 21 9l13 6 13-7 32 7 11 15-3 23-25 10-35-9-5-8-21-9z"
      fill="#44474a" stroke="#26282a" stroke-width="2"/>
<path d="M4 13 22 8l13 7 12-6 28 6 8 9-44 4-16-9-19 2z" fill="#b4b6b5"/>
<path d="M6 22 23 17v24L6 35zM33 31l23 3v15l-23-4z" fill="#232529"/>
<path d="M37 9V2h25l9 5-11 5-6-4H44v4z" fill="#515456"/>
<path d="M40 11l1-7h20l5 3M43 32l11 1m-11 4 11 1m-11 4 11 1"
      fill="none" stroke="#cccecb" stroke-width="2"/>
<path d="M68 28l26-4 14 7 4 22-12 15-28-3-7-11z" fill="#727779" stroke="#252729" stroke-width="2"/>
<path d="M72 29l13-3m-10 7 12-2m-11 6 11-2m-10 6 10-2m-10 6 10-2m-10 6 10-2"
      fill="none" stroke="#bfc2bd" stroke-width="2"/>
<ellipse cx="104" cy="47" rx="13" ry="21" transform="rotate(13 104 47)"
         fill="#303538" stroke="#c6c8c3" stroke-width="2"/>
<ellipse cx="104" cy="47" rx="8" ry="15" transform="rotate(13 104 47)" fill="#112d3b"/>
<path d="M100 48q1-9 5-11l4 4-3 9-6 4z" fill="#40799a"/>
<path d="M29 51l20 5-3 10-20-4z" fill="#333638"/>
</g>''')


def television_notice(image, scene, spec, *, draw_camera=camera_art):
    draw = ImageDraw.Draw(image)
    frame(draw, spec["bounds"])
    stipple(draw, (133, 116, 240, 60), "#dfdfdf", "#e7e7e7")
    rect(draw, (344, 124, 164, 25), BLACK)
    rect(draw, (344, 150, 164, 26), "#004975")
    draw.line((344, 150, 507, 150), fill="#a2d324")
    draw_camera(scene)
    scene.text("CANAL TV", (363, 127, 131, 18), face="heading", align="center")
    scene.text("DINAMIC", (362, 154, 131, 18), color="#6da6aa", face="tile", align="center")
    for y, line in ((206, "La televisione ha comprato i diritti di trasmissione della"),
                    (226, "partita che disputerai.")):
        scene.text(line, (147, y, 352, 9), face="label", color=BLACK, fixed_cap_height=True)
    millions = spec["revenueLire"] // 1_000_000
    scene.text(f"Le tue entrate aumentano di {millions} milioni", (147, 266, 329, 12),
               face="label", color=BLACK, align="center", fixed_cap_height=True)
    stipple(draw, (132, 326, 377, 15), "#e8e8e8", "#f0f0f0")
    button(draw, scene, spec["button"], "Continua")


def lineup_preflight(image, scene, spec):
    draw = ImageDraw.Draw(image)
    modal_title(draw, scene, spec["bounds"], "Formazione")
    if "acknowledgeButton" in spec:
        alert_copy(scene, "Attenzione !! Hai il portiere infortunato o squalificato.",
                   184, 223, 286, align="left", tracking=-.25, color="#a2d324")
        alert_copy(scene, "Non puoi giocare senza lui. Controlla la tua formazione.",
                   184, 237, 286, align="left", tracking=-.25, color="#a2d324")
        button(draw, scene, spec["acknowledgeButton"], "Ok")
        return
    alert_copy(scene, "Attenzione !! Ci sono delle defezione nell'undici iniziale.",
               188, 202, 280, align="left", tracking=-.25, emphasis=(0, 13, "#ef2000"))
    alert_copy(scene, "Vuoi continuare?", 188, 216, 270, align="left")
    alert_copy(scene, "NOTA: Se continui, i giocatori indisponibili NON",
               188, 244, 270, align="left", color="#717171")
    alert_copy(scene, "appariranno nella partita.", 188, 258, 270, align="left", color="#717171")
    button(draw, scene, spec["cancelButton"], "No")
    button(draw, scene, spec["continueButton"], "S\u00ec")


def fixture_handoffs(replay, spec):
    require(list(FOOTER[-1][0]) == spec["footerBounds"], "Shared fixture footer placement changed")
    offset, checksum = OPENING_SNAPSHOTS["opening-away"]
    archive = read_verified(replay / "opening-away.liga", checksum, skip=ARCHIVE_PREFIX)
    state = project_fixture(archive, offset)
    fixture = state["schedule_records"][0]
    home, away = fixture["team_a_id"], fixture["team_b_id"]
    clubs = {club["team_id"]: club["short_name"] for club in state["teams"][:18]}
    managers = [m for m in state["managers"] if m["name"]]
    require(len(managers) == 2 and {m["team_word_1"] for m in managers} == {home, away}
            and fixture["round"] == 1 and not fixture["played"], "Unexpected shared opening fixture")
    for pair, order in zip(spec["registrationOrders"], (managers, managers[::-1]), strict=True):
        require([clubs[m["team_word_1"]] for m in order] == pair["order"], "Unexpected manager order")
        for club, key, reference in zip((away, home), ("away", "home"), pair["captures"], strict=True):
            slot, manager = next((i + 1, m) for i, m in enumerate(order) if m["team_word_1"] == club)
            title = f"{' then '.join(pair['order'])} registered: {clubs[club]} (manager {slot})"
            proof = Proof(f"{pair['key']}-{key}", title, replay / "captures" / reference, "hub")
            yield proof, {"day": fixture["round"], "home": clubs[home], "away": clubs[away],
                          "club": clubs[club], "manager": manager["name"], "turn": slot,
                          "handoff": club == away}


def comparison(output, proofs):
    fonts, sections = {}, []
    for proof in proofs:
        with Image.open(proof.reference) as reference:
            require(reference.size == tuple(VIEWPORT), f"Invalid native capture: {proof.reference}")
        candidate = inline_preview(output / f"arrival-{proof.key}.svg", fonts)
        title = html.escape(proof.title)
        sections.append(f"""
<section id="{proof.key}"><h2>{title}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{proof.reference.as_uri()}" width="640" height="480" alt="Original: {title}"></figure>
<figure><figcaption>V1 candidate</figcaption>{candidate}</figure>
</div></section>""")
    handoff_intro = """
<p><a href="#home-first-away">Jump to the shared fixture</a>.
Lazio goes first in both registration orders. Avversario hands control to Bari without
playing the match; only Bari sees Gioca. The header stays Bari vs Lazio and Classifica
remains unavailable. The candidate omits the DOS pointer and hover tooltip.</p>""" if any(
        proof.key == "home-first-away" for proof in proofs
    ) else ""
    preflight_intro = """
<p><a href="#preflight">Jump to Gioca preflight</a>.
The separate confirmation appears after pressing Gioca with unavailable starters.
No cancels; S&igrave; proceeds without those players. An unavailable starting goalkeeper
<a href="#goalkeeper-block">blocks kickoff</a> until the lineup is changed.</p>""" if any(
        proof.key == "preflight" for proof in proofs
    ) else ""
    (output / "arrival-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Campionato Manager V1 - Notices and shared fixture</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
a {{ color:#9ccfff }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Campionato Manager: next-turn notices and shared fixture</h1>
<p>After Continua in the match report, the next Hub is already visible behind a television notice
if applicable. Dismiss it before the conditional lineup warning. The recorded award is 850 million
lire. With both notices dismissed, the same turn remains visible. The television camera is an
independently drawn illustration. The reference cursor is not present in the candidate.</p>
{handoff_intro}
{preflight_intro}
{COMPARE_SCALE_INPUT}
<main>{"".join(sections)}</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--stock-reference", type=Path, required=True)
    evidence = parser.add_mutually_exclusive_group(required=True)
    evidence.add_argument("--league-fixture", type=Path, help="Build just the next-turn notice comparison")
    evidence.add_argument("--replay", type=Path, help="Include the shared-fixture handoff captures")
    parser.add_argument("--hub-tiles", type=Path, required=True)
    parser.add_argument("--font-dir", type=Path, required=True)
    parser.add_argument("--preflight-captures", type=Path, help="Local DOS captures of the two Gioca preflight states")
    parser.add_argument("--enhanced-art", action="store_true", help="Use the approved TV camera finish")
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    captures = args.stock_reference.resolve() / "captures"
    visual_spec = read_json(SPEC)
    spec = visual_spec["arrivalNotices"]
    proofs = (
        Proof("tv", "Next turn: television rights", captures / spec["television"]["capture"], "hub", modal="tv"),
        Proof("lineup", "After television: check the starting eleven",
              captures / spec["lineup"]["capture"], "hub", modal="lineup"),
        Proof("hub", "Both notices acknowledged", captures / spec["hub"]["capture"], "hub"),
    )
    faces = league_faces(args.font_dir) | {
        "alert-copy": args.font_dir.resolve() / "rajdhani" / "Rajdhani-Medium.ttf",
    }
    bounds = read_json(ASSETS / "visual" / "layout" / "hub.json")["rectangles"]
    replay = args.replay.resolve() if args.replay else None
    league = recorded_league(replay / "engine-match.tsv" if replay else args.league_fixture)

    def tile(_id, role, _bounds):
        with Image.open(args.hub_tiles / f"{role}.png") as art:
            return art.convert("RGB")

    image, scene = hub_scene(faces, bounds, tile, league.state, day_face="matchday", turn_face="turn")
    base = image, scene, (0, 0, *VIEWPORT)
    draw_camera = camera_art
    if args.enhanced_art:
        from manager_preview_modern_art import broadcast_camera

        draw_camera = broadcast_camera
    output.mkdir(parents=True, exist_ok=True)
    variants = {
        "tv": lambda image, scene: television_notice(image, scene, spec["television"], draw_camera=draw_camera),
        "lineup": lambda image, scene: modal(image, scene, proofs[1]),
    }
    for proof in proofs:
        background, candidate, area = with_dialog(base, variants[proof.key]) if proof.modal else base
        candidate.save(output / f"arrival-{proof.key}.svg", background, area, proof.title)
    handoffs = []
    if replay:
        for proof, state in fixture_handoffs(replay, visual_spec["fixtureHandoff"]):
            image, scene = hub_scene(faces, bounds, tile, state)
            mask_disabled(scene, bounds["hub.tile.classifica"])
            scene.save(output / f"arrival-{proof.key}.svg", image, (0, 0, *VIEWPORT), proof.title)
            handoffs.append(proof)
    preflights = []
    if args.preflight_captures:
        for variant, key, title in (
            ("unavailableStarters", "preflight", "Gioca: unavailable starters confirmation"),
            ("goalkeeperBlock", "goalkeeper-block", "Gioca: unavailable goalkeeper blocks kickoff"),
        ):
            spec = visual_spec["lineupPreflight"][variant]
            capture = args.preflight_captures.resolve() / spec["capture"]
            read_verified(capture, spec["sha256"])
            proof = Proof(key, title, capture, "hub")
            image, scene = hub_scene(faces, bounds, tile, spec["referenceTurn"],
                                     day_face="matchday", turn_face="turn")
            image, scene, area = with_dialog((image, scene, (0, 0, *VIEWPORT)),
                                             lambda image, scene: lineup_preflight(image, scene, spec))
            scene.save(output / f"arrival-{key}.svg", image, area, proof.title)
            preflights.append(proof)
    comparison(output, (*proofs, *handoffs, *preflights))


if __name__ == "__main__":
    main()
