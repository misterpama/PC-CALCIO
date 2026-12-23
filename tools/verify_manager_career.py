#!/usr/bin/env python3
"""Export numeric career observations from the pinned local Manager playthrough."""

import argparse
import hashlib
import struct
from pathlib import Path


SNAPSHOTS = {
    "first-manager": (2919, "a5eda0a547bb0934e4fbb72e297a8f72b4c9bac479894c76e5b5a0c3981a67cd"),
    "second-manager": (2919, "60cca27ecbe65963ed2999ebbafb33c0a1ca541c918fcf23edd678c6068cee6e"),
    "credit": (2919, "195e5fef8eb1bbfbca03c5c797f408a68f4c0c9acb548a7dbfa4bca3e89ba740"),
    "purchase": (2901, "06fef3723646a73461769f2f65e733529d4efe132e644dc96c84994fd9d72050"),
    "next-round": (2958, "33200e3b03d58a31a139a2e684f6502138e8bc4eb89da5df74c2412991a05524"),
    "unsaved-price-draft": (2958, "33200e3b03d58a31a139a2e684f6502138e8bc4eb89da5df74c2412991a05524"),
}
SCHEDULE_OFFSET = 74
FIXTURES_PER_DAY = 9
LEAGUE_FIXTURES = 34 * FIXTURES_PER_DAY


def project(payload, team_offset):
    def word(offset):
        return struct.unpack_from("<H", payload, offset)[0]

    def skip_text(offset):
        return offset + 1 + payload[offset]

    schedule = list(struct.iter_unpack("4B", payload[SCHEDULE_OFFSET:SCHEDULE_OFFSET + LEAGUE_FIXTURES * 4]))
    clubs = []
    for club in range(18):
        if word(team_offset) != 1:
            raise ValueError(f"Unexpected team marker for club {club}")
        fixed = skip_text(skip_text(skip_text(skip_text(team_offset + 2))) + 2)
        operating, cash, prior_cash, credit, _, installment, advertising = struct.unpack_from("<7d", payload, fixed + 210)
        win, draw, tickets, _, sold, bought = struct.unpack_from("<6d", payload, fixed + 272)
        account = (operating, cash, prior_cash, credit, word(fixed + 270), installment, int(tickets),
                   int(advertising), win, draw, int(sold), int(bought), word(fixed + 266))
        team_offset = fixed + 326
        players = []
        while word(team_offset) == 2:
            player = skip_text(skip_text(team_offset + 2))
            role, _, origin, base_position, position = payload[player:player + 5]
            players.append((origin, base_position, position, int(role == 0)))
            team_offset = player + 32
        clubs.append((account, players))
    return schedule, clubs


def export(evidence, output):
    snapshots = {}
    for label, (offset, expected) in SNAPSHOTS.items():
        payload = (evidence / f"{label}.liga").read_bytes()[20:]
        if hashlib.sha256(payload).hexdigest() != expected:
            raise ValueError(f"Unexpected payload for {label}")
        snapshots[label] = project(payload, offset)

    with output.open("w", encoding="ascii", newline="\n") as destination:
        def row(*values):
            print(*values, sep="\t", file=destination)

        schedule = snapshots["first-manager"][0]
        for index, (home, away, _, _) in enumerate(schedule):
            row("fixture", index // FIXTURES_PER_DAY + 1, home, away)
        for label, (matches, clubs) in snapshots.items():
            if [(h, a) for h, a, _, _ in matches] != [(h, a) for h, a, _, _ in schedule]:
                raise ValueError(f"Schedule changed in {label}")
            played = [index for index, (_, _, home, away) in enumerate(matches) if home != 255 and away != 255]
            if played != list(range(len(played))):
                raise ValueError(f"Nonconsecutive played results in {label}")
            for index in played:
                row("score", label, *matches[index][2:])
            for club, (account, players) in enumerate(clubs):
                row("account", label, club, *account)
                for index, player in enumerate(players):
                    row("player", label, club, index, *player)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--evidence", type=Path, required=True)
    parser.add_argument("--engine-fixture", type=Path, required=True)
    args = parser.parse_args()
    try:
        export(args.evidence, args.engine_fixture)
    except (OSError, ValueError, struct.error) as error:
        parser.exit(1, f"Career reference verification failed: {error}\n")


if __name__ == "__main__":
    main()
