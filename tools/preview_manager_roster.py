"""Roster cells shared by the Formazione and Tattiche comparison screens."""

from preview_manager_hub import rect, stipple
from reconstruct_manager_visuals import read_json

ROLE_NAMES = ("POR", "DIF", "MED", "ATT")
ROSTER_COLUMNS = (10, 32, 147, 167, 187, 207, 227, 247, 267, 297)
ROLE_COLORS = ("#ffffff", "#aebed3", "#aebed3", "#6996be")


def juventus(assets):
    season = read_json(assets / "seasons" / "1994-95.json")
    return next(team for team in season["teams"] if team["name"] == "Juventus")


def ratings(player):
    speed, stamina, skill, quality, *_, energy = player["attributes"]
    mean = (speed + stamina + skill + quality) // 4
    return (speed, stamina, skill, quality, energy, mean)


def squad_rating(starters):
    return sum(ratings(player)[-1] for player in starters) // len(starters)


def roster_heading(draw, scene, y):
    captions = ("N\u00ba", "GIOCATORE", "VE", "RE", "AG", "QU", "EN", "ME", "POS.")
    for caption, left, right in zip(captions, ROSTER_COLUMNS, ROSTER_COLUMNS[1:]):
        color = "#188614" if caption in {"GIOCATORE", "POS."} else "#186914"
        rect(draw, (left, y + 2, right - left, 18), color, "#000000")
        scene.text(caption, (left + 1, y + 6, right - left - 2, 9), align="center", shadow="#000000")


def roster_row(draw, scene, top, slot, player=None, *, selected=False, double_yellow=False, selected_stats_fill=None):
    draw.rectangle((10, top, 297, top + 15), fill="#000000")
    index = (11, top + 1, 21, 14)
    if slot <= 11:
        stipple(draw, index, "#186914", "#00457d")
    elif slot <= 16:
        rect(draw, index, "#00457d")
    else:
        stipple(draw, index, "#000000", "#00457d")
    scene.text(str(slot), (12, top + 4, 18, 9), color="#ffffff" if slot <= 11 else "#6996be",
               align="center")
    role = player["role"] if player is not None else None
    for left, right in ((33, 147), (268, 297)):
        bounds = (left, top + 1, right - left, 14)
        if selected:
            rect(draw, bounds, "#ffffff")
        elif role is None:
            rect(draw, bounds, "#00457d")
        elif role in (0, 2):
            stipple(draw, bounds, ROLE_COLORS[role], "#aebed3" if role == 0 else "#6996be")
        else:
            rect(draw, bounds, ROLE_COLORS[role])
    if player is None:
        for left in ROSTER_COLUMNS[2:8]:
            stipple(draw, (left + 1, top + 1, 19, 14), "#000000", "#00457d")
        return
    if player["nationality"]:
        draw.ellipse((35, top + 6, 39, top + 10), fill="#f00000")
    surname = player["surname"].replace("K\u00f7hler", "K\u00f6hler")
    scene.text(surname, (41, top + 3, 103, 9), face="label", color="#000000", fixed_cap_height=True)
    stats_fill = selected_stats_fill if selected and selected_stats_fill else "#00457d"
    for value, left in zip(ratings(player), ROSTER_COLUMNS[2:8]):
        rect(draw, (left + 1, top + 1, 19, 14), stats_fill)
        scene.text(str(value), (left + 1, top + 4, 18, 9), face="tile", align="center",
                   color="#ffffff", shadow="#000000")
    if double_yellow:
        for left in (271, 283):
            rect(draw, (left + 1, top + 4, 8, 11), "#717171")
            rect(draw, (left, top + 3, 8, 11), "#ffe320")
    else:
        scene.text(ROLE_NAMES[role], (268, top + 4, 28, 9), color="#000000", align="center")
