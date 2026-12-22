#!/usr/bin/env python3
"""Execute the original PCMANAG mode-2 result routine in a 16-bit CPU."""

from __future__ import annotations

import argparse
import importlib.util
import json
import struct
from pathlib import Path
from typing import Any

from unicorn import UC_ARCH_X86, UC_HOOK_CODE, UC_MODE_16, Uc
from unicorn.x86_const import (
    UC_X86_REG_AX,
    UC_X86_REG_BX,
    UC_X86_REG_CS,
    UC_X86_REG_CX,
    UC_X86_REG_DS,
    UC_X86_REG_DX,
    UC_X86_REG_ES,
    UC_X86_REG_IP,
    UC_X86_REG_SP,
    UC_X86_REG_SS,
)


SCRIPT = Path(__file__)
MANIFEST_SCRIPT = SCRIPT.with_name("research_manifest.py")
SPEC = importlib.util.spec_from_file_location("research_manifest", MANIFEST_SCRIPT)
assert SPEC and SPEC.loader
manifest = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(manifest)


def _write_word(uc: Uc, address: int, value: int) -> None:
    uc.mem_write(address, struct.pack("<H", value & 0xFFFF))


def execute_original_pc_result(
    executable: bytes,
    state: dict[str, Any],
    schedule_index: int,
    seed: int,
) -> dict[str, Any]:
    schedule = state["schedule_records"]
    teams = state["teams"]
    if not 0 <= schedule_index < len(schedule):
        raise manifest.ManifestError(
            f"Schedule index {schedule_index} is outside "
            f"0..{len(schedule) - 1}"
        )
    fixture = schedule[schedule_index]
    if fixture["played"]:
        raise manifest.ManifestError(
            f"Schedule index {schedule_index} is already played"
        )

    uc = Uc(UC_ARCH_X86, UC_MODE_16)
    uc.mem_map(0, 0x100000, 7)
    image = bytearray(executable.ljust(0x100000, b"\0"))
    software_x87 = {
        0x34: 0xD8,
        0x35: 0xD9,
        0x36: 0xDA,
        0x37: 0xDB,
        0x38: 0xDC,
        0x39: 0xDD,
        0x3A: 0xDE,
        0x3B: 0xDF,
        0x3C: 0x9B,
        0x3D: 0x90,
    }
    for offset in range(len(executable) - 1):
        if image[offset] == 0xCD and image[offset + 1] in software_x87:
            image[offset], image[offset + 1] = (
                0x90,
                software_x87[image[offset + 1]],
            )
    uc.mem_write(0, bytes(image))
    uc.reg_write(UC_X86_REG_SS, 0x9000)
    uc.reg_write(UC_X86_REG_SP, 0xF000)
    uc.reg_write(UC_X86_REG_CS, 0x1000)
    uc.reg_write(UC_X86_REG_DS, 0)
    uc.reg_write(UC_X86_REG_ES, 0)

    for record_id, record in enumerate(schedule):
        uc.mem_write(
            0xAB12 + record_id * 4,
            bytes(
                (
                    record["team_a_id"],
                    record["team_b_id"],
                    0xFF if record["score_a"] is None else record["score_a"],
                    0xFF if record["score_b"] is None else record["score_b"],
                )
            ),
        )
    _write_word(uc, 0xAB0E, fixture["round"] - 1)
    _write_word(uc, 0xAB10, fixture["fixture"] - 1)

    player_pointers: dict[tuple[int, int], int] = {}
    players_by_pointer: dict[int, tuple[int, int]] = {}
    initial_statuses: dict[tuple[int, int], bytes] = {}
    pointer = 0x40000
    for team in teams[:18]:
        for player in team["players"]:
            fixed = player["fixed"]
            runtime = bytearray(0x30)
            runtime[:11] = bytes(fixed["byte_fields"])
            runtime[0x0E] = fixed["byte_fields"][4]
            runtime[0x0F] = team["team_id"]
            runtime[0x10] = fixed["byte_fields"][4]
            runtime[0x11] = fixed["byte_fields"][5]
            runtime[0x12] = fixed["byte_fields"][6]
            runtime[0x13] = fixed["byte_fields"][7]
            runtime[0x14] = fixed["byte_fields"][8]
            struct.pack_into("<d", runtime, 0x17, fixed["player_0x17"])
            runtime[0x23:0x2C] = bytes(fixed["player_attributes"])
            uc.mem_write(pointer, bytes(runtime))
            player_pointers[(team["team_id"], player["player_id"])] = pointer
            players_by_pointer[pointer] = (team["team_id"], player["player_id"])
            initial_statuses[(team["team_id"], player["player_id"])] = bytes(
                runtime[0x11:0x17]
            )
            pointer += 0x30

    stack_base = uc.reg_read(UC_X86_REG_SS) << 4

    def pop_word() -> int:
        sp = uc.reg_read(UC_X86_REG_SP)
        value = struct.unpack("<H", uc.mem_read(stack_base + sp, 2))[0]
        uc.reg_write(UC_X86_REG_SP, (sp + 2) & 0xFFFF)
        return value

    def stack_bytes(offset: int, size: int) -> bytes:
        sp = uc.reg_read(UC_X86_REG_SP)
        return bytes(uc.mem_read(stack_base + sp + offset, size))

    def return_far(stack_cleanup: int = 0) -> None:
        instruction_pointer = pop_word()
        code_segment = pop_word()
        uc.reg_write(UC_X86_REG_CS, code_segment)
        uc.reg_write(UC_X86_REG_IP, instruction_pointer)
        if stack_cleanup:
            uc.reg_write(
                UC_X86_REG_SP,
                (uc.reg_read(UC_X86_REG_SP) + stack_cleanup) & 0xFFFF,
            )

    events: list[dict[str, int]] = []
    oracle_seed = seed & 0xFFFFFFFF
    visited: list[int] = []
    injury_order: list[dict[str, int]] = []
    discipline_order: list[dict[str, int]] = []

    def hook_code(
        emulator: Uc, address: int, _size: int, _user_data: Any
    ) -> None:
        nonlocal oracle_seed
        visited.append(address)
        if address == 0x25594:
            runtime_pointer = (
                emulator.reg_read(UC_X86_REG_ES) * 16
                + emulator.reg_read(UC_X86_REG_BX)
            )
            identity = players_by_pointer.get(runtime_pointer)
            if identity:
                runtime = emulator.mem_read(runtime_pointer, 0x14)
                injury_order.append(
                    {
                        "team_id": identity[0],
                        "player_id": identity[1],
                        "duration_rounds": runtime[0x13],
                        "round_index": runtime[0x12],
                    }
                )
        if address == 0x253E9:
            runtime_pointer = (
                emulator.reg_read(UC_X86_REG_ES) * 16
                + emulator.reg_read(UC_X86_REG_BX)
            )
            identity = players_by_pointer.get(runtime_pointer)
            if identity:
                runtime = emulator.mem_read(runtime_pointer, 0x17)
                discipline_order.append(
                    {
                        "team_id": identity[0],
                        "player_id": identity[1],
                        "discipline_code": runtime[0x15],
                        "minute": runtime[0x16],
                    }
                )
        if len(visited) > 256:
            del visited[0]
        if address == 0x15D0:
            oracle_seed = (oracle_seed * 0x015A4E35 + 1) & 0xFFFFFFFF
            emulator.reg_write(
                UC_X86_REG_AX, (oracle_seed >> 16) & 0x7FFF
            )
            emulator.reg_write(UC_X86_REG_DX, 0)
            return_far(4)
        elif address == 0x1129:
            left = (
                emulator.reg_read(UC_X86_REG_BX)
                | emulator.reg_read(UC_X86_REG_CX) << 16
            )
            right = (
                emulator.reg_read(UC_X86_REG_AX)
                | emulator.reg_read(UC_X86_REG_DX) << 16
            )
            product = (left * right) & 0xFFFFFFFF
            emulator.reg_write(UC_X86_REG_AX, product & 0xFFFF)
            emulator.reg_write(UC_X86_REG_DX, product >> 16)
            return_far()
        elif address == 0x1185:
            value = struct.unpack("<I", stack_bytes(4, 4))[0]
            emulator.reg_write(UC_X86_REG_AX, (value >> 15) & 0xFFFF)
            emulator.reg_write(UC_X86_REG_DX, 0)
            return_far(4)
        elif address == 0x6AF9:
            team_id = struct.unpack("<H", stack_bytes(4, 2))[0]
            emulator.reg_write(
                UC_X86_REG_AX,
                manifest._actlig_team_rating(teams[team_id]),
            )
            return_far()
        elif address == 0x5834:
            team_id, lineup_position, out_offset, out_segment = struct.unpack(
                "<4H", stack_bytes(4, 8)
            )
            if not 0 <= team_id < 18:
                raise manifest.ManifestError(
                    "Original player lookup received invalid team "
                    f"{team_id}; recent addresses "
                    f"{[hex(value) for value in visited[-16:]]}"
                )
            matches = [
                player
                for player in teams[team_id]["players"]
                if player["fixed"]["byte_fields"][4] == lineup_position
                and player["fixed"]["byte_fields"][5] == 0
            ]
            if matches:
                player_pointer = player_pointers[
                    (team_id, matches[0]["player_id"])
                ]
            else:
                player_pointer = 0
            if out_offset:
                emulator.mem_write(
                    out_segment * 16 + out_offset,
                    struct.pack("<H", matches[0]["player_id"] if matches else 0),
                )
            if player_pointer:
                emulator.reg_write(UC_X86_REG_AX, player_pointer - 0x40000)
                emulator.reg_write(UC_X86_REG_DX, 0x4000)
            else:
                emulator.reg_write(UC_X86_REG_AX, 0)
                emulator.reg_write(UC_X86_REG_DX, 0)
            return_far()
        elif address == 0x20EB0:
            side, player_pointer, minute = struct.unpack(
                "<3H", stack_bytes(4, 6)
            )
            events.append(
                {
                    "side": side,
                    "player_id": player_pointer,
                    "minute": minute,
                }
            )
            return_far()
        elif address == 0x20E41:
            return_far()
        elif address == 0x21427:
            emulator.reg_write(UC_X86_REG_CS, 0x2000)
            emulator.reg_write(UC_X86_REG_IP, 0x5227)
        elif address == 0x215FB:
            emulator.reg_write(UC_X86_REG_CS, 0x2000)
            emulator.reg_write(UC_X86_REG_IP, 0x53FB)
        elif address == 0x1AE95:
            return_far()

    uc.hook_add(UC_HOOK_CODE, hook_code)
    sp = uc.reg_write(UC_X86_REG_SP, uc.reg_read(UC_X86_REG_SP) - 4)
    uc.mem_write(stack_base + uc.reg_read(UC_X86_REG_SP), b"\0\0\0\0")
    try:
        uc.emu_start(0x16FBC, 0x1757B, timeout=2_000_000, count=2_000_000)
    except Exception as exc:
        raise manifest.ManifestError(
            "Original result oracle failed at "
            f"CS:IP {uc.reg_read(UC_X86_REG_CS):04x}:"
            f"{uc.reg_read(UC_X86_REG_IP):04x}; "
            f"recent addresses {[hex(value) for value in visited[-16:]]}"
        ) from exc

    packed = bytes(uc.mem_read(0xAB12 + schedule_index * 4, 4))
    discipline_events = []
    injury_events = []
    for team in teams[:18]:
        for player in team["players"]:
            pointer = player_pointers[(team["team_id"], player["player_id"])]
            runtime = uc.mem_read(pointer, 0x30)
            initial_status = initial_statuses[
                (team["team_id"], player["player_id"])
            ]
            if runtime[0x15] and bytes(runtime[0x15:0x17]) != initial_status[4:6]:
                discipline_events.append(
                    {
                        "team_id": team["team_id"],
                        "player_id": player["player_id"],
                        "discipline_code": runtime[0x15],
                        "minute": runtime[0x16],
                    }
                )
            if (
                runtime[0x11] == 1
                and bytes(runtime[0x11:0x14]) != initial_status[:3]
            ):
                injury_events.append(
                    {
                        "team_id": team["team_id"],
                        "player_id": player["player_id"],
                        "duration_rounds": runtime[0x13],
                        "round_index": runtime[0x12],
                    }
                )
    if discipline_order:
        discipline_events = discipline_order
    if injury_order:
        injury_events = injury_order
    return {
        "schedule_index": schedule_index,
        "team_a_id": packed[0],
        "team_b_id": packed[1],
        "score_a": packed[2],
        "score_b": packed[3],
        "goal_events": events,
        "disciplinary_events": discipline_events,
        "injury_events": injury_events,
        "final_seed": oracle_seed,
        "execution": "original PCMANAG 0x16FBC bytes in Unicorn 16-bit mode",
    }


def complete_original_round(
    executable: bytes,
    state: dict[str, Any],
    seed: int,
    stadium_capacities: dict[int, int] | None = None,
) -> dict[str, Any]:
    current = state
    round_index = int(current["controls"][1])
    if not 0 <= round_index < 34:
        raise manifest.ManifestError(
            f"Regular round {round_index + 1} is outside 1..34"
        )
    results = []
    current_seed = seed & 0xFFFFFFFF
    for schedule_index in range(round_index * 9, (round_index + 1) * 9):
        fixture = current["schedule_records"][schedule_index]
        if fixture["played"]:
            continue
        original = execute_original_pc_result(
            executable, current, schedule_index, current_seed
        )
        native = manifest.simulate_pc_result(
            current, schedule_index, current_seed
        )
        if (
            original["score_a"] != native["score_a"]
            or original["score_b"] != native["score_b"]
            or original["final_seed"] != native["final_seed"]
            or original["goal_events"]
            != [
                {
                    "side": 0 if event["side"] == "a" else 1,
                    "player_id": event["player_id"],
                    "minute": event["minute"],
                }
                for event in native["goal_events"]
            ]
            or original["disciplinary_events"]
            != [
                {
                    "team_id": event["team_id"],
                    "player_id": event["player_id"],
                    "discipline_code": event["discipline_code"],
                    "minute": event["minute"],
                }
                for event in native["disciplinary_events"]
            ]
            or original["injury_events"]
            != [
                {
                    "team_id": event["team_id"],
                    "player_id": event["player_id"],
                    "duration_rounds": event["duration_rounds"],
                    "round_index": event["round_index"],
                }
                for event in native["injury_events"]
            ]
        ):
            raise manifest.ManifestError(
                "Original/native differential mismatch at schedule index "
                f"{schedule_index}; refusing to synthesize a completed round"
            )
        mutation = {
            "schedule_index": schedule_index,
            "team_a_id": original["team_a_id"],
            "team_b_id": original["team_b_id"],
            "score_a": original["score_a"],
            "score_b": original["score_b"],
            "disciplinary_events": original["disciplinary_events"],
            "injury_events": original["injury_events"],
        }
        current = manifest.apply_pc_result(
            current, mutation, stadium_capacities
        )
        current_seed = int(original["final_seed"])
        results.append(original)
    return {
        "state": current,
        "results": results,
        "final_seed": current_seed,
        "completed_round": round_index + 1,
        "next_round_index": int(current["controls"][1]),
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("executable", type=Path)
    parser.add_argument("actlig", type=Path)
    parser.add_argument("--schedule-index", type=int, default=3)
    parser.add_argument("--seed", type=lambda value: int(value, 0), default=1234)
    parser.add_argument("--complete-round", action="store_true")
    parser.add_argument("--stadium-dbc", type=Path)
    parser.add_argument("--output-directory", type=Path)
    args = parser.parse_args()
    state = manifest.parse_pc_actlig(args.actlig.read_bytes())
    if args.complete_round:
        stadium_capacities = None
        if args.stadium_dbc is not None:
            stadium_capacities = {
                team_id: stadium["capacity"]
                for team_id, stadium in manifest.parse_cal94951_stadiums(
                    args.stadium_dbc.read_bytes()
                ).items()
            }
        completed = complete_original_round(
            args.executable.read_bytes(),
            state,
            args.seed,
            stadium_capacities,
        )
        if args.output_directory is not None:
            args.output_directory.mkdir(parents=True, exist_ok=True)
            args.output_directory.joinpath("ACTLIG.before.dat").write_bytes(
                args.actlig.read_bytes()
            )
            args.output_directory.joinpath("ACTLIG.after.dat").write_bytes(
                manifest.serialize_pc_actlig(completed["state"])
            )
            args.output_directory.joinpath("round-results.json").write_text(
                json.dumps(
                    {
                        "results": completed["results"],
                        "final_seed": completed["final_seed"],
                        "completed_round": completed["completed_round"],
                        "next_round_index": completed["next_round_index"],
                    },
                    indent=2,
                ),
                encoding="utf-8",
            )
        print(
            json.dumps(
                {
                    "results": len(completed["results"]),
                    "final_seed": completed["final_seed"],
                    "completed_round": completed["completed_round"],
                    "next_round_index": completed["next_round_index"],
                },
                indent=2,
            )
        )
    else:
        result = execute_original_pc_result(
            args.executable.read_bytes(),
            state,
            args.schedule_index,
            args.seed,
        )
        print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
