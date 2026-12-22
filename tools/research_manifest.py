#!/usr/bin/env python3
"""Create deterministic manifests for the PC Calcio 3 research archive.

The tool only reads archive members and their bytes. It never executes an
extracted executable or copies members into an application asset directory.
"""

from __future__ import annotations

import argparse
import copy
import csv
import hashlib
import io
import json
import math
import os
from pathlib import PurePosixPath
import shutil
import struct
import subprocess
import sys
import wave
import zlib
from collections import Counter
from pathlib import Path
from typing import Any, Sequence


KNOWN_ARCHIVE_SHA256 = (
    "17222e57e47c8507b9768aaee937a2b450a372f86225494188ab236e4a7eae50"
)
EMP_PARAGRAPH_BYTES = 16
DGF_EQUIPMENT_BLOCK_BYTES = 11_707
DGF_COPYRIGHT_1994 = b"Copyright (c)1994 Dinamic Multimedia"
VOC_HEADER = b"Creative Voice File"
VOC_SIGNATURE = VOC_HEADER + b"\x1a"
FORM_HEADER = b"FORM"
GFX_PANEL_PNG_VERSION = 1
GFX_PANEL_STREAM_FILE_OFFSET = 0x30C80
GFX_PANEL_STREAM_DS_OFFSET = 0xA50
GFX_PANEL_CONTROL_TABLE_FILE_OFFSET = 0x30CF8
GFX_PANEL_CONTROL_TABLE_DS_OFFSET = 0xAC8
GFX_PANEL_WIDTH = 640
GFX_PANEL_HEIGHT = 480
GFX_PANEL_SELECTED_MODE = 0
GFX_PANEL_PALETTE_FILE = "PAL1.BBM"
GFX_SEASON_DBC_FILE = "CAL94951.DBC"
GFX_SEASON_DGF_FILE = "CAL94951.DGF"
ACTLIG_HEADER = (
    b"PC Calcio v1.0 Scudetto 94-95 - Copyright (c)1994 "
    b"DINAMIC MULTIMEDIA\x00"
)
ACTLIG_TEAM_COUNT = 19
ACTLIG_MANAGER_COUNT = 18
ACTLIG_PROFILE_COUNT = 20
ACTLIG_TEAM_FIXED_BYTES = 326
ACTLIG_PLAYER_FIXED_BYTES = 32
ACTLIG_PROFILE_FIXED_BYTES = 72
LIGA_SLOT_PREFIX_BYTES = 21
PC_TACTIC_FILE_BYTES = 230
PC_TACTIC_NAME_BYTES = 24
PC_TACTIC_METADATA_BYTES = 16
PC_TACTIC_TIMESTAMP_BYTES = 14
PC_NEWS_RECORD_BYTES = 60
PC_NEWS_CAPACITY = 79
PC_NEWS_EVENT_NAMES = {
    0: "player_put_for_sale",
    1: "offer_rejected",
    2: "offer_accepted",
    3: "player_bought",
    4: "player_removed_from_sale",
    5: "player_offer_made",
    6: "player_suspended",
    7: "match_injury",
    8: "training_injury",
    9: "news_9",
    10: "news_10",
}
PC_TACTIC_PRESETS = {
    "3-4-3": (
        0, 3, 2, 3, 0, 4, 0, 4,
        0, 5, 6, 4, 1, 7, 4, 7,
        0, 0, 6, 4, 1, 1, 4, 1,
        0, 3, 6, 3, 1, 4, 4, 4,
        3, 2, 6, 5, 4, 4, 7, 4,
        4, 0, 9, 4, 6, 1, 10, 1,
        9, 4, 6, 5, 9, 6, 12, 6,
        5, 6, 8, 3, 6, 7, 10, 7,
        10, 2, 5, 5, 10, 4, 12, 4,
        5, 2, 8, 5, 7, 4, 11, 4,
        9, 0, 6, 5, 9, 2, 12, 2,
    ),
    "3-5-2": (
        0, 3, 2, 3, 0, 4, 0, 4,
        0, 5, 8, 4, 2, 6, 5, 6,
        0, 0, 8, 4, 2, 2, 5, 2,
        0, 2, 5, 5, 1, 4, 4, 4,
        3, 1, 7, 5, 5, 2, 8, 2,
        6, 0, 9, 4, 7, 1, 12, 1,
        6, 5, 9, 4, 7, 7, 12, 7,
        5, 3, 9, 5, 5, 6, 10, 6,
        10, 2, 5, 5, 11, 4, 13, 4,
        4, 2, 8, 5, 5, 4, 10, 4,
        9, 0, 6, 5, 10, 3, 12, 3,
    ),
    "4-3-3": (
        0, 3, 2, 3, 0, 4, 0, 4,
        0, 6, 8, 3, 3, 7, 6, 7,
        0, 0, 10, 4, 3, 1, 7, 1,
        0, 2, 5, 5, 2, 5, 4, 5,
        0, 2, 5, 5, 2, 3, 4, 3,
        6, 0, 9, 4, 6, 1, 12, 1,
        8, 4, 7, 5, 10, 7, 12, 6,
        6, 5, 8, 4, 6, 7, 11, 7,
        10, 2, 5, 5, 11, 4, 13, 4,
        5, 2, 7, 5, 6, 4, 10, 4,
        9, 0, 6, 5, 10, 1, 12, 2,
    ),
    "4-4-2": (
        0, 3, 2, 3, 0, 4, 0, 4,
        0, 6, 8, 3, 2, 7, 5, 7,
        0, 0, 10, 4, 2, 1, 6, 1,
        0, 2, 6, 5, 2, 5, 5, 5,
        0, 2, 6, 5, 1, 3, 4, 3,
        5, 0, 10, 3, 6, 1, 11, 1,
        5, 3, 9, 4, 6, 5, 12, 5,
        6, 5, 9, 4, 7, 7, 11, 7,
        10, 2, 5, 5, 11, 5, 13, 5,
        4, 1, 8, 6, 6, 3, 10, 3,
        9, 1, 6, 5, 11, 3, 13, 3,
    ),
    "5-3-2": (
        0, 3, 2, 3, 0, 4, 0, 4,
        0, 6, 8, 3, 2, 7, 5, 7,
        0, 0, 10, 3, 2, 1, 6, 1,
        0, 2, 6, 5, 1, 4, 4, 4,
        0, 4, 7, 4, 2, 6, 5, 6,
        0, 1, 7, 4, 2, 2, 5, 2,
        6, 0, 9, 4, 7, 1, 11, 1,
        6, 4, 9, 5, 7, 7, 11, 7,
        10, 2, 5, 6, 11, 5, 13, 5,
        5, 2, 7, 5, 6, 4, 10, 4,
        9, 0, 6, 5, 10, 2, 12, 3,
    ),
    "5-4-1": (
        0, 3, 2, 3, 0, 4, 0, 4,
        0, 6, 8, 3, 2, 7, 5, 7,
        0, 0, 10, 3, 2, 1, 5, 1,
        0, 2, 6, 5, 1, 4, 4, 4,
        0, 4, 6, 4, 2, 6, 5, 6,
        0, 1, 6, 4, 1, 2, 4, 2,
        6, 5, 9, 4, 7, 7, 11, 7,
        6, 0, 9, 4, 7, 1, 11, 1,
        9, 2, 6, 5, 10, 4, 12, 4,
        5, 2, 9, 5, 6, 5, 10, 5,
        6, 1, 7, 5, 6, 3, 10, 3,
    ),
}
GFX_FONT_FILE = "PCMANAG.DAT"
GFX_FONT_OFFSET = 0x36A08
GFX_FONT_CONFIDENCE = (
    "embedded glyph structure; used for the static team-name renderer; "
    "runtime font-index binding remains inferred"
)


GFX_PANEL_SPECS = (
    {
        "control_id": 0x64,
        "mode": 0,
        "behavior": "play",
        "x": 0x1B,
        "y": 0x13D,
        "width": 0x55,
        "height": 0x40,
        "state_count": 2,
        "primary_offset": 0x000667F0,
        "alternate_offset": 0x00066FE1,
    },
    {
        "control_id": 0x65,
        "mode": 1,
        "behavior": "watch",
        "x": 0x71,
        "y": 0x13D,
        "width": 0x59,
        "height": 0x40,
        "state_count": 2,
        "primary_offset": 0x000677D2,
        "alternate_offset": 0x0006807B,
    },
    {
        "control_id": 0x66,
        "mode": 2,
        "behavior": "result_only",
        "x": 0xCB,
        "y": 0x13D,
        "width": 0x59,
        "height": 0x40,
        "state_count": 2,
        "primary_offset": 0x00068924,
        "alternate_offset": 0x000691CD,
    },
    {
        "control_id": 0x67,
        "behavior": "auxiliary_option",
        "x": 0x1C8,
        "y": 0x13D,
        "width": 0x4B,
        "height": 0x40,
        "state_count": 3,
        "primary_offset": 0x00069A76,
        "alternate_offset": 0x0006A1AF,
    },
    {
        "control_id": 0x68,
        "behavior": "auxiliary_option",
        "x": 0x214,
        "y": 0x13D,
        "width": 0x4B,
        "height": 0x40,
        "state_count": 3,
        "primary_offset": 0x0006A8E8,
        "alternate_offset": 0x0006B021,
    },
)

GFX_PANEL_HEADER_RESOURCES = (
    {"offset": 0x000664BE, "x": 0x152, "y": 0x13D},
    {"offset": 0x00066325, "x": 0x152, "y": 0x171},
    {"offset": 0x00066657, "x": 0x152, "y": 0x1B2},
    {"offset": 0x0006B94C, "x": 0x1B, "y": 0x191},
)


class ManifestError(RuntimeError):
    """Raised when an archive cannot be inspected safely."""


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def normalize_member_name(name: str) -> str:
    if "\x00" in name:
        raise ManifestError("Archive contains a member name with a NUL byte")
    normalized = name.replace("\\", "/")
    if normalized.startswith("/"):
        raise ManifestError(f"Archive contains an absolute member path: {name!r}")
    parts = PurePosixPath(normalized).parts
    if any(part == ".." for part in parts):
        raise ManifestError(f"Archive contains a parent traversal path: {name!r}")
    return "/".join(part for part in parts if part not in ("", "."))


def _run_archive_command(command: Sequence[str]) -> subprocess.CompletedProcess[bytes]:
    try:
        return subprocess.run(
            command,
            check=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
        )
    except FileNotFoundError as exc:
        raise ManifestError(f"Archive reader not found: {command[0]}") from exc
    except subprocess.CalledProcessError as exc:
        stderr = exc.stderr.decode("utf-8", errors="replace").strip()
        raise ManifestError(
            f"Archive reader failed ({exc.returncode}): {stderr or command[0]}"
        ) from exc


def list_archive_members(archive: Path, tar_program: str = "tar") -> list[str]:
    result = _run_archive_command([tar_program, "-tvf", os.fspath(archive)])
    lines = result.stdout.decode("utf-8", errors="strict").splitlines()
    members: list[str] = []
    for line in lines:
        fields = line.split(None, 8)
        if len(fields) != 9 or not fields[0]:
            raise ManifestError(f"Cannot parse archive listing line: {line!r}")
        file_type = fields[0][0]
        name = fields[8]
        if file_type == "d":
            continue
        if file_type != "-":
            raise ManifestError(
                f"Unsupported archive member type {file_type!r}: {name!r}"
            )
        normalized = normalize_member_name(name)
        if normalized:
            members.append(normalized)
    members.sort(key=lambda value: (value.casefold(), value))
    return members


def read_archive_member(
    archive: Path, member: str, tar_program: str = "tar"
) -> bytes:
    result = _run_archive_command(
        [tar_program, "-xOf", os.fspath(archive), "--", member]
    )
    return result.stdout


def _u16(data: bytes, offset: int) -> int:
    return struct.unpack_from("<H", data, offset)[0]


def _u32(data: bytes, offset: int) -> int:
    return struct.unpack_from("<I", data, offset)[0]


def detect_mz_pe(data: bytes) -> dict[str, Any] | None:
    if len(data) < 28 or data[:2] != b"MZ":
        return None

    last_page_bytes, page_count, relocation_count, header_paragraphs = (
        struct.unpack_from("<4H", data, 2)
    )
    module_bytes = (
        (page_count - 1) * 512 + last_page_bytes
        if last_page_bytes
        else page_count * 512
    )
    result: dict[str, Any] = {
        "format": "dos_mz",
        "mz": {
            "header_bytes": header_paragraphs * 16,
            "relocations": relocation_count,
            "module_image_bytes": module_bytes,
            "trailing_bytes": len(data) - module_bytes,
        },
    }

    if len(data) < 64:
        return result
    pe_offset = _u32(data, 0x3C)
    if pe_offset + 24 > len(data) or data[pe_offset : pe_offset + 4] != b"PE\0\0":
        return result

    machine, sections, _, _, _, optional_header_size, characteristics = (
        struct.unpack_from("<2H3I2H", data, pe_offset + 4)
    )
    result["format"] = "windows_pe"
    result["pe"] = {
        "offset": pe_offset,
        "machine": f"0x{machine:04x}",
        "sections": sections,
        "optional_header_bytes": optional_header_size,
        "is_dll": bool(characteristics & 0x2000),
    }
    return result


def detect_voc(data: bytes) -> dict[str, Any] | None:
    if len(data) < 26 or not data.startswith(VOC_HEADER):
        return None
    header_size = _u16(data, 20)
    version = _u16(data, 22)
    version_valid_marker = _u16(data, 24)
    if header_size < 26 or header_size > len(data):
        return {
            "format": "creative_voice",
            "voc": {
                "recognized": False,
                "header_bytes": header_size,
                "version": f"{version:04x}",
                "problem": "invalid header size",
            },
        }
    blocks: list[dict[str, Any]] = []
    position = header_size
    truncated = False
    while position < len(data):
        block_type = data[position]
        position += 1
        if block_type == 0:
            break
        if position + 3 > len(data):
            truncated = True
            break
        block_size = int.from_bytes(data[position : position + 3], "little")
        position += 3
        if position + block_size > len(data):
            truncated = True
            block: dict[str, Any] = {
                "type": block_type,
                "declared_bytes": block_size,
                "truncated": True,
            }
            blocks.append(block)
            break

        payload = data[position : position + block_size]
        block = {"type": block_type, "bytes": block_size}
        if block_type == 1 and block_size >= 2:
            time_constant = payload[0]
            divisor = 256 - time_constant
            block.update(
                {
                    "sample_rate_hz": (
                        round(1_000_000 / divisor, 3) if divisor else None
                    ),
                    "codec": payload[1],
                    "sample_bytes": block_size - 2,
                }
            )
        elif block_type == 6 and block_size >= 2:
            block["repeat_count_raw"] = int.from_bytes(payload[:2], "little")
        elif block_type == 8 and block_size >= 4:
            block["extended_header"] = payload[:4].hex()
        blocks.append(block)
        position += block_size

    return {
        "format": "creative_voice",
        "voc": {
            "recognized": True,
            "header_bytes": header_size,
            "version": f"{version:04x}",
            "identifier_checksum": f"0x{version_valid_marker:04x}",
            "block_count": len(blocks),
            "blocks": blocks,
            "truncated": truncated,
        },
    }


def decode_voc_pcm(data: bytes) -> tuple[bytes, dict[str, Any]]:
    if len(data) < 26:
        raise ManifestError("VOC file is shorter than its 26-byte header")
    if data[:20] != VOC_SIGNATURE:
        raise ManifestError("Invalid Creative Voice signature")

    header_size = _u16(data, 20)
    version = _u16(data, 22)
    identification = _u16(data, 24)
    expected_identification = (0x1234 + (~version & 0xFFFF)) & 0xFFFF
    if header_size < 26 or header_size > len(data):
        raise ManifestError(f"Invalid VOC header size: {header_size}")
    if identification != expected_identification:
        raise ManifestError(
            "Invalid VOC header identification code: "
            f"expected 0x{expected_identification:04x}, got 0x{identification:04x}"
        )

    pcm_parts: list[bytes] = []
    blocks: list[dict[str, Any]] = []
    sample_rates: list[float] = []
    position = header_size
    terminated = False
    while position < len(data):
        block_type = data[position]
        position += 1
        if block_type == 0:
            terminated = True
            break
        if position + 3 > len(data):
            raise ManifestError("Truncated VOC block header")

        block_size = int.from_bytes(data[position : position + 3], "little")
        position += 3
        block_end = position + block_size
        if block_end > len(data):
            available = len(data) - position
            raise ManifestError(
                f"Truncated VOC block: declared {block_size} payload bytes, "
                f"only {available} available"
            )
        payload = data[position:block_end]
        block: dict[str, Any] = {"type": block_type, "bytes": block_size}

        if block_type == 1:
            if block_size < 2:
                raise ManifestError(
                    "Invalid VOC sound block: payload is shorter than 2 bytes"
                )
            time_constant, codec = payload[:2]
            divisor = 256 - time_constant
            if divisor == 0:
                raise ManifestError("Invalid VOC sound block sample-rate constant")
            if codec != 0:
                raise ManifestError(
                    f"Unsupported VOC sound codec {codec}; "
                    "only codec 0 PCM can be decoded"
                )
            rate = 1_000_000 / divisor
            sample_rates.append(rate)
            pcm_parts.append(payload[2:])
            block.update(
                {
                    "sample_rate_hz": round(rate, 3),
                    "codec": codec,
                    "sample_bytes": len(payload) - 2,
                }
            )
        elif block_type == 6:
            if block_size != 2:
                raise ManifestError(
                    f"Invalid VOC repeat block size: expected 2, got {block_size}"
                )
            block["repeat_count_raw"] = int.from_bytes(payload, "little")
        elif block_type == 7:
            if block_size != 0:
                raise ManifestError(
                    f"Invalid VOC repeat-end block size: expected 0, got {block_size}"
                )
        elif block_type == 8:
            if block_size != 4:
                raise ManifestError(
                    f"Invalid VOC extended block size: expected 4, got {block_size}"
                )
            block["extended_header"] = payload.hex()
        else:
            raise ManifestError(f"Unsupported VOC block type {block_type}")

        blocks.append(block)
        position = block_end

    if not terminated:
        raise ManifestError("VOC data is missing the terminating block")
    if position != len(data):
        raise ManifestError("VOC file contains bytes after the terminating block")
    if not sample_rates or not pcm_parts:
        raise ManifestError("VOC file contains no codec-0 PCM sound blocks")

    first_rate = sample_rates[0]
    if any(abs(rate - first_rate) > 0.001 for rate in sample_rates[1:]):
        raise ManifestError(
            "VOC contains PCM blocks with different sample rates; "
            "they cannot be represented by one WAV stream"
        )

    wav_stream = io.BytesIO()
    pcm = b"".join(pcm_parts)
    with wave.open(wav_stream, "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(1)
        wav.setframerate(round(first_rate))
        wav.writeframes(pcm)

    wav_bytes = wav_stream.getvalue()
    metadata = {
        "version": f"{version:04x}",
        "sample_rate_hz": round(first_rate, 3),
        "wav_sample_rate_hz": round(first_rate),
        "channels": 1,
        "sample_width_bytes": 1,
        "sample_bytes": len(pcm),
        "pcm_blocks": len(pcm_parts),
        "blocks": blocks,
        "wav_bytes": len(wav_bytes),
        "wav_sha256": hashlib.sha256(wav_bytes).hexdigest(),
    }
    return wav_bytes, metadata


def voc_output_path(member_name: str, output_dir: Path) -> Path:
    relative = PurePosixPath(member_name).with_suffix(".wav")
    return output_dir.joinpath(*relative.parts)


def _png_chunk(chunk_type: bytes, payload: bytes) -> bytes:
    checksum = zlib.crc32(chunk_type)
    checksum = zlib.crc32(payload, checksum) & 0xFFFFFFFF
    return (
        struct.pack(">I", len(payload))
        + chunk_type
        + payload
        + struct.pack(">I", checksum)
    )


def parse_grc_commands(data: bytes, offset: int) -> list[dict[str, int]]:
    commands: list[dict[str, int]] = []
    position = offset
    while position + 12 <= len(data):
        opcode, arg1, arg2, arg3, arg4, arg5 = struct.unpack_from(
            "<6H", data, position
        )
        command = {
            "opcode": opcode,
            "arg1": arg1,
            "arg2": arg2,
            "arg3": arg3,
            "arg4": arg4,
            "arg5": arg5,
            "file_offset": position,
        }
        commands.append(command)
        position += 12
        if opcode == 0xFF:
            return commands
        if opcode > 10:
            raise ManifestError(
                f"Invalid GRC drawing opcode 0x{opcode:04x} at "
                f"file offset 0x{position - 12:x}"
            )
        if len(commands) > 1024:
            raise ManifestError("GRC drawing stream exceeds 1024 commands")
    raise ManifestError("GRC drawing stream is missing its 0xff terminator")


def _draw_filled_rectangle(
    image: bytearray,
    width: int,
    x: int,
    y: int,
    rectangle_width: int,
    rectangle_height: int,
    color: int,
) -> None:
    for row in range(max(0, y), min(y + rectangle_height, len(image) // width)):
        start = row * width + max(0, x)
        end = row * width + min(width, x + rectangle_width)
        if end > start:
            image[start:end] = bytes([color]) * (end - start)


def _draw_rectangle_outline(
    image: bytearray,
    width: int,
    x: int,
    y: int,
    rectangle_width: int,
    rectangle_height: int,
    color: int,
    thickness: int = 1,
) -> None:
    _draw_filled_rectangle(
        image, width, x, y, rectangle_width, thickness, color
    )
    _draw_filled_rectangle(
        image,
        width,
        x,
        y + rectangle_height - thickness,
        rectangle_width,
        thickness,
        color,
    )
    _draw_filled_rectangle(
        image, width, x, y, thickness, rectangle_height, color
    )
    _draw_filled_rectangle(
        image,
        width,
        x + rectangle_width - thickness,
        y,
        thickness,
        rectangle_height,
        color,
    )


def render_indexed_png(image: bytearray, width: int, height: int, scale: int = 1) -> bytes:
    if len(image) != width * height:
        raise ManifestError(
            f"Image buffer has {len(image)} bytes, expected {width * height}"
        )
    if scale < 1 or scale > 8:
        raise ManifestError(f"Panel PNG scale must be between 1 and 8, got {scale}")

    output_width = width * scale
    output_height = height * scale
    rows = bytearray()
    for row in range(height):
        scanline = bytearray([0])
        for value in image[row * width : (row + 1) * width]:
            gray = round((15 - (value & 0x0F)) * 17)
            scanline.extend(bytes([gray]) * scale)
        rows.extend(scanline * scale)

    header = struct.pack(
        ">IIBBBBB", output_width, output_height, 8, 0, 0, 0, 0
    )
    return (
        b"\x89PNG\r\n\x1a\n"
        + _png_chunk(b"IHDR", header)
        + _png_chunk(b"IDAT", zlib.compress(bytes(rows), 9))
        + _png_chunk(b"IEND", b"")
    )


def render_rgb_png(image: list[tuple[int, int, int]], width: int, height: int) -> bytes:
    if len(image) != width * height:
        raise ManifestError(
            f"RGB image has {len(image)} pixels, expected {width * height}"
        )
    rows = bytearray()
    for row in range(height):
        scanline = bytearray([0])
        for red, green, blue in image[row * width : (row + 1) * width]:
            scanline.extend((red, green, blue))
        rows.extend(scanline)
    header = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + _png_chunk(b"IHDR", header)
        + _png_chunk(b"IDAT", zlib.compress(bytes(rows), 9))
        + _png_chunk(b"IEND", b"")
    )


def parse_iff_cmap(data: bytes) -> list[tuple[int, int, int]]:
    if len(data) < 12 or data[:4] != b"FORM":
        raise ManifestError("Palette source is not an IFF FORM file")
    position = 12
    while position + 8 <= len(data):
        chunk_id = data[position : position + 4]
        chunk_size = int.from_bytes(data[position + 4 : position + 8], "big")
        payload = data[position + 8 : position + 8 + chunk_size]
        if position + 8 + chunk_size > len(data):
            raise ManifestError("Palette CMAP chunk is truncated")
        if chunk_id == b"CMAP":
            if chunk_size % 3:
                raise ManifestError("Palette CMAP byte count is not divisible by 3")
            return [
                (payload[index], payload[index + 1], payload[index + 2])
                for index in range(0, chunk_size, 3)
            ]
        position += 8 + chunk_size + (chunk_size & 1)
    raise ManifestError("Palette source does not contain a CMAP chunk")


def decode_gfx_planar_resource(
    data: bytes, offset: int
) -> dict[str, Any]:
    if offset < 0 or offset + 9 > len(data):
        raise ManifestError(f"GFX resource offset 0x{offset:x} is out of range")
    resource_type = data[offset]
    width = int.from_bytes(data[offset + 1 : offset + 3], "little")
    height = int.from_bytes(data[offset + 3 : offset + 5], "little")
    planes = data[offset + 5]
    reserved = data[offset + 6 : offset + 9]
    if resource_type != 1:
        raise ManifestError(
            f"GFX resource 0x{offset:x} has unsupported type {resource_type}"
        )
    if not width or not height or planes != 4:
        raise ManifestError(
            f"GFX resource 0x{offset:x} has unsupported geometry "
            f"{width}x{height}x{planes}"
        )
    stride = (width + 7) // 8
    plane_stride = stride
    pixels_offset = offset + 9
    byte_count = stride * height * planes
    if pixels_offset + byte_count > len(data):
        raise ManifestError(f"GFX resource 0x{offset:x} is truncated")
    pixels: list[int] = []
    payload = data[pixels_offset : pixels_offset + byte_count]
    for y in range(height):
        for x in range(width):
            mask = 1 << (7 - (x & 7))
            byte_offset = x >> 3
            color = 0
            for plane in range(planes):
                value = payload[
                    (y * planes + plane) * plane_stride + byte_offset
                ]
                color |= ((value & mask) != 0) << plane
            pixels.append(color)
    return {
        "offset": offset,
        "offset_hex": f"0x{offset:08x}",
        "type": resource_type,
        "width": width,
        "height": height,
        "planes": planes,
        "reserved_hex": reserved.hex(),
        "plane_layout": "row_interleaved_msb_first",
        "stride": stride,
        "payload_bytes": byte_count,
        "record_bytes": 9 + byte_count,
        "payload_sha256": hashlib.sha256(payload).hexdigest(),
        "pixels": pixels,
    }


def decode_dgf_crest_resource(data: bytes, offset: int) -> dict[str, Any]:
    if offset < 0 or offset + 50 > len(data):
        raise ManifestError(f"DGF crest offset 0x{offset:x} is out of range")
    palette_count = int.from_bytes(data[offset : offset + 2], "big")
    if palette_count != 16:
        raise ManifestError(
            f"DGF crest 0x{offset:x} has unsupported palette count "
            f"{palette_count}"
        )
    palette_offset = offset + 2
    image_offset = palette_offset + palette_count * 3
    resource = decode_gfx_planar_resource(data, image_offset)
    return {
        **{
            key: value
            for key, value in resource.items()
            if key != "offset" and key != "offset_hex"
        },
        "offset": offset,
        "offset_hex": f"0x{offset:08x}",
        "palette": [
            tuple(data[index : index + 3])
            for index in range(
                palette_offset,
                palette_offset + palette_count * 3,
                3,
            )
        ],
        "palette_count": palette_count,
        "image_offset": image_offset,
        "image_offset_hex": f"0x{image_offset:08x}",
        "record_bytes": 2 + palette_count * 3 + resource["record_bytes"],
    }


def _decode_dbc_string(data: bytes, offset: int) -> tuple[int, str] | None:
    if offset >= len(data):
        return None
    length = data[offset]
    if not 2 <= length <= 80 or offset + 1 + length > len(data):
        return None
    raw = bytes(
        value ^ ((index + length + 0xC0) & 0xFF)
        for index, value in enumerate(data[offset + 1 : offset + 1 + length])
    )
    if not all(value >= 0x20 for value in raw):
        return None
    return offset + 1 + length, raw.decode("cp437")


def parse_cal94951_teams(
    dbc_data: bytes, dgf_data: bytes
) -> list[dict[str, Any]]:
    if len(dbc_data) < 48 or dbc_data[:36] != DGF_COPYRIGHT_1994:
        raise ManifestError(
            f"{GFX_SEASON_DBC_FILE} does not have the researched 36-byte header"
        )
    if struct.unpack_from("<H", dbc_data, 38)[0] != 300:
        raise ManifestError(
            f"{GFX_SEASON_DBC_FILE} does not have version marker 300"
        )
    expected_count = struct.unpack_from("<H", dbc_data, 42)[0]
    if not 1 <= expected_count <= 64:
        raise ManifestError(
            f"{GFX_SEASON_DBC_FILE} has invalid team count {expected_count}"
        )

    candidates: list[dict[str, Any]] = []
    for offset in range(48, len(dbc_data) - 12):
        names: list[str] = []
        cursor = offset
        for _ in range(3):
            decoded = _decode_dbc_string(dbc_data, cursor)
            if decoded is None:
                break
            cursor, name = decoded
            names.append(name)
        if len(names) != 3 or cursor + 4 > len(dbc_data):
            continue
        full_name, short_name, file_name = names
        if (
            not 5 <= len(full_name) <= 60
            or not 2 <= len(short_name) <= 20
            or not 5 <= len(file_name) <= 30
        ):
            continue
        dgf_offset = struct.unpack_from("<I", dbc_data, cursor)[0]
        try:
            crest = decode_dgf_crest_resource(dgf_data, dgf_offset)
        except ManifestError:
            continue
        if crest["width"] != 48 or crest["height"] not in (64, 65):
            continue
        candidates.append(
            {
                "team_id": len(candidates),
                "dbc_offset": offset,
                "dbc_offset_hex": f"0x{offset:08x}",
                "full_name": full_name,
                "short_name": short_name,
                "file_name": file_name,
                "dgf_offset": dgf_offset,
                "dgf_offset_hex": f"0x{dgf_offset:08x}",
                "crest": crest,
            }
        )

    if len(candidates) != expected_count:
        raise ManifestError(
            f"{GFX_SEASON_DBC_FILE} exposes {len(candidates)} mapped team "
            f"records, expected {expected_count}"
        )
    if any(
        left["dgf_offset"] >= right["dgf_offset"]
        for left, right in zip(candidates, candidates[1:])
    ):
        raise ManifestError(
            f"{GFX_SEASON_DBC_FILE} team references are not in DGF order"
        )
    return candidates


def parse_cal94951_stadiums(dbc_data: bytes) -> dict[int, dict[str, Any]]:
    if len(dbc_data) < 48 or dbc_data[:36] != DGF_COPYRIGHT_1994:
        raise ManifestError(
            f"{GFX_SEASON_DBC_FILE} does not have the researched 36-byte header"
        )
    expected_count = struct.unpack_from("<H", dbc_data, 42)[0]
    if expected_count != 18:
        raise ManifestError(
            f"{GFX_SEASON_DBC_FILE} has unexpected league team count "
            f"{expected_count}"
        )
    stadiums: dict[int, dict[str, Any]] = {}
    for record_offset in range(48, len(dbc_data) - 40):
        names: list[str] = []
        cursor = record_offset
        for _ in range(3):
            decoded = _decode_dbc_string(dbc_data, cursor)
            if decoded is None:
                break
            cursor, name = decoded
            names.append(name)
        if (
            len(names) != 3
            or "\\" not in names[2]
            or not 3 <= len(names[0]) <= 60
            or not 2 <= len(names[1]) <= 20
        ):
            continue
        fixed_offset = cursor + 4
        stadium_string_offset = fixed_offset + 26
        stadium_decoded = _decode_dbc_string(
            dbc_data, stadium_string_offset
        )
        if stadium_decoded is None:
            continue
        stadium_end, stadium_name = stadium_decoded
        capacity_offset = stadium_end + 4
        if capacity_offset + 4 > len(dbc_data):
            continue
        capacity = struct.unpack_from("<I", dbc_data, capacity_offset)[0]
        founding_year = struct.unpack_from("<H", dbc_data, fixed_offset + 24)[0]
        if not 1850 <= founding_year <= 1950 or not 10_000 <= capacity <= 100_000:
            continue
        stadiums[len(stadiums)] = {
            "team_id": len(stadiums),
            "team_name": names[1],
            "stadium_name": stadium_name,
            "capacity": capacity,
            "record_offset": record_offset,
            "capacity_offset": capacity_offset,
            "founding_year": founding_year,
        }
        if len(stadiums) == expected_count:
            break
    if len(stadiums) != expected_count:
        raise ManifestError(
            f"{GFX_SEASON_DBC_FILE} exposes {len(stadiums)} stadium records, "
            f"expected {expected_count}"
        )
    return stadiums


def _decode_actlig_string(data: bytes, offset: int) -> tuple[str, int]:
    if offset >= len(data):
        raise ManifestError(
            f"ACTLIG encrypted string at 0x{offset:x} is invalid"
        )
    length = data[offset]
    end = offset + 1 + length
    if length > 80 or end > len(data):
        raise ManifestError(
            f"ACTLIG encrypted string at 0x{offset:x} is invalid"
        )
    raw = bytes(
        value ^ ((index + length + 0xC0) & 0xFF)
        for index, value in enumerate(data[offset + 1 : end])
    )
    if any(value < 0x20 for value in raw):
        raise ManifestError(
            f"ACTLIG encrypted string at 0x{offset:x} is invalid"
        )
    return raw.decode("cp437"), end


def _encode_actlig_string(value: str) -> bytes:
    raw = value.encode("cp437")
    if len(raw) > 80:
        raise ManifestError(
            f"ACTLIG string {value!r} exceeds the 80-byte limit"
        )
    encrypted = bytes(
        byte ^ ((index + len(raw) + 0xC0) & 0xFF)
        for index, byte in enumerate(raw)
    )
    return bytes([len(raw)]) + encrypted


def _parse_actlig_team_fixed(data: bytes, offset: int) -> dict[str, Any]:
    end = offset + ACTLIG_TEAM_FIXED_BYTES
    if end > len(data):
        raise ManifestError(
            f"ACTLIG team fixed block at 0x{offset:x} is truncated"
        )

    def word(relative_offset: int) -> int:
        return struct.unpack_from("<H", data, offset + relative_offset)[0]

    def double(relative_offset: int) -> float:
        return struct.unpack_from("<d", data, offset + relative_offset)[0]

    return {
        "offset": offset,
        "offset_hex": f"0x{offset:08x}",
        "lineup_words": list(
            struct.unpack_from("<88H", data, offset)
        ),
        "lineup_capacity_words": list(
            struct.unpack_from("<11H", data, offset + 176)
        ),
        "word_fields": {
            "team_0x180": word(198),
            "team_0x182": word(200),
            "team_0xf0": word(202),
            "team_0xf2": word(204),
            "team_0xf4": word(206),
            "team_0xf6": word(208),
            "team_0x12": word(266),
            "team_0x160": word(268),
            "team_0x162": word(270),
            "team_0x164": word(320),
            "team_0x166": word(322),
            "team_0x168": word(324),
        },
        "double_fields": {
            "team_0xf8": double(210),
            "team_0x100": double(218),
            "team_0x108": double(226),
            "team_0x110": double(234),
            "team_0x118": double(242),
            "team_0x120": double(250),
            "team_0x128": double(258),
            "team_0x130": double(272),
            "team_0x138": double(280),
            "team_0x140": double(288),
            "team_0x148": double(296),
            "team_0x150": double(304),
            "team_0x158": double(312),
        },
        "raw_hex": data[offset:end].hex(),
    }


def _parse_actlig_player_fixed(data: bytes, offset: int) -> dict[str, Any]:
    end = offset + ACTLIG_PLAYER_FIXED_BYTES
    if end > len(data):
        raise ManifestError(
            f"ACTLIG player fixed block at 0x{offset:x} is truncated"
        )
    return {
        "offset": offset,
        "offset_hex": f"0x{offset:08x}",
        "byte_fields": list(data[offset : offset + 11]),
        "player_0x1f": struct.unpack_from("<I", data, offset + 11)[0],
        "player_0x17": struct.unpack_from("<d", data, offset + 15)[0],
        "player_attributes": list(data[offset + 23 : offset + 32]),
        "raw_hex": data[offset:end].hex(),
    }


def parse_pc_actlig(data: bytes) -> dict[str, Any]:
    if len(data) < 0x536 or not data.startswith(ACTLIG_HEADER):
        raise ManifestError(
            "ACTLIG data does not start with the researched PC Calcio header"
        )

    offset = len(ACTLIG_HEADER)
    header_padding = data[offset]
    offset += 1
    controls = list(data[offset : offset + 4])
    offset += 4
    global_dwords = list(
        struct.unpack_from("<315I", data, offset)
    )
    offset += 315 * 4
    schedule_records = []
    for record_id, packed in enumerate(global_dwords):
        team_a, team_b, score_a, score_b = packed.to_bytes(
            4, "little"
        )
        schedule_records.append(
            {
                "record_id": record_id,
                "round": record_id // 9 + 1,
                "fixture": record_id % 9 + 1,
                "team_a_id": team_a,
                "team_b_id": team_b,
                "score_a": None if score_a == 0xFF else score_a,
                "score_b": None if score_b == 0xFF else score_b,
                "played": score_a != 0xFF and score_b != 0xFF,
                "packed_hex": f"0x{packed:08x}",
            }
        )

    profiles: list[dict[str, Any]] = []
    for profile_id in range(ACTLIG_PROFILE_COUNT):
        if offset + ACTLIG_PROFILE_FIXED_BYTES > len(data):
            raise ManifestError(
                f"ACTLIG profile {profile_id} is truncated at 0x{offset:x}"
            )
        fixed_offset = offset
        fixed = data[offset : offset + ACTLIG_PROFILE_FIXED_BYTES]
        offset += ACTLIG_PROFILE_FIXED_BYTES
        profile: dict[str, Any] = {
            "profile_id": profile_id,
            "offset": fixed_offset,
            "offset_hex": f"0x{fixed_offset:08x}",
            "team_selector": struct.unpack_from("<H", fixed, 0x30)[0],
            "raw_hex": fixed.hex(),
        }
        profiles.append(profile)

    teams: list[dict[str, Any]] = []
    for team_id in range(ACTLIG_TEAM_COUNT):
        if offset + 2 > len(data):
            raise ManifestError(
                f"ACTLIG team {team_id} marker is truncated at 0x{offset:x}"
            )
        team_offset = offset
        marker = struct.unpack_from("<H", data, offset)[0]
        offset += 2
        if marker != 1:
            raise ManifestError(
                f"ACTLIG team {team_id} has marker {marker}, expected 1"
            )
        short_name, offset = _decode_actlig_string(data, offset)
        if team_id == 18:
            stadium_name = ""
            coach_name = ""
            team_selector = struct.unpack_from("<H", data, offset)[0]
            special_bytes = data[offset : offset + 6]
            offset += 6
        else:
            stadium_name, offset = _decode_actlig_string(data, offset)
            coach_name, offset = _decode_actlig_string(data, offset)
            team_selector = struct.unpack_from("<H", data, offset)[0]
            special_bytes = b""
            offset += 2
        abbreviation, offset = _decode_actlig_string(data, offset)
        fixed = _parse_actlig_team_fixed(data, offset)
        offset += ACTLIG_TEAM_FIXED_BYTES
        players: list[dict[str, Any]] = []
        while offset + 2 <= len(data):
            player_marker = struct.unpack_from("<H", data, offset)[0]
            if player_marker != 2:
                break
            player_offset = offset
            offset += 2
            surname, offset = _decode_actlig_string(data, offset)
            full_name, offset = _decode_actlig_string(data, offset)
            player: dict[str, Any] = {
                "player_id": len(players),
                "offset": player_offset,
                "offset_hex": f"0x{player_offset:08x}",
                "surname": surname,
                "full_name": full_name,
            }
            if team_id == 18:
                player["club_name"], offset = _decode_actlig_string(
                    data, offset
                )
            player["fixed"] = _parse_actlig_player_fixed(data, offset)
            offset += ACTLIG_PLAYER_FIXED_BYTES
            players.append(player)
        teams.append(
            {
                "team_id": team_id,
                "offset": team_offset,
                "offset_hex": f"0x{team_offset:08x}",
                "short_name": short_name,
                "stadium_name": stadium_name,
                "coach_name": coach_name,
                "selector": team_selector,
                "special_bytes_hex": special_bytes.hex(),
                "abbreviation": abbreviation,
                "fixed": fixed,
                "players": players,
            }
        )

    list_terminator = struct.unpack_from("<H", data, offset)[0]
    offset += 2
    if list_terminator != 0:
        raise ManifestError(
            f"ACTLIG post-team terminator is {list_terminator}, expected 0"
        )
    auxiliary_count = struct.unpack_from("<H", data, offset)[0]
    offset += 2
    auxiliary_records: list[dict[str, Any]] = []
    for record_id in range(auxiliary_count):
        name, offset = _decode_actlig_string(data, offset)
        fixed = data[offset : offset + 12]
        if len(fixed) != 12:
            raise ManifestError("ACTLIG auxiliary record is truncated")
        auxiliary_records.append(
            {
                "record_id": record_id,
                "name": name,
                "byte_fields": list(fixed[:4]),
                "double_field": struct.unpack_from("<d", fixed, 4)[0],
                "raw_hex": fixed.hex(),
            }
        )
        offset += 12

    managers: list[dict[str, Any]] = []
    for manager_id in range(ACTLIG_MANAGER_COUNT):
        name, offset = _decode_actlig_string(data, offset)
        fixed = data[offset : offset + 24]
        if len(fixed) != 24:
            raise ManifestError("ACTLIG manager record is truncated")
        managers.append(
            {
                "manager_id": manager_id,
                "name": name,
                "team_word_1": struct.unpack_from("<H", fixed, 0)[0],
                "team_word_2": struct.unpack_from("<H", fixed, 2)[0],
                "fixed_words": list(struct.unpack_from("<10H", fixed, 4)),
                "raw_hex": fixed.hex(),
            }
        )
        offset += 24

    if offset != len(data):
        raise ManifestError(
            f"ACTLIG parser left {len(data) - offset} trailing bytes at "
            f"0x{offset:x}"
        )
    return {
        "format": "pc_calcio_actlig",
        "bytes": len(data),
        "header": ACTLIG_HEADER[:-1].decode("ascii"),
        "header_padding": header_padding,
        "controls": controls,
        "global_dwords": global_dwords,
        "schedule_records": schedule_records,
        "profiles": profiles,
        "teams": teams,
        "auxiliary_records": auxiliary_records,
        "managers": managers,
    }


def parse_pc_liga(data: bytes) -> dict[str, Any]:
    if len(data) <= LIGA_SLOT_PREFIX_BYTES:
        raise ManifestError("LIGA slot is shorter than its 21-byte prefix")
    return {
        "format": "pc_calcio_liga_slot",
        "bytes": len(data),
        "prefix_hex": data[:LIGA_SLOT_PREFIX_BYTES].hex(),
        "prefix_words": list(
            struct.unpack_from("<10H", data, 0)
        ),
        "prefix_marker": data[LIGA_SLOT_PREFIX_BYTES - 1],
        "state": parse_pc_actlig(data[LIGA_SLOT_PREFIX_BYTES:]),
    }


def parse_pc_comfile(data: bytes) -> dict[str, Any]:
    if (
        len(data) < 150
        or not data.startswith(ACTLIG_HEADER)
        or data[69:80] != b"PC Calcio \x00"
    ):
        raise ManifestError(
            "COMFILE does not start with the researched manager handoff envelope"
        )
    payload = data[149:]
    return {
        "format": "pc_calcio_comfile_handoff",
        "bytes": len(data),
        "global_header_hex": data[:69].hex(),
        "module_handoff_hex": data[69:149].hex(),
        "payload_hex": payload.hex(),
        "payload_bytes": len(payload),
    }


def serialize_pc_comfile(state: dict[str, Any]) -> bytes:
    global_header = bytes.fromhex(state["global_header_hex"])
    module_handoff = bytes.fromhex(state["module_handoff_hex"])
    payload = bytes.fromhex(state["payload_hex"])
    if len(global_header) != 69 or len(module_handoff) != 80:
        raise ManifestError("COMFILE handoff blocks have the wrong size")
    serialized = global_header + module_handoff + payload
    expected_bytes = state.get("bytes")
    if isinstance(expected_bytes, int) and len(serialized) != expected_bytes:
        raise ManifestError(
            f"COMFILE serialization produced {len(serialized)} bytes, "
            f"expected {expected_bytes}"
        )
    return serialized


def parse_pc_tactic_file(data: bytes) -> dict[str, Any]:
    if len(data) != PC_TACTIC_FILE_BYTES:
        raise ManifestError(
            f"PC Calcio tactic file must contain {PC_TACTIC_FILE_BYTES} bytes"
        )
    prefix_bytes = PC_TACTIC_NAME_BYTES + PC_TACTIC_METADATA_BYTES
    decoded_prefix = bytes(value ^ 0x6A for value in data[:prefix_bytes])
    return {
        "format": "pc_calcio_custom_tactic",
        "bytes": len(data),
        "name_raw_hex": decoded_prefix[:PC_TACTIC_NAME_BYTES].hex(),
        "metadata_raw_hex": decoded_prefix[
            PC_TACTIC_NAME_BYTES:prefix_bytes
        ].hex(),
        "timestamp_raw_hex": data[
            prefix_bytes:prefix_bytes + PC_TACTIC_TIMESTAMP_BYTES
        ].hex(),
        "lineup_words": list(
            struct.unpack_from(
                "<88H", data, prefix_bytes + PC_TACTIC_TIMESTAMP_BYTES
            )
        ),
    }


def serialize_pc_tactic_file(state: dict[str, Any]) -> bytes:
    name_raw = bytes.fromhex(state.get("name_raw_hex", ""))
    metadata_raw = bytes.fromhex(state.get("metadata_raw_hex", ""))
    timestamp_raw = bytes.fromhex(state.get("timestamp_raw_hex", ""))
    lineup_words = state.get("lineup_words")
    if len(name_raw) != PC_TACTIC_NAME_BYTES:
        raise ManifestError("PC Calcio tactic name block has the wrong size")
    if len(metadata_raw) != PC_TACTIC_METADATA_BYTES:
        raise ManifestError("PC Calcio tactic metadata block has the wrong size")
    if len(timestamp_raw) != PC_TACTIC_TIMESTAMP_BYTES:
        raise ManifestError("PC Calcio tactic timestamp block has the wrong size")
    if not isinstance(lineup_words, list) or len(lineup_words) != 88:
        raise ManifestError("PC Calcio tactic matrix must contain 88 words")
    if any(isinstance(value, bool) or not isinstance(value, int) for value in lineup_words):
        raise ManifestError("PC Calcio tactic matrix values must be integers")
    if any(not 0 <= value <= 15 for value in lineup_words):
        raise ManifestError("PC Calcio tactic matrix values must be in 0..15")
    encoded_prefix = bytes(value ^ 0x6A for value in name_raw + metadata_raw)
    serialized = (
        encoded_prefix
        + timestamp_raw
        + struct.pack("<88H", *lineup_words)
    )
    if len(serialized) != PC_TACTIC_FILE_BYTES:
        raise ManifestError("PC Calcio tactic serialization has the wrong size")
    return serialized


def serialize_pc_actlig(state: dict[str, Any]) -> bytes:
    if len(state.get("profiles", [])) != ACTLIG_PROFILE_COUNT:
        raise ManifestError(
            f"ACTLIG state must contain {ACTLIG_PROFILE_COUNT} profiles"
        )
    if len(state.get("teams", [])) != ACTLIG_TEAM_COUNT:
        raise ManifestError(
            f"ACTLIG state must contain {ACTLIG_TEAM_COUNT} teams"
        )
    if len(state.get("managers", [])) != ACTLIG_MANAGER_COUNT:
        raise ManifestError(
            f"ACTLIG state must contain {ACTLIG_MANAGER_COUNT} managers"
        )
    output = bytearray(ACTLIG_HEADER)
    output.append(state["header_padding"] & 0xFF)
    output.extend(bytes(state["controls"]))
    schedule = state["schedule_records"]
    if len(schedule) != 315:
        raise ManifestError("ACTLIG schedule must contain 315 records")
    for record in schedule:
        score_a = 0xFF if record["score_a"] is None else record["score_a"]
        score_b = 0xFF if record["score_b"] is None else record["score_b"]
        output.extend(
            bytes(
                (
                    record["team_a_id"],
                    record["team_b_id"],
                    score_a,
                    score_b,
                )
            )
        )
    for profile in state["profiles"]:
        raw = bytes.fromhex(profile["raw_hex"])
        if len(raw) != ACTLIG_PROFILE_FIXED_BYTES:
            raise ManifestError("ACTLIG profile raw block has the wrong size")
        output.extend(raw)
    for team_id, team in enumerate(state["teams"]):
        output.extend(struct.pack("<H", 1))
        output.extend(_encode_actlig_string(team["short_name"]))
        if team_id == 18:
            special = bytes.fromhex(team["special_bytes_hex"])
            if len(special) != 6:
                raise ManifestError(
                    "ACTLIG world team special block has the wrong size"
                )
            output.extend(special)
        else:
            output.extend(_encode_actlig_string(team["stadium_name"]))
            output.extend(_encode_actlig_string(team["coach_name"]))
            output.extend(struct.pack("<H", team["selector"]))
        output.extend(_encode_actlig_string(team["abbreviation"]))
        fixed = bytes.fromhex(team["fixed"]["raw_hex"])
        if len(fixed) != ACTLIG_TEAM_FIXED_BYTES:
            raise ManifestError("ACTLIG team raw block has the wrong size")
        output.extend(fixed)
        for player in team["players"]:
            output.extend(struct.pack("<H", 2))
            output.extend(_encode_actlig_string(player["surname"]))
            output.extend(_encode_actlig_string(player["full_name"]))
            if team_id == 18:
                output.extend(_encode_actlig_string(player["club_name"]))
            fixed = bytes.fromhex(player["fixed"]["raw_hex"])
            if len(fixed) != ACTLIG_PLAYER_FIXED_BYTES:
                raise ManifestError(
                    "ACTLIG player raw block has the wrong size"
                )
            output.extend(fixed)
    output.extend(struct.pack("<H", 0))
    output.extend(struct.pack("<H", len(state["auxiliary_records"])))
    for record in state["auxiliary_records"]:
        output.extend(_encode_actlig_string(record["name"]))
        raw = bytes.fromhex(record["raw_hex"])
        if len(raw) != 12:
            raise ManifestError(
                "ACTLIG auxiliary raw block has the wrong size"
            )
        output.extend(raw)
    for manager in state["managers"]:
        output.extend(_encode_actlig_string(manager["name"]))
        raw = bytes.fromhex(manager["raw_hex"])
        if len(raw) != 24:
            raise ManifestError("ACTLIG manager raw block has the wrong size")
        output.extend(raw)
    serialized = bytes(output)
    expected_bytes = state.get("bytes")
    if isinstance(expected_bytes, int) and len(serialized) != expected_bytes:
        raise ManifestError(
            f"ACTLIG serialization produced {len(serialized)} bytes, "
            f"expected {expected_bytes}"
        )
    return serialized


def serialize_pc_liga(state: dict[str, Any]) -> bytes:
    prefix = bytes.fromhex(state["prefix_hex"])
    if len(prefix) != LIGA_SLOT_PREFIX_BYTES:
        raise ManifestError("LIGA slot prefix must be 21 bytes")
    return prefix + serialize_pc_actlig(state["state"])


def _pc_random(seed: int) -> tuple[int, int]:
    seed = (seed * 0x015A4E35 + 1) & 0xFFFFFFFF
    return (seed >> 16) & 0x7FFF, seed


def _pc_bounded_random(seed: int, bound: int) -> tuple[int, int]:
    if bound <= 0:
        raise ManifestError("PC Calcio random bound must be positive")
    value, seed = _pc_random(seed)
    return (value * bound) // 0x8000, seed


def _actlig_team_rating(team: dict[str, Any]) -> int:
    rating = 0
    for player in team["players"]:
        fixed = player["fixed"]
        position = fixed["byte_fields"][4]
        unavailable = fixed["byte_fields"][5]
        if position < 12 and unavailable == 0:
            rating += sum(fixed["player_attributes"][:4]) // 4
    return rating


def _actlig_player_at_position(
    team: dict[str, Any], seed: int
) -> tuple[dict[str, Any], int, int]:
    eligible: dict[int, list[dict[str, Any]]] = {}
    for player in team["players"]:
        fixed = player["fixed"]
        position = fixed["byte_fields"][4]
        unavailable = fixed["byte_fields"][5]
        if 5 <= position <= 11 and unavailable == 0:
            eligible.setdefault(position, []).append(player)
    if not eligible:
        raise ManifestError(
            f"Team {team['short_name']!r} has no result-simulation scorer"
        )
    for _ in range(1000):
        position, seed = _pc_bounded_random(seed, 7)
        position += 5
        choices = eligible.get(position)
        if choices:
            return choices[0], position, seed
    raise ManifestError(
        f"Team {team['short_name']!r} scorer selection did not converge"
    )


def _actlig_player_in_lineup(
    team: dict[str, Any],
    seed: int,
    excluded_players: set[int] | None = None,
) -> tuple[dict[str, Any], int, int]:
    eligible: dict[int, list[dict[str, Any]]] = {}
    for player in team["players"]:
        fixed = player["fixed"]
        position = fixed["byte_fields"][4]
        unavailable = fixed["byte_fields"][5]
        if (
            1 <= position <= 11
            and unavailable == 0
            and (
                excluded_players is None
                or int(player["player_id"]) not in excluded_players
            )
        ):
            eligible.setdefault(position, []).append(player)
    if not eligible:
        raise ManifestError(
            f"Team {team['short_name']!r} has no available lineup player"
        )
    for _ in range(1000):
        position, seed = _pc_bounded_random(seed, 11)
        position += 1
        choices = eligible.get(position)
        if choices:
            return choices[0], position, seed
    raise ManifestError(
        f"Team {team['short_name']!r} lineup selection did not converge"
    )


def _pc_player_role(player: dict[str, Any]) -> int:
    return int(player["fixed"]["byte_fields"][0])


def _pc_player_foreign(player: dict[str, Any]) -> bool:
    return bool(int(player["fixed"]["byte_fields"][1]) & 0x0F)


def _pc_player_available(player: dict[str, Any]) -> bool:
    return int(player["fixed"]["byte_fields"][5]) == 0


def _pc_player_rating(player: dict[str, Any], role: int | None = None) -> int:
    return sum(player["fixed"]["player_attributes"][:4])


def _sync_actlig_player_raw(player: dict[str, Any]) -> None:
    fixed = player["fixed"]
    raw = bytearray.fromhex(fixed["raw_hex"])
    raw[:11] = bytes(fixed["byte_fields"])
    fixed["raw_hex"] = raw.hex()


def normalize_pc_lineup(
    state: dict[str, Any], team_id: int
) -> dict[str, Any]:
    updated = copy.deepcopy(state)
    teams = updated.get("teams")
    if not isinstance(teams, list) or not 0 <= team_id < len(teams):
        raise ManifestError(f"Invalid ACTLIG team {team_id}")
    team = teams[team_id]
    players = team["players"]
    for player in players:
        fields = player["fixed"]["byte_fields"]
        base_position = int(fields[3])
        owner = int(fields[2])
        fields[4] = (
            base_position
            if owner == team_id and base_position <= 11 and _pc_player_available(player)
            else 99
        )

    for lineup_position in range(1, 12):
        occupant = next(
            (
                player
                for player in players
                if int(player["fixed"]["byte_fields"][4]) == lineup_position
            ),
            None,
        )
        if occupant is not None:
            continue
        if lineup_position == 1:
            desired_role = 0
        else:
            role_word = team["fixed"]["lineup_words"][
                (lineup_position - 2) * 8 + 4
            ]
            desired_role = 1 if role_word < 4 else 2 if role_word < 8 else 3
        candidates = [
            player
            for player in players
            if _pc_player_role(player) == desired_role
            and _pc_player_available(player)
            and int(player["fixed"]["byte_fields"][4]) == 99
        ]
        candidates.sort(key=_pc_player_rating, reverse=True)
        if not candidates:
            candidates = [
                player
                for player in players
                if _pc_player_available(player)
                and _pc_player_role(player) <= 3
                and int(player["fixed"]["byte_fields"][4]) == 99
            ]
            candidates.sort(key=_pc_player_rating, reverse=True)
        if not candidates:
            raise ManifestError(
                f"Team {team['short_name']!r} cannot fill lineup position "
                f"{lineup_position}"
            )
        foreign_count = sum(
            _pc_player_foreign(player)
            for player in players
            if 1 <= int(player["fixed"]["byte_fields"][4]) <= 11
        )
        selected = next(
            (
                player
                for player in candidates
                if not _pc_player_foreign(player) or foreign_count < 3
            ),
            None,
        )
        if selected is None:
            raise ManifestError(
                f"Team {team['short_name']!r} cannot fill lineup position "
                f"{lineup_position} within the foreign-player limit"
            )
        selected["fixed"]["byte_fields"][4] = lineup_position

    bench_roles = {12: 1, 13: 1, 14: 2, 15: 3, 16: 3}
    for bench_position, desired_role in bench_roles.items():
        candidates = [
            player
            for player in players
            if _pc_player_role(player) == desired_role
            and _pc_player_available(player)
            and int(player["fixed"]["byte_fields"][4]) == 99
        ]
        candidates.sort(key=_pc_player_rating, reverse=True)
        if candidates:
            candidates[0]["fixed"]["byte_fields"][4] = bench_position
    next_position = 17
    for player in players:
        fields = player["fixed"]["byte_fields"]
        if fields[4] == 99:
            fields[4] = next_position
            next_position += 1
    for player in players:
        _sync_actlig_player_raw(player)
    return updated


def purchase_pc_player_offer(
    state: dict[str, Any],
    seller_team_id: int,
    player_id: int,
    buyer_team_id: int,
    offer: float,
    asking_price: float,
    purchases_this_round: int = 0,
) -> dict[str, Any]:
    if purchases_this_round:
        raise ManifestError(
            "PC Calcio permits only one purchase per team per round"
        )
    teams = state.get("teams")
    if not isinstance(teams, list) or not 0 <= buyer_team_id < 18:
        raise ManifestError("PC Calcio purchase references an invalid buyer")
    if len(teams[buyer_team_id]["players"]) > 36:
        raise ManifestError(
            "Buyer already has 37 players; no purchase offer is allowed"
        )
    if offer < asking_price:
        raise ManifestError("PC Calcio purchase offer is below the asking price")
    if offer > float(
        teams[buyer_team_id]["fixed"]["double_fields"]["team_0x100"]
    ):
        raise ManifestError("PC Calcio purchase offer exceeds available cash")
    return transfer_pc_player(
        state, seller_team_id, player_id, buyer_team_id, offer
    )


def generate_pc_ai_sale_offers(
    state: dict[str, Any], seed: int, offer_limit: int = 20
) -> dict[str, Any]:
    if not 0 <= offer_limit <= 20:
        raise ManifestError("PC Calcio AI sale-offer limit must be 0..20")
    teams = state.get("teams")
    managers = state.get("managers")
    if not isinstance(teams, list) or not isinstance(managers, list):
        raise ManifestError("ACTLIG state is missing teams or managers")
    managed_team_ids = {
        int(manager["team_word_1"])
        for manager in managers
        if manager.get("name") and int(manager["team_word_1"]) < 18
    }
    offers = []
    current_seed = int(seed) & 0xFFFFFFFF
    for team in teams[:18]:
        team_id = int(team["team_id"])
        if team_id in managed_team_ids or len(offers) >= offer_limit:
            continue
        sale_roll, current_seed = _pc_bounded_random(current_seed, 3)
        if sale_roll != 0 or not team["players"]:
            continue
        player_id, current_seed = _pc_bounded_random(
            current_seed, len(team["players"])
        )
        player = team["players"][player_id]
        offers.append(
            {
                "seller_team_id": team_id,
                "player_id": player_id,
                "asking_price": float(player["fixed"]["player_0x17"]),
                "player_name": player["full_name"],
                "offer_round": int(state["controls"][1]) + 1,
            }
        )
    return {"offers": offers, "final_seed": current_seed}


def resolve_pc_sale_offer(
    state: dict[str, Any],
    seller_team_id: int,
    player_id: int,
    buyer_team_id: int,
    offer: float,
    accepted: bool,
) -> dict[str, Any]:
    if not accepted:
        return copy.deepcopy(state)
    return transfer_pc_player(
        state, seller_team_id, player_id, buyer_team_id, offer
    )


def append_pc_news_event(
    records: Sequence[dict[str, Any]],
    current_round_index: int,
    event_type: int,
    team_id: int,
    related_team_id: int,
    text: str,
    amount: float = 0.0,
) -> list[dict[str, Any]]:
    if event_type not in PC_NEWS_EVENT_NAMES:
        raise ManifestError(f"Unknown PC Calcio news event {event_type}")
    updated = copy.deepcopy(list(records))
    if len(updated) > PC_NEWS_CAPACITY - 1:
        return updated
    updated.append(
        {
            "round": current_round_index + 1,
            "event_type": event_type,
            "event_name": PC_NEWS_EVENT_NAMES[event_type],
            "team_id": int(team_id),
            "related_team_id": int(related_team_id),
            "text": str(text),
            "amount": float(amount),
        }
    )
    return updated


def filter_pc_news_events(
    records: Sequence[dict[str, Any]], view: str
) -> list[dict[str, Any]]:
    event_types = {
        "market": set(range(0, 6)),
        "training": {8, 9, 10},
        "match": {6, 7},
    }
    if view not in event_types:
        raise ManifestError(
            "PC Calcio news view must be market, training, or match"
        )
    return [
        copy.deepcopy(record)
        for record in records
        if int(record["event_type"]) in event_types[view]
    ]


def prune_pc_news_events(
    records: Sequence[dict[str, Any]], current_round_index: int
) -> list[dict[str, Any]]:
    return [
        copy.deepcopy(record)
        for record in records
        if int(record["round"]) == 0
        or int(record["round"]) + 1 >= current_round_index
    ]


def apply_pc_custom_tactic(
    state: dict[str, Any], team_id: int, lineup_words: Sequence[int]
) -> dict[str, Any]:
    updated = copy.deepcopy(state)
    teams = updated.get("teams")
    if not isinstance(teams, list) or not 0 <= team_id < len(teams):
        raise ManifestError(f"Invalid ACTLIG team {team_id}")
    if len(lineup_words) != 88:
        raise ManifestError("PC Calcio tactic matrix must contain 88 words")
    matrix = list(lineup_words)
    if any(isinstance(value, bool) or not isinstance(value, int) for value in matrix):
        raise ManifestError("PC Calcio tactic matrix values must be integers")
    if any(not 0 <= value <= 15 for value in matrix):
        raise ManifestError("PC Calcio tactic matrix values must be in 0..15")
    team = teams[team_id]
    team["fixed"]["lineup_words"] = matrix
    _sync_actlig_team_raw(team)
    return updated


def apply_pc_tactic(
    state: dict[str, Any], team_id: int, tactic: str
) -> dict[str, Any]:
    try:
        lineup_words = PC_TACTIC_PRESETS[tactic]
    except KeyError as exc:
        raise ManifestError(
            f"Unknown PC Calcio tactic {tactic!r}; expected "
            f"{', '.join(PC_TACTIC_PRESETS)}"
        ) from exc
    return apply_pc_custom_tactic(state, team_id, lineup_words)


def apply_pc_tactic_file(
    state: dict[str, Any], team_id: int, tactic_file: dict[str, Any]
) -> dict[str, Any]:
    return apply_pc_custom_tactic(
        state, team_id, tactic_file.get("lineup_words", [])
    )


def swap_pc_lineup_players(
    state: dict[str, Any], team_id: int, player_a_id: int, player_b_id: int
) -> dict[str, Any]:
    updated = copy.deepcopy(state)
    teams = updated.get("teams")
    if not isinstance(teams, list) or not 0 <= team_id < len(teams):
        raise ManifestError(f"Invalid ACTLIG team {team_id}")
    players = teams[team_id]["players"]
    if not 0 <= player_a_id < len(players) or not 0 <= player_b_id < len(players):
        raise ManifestError("Lineup swap references an invalid player")
    player_a = players[player_a_id]
    player_b = players[player_b_id]
    if not _pc_player_available(player_a) or not _pc_player_available(player_b):
        raise ManifestError("Unavailable players cannot be selected for formation")
    position_a = int(player_a["fixed"]["byte_fields"][4])
    position_b = int(player_b["fixed"]["byte_fields"][4])
    if position_a == position_b:
        return updated
    player_a["fixed"]["byte_fields"][4] = position_b
    player_b["fixed"]["byte_fields"][4] = position_a
    starters = [
        player
        for player in players
        if 1 <= int(player["fixed"]["byte_fields"][4]) <= 11
    ]
    positions = [int(player["fixed"]["byte_fields"][4]) for player in starters]
    if len(starters) != 11 or sorted(positions) != list(range(1, 12)):
        raise ManifestError("Formation must contain exactly one player per position")
    if not any(_pc_player_role(player) == 0 for player in starters if int(player["fixed"]["byte_fields"][4]) == 1):
        raise ManifestError("Formation position 1 must contain a goalkeeper")
    if sum(_pc_player_foreign(player) for player in starters) > 3:
        raise ManifestError("Formation cannot contain more than three foreign players")
    _sync_actlig_player_raw(player_a)
    _sync_actlig_player_raw(player_b)
    return updated


def adjust_pc_ticket_prices(
    state: dict[str, Any], team_id: int, ticket_price: float, season_price: float
) -> dict[str, Any]:
    updated = copy.deepcopy(state)
    teams = updated.get("teams")
    if not isinstance(teams, list) or not 0 <= team_id < len(teams):
        raise ManifestError(f"Invalid ACTLIG team {team_id}")
    if not 15_000 <= ticket_price <= 45_000 or ticket_price % 5_000 != 0:
        raise ManifestError(
            "PC Calcio ticket price must be 15000..45000 in 5000 steps"
        )
    if (
        not 1_000_000 <= season_price <= 4_000_000
        or season_price % 500_000 != 0
    ):
        raise ManifestError(
            "PC Calcio season price must be 1000000..4000000 in 500000 steps"
        )
    fixed = teams[team_id]["fixed"]
    fixed["double_fields"]["team_0x140"] = float(ticket_price)
    fixed["double_fields"]["team_0x128"] = float(season_price)
    _sync_actlig_team_raw(teams[team_id])
    return updated


def apply_pc_credit_decision(
    state: dict[str, Any],
    team_id: int,
    borrowed: float = 0.0,
    repaid: float = 0.0,
    repayment_weeks: int | None = None,
) -> dict[str, Any]:
    updated = copy.deepcopy(state)
    teams = updated.get("teams")
    if not isinstance(teams, list) or not 0 <= team_id < len(teams):
        raise ManifestError(f"Invalid ACTLIG team {team_id}")
    if borrowed < 0 or repaid < 0:
        raise ManifestError("PC Calcio credit amounts cannot be negative")
    if borrowed and borrowed % 100_000_000 != 0:
        raise ManifestError("PC Calcio borrowing must use 100000000 steps")
    if repaid and repaid % 100_000_000 != 0:
        raise ManifestError("PC Calcio repayment must use 100000000 steps")
    team = teams[team_id]
    fixed = team["fixed"]
    doubles = fixed["double_fields"]
    words = fixed["word_fields"]
    existing_credit = float(doubles["team_0x110"])
    borrow_limit = float(doubles["team_0xf8"]) / 2 - existing_credit
    if borrowed > max(0.0, borrow_limit):
        raise ManifestError("PC Calcio credit request exceeds the borrowing limit")
    if repaid > existing_credit + borrowed:
        raise ManifestError("PC Calcio repayment exceeds outstanding credit")
    if repayment_weeks is not None:
        maximum_weeks = 34 - int(updated["controls"][1])
        if not 1 <= repayment_weeks <= maximum_weeks:
            raise ManifestError(
                f"PC Calcio repayment term must be in 1..{maximum_weeks}"
            )
        words["team_0x162"] = int(repayment_weeks)
    doubles["team_0x110"] += borrowed
    doubles["team_0x100"] += borrowed
    doubles["team_0x110"] -= repaid
    doubles["team_0x100"] -= repaid
    _sync_actlig_team_raw(team)
    return updated


def adjust_pc_training_focus(
    state: dict[str, Any], team_id: int, area: str, direction: int
) -> dict[str, Any]:
    updated = copy.deepcopy(state)
    teams = updated.get("teams")
    if not isinstance(teams, list) or not 0 <= team_id < len(teams):
        raise ManifestError(f"Invalid ACTLIG team {team_id}")
    area_fields = {
        "defense": "team_0xf0",
        "midfield": "team_0xf2",
        "attack": "team_0xf4",
    }
    if area not in area_fields:
        raise ManifestError(
            "Training area must be defense, midfield, or attack"
        )
    if direction not in (-1, 1):
        raise ManifestError("Training direction must be -1 or 1")
    team = teams[team_id]
    words = team["fixed"]["word_fields"]
    field = area_fields[area]
    next_value = int(words[field]) + direction
    if not 12 <= next_value <= 43:
        raise ManifestError("PC Calcio training focus must stay in 12..43")
    if direction == 1 and sum(
        int(words[name]) for name in area_fields.values()
    ) >= 240:
        raise ManifestError("PC Calcio training focus total is capped at 240")
    if direction == -1 and sum(
        int(words[name]) for name in area_fields.values()
    ) <= 9:
        raise ManifestError("PC Calcio training focus total cannot go below 10")
    words[field] = next_value
    _sync_actlig_team_raw(team)
    return updated


def transfer_pc_player(
    state: dict[str, Any],
    seller_team_id: int,
    player_id: int,
    buyer_team_id: int,
    price: float,
) -> dict[str, Any]:
    updated = copy.deepcopy(state)
    teams = updated.get("teams")
    if (
        not isinstance(teams, list)
        or not 0 <= seller_team_id < len(teams)
        or not 0 <= buyer_team_id < len(teams)
    ):
        raise ManifestError("Transfer references an invalid team")
    if seller_team_id == buyer_team_id:
        raise ManifestError("Transfer source and destination must differ")
    if price <= 0:
        raise ManifestError("Transfer price must be positive")
    seller = teams[seller_team_id]
    buyer = teams[buyer_team_id]
    if len(buyer["players"]) >= 38:
        raise ManifestError("Transfer destination has reached the 38-player limit")
    seller_players = seller["players"]
    if not 0 <= player_id < len(seller_players):
        raise ManifestError("Transfer references an invalid player")
    buyer_cash = float(buyer["fixed"]["double_fields"]["team_0x100"])
    if buyer_cash < price:
        raise ManifestError("Transfer price exceeds the buyer's available cash")

    player = copy.deepcopy(seller_players[player_id])
    old_position = int(player["fixed"]["byte_fields"][4])
    del seller_players[player_id]
    for remaining in seller_players:
        position = int(remaining["fixed"]["byte_fields"][4])
        if position > old_position:
            remaining["fixed"]["byte_fields"][4] = position - 1
            _sync_actlig_player_raw(remaining)
    for new_player_id, remaining in enumerate(seller_players):
        remaining["player_id"] = new_player_id

    player["player_id"] = len(buyer["players"])
    player["fixed"]["byte_fields"][2] = buyer_team_id
    player["fixed"]["byte_fields"][4] = len(buyer["players"]) + 1
    _sync_actlig_player_raw(player)
    buyer["players"].append(player)
    for new_player_id, remaining in enumerate(buyer["players"]):
        remaining["player_id"] = new_player_id

    buyer_fields = buyer["fixed"]["double_fields"]
    seller_fields = seller["fixed"]["double_fields"]
    if buyer["selector"] != 0xFFFF:
        buyer_fields["team_0x100"] -= price
        buyer_fields["team_0x158"] += price
    if seller["selector"] != 0xFFFF:
        seller_fields["team_0x100"] += price
        seller_fields["team_0x148"] += price
    _sync_actlig_team_raw(buyer)
    _sync_actlig_team_raw(seller)
    return updated


ACTLIG_TEAM_WORD_OFFSETS = {
    "team_0x180": 198,
    "team_0x182": 200,
    "team_0xf0": 202,
    "team_0xf2": 204,
    "team_0xf4": 206,
    "team_0xf6": 208,
    "team_0x12": 266,
    "team_0x160": 268,
    "team_0x162": 270,
    "team_0x164": 320,
    "team_0x166": 322,
    "team_0x168": 324,
}
ACTLIG_TEAM_DOUBLE_OFFSETS = {
    "team_0xf8": 210,
    "team_0x100": 218,
    "team_0x108": 226,
    "team_0x110": 234,
    "team_0x118": 242,
    "team_0x120": 250,
    "team_0x128": 258,
    "team_0x130": 272,
    "team_0x138": 280,
    "team_0x140": 288,
    "team_0x148": 296,
    "team_0x150": 304,
    "team_0x158": 312,
}


def _sync_actlig_team_raw(team: dict[str, Any]) -> None:
    fixed = team["fixed"]
    raw = bytearray.fromhex(fixed["raw_hex"])
    if len(raw) != ACTLIG_TEAM_FIXED_BYTES:
        raise ManifestError("ACTLIG team raw block has the wrong size")
    lineup_words = fixed["lineup_words"]
    if len(lineup_words) != 88:
        raise ManifestError("ACTLIG team tactic matrix has the wrong size")
    struct.pack_into("<88H", raw, 0, *lineup_words)
    for name, relative_offset in ACTLIG_TEAM_WORD_OFFSETS.items():
        struct.pack_into("<H", raw, relative_offset, int(fixed["word_fields"][name]))
    for name, relative_offset in ACTLIG_TEAM_DOUBLE_OFFSETS.items():
        struct.pack_into("<d", raw, relative_offset, float(fixed["double_fields"][name]))
    fixed["raw_hex"] = raw.hex()


def calculate_pc_standings(
    state: dict[str, Any], round_count: int | None = None
) -> list[dict[str, Any]]:
    schedule = state.get("schedule_records")
    teams = state.get("teams")
    if not isinstance(schedule, list) or not isinstance(teams, list):
        raise ManifestError("ACTLIG state is missing schedule or team records")
    if round_count is None:
        round_count = int(state["controls"][1])
    if not 0 <= round_count <= 35:
        raise ManifestError("PC Calcio round count must be in 0..35")
    table = [
        {
            "team_id": team_id,
            "team_name": teams[team_id]["short_name"],
            "played": 0,
            "wins": 0,
            "draws": 0,
            "losses": 0,
            "goals_for": 0,
            "goals_against": 0,
            "points": 0,
        }
        for team_id in range(18)
    ]
    for fixture in schedule[: round_count * 9]:
        score_a = fixture["score_a"]
        score_b = fixture["score_b"]
        if score_a is None or score_b is None:
            continue
        team_a_id = int(fixture["team_a_id"])
        team_b_id = int(fixture["team_b_id"])
        if not 0 <= team_a_id < 18 or not 0 <= team_b_id < 18:
            raise ManifestError("League fixture references an invalid team")
        team_a = table[team_a_id]
        team_b = table[team_b_id]
        round_index = int(fixture["round"]) - 1
        if round_index == 34:
            winner_id = team_a_id if score_a > score_b else team_b_id
            table[winner_id]["played"] += 1
        else:
            team_a["played"] += 1
            team_b["played"] += 1
        team_a["goals_for"] += int(score_a)
        team_a["goals_against"] += int(score_b)
        team_b["goals_for"] += int(score_b)
        team_b["goals_against"] += int(score_a)
        if score_a > score_b:
            team_a["points"] += 3
            if round_index != 34:
                team_a["wins"] += 1
                team_b["losses"] += 1
        elif score_b > score_a:
            team_b["points"] += 3
            if round_index != 34:
                team_b["wins"] += 1
                team_a["losses"] += 1
        else:
            team_a["points"] += 1
            team_b["points"] += 1
            if round_index != 34:
                team_a["draws"] += 1
                team_b["draws"] += 1
    table.sort(
        key=lambda row: (
            -row["points"],
            -(row["goals_for"] - row["goals_against"]),
            -row["goals_for"],
            row["team_name"].encode("cp437"),
        )
    )
    for position, row in enumerate(table):
        row["position"] = position
        row["goal_difference"] = row["goals_for"] - row["goals_against"]
    return table


def pc_season_status(state: dict[str, Any]) -> dict[str, Any]:
    controls = state.get("controls")
    if not isinstance(controls, list) or len(controls) < 2:
        raise ManifestError("ACTLIG controls are missing the round index")
    round_index = int(controls[1])
    if round_index < 34:
        return {
            "status": "regular_season",
            "round_index": round_index,
            "champion_team_id": None,
            "playoff_schedule_index": None,
        }
    regular = calculate_pc_standings(state, 34)
    leaders = [row for row in regular if row["points"] == regular[0]["points"]]
    playoff = state["schedule_records"][34 * 9]
    if len(leaders) == 1:
        return {
            "status": "complete",
            "round_index": round_index,
            "champion_team_id": leaders[0]["team_id"],
            "playoff_schedule_index": None,
        }
    if len(leaders) != 2:
        raise ManifestError(
            "PC Calcio playoff selection is ambiguous for more than two leaders"
        )
    if playoff["played"]:
        if int(playoff["score_a"]) == int(playoff["score_b"]):
            return {
                "status": "complete",
                "round_index": round_index,
                "champion_team_id": int(playoff["team_a_id"]),
                "playoff_schedule_index": 34 * 9,
                "resolution": "first_team_wins_penalties_5_4",
            }
        playoff_table = calculate_pc_standings(state, 35)
        return {
            "status": "complete",
            "round_index": round_index,
            "champion_team_id": (
                playoff["team_a_id"]
                if int(playoff["score_a"]) > int(playoff["score_b"])
                else playoff["team_b_id"]
            ),
            "playoff_schedule_index": 34 * 9,
            "playoff_table": playoff_table,
        }
    return {
        "status": "playoff_required",
        "round_index": round_index,
        "champion_team_id": None,
        "playoff_schedule_index": 34 * 9,
        "team_a_id": leaders[0]["team_id"],
        "team_b_id": leaders[1]["team_id"],
    }


def start_pc_next_season(state: dict[str, Any]) -> dict[str, Any]:
    updated = copy.deepcopy(state)
    status = pc_season_status(updated)
    if status["status"] != "complete":
        raise ManifestError(
            "PC Calcio next season is available only after a completed season"
        )
    updated["controls"][1] = 0
    for record in updated["schedule_records"]:
        record["score_a"] = None
        record["score_b"] = None
        record["played"] = False
        packed = bytes((record["team_a_id"], record["team_b_id"], 0xFF, 0xFF))
        record["packed_hex"] = f"0x{int.from_bytes(packed, 'little'):08x}"
    updated["global_dwords"] = [
        int.from_bytes(
            bytes(
                (
                    record["team_a_id"],
                    record["team_b_id"],
                    0xFF,
                    0xFF,
                )
            ),
            "little",
        )
        for record in updated["schedule_records"]
    ]
    for team in updated["teams"][:18]:
        for player in team["players"]:
            fields = player["fixed"]["byte_fields"]
            fields[5] = 0
            fields[8] = 0
            _sync_actlig_player_raw(player)
    return updated


def prepare_pc_season_playoff(state: dict[str, Any]) -> dict[str, Any]:
    updated = copy.deepcopy(state)
    status = pc_season_status(updated)
    if status["status"] != "playoff_required":
        return updated
    schedule_index = int(status["playoff_schedule_index"])
    playoff = updated["schedule_records"][schedule_index]
    playoff.update(
        {
            "team_a_id": int(status["team_a_id"]),
            "team_b_id": int(status["team_b_id"]),
            "score_a": None,
            "score_b": None,
            "played": False,
            "round": 35,
            "fixture": 1,
        }
    )
    packed = bytes(
        (
            playoff["team_a_id"],
            playoff["team_b_id"],
            0xFF,
            0xFF,
        )
    )
    packed_dword = int.from_bytes(packed, "little")
    playoff["packed_hex"] = f"0x{packed_dword:08x}"
    updated["global_dwords"][schedule_index] = packed_dword
    return updated


def _recover_pc_player_statuses(
    state: dict[str, Any], round_index: int
) -> set[tuple[int, int]]:
    modified: set[tuple[int, int]] = set()
    for team in state["teams"][:18]:
        for player in team["players"]:
            fields = player["fixed"]["byte_fields"]
            if fields[5] and round_index - int(fields[6]) >= int(fields[7]):
                fields[5] = 0
                modified.add((int(team["team_id"]), int(player["player_id"])))
            if fields[5] == 0 and fields[8] >= 5:
                fields[5] = 4
                fields[6] = round_index
                fields[7] = 1
                fields[8] -= 5
                modified.add((int(team["team_id"]), int(player["player_id"])))
            if (int(team["team_id"]), int(player["player_id"])) in modified:
                _sync_actlig_player_raw(player)
    return modified


def _pc_revenue_percentage(
    appeal: float, price: float, thresholds: tuple[tuple[float, float], ...]
) -> float:
    modifier = thresholds[-1][1]
    for minimum_price, value in thresholds:
        if price >= minimum_price:
            modifier = value
            break
    result = appeal + modifier
    if appeal > 59 and price >= thresholds[3][0]:
        result = (appeal - 60) * 3 + modifier + appeal
    elif appeal > 59 and price <= thresholds[4][0]:
        result = (appeal - 60) * 3 + modifier * 2 + appeal
    return min(100.0, max(0.0, result))


def calculate_pc_match_finance(
    state: dict[str, Any],
    schedule_index: int,
    team_id: int,
    stadium_capacity: int,
) -> dict[str, float | int | bool]:
    schedule = state.get("schedule_records")
    teams = state.get("teams")
    if not isinstance(schedule, list) or not isinstance(teams, list):
        raise ManifestError("ACTLIG state is missing schedule or team records")
    if not 0 <= schedule_index < len(schedule):
        raise ManifestError(f"Schedule index {schedule_index} is out of range")
    if not 0 <= team_id < 18:
        raise ManifestError(f"Team index {team_id} is outside the league")
    if stadium_capacity <= 0:
        raise ManifestError("PC Calcio stadium capacity must be positive")
    fixture = schedule[schedule_index]
    if team_id not in (fixture["team_a_id"], fixture["team_b_id"]):
        raise ManifestError(
            f"Team {team_id} does not participate in fixture {schedule_index}"
        )
    if fixture["score_a"] is None or fixture["score_b"] is None:
        raise ManifestError(f"Schedule index {schedule_index} has no result")
    team = teams[team_id]
    fixed = team["fixed"]
    doubles = fixed["double_fields"]
    words = fixed["word_fields"]
    opponent_id = (
        fixture["team_b_id"]
        if team_id == fixture["team_a_id"]
        else fixture["team_a_id"]
    )
    home = team_id == fixture["team_a_id"]
    rank = int(words["team_0x12"])
    ticket_price = float(doubles["team_0x140"])
    subscription_price = float(doubles["team_0x128"])
    ticket_percentage = 0.0
    subscription_percentage = 0.0
    ticket_revenue = 0.0
    subscription_revenue = 0.0
    if home:
        ticket_appeal = 75.0 + team_id - rank - opponent_id
        ticket_percentage = _pc_revenue_percentage(
            ticket_appeal,
            ticket_price,
            (
                (45_000.0, -30.0),
                (40_000.0, -20.0),
                (35_000.0, -10.0),
                (30_000.0, 0.0),
                (25_000.0, 12.0),
                (20_000.0, 29.0),
                (0.0, 55.0),
            ),
        )
        subscription_appeal = 85.0 - rank - opponent_id
        subscription_percentage = _pc_revenue_percentage(
            subscription_appeal,
            subscription_price,
            (
                (4_000_000.0, -30.0),
                (3_500_000.0, -20.0),
                (3_000_000.0, -10.0),
                (2_500_000.0, 0.0),
                (2_000_000.0, 12.0),
                (1_500_000.0, 29.0),
                (0.0, 55.0),
            ),
        )
        ticket_revenue = stadium_capacity * ticket_percentage / 100 * ticket_price
        subscription_revenue = (
            subscription_price * subscription_percentage * 30 / 100
        )
    score_for = fixture["score_a"] if home else fixture["score_b"]
    score_against = fixture["score_b"] if home else fixture["score_a"]
    result_bonus = 0.0
    if score_for > score_against:
        result_bonus = float(doubles["team_0x130"])
    elif score_for == score_against:
        result_bonus = float(doubles["team_0x138"])
    operating_expense = (
        math.sqrt(math.sqrt(float(doubles["team_0xf8"]) / 1000.0))
        * 217.0
        * stadium_capacity
    )
    credit_interest = float(doubles["team_0x110"]) * 12.0 / 5200.0
    round_bonus = (
        850_000_000.0
        if words["team_0x168"] == int(state["controls"][1])
        else 0.0
    )
    term = int(words["team_0x162"])
    if term <= 0:
        credit_installment = float(doubles["team_0x110"])
    else:
        credit_installment = min(
            float(doubles["team_0x110"]),
            float(doubles["team_0x110"]) / term,
        )
    cash_delta = (
        ticket_revenue
        + subscription_revenue
        + round_bonus
        - operating_expense
        - result_bonus
        - credit_interest
        - credit_installment
    )
    return {
        "home": home,
        "ticket_percentage": ticket_percentage,
        "subscription_percentage": subscription_percentage,
        "ticket_revenue": ticket_revenue,
        "subscription_revenue": subscription_revenue,
        "round_bonus": round_bonus,
        "operating_expense": operating_expense,
        "result_bonus": result_bonus,
        "credit_interest": credit_interest,
        "credit_installment": credit_installment,
        "cash_delta": cash_delta,
    }


def _advance_pc_round(state: dict[str, Any]) -> bool:
    round_index = int(state["controls"][1])
    if round_index >= 34:
        return False
    fixtures = state["schedule_records"][round_index * 9 : (round_index + 1) * 9]
    if len(fixtures) != 9 or not all(fixture["played"] for fixture in fixtures):
        return False
    _recover_pc_player_statuses(state, round_index)
    for team in state["teams"][:18]:
        team["fixed"]["word_fields"]["team_0x160"] = int(
            team["fixed"]["word_fields"]["team_0x12"]
        )
    state["controls"][1] = round_index + 1
    standings = calculate_pc_standings(state, state["controls"][1])
    for row in standings:
        state["teams"][row["team_id"]]["fixed"]["word_fields"]["team_0x12"] = (
            int(row["position"])
        )
    for team in state["teams"][:18]:
        _sync_actlig_team_raw(team)
    return True


def _simulate_discipline_events(
    team: dict[str, Any], seed: int
) -> tuple[list[dict[str, Any]], int]:
    count, seed = _pc_bounded_random(seed, 5)
    extra, seed = _pc_bounded_random(seed, 20)
    if extra == 0:
        count += 2
    minute = 10
    events: list[dict[str, Any]] = []
    special_count = 0
    for _ in range(count):
        player, position, seed = _actlig_player_in_lineup(team, seed)
        increment, seed = _pc_bounded_random(seed, 9)
        minute += increment + 1
        special = 0
        if special_count < 3:
            special, seed = _pc_bounded_random(seed, 10)
            if special == 0:
                roll, seed = _pc_bounded_random(seed, 3)
                code = 2 if roll == 0 else 3
                special_count += 1
            else:
                code = 1
        else:
            code = 1
        events.append(
            {
                "team_id": team["team_id"],
                "player_id": player["player_id"],
                "player_name": player["full_name"],
                "lineup_position": position,
                "minute": minute,
                "discipline_code": code,
                "runtime_status_field": 0x15,
                "runtime_minute_field": 0x16,
            }
        )
    return events, seed


def _simulate_injury_events(
    team: dict[str, Any], round_index: int, seed: int
) -> tuple[list[dict[str, Any]], int]:
    count = 0
    for denominator in (7, 14, 21, 21):
        value, seed = _pc_bounded_random(seed, denominator)
        count += int(value == 0)
    events: list[dict[str, Any]] = []
    injured_players: set[int] = set()
    for _ in range(count):
        player, position, seed = _actlig_player_in_lineup(
            team, seed, injured_players
        )
        injured_players.add(int(player["player_id"]))
        unused_roll, seed = _pc_bounded_random(seed, 19)
        duration, seed = _pc_bounded_random(seed, 6)
        duration += 1
        events.append(
            {
                "team_id": team["team_id"],
                "player_id": player["player_id"],
                "player_name": player["full_name"],
                "lineup_position": position,
                "round_index": round_index,
                "duration_rounds": duration,
                "runtime_status_field": 0x11,
                "runtime_status_value": 1,
                "runtime_round_field": 0x12,
                "runtime_duration_field": 0x13,
                "unmodeled_value_roll": unused_roll,
            }
        )
    return events, seed


def simulate_pc_result(
    state: dict[str, Any], schedule_index: int, seed: int
) -> dict[str, Any]:
    schedule = state.get("schedule_records")
    teams = state.get("teams")
    if not isinstance(schedule, list) or not isinstance(teams, list):
        raise ManifestError("ACTLIG state is missing schedule or team records")
    if not 0 <= schedule_index < len(schedule):
        raise ManifestError(
            f"Schedule index {schedule_index} is outside "
            f"0..{len(schedule) - 1}"
        )
    fixture = schedule[schedule_index]
    if fixture["played"]:
        raise ManifestError(f"Schedule index {schedule_index} is already played")
    team_a_id = fixture["team_a_id"]
    team_b_id = fixture["team_b_id"]
    if not 0 <= team_a_id < len(teams) or not 0 <= team_b_id < len(teams):
        raise ManifestError(
            f"Schedule index {schedule_index} references an invalid team"
        )
    seed &= 0xFFFFFFFF
    initial_seed = seed

    base_a, seed = _pc_bounded_random(seed, 3)
    score_a = base_a >> 1
    component, seed = _pc_bounded_random(seed, 22)
    score_a += component // 8
    base_b, seed = _pc_bounded_random(seed, 3)
    score_b = base_b >> 1
    component, seed = _pc_bounded_random(seed, 18)
    score_b += component // 8

    def random_increment(threshold: int) -> tuple[int, int]:
        nonlocal seed
        value, seed = _pc_bounded_random(seed, 50)
        return int(value > threshold), seed

    if team_b_id > team_a_id:
        increment, _ = random_increment(45)
        score_a += increment
    elif team_a_id > team_b_id:
        increment, _ = random_increment(45)
        score_b += increment
    if team_a_id + 5 < team_b_id:
        increment, _ = random_increment(40)
        score_a += increment
    elif team_b_id + 5 < team_a_id:
        increment, _ = random_increment(40)
        score_b += increment
    if team_a_id + 10 < team_b_id:
        increment, _ = random_increment(35)
        score_a += increment
    elif team_b_id + 10 < team_a_id:
        increment, _ = random_increment(35)
        score_b += increment
    if team_a_id + 15 < team_b_id:
        increment, _ = random_increment(30)
        score_a += increment
    elif team_b_id + 15 < team_a_id:
        increment, _ = random_increment(30)
        score_b += increment

    rating_a = _actlig_team_rating(teams[team_a_id])
    rating_b = _actlig_team_rating(teams[team_b_id])
    if rating_a > rating_b:
        increment, _ = random_increment(45)
        score_a += increment
        gap = rating_a - rating_b
        if gap > 10:
            increment, _ = random_increment(40)
            score_a += increment
        if gap > 20:
            increment, _ = random_increment(30)
            score_a += increment
        if gap > 30:
            score_a += 1

    events: list[dict[str, Any]] = []
    for side, team_id, goals in (
        ("a", team_a_id, score_a),
        ("b", team_b_id, score_b),
    ):
        minute = 25
        for goal_id in range(goals):
            scorer, position, seed = _actlig_player_at_position(
                teams[team_id], seed
            )
            increment, seed = _pc_bounded_random(seed, 60)
            minute += increment // (goals + 2) + 5
            events.append(
                {
                    "side": side,
                    "team_id": team_id,
                    "goal_id": goal_id + 1,
                    "minute": minute,
                    "player_id": scorer["player_id"],
                    "player_name": scorer["full_name"],
                    "lineup_position": position,
                }
            )

    discipline_a, seed = _simulate_discipline_events(teams[team_a_id], seed)
    discipline_b, seed = _simulate_discipline_events(teams[team_b_id], seed)
    injuries_a, seed = _simulate_injury_events(
        teams[team_a_id], state["controls"][1], seed
    )
    injuries_b, seed = _simulate_injury_events(
        teams[team_b_id], state["controls"][1], seed
    )

    return {
        "schedule_index": schedule_index,
        "round": fixture["round"],
        "fixture": fixture["fixture"],
        "team_a_id": team_a_id,
        "team_b_id": team_b_id,
        "team_a_name": teams[team_a_id]["short_name"],
        "team_b_name": teams[team_b_id]["short_name"],
        "team_a_rating": rating_a,
        "team_b_rating": rating_b,
        "score_a": score_a,
        "score_b": score_b,
        "goal_events": events,
        "disciplinary_events": discipline_a + discipline_b,
        "injury_events": injuries_a + injuries_b,
        "initial_seed": initial_seed,
        "final_seed": seed,
        "career_incident_model": (
            "score, goal, discipline, and injury generation modeled; "
            "post-match persistence/value adjustments remain pending "
            "differential fixtures"
        ),
    }


def apply_pc_result(
    state: dict[str, Any],
    result: dict[str, Any],
    stadium_capacities: dict[int, int] | None = None,
) -> dict[str, Any]:
    teams_value = state.get("teams")
    schedule_value = state.get("schedule_records")
    if not isinstance(teams_value, list) or not isinstance(
        schedule_value, list
    ):
        raise ManifestError("ACTLIG state is missing schedule or team records")

    updated = copy.deepcopy(state)
    schedule_index = int(result["schedule_index"])
    if not 0 <= schedule_index < len(updated["schedule_records"]):
        raise ManifestError(
            f"Result schedule index {schedule_index} is out of range"
        )
    fixture = updated["schedule_records"][schedule_index]
    if fixture["played"]:
        raise ManifestError(f"Schedule index {schedule_index} is already played")
    score_a = int(result["score_a"])
    score_b = int(result["score_b"])
    if not 0 <= score_a < 0xFF or not 0 <= score_b < 0xFF:
        raise ManifestError("PC Calcio result scores must be in 0..254")
    for side in ("a", "b"):
        result_team_id = int(result[f"team_{side}_id"])
        if fixture[f"team_{side}_id"] != result_team_id:
            raise ManifestError(
                f"Result team_{side}_id does not match schedule index "
                f"{schedule_index}"
            )

    fixture["score_a"] = score_a
    fixture["score_b"] = score_b
    fixture["played"] = True
    packed = bytes(
        (
            fixture["team_a_id"],
            fixture["team_b_id"],
            fixture["score_a"],
            fixture["score_b"],
        )
    )
    packed_dword = int.from_bytes(packed, "little")
    fixture["packed_hex"] = f"0x{packed_dword:08x}"
    global_dwords = updated.get("global_dwords")
    if not isinstance(global_dwords, list) or len(global_dwords) != len(
        updated["schedule_records"]
    ):
        raise ManifestError("ACTLIG global schedule representation is invalid")
    global_dwords[schedule_index] = packed_dword

    teams = updated["teams"]
    fixture_team_ids = {fixture["team_a_id"], fixture["team_b_id"]}

    def event_player(event: dict[str, Any]) -> tuple[dict[str, Any], int]:
        team_id = int(event["team_id"])
        player_id = int(event["player_id"])
        if team_id not in fixture_team_ids:
            raise ManifestError(
                f"Result event references team {team_id}, outside the fixture"
            )
        if not 0 <= team_id < len(teams):
            raise ManifestError(f"Result event references invalid team {team_id}")
        players = teams[team_id]["players"]
        if not 0 <= player_id < len(players):
            raise ManifestError(
                f"Result event references invalid player {player_id} "
                f"for team {team_id}"
            )
        return players[player_id], player_id

    modified_players: set[tuple[int, int]] = set()
    for event in result["disciplinary_events"]:
        player, player_id = event_player(event)
        fields = player["fixed"]["byte_fields"]
        code = int(event["discipline_code"])
        if code == 1:
            fields[8] = (fields[8] + 1) & 0xFF
        elif code == 2:
            fields[5] = 3
            fields[6] = updated["controls"][1]
            fields[7] = 1
        elif code == 3:
            fields[5] = 2
            fields[6] = updated["controls"][1]
            fields[7] = 1
        else:
            raise ManifestError(f"Unknown discipline code {code}")
        modified_players.add((int(event["team_id"]), player_id))
    for event in result["injury_events"]:
        player, player_id = event_player(event)
        fields = player["fixed"]["byte_fields"]
        fields[5] = 1
        fields[6] = updated["controls"][1]
        duration = int(event["duration_rounds"])
        if not 0 <= duration <= 0xFF:
            raise ManifestError("PC Calcio injury duration must be in 0..255")
        fields[7] = duration
        modified_players.add((int(event["team_id"]), player_id))
    for team_id, player_id in modified_players:
        fixed = teams[team_id]["players"][player_id]["fixed"]
        raw = bytearray.fromhex(fixed["raw_hex"])
        raw[:11] = bytes(fixed["byte_fields"])
        fixed["raw_hex"] = raw.hex()
    if stadium_capacities is not None:
        for event_team_id in (fixture["team_a_id"], fixture["team_b_id"]):
            team = teams[event_team_id]
            if team["selector"] >= ACTLIG_MANAGER_COUNT:
                continue
            capacity = stadium_capacities.get(event_team_id)
            if capacity is None:
                raise ManifestError(
                    f"Missing stadium capacity for managed team {event_team_id}"
                )
            finance = calculate_pc_match_finance(
                updated, schedule_index, event_team_id, capacity
            )
            doubles = team["fixed"]["double_fields"]
            words = team["fixed"]["word_fields"]
            doubles["team_0x108"] = doubles["team_0x100"]
            doubles["team_0x118"] = doubles["team_0x110"]
            doubles["team_0x100"] += float(finance["cash_delta"])
            doubles["team_0x148"] = 0.0
            doubles["team_0x158"] = doubles["team_0x150"]
            doubles["team_0x150"] = 0.0
            doubles["team_0x120"] = float(finance["credit_installment"])
            doubles["team_0x110"] -= float(finance["credit_installment"])
            if int(words["team_0x162"]) > 1:
                words["team_0x162"] -= 1
            _sync_actlig_team_raw(team)
    _advance_pc_round(updated)
    return updated


def serialize_pc_goals(result: dict[str, Any]) -> bytes:
    output = bytearray()
    for event in result.get("goal_events", []):
        side_value = event["side"]
        if isinstance(side_value, str):
            if side_value not in ("a", "b"):
                raise ManifestError(f"Unknown GOLES side {side_value!r}")
            side = 0 if side_value == "a" else 1
        else:
            side = int(side_value)
        if side not in (0, 1):
            raise ManifestError(f"GOLES side {side} is outside 0..1")
        player_id = int(event["player_id"])
        minute = int(event["minute"])
        if not 0 <= player_id <= 0xFFFF or not 0 <= minute <= 0xFFFF:
            raise ManifestError("GOLES player/minute is outside 16-bit range")
        output.extend(struct.pack("<HHH", side, player_id, minute))
    return bytes(output)


def parse_pc_goals(data: bytes) -> dict[str, Any]:
    if len(data) % 6:
        raise ManifestError("GOLES data must contain complete 6-byte records")
    events = []
    for offset in range(0, len(data), 6):
        side, player_id, minute = struct.unpack_from("<HHH", data, offset)
        if side not in (0, 1):
            raise ManifestError(
                f"GOLES record at 0x{offset:x} has invalid side {side}"
            )
        events.append(
            {
                "side": "a" if side == 0 else "b",
                "player_id": player_id,
                "minute": minute,
                "offset": offset,
            }
        )
    return {
        "format": "pc_calcio_goals",
        "bytes": len(data),
        "events": events,
    }


def serialize_pc_ggoles(result: dict[str, Any]) -> bytes:
    return serialize_pc_goals(result)


def parse_pc_ggoles(data: bytes) -> dict[str, Any]:
    parsed = parse_pc_goals(data)
    parsed["format"] = "pc_calcio_ggoles"
    return parsed


def parse_pc_jornad(data: bytes) -> dict[str, Any]:
    expected_bytes = 1 + 34 * 37
    if len(data) != expected_bytes:
        raise ManifestError(
            f"JORNAD data must contain {expected_bytes} bytes"
        )
    rounds = []
    for round_id in range(34):
        offset = 1 + round_id * 37
        fixtures = []
        for fixture_id in range(9):
            fixture_offset = offset + fixture_id * 4
            team_a_id, team_b_id, score_a, score_b = data[
                fixture_offset:fixture_offset + 4
            ]
            if team_a_id >= 18 or team_b_id >= 18 or team_a_id == team_b_id:
                raise ManifestError(
                    f"JORNAD round {round_id + 1} fixture {fixture_id + 1} "
                    "references invalid teams"
                )
            fixtures.append(
                {
                    "fixture": fixture_id + 1,
                    "team_a_id": team_a_id,
                    "team_b_id": team_b_id,
                    "score_a": score_a,
                    "score_b": score_b,
                    "played": bool(score_a or score_b),
                }
            )
        marker = data[offset + 36]
        if round_id < 33 and marker != round_id + 1:
            raise ManifestError(
                f"JORNAD round {round_id + 1} has marker {marker}"
            )
        if round_id == 33 and marker != 99:
            raise ManifestError(f"JORNAD final marker is {marker}, expected 99")
        rounds.append({"round": round_id + 1, "fixtures": fixtures, "marker": marker})
    return {
        "format": "pc_calcio_jornad",
        "bytes": len(data),
        "header": data[0],
        "rounds": rounds,
    }


def serialize_pc_jornad(state: dict[str, Any]) -> bytes:
    rounds = state.get("rounds")
    if not isinstance(rounds, list) or len(rounds) != 34:
        raise ManifestError("JORNAD state must contain 34 rounds")
    output = bytearray([int(state.get("header", 0))])
    for round_id, round_state in enumerate(rounds):
        fixtures = round_state.get("fixtures")
        if not isinstance(fixtures, list) or len(fixtures) != 9:
            raise ManifestError(
                f"JORNAD round {round_id + 1} must contain 9 fixtures"
            )
        for fixture in fixtures:
            team_a_id = int(fixture["team_a_id"])
            team_b_id = int(fixture["team_b_id"])
            score_a = int(fixture["score_a"])
            score_b = int(fixture["score_b"])
            if (
                not 0 <= team_a_id < 18
                or not 0 <= team_b_id < 18
                or team_a_id == team_b_id
                or not 0 <= score_a <= 0xFF
                or not 0 <= score_b <= 0xFF
            ):
                raise ManifestError(
                    f"JORNAD round {round_id + 1} contains invalid fixture data"
                )
            output.extend(bytes((team_a_id, team_b_id, score_a, score_b)))
        output.append(99 if round_id == 33 else round_id + 1)
    return bytes(output)


def serialize_pc_news_records(records: Sequence[dict[str, Any]]) -> bytes:
    if len(records) > PC_NEWS_CAPACITY:
        raise ManifestError(
            f"PC Calcio news list is capped at {PC_NEWS_CAPACITY} records"
        )
    output = bytearray()
    for record in records:
        event_type = int(record["event_type"])
        if event_type not in PC_NEWS_EVENT_NAMES:
            raise ManifestError(f"Unknown PC Calcio news event {event_type}")
        text = str(record.get("text", "")).encode("cp437")[:47]
        output.extend(
            bytes(
                (
                    int(record["round"]),
                    event_type,
                    int(record["team_id"]),
                    int(record["related_team_id"]),
                )
            )
        )
        output.extend(text + bytes(48 - len(text)))
        output.extend(struct.pack("<d", float(record.get("amount", 0.0))))
    return bytes(output)


def parse_pc_news_records(data: bytes) -> list[dict[str, Any]]:
    if len(data) % PC_NEWS_RECORD_BYTES:
        raise ManifestError("PC Calcio news data must contain 60-byte records")
    records = []
    for offset in range(0, len(data), PC_NEWS_RECORD_BYTES):
        round_id, event_type, team_id, related_team_id = data[offset:offset + 4]
        if event_type not in PC_NEWS_EVENT_NAMES:
            raise ManifestError(
                f"PC Calcio news record at 0x{offset:x} has event {event_type}"
            )
        raw_text = data[offset + 4:offset + 52]
        records.append(
            {
                "round": round_id,
                "event_type": event_type,
                "event_name": PC_NEWS_EVENT_NAMES[event_type],
                "team_id": team_id,
                "related_team_id": related_team_id,
                "text": raw_text.split(b"\0", 1)[0].decode("cp437"),
                "amount": struct.unpack_from("<d", data, offset + 52)[0],
                "offset": offset,
            }
        )
    return records


def parse_pc_font(data: bytes, offset: int) -> dict[str, Any]:
    if offset < 0 or offset + 12 > len(data):
        raise ManifestError(f"Font object offset 0x{offset:x} is out of range")
    count = int.from_bytes(data[offset : offset + 2], "little")
    line_height = int.from_bytes(data[offset + 6 : offset + 8], "little")
    if not 1 <= count <= 256 or not 1 <= line_height <= 64:
        raise ManifestError(
            f"Font object 0x{offset:x} has invalid count/line height"
        )
    position = offset + 0x1CC
    glyphs: dict[int, dict[str, Any]] = {}
    for _ in range(count):
        if position + 12 > len(data):
            raise ManifestError(f"Font object 0x{offset:x} is truncated")
        character = int.from_bytes(data[position : position + 2], "little")
        width = int.from_bytes(data[position + 6 : position + 8], "little")
        height = int.from_bytes(data[position + 8 : position + 10], "little")
        advance = int.from_bytes(data[position + 10 : position + 12], "little")
        if not 0 <= character <= 0x3FF:
            raise ManifestError(
                f"Font object 0x{offset:x} has invalid glyph code {character}"
            )
        if not 1 <= width <= 64 or not 1 <= height <= 64:
            raise ManifestError(
                f"Font object 0x{offset:x} has invalid glyph geometry "
                f"{width}x{height}"
            )
        stride = (width + 7) // 8
        payload_size = stride * height
        payload = data[position + 12 : position + 12 + payload_size]
        if len(payload) != payload_size:
            raise ManifestError(
                f"Font glyph U+{character:04x} at 0x{position:x} is truncated"
            )
        glyphs[character] = {
            "character": character,
            "width": width,
            "height": height,
            "advance": advance,
            "stride": stride,
            "payload": payload,
            "record_offset": position,
        }
        position += 12 + payload_size
    return {
        "module": GFX_FONT_FILE,
        "offset": offset,
        "offset_hex": f"0x{offset:08x}",
        "count": count,
        "line_height": line_height,
        "end_offset": position,
        "glyphs": glyphs,
        "confidence": GFX_FONT_CONFIDENCE,
    }


def normalized_font_code(character: str) -> int:
    code = ord(character)
    if 97 <= code <= 122:
        return code + 0xE0 - 0x100
    return code


def measure_pc_font_text(font: dict[str, Any], text: str) -> int:
    width = 0
    glyphs = font["glyphs"]
    for character in text:
        if ord(character) < 0x20 or (
            character == " " and normalized_font_code(character) not in glyphs
        ):
            width += 4
            continue
        glyph = glyphs.get(normalized_font_code(character))
        if glyph is None:
            raise ManifestError(
                f"Text contains unsupported font character {character!r} "
                f"(U+{ord(character):04x})"
            )
        width += int(glyph["advance"])
    return width


def draw_pc_font_text(
    indexed: bytearray,
    screen_width: int,
    screen_height: int,
    font: dict[str, Any],
    text: str,
    x: int,
    y: int,
    color: int,
    shadow_color: int | None = None,
) -> None:
    glyphs = font["glyphs"]
    cursor = x
    passes = (
        ((shadow_color, 1), (color, 0))
        if shadow_color is not None
        else ((color, 0),)
    )
    for draw_color, shift in passes:
        draw_cursor = cursor
        for character in text:
            if ord(character) < 0x20 or (
                character == " "
                and normalized_font_code(character) not in glyphs
            ):
                draw_cursor += 4
                continue
            glyph = glyphs.get(normalized_font_code(character))
            if glyph is None:
                raise ManifestError(
                    f"Text contains unsupported font character {character!r}"
                )
            width = int(glyph["width"])
            height = int(glyph["height"])
            stride = int(glyph["stride"])
            payload = glyph["payload"]
            for row in range(height):
                for column in range(width):
                    mask = 1 << (7 - (column & 7))
                    if payload[row * stride + (column >> 3)] & mask:
                        destination_x = draw_cursor + column + shift
                        destination_y = y + row + shift
                        if (
                            0 <= destination_x < screen_width
                            and 0 <= destination_y < screen_height
                        ):
                            indexed[
                                destination_y * screen_width + destination_x
                            ] = draw_color
            draw_cursor += int(glyph["advance"])


def decode_gfx_match_mode_panel(
    pcmanag_data: bytes,
    gfx_data: bytes,
    palette_data: bytes,
    home_team: str = "<HOME TEAM>",
    away_team: str = "<AWAY TEAM>",
    is_playoff: bool = False,
    output_dir: Path | None = None,
    dbc_data: bytes | None = None,
    dgf_data: bytes | None = None,
    home_team_id: int | None = None,
    away_team_id: int | None = None,
) -> tuple[dict[str, Any], dict[Path, bytes]]:
    commands = parse_grc_commands(pcmanag_data, GFX_PANEL_STREAM_FILE_OFFSET)
    expected_commands = [
        (1, 0x107, 0x2A, 0x72, 0x15, 2),
        (2, 0x106, 0x29, 0x73, 0x00, 10),
        (3, 0x106, 0x2A, 0x16, 0x00, 10),
        (2, 0x107, 0x3F, 0x73, 0x00, 1),
        (3, 0x179, 0x29, 0x17, 0x00, 1),
        (2, 0x106, 0x40, 0x75, 0x00, 0),
        (3, 0x17A, 0x29, 0x18, 0x00, 0),
        (6, 0x105, 0x29, 0x76, 0x18, 12),
        (3, 0x105, 0x2B, 0x16, 0x00, 12),
        (0xFF, 0, 0, 0, 0, 0),
    ]
    actual_commands = [
        (
            command["opcode"],
            command["arg1"],
            command["arg2"],
            command["arg3"],
            command["arg4"],
            command["arg5"],
        )
        for command in commands
    ]
    if actual_commands != expected_commands:
        raise ManifestError(
            "PCMANAG match-mode GRC drawing stream does not match the researched build"
        )

    palette = parse_iff_cmap(palette_data)
    if len(palette) < 16:
        raise ManifestError(
            f"{GFX_PANEL_PALETTE_FILE} has fewer than 16 palette entries"
        )
    palette = palette[:16]
    font = parse_pc_font(pcmanag_data, GFX_FONT_OFFSET)
    selected_teams: list[dict[str, Any] | None] = [None, None]
    if home_team_id is not None or away_team_id is not None:
        if dbc_data is None or dgf_data is None:
            raise ManifestError(
                "Team IDs require CAL94951.DBC and CAL94951.DGF"
            )
        teams = parse_cal94951_teams(dbc_data, dgf_data)
        for index, (team_id, label) in enumerate(
            ((home_team_id, "home"), (away_team_id, "away"))
        ):
            if team_id is None:
                continue
            if not 0 <= team_id < len(teams):
                raise ManifestError(
                    f"{label} team ID {team_id} is outside 0..{len(teams) - 1}"
                )
            selected_teams[index] = teams[team_id]
        if selected_teams[0] is not None and home_team == "<HOME TEAM>":
            home_team = selected_teams[0]["short_name"]
        if selected_teams[1] is not None and away_team == "<AWAY TEAM>":
            away_team = selected_teams[1]["short_name"]
    home_team_rendered = home_team.upper()
    away_team_rendered = away_team.upper()
    home_width = measure_pc_font_text(font, home_team_rendered)
    away_width = measure_pc_font_text(font, away_team_rendered)
    image = bytearray([0]) * (GFX_PANEL_WIDTH * GFX_PANEL_HEIGHT)
    for command in commands:
        opcode = command["opcode"]
        if opcode == 0xFF:
            break
        x, y, width, height, color = (
            command["arg1"],
            command["arg2"],
            command["arg3"],
            command["arg4"],
            command["arg5"],
        )
        if opcode == 1:
            _draw_filled_rectangle(
                image, GFX_PANEL_WIDTH, x, y, width, height, color
            )
        elif opcode == 2:
            _draw_filled_rectangle(
                image, GFX_PANEL_WIDTH, x, y, width, 1, color
            )
        elif opcode == 3:
            _draw_filled_rectangle(
                image, GFX_PANEL_WIDTH, x, y, 1, width, color
            )
        elif opcode == 6:
            _draw_rectangle_outline(
                image, GFX_PANEL_WIDTH, x, y, width, height, color, 1
            )
        else:
            raise ManifestError(
                f"Unsupported opcode {opcode} in match-mode panel stream"
            )

    header_resources: list[dict[str, Any]] = []
    for spec in GFX_PANEL_HEADER_RESOURCES:
        resource = decode_gfx_planar_resource(gfx_data, int(spec["offset"]))
        for row in range(int(resource["height"])):
            for column in range(int(resource["width"])):
                x = int(spec["x"]) + column
                y = int(spec["y"]) + row
                if 0 <= x < GFX_PANEL_WIDTH and 0 <= y < GFX_PANEL_HEIGHT:
                    image[y * GFX_PANEL_WIDTH + x] = resource["pixels"][
                        row * int(resource["width"]) + column
                    ]
        header_resources.append(
            {
                **{
                    key: value
                    for key, value in resource.items()
                    if key != "pixels"
                },
                "x": int(spec["x"]),
                "y": int(spec["y"]),
            }
        )

    draw_pc_font_text(
        image,
        GFX_PANEL_WIDTH,
        GFX_PANEL_HEIGHT,
        font,
        home_team_rendered,
        0xC0 - home_width // 2,
        0x5B,
        0x0F,
        0x09,
    )
    draw_pc_font_text(
        image,
        GFX_PANEL_WIDTH,
        GFX_PANEL_HEIGHT,
        font,
        away_team_rendered,
        0x1C0 - away_width // 2,
        0x5B,
        0x0F,
        0x09,
    )
    if is_playoff:
        draw_pc_font_text(
            image,
            GFX_PANEL_WIDTH,
            GFX_PANEL_HEIGHT,
            font,
            "SPAREGGIO",
            0x11A,
            0x38,
            0x0F,
            0x00,
        )

    controls: list[dict[str, Any]] = []
    control_resources: list[tuple[dict[str, Any], dict[str, Any]]] = []
    for index, spec in enumerate(GFX_PANEL_SPECS):
        record_offset = GFX_PANEL_CONTROL_TABLE_FILE_OFFSET + index * 0x18
        (
            table_x,
            table_y,
            table_width,
            table_height,
            state_count,
            control_id,
            primary_offset,
            primary_length,
            alternate_offset,
            alternate_length,
            callback_offset,
            callback_segment,
        ) = struct.unpack_from("<12H", pcmanag_data, record_offset)
        expected_tuple = (
            int(spec["x"]),
            int(spec["y"]),
            int(spec["width"]),
            int(spec["height"]),
            int(spec["state_count"]),
            int(spec["control_id"]),
            int(spec["primary_offset"]) & 0xFFFF,
            int(spec["primary_offset"]) >> 16,
            int(spec["alternate_offset"]) & 0xFFFF,
            int(spec["alternate_offset"]) >> 16,
        )
        actual_tuple = (
            table_x,
            table_y,
            table_width,
            table_height,
            state_count,
            control_id,
            primary_offset,
            primary_length,
            alternate_offset,
            alternate_length,
        )
        if actual_tuple != expected_tuple:
            raise ManifestError(
                "PCMANAG match-mode control table does not match the "
                f"researched build at record {index}"
            )

        resolved_primary_offset = primary_offset | (primary_length << 16)
        resolved_alternate_offset = alternate_offset | (alternate_length << 16)
        primary_resource = decode_gfx_planar_resource(
            gfx_data, resolved_primary_offset
        )
        alternate_resource = decode_gfx_planar_resource(
            gfx_data, resolved_alternate_offset
        )
        control_resources.append((primary_resource, alternate_resource))

        record = {
            "control_id": f"0x{control_id:02x}",
            "mode": spec.get("mode"),
            "behavior": spec["behavior"],
            "rectangle": [table_x, table_y, table_width, table_height],
            "state_count": state_count,
            "table_file_offset": record_offset,
            "table_file_offset_hex": f"0x{record_offset:08x}",
            "primary_payload_source": "GFX00.DAT",
            "primary_resource": {
                key: value
                for key, value in primary_resource.items()
                if key != "pixels"
            },
            "alternate_resource": {
                key: value
                for key, value in alternate_resource.items()
                if key != "pixels"
            },
            "callback": {
                "offset": callback_offset,
                "segment": callback_segment,
            },
            "caption_status": "art decoded as 4-plane indexed image",
        }
        controls.append(record)

    def compose(selected_mode: int) -> tuple[bytes, list[tuple[int, int, int]]]:
        composed = bytearray(image)
        for spec, (primary_resource, alternate_resource) in zip(
            GFX_PANEL_SPECS, control_resources
        ):
            selected = spec.get("mode") == selected_mode
            resource = alternate_resource if selected else primary_resource
            x = int(spec["x"])
            y = int(spec["y"])
            width = int(resource["width"])
            height = int(resource["height"])
            pixels = list(resource["pixels"])
            for row in range(height):
                for column in range(width):
                    destination_x = x + column
                    destination_y = y + row
                    if (
                        0 <= destination_x < GFX_PANEL_WIDTH
                        and 0 <= destination_y < GFX_PANEL_HEIGHT
                    ):
                        composed[
                            destination_y * GFX_PANEL_WIDTH + destination_x
                        ] = pixels[row * width + column]
        rgb = [palette[value & 0x0F] for value in composed]
        for side, selected_team in enumerate(selected_teams):
            if selected_team is None:
                continue
            crest = selected_team["crest"]
            origin_x = 0x10 if side == 0 else 0x23E
            origin_y = 0x3D
            crest_palette = crest["palette"]
            for row in range(crest["height"]):
                for column in range(crest["width"]):
                    destination_x = origin_x + column
                    destination_y = origin_y + row
                    if (
                        0 <= destination_x < GFX_PANEL_WIDTH
                        and 0 <= destination_y < GFX_PANEL_HEIGHT
                    ):
                        color = crest["pixels"][
                            row * crest["width"] + column
                        ]
                        rgb[destination_y * GFX_PANEL_WIDTH + destination_x] = (
                            crest_palette[color & 0x0F]
                        )
        return render_rgb_png(rgb, GFX_PANEL_WIDTH, GFX_PANEL_HEIGHT), rgb

    renders: list[dict[str, Any]] = []
    outputs: dict[Path, bytes] = {}
    for selected_mode in (0, 1, 2):
        png, _ = compose(selected_mode)
        name = f"match-mode-panel-selected-{selected_mode}.png"
        renders.append(
            {
                "selected_mode": selected_mode,
                "selected_behavior": (
                    "play"
                    if selected_mode == 0
                    else "watch"
                    if selected_mode == 1
                    else "result_only"
                ),
                "png": name,
                "png_sha256": hashlib.sha256(png).hexdigest(),
            }
        )
        if output_dir is not None:
            outputs[output_dir / name] = png

    default_png, _ = compose(GFX_PANEL_SELECTED_MODE)
    outputs.setdefault(
        output_dir / "match-mode-panel-structure.png" if output_dir else Path(""),
        default_png,
    )
    metadata = {
        "version": GFX_PANEL_PNG_VERSION,
        "description": (
            "Decoded PCMANAG match-selector with GRC-format primitives, "
            "row-interleaved 4-plane GFX records, and the first 16 entries "
            "of PAL1.BBM. IDs 0x64-0x66 are the match modes; 0x67-0x68 are "
            "auxiliary controls."
        ),
        "source": {
            "module": "PCMANAG.DAT",
            "stream_file_offset": GFX_PANEL_STREAM_FILE_OFFSET,
            "stream_file_offset_hex": f"0x{GFX_PANEL_STREAM_FILE_OFFSET:08x}",
            "stream_ds_offset": GFX_PANEL_STREAM_DS_OFFSET,
            "stream_ds_offset_hex": f"0x{GFX_PANEL_STREAM_DS_OFFSET:04x}",
            "control_table_file_offset": GFX_PANEL_CONTROL_TABLE_FILE_OFFSET,
            "control_table_file_offset_hex": (
                f"0x{GFX_PANEL_CONTROL_TABLE_FILE_OFFSET:08x}"
            ),
            "control_table_ds_offset": GFX_PANEL_CONTROL_TABLE_DS_OFFSET,
            "control_table_ds_offset_hex": (
                f"0x{GFX_PANEL_CONTROL_TABLE_DS_OFFSET:04x}"
            ),
            "panel_dimensions": [GFX_PANEL_WIDTH, GFX_PANEL_HEIGHT],
            "palette": GFX_PANEL_PALETTE_FILE,
            "font": {
                key: value
                for key, value in font.items()
                if key != "glyphs"
            },
            "font_glyph_count": len(font["glyphs"]),
            "dynamic_text": {
                "home_team_input": home_team,
                "away_team_input": away_team,
                "home_team_rendered": home_team_rendered,
                "away_team_rendered": away_team_rendered,
                "team_names_origin": (
                    "resolved from CAL94951.DBC for supplied team IDs, with "
                    "explicit name arguments taking precedence"
                    if any(team is not None for team in selected_teams)
                    else (
                        "explicit renderer input; original ACTLIG/current-match "
                        "state is absent from the archive"
                    )
                ),
                "playoff": is_playoff,
                "playoff_label_source": "PCMANAG.DAT:DS:0x0C0D",
                "team_name_draw_y": 0x5B,
                "team_name_center_x": [0xC0, 0x1C0],
                "crest_buffer": "DS:0x9ABA",
                "home_team_id": home_team_id,
                "away_team_id": away_team_id,
                "crest_draw_x": [0x10, 0x23E],
                "crest_draw_y": 0x3D,
                "crests": [
                    None
                    if team is None
                    else {
                        key: value
                        for key, value in {
                            **team,
                            "crest": {
                                crest_key: crest_value
                                for crest_key, crest_value in team[
                                    "crest"
                                ].items()
                                if crest_key not in ("pixels", "palette")
                            },
                        }.items()
                    }
                    for team in selected_teams
                ],
                "crest_status": (
                    "rendered from CAL94951.DBC/DGF using supplied team IDs"
                    if all(team is not None for team in selected_teams)
                    else "rendered for supplied team IDs; omitted side has no ID"
                    if any(team is not None for team in selected_teams)
                    else "not rendered: no runtime team IDs supplied"
                ),
            },
            "palette_entries": [
                {
                    "index": index,
                    "rgb": list(color),
                }
                for index, color in enumerate(palette)
            ],
        },
        "commands": commands,
        "header_resources": header_resources,
        "controls": controls,
        "renders": renders,
        "png": "match-mode-panel-structure.png",
        "png_dimensions": [GFX_PANEL_WIDTH, GFX_PANEL_HEIGHT],
        "png_sha256": hashlib.sha256(default_png).hexdigest(),
    }
    if output_dir is not None:
        outputs[output_dir / "match-mode-panel.json"] = (
            json.dumps(metadata, indent=2, sort_keys=True, ensure_ascii=True)
            + "\n"
        ).encode("utf-8")
    else:
        outputs.pop(Path(""), None)
    return metadata, outputs


def detect_bbm(data: bytes) -> dict[str, Any] | None:
    if len(data) < 12 or data[:4] != FORM_HEADER:
        return None
    form_type = data[8:12].decode("ascii", errors="replace")
    declared_size = struct.unpack_from(">I", data, 4)[0] + 8
    chunks: list[dict[str, Any]] = []
    width = height = planes = palette_colors = None
    position = 12
    truncated = False
    while position + 8 <= min(len(data), declared_size):
        chunk_id = data[position : position + 4].decode("ascii", errors="replace")
        chunk_size = struct.unpack_from(">I", data, position + 4)[0]
        payload_offset = position + 8
        payload_end = payload_offset + chunk_size
        if payload_end > len(data):
            truncated = True
            break
        payload = data[payload_offset:payload_end]
        chunk: dict[str, Any] = {"id": chunk_id, "bytes": chunk_size}
        if chunk_id == "BMHD" and chunk_size >= 8:
            width, height = struct.unpack_from(">2H", payload, 0)
            planes = payload[8] if chunk_size >= 9 else None
        elif chunk_id == "CMAP":
            palette_colors = chunk_size // 3
        chunks.append(chunk)
        position = payload_end + (chunk_size & 1)

    return {
        "format": "iff_form",
        "iff": {
            "recognized": form_type in ("PBM ", "ILBM"),
            "form_type": form_type,
            "declared_file_bytes": declared_size,
            "width": width,
            "height": height,
            "planes": planes,
            "palette_colors": palette_colors,
            "chunks": chunks,
            "truncated": truncated,
        },
    }


def detect_emp_emf(data: bytes, extension: str) -> dict[str, Any] | None:
    if extension not in (".emp", ".emf") or len(data) < 16:
        return None
    paragraphs = _u16(data, 8)
    words = struct.unpack_from("<8H", data, 0)
    kind = extension[1:].upper()
    return {
        "format": f"custom_{extension[1:]}",
        kind.lower(): {
            "recognized": len(data) == paragraphs * EMP_PARAGRAPH_BYTES,
            "paragraphs": paragraphs,
            "expected_file_bytes": paragraphs * EMP_PARAGRAPH_BYTES,
            "header_u16": list(words),
        },
    }


def detect_dgf(data: bytes, extension: str) -> dict[str, Any] | None:
    if extension != ".dgf":
        return None
    has_1994_header = data.startswith(DGF_COPYRIGHT_1994)
    result: dict[str, Any] = {
        "recognized": has_1994_header or len(data) >= 4,
        "copyright_header_1994": has_1994_header,
    }
    if has_1994_header and len(data) >= 40:
        result["metadata_hex"] = data[36:40].hex()
        payload_bytes = len(data) - 40
        result["equipment_block_bytes"] = DGF_EQUIPMENT_BLOCK_BYTES
        result["equipment_blocks"] = payload_bytes // DGF_EQUIPMENT_BLOCK_BYTES
        result["equipment_remainder_bytes"] = (
            payload_bytes % DGF_EQUIPMENT_BLOCK_BYTES
        )
        result["equipment_layout"] = (
            result["equipment_remainder_bytes"] == 0
        )
    return {"format": "custom_dgf", "dgf": result}


def detect_format(path: str, data: bytes) -> dict[str, Any]:
    extension = Path(path).suffix.lower()
    detector = detect_mz_pe(data)
    if detector:
        return detector
    detector = detect_voc(data)
    if detector:
        return detector
    detector = detect_bbm(data)
    if detector:
        return detector
    detector = detect_emp_emf(data, extension)
    if detector:
        return detector
    detector = detect_dgf(data, extension)
    if detector:
        return detector
    if extension == ".jpg" and data.startswith(b"\xff\xd8"):
        return {"format": "jpeg"}
    if extension == ".dbc":
        return {"format": "custom_dbc"}
    if extension == ".grc" and data.startswith(b"GFX Resource file"):
        return {"format": "custom_gfx_resource"}
    if extension == ".bin":
        return {"format": "custom_binary"}
    if extension in (".txt", ".ini", ".conf"):
        return {"format": "text"}
    return {"format": "unknown"}


def inspect_archive(
    archive: Path,
    expected_sha256: str,
    tar_program: str = "tar",
    decode_voc_dir: Path | None = None,
    decode_gfx_controls_dir: Path | None = None,
    home_team: str = "<HOME TEAM>",
    away_team: str = "<AWAY TEAM>",
    is_playoff: bool = False,
    home_team_id: int | None = None,
    away_team_id: int | None = None,
) -> dict[str, Any]:
    if not archive.is_file():
        raise ManifestError(f"Archive does not exist: {archive}")
    if shutil.which(tar_program) is None and not Path(tar_program).is_file():
        raise ManifestError(f"Archive reader not found: {tar_program}")

    archive_hash = sha256_file(archive)
    normalized_expected = expected_sha256.lower().replace(" ", "")
    if len(normalized_expected) != 64:
        raise ManifestError("Expected SHA-256 must contain exactly 64 hex digits")
    try:
        int(normalized_expected, 16)
    except ValueError as exc:
        raise ManifestError("Expected SHA-256 contains a non-hex character") from exc
    if archive_hash != normalized_expected:
        raise ManifestError(
            "Archive SHA-256 mismatch: "
            f"expected {normalized_expected}, got {archive_hash}"
        )

    members: list[dict[str, Any]] = []
    pending_voc_writes: list[tuple[Path, bytes]] = []
    voc_output_names: set[str] = set()
    research_sources: dict[str, bytes] = {}
    member_names = list_archive_members(archive, tar_program)
    duplicate_names = [
        name for name, count in Counter(member_names).items() if count > 1
    ]
    if duplicate_names:
        raise ManifestError(
            "Archive contains duplicate member names: " + ", ".join(duplicate_names)
        )

    for member_name in member_names:
        data = read_archive_member(archive, member_name, tar_program)
        detection = detect_format(member_name, data)
        member = {
            "path": member_name,
            "extension": Path(member_name).suffix,
            "bytes": len(data),
            "sha256": hashlib.sha256(data).hexdigest(),
            **detection,
        }
        if decode_voc_dir is not None and detection.get("format") == "creative_voice":
            try:
                wav_bytes, voc_metadata = decode_voc_pcm(data)
            except ManifestError as exc:
                raise ManifestError(f"{member_name}: {exc}") from exc
            output_path = voc_output_path(member_name, decode_voc_dir)
            output_key = output_path.as_posix().casefold()
            if output_key in voc_output_names:
                raise ManifestError(
                    f"VOC outputs collide on a case-insensitive filesystem: {output_path}"
                )
            voc_output_names.add(output_key)
            relative_path = Path(*PurePosixPath(member_name).with_suffix(".wav").parts)
            voc_metadata["relative_wav_path"] = relative_path.as_posix()
            member["decoded_voc"] = voc_metadata
            pending_voc_writes.append((output_path, wav_bytes))
        basename = Path(member_name).name.upper()
        if basename in (
            "PCMANAG.DAT",
            "GFX00.DAT",
            GFX_PANEL_PALETTE_FILE,
            GFX_SEASON_DBC_FILE,
            GFX_SEASON_DGF_FILE,
        ):
            if basename in research_sources:
                raise ManifestError(
                    f"Archive contains duplicate required source {basename}"
                )
            research_sources[basename] = data
        members.append(member)

    decoded_gfx_panel: dict[str, Any] | None = None
    pending_gfx_writes: dict[Path, bytes] = {}
    if decode_gfx_controls_dir is not None:
        missing = [
            name
            for name in ("PCMANAG.DAT", "GFX00.DAT", GFX_PANEL_PALETTE_FILE)
            if name not in research_sources
        ]
        if missing:
            raise ManifestError(
                "Cannot decode GFX controls; archive is missing: "
                + ", ".join(missing)
            )
        decoded_gfx_panel, panel_writes = decode_gfx_match_mode_panel(
            research_sources["PCMANAG.DAT"],
            research_sources["GFX00.DAT"],
            research_sources[GFX_PANEL_PALETTE_FILE],
            home_team=home_team,
            away_team=away_team,
            is_playoff=is_playoff,
            output_dir=decode_gfx_controls_dir,
            dbc_data=research_sources.get(GFX_SEASON_DBC_FILE),
            dgf_data=research_sources.get(GFX_SEASON_DGF_FILE),
            home_team_id=home_team_id,
            away_team_id=away_team_id,
        )
        pending_gfx_writes.update(panel_writes)

    # All VOC files are validated before any WAV is written, preventing a
    # malformed late member from leaving a partial set of debug files.
    for output_path, wav_bytes in pending_voc_writes:
        output_path.parent.mkdir(parents=True, exist_ok=True)
        temporary = output_path.with_name(output_path.name + ".tmp")
        temporary.write_bytes(wav_bytes)
        temporary.replace(output_path)
    for output_path, payload in sorted(
        pending_gfx_writes.items(), key=lambda item: item[0].as_posix()
    ):
        output_path.parent.mkdir(parents=True, exist_ok=True)
        temporary = output_path.with_name(output_path.name + ".tmp")
        temporary.write_bytes(payload)
        temporary.replace(output_path)

    extension_counts = Counter(member["extension"].lower() for member in members)
    format_counts = Counter(member["format"] for member in members)
    report = {
        "schema_version": 1,
        "archive": {
            "name": archive.name,
            "bytes": archive.stat().st_size,
            "sha256": archive_hash,
            "expected_sha256": normalized_expected,
            "hash_verified": True,
        },
        "summary": {
            "file_count": len(members),
            "expanded_bytes": sum(member["bytes"] for member in members),
            "extension_counts": dict(sorted(extension_counts.items())),
            "format_counts": dict(sorted(format_counts.items())),
        },
        "members": members,
    }
    if decoded_gfx_panel is not None:
        report["decoded_gfx_match_mode_panel"] = decoded_gfx_panel
    return report


def write_json_report(report: dict[str, Any], output: Path) -> None:
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(
        json.dumps(report, indent=2, sort_keys=True, ensure_ascii=True) + "\n",
        encoding="utf-8",
        newline="\n",
    )


def write_csv_report(report: dict[str, Any], output: Path) -> None:
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream, lineterminator="\n")
        writer.writerow(
            [
                "path",
                "extension",
                "bytes",
                "sha256",
                "format",
                "structure",
            ]
        )
        for member in report["members"]:
            structure = {
                key: value
                for key, value in member.items()
                if key not in ("path", "extension", "bytes", "sha256", "format")
            }
            writer.writerow(
                [
                    member["path"],
                    member["extension"],
                    member["bytes"],
                    member["sha256"],
                    member["format"],
                    json.dumps(structure, sort_keys=True, separators=(",", ":")),
                ]
            )


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description=(
            "Inventory and structurally inspect the PC Calcio 3 RAR without "
            "executing or redistributing its contents."
        )
    )
    parser.add_argument("archive", type=Path, help="Path to the PC Calcio 3 RAR")
    parser.add_argument(
        "--expected-sha256",
        default=KNOWN_ARCHIVE_SHA256,
        help="Expected archive SHA-256 (defaults to the supplied archive hash)",
    )
    parser.add_argument(
        "--json-out",
        type=Path,
        default=Path("research-manifest.json"),
        help="JSON report path (default: research-manifest.json)",
    )
    parser.add_argument(
        "--csv-out",
        type=Path,
        default=Path("research-manifest.csv"),
        help="CSV report path (default: research-manifest.csv)",
    )
    parser.add_argument(
        "--tar-program",
        default="tar",
        help="bsdtar-compatible archive reader (default: tar)",
    )
    parser.add_argument(
        "--decode-voc-dir",
        type=Path,
        help=(
            "Decode verified codec-0 VOC PCM blocks to WAV debug files in this "
            "directory; omitted by default"
        ),
    )
    parser.add_argument(
        "--decode-gfx-controls-dir",
        type=Path,
        help=(
            "Render the verified PCMANAG 640x480 match-selector structure "
            "and its GFX control-state metadata; omitted by default"
        ),
    )
    parser.add_argument(
        "--home-team",
        default="<HOME TEAM>",
        help="Home team name for the missing current-match state",
    )
    parser.add_argument(
        "--away-team",
        default="<AWAY TEAM>",
        help="Away team name for the missing current-match state",
    )
    parser.add_argument(
        "--home-team-id",
        type=int,
        help="Home team ID (0-based CAL94951.DBC record index)",
    )
    parser.add_argument(
        "--away-team-id",
        type=int,
        help="Away team ID (0-based CAL94951.DBC record index)",
    )
    parser.add_argument(
        "--playoff",
        action="store_true",
        help="Render the static Spareggio header",
    )
    return parser


def main(argv: Sequence[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    try:
        report = inspect_archive(
            args.archive,
            args.expected_sha256,
            args.tar_program,
            args.decode_voc_dir,
            args.decode_gfx_controls_dir,
            args.home_team,
            args.away_team,
            args.playoff,
            args.home_team_id,
            args.away_team_id,
        )
        write_json_report(report, args.json_out)
        write_csv_report(report, args.csv_out)
    except (ManifestError, UnicodeError, OSError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1

    print(
        f"Verified {report['summary']['file_count']} files "
        f"({report['summary']['expanded_bytes']} bytes); "
        f"SHA-256 {report['archive']['sha256']}"
    )
    print(f"JSON: {args.json_out}")
    print(f"CSV:  {args.csv_out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

