from __future__ import annotations

import csv
import copy
import importlib.util
import io
import json
import math
import struct
import tempfile
import unittest
import wave
import zipfile
from pathlib import Path


SCRIPT = Path(__file__).parents[1] / "tools" / "research_manifest.py"
SPEC = importlib.util.spec_from_file_location("research_manifest", SCRIPT)
assert SPEC and SPEC.loader
manifest = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(manifest)


def voc_header() -> bytearray:
    data = bytearray(26)
    data[:20] = manifest.VOC_SIGNATURE
    version = 0x010A
    identification = (0x1234 + (~version & 0xFFFF)) & 0xFFFF
    struct.pack_into("<3H", data, 20, 26, version, identification)
    return data


def voc_sound_block(pcm: bytes, time_constant: int = 0x83, codec: int = 0) -> bytes:
    payload = bytes([time_constant, codec]) + pcm
    return bytes([1]) + len(payload).to_bytes(3, "little") + payload


def _known_gfx_research_sources() -> tuple[bytearray, bytearray]:
    pcmanag = bytearray(0x371FD)
    gfx = bytearray(0x6C115)
    commands = [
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
    for index, values in enumerate(commands):
        struct.pack_into(
            "<6H",
            pcmanag,
            manifest.GFX_PANEL_STREAM_FILE_OFFSET + index * 12,
            *values,
        )
    callbacks = (0x0BCA, 0x0BD6, 0x0BE1, 0x0BEB, 0x0BF3)
    for index, spec in enumerate(manifest.GFX_PANEL_SPECS):
        struct.pack_into(
            "<12H",
            pcmanag,
            manifest.GFX_PANEL_CONTROL_TABLE_FILE_OFFSET + index * 0x18,
            spec["x"],
            spec["y"],
            spec["width"],
            spec["height"],
            spec["state_count"],
            spec["control_id"],
            spec["primary_offset"] & 0xFFFF,
            spec["primary_offset"] >> 16,
            spec["alternate_offset"] & 0xFFFF,
            spec["alternate_offset"] >> 16,
            callbacks[index],
            0x2C43,
        )
        stride = (spec["width"] + 7) // 8
        for state, offset in enumerate(
            (spec["primary_offset"], spec["alternate_offset"])
        ):
            record_size = 9 + stride * 46 * 4
            gfx[offset] = 1
            gfx[offset + 1 : offset + 3] = spec["width"].to_bytes(2, "little")
            gfx[offset + 3 : offset + 5] = (46).to_bytes(2, "little")
            gfx[offset + 5] = 4
            gfx[offset + 6 : offset + 9] = bytes([state, 0, 0])
            if record_size > 9:
                gfx[offset + 9 + index + state] = 0x80
    font_chars = "<>ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    glyphs = []
    for code in map(ord, font_chars):
        glyphs.append(
            struct.pack("<6H", code, 0, 0, 1, 8, 3) + bytes([0x80]) * 8
        )
    pcmanag[manifest.GFX_FONT_OFFSET : manifest.GFX_FONT_OFFSET + 8] = struct.pack(
        "<4H", len(glyphs), 0, 0, 8
    )
    glyph_payload = b"".join(glyphs)
    font_start = manifest.GFX_FONT_OFFSET + 0x1CC
    pcmanag[font_start : font_start + len(glyph_payload)] = glyph_payload
    for spec in manifest.GFX_PANEL_HEADER_RESOURCES:
        offset = spec["offset"]
        dimensions = {
            0x000664BE: (32, 25),
            0x00066325: (32, 25),
            0x00066657: (32, 25),
            0x0006B94C: (58, 62),
        }[offset]
        width, height = dimensions
        stride = (width + 7) // 8
        record_size = 9 + stride * height * 4
        gfx[offset] = 1
        gfx[offset + 1 : offset + 3] = width.to_bytes(2, "little")
        gfx[offset + 3 : offset + 5] = height.to_bytes(2, "little")
        gfx[offset + 5] = 4
        gfx[offset + 6 : offset + 9] = b"\0\0\0"
        if record_size > 9:
            gfx[offset + 9] = 0x80
    return pcmanag, gfx


def _known_pal1_source() -> bytes:
    cmap = bytes(
        component
        for rgb in [
            (0, 0, 0),
            (0, 0, 64),
            (0, 64, 0),
            (0, 64, 64),
            (64, 0, 0),
            (64, 0, 64),
            (64, 32, 0),
            (64, 64, 64),
            (32, 32, 32),
            (32, 32, 96),
            (32, 96, 32),
            (32, 96, 96),
            (96, 32, 32),
            (96, 32, 96),
            (96, 96, 32),
            (96, 96, 96),
        ]
        for component in rgb
    )
    payload = b"PBM " + b"CMAP" + len(cmap).to_bytes(4, "big") + cmap
    return b"FORM" + len(payload).to_bytes(4, "big") + payload


def _encode_dbc_string(value: str) -> bytes:
    raw = value.encode("cp437")
    encrypted = bytes(
        byte ^ ((index + len(raw) + 0xC0) & 0xFF)
        for index, byte in enumerate(raw)
    )
    return bytes([len(raw)]) + encrypted


def _known_actlig_source() -> tuple[bytes, bytes]:
    actlig = bytearray(manifest.ACTLIG_HEADER)
    actlig.extend(bytes(5))
    actlig.extend(bytes(315 * 4))
    for profile_id in range(manifest.ACTLIG_PROFILE_COUNT):
        fixed = bytearray(manifest.ACTLIG_PROFILE_FIXED_BYTES)
        struct.pack_into("<H", fixed, 0x30, profile_id if profile_id < 18 else 0xFFFF)
        actlig.extend(fixed)

    for team_id in range(manifest.ACTLIG_TEAM_COUNT):
        actlig.extend(struct.pack("<H", 1))
        actlig.extend(_encode_dbc_string(f"Team {team_id}"))
        if team_id == 18:
            actlig.extend(bytes(6))
        else:
            actlig.extend(_encode_dbc_string(f"Stadium {team_id}"))
            actlig.extend(_encode_dbc_string(f"Coach {team_id}"))
            actlig.extend(struct.pack("<H", team_id))
        actlig.extend(_encode_dbc_string(f"T{team_id:02d}"))
        fixed = bytearray(manifest.ACTLIG_TEAM_FIXED_BYTES)
        struct.pack_into("<H", fixed, 198, 100)
        struct.pack_into("<H", fixed, 200, 200)
        struct.pack_into("<H", fixed, 266, team_id)
        struct.pack_into("<H", fixed, 268, team_id)
        struct.pack_into("<H", fixed, 270, 1)
        struct.pack_into("<d", fixed, 210, 1_000_000 + team_id)
        struct.pack_into("<d", fixed, 218, 1_000_000 + team_id)
        struct.pack_into("<d", fixed, 226, 1_000_000 + team_id)
        struct.pack_into("<d", fixed, 288, 25_000)
        actlig.extend(fixed)
        player_count = 1
        for player_id in range(player_count):
            actlig.extend(struct.pack("<H", 2))
            actlig.extend(_encode_dbc_string(f"P{player_id}"))
            actlig.extend(_encode_dbc_string(f"Player {player_id}"))
            if team_id == 18:
                actlig.extend(_encode_dbc_string("World Club"))
            player = bytearray(manifest.ACTLIG_PLAYER_FIXED_BYTES)
            player[:4] = bytes([team_id & 0xFF, 0, 0, 1])
            player[4] = 5 + player_id
            player[5] = 0
            struct.pack_into("<d", player, 15, 5_000_000)
            player[23:27] = bytes([70, 71, 72, 73])
            actlig.extend(player)

    actlig.extend(struct.pack("<H", 0))
    actlig.extend(struct.pack("<H", 3))
    for index in range(3):
        actlig.extend(_encode_dbc_string(f"Aux {index}"))
        aux = bytearray(12)
        struct.pack_into("<d", aux, 4, 10 + index)
        actlig.extend(aux)
    for manager_id in range(manifest.ACTLIG_MANAGER_COUNT):
        actlig.extend(_encode_dbc_string("TEST" if manager_id == 0 else ""))
        manager = bytearray(24)
        struct.pack_into("<2H", manager, 0, 0 if manager_id == 0 else 0xFFFF, 0)
        actlig.extend(manager)
    liga = bytes(range(20)) + b"\0" + bytes(actlig)
    return bytes(actlig), liga


def _known_season_sources() -> tuple[bytes, bytes]:
    names = (
        ("Società Alpha Calcio", "Alpha", "ALPHA\\CALCIO"),
        ("Beta Football Club", "Beta", "BETA\\FOOTBALL"),
    )
    offsets = (0x26, 0x66B)
    resource_size = 2 + 16 * 3 + 9 + 6 * 64 * 4
    dgf = bytearray(offsets[-1] + resource_size)
    palette = bytes(
        component
        for index in range(16)
        for component in (index * 16, 255 - index * 16, index * 8)
    )
    for record_index, offset in enumerate(offsets):
        header = b"\x01" + struct.pack("<HH", 48, 64) + b"\x04\0\0\xff"
        pixels = bytearray(6 * 64 * 4)
        pixels[record_index * 6] = 0x80
        dgf[offset : offset + 2] = b"\0\x10"
        dgf[offset + 2 : offset + 50] = palette
        dgf[offset + 50 : offset + 59] = header
        dgf[offset + 59 : offset + 59 + len(pixels)] = pixels

    dbc = bytearray(48)
    dbc[:36] = manifest.DGF_COPYRIGHT_1994
    struct.pack_into("<H", dbc, 38, 300)
    struct.pack_into("<H", dbc, 42, len(names))
    for record, offset in zip(names, offsets):
        for value in record:
            dbc.extend(_encode_dbc_string(value))
        dbc.extend(struct.pack("<I", offset))
        dbc.extend(bytes(32))
    return bytes(dbc), bytes(dgf)


def _known_stadium_source() -> bytes:
    source = bytearray(48)
    source[:36] = manifest.DGF_COPYRIGHT_1994
    struct.pack_into("<H", source, 38, 300)
    struct.pack_into("<H", source, 42, 18)
    for team_id, capacity in enumerate(range(10_000, 27_001, 1_000)):
        source.extend(_encode_dbc_string(f"Club {team_id}"))
        source.extend(_encode_dbc_string(f"T{team_id}"))
        source.extend(_encode_dbc_string(f"CLUB\\{team_id}"))
        source.extend(struct.pack("<I", team_id))
        source.extend(struct.pack("<5I3H", 0, 0, 0, 0, 0, 0, 0, 1890 + team_id))
        source.extend(_encode_dbc_string(f"Stadium {team_id}"))
        source.extend(struct.pack("<II", 123, capacity))
    return bytes(source)


class FormatDetectionTests(unittest.TestCase):
    def test_detects_dos_mz_and_pe(self) -> None:
        mz = bytearray(512)
        mz[:2] = b"MZ"
        struct.pack_into("<4H", mz, 2, 256, 1, 4, 2)
        mz_result = manifest.detect_format("PROGRAM.EXE", bytes(mz))
        self.assertEqual(mz_result["format"], "dos_mz")
        self.assertEqual(mz_result["mz"]["module_image_bytes"], 256)
        self.assertEqual(mz_result["mz"]["header_bytes"], 32)

        pe = bytearray(256)
        pe[:2] = b"MZ"
        struct.pack_into("<H", pe, 2, 0)
        struct.pack_into("<H", pe, 4, 1)
        struct.pack_into("<I", pe, 0x3C, 128)
        pe[128:132] = b"PE\0\0"
        struct.pack_into("<2H3I2H", pe, 132, 0x14C, 3, 0, 0, 0, 0, 0x2002)
        pe_result = manifest.detect_format("runtime.dll", bytes(pe))
        self.assertEqual(pe_result["format"], "windows_pe")
        self.assertTrue(pe_result["pe"]["is_dll"])

    def test_detects_voc_with_sound_block(self) -> None:
        data = voc_header()
        data.extend(voc_sound_block(bytes([1, 2, 3, 4])))
        data.append(0)
        result = manifest.detect_format("SOUND.VOC", bytes(data))
        self.assertEqual(result["format"], "creative_voice")
        self.assertTrue(result["voc"]["recognized"])
        self.assertEqual(result["voc"]["blocks"][0]["codec"], 0)
        self.assertAlmostEqual(result["voc"]["blocks"][0]["sample_rate_hz"], 8000)

    def test_decodes_multiple_pcm_blocks_to_lossless_wav(self) -> None:
        data = voc_header()
        data.extend(voc_sound_block(bytes([0, 64, 128])))
        data.extend(voc_sound_block(bytes([192, 255])))
        data.append(0)

        wav_bytes, metadata = manifest.decode_voc_pcm(bytes(data))
        with wave.open(io.BytesIO(wav_bytes), "rb") as wav:
            self.assertEqual(wav.getnchannels(), 1)
            self.assertEqual(wav.getsampwidth(), 1)
            self.assertEqual(wav.getframerate(), 8000)
            self.assertEqual(wav.readframes(wav.getnframes()), bytes([0, 64, 128, 192, 255]))
        self.assertEqual(metadata["sample_bytes"], 5)
        self.assertEqual(metadata["pcm_blocks"], 2)
        self.assertEqual(metadata["wav_bytes"], len(wav_bytes))

    def test_preserves_repeat_control_metadata_without_guessing_playback(self) -> None:
        data = voc_header()
        data.extend(bytes([6, 2, 0, 0, 3, 0]))
        data.extend(voc_sound_block(bytes([17, 18])))
        data.extend(bytes([7, 0, 0, 0, 0]))

        wav_bytes, metadata = manifest.decode_voc_pcm(bytes(data))
        with wave.open(io.BytesIO(wav_bytes), "rb") as wav:
            self.assertEqual(wav.readframes(wav.getnframes()), bytes([17, 18]))
        self.assertEqual(metadata["blocks"][0]["type"], 6)
        self.assertEqual(metadata["blocks"][0]["repeat_count_raw"], 3)
        self.assertEqual(metadata["blocks"][2]["type"], 7)

    def test_rejects_truncated_voc_block(self) -> None:
        data = voc_header()
        data.extend(bytes([1, 6, 0, 0, 0x83, 0, 1, 2]))
        with self.assertRaisesRegex(manifest.ManifestError, "Truncated VOC block"):
            manifest.decode_voc_pcm(bytes(data))

    def test_rejects_invalid_voc_header_and_codec(self) -> None:
        invalid_header = voc_header()
        invalid_header[24] ^= 1
        invalid_header.extend(voc_sound_block(bytes([1])))
        invalid_header.append(0)
        with self.assertRaisesRegex(
            manifest.ManifestError, "Invalid VOC header identification"
        ):
            manifest.decode_voc_pcm(bytes(invalid_header))

        unsupported_codec = voc_header()
        unsupported_codec.extend(voc_sound_block(bytes([1]), codec=1))
        unsupported_codec.append(0)
        with self.assertRaisesRegex(
            manifest.ManifestError, "Unsupported VOC sound codec 1"
        ):
            manifest.decode_voc_pcm(bytes(unsupported_codec))

    def test_rejects_voc_bytes_after_terminator(self) -> None:
        data = voc_header()
        data.extend(voc_sound_block(bytes([128])))
        data.extend(bytes([0, 1]))
        with self.assertRaisesRegex(
            manifest.ManifestError, "bytes after the terminating block"
        ):
            manifest.decode_voc_pcm(bytes(data))

    def test_detects_bbm_palette(self) -> None:
        bmhd = bytearray(20)
        struct.pack_into(">HHhhB", bmhd, 0, 5, 7, 0, 0, 8)
        cmap = bytes(range(24))
        form_body = (
            b"PBM "
            + b"BMHD"
            + struct.pack(">I", len(bmhd))
            + bytes(bmhd)
            + b"CMAP"
            + struct.pack(">I", len(cmap))
            + cmap
        )
        data = b"FORM" + struct.pack(">I", len(form_body)) + form_body
        result = manifest.detect_format("PALETTE.BBM", data)
        self.assertEqual(result["iff"]["width"], 5)
        self.assertEqual(result["iff"]["height"], 7)
        self.assertEqual(result["iff"]["planes"], 8)
        self.assertEqual(result["iff"]["palette_colors"], 8)

    def test_detects_emp_emf_size_invariant(self) -> None:
        for extension in (".EMP", ".EMF"):
            data = bytearray(16 * 3)
            struct.pack_into("<5H", data, 0, 1, 2, 3, 4, 5)
            data[8:10] = struct.pack("<H", 3)
            result = manifest.detect_format(f"SPRITE{extension}", bytes(data))
            self.assertEqual(
                result["format"], f"custom_{extension[1:].lower()}"
            )
            self.assertTrue(result[extension[1:].lower()]["recognized"])

    def test_detects_dgf_equipment_blocks(self) -> None:
        data = (
            manifest.DGF_COPYRIGHT_1994
            + struct.pack("<I", 0x012C2D00)
            + bytes(manifest.DGF_EQUIPMENT_BLOCK_BYTES * 2)
        )
        result = manifest.detect_format("CAL1EQ00.DGF", data)
        self.assertEqual(result["format"], "custom_dgf")
        self.assertTrue(result["dgf"]["equipment_layout"])
        self.assertEqual(result["dgf"]["equipment_blocks"], 2)

    def test_parses_bounded_grc_command_stream(self) -> None:
        stream = struct.pack("<6H", 1, 2, 3, 4, 5, 6)
        stream += struct.pack("<6H", 0xFF, 0, 0, 0, 0, 0)
        commands = manifest.parse_grc_commands(stream, 0)
        self.assertEqual(len(commands), 2)
        self.assertEqual(commands[0]["opcode"], 1)
        self.assertEqual(commands[1]["opcode"], 0xFF)

    def test_decodes_row_interleaved_four_plane_gfx_record(self) -> None:
        width = 2
        height = 2
        header = b"\x01" + width.to_bytes(2, "little")
        header += height.to_bytes(2, "little") + b"\x04\x00\x00\x00"
        row_planes = bytes(
            [
                0b10000000,
                0b01000000,
                0b01000000,
                0b10000000,
                0b01000000,
                0b10000000,
                0b10000000,
                0b01000000,
            ]
        )
        resource = manifest.decode_gfx_planar_resource(header + row_planes, 0)
        self.assertEqual(resource["width"], 2)
        self.assertEqual(resource["height"], 2)
        self.assertEqual(resource["pixels"], [9, 6, 6, 9])
        self.assertEqual(resource["record_bytes"], 17)

    def test_reads_iff_palette_cmap(self) -> None:
        palette = _known_pal1_source()
        cmap = manifest.parse_iff_cmap(palette)
        self.assertEqual(len(cmap), 16)
        self.assertEqual(cmap[0], (0, 0, 0))

    def test_parses_cal94951_team_ids_and_dgf_crest_offsets(self) -> None:
        dbc, dgf = _known_season_sources()
        teams = manifest.parse_cal94951_teams(dbc, dgf)

        self.assertEqual([team["team_id"] for team in teams], [0, 1])
        self.assertEqual(
            [team["short_name"] for team in teams],
            ["Alpha", "Beta"],
        )
        self.assertEqual(teams[0]["full_name"], "Società Alpha Calcio")
        self.assertEqual(
            [team["crest"]["offset"] for team in teams],
            [0x26, 0x66B],
        )
        self.assertEqual(
            [team["crest"]["pixels"][0] for team in teams],
            [1, 2],
        )

    def test_parses_runtime_stadium_capacity_table(self) -> None:
        stadiums = manifest.parse_cal94951_stadiums(_known_stadium_source())

        self.assertEqual(len(stadiums), 18)
        self.assertEqual(stadiums[0]["team_name"], "T0")
        self.assertEqual(stadiums[0]["stadium_name"], "Stadium 0")
        self.assertEqual(stadiums[0]["capacity"], 10_000)
        self.assertEqual(stadiums[17]["capacity"], 27_000)

    def test_normalizes_formation_roles_and_foreign_limit(self) -> None:
        actlig, _ = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)
        team = state["teams"][0]
        template = team["players"][0]
        players = []
        roles = [0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 1, 2, 3]
        for player_id, role in enumerate(roles):
            player = copy.deepcopy(template)
            player["player_id"] = player_id
            player["surname"] = f"P{player_id}"
            player["full_name"] = f"Player {player_id}"
            fields = player["fixed"]["byte_fields"]
            fields[:11] = [role, int(player_id in (8, 9, 10, 13)), 0,
                           player_id + 1, 99, 0, 0, 0, 0, 0, 0]
            player["fixed"]["player_attributes"][:4] = [60 + player_id] * 4
            players.append(player)
        team["players"] = players
        team["fixed"]["lineup_words"] = [0] * 88
        normalized = manifest.normalize_pc_lineup(state, 0)
        normalized_players = normalized["teams"][0]["players"]
        starters = [
            player for player in normalized_players
            if 1 <= int(player["fixed"]["byte_fields"][4]) <= 11
        ]

        self.assertEqual(
            sorted(int(player["fixed"]["byte_fields"][4]) for player in starters),
            list(range(1, 12)),
        )
        self.assertEqual(
            manifest._pc_player_role(
                next(
                    player for player in starters
                    if player["fixed"]["byte_fields"][4] == 1
                )
            ),
            0,
        )
        self.assertLessEqual(
            sum(manifest._pc_player_foreign(player) for player in starters), 3
        )
        self.assertTrue(
            all(player["fixed"]["byte_fields"][4] >= 17 for player in normalized_players[11:])
            or any(player["fixed"]["byte_fields"][4] in range(12, 17) for player in normalized_players[11:])
        )
        normalized["bytes"] = None
        serialized = manifest.serialize_pc_actlig(normalized)
        reparsed = manifest.parse_pc_actlig(serialized)
        self.assertEqual(
            reparsed["teams"][0]["players"][0]["fixed"]["byte_fields"][4], 1
        )

    def test_rejects_invalid_formation_swaps(self) -> None:
        actlig, _ = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)
        team = state["teams"][0]
        template = team["players"][0]
        players = []
        for player_id in range(11):
            player = copy.deepcopy(template)
            player["player_id"] = player_id
            player["fixed"]["byte_fields"][:5] = [
                0 if player_id == 0 else 1,
                0,
                0,
                player_id + 1,
                player_id + 1,
            ]
            players.append(player)
        team["players"] = players

        with self.assertRaisesRegex(manifest.ManifestError, "goalkeeper"):
            manifest.swap_pc_lineup_players(state, 0, 0, 1)
        with self.assertRaisesRegex(manifest.ManifestError, "invalid player"):
            manifest.swap_pc_lineup_players(state, 0, 0, 99)

    def test_applies_all_original_base_and_custom_tactics_losslessly(self) -> None:
        actlig, _ = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)
        original = list(state["teams"][0]["fixed"]["lineup_words"])

        self.assertEqual(len(manifest.PC_TACTIC_PRESETS), 6)
        for tactic, matrix in manifest.PC_TACTIC_PRESETS.items():
            applied = manifest.apply_pc_tactic(state, 0, tactic)
            self.assertEqual(applied["teams"][0]["fixed"]["lineup_words"], list(matrix))
            self.assertEqual(state["teams"][0]["fixed"]["lineup_words"], original)
            serialized = manifest.serialize_pc_actlig(applied)
            reparsed = manifest.parse_pc_actlig(serialized)
            self.assertEqual(
                reparsed["teams"][0]["fixed"]["lineup_words"], list(matrix)
            )

        custom = list(reversed(range(16))) * 5 + list(reversed(range(8)))
        customized = manifest.apply_pc_custom_tactic(state, 0, custom)
        self.assertEqual(
            customized["teams"][0]["fixed"]["lineup_words"], custom
        )
        with self.assertRaisesRegex(manifest.ManifestError, "88 words"):
            manifest.apply_pc_custom_tactic(state, 0, custom[:-1])
        with self.assertRaisesRegex(manifest.ManifestError, "0..15"):
            manifest.apply_pc_custom_tactic(state, 0, [16] + custom[1:])
        with self.assertRaisesRegex(manifest.ManifestError, "Unknown"):
            manifest.apply_pc_tactic(state, 0, "4-2-4")

        tactic_file = {
            "format": "pc_calcio_custom_tactic",
            "bytes": 230,
            "name_raw_hex": (b"MY TACTIC" + bytes(15)).hex(),
            "metadata_raw_hex": bytes(range(16)).hex(),
            "timestamp_raw_hex": bytes(range(14)).hex(),
            "lineup_words": custom,
        }
        encoded = manifest.serialize_pc_tactic_file(tactic_file)
        parsed = manifest.parse_pc_tactic_file(encoded)
        self.assertEqual(encoded[0], ord("M") ^ 0x6A)
        self.assertEqual(parsed["name_raw_hex"], tactic_file["name_raw_hex"])
        self.assertEqual(parsed["lineup_words"], custom)
        self.assertEqual(manifest.serialize_pc_tactic_file(parsed), encoded)
        applied_file = manifest.apply_pc_tactic_file(state, 0, parsed)
        self.assertEqual(
            applied_file["teams"][0]["fixed"]["lineup_words"], custom
        )
        with self.assertRaisesRegex(manifest.ManifestError, "230 bytes"):
            manifest.parse_pc_tactic_file(encoded[:-1])

    def test_applies_price_credit_and_transfer_mutations_atomically(self) -> None:
        actlig, _ = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)
        state["teams"][0]["fixed"]["double_fields"]["team_0xf8"] = 2_000_000_000.0
        state["teams"][0]["fixed"]["double_fields"]["team_0x100"] = 2_000_000_000.0
        state["teams"][0]["fixed"]["double_fields"]["team_0x110"] = 100_000_000.0
        state["teams"][0]["fixed"]["double_fields"]["team_0x148"] = 0.0
        state["teams"][0]["fixed"]["double_fields"]["team_0x158"] = 0.0
        state["teams"][1]["fixed"]["double_fields"]["team_0x100"] = 1_000_000_000.0
        state["teams"][1]["fixed"]["double_fields"]["team_0x148"] = 0.0
        state["teams"][1]["fixed"]["double_fields"]["team_0x158"] = 0.0
        manifest._sync_actlig_team_raw(state["teams"][0])
        manifest._sync_actlig_team_raw(state["teams"][1])

        priced = manifest.adjust_pc_ticket_prices(
            state, 0, 45_000.0, 4_000_000.0
        )
        self.assertEqual(
            priced["teams"][0]["fixed"]["double_fields"]["team_0x140"], 45_000.0
        )
        with self.assertRaisesRegex(manifest.ManifestError, "5000 steps"):
            manifest.adjust_pc_ticket_prices(state, 0, 44_000.0, 4_000_000.0)

        credited = manifest.apply_pc_credit_decision(
            priced, 0, borrowed=800_000_000.0, repayment_weeks=4
        )
        self.assertEqual(
            credited["teams"][0]["fixed"]["double_fields"]["team_0x110"],
            900_000_000.0,
        )
        self.assertEqual(
            credited["teams"][0]["fixed"]["word_fields"]["team_0x162"], 4
        )
        with self.assertRaisesRegex(manifest.ManifestError, "borrowing limit"):
            manifest.apply_pc_credit_decision(state, 0, borrowed=1_000_000_000.0)

        player = copy.deepcopy(state["teams"][1]["players"][0])
        player["player_id"] = 1
        player["fixed"]["byte_fields"][2] = 1
        player["fixed"]["byte_fields"][4] = 2
        state["teams"][1]["players"].append(player)
        transferred = manifest.transfer_pc_player(
            state, 1, 0, 0, 500_000_000.0
        )
        self.assertEqual(len(state["teams"][1]["players"]), 2)
        self.assertEqual(len(transferred["teams"][1]["players"]), 1)
        self.assertEqual(len(transferred["teams"][0]["players"]), 2)
        self.assertEqual(
            transferred["teams"][0]["players"][-1]["fixed"]["byte_fields"][2], 0
        )
        self.assertEqual(
            transferred["teams"][1]["fixed"]["double_fields"]["team_0x100"],
            1_500_000_000.0,
        )
        self.assertEqual(
            transferred["teams"][0]["fixed"]["double_fields"]["team_0x158"],
            500_000_000.0,
        )
        transferred["bytes"] = None
        reparsed = manifest.parse_pc_actlig(manifest.serialize_pc_actlig(transferred))
        self.assertEqual(len(reparsed["teams"][0]["players"]), 2)
        self.assertEqual(
            reparsed["teams"][0]["fixed"]["double_fields"]["team_0x100"],
            1_500_000_000.0,
        )

    def test_adjusts_training_focus_with_original_bounds(self) -> None:
        actlig, _ = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)
        team = state["teams"][0]
        for name in ("team_0xf0", "team_0xf2", "team_0xf4"):
            team["fixed"]["word_fields"][name] = 25
        manifest._sync_actlig_team_raw(team)

        trained = manifest.adjust_pc_training_focus(
            state, 0, "defense", 1
        )
        self.assertEqual(
            trained["teams"][0]["fixed"]["word_fields"]["team_0xf0"], 26
        )
        self.assertEqual(state["teams"][0]["fixed"]["word_fields"]["team_0xf0"], 25)
        for name in ("team_0xf0", "team_0xf2", "team_0xf4"):
            team["fixed"]["word_fields"][name] = 43
        manifest._sync_actlig_team_raw(team)
        with self.assertRaisesRegex(manifest.ManifestError, "12..43"):
            manifest.adjust_pc_training_focus(state, 0, "defense", 1)
        with self.assertRaisesRegex(manifest.ManifestError, "direction"):
            manifest.adjust_pc_training_focus(state, 0, "defense", 2)

    def test_prepares_and_resolves_top_two_playoff_without_season_guessing(
        self,
    ) -> None:
        actlig, _ = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)
        state["controls"][1] = 34
        rotation = list(range(18))
        rounds = []
        for _ in range(17):
            rounds.append(
                [(rotation[index], rotation[-index - 1]) for index in range(9)]
            )
            rotation = [rotation[0], rotation[-1], *rotation[1:-1]]
        rounds += [[(team_b, team_a) for team_a, team_b in round_] for round_ in rounds]
        for round_index, round_ in enumerate(rounds):
            for fixture_index, (team_a, team_b) in enumerate(round_):
                fixture = state["schedule_records"][round_index * 9 + fixture_index]
                fixture["team_a_id"] = team_a
                fixture["team_b_id"] = team_b
        for fixture in state["schedule_records"][:34 * 9]:
            team_a = int(fixture["team_a_id"])
            team_b = int(fixture["team_b_id"])
            fixture["score_a"] = 0
            fixture["score_b"] = 0
            fixture["played"] = True
            if 0 in (team_a, team_b) and 1 in (team_a, team_b):
                continue
            if team_a == 0:
                fixture["score_a"] = 1
            elif team_b == 0:
                fixture["score_b"] = 1
            elif team_a == 1:
                fixture["score_a"] = 1
            elif team_b == 1:
                fixture["score_b"] = 1
        for fixture in state["schedule_records"][34 * 9:]:
            fixture.update({"score_a": None, "score_b": None, "played": False})

        status = manifest.pc_season_status(state)
        self.assertEqual(status["status"], "playoff_required")
        prepared = manifest.prepare_pc_season_playoff(state)
        playoff = prepared["schedule_records"][34 * 9]
        self.assertEqual(
            {playoff["team_a_id"], playoff["team_b_id"]}, {0, 1}
        )
        result = {
            "schedule_index": 34 * 9,
            "team_a_id": playoff["team_a_id"],
            "team_b_id": playoff["team_b_id"],
            "score_a": 2,
            "score_b": 1,
            "disciplinary_events": [],
            "injury_events": [],
        }
        completed = manifest.apply_pc_result(prepared, result)
        outcome = manifest.pc_season_status(completed)
        self.assertEqual(outcome["status"], "complete")
        self.assertEqual(outcome["champion_team_id"], playoff["team_a_id"])

        drawn_result = dict(result, score_a=0, score_b=0)
        drawn = manifest.apply_pc_result(prepared, drawn_result)
        drawn_outcome = manifest.pc_season_status(drawn)
        self.assertEqual(drawn_outcome["status"], "complete")
        self.assertEqual(drawn_outcome["champion_team_id"], playoff["team_a_id"])
        self.assertEqual(
            drawn_outcome["resolution"], "first_team_wins_penalties_5_4"
        )
        next_season = manifest.start_pc_next_season(drawn)
        self.assertEqual(next_season["controls"][1], 0)
        self.assertTrue(
            all(
                record["score_a"] is None and record["score_b"] is None
                for record in next_season["schedule_records"]
            )
        )
        self.assertEqual(
            len(next_season["teams"][0]["players"]),
            len(drawn["teams"][0]["players"]),
        )

    def test_purchase_offer_rules_transfer_once_and_generate_news(self) -> None:
        actlig, _ = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)
        buyer = state["teams"][0]
        buyer["fixed"]["double_fields"]["team_0x100"] = 2_000_000.0
        manifest._sync_actlig_team_raw(buyer)

        purchased = manifest.purchase_pc_player_offer(
            state, 1, 0, 0, 500_000.0, 400_000.0
        )
        self.assertEqual(len(purchased["teams"][0]["players"]), 2)
        self.assertEqual(len(purchased["teams"][1]["players"]), 0)
        with self.assertRaisesRegex(manifest.ManifestError, "one purchase"):
            manifest.purchase_pc_player_offer(
                state, 1, 0, 0, 500_000.0, 400_000.0, purchases_this_round=1
            )
        with self.assertRaisesRegex(manifest.ManifestError, "asking price"):
            manifest.purchase_pc_player_offer(
                state, 1, 0, 0, 300_000.0, 400_000.0
            )
        rejected = manifest.resolve_pc_sale_offer(
            state, 1, 0, 0, 500_000.0, False
        )
        self.assertEqual(len(rejected["teams"][1]["players"]), 1)

        records = manifest.append_pc_news_event(
            [], 4, 2, 1, 0, "Offerta accettata", 500_000.0
        )
        records = manifest.append_pc_news_event(
            records, 4, 7, 0, 18, "Infortunio"
        )
        self.assertEqual(manifest.filter_pc_news_events(records, "market"), records[:1])
        self.assertEqual(manifest.filter_pc_news_events(records, "match"), records[1:])
        encoded = manifest.serialize_pc_news_records(records)
        decoded = manifest.parse_pc_news_records(encoded)
        self.assertEqual(decoded[0]["event_name"], "offer_accepted")
        self.assertEqual(decoded[0]["amount"], 500_000.0)
        self.assertEqual(len(manifest.prune_pc_news_events(records, 8)), 0)

        generated = manifest.generate_pc_ai_sale_offers(state, 1234)
        self.assertGreaterEqual(len(generated["offers"]), 0)
        self.assertTrue(all(offer["seller_team_id"] != 0 for offer in generated["offers"]))
        self.assertTrue(
            all(
                0 <= offer["player_id"]
                < len(state["teams"][offer["seller_team_id"]]["players"])
                for offer in generated["offers"]
            )
        )
        self.assertLessEqual(len(generated["offers"]), 20)
        with self.assertRaisesRegex(manifest.ManifestError, "0..20"):
            manifest.generate_pc_ai_sale_offers(state, 1234, 21)

    def test_parses_original_jornad_and_ggoles_formats(self) -> None:
        repository = Path(__file__).parents[1]
        jornad_path = (
            repository / ".analysis" / "original" / "CALCIO3" / "JORNAD1.DBC"
        )
        if jornad_path.exists():
            data = jornad_path.read_bytes()
            parsed = manifest.parse_pc_jornad(data)
            self.assertEqual(parsed["header"], 0)
            self.assertEqual(len(parsed["rounds"]), 34)
            self.assertEqual(parsed["rounds"][0]["fixtures"][0]["team_a_id"], 15)
            self.assertEqual(parsed["rounds"][-1]["marker"], 99)
            self.assertEqual(manifest.serialize_pc_jornad(parsed), data)

        goals = {
            "goal_events": [
                {"side": "a", "player_id": 7, "minute": 12},
                {"side": "b", "player_id": 9, "minute": 81},
            ]
        }
        encoded = manifest.serialize_pc_ggoles(goals)
        parsed_goals = manifest.parse_pc_ggoles(encoded)
        self.assertEqual(parsed_goals["format"], "pc_calcio_ggoles")
        self.assertEqual([event["minute"] for event in parsed_goals["events"]], [12, 81])

    def test_differential_original_result_code_matches_native_model(self) -> None:
        repository = Path(__file__).parents[1]
        executable_path = (
            repository / ".analysis" / "original" / "CALCIO3" / "PCMANAG.DAT"
        )
        actlig_path = (
            repository
            / ".analysis"
            / "result-only-run"
            / "game"
            / "ACTLIG.DAT"
        )
        if not executable_path.exists() or not actlig_path.exists():
            self.skipTest("original differential fixtures are not present")
        oracle_spec = importlib.util.spec_from_file_location(
            "original_pc_result_oracle",
            repository / "tools" / "original_pc_result_oracle.py",
        )
        assert oracle_spec and oracle_spec.loader
        try:
            oracle = importlib.util.module_from_spec(oracle_spec)
            oracle_spec.loader.exec_module(oracle)
        except ModuleNotFoundError as exc:
            if exc.name == "unicorn":
                self.skipTest("unicorn is not installed")
            raise

        state = manifest.parse_pc_actlig(actlig_path.read_bytes())
        native = manifest.simulate_pc_result(state, 3, 1234)
        original = oracle.execute_original_pc_result(
            executable_path.read_bytes(), state, 3, 1234
        )

        self.assertEqual(
            (original["score_a"], original["score_b"]),
            (native["score_a"], native["score_b"]),
        )
        self.assertEqual(original["final_seed"], native["final_seed"])
        self.assertEqual(
            [
                (event["side"], event["player_id"], event["minute"])
                for event in original["goal_events"]
            ],
            [
                (
                    0 if event["side"] == "a" else 1,
                    event["player_id"],
                    event["minute"],
                )
                for event in native["goal_events"]
            ],
        )
        self.assertEqual(
            original["disciplinary_events"],
            [
                {
                    "team_id": event["team_id"],
                    "player_id": event["player_id"],
                    "discipline_code": event["discipline_code"],
                    "minute": event["minute"],
                }
                for event in native["disciplinary_events"]
            ],
        )
        self.assertEqual(
            original["injury_events"],
            [
                {
                    "team_id": event["team_id"],
                    "player_id": event["player_id"],
                    "duration_rounds": event["duration_rounds"],
                    "round_index": event["round_index"],
                }
                for event in native["injury_events"]
            ],
        )

    def test_differential_original_complete_round_matches_native_state(
        self,
    ) -> None:
        repository = Path(__file__).parents[1]
        executable_path = (
            repository / ".analysis" / "original" / "CALCIO3" / "PCMANAG.DAT"
        )
        actlig_path = (
            repository
            / ".analysis"
            / "result-only-run"
            / "game"
            / "ACTLIG.DAT"
        )
        dbc_path = repository / ".analysis" / "original" / "CALCIO3" / "CAL94951.DBC"
        if (
            not executable_path.exists()
            or not actlig_path.exists()
            or not dbc_path.exists()
        ):
            self.skipTest("original differential fixtures are not present")
        oracle_spec = importlib.util.spec_from_file_location(
            "original_pc_result_oracle_round",
            repository / "tools" / "original_pc_result_oracle.py",
        )
        assert oracle_spec and oracle_spec.loader
        try:
            oracle = importlib.util.module_from_spec(oracle_spec)
            oracle_spec.loader.exec_module(oracle)
        except ModuleNotFoundError as exc:
            if exc.name == "unicorn":
                self.skipTest("unicorn is not installed")
            raise

        state = manifest.parse_pc_actlig(actlig_path.read_bytes())
        capacities = {
            team_id: stadium["capacity"]
            for team_id, stadium in manifest.parse_cal94951_stadiums(
                dbc_path.read_bytes()
            ).items()
        }
        completed = oracle.complete_original_round(
            executable_path.read_bytes(), state, 1234, capacities
        )
        self.assertEqual(completed["completed_round"], 1)
        self.assertEqual(completed["next_round_index"], 1)
        self.assertEqual(len(completed["results"]), 6)
        serialized = manifest.serialize_pc_actlig(completed["state"])
        self.assertEqual(len(serialized), len(actlig_path.read_bytes()))
        reparsed = manifest.parse_pc_actlig(serialized)
        self.assertTrue(
            all(record["played"] for record in reparsed["schedule_records"][:9])
        )
        self.assertEqual(reparsed["controls"][1], 1)

    def test_differential_original_34_round_season_matches_native_state(
        self,
    ) -> None:
        repository = Path(__file__).parents[1]
        executable_path = (
            repository / ".analysis" / "original" / "CALCIO3" / "PCMANAG.DAT"
        )
        actlig_path = (
            repository / ".analysis" / "result-only-run" / "game" / "ACTLIG.DAT"
        )
        dbc_path = repository / ".analysis" / "original" / "CALCIO3" / "CAL94951.DBC"
        if (
            not executable_path.exists()
            or not actlig_path.exists()
            or not dbc_path.exists()
        ):
            self.skipTest("original season fixtures are not present")
        oracle_spec = importlib.util.spec_from_file_location(
            "original_pc_result_oracle_season",
            repository / "tools" / "original_pc_result_oracle.py",
        )
        assert oracle_spec and oracle_spec.loader
        try:
            oracle = importlib.util.module_from_spec(oracle_spec)
            oracle_spec.loader.exec_module(oracle)
        except ModuleNotFoundError as exc:
            if exc.name == "unicorn":
                self.skipTest("unicorn is not installed")
            raise

        state = manifest.parse_pc_actlig(actlig_path.read_bytes())
        capacities = {
            team_id: stadium["capacity"]
            for team_id, stadium in manifest.parse_cal94951_stadiums(
                dbc_path.read_bytes()
            ).items()
        }
        seed = 1234
        executable = executable_path.read_bytes()
        while state["controls"][1] < 34:
            completed = oracle.complete_original_round(
                executable, state, seed, capacities
            )
            state = completed["state"]
            seed = completed["final_seed"]

        season_status = manifest.pc_season_status(state)
        self.assertEqual(season_status["status"], "complete")
        self.assertEqual(season_status["champion_team_id"], 0)
        self.assertTrue(
            all(record["played"] for record in state["schedule_records"][:306])
        )
        self.assertEqual(seed, 2_350_775_321)
        self.assertEqual(len(manifest.serialize_pc_actlig(state)), 33_450)

    def test_round_trips_goals_report_records(self) -> None:
        result = {
            "goal_events": [
                {"side": "a", "player_id": 19, "minute": 37},
                {"side": 1, "player_id": 13, "minute": 42},
            ]
        }

        serialized = manifest.serialize_pc_goals(result)
        parsed = manifest.parse_pc_goals(serialized)

        self.assertEqual(
            serialized, struct.pack("<6H", 0, 19, 37, 1, 13, 42)
        )
        self.assertEqual(
            [
                (event["side"], event["player_id"], event["minute"])
                for event in parsed["events"]
            ],
            [("a", 19, 37), ("b", 13, 42)],
        )
        with self.assertRaisesRegex(manifest.ManifestError, "6-byte"):
            manifest.parse_pc_goals(serialized[:-1])

    def test_round_trips_comfile_handoff_envelope(self) -> None:
        repository = Path(__file__).parents[1]
        source_path = (
            repository
            / ".analysis"
            / "reference-run-pc-calcio-3"
            / "captures"
            / "COMFILE.manager-handoff.dat"
        )
        if not source_path.exists():
            self.skipTest("preserved COMFILE fixture is not present")
        source = source_path.read_bytes()

        parsed = manifest.parse_pc_comfile(source)
        self.assertEqual(parsed["payload_bytes"], len(source) - 149)
        self.assertEqual(manifest.serialize_pc_comfile(parsed), source)

    def test_parses_actlig_and_liga_record_framing(self) -> None:
        actlig, liga = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)

        self.assertEqual(len(state["teams"]), manifest.ACTLIG_TEAM_COUNT)
        self.assertEqual(len(state["profiles"]), manifest.ACTLIG_PROFILE_COUNT)
        self.assertEqual(len(state["managers"]), manifest.ACTLIG_MANAGER_COUNT)
        self.assertEqual(state["teams"][0]["short_name"], "Team 0")
        self.assertEqual(state["teams"][0]["players"][0]["surname"], "P0")
        self.assertEqual(
            state["teams"][0]["players"][0]["fixed"]["player_0x17"],
            5_000_000,
        )
        self.assertEqual(state["managers"][0]["name"], "TEST")
        self.assertEqual(state["managers"][1]["name"], "")
        self.assertEqual(manifest.serialize_pc_actlig(state), actlig)

        slot = manifest.parse_pc_liga(liga)
        self.assertEqual(slot["prefix_hex"], bytes(range(20)).hex() + "00")
        self.assertEqual(slot["state"]["teams"][18]["short_name"], "Team 18")
        self.assertEqual(slot["state"]["auxiliary_records"][1]["name"], "Aux 1")
        self.assertEqual(manifest.serialize_pc_liga(slot), liga)

    def test_simulates_direct_result_and_goal_events_deterministically(
        self,
    ) -> None:
        actlig, _ = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)
        state["schedule_records"][3].update(
            {
                "team_a_id": 0,
                "team_b_id": 1,
                "score_a": None,
                "score_b": None,
                "played": False,
            }
        )

        result = manifest.simulate_pc_result(state, 3, 1234)
        repeated = manifest.simulate_pc_result(state, 3, 1234)

        self.assertEqual(result, repeated)
        self.assertEqual(result["score_a"], 3)
        self.assertEqual(result["score_b"], 2)
        self.assertEqual(result["final_seed"], 172834561)
        self.assertEqual(
            [(event["side"], event["minute"]) for event in result["goal_events"]],
            [("a", 32), ("a", 40), ("a", 55), ("b", 39), ("b", 47)],
        )
        self.assertEqual(
            [
                (event["team_id"], event["discipline_code"])
                for event in result["disciplinary_events"]
            ],
            [(0, 1), (0, 1), (1, 1), (1, 1)],
        )
        self.assertEqual(
            [
                (event["team_id"], event["duration_rounds"])
                for event in result["injury_events"]
            ],
            [(0, 6)],
        )

        applied = manifest.apply_pc_result(state, result)
        self.assertFalse(state["schedule_records"][3]["played"])
        self.assertTrue(applied["schedule_records"][3]["played"])
        self.assertEqual(applied["schedule_records"][3]["score_a"], 3)
        self.assertEqual(applied["schedule_records"][3]["score_b"], 2)
        self.assertEqual(
            applied["teams"][0]["players"][0]["fixed"]["byte_fields"][5],
            1,
        )
        self.assertEqual(
            applied["teams"][0]["players"][0]["fixed"]["byte_fields"][7],
            6,
        )
        self.assertEqual(
            applied["teams"][0]["players"][0]["fixed"]["byte_fields"][8],
            2,
        )
        self.assertEqual(
            bytearray.fromhex(
                applied["teams"][0]["players"][0]["fixed"]["raw_hex"]
            )[5],
            1,
        )
        self.assertEqual(
            applied["global_dwords"][3],
            int(applied["schedule_records"][3]["packed_hex"], 16),
        )
        serialized = manifest.serialize_pc_actlig(applied)
        self.assertEqual(len(serialized), len(actlig))
        reparsed = manifest.parse_pc_actlig(serialized)
        self.assertTrue(reparsed["schedule_records"][3]["played"])
        self.assertEqual(
            reparsed["teams"][0]["players"][0]["fixed"]["byte_fields"][5:9],
            [1, 0, 6, 2],
        )
        with self.assertRaisesRegex(manifest.ManifestError, "already played"):
            manifest.simulate_pc_result(state, 0, 1234)

    def test_rejects_result_payloads_that_do_not_match_schedule(self) -> None:
        actlig, _ = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)
        state["schedule_records"][3].update(
            {
                "team_a_id": 0,
                "team_b_id": 1,
                "score_a": None,
                "score_b": None,
                "played": False,
            }
        )
        result = manifest.simulate_pc_result(state, 3, 1234)
        result["team_b_id"] = 2

        with self.assertRaisesRegex(manifest.ManifestError, "does not match"):
            manifest.apply_pc_result(state, result)

        result["team_b_id"] = 1
        result["score_a"] = 0xFF
        with self.assertRaisesRegex(manifest.ManifestError, "0..254"):
            manifest.apply_pc_result(state, result)

    def test_calculates_standings_and_advances_completed_round(self) -> None:
        actlig, _ = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)
        pairs = [(0, 1), (2, 3), (4, 5), (6, 7), (8, 9), (10, 11),
                 (12, 13), (14, 15), (16, 17)]
        scores = [(2, 1), (0, 0), (1, 3), (0, 0), (0, 0), (0, 0),
                  (0, 0), (0, 0), (0, 0)]
        for index, ((team_a, team_b), (score_a, score_b)) in enumerate(
            zip(pairs, scores)
        ):
            state["schedule_records"][index].update(
                {
                    "team_a_id": team_a,
                    "team_b_id": team_b,
                    "score_a": score_a if index < 8 else None,
                    "score_b": score_b if index < 8 else None,
                    "played": index < 8,
                }
            )
        state["teams"][0]["players"][0]["fixed"]["byte_fields"][8] = 5

        standings = manifest.calculate_pc_standings(state, 0)
        self.assertTrue(all(row["played"] == 0 for row in standings))

        result = {
            "schedule_index": 8,
            "team_a_id": 16,
            "team_b_id": 17,
            "score_a": 0,
            "score_b": 0,
            "disciplinary_events": [],
            "injury_events": [],
        }
        applied = manifest.apply_pc_result(state, result)
        self.assertEqual(applied["controls"][1], 1)
        standings = manifest.calculate_pc_standings(applied)
        by_team = {row["team_id"]: row for row in standings}
        self.assertEqual(by_team[0]["points"], 3)
        self.assertEqual(by_team[0]["wins"], 1)
        self.assertEqual(by_team[2]["draws"], 1)
        self.assertEqual(by_team[5]["goal_difference"], 2)
        self.assertLess(by_team[5]["position"], by_team[0]["position"])
        self.assertEqual(
            applied["teams"][0]["players"][0]["fixed"]["byte_fields"][5], 4
        )
        self.assertEqual(
            applied["teams"][0]["players"][0]["fixed"]["byte_fields"][6], 0
        )
        self.assertEqual(
            applied["teams"][0]["players"][0]["fixed"]["byte_fields"][7], 1
        )
        self.assertEqual(
            applied["teams"][0]["players"][0]["fixed"]["byte_fields"][8], 0
        )
        for row in standings:
            fixed = applied["teams"][row["team_id"]]["fixed"]
            self.assertEqual(
                fixed["word_fields"]["team_0x12"], row["position"]
            )
            raw = bytes.fromhex(fixed["raw_hex"])
            self.assertEqual(struct.unpack_from("<H", raw, 266)[0], row["position"])
        self.assertEqual(state["controls"][1], 0)
        reparsed = manifest.parse_pc_actlig(manifest.serialize_pc_actlig(applied))
        self.assertEqual(reparsed["controls"][1], 1)

        recovering = manifest.parse_pc_actlig(actlig)
        fields = recovering["teams"][0]["players"][0]["fixed"]["byte_fields"]
        fields[5:8] = [1, 0, 1]
        manifest._recover_pc_player_statuses(recovering, 1)
        self.assertEqual(fields[5], 0)

    def test_applies_original_match_finance_formula(self) -> None:
        actlig, _ = _known_actlig_source()
        state = manifest.parse_pc_actlig(actlig)
        fixture = state["schedule_records"][0]
        fixture.update(
            {
                "team_a_id": 0,
                "team_b_id": 1,
                "score_a": 2,
                "score_b": 0,
                "played": True,
            }
        )
        state["teams"][0]["selector"] = 0
        state["teams"][1]["selector"] = 0xFF
        team = state["teams"][0]
        team["fixed"]["word_fields"]["team_0x12"] = 0
        team["fixed"]["word_fields"]["team_0x162"] = 1
        team["fixed"]["word_fields"]["team_0x168"] = 0
        team["fixed"]["double_fields"].update(
            {
                "team_0xf8": 1_000_000.0,
                "team_0x100": 1_000_000.0,
                "team_0x108": 0.0,
                "team_0x110": 0.0,
                "team_0x118": 0.0,
                "team_0x120": 0.0,
                "team_0x128": 1_000_000.0,
                "team_0x130": 0.0,
                "team_0x138": 0.0,
                "team_0x140": 25_000.0,
                "team_0x148": 0.0,
                "team_0x150": 0.0,
                "team_0x158": 0.0,
            }
        )

        finance = manifest.calculate_pc_match_finance(state, 0, 0, 80_000)
        expected_expense = math.sqrt(math.sqrt(1_000.0)) * 217.0 * 80_000.0
        self.assertEqual(finance["ticket_percentage"], 100.0)
        self.assertEqual(finance["ticket_revenue"], 2_000_000_000.0)
        self.assertEqual(finance["subscription_percentage"], 100.0)
        self.assertEqual(finance["subscription_revenue"], 30_000_000.0)
        self.assertEqual(finance["round_bonus"], 850_000_000.0)
        self.assertAlmostEqual(finance["operating_expense"], expected_expense)
        self.assertAlmostEqual(
            finance["cash_delta"],
            2_880_000_000.0 - expected_expense,
        )

        fixture.update({"score_a": None, "score_b": None, "played": False})
        result = {
            "schedule_index": 0,
            "team_a_id": 0,
            "team_b_id": 1,
            "score_a": 2,
            "score_b": 0,
            "disciplinary_events": [],
            "injury_events": [],
        }
        applied = manifest.apply_pc_result(state, result, {0: 80_000})
        doubles = applied["teams"][0]["fixed"]["double_fields"]
        self.assertEqual(doubles["team_0x108"], 1_000_000.0)
        self.assertAlmostEqual(doubles["team_0x100"], finance["cash_delta"] + 1_000_000.0)
        reparsed = manifest.parse_pc_actlig(manifest.serialize_pc_actlig(applied))
        self.assertAlmostEqual(
            reparsed["teams"][0]["fixed"]["double_fields"]["team_0x100"],
            doubles["team_0x100"],
        )

    def test_rejects_truncated_or_wrong_actlig_header(self) -> None:
        actlig, _ = _known_actlig_source()
        with self.assertRaisesRegex(manifest.ManifestError, "researched"):
            manifest.parse_pc_actlig(b"not-actlig")
        with self.assertRaisesRegex(manifest.ManifestError, "ACTLIG"):
            manifest.parse_pc_actlig(actlig[:-100])

    def test_parses_embedded_font_and_measures_text(self) -> None:
        pcmanag, _ = _known_gfx_research_sources()
        font = manifest.parse_pc_font(
            bytes(pcmanag), manifest.GFX_FONT_OFFSET
        )
        self.assertEqual(font["count"], len(font["glyphs"]))
        self.assertEqual(
            manifest.measure_pc_font_text(font, "HOME TEAM"),
            28,
        )

    def test_rejects_invalid_grc_opcode_and_missing_terminator(self) -> None:
        with self.assertRaisesRegex(manifest.ManifestError, "Invalid GRC drawing opcode"):
            manifest.parse_grc_commands(
                struct.pack("<6H", 11, 0, 0, 0, 0, 0), 0
            )
        with self.assertRaisesRegex(
            manifest.ManifestError, "missing its 0xff terminator"
        ):
            manifest.parse_grc_commands(
                struct.pack("<6H", 1, 0, 0, 0, 0, 0), 0
            )

    def test_decodes_complete_match_mode_panel_structure(self) -> None:
        pcmanag, gfx = _known_gfx_research_sources()
        panel, outputs = manifest.decode_gfx_match_mode_panel(
            bytes(pcmanag),
            bytes(gfx),
            _known_pal1_source(),
            home_team="HOME",
            away_team="AWAY",
        )
        self.assertEqual(
            panel["source"]["panel_dimensions"],
            [manifest.GFX_PANEL_WIDTH, manifest.GFX_PANEL_HEIGHT],
        )
        self.assertEqual([item["opcode"] for item in panel["commands"]], [
            1,
            2,
            3,
            2,
            3,
            2,
            3,
            6,
            3,
            0xFF,
        ])
        self.assertEqual(
            [item["rectangle"] for item in panel["controls"]],
            [
                [27, 317, 85, 64],
                [113, 317, 89, 64],
                [203, 317, 89, 64],
                [456, 317, 75, 64],
                [532, 317, 75, 64],
            ],
        )
        self.assertEqual(
            panel["controls"][1]["primary_resource"]["offset"],
            0x677D2,
        )
        self.assertEqual(
            panel["controls"][2]["alternate_resource"]["offset"],
            0x691CD,
        )
        self.assertEqual(
            panel["png_dimensions"],
            [manifest.GFX_PANEL_WIDTH, manifest.GFX_PANEL_HEIGHT],
        )
        self.assertEqual(len(panel["renders"]), 3)
        self.assertEqual(len(panel["header_resources"]), 4)
        self.assertEqual(
            panel["source"]["dynamic_text"]["home_team_rendered"],
            "HOME",
        )
        self.assertFalse(outputs)

    def test_resolves_team_ids_for_names_and_crests(self) -> None:
        pcmanag, gfx = _known_gfx_research_sources()
        dbc, dgf = _known_season_sources()
        panel, _ = manifest.decode_gfx_match_mode_panel(
            bytes(pcmanag),
            bytes(gfx),
            _known_pal1_source(),
            dbc_data=dbc,
            dgf_data=dgf,
            home_team_id=0,
            away_team_id=1,
        )

        dynamic = panel["source"]["dynamic_text"]
        self.assertEqual(dynamic["home_team_rendered"], "ALPHA")
        self.assertEqual(dynamic["away_team_rendered"], "BETA")
        self.assertEqual(dynamic["crests"][0]["team_id"], 0)
        self.assertEqual(dynamic["crests"][1]["team_id"], 1)
        self.assertEqual(
            dynamic["crest_status"],
            "rendered from CAL94951.DBC/DGF using supplied team IDs",
        )

    def test_rejects_unknown_team_id(self) -> None:
        pcmanag, gfx = _known_gfx_research_sources()
        dbc, dgf = _known_season_sources()
        with self.assertRaisesRegex(manifest.ManifestError, "outside 0..1"):
            manifest.decode_gfx_match_mode_panel(
                bytes(pcmanag),
                bytes(gfx),
                _known_pal1_source(),
                dbc_data=dbc,
                dgf_data=dgf,
                home_team_id=2,
            )


class ArchiveIntegrationTests(unittest.TestCase):
    def test_inspect_zip_via_bsdtar_and_write_reports(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            archive = root / "fixture.zip"
            payload = bytearray(512)
            payload[:2] = b"MZ"
            struct.pack_into("<4H", payload, 2, 0, 1, 0, 2)
            with zipfile.ZipFile(archive, "w") as writer:
                writer.writestr("FIXTURE/", b"")
                writer.writestr("FIXTURE/one.exe", bytes(payload))
                writer.writestr("FIXTURE/two.txt", b"hello")

            digest = manifest.sha256_file(archive)
            report = manifest.inspect_archive(archive, digest)
            self.assertEqual(report["summary"]["file_count"], 2)
            self.assertTrue(report["archive"]["hash_verified"])
            self.assertEqual(
                [item["path"] for item in report["members"]],
                ["FIXTURE/one.exe", "FIXTURE/two.txt"],
            )

            json_output = root / "reports" / "manifest.json"
            csv_output = root / "reports" / "manifest.csv"
            manifest.write_json_report(report, json_output)
            manifest.write_csv_report(report, csv_output)
            parsed = json.loads(json_output.read_text(encoding="utf-8"))
            self.assertEqual(parsed["summary"]["file_count"], 2)
            with csv_output.open(encoding="utf-8", newline="") as stream:
                rows = list(csv.DictReader(stream))
            self.assertEqual(len(rows), 2)
            self.assertEqual(rows[0]["path"], "FIXTURE/one.exe")

    def test_rejects_hash_mismatch_without_reading_members(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            archive = Path(directory) / "fixture.zip"
            with zipfile.ZipFile(archive, "w") as writer:
                writer.writestr("file.txt", b"hello")
            with self.assertRaisesRegex(
                manifest.ManifestError, "Archive SHA-256 mismatch"
            ):
                manifest.inspect_archive(archive, "0" * 64)

    def test_invalid_voc_is_validated_before_any_wav_write(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            archive = root / "fixture.zip"
            valid = voc_header()
            valid.extend(voc_sound_block(bytes([0, 128, 255])))
            valid.append(0)
            invalid = voc_header()
            invalid.extend(bytes([1, 6, 0, 0, 0x83, 0]))
            with zipfile.ZipFile(archive, "w") as writer:
                writer.writestr("A_VALID.VOC", bytes(valid))
                writer.writestr("Z_INVALID.VOC", bytes(invalid))

            output = root / "wav"
            with self.assertRaisesRegex(manifest.ManifestError, "Z_INVALID.VOC"):
                manifest.inspect_archive(
                    archive,
                    manifest.sha256_file(archive),
                    decode_voc_dir=output,
                )
            self.assertFalse(output.exists())

    def test_manifest_preserves_voc_and_decoded_wav_metadata(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            archive = root / "fixture.zip"
            source = voc_header()
            source.extend(voc_sound_block(bytes([0, 128, 255])))
            source.append(0)
            with zipfile.ZipFile(archive, "w") as writer:
                writer.writestr("FIXTURE/SOUND.VOC", bytes(source))

            output = root / "wav"
            report = manifest.inspect_archive(
                archive,
                manifest.sha256_file(archive),
                decode_voc_dir=output,
            )
            member = report["members"][0]
            self.assertIn("voc", member)
            self.assertIn("decoded_voc", member)
            self.assertTrue(
                (output / "FIXTURE" / "SOUND.wav").is_file()
            )
            self.assertEqual(
                member["decoded_voc"]["relative_wav_path"],
                "FIXTURE/SOUND.wav",
            )
            self.assertEqual(member["voc"]["block_count"], 1)
            self.assertEqual(member["decoded_voc"]["sample_bytes"], 3)

    def test_archive_gfx_control_decode_writes_pngs_and_metadata(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            archive = root / "fixture.zip"
            pcmanag, gfx = _known_gfx_research_sources()
            with zipfile.ZipFile(archive, "w") as writer:
                writer.writestr("FIXTURE/PCMANAG.DAT", bytes(pcmanag))
                writer.writestr("FIXTURE/GFX00.DAT", bytes(gfx))
                writer.writestr("FIXTURE/PAL1.BBM", _known_pal1_source())

            output = root / "gfx"
            report = manifest.inspect_archive(
                archive,
                manifest.sha256_file(archive),
                decode_gfx_controls_dir=output,
            )
            self.assertEqual(len(list(output.glob("*.png"))), 4)
            self.assertTrue(
                (output / "match-mode-panel-structure.png").is_file()
            )
            self.assertTrue(
                (output / "match-mode-panel.json").is_file()
            )
            panel = report["decoded_gfx_match_mode_panel"]
            self.assertEqual(len(panel["commands"]), 10)
            self.assertEqual(len(panel["controls"]), 5)
            self.assertEqual(len(panel["renders"]), 3)
            self.assertEqual(len(panel["header_resources"]), 4)

    def test_archive_gfx_decode_resolves_team_id_sources(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            archive = root / "fixture.zip"
            pcmanag, gfx = _known_gfx_research_sources()
            dbc, dgf = _known_season_sources()
            with zipfile.ZipFile(archive, "w") as writer:
                writer.writestr("FIXTURE/PCMANAG.DAT", bytes(pcmanag))
                writer.writestr("FIXTURE/GFX00.DAT", bytes(gfx))
                writer.writestr("FIXTURE/PAL1.BBM", _known_pal1_source())
                writer.writestr("FIXTURE/CAL94951.DBC", dbc)
                writer.writestr("FIXTURE/CAL94951.DGF", dgf)

            report = manifest.inspect_archive(
                archive,
                manifest.sha256_file(archive),
                decode_gfx_controls_dir=root / "gfx",
                home_team_id=0,
                away_team_id=1,
            )
            dynamic = report["decoded_gfx_match_mode_panel"]["source"][
                "dynamic_text"
            ]
            self.assertEqual(dynamic["home_team_rendered"], "ALPHA")
            self.assertEqual(dynamic["away_team_rendered"], "BETA")


if __name__ == "__main__":
    unittest.main()

