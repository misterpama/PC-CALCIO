#!/usr/bin/env python3
"""Verify the locally recorded Campionato Manager tactic edits."""

import argparse
from pathlib import Path

from verify_manager_reference import (
    ARCHIVE_PREFIX,
    STATES,
    oracle,
    project_fixture,
    read_verified,
    require,
)


CAREERS = {
    "defence": ("defense-career.liga", "dfeaae6234e576a22011129e9bf0e8ae5d9fbeeba3154f6ea624d7d7f13869a9"),
    "attack": ("attack-career.liga", "c798d475f89399e1e2af0c806a500ce7f76421aef53ba1c4c61b4ffb5eb8b214"),
    "cancel": ("cancel-career.liga", "855e0cdef3f42cbd47dcddbbcb02748d04ca6f194c519e7b0975927c30843929"),
}
ARCHIVES = {
    "defence": ("defense-tactic.dat", "6ef7d9debadee6d9f592e284adb33a1e54dfaae2b34c7cf7f12f76ab61a3c2ad"),
    "attack": ("attack-tactic.dat", "f34783de66557fa661672c70558bbeea2d9f50c414c0501cb1743b26097ede8f"),
}


def verify(reference, evidence, output=None, preset_archive=None):
    offset, expected = STATES["after-round"]
    initial = read_verified(reference / "states" / "after-round.liga", expected, skip=ARCHIVE_PREFIX)
    states = {"initial": project_fixture(initial, offset)}
    for label, (filename, expected) in CAREERS.items():
        archive = read_verified(evidence / filename, expected)
        states[label] = project_fixture(archive[ARCHIVE_PREFIX:], offset)

    matrices = {}
    training = {}
    for label, state in states.items():
        require(state["schedule_records"] == states["initial"]["schedule_records"], f"{label}: schedule changed")
        require(state["managers"] == states["initial"]["managers"], f"{label}: managers changed")
        club = state["teams"][1]["fixed"]
        matrices[label] = club["lineup_words"]
        training[label] = tuple(club["word_fields"][key] for key in ("team_0xf0", "team_0xf2", "team_0xf4"))

    def changes(before, after):
        return [(index, x, y) for index, (x, y) in enumerate(zip(matrices[before], matrices[after])) if x != y]

    require(changes("initial", "defence") == [(12, 2, 4), (13, 5, 3)], "Unexpected defence edit")
    require(changes("defence", "attack") == [(14, 5, 6), (15, 5, 4)], "Unexpected attack edit")
    require(not changes("attack", "cancel"), "Annulla did not restore the tactic")
    require(tuple(training.values()) == ((25, 25, 25), (25, 25, 25), (24, 25, 25), (23, 25, 25)),
            "Training change or cancellation differs from the original")

    manifest = oracle.manifest
    for label, (filename, expected) in ARCHIVES.items():
        raw = read_verified(evidence / filename, expected)
        tactic = manifest.parse_pc_tactic_file(raw)
        require(manifest.serialize_pc_tactic_file(tactic) == raw, f"{label}: tactic archive does not round-trip")
        require(tactic["lineup_words"] == matrices[label], f"{label}: career and tactic matrices differ")
        require(bytes.fromhex(tactic["name_raw_hex"]).split(b"\0", 1)[0] == b"JUVENTUS",
                f"{label}: original tactic name differs")
        require(bytes.fromhex(tactic["metadata_raw_hex"]).split(b"\0", 1)[0] == b"REF",
                f"{label}: original tactic owner differs")

    if preset_archive is not None:
        raw = read_verified(preset_archive, "df2db5f5683cb77ddef02dcbe9e56918d52c139e021e49d911cfb342404fc8dc")
        tactic = manifest.parse_pc_tactic_file(raw)
        require(tuple(tactic["lineup_words"]) == manifest.PC_TACTIC_PRESETS["3-4-3"], "Unexpected saved preset matrix")
        require(bytes.fromhex(tactic["name_raw_hex"]).split(b"\0", 1)[0] == b"Tattica 3-4-3",
                "Unexpected saved preset name")

    if output is not None:
        with output.open("w", encoding="ascii", newline="\n") as destination:
            for label, matrix in matrices.items():
                print(label, *matrix, *training[label], sep="\t", file=destination)
            for label, matrix in manifest.PC_TACTIC_PRESETS.items():
                print(f"Tattica {label}", *matrix, *training["initial"], sep="\t", file=destination)

    print("Stock DOS: defence and attack edits match both archives; Annulla restores the matrix but not training.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reference", type=Path, required=True, help="Pinned Manager reference directory")
    parser.add_argument("--evidence", type=Path, required=True, help="Directory with the five saved tactic fixtures")
    parser.add_argument("--engine-fixture", type=Path, help="Local output for the Kotlin differential test")
    parser.add_argument("--preset-archive", type=Path, help="Optional pinned DOS archive of the 3-4-3 preset")
    args = parser.parse_args()
    try:
        verify(args.reference, args.evidence, args.engine_fixture, args.preset_archive)
    except (OSError, ValueError, oracle.manifest.ManifestError) as error:
        parser.exit(1, f"Tactic reference verification failed: {error}\n")


if __name__ == "__main__":
    main()
