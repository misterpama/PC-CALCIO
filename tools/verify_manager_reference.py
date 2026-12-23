#!/usr/bin/env python3
"""Verify the locally recorded Campionato Manager reference and seeded replay."""

import argparse
import hashlib
import json
from pathlib import Path

import original_pc_result_oracle as oracle


GAME_HASHES = {
    "CALCIO.EXE": "77ee3caafd0eb666032ef8096cd8fc1622d0ee71fb52d12ba7499636ac057718",
    "PCCALCIO.DAT": "aa4b5dc0e4b496869606d21754bd3b12b313d9b1d1f1b551f08223bdfb4e657e",
    "PCMANAG.DAT": "7824de6e21c1148a2c1846d3692b4778e57f7cb9e1a9d098a2365d035de4cd79",
    "CAL94951.DBC": "a59d48ccb9c640a10c50f012a908f81db719edb843ce61da70b9c212f13515b2",
    "JORNAD1.DBC": "f6a7860383c3fc96d359553b24713dd99848969774e9859bc020af8fc9c0dc69",
}
ARCHIVE_PREFIX = 20  # Campionato Manager, not the previously studied Allenatore envelope.
STATES = {
    "before-formation": (2974, "d202ae23ab41ef6c40eb3ea5d0eb203fb62df9a999d67da8111349be8ed02ff6"),
    "after-formation": (2974, "3d41b8d4152d5b48e0e4e1df6cfc80646f027bdc60215c958b9660dae31d52c8"),
    "after-reload": (2974, "f7140ba485ef9c37b8896bce4f75c7cbe76628c275a58eeab05acd3a2bb2f8e2"),
    "after-round": (3012, "b5ee8bd15e79722f4679371ce867f22ad6ff08001b7ffb5bc78dd5f17fd7930a"),
}
CAPTURE_HASHES = {
    "56-blank-despite-archive.png": "39540dc0c580c1a7398c8648b3a8040ff5aa0ae9298bf55f49b810c49f516fb0",
    "64-restored-formation.png": "8cbca194a077b46a19c79327d545999401d1da586a30f1d05f3b06af6a71fef8",
    "74-direct-result-report.png": "f21695d29a381d6410548660c633084ad663b52a36b263bd0ef095a2047263b4",
    "78-next-round-hub.png": "f54685ad72ea4f1e18376a278cf9e09b5abcc953001fb2100da5d19b7c2da97c",
}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def read_verified(path, expected, *, skip=0):
    data = path.read_bytes()[skip:]
    require(digest(data) == expected, f"Unexpected SHA-256 for {path}")
    return data


def project_fixture(payload, team_offset):
    manifest = oracle.manifest
    schedule_end = len(manifest.ACTLIG_HEADER) + 5 + 315 * 4
    # Feed the already-decoded common state to the existing parser. The intervening
    # Manager-only segment is opaque here, not an Allenatore profile table.
    placeholder_profiles = bytes(manifest.ACTLIG_PROFILE_COUNT * manifest.ACTLIG_PROFILE_FIXED_BYTES)
    state = manifest.parse_pc_actlig(payload[:schedule_end] + placeholder_profiles + payload[team_offset:])
    del state["profiles"]
    return state


def write_engine_fixture(path, state, results, after, published_table):
    seed = 1234
    with path.open("w", encoding="ascii", newline="\n") as out:
        def row(*fields):
            print(*fields, sep="\t", file=out)

        for result in results:
            row("match", state["controls"][1], result["team_a_id"], result["team_b_id"], seed)
            for side, key in enumerate(("team_a_id", "team_b_id")):
                for player in state["teams"][result[key]]["players"]:
                    fixed = player["fixed"]
                    row("player", side, player["player_id"], fixed["byte_fields"][4],
                        sum(fixed["player_attributes"][:4]) // 4, int(fixed["byte_fields"][5] == 0))
            seed = result["final_seed"]
            row("score", result["score_a"], result["score_b"], seed)
            for event in result["goal_events"]:
                row("goal", event["side"], event["player_id"], event["minute"])
            for event in result["disciplinary_events"]:
                row("card", event["team_id"], event["player_id"], event["discipline_code"], event["minute"])
            for event in result["injury_events"]:
                row("injury", event["team_id"], event["player_id"], event["round_index"], event["duration_rounds"])
            row("end")

        first_turn = next(f["record_id"] for f in state["schedule_records"] if not f["played"])
        next_turn = next(f["record_id"] for f in after["schedule_records"] if not f["played"])
        row("league", first_turn, next_turn)
        for club in after["teams"][:18]:
            row("club", club["team_id"], club["short_name"])
        for fixture in after["schedule_records"][:34 * 9]:
            row("fixture", fixture["round"], fixture["team_a_id"], fixture["team_b_id"])
            if fixture["played"]:
                row("recorded-score", fixture["score_a"], fixture["score_b"])
        for standing in published_table:
            row("standing", standing["position"] + 1, standing["team_id"], standing["wins"], standing["draws"],
                standing["losses"], standing["goals_for"], standing["goals_against"])


def verify(reference, engine_fixture=None):
    game = {name: read_verified(reference / "game" / name, sha) for name, sha in GAME_HASHES.items()}
    for name, sha in CAPTURE_HASHES.items():
        read_verified(reference / "captures" / name, sha)

    states = {}
    payloads = {}
    for name, (team_offset, sha) in STATES.items():
        payload = read_verified(reference / "states" / f"{name}.liga", sha, skip=ARCHIVE_PREFIX)
        payloads[name] = payload
        states[name] = project_fixture(payload, team_offset)

    def lineup(state):
        return {p["player_id"]: p["fixed"]["byte_fields"][4] for p in state["teams"][1]["players"]}

    for state in states.values():
        managers = [(m["name"], m["team_word_1"]) for m in state["managers"] if m["name"]]
        require(managers == [("REF", 1)], "Expected one manager at Juventus")

    before = states["before-formation"]
    changed = states["after-formation"]
    reloaded = states["after-reload"]
    after = states["after-round"]
    require(lineup(before)[15] == 14 and lineup(before)[17] == 11, "Unexpected initial formation")
    require(lineup(changed) == lineup(before) | {15: 11, 17: 14}, "Unexpected formation swap")
    require(payloads["after-formation"][2974:] == payloads["after-reload"][2974:],
            "The original reload changed roster or manager records")
    require(before["schedule_records"] == changed["schedule_records"] == reloaded["schedule_records"],
            "Formation or reload changed the schedule")
    require(reloaded["controls"][1] == 0 and after["controls"][1] == 1, "Matchday did not advance")

    schedule = after["schedule_records"]
    opening = [(f["score_a"], f["score_b"]) for f in schedule[:9]]
    require(opening == [(1, 2), (3, 3), (2, 2), (4, 0), (1, 1), (1, 2), (1, 0), (2, 0), (1, 1)],
            "Unexpected recorded opening-matchday scores")
    require([f["record_id"] for f in schedule[9:] if f["played"]] == [9, 10, 11, 12, 13],
            "Expected five simulated fixtures before Juventus's next turn")
    require((schedule[14]["team_a_id"], schedule[14]["team_b_id"]) == (1, 15),
            "Expected Juventus-Bari at the next turn")
    require(lineup(after) == lineup(reloaded), "The round lost the saved formation swap")
    published_table = oracle.manifest.calculate_pc_standings(after, round_count=1)
    require([row["team_id"] for row in published_table] == [0, 2, 9, 3, 6, 16, 1, 11, 14, 12, 5, 13, 7, 15, 4, 8, 17, 10],
            "The completed first-round ranking differs from the original Manager table")

    seed = 1234
    results = []
    for fixture in reloaded["schedule_records"][:9]:
        if fixture["played"]:
            continue
        result = oracle.execute_original_pc_result(game["PCMANAG.DAT"], reloaded, fixture["record_id"], seed)
        del result["execution"]
        results.append(result)
        seed = result["final_seed"]

    replay_hash = digest(json.dumps(results, sort_keys=True, separators=(",", ":")).encode())
    require(replay_hash == "b43596dc9d12acb8f434fc45d4fab2397a74864bfe8dd3f4bed90787dd9cd7f1",
            "Seeded reference differs in scores, events or RNG state")
    if engine_fixture is not None:
        write_engine_fixture(engine_fixture, reloaded, results, after, published_table)
    print("Stock DOS: archive round trip, formation swap, 9 round-one scores, 5 next-round scores verified.")
    print(f"Seeded routine: {len(results)} fixtures; Brescia-Juventus "
          f"{results[0]['score_a']}-{results[0]['score_b']}; final RNG {seed}.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reference", type=Path, default=Path(".analysis") / "manager-reference")
    parser.add_argument("--engine-fixture", type=Path, help="Local output for the Kotlin differential test")
    args = parser.parse_args()
    try:
        verify(args.reference, args.engine_fixture)
    except (OSError, ValueError, oracle.manifest.ManifestError) as error:
        parser.exit(1, f"Reference verification failed: {error}\n")


if __name__ == "__main__":
    main()
