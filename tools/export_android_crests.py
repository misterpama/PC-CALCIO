#!/usr/bin/env python3
"""Export the 18 decoded 1994/95 team crests for the Android manager."""

from __future__ import annotations

import argparse
import importlib.util
from pathlib import Path

from PIL import Image


SPEC = importlib.util.spec_from_file_location(
    "research_manifest", Path(__file__).with_name("research_manifest.py")
)
assert SPEC and SPEC.loader
manifest = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(manifest)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("dbc", type=Path)
    parser.add_argument("dgf", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    teams = manifest.parse_cal94951_teams(
        args.dbc.read_bytes(), args.dgf.read_bytes()
    )
    args.output.mkdir(parents=True, exist_ok=True)
    for team in teams:
        crest = team["crest"]
        image = Image.new("RGBA", (crest["width"], crest["height"]))
        for index, color_id in enumerate(crest["pixels"]):
            x = index % crest["width"]
            y = index // crest["width"]
            image.putpixel(
                (x, y),
                (
                    *crest["palette"][color_id],
                    0 if color_id == 0 else 255,
                ),
            )
        image.save(args.output / f"team-{team['team_id']:02d}.png", optimize=True)


if __name__ == "__main__":
    main()
