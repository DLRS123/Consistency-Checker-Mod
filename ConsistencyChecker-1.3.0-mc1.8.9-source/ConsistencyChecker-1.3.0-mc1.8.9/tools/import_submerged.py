#!/usr/bin/env python3
"""Import the Submerged jump list and its two-column reference difficulty tags.

Only columns A, B, G and H of the source sheet are read.  A jump is one
non-empty cell in column B; strategy rows below it are not separate jumps.
The exported tiers use the four-tier ConsistencyChecker vocabulary; the
workbook's three source buckets map Lowest->No, Medium->Easy and
Highest/Higher->Medium.  "Hard" has no workbook-derived reference value.
"""

from __future__ import annotations

import argparse
import json
import re
from collections import Counter
from pathlib import Path

import openpyxl


SHEET_CANDIDATES = ("HPK Submerged", "Submerged")
STRAFE_WORDS_HIGH = {"wad", "wdwa", "wawd"}
TURN_WORDS_MEDIUM = {"easy", "free"}


def words(value: str) -> list[str]:
    """Tokenize the English tag cells; punctuation such as '/' is a separator."""
    return re.findall(r"[a-z0-9]+", value.lower())


def classify_strat(raw: str) -> str:
    """Reference Strat tier from column 7 (G); highest source bucket -> Medium."""
    tokens = words(raw)
    if any(token in STRAFE_WORDS_HIGH for token in tokens):
        return "MEDIUM"
    if "no" in tokens:
        return "NO"
    return "EASY"


def classify_turn(raw: str) -> str:
    """Reference Turn tier from column 8 (H); highest source bucket -> Medium."""
    tokens = words(raw)
    if "no" in tokens:
        return "NO"
    if any(token in TURN_WORDS_MEDIUM for token in tokens):
        return "EASY"
    return "MEDIUM"


def cell_text(value: object) -> str:
    return "" if value is None else str(value).strip()


def import_workbook(workbook_path: Path) -> dict:
    wb = openpyxl.load_workbook(workbook_path, data_only=True, read_only=False)
    sheet_name = next((name for name in SHEET_CANDIDATES if name in wb.sheetnames), None)
    if sheet_name is None:
        raise ValueError(
            f"找不到 {SHEET_CANDIDATES!r} 工作表；请确认使用的是 Submerged 地图的表格。"
        )
    ws = wb[sheet_name]

    markers: list[tuple[int, int]] = []
    for row in range(2, ws.max_row + 1):
        marker = cell_text(ws.cell(row, 1).value)
        if marker:
            try:
                number = int(float(marker))
            except ValueError as exc:
                raise ValueError(f"第一列第 {row} 行不是存档点编号：{marker!r}") from exc
            markers.append((row, number))

    expected = list(range(1, 17))
    actual = [number for _, number in markers]
    if actual != expected:
        raise ValueError(f"存档点编号应为 1..16，实际为 {actual}")

    checkpoints: list[dict] = []
    for position, (row, number) in enumerate(markers):
        end = markers[position + 1][0] if position + 1 < len(markers) else ws.max_row + 1
        jumps: list[dict] = []
        for source_row in range(row, end):
            name = cell_text(ws.cell(source_row, 2).value)
            if not name:
                continue
            strafe_raw = cell_text(ws.cell(source_row, 7).value)
            turn_raw = cell_text(ws.cell(source_row, 8).value)
            jumps.append(
                {
                    "index": len(jumps) + 1,
                    "name": name,
                    "strafeTier": classify_strat(strafe_raw),
                    "turnTier": classify_turn(turn_raw),
                    "strafeRaw": strafe_raw,
                    "turnRaw": turn_raw,
                    "sourceRow": source_row,
                }
            )
        if not jumps:
            raise ValueError(f"第 {number} 个存档点没有任何跳跃")
        checkpoints.append({"number": number, "jumps": jumps})

    course = {
        "schemaVersion": 2,
        "map": "Submerged",
        "sourceWorkbook": workbook_path.name,
        "sourceSheet": sheet_name,
        "referenceTierMapping": {
            "Lowest": "No",
            "Medium": "Easy",
            "Highest": "Medium",
            "Higher": "Medium",
            "Hard": "player-only",
        },
        "jumpCount": sum(len(cp["jumps"]) for cp in checkpoints),
        "checkpoints": checkpoints,
    }
    validate_course(course)
    return course


def validate_course(course: dict) -> None:
    if len(course["checkpoints"]) != 16:
        raise ValueError("Submerged 必须恰好包含 16 个存档点")
    if [cp["number"] for cp in course["checkpoints"]] != list(range(1, 17)):
        raise ValueError("存档点必须按 1..16 排列")
    total = 0
    for cp in course["checkpoints"]:
        if not cp["jumps"]:
            raise ValueError(f"CP {cp['number']} 没有跳跃")
        if [jump["index"] for jump in cp["jumps"]] != list(range(1, len(cp["jumps"]) + 1)):
            raise ValueError(f"CP {cp['number']} 的跳跃编号不是连续的 1..N")
        for jump in cp["jumps"]:
            if jump["strafeTier"] not in {"NO", "EASY", "MEDIUM", "HARD"}:
                raise ValueError("非法第 7 列难度")
            if jump["turnTier"] not in {"NO", "EASY", "MEDIUM", "HARD"}:
                raise ValueError("非法第 8 列难度")
            if not jump["name"]:
                raise ValueError("存在空跳跃名")
        total += len(cp["jumps"])
    if total != course["jumpCount"]:
        raise ValueError("jumpCount 与跳跃总数不一致")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("workbook", type=Path)
    parser.add_argument(
        "--out",
        type=Path,
        default=Path("src/main/resources/assets/submergedparkour/data/submerged.json"),
    )
    parser.add_argument("--audit-csv", type=Path)
    args = parser.parse_args()

    course = import_workbook(args.workbook)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(
        json.dumps(course, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )

    if args.audit_csv:
        import csv

        args.audit_csv.parent.mkdir(parents=True, exist_ok=True)
        with args.audit_csv.open("w", encoding="utf-8-sig", newline="") as handle:
            writer = csv.writer(handle)
            writer.writerow(
                [
                    "CP",
                    "Jump#",
                    "Jump",
                    "StratRaw(G)",
                    "TurnRaw(H)",
                    "ReferenceStrat",
                    "ReferenceTurn",
                    "SourceRow",
                ]
            )
            for cp in course["checkpoints"]:
                for jump in cp["jumps"]:
                    writer.writerow(
                        [
                            cp["number"],
                            jump["index"],
                            jump["name"],
                            jump["strafeRaw"],
                            jump["turnRaw"],
                            jump["strafeTier"],
                            jump["turnTier"],
                            jump["sourceRow"],
                        ]
                    )

    tier_counts = Counter(
        (jump["strafeTier"], jump["turnTier"])
        for cp in course["checkpoints"]
        for jump in cp["jumps"]
    )
    print(
        f"Imported {course['jumpCount']} jumps across {len(course['checkpoints'])} "
        f"checkpoints from '{course['sourceSheet']}'."
    )
    for cp in course["checkpoints"]:
        print(f"  CP {cp['number']:>2}: {len(cp['jumps'])} jumps")
    print("Reference difficulty classes (Strat x Turn):")
    for key in sorted(tier_counts):
        print(f"  {key[0]:<6} x {key[1]:<6}: {tier_counts[key]}")


if __name__ == "__main__":
    main()
