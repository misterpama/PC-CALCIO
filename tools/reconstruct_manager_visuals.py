#!/usr/bin/env python3
"""Build and check Manager visual replacements. Never writes original pixels."""

from __future__ import annotations

import argparse
import csv
import json
import re
import struct
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app" / "src" / "main" / "assets"
SPEC = ROOT / "docs" / "manager-visual-spec.json"
MANIFEST = "visual/manifest.json"
VIEWPORT = [640, 480]
STATES = {"recreated", "mapped", "unmapped", "out_of_scope"}
GFX_IMAGE_RUNS = ((0, 0x4E155), (0x5639A, 0x9B2B9))
GFX_PALETTE_RUNS = ((0x4E155, 0x4E353), (0x9B2B9, 0x9B583))
CREST_SCREENS = ("setup", "hub", "formazione", "tattiche", "avversari", "classifica")
HUB_TILES = ("classifica", "risultati", "formazione", "tattiche", "avversari",
             "comprare", "vendere", "cassa", "decisioni")
MARKER_DIGITS = (
    (".####.", "##..##", "##..##", "##..##", "##..##", "##..##", "##..##", ".####."),
    (".##", "###", ".##", ".##", ".##", ".##", ".##", "###"),
    (".####.", "##..##", "....##", "...##.", "..##..", ".##...", "##....", "######"),
    ("#####.", "....##", "....##", ".####.", "....##", "....##", "....##", "#####."),
    ("...##.", "..###.", ".####.", "##.##.", "######", "...##.", "...##.", "...##."),
    ("######", "##....", "##....", "#####.", "....##", "....##", "....##", "#####."),
    ("..###.", ".##...", "##....", "#####.", "##..##", "##..##", "##..##", ".####."),
    ("######", "....##", "...##.", "..##..", ".##...", ".##...", ".##...", ".##..."),
    (".####.", "##..##", "##..##", ".####.", "##..##", "##..##", "##..##", ".####."),
    (".####.", "##..##", "##..##", ".#####", "....##", "....##", "...##.", ".###.."),
)

# Original crest offsets and neutral markers for the launcher comparison only.
BADGES = (
    (0x00026, "MI", "#b53338", "#29282e"),
    (0x085EB, "JU", "#414151", "#ece9d2"),
    (0x10D50, "SA", "#245a99", "#f0e2d4"),
    (0x19575, "LA", "#70b0d1", "#e7f2ef"),
    (0x230E2, "PA", "#e2b832", "#26354d"),
    (0x28414, "NA", "#309bc5", "#eaf6ff"),
    (0x31931, "RO", "#883c43", "#efb342"),
    (0x3ACCE, "TO", "#743b4b", "#e8dacf"),
    (0x42FC3, "FO", "#93272f", "#282431"),
    (0x48C75, "CR", "#963c3b", "#a9aeb3"),
    (0x4E7DB, "GE", "#813c46", "#283c68"),
    (0x57E88, "CA", "#ad4753", "#293753"),
    (0x60945, "IN", "#2f5a9c", "#222c38"),
    (0x69CE2, "RE", "#672c43", "#eadfd8"),
    (0x6F014, "FI", "#715aa0", "#edefed"),
    (0x77A39, "BA", "#a23f4c", "#f1e9dc"),
    (0x80C46, "BR", "#3266a1", "#e5f2f7"),
    (0x867E0, "PD", "#aa3b43", "#ede7df"),
)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


def record(logical_id, file, offset, kind, dimensions, **fields):
    return {
        "id": logical_id,
        "originalFile": file,
        "internalId": f"0x{offset:05x}" if offset is not None else None,
        "type": kind,
        "originalDimensions": list(dimensions) if dimensions else None,
        "recreatedDimensions": None,
        "recreatedPath": None,
        "screens": [],
        "status": "unmapped",
        "differences": None,
        **fields,
    }


def read_graphics(data):
    require(len(data) == 0x9B583, "Unexpected GFX00.DAT length")
    for start, end in GFX_IMAGE_RUNS:
        pos = start
        while pos < end:
            kind, width, height, planes = struct.unpack_from("<BHHB", data, pos)
            require(kind == 1 and planes == 4 and 0 < width <= 640 and 0 < height <= 480,
                    f"Invalid planar image header at {pos:#x}")
            yield pos, "image", (width, height), {}
            pos += 9 + ((width + 7) // 8) * height * planes
        require(pos == end, f"Image run at {start:#x} ended at {pos:#x}, expected {end:#x}")
    for start, end in GFX_PALETTE_RUNS:
        for pos in range(start, end, 51):
            require(data[pos:pos + 2] == b"\0\x10" and data[pos + 50] == 255,
                    f"Invalid palette header or terminator at {pos:#x}")
            yield pos, "palette", None, {"colorCount": 16}
    pos = 0x4E353
    while pos < GFX_IMAGE_RUNS[1][0]:
        size, slots, line_height = struct.unpack_from("<IHH", data, pos)
        end = pos + 4 + size
        require(0 < slots <= 256 and 0 < line_height <= 64
                and pos + 0x1DC < end <= GFX_IMAGE_RUNS[1][0],
                f"Invalid font header at {pos:#x}")
        yield pos, "font", None, {"declaredSlots": slots, "originalLineHeight": line_height}
        pos = end
    require(pos == GFX_IMAGE_RUNS[1][0], "Font run overlaps images")


def font_metrics(data, start, count, limit):
    glyphs = {}
    pos = start
    for _ in range(count):
        require(pos + 12 <= limit, f"Missing glyph header at {pos:#x}")
        code, x, y, width, height, advance = struct.unpack_from("<HhhHHH", data, pos)
        require(width <= 64 and height <= 64 and advance <= 80 and code not in glyphs,
                f"Invalid glyph metrics at {pos:#x}")
        pos += 12 + ((width + 7) // 8) * height
        require(pos <= limit, f"Glyph data extends beyond font record at {pos:#x}")
        glyphs[code] = [x, y, width, height, advance]
    return glyphs


def draw_pitch(width, height, selected=False):
    light, dark = ("#a2d324", "#86aa1c") if selected else ("#188614", "#186914")
    image = Image.new("RGBA", (width, height), light)
    draw = ImageDraw.Draw(image)
    for y in range(1, height - 1, 20):
        for x in range(1 + 20 * (((y - 1) // 20 + 1) % 2), width - 1, 40):
            draw.rectangle((x, y, min(x + 19, width - 2), min(y + 19, height - 2)),
                           fill=dark)
    draw.rectangle((0, 0, width - 1, height - 1), outline="white")
    draw.line((151, 1, 151, height - 2), fill="white")
    draw.ellipse((123, 63, 178, 118), outline="white")
    draw.rectangle((150, 89, 152, 91), fill="white")
    for x in (32, width - 34):
        draw.rectangle((x, 89, x + 1, 90), fill="white")
    for left, right in ((0, 51), (width - 51, width - 1)):
        draw.rectangle((left, 41, right, 140), outline="white")
    for left, right in ((0, 21), (width - 22, width - 1)):
        draw.rectangle((left, 66, right, 115), outline="white")
    draw.arc((7, 64, 59, 117), -47, 47, fill="white")
    draw.arc((width - 59, 64, width - 7, 117), 133, 227, fill="white")
    for x, start in ((0, 0), (width - 1, 90)):
        draw.arc((x - 4, -4, x + 4, 4), start, start + 90, fill="white")
        y = height - 1
        draw.arc((x - 4, y - 4, x + 4, y + 4), 270 - start, 360 - start, fill="white")
    return image


def draw_player_marker_shape(width, height, phase):
    image = Image.new("RGBA", (width, height))
    draw = ImageDraw.Draw(image)
    if phase == "defense":
        draw.ellipse((1, 2, width - 3, height - 2), fill="#a6640a")
        draw.ellipse((1, 1, width - 3, height - 3), fill="#ffa620")
    else:
        cy = height // 2
        head = width // 2 - 1
        arrow = ((0, 4), (head, 4), (head, 1), (width - 1, cy),
                 (head, height - 2), (head, height - 5), (0, height - 5))
        draw.polygon([(x, y + 1) for x, y in arrow], fill="#a56d15")
        draw.polygon(arrow, fill="#ffe320")
    return image


def draw_player_marker(width, height, phase, label):
    image = draw_player_marker_shape(width, height, phase)
    draw = ImageDraw.Draw(image)
    digits = [MARKER_DIGITS[int(char)] for char in label]
    ink_width = sum(len(digit[0]) for digit in digits) + len(digits) - 1
    x = (9 if phase == "defense" else 6) - ink_width // 2
    y = (height - len(digits[0])) // 2
    for digit in digits:
        draw.point([(x + col, y + row) for row, line in enumerate(digit)
                    for col, pixel in enumerate(line) if pixel == "#"], fill="#000000")
        x += len(digit[0]) + 1
    return image


def draw_control_frame(width, height, face="#aebed3", bevel="#6996be"):
    image = Image.new("RGBA", (width, height))
    draw = ImageDraw.Draw(image)
    draw.rectangle((2, 2, width - 1, height - 1), fill="#717171")
    draw.rectangle((0, 0, width - 3, height - 3), fill=face, outline="#000000")
    draw.line((1, height - 4, 1, 1, width - 4, 1), fill="#ffffff")
    draw.line((2, height - 4, width - 4, height - 4, width - 4, 2), fill=bevel)
    draw.line((2, height - 5, width - 5, height - 5), fill=bevel)
    return image


def draw_tactics_button(width, height, style):
    if style == "return":
        image = draw_control_frame(width, height, "#cfcfcf", "#717171")
        draw = ImageDraw.Draw(image)
        draw.polygon(((5, 3), (30, 3), (19, height - 6), (4, height - 6)), fill="#86aa1c")
        for i in range(3):
            draw.line((5 + i * 4, height - 7, 16 + i * 4, 5), fill="#c6d486")
        draw.polygon(((6, 12), (14, 6), (14, 10), (23, 10), (23, 15), (14, 15), (14, 19)),
                     fill="#ffffff")
        return image

    image = draw_control_frame(width, height)
    if style == "archive":
        disk = Image.new("RGBA", (17, 16))
        draw = ImageDraw.Draw(disk)
        draw.polygon(((1, 0), (12, 0), (15, 3), (15, 14), (1, 14)), fill="#111820")
        draw.rectangle((4, 1, 10, 5), fill="#cfcfcf")
        draw.rectangle((8, 1, 9, 4), fill="#717171")
        draw.rectangle((4, 8, 12, 12), fill="#b9c9de")
        draw.line((6, 10, 10, 10), fill="#00457d")
        disk = disk.rotate(-21, resample=Image.Resampling.NEAREST, expand=True)
        image.paste(disk, (4, 1), disk)
    return image


def draw_symbol(width, height, design):
    image = Image.new("RGBA", (width, height))
    draw = ImageDraw.Draw(image)
    cx, cy = width // 2, height // 2
    design, _, label = design.partition(":")
    match design:
        case "defense" | "attack":
            return draw_player_marker(width, height, design, label)
        case "direction" | "position":
            if design == "position":
                draw.ellipse((2, 2, width - 3, height - 3), fill="#ffffff")
            else:
                draw.polygon([(1, cy - 3), (cx, cy - 3), (cx, 1), (width - 2, cy),
                              (cx, height - 2), (cx, cy + 3), (1, cy + 3)], fill="#ffffff")
        case "up" | "down":
            sign = 1 if design == "up" else -1
            draw.rectangle((0, 0, width - 1, height - 1), fill="#a2a2a2", outline="black")
            draw.line((1, height - 2, 1, 1, width - 2, 1), fill="#eeeeea")
            draw.polygon([(cx, cy - 5 * sign), (cx + 5, cy), (cx + 2, cy),
                          (cx + 2, cy + 4 * sign), (cx - 2, cy + 4 * sign),
                          (cx - 2, cy), (cx - 5, cy)], fill="#151515")
        case "ball":
            radius = min(width, height) // 2 - 2
            draw.ellipse((cx - radius, cy - radius, cx + radius, cy + radius),
                         fill="#f3f3ea", outline="#323740")
            draw.polygon([(cx, cy - 4), (cx + 4, cy - 1), (cx + 2, cy + 4),
                          (cx - 2, cy + 4), (cx - 4, cy - 1)], fill="#323740")
            for dx, dy in ((0, -radius), (radius - 1, 1), (-radius + 1, 1), (0, radius - 1)):
                draw.line((cx, cy, cx + dx, cy + dy), fill="#323740")
        case "tactics-button":
            return draw_tactics_button(width, height, label)
        case "button":
            draw.rectangle((0, 0, width - 1, height - 1), fill="#aebed3", outline="#14171a")
            draw.line((1, height - 2, 1, 1, width - 2, 1), fill="#eeeeea")
            draw.line((2, height - 2, width - 2, height - 2, width - 2, 2), fill="#5c6e82")
        case _:
            raise ValueError(f"Unknown independent design: {design}")
    return image


def draw_hub_tile(width, height, role):
    image = draw_symbol(width, height, "button")
    draw = ImageDraw.Draw(image)
    cx = width // 2
    art_bottom = height - 21
    draw.rectangle((3, 3, width - 4, art_bottom), fill="#d0d5da", outline="#244459")
    draw.rectangle((3, art_bottom + 1, width - 4, height - 4), fill="#17688e")
    match role:
        case "classifica" | "risultati":
            draw.rectangle((cx - 23, 8, cx + 23, art_bottom - 4), fill="#e1e4e6", outline="#264868")
            for y in range(13, art_bottom - 5, 6):
                draw.line((cx - 19, y, cx + 19, y), fill="#67849c")
            for x in (cx - 11, cx + 8, cx + 13):
                draw.line((x, 9, x, art_bottom - 5), fill="#264868")
            if role == "risultati":
                draw.rectangle((cx - 16, 17, cx + 16, 30), fill="#155278")
                draw.text((cx, 23), "2 : 1", anchor="mm", fill="white", font=ImageFont.load_default(size=9))
        case "formazione" | "tattiche" | "avversari":
            draw.rectangle((4, 4, width - 5, art_bottom - 1), fill="#497e25")
            draw.rectangle((11, 8, width - 12, art_bottom - 5), outline="#d1dc9e")
            draw.line((cx, 8, cx, art_bottom - 5), fill="#d1dc9e")
            draw.ellipse((cx - 7, 16, cx + 7, 30), outline="#d1dc9e")
            for i, (x, y) in enumerate(((17, 25), (29, 15), (30, 32), (46, 22), (57, 15), (64, 30))):
                fill = "#fde576" if role != "avversari" or i < 3 else "#73bdff"
                draw.ellipse((x - 3, y - 3, x + 3, y + 3), fill=fill, outline="#1c3243")
            if role == "tattiche":
                draw.line((31, 31, 39, 27, 44, 24), fill="white", width=2)
        case "comprare" | "vendere" | "cassa" | "decisioni":
            draw.rectangle((cx - 22, 10, cx + 22, art_bottom - 5),
                           fill="#3c5958", outline="#263e4d", width=2)
            if role == "cassa":
                draw.ellipse((cx - 8, 15, cx + 8, 31), fill="#adbdb5", outline="#e5eee7")
                draw.line((cx - 4, 23, cx + 4, 23), fill="#294449", width=2)
            elif role == "decisioni":
                for bar, y in enumerate((28, 23, 17)):
                    x = cx - 14 + bar * 10
                    draw.rectangle((x, y, x + 6, 32), fill="#d4e5ac")
            else:
                sign = 1 if role == "comprare" else -1
                draw.line((cx - 12, 23, cx + 12, 23), fill="#eee79e", width=3)
                draw.polygon([(cx + 14 * sign, 23), (cx + 5 * sign, 16), (cx + 5 * sign, 30)],
                             fill="#eee79e")
        case _:
            raise ValueError(f"Unknown hub tile: {role}")
    return image


def hub_bindings(manager, artwork_review):
    bindings, hitboxes = {}, {}
    for index, role in enumerate(HUB_TILES):
        ref = 0x30464 + index * 20
        x, y, w, h, offset, _, control_id = struct.unpack_from("<4HI2H", manager, ref)
        require(control_id == 100 + index, f"Unexpected hub control at {ref:#x}")
        identifier = f"hub.tile.{role}"
        hitboxes[identifier] = [x, y, w, h]
        bindings[offset] = {
            "id": identifier,
            "screens": ["hub"],
            "evidence": f"PCMANAG.DAT hub control {control_id} at {ref:#x}.",
            "differences": "New pictogram and fixed tile frame; the caption is live text.",
            "visualReview": {"status": "rejected", "reference": "hub-day2.png",
                             "finding": artwork_review[role]},
            "image": draw_hub_tile(w, h, role),
        }
    return bindings, hitboxes


def pitch_bindings(manager):
    grid = struct.unpack_from("<135H", manager, 0x30EB0)
    sprites = struct.unpack_from("<39H", manager, 0x310BE)
    bounds = {}
    for index, cell in enumerate(grid):
        asset = sprites[cell]
        if asset != 0xFF:
            require(asset not in bounds, f"Pitch tile {asset} has ambiguous geometry")
            bounds[asset] = (1 + 20 * (index % 15), 1 + 20 * (index // 15))
    require(set(bounds) == set(range(21)), "Incomplete Tattiche pitch tile table")

    tiles, layout = {}, []
    for selected, variant in ((False, "normal"), (True, "selection")):
        pitch = draw_pitch(302, 182, selected)
        for index, (x, y) in bounds.items():
            ref = 0x30FBE + index * 8 + (4 if selected else 0)
            offset, = struct.unpack_from("<I", manager, ref)
            tiles[offset] = {
                "id": f"tattiche.pitch.tile.{index:02d}.{variant}",
                "screens": ["tattiche"],
                "evidence": f"PCMANAG.DAT pitch grid and sprite reference at {ref:#x}.",
                "differences": "Tile from independently drawn pitch geometry and measured solid colors.",
                "image": pitch.crop((x, y, x + 20, y + 20)),
            }
            layout.append({"id": tiles[offset]["id"], "column": (x - 1) // 20,
                           "row": (y - 1) // 20, "selected": selected})
    return tiles, layout


def marker_bindings(manager):
    bindings = {}
    for base, mode in ((0x31066, "defense"), (0x31092, "attack")):
        for index in range(11):
            ref = base + index * 4
            offset, = struct.unpack_from("<I", manager, ref)
            slot = index + 1
            bindings[offset] = {
                "id": f"tattiche.marker.{mode}.{slot:02d}",
                "screens": ["tattiche"],
                "evidence": f"PCMANAG.DAT marker draw at 0x11905/0x11939, reference at {ref:#x}.",
                "differences": "Independent circle or shaft-and-arrowhead marker with bold pixel numerals.",
                "design": f"{mode}:{slot}",
            }
    return bindings


def bind_screen_placements(manager, resources, screens):
    images = {int(r["internalId"], 16): r for r in resources if r["type"] == "image"}

    def attach(offset, identifier, screen, evidence, address, *, address_key="tableOffset", **placement):
        require(offset in images, f"PCMANAG.DAT {address:#x}: not an image record: {offset:#x}")
        resource = images[offset]
        exclusion = evidence.get("outOfScopeReason")
        if resource["status"] == "unmapped":
            resource.update(
                id=identifier, status="out_of_scope" if exclusion else "mapped",
                differences=exclusion or "Usage identified; independent replacement not yet authored.",
            )
        require((resource["status"] == "out_of_scope") == bool(exclusion),
                f"Conflicting scope for {offset:#x}: {identifier}")
        require(resource["id"] == identifier,
                f"Conflicting IDs for {offset:#x}: {resource['id']} and {identifier}")
        resource["screens"] = sorted(set(resource["screens"]) | {screen})
        resource.setdefault("placements", []).append({
            "screen": screen, **evidence,
            "tableFile": "PCMANAG.DAT", address_key: f"0x{address:05x}", **placement,
        })

    def push_immediate(address):
        instruction = manager[address]
        if instruction == 0x6a:
            return struct.unpack_from("<b", manager, address + 1)[0], address + 2
        require(instruction == 0x68, f"PCMANAG.DAT {address:#x}: expected an immediate operand")
        return struct.unpack_from("<H", manager, address + 1)[0], address + 3

    def push_data_pointer(address):
        require(manager[address] == 0x1e, f"PCMANAG.DAT {address:#x}: expected push ds")
        return push_immediate(address + 1)

    def renderer_arguments(entry, call, count):
        values = []
        for _ in range(count):
            value, call = push_immediate(call)
            values.append(value)
        require(manager[call:call + 3] == b"\x90\x0e\xe8"
                and call + 5 + struct.unpack_from("<h", manager, call + 3)[0] == entry,
                f"PCMANAG.DAT {call:#x}: expected call to renderer {entry:#x}")
        return values[::-1]

    def draw_coordinate(address, arguments):
        if not arguments or manager[address] != 0x8b:
            return push_immediate(address)
        load, argument, bp_offset, operation, delta, push = struct.unpack_from("<4BhB", manager, address)
        index, remainder = divmod(bp_offset - 6, 2)
        require((load, argument, push) == (0x8b, 0x46, 0x50)
                and remainder == 0 and 0 <= index < len(arguments) and operation in (0x05, 0x2d),
                f"PCMANAG.DAT {address:#x}: expected a renderer parameter plus an offset")
        return arguments[index] + (delta if operation == 0x05 else -delta), address + 7

    def load_image(address, expected_offset):
        high, operand = push_immediate(address)
        low, operand = push_immediate(operand)
        offset = (high << 16) | low
        require(offset == expected_offset, f"Unexpected image operand at {address:#x}")
        buffer, operand = push_data_pointer(operand)
        file_slot, call = push_data_pointer(operand)
        require(file_slot == 0x94 and manager[call:call + 5] == b"\x9a\x80\x01\xf6\x28",
                f"PCMANAG.DAT {address:#x}: expected GFX00 image loader")
        return offset, buffer

    for screen, layout in screens.items():
        evidence = ({"referenceCapture": layout["capture"]} if "capture" in layout else
                    {"sourceEvidence": layout["sourceEvidence"]})
        if layout.get("outOfScopeReason"):
            evidence["outOfScopeReason"] = layout["outOfScopeReason"]
        left, top = layout.get("surfaceOrigin", (0, 0))
        for role, address, expected_id, *primary_suffix in layout["controls"]:
            address = int(address, 16)
            x, y, w, h, _, control_id, primary, alternate = struct.unpack_from(
                "<6H2I", manager, address)
            require(control_id == expected_id and primary != alternate,
                    f"Unexpected control or sprite pair at {address:#x}")
            for variant, offset in (("primary", primary), ("alternate", alternate)):
                suffix = primary_suffix[0] if variant == "primary" and primary_suffix else variant
                attach(offset, f"{role}.{suffix}", screen, evidence, address,
                       controlId=control_id, variant=variant, hitbox=[left + x, top + y, w, h])
        for role, address in layout.get("images", ()):
            address = int(address, 16)
            x, y, offset = struct.unpack_from("<HHI", manager, address)
            attach(offset, role, screen, evidence, address, origin=[left + x, top + y])
        for role, load, draw, expected_offset, *context in layout.get("drawCalls", ()):
            load, draw, expected_offset = (int(value, 16) for value in (load, draw, expected_offset))
            offset, buffer = load_image(load, expected_offset)
            arguments, call_site = [], {}
            if context:
                (entry, caller, count), = context
                arguments = renderer_arguments(int(entry, 16), int(caller, 16), count)
                call_site = {"rendererOffset": entry, "argumentOffset": caller}
            y, operand = draw_coordinate(draw, arguments)
            x, operand = draw_coordinate(operand, arguments)
            draw_buffer, call = push_data_pointer(operand)
            require(draw_buffer == buffer and manager[call:call + 5] == b"\x9a\x07\x00\x46\x25",
                    f"PCMANAG.DAT {draw:#x}: expected draw of the loaded image")
            attach(offset, role, screen, evidence, load, address_key="codeOffset",
                   drawOffset=f"0x{draw:05x}", origin=[left + x, top + y], **call_site)
        for control in layout.get("constructedControls", ()):
            load, bind, expected = (int(control[key], 16) for key in ("load", "bind", "imageOffset"))
            offset, buffer = load_image(load, expected)
            require(manager[bind:bind + 6] == b"\x26\xc7\x47\x1e" + struct.pack("<H", buffer),
                    f"PCMANAG.DAT {bind:#x}: expected control image pointer assignment")
            positions = []
            for address in control.get("positionTableEntries", ()):
                address = int(address, 16)
                x, y = struct.unpack_from("<HH", manager, address)
                positions.append((x, y, {"tableOffset": f"0x{address:05x}"}))
            if "geometryPush" in control:
                address = int(control["geometryPush"], 16)
                h, operand = push_immediate(address)
                w, operand = push_immediate(operand)
                y, operand = push_immediate(operand)
                x, call = push_immediate(operand)
                require(manager[call:call + 5] == b"\x9a\xdf\x11\x9d\x22"
                        and [w, h] == images[offset]["originalDimensions"],
                        f"PCMANAG.DAT {address:#x}: unexpected control creation geometry")
                positions.append((x, y, {"geometryOffset": f"0x{address:05x}"}))
            require(positions, f"Missing positions for {control['id']}")
            for x, y, position_source in positions:
                attach(offset, control["id"], screen, evidence, load, address_key="codeOffset",
                       bindingOffset=f"0x{bind:05x}", origin=[left + x, top + y], **position_source)


def save_image(assets, resource, path, image, differences):
    target = assets / path
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target, optimize=True)
    resource.update(status="recreated", recreatedDimensions=list(image.size),
                    recreatedPath=path, differences=differences)


def build(reference, assets):
    spec = read_json(SPEC)
    gfx = (reference / "GFX00.DAT").read_bytes()
    manager = (reference / "PCMANAG.DAT").read_bytes()
    dgf = (reference / "CAL94951.DGF").read_bytes()
    crests = []
    for index, (offset, *_) in enumerate(BADGES):
        palette = struct.unpack_from(">H", dgf, offset)[0]
        kind, width, height, planes = struct.unpack_from("<BHHB", dgf, offset + 2 + 3 * palette)
        require((palette, kind, width, height, planes) ==
                (16, 1, 48, 65 if index == 3 else 64, 4), f"Invalid crest record for {index}")
        path = f"crests/team-{index:02d}.png"
        with Image.open(assets / path) as image:
            require(image.format == "PNG" and image.mode == "RGBA" and image.size == (width, height),
                    f"Invalid supplied crest: {path}")
            image.verify()
        crests.append(record(f"club.badge.{index:02d}", "CAL94951.DGF", offset, "image",
                             (width, height), screens=list(CREST_SCREENS), status="recreated",
                             recreatedDimensions=[width, height], recreatedPath=path,
                             differences="Supplied artwork fitted proportionally within the original slot.",
                             visualReview={"status": "supplied",
                                           "finding": "Placement verified; not a claim of the exact DOS variant."}))
    resources = []
    bindings = {int(key, 16): value for key, value in spec["gfxBindings"].items()}
    tiles, pitch_layout = pitch_bindings(manager)
    bindings.update(tiles)
    bindings.update(marker_bindings(manager))
    hub, hitboxes = hub_bindings(manager, spec["hubArtworkReview"])
    bindings.update(hub)
    for offset, kind, dimensions, fields in sorted(read_graphics(gfx)):
        binding = bindings.pop(offset, {})
        resource = record(binding.get("id", f"gfx00.{offset:05x}"),
                          "GFX00.DAT", offset, kind, dimensions, **fields)
        resource.update({key: value for key, value in binding.items() if key not in {"design", "image"}})
        if "design" in binding or "image" in binding:
            require(kind == "image", f"Cannot draw a replacement for {kind}")
            image = binding["image"] if "image" in binding else draw_symbol(*dimensions, binding["design"])
            save_image(assets, resource, f"visual/images/{resource['id']}.png",
                       image, binding["differences"])
        resources.append(resource)
    require(not bindings, f"Graphics bindings do not point to record boundaries: {bindings}")
    bind_screen_placements(manager, resources, spec["screenPlacements"])

    resources.extend(crests)

    for profile in spec["fontProfiles"]:
        file, offset = profile["file"], int(profile["offset"], 16)
        data = manager if file == "PCMANAG.DAT" else gfx
        metrics = font_metrics(data, int(profile["glyphStart"], 16), profile["glyphCount"],
                               len(data))
        role = profile["id"]
        existing = next((r for r in resources if r["originalFile"] == file
                         and r["internalId"] == f"0x{offset:05x}"), None)
        resource = existing if existing is not None else record(role, file, offset, "font", None)
        path = f"visual/fonts/{role}.json"
        write_json(assets / path, {"family": profile["family"], "weight": profile["weight"],
                                   "spaceAdvance": profile["spaceAdvance"], "metrics": metrics})
        resource.update(id=role, screens=profile["screens"], status="recreated",
                        recreatedPath=path, differences=profile["differences"])
        if existing is None:
            resources.append(resource)

    pitch = record("tattiche.pitch", "PCMANAG.DAT", None, "image", (302, 182),
                   screens=["tattiche"], evidence="Stock screen measurements; source offset unverified.")
    save_image(assets, pitch, "visual/images/tattiche.pitch.png", draw_pitch(302, 182),
               "Independent geometric pitch with geometric corner, centre and penalty markings; "
               "markers and editing overlays are separate.")
    resources.append(pitch)
    samples = spec["tatticheLayout"].pop("textSamples")
    spec["tatticheLayout"]["pitchTiles"] = pitch_layout
    layouts = {
        "tattiche": spec["tatticheLayout"],
        "hub": {"viewport": VIEWPORT, "rectangles": hitboxes, "hitboxes": hitboxes},
        "typography": {"viewport": VIEWPORT, "rectangles": {},
                       "textSamples": samples + spec["additionalTextSamples"]},
    }
    for name, layout in layouts.items():
        path = f"visual/layout/{name}.json"
        write_json(assets / path, layout)
        resources.append(record(f"{name}.layout", None, None, "layout", VIEWPORT,
                                recreatedDimensions=VIEWPORT, recreatedPath=path,
                                screens=[name] if name != "typography" else
                                sorted({s["screen"] for s in layouts[name]["textSamples"]}),
                                status="recreated",
                                differences="Measured layout; verified input bounds are separate from artwork."))

    containers = []
    with (ROOT / "docs" / "PC-CALCIO-3-phase1-inventory.csv").open(newline="", encoding="utf-8") as file:
        for row in csv.DictReader(file):
            if row["extension"] in {".BBM", ".DAT", ".DGF", ".EMP", ".EMF", ".GRC", ".JPG", ".BIN"}:
                containers.append({"file": row["path"], "type": row["format_identification"],
                                   "bytes": int(row["bytes"])})
    write_json(assets / MANIFEST, {
        "schemaVersion": 1,
        "logicalViewport": VIEWPORT,
        "originalPayloadsExported": False,
        "exportNote": "DOS artwork and glyph bitmaps were not exported or bundled. Replacements use independent designs and supplied club crests.",
        "containerInventory": containers,
        "resources": resources,
    })


def check_placements(resource):
    identifier = resource["id"]
    placements = resource.get("placements", [])
    excluded = resource["status"] == "out_of_scope"
    if resource["status"] == "mapped" or excluded:
        require(placements and resource["originalDimensions"] and resource["differences"],
                f"Classified resource is missing provenance: {identifier}")
    for placement in placements:
        require(bool(placement.get("outOfScopeReason")) == excluded,
                f"Inconsistent scope provenance: {identifier}")
        address = placement.get("codeOffset", placement.get("tableOffset", ""))
        offsets = [address]
        if "codeOffset" in placement:
            if "bindingOffset" in placement:
                position_keys = {"tableOffset", "geometryOffset"} & placement.keys()
                require(len(position_keys) == 1, f"Expected one control position source: {identifier}")
                offsets.extend((placement["bindingOffset"], placement[next(iter(position_keys))]))
            else:
                offsets.append(placement.get("drawOffset", ""))
        require(placement["screen"] in resource["screens"]
                and (placement.get("referenceCapture") or placement.get("sourceEvidence"))
                and placement["tableFile"] == "PCMANAG.DAT"
                and all(re.fullmatch(r"0x[0-9a-f]{5}", offset) for offset in offsets),
                f"Invalid placement provenance: {identifier}")
        if "hitbox" in placement:
            x, y, w, h = placement["hitbox"]
            require(placement["controlId"] >= 0 and placement["variant"] in {"primary", "alternate"},
                    f"Missing control metadata: {identifier}")
        else:
            x, y = placement["origin"]
            w, h = resource["originalDimensions"]
        require(0 <= x < x + w <= VIEWPORT[0] and 0 <= y < y + h <= VIEWPORT[1],
                f"Out-of-bounds placement: {identifier}")


def runtime_illustrations(assets):
    hub = read_json(assets / "visual/layout/hub.json")
    for tile, (_, _, width, _) in hub["rectangles"].items():
        role = tile.rsplit(".", 1)[-1]
        size = (width - 4, 46) if role in {"classifica", "risultati"} else (width - 6, 39)
        yield f"visual/illustrations/hub/{role}.png", size
    yield "visual/illustrations/bonus-portrait.png", (31, 41)


def build_runtime_art(sources, assets):
    from manager_preview_modern_art import bonus_portrait, tile
    from verify_manager_reference import read_verified

    spec = read_json(SPEC)["approvedPreviewArtwork"]
    for key in ("hubAtlas", "bonusPortraitSource"):
        read_verified(sources / spec[key]["filename"], spec[key]["sha256"])
    with (Image.open(sources / spec["hubAtlas"]["filename"]) as source,
          Image.open(sources / spec["bonusPortraitSource"]["filename"]) as portrait):
        atlas = source.convert("RGB")
        for path, size in runtime_illustrations(assets):
            target = assets / path
            target.parent.mkdir(parents=True, exist_ok=True)
            art = tile(atlas, target.stem, size) if target.parent.name == "hub" else bonus_portrait(portrait, size)
            art.save(target, optimize=True)


def check_runtime_art(assets):
    fonts = {
        "barlowcondensed": ("BarlowCondensed-Black.ttf", "BarlowCondensed-BlackItalic.ttf"),
        "chakrapetch": ("ChakraPetch-Bold.ttf", "ChakraPetch-Regular.ttf"),
        "exo2": ("Exo2[wght].ttf",),
        "goldman": ("Goldman-Regular.ttf",),
        "orbitron": ("Orbitron[wght].ttf",),
        "rajdhani": ("Rajdhani-Bold.ttf", "Rajdhani-Medium.ttf"),
        "rubik": ("Rubik[wght].ttf",),
    }
    paths = set()
    for family, names in fonts.items():
        directory = f"visual/fonts/{family}"
        license_path = f"{directory}/OFL.txt"
        require("SIL OPEN FONT LICENSE" in (assets / license_path).read_text(encoding="utf-8"),
                f"Missing OFL text: {family}")
        paths.add(license_path)
        for name in names:
            path = f"{directory}/{name}"
            require((assets / path).read_bytes().startswith(b"\x00\x01\x00\x00"), f"Not a TTF: {path}")
            paths.add(path)
    for path, (width, height) in runtime_illustrations(assets):
        with Image.open(assets / path) as image:
            require(image.format == "PNG" and image.size == (2 * width, 2 * height), f"Wrong illustration bounds: {path}")
            image.verify()
        paths.add(path)
    return paths


APPROVED_CRESTS = (
    ("Milan", "b2d84b9d717d62e68c52c8d98324df7d38a5e7c729a864237adf77c7eb94fb57"),
    ("Juventus", "7686829e596fd8190c8274ec418c3cbbbf029aa37b8660047195f797a1f6a4f3"),
    ("Sampdoria", "6824e3917baa1ee1a4e71edd2a4ce5afe11dfedbffdc96108e8325abcc0a73c7"),
    ("Lazio", "5e48c6bfd544f1edd502074b2cd36982e71ba1a41197a89e7c4113f645f1c30e"),
    ("Parma", "59e3a146527eb9b04246df700ae0e18794c99f82f4f4416fe5ddfbc96aec5785"),
    ("Napoli", "36300d0ba57cf2c00f16731d11d540a8e80aa0303b3a291218f0751e6ac43a36"),
    ("Roma", "c56e66e1cc0e2bb78cd936cd89e0bfef2b58f2f7864daaf4f3803b7254bdf742"),
    ("Torino", "e98d490848dc9b5b9abd5ac1be88455248bace078679d14ab9c97645e8a23b9d"),
    ("Foggia", "e968fb457ca1c8ef87ded0bd8cb42817ab9785180532a3bf726dd60299e50e52"),
    ("Cremonese", "a273569dd66eb9bac53c541aaa239c96264df70849b1d7b38d99475c1ba55106"),
    ("Genoa", "daa47c64e88b13ecf494cd23e6ffef948caf5cab843b03fd0539d59a280d9104"),
    ("Cagliari", "80196ffdb587c1e66ab227d5d6943a8a66ff1aca11bef9d27bb428969087b451"),
    ("Inter", "4b051aa3eca80c7e7cae0cada19a0050f143f42ccf9783d7efbc3afbea91759b"),
    ("Reggiana", "d7d36d806504400d2c40f5c2f86006852a622cf95b5fa07fecf752ebf0fb0274"),
    ("Fiorentina", "e0439bdee360ecfb4b10c2363d90e540a79112017d2bf8488378190cb2d4076e"),
    ("Bari", "48da77042c65e41fa2bdbc3323133eb523668be7a8ee804a2c85d03a6c0f353e"),
    ("Brescia", "bf03b281eb7ca5922bac2ac3abc543c5d78e7f56e164eb35a1e5371abac83d97"),
    ("Padova", "d2875666e7326a6d764a1832c2bc695c31e8f49bb6c9f41869998a466a626653"),
)


def check_approved_crests(assets, manifest):
    clubs = read_json(assets / "seasons/1994-95.json")["teams"]
    club_names = {club["id"]: club["name"] for club in clubs if club["id"] != 18}
    require(club_names == {i: name for i, (name, _) in enumerate(APPROVED_CRESTS)}, "Wrong crest club IDs or names")
    bindings = {r["id"]: r["recreatedPath"] for r in manifest["resources"] if r["id"].startswith("club.badge.")}
    require(bindings == {f"club.badge.{i:02}": f"crests/team-{i:02}.png" for i in club_names},
            "Wrong approved crest manifest bindings")
    for i, (name, approved_hash) in enumerate(APPROVED_CRESTS):
        path = assets / bindings[f"club.badge.{i:02}"]
        require(sha256(path.read_bytes()).hexdigest() == approved_hash, f"Approved {name} crest bytes changed")
        with Image.open(path) as image:
            require(image.size == (48, 65 if name == "Lazio" else 64) and image.format == "PNG",
                    f"Wrong {name} crest format or dimensions")


def check(assets, apk=None):
    manifest = read_json(assets / MANIFEST)
    require(manifest["logicalViewport"] == VIEWPORT and manifest["originalPayloadsExported"] is False,
            "Unexpected viewport or original-payload status")
    check_approved_crests(assets, manifest)
    ids, sources, paths = set(), set(), {MANIFEST}
    counts = dict.fromkeys(STATES, 0)
    for r in manifest["resources"]:
        identifier, status, path = r["id"], r["status"], r["recreatedPath"]
        require(re.fullmatch(r"[a-z0-9]+(?:[.-][a-z0-9]+)*", identifier) and identifier not in ids,
                f"Invalid or duplicate ID: {identifier}")
        ids.add(identifier)
        source = (r["originalFile"], r["internalId"])
        if all(source):
            require(source not in sources, f"Mapped original twice: {source}")
            sources.add(source)
        require(status in STATES, f"Invalid resource status: {status}")
        counts[status] += 1
        check_placements(r)
        if status != "recreated":
            require(path is None and r["recreatedDimensions"] is None,
                    f"Non-recreated resource has an output: {identifier}")
            continue
        require(path is not None and re.fullmatch(r"(?:visual|crests)/[a-z0-9/.-]+\.(?:png|json)", path)
                and ".." not in path and path not in paths, f"Invalid or duplicate output: {path}")
        require(r["screens"] and r["differences"], f"Incomplete replacement record: {identifier}")
        paths.add(path)
        target = assets / path
        match r["type"]:
            case "image":
                with Image.open(target) as image:
                    require(image.format == "PNG" and list(image.size) ==
                            r["originalDimensions"] == r["recreatedDimensions"],
                            f"Wrong image format or bounds: {path}")
                    image.verify()
            case "font":
                profile = read_json(target)
                require(profile["family"] == "sans-serif" and 100 <= profile["weight"] <= 900
                        and 0 < profile["spaceAdvance"] <= 16
                        and all(len(fields) == 5 for fields in profile["metrics"].values()),
                        f"Invalid platform font profile: {path}")
            case "layout":
                layout = read_json(target)
                require(layout["viewport"] == VIEWPORT, f"Wrong layout viewport: {path}")
                rects = list(layout["rectangles"].items()) + list(layout.get("hitboxes", {}).items())
                for key, (x, y, w, h) in rects:
                    require(w > 0 and h > 0 and 0 <= x < x + w <= VIEWPORT[0]
                            and 0 <= y < y + h <= VIEWPORT[1], f"Out of bounds: {key}")
            case _:
                raise ValueError(f"Invalid replacement type: {r['type']}")
    paths.update({"seasons/1994-95.json", "tactics/presets.json"})
    paths.update(check_runtime_art(assets))
    actual = {f.relative_to(assets).as_posix() for f in assets.rglob("*") if f.is_file()}
    require(actual == paths, f"Unexpected/missing assets: {actual ^ paths}")
    if apk:
        with ZipFile(apk) as archive:
            packed = {n.removeprefix("assets/") for n in archive.namelist()
                      if n.startswith("assets/") and not n.endswith("/")}
            require(packed == paths, f"Unexpected/missing APK assets: {packed ^ paths}")
            for name in paths:
                require(archive.read("assets/" + name) == (assets / name).read_bytes(),
                        f"APK asset does not match verified source: {name}")
    print(f"{len(ids)} resource entries; " +
          ", ".join(f"{counts[status]} {status}" for status in sorted(counts)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reference", type=Path, help="Local DOS reference; omit to check only")
    parser.add_argument("--runtime-art", type=Path, help="Directory with the two pinned independent illustration sources")
    parser.add_argument("--apk", type=Path, help="Also check the exact APK asset contents")
    args = parser.parse_args()
    if args.reference:
        build(args.reference, ASSETS)
    if args.runtime_art:
        build_runtime_art(args.runtime_art, ASSETS)
    check(ASSETS, args.apk)


if __name__ == "__main__":
    main()
