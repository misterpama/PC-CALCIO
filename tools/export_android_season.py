#!/usr/bin/env python3
"""Export the preserved 1994/95 ACTLIG fixture as editable Android JSON."""

from __future__ import annotations

import argparse
import importlib.util
import json
from pathlib import Path


SCRIPT = Path(__file__)
MANIFEST_SCRIPT = SCRIPT.with_name("research_manifest.py")
SPEC = importlib.util.spec_from_file_location("research_manifest", MANIFEST_SCRIPT)
assert SPEC and SPEC.loader
manifest = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(manifest)


def export_state(
    actlig: Path, output: Path, stadium_db: Path | None = None
) -> None:
    state = manifest.parse_pc_actlig(actlig.read_bytes())
    stadiums = (
        manifest.parse_cal94951_stadiums(stadium_db.read_bytes())
        if stadium_db is not None
        else {}
    )
    teams = []
    for team in state["teams"]:
        fixed = team["fixed"]
        doubles = fixed["double_fields"]
        words = fixed["word_fields"]
        players = []
        for player in team["players"]:
            player_fixed = player["fixed"]
            fields = player_fixed["byte_fields"]
            players.append(
                {
                    "id": player["player_id"],
                    "fullName": player["full_name"],
                    "surname": player["surname"],
                    "role": fields[0],
                    "nationality": fields[1],
                    "ownerTeamId": fields[2],
                    "basePosition": fields[3],
                    "position": fields[4],
                    "availability": fields[5],
                    "unavailableFromRound": fields[6],
                    "unavailableDuration": fields[7],
                    "disciplinePoints": fields[8],
                    "value": player_fixed["player_0x17"],
                    "attributes": player_fixed["player_attributes"],
                }
            )
        teams.append(
            {
                "id": team["team_id"],
                "name": team["short_name"],
                "stadiumName": team["stadium_name"],
                "stadiumCapacity": (
                    stadiums[team["team_id"]]["capacity"]
                    if team["team_id"] in stadiums
                    else 0
                ),
                "abbreviation": team["abbreviation"],
                "rank": words["team_0x12"],
                "previousRank": words["team_0x160"],
                "managed": team["team_id"] < 18 and team["selector"] != 0xFFFF,
                "cash": doubles["team_0x100"],
                "previousCash": doubles["team_0x108"],
                "clubValue": doubles["team_0xf8"],
                "credit": doubles["team_0x110"],
                "previousCredit": doubles["team_0x118"],
                "winBonus": doubles["team_0x130"],
                "drawBonus": doubles["team_0x138"],
                "transferIncome": doubles["team_0x148"],
                "transferExpense": doubles["team_0x150"],
                "ticketPrice": doubles["team_0x140"],
                "seasonTicketPrice": doubles["team_0x128"],
                "repaymentWeeks": words["team_0x162"],
                "roundBonusRound": words["team_0x168"],
                "trainingFocus": [
                    words["team_0xf0"],
                    words["team_0xf2"],
                    words["team_0xf4"],
                ],
                "tactic": fixed["lineup_words"],
                "players": players,
            }
        )
    payload = {
        "format": "pc-calcio-android-season",
        "version": 1,
        "season": "1994/95",
        "roundIndex": state["controls"][1],
        "managedTeamId": 0,
        "randomSeed": 1234,
        "teams": teams,
        "fixtures": [
            {
                "index": fixture["record_id"],
                "round": fixture["round"],
                "fixture": fixture["fixture"],
                "teamA": fixture["team_a_id"],
                "teamB": fixture["team_b_id"],
                "scoreA": fixture["score_a"],
                "scoreB": fixture["score_b"],
            }
            for fixture in state["schedule_records"]
        ],
    }
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(
        json.dumps(payload, ensure_ascii=False, separators=(",", ":")),
        encoding="utf-8",
    )


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("actlig", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--stadium-db", type=Path)
    args = parser.parse_args()
    export_state(args.actlig, args.output, args.stadium_db)


if __name__ == "__main__":
    main()
