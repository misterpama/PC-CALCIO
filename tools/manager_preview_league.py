"""Share the pinned Manager league data and approved numeric roles between previews."""

from dataclasses import dataclass
from pathlib import Path

from manager_preview_svg import VariableFont, preview_faces
from reconstruct_manager_visuals import require

MATCHES_PER_DAY = 9
MANAGED_CLUB = 1


@dataclass(frozen=True)
class LeagueSnapshot:
    state: dict
    clubs: dict
    fixtures: list
    scores: dict
    standings: list
    previous_ranks: dict


def recorded_league(path):
    clubs, scores, previous_ranks = {}, {}, {}
    fixtures, standings = [], []
    for line in path.read_text(encoding="ascii").splitlines():
        tag, *values = line.split("\t")
        if tag == "club":
            club, name = values
            clubs[int(club)] = name
        elif tag == "fixture":
            fixtures.append(tuple(map(int, values)))
        elif tag == "recorded-score":
            scores[len(fixtures) - 1] = tuple(map(int, values))
        elif tag == "standing":
            standings.append(tuple(map(int, values)))
        elif tag == "standing-ranks":
            club, _, previous = map(int, values)
            previous_ranks[club] = previous + 1
    require(len(clubs) == 18 and len(fixtures) >= 2 * MATCHES_PER_DAY, "Missing league data")
    require(set(scores) == set(range(14)), "Expected the stock save at the day-two Juventus turn")
    active_day, active_home, active_away = fixtures[len(scores)]
    require((active_day, active_home, active_away) == (2, MANAGED_CLUB, 15), "Unexpected active fixture")
    state = {"day": active_day, "home": clubs[active_home], "away": clubs[active_away],
             "turn": 1, "manager": "REF"}
    return LeagueSnapshot(state, clubs, fixtures, scores, standings, previous_ranks)


def league_faces(directory, heading=None):
    if directory is None:
        return preview_faces(heading=heading)
    fonts = Path(directory).resolve()
    return preview_faces(fonts, heading) | {
        "matchday": VariableFont(fonts / "orbitron" / "Orbitron[wght].ttf", 900),
        "score": fonts / "chakrapetch" / "ChakraPetch-Bold.ttf",
        "turn": fonts / "barlowcondensed" / "BarlowCondensed-Black.ttf",
    }
