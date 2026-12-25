#!/usr/bin/env python3
"""Build a local before/after review of the Manager illustration refresh."""

import argparse
import html
from pathlib import Path

from PIL import Image

import manager_preview_modern_art as art
import preview_manager_decisions as decisions
import preview_manager_purchase as purchase
import preview_manager_sale as sale
from manager_preview_league import league_faces, recorded_league
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, image_element, inline_preview
from preview_manager_arrival import camera_art, television_notice
from preview_manager_hub import hub_scene, tile_art_rect
from preview_manager_tactics import sprite, with_dialog
from reconstruct_manager_visuals import ASSETS, MANIFEST, SPEC, VIEWPORT, read_json, require

SCREENS = (
    ("hub", "Hub: all nine illustrations"),
    ("tv", "Next turn: television rights"),
    ("decisioni", "Decisioni economiche: team bonus portrait"),
    ("comprare", "Comprare: player market and offers"),
    ("vendere", "Vendere: shared safe in the sale market"),
)


def illustration_view(role, image, size):
    width, height = size
    resolution = size if image.size != size else None
    return (f'<svg class="native-view" width="{width}" height="{height}" role="img" '
            f'aria-label="{role}">{image_element(image, logical_size=resolution)}</svg>')


def comparison(output, tile_pairs):
    fonts, details, screens = {}, [], []
    for role, before, after in tile_pairs:
        title = role.capitalize()
        details.append(f"""
<article><h3>{title}</h3><div class="tile-pair">
<figure><figcaption>Previous</figcaption>{illustration_view(f"Previous {title}", before, before.size)}</figure>
<figure><figcaption>Enhanced</figcaption>{illustration_view(f"Enhanced {title}", after, before.size)}</figure>
</div></article>""")
    for key, title in SCREENS:
        before = inline_preview(output / f"{key}-previous.svg", fonts)
        after = inline_preview(output / f"{key}-enhanced.svg", fonts)
        screens.append(f"""
<section id="{key}"><h2>{html.escape(title)}</h2><div class="screens">
<figure><figcaption>Previous V1 proof</figcaption>{before}</figure>
<figure><figcaption>Same artwork, enhanced</figcaption>{after}</figure>
</div></section>""")
    navigation = " · ".join(f'<a href="#{key}">{key.upper() if key == "tv" else key.capitalize()}</a>'
                            for key, _ in SCREENS)
    (output / "art-enhancement-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Campionato Manager V1 - Artwork enhancement</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#19222d; color:#edf3f7; margin:clamp(12px,2vw,24px) }}
a {{ color:#a8def4 }} section {{ margin-block:28px }} figure {{ margin:0 }}
figcaption {{ margin:0 0 6px; color:#e0eaf0; font-size:14px }}
.tiles {{ display:grid; grid-template-columns:repeat(auto-fit,minmax(min(100%, 238px),1fr));
          gap:12px; max-width:1100px }}
.tiles article {{ border:1px solid #53677a; border-radius:8px; padding:10px; overflow:auto }}
.tiles h3 {{ margin:0 0 8px; font-size:15px }}
.tile-pair {{ display:flex; gap:12px }}
.screens {{ display:flex; flex-wrap:wrap; gap:16px; overflow:auto }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Campionato Manager: existing artwork, enhanced</h1>
<p>These are the same scenes and crops, not new illustrations. The enhanced version uses
cleaner source detail, smoother edges and richer color in the same 640 &times; 480 layout.
The previous proof is on the left. Use 2x to inspect the differences.</p>
<nav aria-label="Full-size proofs">{navigation}</nav>
{COMPARE_SCALE_INPUT}
<main>
<section aria-label="All nine tile illustrations">
<h2>Hub illustrations at game size</h2><div class="tiles">{"".join(details)}</div>
</section>
{"".join(screens)}
</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("output", "stock-reference", "replay", "hub-tiles", "font-dir", "atlas", "portrait"):
        parser.add_argument(f"--{name}", type=Path, required=True)
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    output.mkdir(parents=True, exist_ok=True)

    fonts = args.font_dir.resolve()
    faces = league_faces(fonts)
    decision_faces = faces | {"wordmark": fonts / "barlowcondensed" / "BarlowCondensed-BlackItalic.ttf"}
    league = recorded_league(args.replay / "engine-match.tsv")
    captures = args.stock_reference / "captures"
    decision_case = decisions.recorded_decisions(league, args.stock_reference, captures / "decisioni.png",
                                                 args.replay)[0]
    purchase_case = purchase.recorded_purchases(league, args.stock_reference, captures, args.replay)[1]
    sale_input = sale.recorded_roster(league, args.stock_reference)
    resources = {r["id"]: r for r in read_json(ASSETS / MANIFEST)["resources"]}
    back = sprite(ASSETS, resources, "tattiche.control.900.primary")
    bounds = read_json(ASSETS / "visual" / "layout" / "hub.json")["rectangles"]
    tv_spec = read_json(SPEC)["arrivalNotices"]["television"]
    previous_tiles, enhanced_tiles = {}, {}
    with Image.open(args.atlas) as source:
        atlas = source.convert("RGB")
    require(atlas.size == (1774, 887), "Unexpected Hub source atlas dimensions")
    for ident, placement in bounds.items():
        role = ident.rsplit(".", 1)[-1]
        with Image.open(args.hub_tiles / f"{role}.png") as image:
            previous_tiles[role] = image.convert("RGB")
        enhanced_tiles[role] = art.tile(atlas, role, tile_art_rect(role, placement)[2:])
    with Image.open(args.portrait) as source:
        previous_portrait = decisions.portrait_art(source)
        enhanced_portrait = art.bonus_portrait(source, decisions.PORTRAIT_SIZE)

    variants = (
        ("previous", previous_tiles, camera_art, previous_portrait, purchase.safe_icon),
        ("enhanced", enhanced_tiles, art.broadcast_camera, enhanced_portrait, art.market_safe),
    )
    area = (0, 0, *VIEWPORT)
    for suffix, tiles, draw_camera, portrait, draw_safe in variants:
        hub_image, hub = hub_scene(faces, bounds, lambda _, role, _area: tiles[role], league.state,
                                   day_face="matchday", turn_face="turn")
        hub.save(output / f"hub-{suffix}.svg", hub_image, area, "Both notices acknowledged")
        tv_image, tv, _ = with_dialog(
            (hub_image, hub, area),
            lambda image, scene: television_notice(image, scene, tv_spec, draw_camera=draw_camera),
        )
        tv.save(output / f"tv-{suffix}.svg", tv_image, area, "Next turn: television rights")
        decisions.render(output / f"decisioni-{suffix}.svg", decision_faces, decision_case, back, portrait)
        purchase.render(output / f"comprare-{suffix}.svg", faces, purchase_case, back, draw_safe=draw_safe)
        sale.render(output / f"vendere-{suffix}.svg", faces, *sale_input, back, sale.CASES[1], draw_safe=draw_safe)
    comparison(output, ((role, before, enhanced_tiles[role]) for role, before in previous_tiles.items()))


if __name__ == "__main__":
    main()
