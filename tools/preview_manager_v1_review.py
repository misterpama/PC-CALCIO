#!/usr/bin/env python3
"""Refresh the DOS comparisons and organize the V1 visual sign-off."""

import argparse
import html
import subprocess
import sys
from collections import Counter
from pathlib import Path

from reconstruct_manager_visuals import ASSETS, MANIFEST, SPEC, read_json, require
from verify_manager_reference import read_verified


EXISTING_PROOFS = (
    ("crest-only-v1-review", "Career setup with supplied crests"),
    ("tactics-v1-review", "Tattiche"),
    ("formazione-v1-review", "Formazione"),
    ("risultati-v1-review", "Risultati"),
    ("classifica-v1-review", "Classifica"),
    ("cassa-v1-review", "Cassa"),
    ("avversari-v1-review", "Avversari"),
    ("risultato-v1-review", "Risultato"),
)


SIGN_OFF = {
    "crest-only-v1-review": "Check the supplied crests, assigned-club states, and setup controls. "
                            "The crests are not certified as the exact DOS-era variants.",
    "sale": "Check the unselected, selected, and listed states, including pricing and disabled offer controls.",
    "arrival": "Check the TV notice and subsequent lineup warning separately from the two Gioca preflights. "
               "In the shared fixture, Lazio sees Avversario and Bari sees Gioca in both registration orders.",
    "risultato-v1-review": "Check the revised score 3 in the 3-3 report separately from the smaller 3 in "
                           "event minutes. Check weight, spacing, and fit at both zoom levels.",
    "finale": "Includes the regular and playoff XIs, final standings, rollover, and the controlled penalties notice.",
}


def proof_link(directory, label, note=""):
    (comparison,) = directory.glob("*-comparison.html")
    href = html.escape(comparison.as_uri(), quote=True)
    detail = f" &mdash; {html.escape(note)}" if note else ""
    return f'<li><a href="{href}">{html.escape(label)}</a>{detail}</li>'


def write_index(output, galleries, has_finale, counts):
    pending = [proof_link(*galleries[key], note) for key, note in SIGN_OFF.items() if key in galleries]
    remaining = [proof_link(*gallery) for key, gallery in galleries.items() if key not in SIGN_OFF]
    finale_note = ("" if has_finale else " The season finale comparisons require local DOS captures.")

    (output / "v1-art-review.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>PC Calcio - V1 visual review</title>
<style>
body {{ color:#edf3f7; background:#19222d; font:17px system-ui,sans-serif; margin:24px; max-width:78ch }}
a {{ color:#a8def4 }} li {{ margin-block:9px }}
</style>
<h1>Campionato Manager: V1 visual review</h1>
<p>Original DOS captures beside independently rendered candidates. These comparisons do not test Android
rendering or touch. The approved illustration treatment is used in these previews, not in the APK.{finale_note}</p>
<h2>Visual baseline and finale comparisons</h2>
<p>Use 1&times; and 2&times; to compare text and numbers by role, layout, controls, and visible states.
The DOS pointer and hover tooltips are intentionally omitted.</p>
<ul>{"".join(pending)}</ul>
<h2>Evidence gaps and behavior differences</h2>
<ul>
<li>The 5&ndash;4 penalties notice was captured from the original DOS renderer with a controlled
debugger intervention. Stock Risultato forces an outright winner in this situation; the image
documents appearance only.</li>
<li>DOS blocks kickoff if the starting goalkeeper is unavailable and permits replacing him with a fit
reserve. The current engine instead treats the absence as confirmable and rejects the swap.</li>
<li>In one original DOS replay, loading slot 8 opened Albo d'oro rather than the pending playoff just saved.
This is not a general rule for DOS archives; the current engine can restore a pending playoff.</li>
</ul>
<p>Visible differences to review: supplied crests and independent artwork do not match DOS sprite pixels.
In Risultato, the replacement score 3 is angular and heavier than the minute figures; its outline and shadow
differ from DOS. The television notice uses an independently drawn camera and a different DINAMIC letterform.
The final shield and ribbon use simplified vector contours.</p>
<p>Resource catalog: {counts["recreated"]} with packaged replacements, {counts["mapped"]} mapped without
packaged replacements, {counts["out_of_scope"]} excluded with evidence, and {counts["unmapped"]} unclassified.
A mapped placement is not a packaged asset.</p>
<h2>Other comparisons</h2>
<ul>{"".join(remaining)}</ul>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("output", "stock-reference", "stock-captures", "replay", "font-dir", "atlas", "portrait"):
        parser.add_argument(f"--{name}", type=Path, required=True)
    parser.add_argument("--existing-reviews", type=Path, help="Include the eight unchanged V1 comparison galleries")
    parser.add_argument("--preflight-captures", type=Path, help="Include the two locally recorded Gioca dialogs")
    parser.add_argument("--finale-captures", type=Path, help="Include the locally recorded season-end states")
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The V1 review must not enter the APK")
    artwork = read_json(SPEC)["approvedPreviewArtwork"]
    read_verified(args.atlas, artwork["hubAtlas"]["sha256"])
    read_verified(args.portrait, artwork["bonusPortraitSource"]["sha256"])

    tools = Path(__file__).resolve().parent
    shared = ("--font-dir", args.font_dir)
    stock = ("--stock-reference", args.stock_reference, "--stock-captures", args.stock_captures)
    fixture = ("--fixture", args.replay / "engine-match.tsv")
    replay = ("--replay", args.replay)
    tiles = ("--hub-tiles", output / "hub" / "tiles")
    enhanced = "--enhanced-art"
    preflight = ("--preflight-captures", args.preflight_captures) if args.preflight_captures else ()
    proofs = (
        ("hub", "Hub and its nine illustrations", "--atlas", args.atlas, "--reference",
         args.stock_captures / "hub-day2.png", enhanced),
        ("arrival", "TV, lineup warnings, and manager handoff", "--stock-reference",
         args.stock_reference, *replay, *tiles, enhanced, *preflight),
        ("archive", "Career archive and exit", *stock, *tiles),
        ("news", "Notizie", *stock, *replay, *tiles),
        ("decisions", "Decisioni economiche", "--stock-reference", args.stock_reference, *fixture, *replay,
         "--stock-capture", args.stock_captures / "decisioni.png", "--portrait", args.portrait, enhanced),
        ("purchase", "Comprare", *stock, *fixture, *replay, enhanced),
        ("sale", "Vendere", *stock, *fixture, enhanced),
    )
    galleries = {}
    for script, label, *options in proofs:
        directory = output / script
        subprocess.run([sys.executable, tools / f"preview_manager_{script}.py", "--output",
                        directory, *shared, *options], check=True)
        galleries[script] = directory, label
    if args.finale_captures:
        directory = output / "finale"
        subprocess.run([sys.executable, tools / "preview_manager_finale.py", "--output", directory,
                        "--captures", args.finale_captures, "--regular-captures",
                        args.stock_reference / "captures", *shared, *tiles], check=True)
        galleries["finale"] = directory, "Season finale, final Classifica, and rollover"
    if args.existing_reviews:
        galleries.update({directory: (args.existing_reviews.resolve() / directory, label)
                          for directory, label in EXISTING_PROOFS})
    counts = Counter(record["status"] for record in read_json(ASSETS / MANIFEST)["resources"])
    write_index(output, galleries, bool(args.finale_captures), counts)


if __name__ == "__main__":
    main()
