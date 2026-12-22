#!/usr/bin/env python3
"""Export the six original PC Calcio tactic matrices for Android."""

from __future__ import annotations

import argparse
import importlib.util
import json
from pathlib import Path


SPEC = importlib.util.spec_from_file_location(
    "research_manifest", Path(__file__).with_name("research_manifest.py")
)
assert SPEC and SPEC.loader
manifest = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(manifest)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps(
            {
                "format": "pc-calcio-tactics",
                "version": 1,
                "presets": manifest.PC_TACTIC_PRESETS,
            },
            separators=(",", ":"),
        ),
        encoding="utf-8",
    )


if __name__ == "__main__":
    main()
