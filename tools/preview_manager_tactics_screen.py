"""Independent full-screen Tattiche chrome and observed archive dialogs."""

from PIL import Image, ImageDraw

from preview_manager_hub import header, match_ball, paint_crest, rect, stipple
from preview_manager_roster import juventus, roster_heading, roster_row, squad_rating
from reconstruct_manager_visuals import VIEWPORT, draw_control_frame

PRESET_NAME = "Tattica 3-4-3"


def reference_team(assets):
    team = juventus(assets)
    positions = {player["position"]: player for player in team["players"]}
    lineup = [positions[slot] for slot in (*range(1, 11), 14)]
    return lineup, team["tactic"]


def manager_card(draw, scene, layout, lineup):
    x, y, w, h = layout["rectangles"]["managerCard"]
    rect(draw, (x + 3, y + 3, w, h), "#717171")
    rect(draw, (x, y, w, h), "#000000")
    rect(draw, (x + 1, y + 22, w - 53, 21), "#ffffff")
    rect(draw, (x + 1, y + 44, w - 53, 22), "#00457d")
    rect(draw, (x + w - 51, y + 1, 48, h - 4), "#ffffff")
    scene.text("REF", (x + 63, y + 3, 89, 14), color="#aebed3", align="center")
    scene.text("Juventus", (x + 1, y + 26, w - 53, 13), face="label", color="#000000", align="center")
    paint_crest(scene, "Juventus", (x + w - 51, y + 1, 48, h - 4))
    scene.text("MEDIA SQUAD.", (x + 13, y + 51, 90, 9), face="heading", color="#aebed3")
    rating = squad_rating(lineup)
    rect(draw, (x + 107, y + 48, 109, 14), "#000000")
    rect(draw, (x + 112, y + 53, 100, 5), "#00457d")
    rect(draw, (x + 112, y + 53, rating, 5), "#ffa620")
    scene.text(str(rating), (x + 112, y + 51, 16, 9), face="heading", color="#ffffff",
               align="center", shadow="#000000")


def roster(draw, scene, layout, lineup, selected):
    x, y, w, h = layout["rectangles"]["roster"]
    rect(draw, (x + 2, y + 2, w, h), "#717171")
    rect(draw, (x, y, w, h), "#ffffff", "#000000")
    roster_heading(draw, scene, y)
    for slot, player in enumerate(lineup, 1):
        top = y + 21 + (slot - 1) * 16
        roster_row(draw, scene, top, slot, player, selected=slot == selected, double_yellow=slot == 2)


def training_header(viewport, draw, scene, layout):
    x, y, w, h = layout["rectangles"]["training"]
    rect(draw, (x + 2, y + 2, w, h), "#717171")
    rect(draw, (x, y, w, h), "#ffffff", "#000000")
    stipple(draw, (45, 355, 251, 17), "#00457d", "#0000ff")
    rect(draw, (45, 373, 252, 17), "#000000")
    rect(draw, (47, 375, 248, 13), "#00457d")
    rect(draw, (47, 375, 233, 13), "#f00000")
    ball = match_ball(15)
    viewport.paste(ball, (274, 374), ball)

    rect(draw, (9, 355, 35, 34), "#6996be")
    draw.polygon(((9, 374), (44, 368), (43, 389), (9, 389)), fill="#86aa1c")
    draw.ellipse((11, 360, 32, 379), fill="#186914")
    ball = match_ball(21)
    viewport.paste(ball, (10, 356), ball)
    draw.ellipse((25, 379, 43, 386), fill="#56751a")
    draw.polygon(((34, 358), (43, 381), (25, 381)), fill="#f8f2de", outline="#a2a2a2")
    draw.polygon(((31, 366), (37, 365), (38, 369), (30, 370)), fill="#ff491d")
    draw.polygon(((28, 374), (40, 372), (41, 376), (27, 377)), fill="#ff491d")
    scene.text("Allenamento specifico", (45, 357, 251, 11), face="label", align="center", shadow="#00457d")

    for left, right, caption in ((10, 107, "DIFENSORE"), (107, 208, "MEDIANO"),
                                 (208, 297, "ATTACCANTE")):
        bounds = (left, 451, right - left, 16)
        if left == 107:
            stipple(draw, bounds, "#00457d", "#6996be")
        else:
            rect(draw, bounds, "#6996be")
        scene.text(caption, (left + 1, 454, right - left - 2, 9), align="center", shadow="#00457d")


def draw_screen(scene, layout, lineup, tactic, selected):
    palette = layout["palette"]
    boxes = layout["rectangles"]
    viewport = Image.new("RGB", VIEWPORT, palette["workspace"])
    draw = ImageDraw.Draw(viewport)
    rect(draw, (0, 0, *VIEWPORT), palette["workspace"], "#000000")
    header(viewport, scene)
    manager_card(draw, scene, layout, lineup)
    roster(draw, scene, layout, lineup, selected)
    training_header(viewport, draw, scene, layout)
    rect(draw, boxes["tacticsPanel"], palette["panel"], "#000000")
    stipple(draw, (312, 141, 321, 205), palette["panel"], "#a2a2a2")
    rect(draw, boxes["tacticsHeading"], "#000000")
    scene.text("TATTICHE", (418, 69, 112, 12), face="heading", align="center")
    rect(draw, boxes["tacticTitle"], palette["blue"], "#000000")
    x, y, w, h = boxes["tacticTitle"]
    scene.text(tactic, (x + 1, y + 5, w - 2, h - 10), color=palette["highlight"], align="center")
    return viewport


def dialog_frame(viewport, scene, bounds, caption, ink, blue=False, face="bold"):
    x, y, w, h = bounds
    draw = ImageDraw.Draw(viewport)
    rect(draw, (x + 4, y + 4, w, h), "#111111")
    rect(draw, bounds, "#ffffff", "#000000")
    rect(draw, (x + 3, y + 3, w - 6, h - 6), "#cfcfcf", "#717171")
    title_height = 22 if blue else 17
    stipple(draw, (x + 7, y + 6, w - 14, title_height),
            "#00457d" if blue else "#171717", "#6996be" if blue else "#717171")
    scene.text(caption, ink, face=face, align="center", shadow="#171717")
    return draw


def dialog_button(viewport, scene, bounds, caption, green=False):
    x, y, w, h = bounds
    draw = ImageDraw.Draw(viewport)
    frame = draw_control_frame(w, h, "#a9b48c" if green else "#cfcfcf", "#717171")
    viewport.paste(frame, (x, y), frame)
    if green:
        stipple(draw, (x + 4, y + 3, w - 10, h - 8), "#c1cba5", "#839268")
    scene.text(caption, (x + 2, y + 5, w - 6, h - 14), face="position" if green else "label",
               color="#000000", align="center", hotkey=(0, "#994733" if green else "#e90000"))


def load_dialog(viewport, scene):
    draw = dialog_frame(viewport, scene, (137, 86, 369, 308), "CARICAMENTO TATTICA",
                        (217, 96, 205, 14), blue=True)
    rect(draw, (148, 121, 344, 216), "#717171")
    for bounds, title in (((171, 125, 153, 17), "NOME"), ((355, 125, 97, 17), "GIOCATORE")):
        x, y, w, h = bounds
        rect(draw, (x + 2, y + 2, w, h), "#000000")
        rect(draw, bounds, "#00457d")
        scene.text(title, (x, y + 4, w, 9), align="center")
    for row in range(10):
        y = 149 + row * 18
        for left, width in ((151, 192), (345, 118)):
            rect(draw, (left, y, width, 18), "#ffffff", "#000000")
            draw.line((left, y + 16, left, y, left + width - 2, y), fill="#a2a2a2")
    scene.text(PRESET_NAME, (152, 154, 189, 10), face="label", color="#000000", align="center")
    scene.text("REF", (346, 154, 115, 10), color="#000000", align="center")
    rect(draw, (467, 165, 19, 147), "#a2a2a2", "#000000")
    for y, tip, base in ((149, 152, 161), (311, 325, 316)):
        rect(draw, (467, y, 19, 18), "#cfcfcf", "#000000")
        draw.polygon(((476, tip), (469, base), (483, base)), fill="#000000")
    rect(draw, (150, 342, 236, 45), "#000000")
    rect(draw, (148, 340, 235, 44), "#6996be")
    dialog_button(viewport, scene, (404, 340, 80, 22), "Carica", green=True)
    dialog_button(viewport, scene, (404, 364, 80, 22), "Annulla", green=True)


def saved_dialog(viewport, scene):
    dialog_frame(viewport, scene, (176, 191, 289, 101), "PC Calcio v1.0", (283, 201, 73, 9), face="label")
    prefix = "La tattica "
    scene.text(f"{prefix}{PRESET_NAME} \u00e8 stata memorizzata.", (208, 231, 224, 9),
               face="position", align="center", color="#000000",
               emphasis=(len(prefix), len(prefix) + len(PRESET_NAME), "#186914"))
    dialog_button(viewport, scene, (299, 260, 44, 22), "Ok")


def overwrite_dialog(viewport, scene):
    dialog_frame(viewport, scene, (208, 148, 224, 184), "MEMORIZZAZIONE TATTICA", (242, 159, 156, 9))
    lines = (
        (189, 238, 70, "ATTENZIONE!", "#c90000"),
        (189, 310, 63, "La tattica", "#000000"),
        (203, 238, 82, PRESET_NAME, "#186914"),
        (217, 238, 85, "esiste gi\u00e0.", "#000000"),
        (245, 238, 86, "Seleziona:", "#000000"),
    )
    for y, x, w, caption, color in lines:
        scene.text(caption, (x, y, w, 10), face="position", color=color)
    for y, choice, instruction in ((259, "SI", "Per sovrascrivere la tattica"),
                                    (273, "NO", "Per cancellare la operazione")):
        scene.text(f"\u00b7 {choice} {instruction}", (238, y, 185, 10), face="position",
                   color="#000000", emphasis=(2, 4, "#ff0000"))
    dialog_button(viewport, scene, (227, 302, 60, 22), "No")
    dialog_button(viewport, scene, (355, 302, 60, 22), "S\u00ec")
