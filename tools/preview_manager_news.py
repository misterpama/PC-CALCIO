#!/usr/bin/env python3
"""Rebuild the four recorded Notizie views over the independent Manager Hub."""

import argparse
import html
import os
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import quote

from PIL import Image, ImageDraw

from manager_preview_league import MANAGED_CLUB, league_faces, recorded_league
from manager_preview_svg import COMPARE_SCALE_CSS, COMPARE_SCALE_INPUT, inline_preview
from preview_manager_decisions import bevel, mask_disabled
from preview_manager_hub import BLACK, BLUE, DARK_GREEN, DEEP_BLUE, FRAME, GREEN, PAPER, SHADOW, WHITE
from preview_manager_hub import hub_scene, match_ball, rect, stipple
from preview_manager_purchase import market_snapshot, market_turn
from preview_manager_tactics import with_dialog
from reconstruct_manager_visuals import ASSETS, VIEWPORT, read_json, require
from verify_manager_career import SNAPSHOTS
from verify_manager_reference import STATES

FADED_BLUE, PALE_BLUE, RED = "#6996be", "#aebed3", "#ef2000"
FILTERS = ("Mercato", "Squalifiche", "Infortuni")
NEWS_TYPES = {0: "Mercato", 3: "Mercato", 8: "Squalifiche", 9: "Squalifiche", 6: "Infortuni", 7: "Infortuni"}
MARKET_ACTIONS = {0: "ha messo in vendita", 3: "ha comprato"}
INJURY_CONTEXT = {6: "durante la partita", 7: "durante l'allenamento"}


@dataclass(frozen=True)
class Article:
    event: int
    club: str
    lines: tuple


@dataclass(frozen=True)
class NewsProof:
    key: str
    title: str
    reference: Path
    turn: dict
    topic: str
    articles: tuple
    standings_available: bool


def articles_for(records, clubs, club_names, raw_teams, published_day, topics):
    articles = {topic: [] for topic in topics}
    for record in records:
        event, day, club_id, _ = record["byte_fields"]
        topic = NEWS_TYPES.get(event)
        if day > published_day or topic not in articles:
            continue
        club, name = club_names[club_id], record["name"]
        if event in MARKET_ACTIONS:
            price = f"{int(record['double_field']) // 1_000_000:,}".replace(",", ".")
            lines = (f"Nella giornata {day}, la squadra {club}",
                     f"{MARKET_ACTIONS[event]} {name}", f"per {price} milioni")
        else:
            opening = f"Nella giornata {day}, {name} della squadra {club}"
            if event in INJURY_CONTEXT:
                lines = (opening, f"si \u00e8 infortunato {INJURY_CONTEXT[event]}")
            else:
                _, players, _, _ = clubs[club_id]
                names = raw_teams[club_id]["players"]
                terms = [player[10] for player, meta in zip(players, names, strict=True)
                         if meta["surname"] == name and player[8] in (2, 3)]
                require(len(terms) == 1 and terms[0] > 0, f"Unverified suspension article: {name}")
                term = "una partita" if terms[0] == 1 else f"{terms[0]} partite"
                lines = (opening, f"\u00e8 stato squalificato per {term}", "per espulsione")
        articles[topic].append(Article(event, club, lines))
    return articles


def recorded_news(root, snapshots, key, club, league, published_day, topics):
    (fixtures, clubs, _), source = market_snapshot(root, snapshots, key)
    turn = market_turn(fixtures, source, club, league.clubs)
    return turn, articles_for(source["auxiliary_records"], clubs, league.clubs, source["teams"], published_day, topics)


def comparisons(league, stock_reference, captures, replay):
    stock, news = recorded_news(stock_reference / "states", STATES, "after-round", MANAGED_CLUB, league, 1, FILTERS)
    inter, inter_news = recorded_news(replay, SNAPSHOTS, "purchase", 12, league, 1, ("Mercato",))
    require(tuple(map(len, news.values())) == (3, 3, 4), "Unexpected published Juventus news")
    require([a.event for a in inter_news["Mercato"]] == [0, 3], "Expected listing and purchase for Inter")
    reports = [
        NewsProof(key, title, captures / capture, stock, topic, tuple(news[topic]), True)
        for key, title, capture, topic in (
            ("mercato", "Mercato: three players listed", "notizie.png", "Mercato"),
            ("squalifiche", "Squalifiche: three match bans", "notizie-squalifiche.png", "Squalifiche"),
            ("infortuni", "Infortuni: match and training injuries", "notizie-infortuni.png", "Infortuni"),
        )
    ]
    return (*reports, NewsProof("acquisto", "Mercato: Inter's confirmed purchase",
                                replay / "captures" / "transfer-news.png", inter, "Mercato",
                                tuple(inter_news["Mercato"]), False))


def masthead(draw, scene, day):
    scene.text("PC CALCIO", (163, 83, 171, 38), face="news-wordmark", color=RED, shadow="#e7aa75")
    scene.image(match_ball(34).resize((29, 34), Image.Resampling.LANCZOS), 336, 85)
    scene.elements.append('<g transform="translate(366 0) scale(1.23 1) translate(-357 0) skewX(-17)">')
    scene.text("News", (389, 94, 117, 27), face="heavy", color=GREEN, outline=(DARK_GREEN, 0.8), shadow=PAPER)
    scene.elements.append("</g>")
    stipple(draw, (164, 127, 231, 2), DEEP_BLUE, FADED_BLUE)
    scene.text(f"giornata {day}", (165, 133, 80, 8), face="tile", color=SHADOW, tracking=0.4)


def scroll_frame(draw):
    rect(draw, (457, 153, 23, 201), FRAME)
    rect(draw, (459, 154, 19, 199), BLACK)
    bevel(draw, (460, 172, 17, 162), PAPER, SHADOW)
    for y, direction in ((155, 1), (335, -1)):
        bevel(draw, (460, y, 17, 17), PAPER, SHADOW)
        center = y + 8
        draw.polygon(((468, center - 5 * direction), (462, center + 3 * direction),
                      (474, center + 3 * direction)), fill=SHADOW, outline=BLACK)


def article_list(draw, scene, proof):
    rect(draw, (153, 151, 328, 203), WHITE, FADED_BLUE)
    for index, article in enumerate(proof.articles):
        y = 156 + index * 39
        if index % 2 == 0:
            stipple(draw, (160, y, 296, 39), WHITE, PAPER)
        color = DARK_GREEN if article.event == 3 and article.club == proof.turn["club"] else SHADOW
        for line_no, line in enumerate(article.lines):
            scene.text(line, (161, y + 2 + line_no * 13, 291, 8), face="position", color=color, fixed_cap_height=True)
    scroll_frame(draw)


def filters(draw, scene, active):
    for i, label in enumerate(FILTERS):
        x = 152 + i * 76
        rect(draw, (x, 370, 69, 15), BLUE)
        rect(draw, (x, 370, 68, 14), PALE_BLUE)
        rect(draw, (x + 1, 371, 67, 13), FADED_BLUE)
        center = x + 7
        draw.ellipse((center - 4, 374, center + 4, 382), fill=RED if label == active else BLACK)
        draw.ellipse((center - 2, 375, center + 1, 378), fill="#ffb63a" if label == active else FADED_BLUE)
        scene.text(label, (x + 16, 373, 51, 9), face="position", color=WHITE, align="center")


def dialog(viewport, scene, proof):
    draw = ImageDraw.Draw(viewport)
    rect(draw, (148, 76, 352, 320), BLACK)
    rect(draw, (144, 72, 351, 320), BLACK)
    rect(draw, (145, 74, 349, 317), SHADOW)
    rect(draw, (145, 74, 347, 315), WHITE)
    rect(draw, (147, 76, 346, 313), FRAME)
    rect(draw, (149, 78, 340, 288), WHITE)
    rect(draw, (150, 365, 341, 2), BLACK)
    masthead(draw, scene, proof.turn["day"])
    article_list(draw, scene, proof)
    filters(draw, scene, proof.topic)
    rect(draw, (407, 369, 74, 20), BLACK)
    bevel(draw, (408, 370, 72, 18), PAPER, SHADOW)
    scene.text("Ritorna", (410, 374, 68, 9), face="label", color=BLACK, align="center", hotkey=(0, RED))


def render(path, faces, hub_bounds, load_art, proof):
    viewport, scene = hub_scene(faces, hub_bounds, load_art, proof.turn, day_face="matchday", turn_face="turn")
    if not proof.standings_available:
        mask_disabled(scene, tuple(hub_bounds["hub.tile.classifica"]))
    viewport, scene, bounds = with_dialog((viewport, scene, (0, 0, *VIEWPORT)),
                                          lambda image, ink: dialog(image, ink, proof))
    scene.save(path, viewport, bounds, f"Notizie: {proof.title}")


def compare(output, reports):
    fonts, sections = {}, []
    for proof in reports:
        with Image.open(proof.reference) as image:
            require(image.size == tuple(VIEWPORT), f"Invalid native capture: {proof.reference}")
        source = quote(Path(os.path.relpath(proof.reference, output)).as_posix(), safe="/")
        candidate = inline_preview(output / f"notizie-{proof.key}.svg", fonts)
        title = html.escape(proof.title)
        sections.append(f"""
<section><h2>{title}</h2><div class="pair">
<figure><figcaption>Original DOS reference</figcaption><img class="native-view"
src="{source}" width="640" height="480" alt="Original: {title}"></figure>
<figure><figcaption>Independent candidate</figcaption>{candidate}</figure>
</div></section>""")
    (output / "notizie-comparison.html").write_text(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><title>Notizie V1 - Screen comparison</title>
<style>
body {{ font:16px system-ui,sans-serif; background:#1b1b1b; color:#eee; margin:20px }}
figure {{ margin:0 }} figcaption {{ margin:0 0 8px }}
.pair {{ display:flex; flex-wrap:wrap; gap:16px }} img {{ image-rendering:pixelated }}
{COMPARE_SCALE_CSS}
{"".join(fonts)}
</style>
<h1>Notizie: market, suspensions, and injuries</h1>
<p>Four recorded views of the news window over the independently drawn Hub. The published entries come
from the pinned saves, and Inter's confirmed purchase appears in green. This proof does not test scrolling or Android touch.</p>
{COMPARE_SCALE_INPUT}
<main>{"".join(sections)}</main>
</html>
""", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--stock-reference", type=Path, required=True, help="Pinned stock saves directory root")
    parser.add_argument("--stock-captures", type=Path, required=True)
    parser.add_argument("--replay", type=Path, required=True)
    parser.add_argument("--hub-tiles", type=Path, required=True, help="Independent Hub proof tiles")
    parser.add_argument("--font-dir", type=Path, required=True)
    args = parser.parse_args()
    output = args.output.resolve()
    require(not output.is_relative_to(ASSETS.resolve()), "The comparison must not enter the APK")
    reports = comparisons(recorded_league(args.replay / "engine-match.tsv"), args.stock_reference,
                          args.stock_captures.resolve(), args.replay.resolve())
    bounds = read_json(ASSETS / "visual" / "layout" / "hub.json")["rectangles"]
    faces = league_faces(args.font_dir) | {
        "news-wordmark": args.font_dir.resolve() / "barlowcondensed" / "BarlowCondensed-BlackItalic.ttf",
    }

    def load_art(_ident, role, _bounds):
        with Image.open(args.hub_tiles / f"{role}.png") as art:
            return art.convert("RGB")

    output.mkdir(parents=True, exist_ok=True)
    for proof in reports:
        render(output / f"notizie-{proof.key}.svg", faces, bounds, load_art, proof)
    compare(output, reports)


if __name__ == "__main__":
    main()
