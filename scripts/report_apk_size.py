#!/usr/bin/env python3
"""Print per-ABI APK size breakdowns and enforce the release size budgets."""

from __future__ import annotations

import sys
from collections import Counter
from pathlib import Path, PurePosixPath
from zipfile import BadZipFile, ZipFile


# +10 MB each for the offline Vosk speech recognizer (libvosk.so, stored uncompressed, #227).
ABI_BUDGETS = {
    "arm64-v8a": 45_000_000,
    "armeabi-v7a": 38_000_000,
    "x86_64": 45_000_000,
}
CONTRIBUTOR_ORDER = (
    "maplibre",
    "valhalla",
    "secp256k1 JNI",
    "vosk",
    "dex",
    "resources",
    "other native",
    "assets",
    "other",
)


def abi_for(path: Path) -> str | None:
    return next((abi for abi in ABI_BUDGETS if abi in path.name), None)


def contributor_for(name: str) -> str:
    normalized = name.lower()
    if normalized.endswith(".dex"):
        return "dex"
    if "secp256k1" in normalized:
        return "secp256k1 JNI"
    if "vosk" in normalized or "jnidispatch" in normalized:
        return "vosk"
    if "valhalla" in normalized:
        return "valhalla"
    if "maplibre" in normalized or "mbgl" in normalized:
        return "maplibre"
    if normalized.startswith("lib/"):
        return "other native"
    if (
        normalized.startswith("res/")
        or normalized == "resources.arsc"
        or normalized.startswith("assets/composeresources/")
    ):
        return "resources"
    if normalized.startswith("assets/"):
        return "assets"
    return "other"


def compressed_breakdown(apk: Path) -> Counter[str]:
    totals: Counter[str] = Counter()
    with ZipFile(apk) as archive:
        for entry in archive.infolist():
            if not entry.is_dir():
                totals[contributor_for(PurePosixPath(entry.filename).as_posix())] += entry.compress_size
    return totals


def mb(size: int) -> str:
    return f"{size / 1_000_000:.2f} MB"


def main(args: list[str]) -> int:
    apks = [Path(arg) for arg in args]
    if not apks:
        print("Usage: report_apk_size.py <apk> [<apk> ...]", file=sys.stderr)
        return 2

    rows: list[tuple[Path, str, int, Counter[str]]] = []
    failed = False
    for apk in sorted(apks):
        if not apk.is_file():
            print(f"::error::APK not found: {apk}")
            failed = True
            continue
        abi = abi_for(apk)
        if abi is None:
            print(f"::error::Cannot identify a supported ABI from APK name: {apk.name}")
            failed = True
            continue
        try:
            rows.append((apk, abi, apk.stat().st_size, compressed_breakdown(apk)))
        except (BadZipFile, OSError) as error:
            print(f"::error::Cannot inspect {apk}: {error}")
            failed = True

    if not rows:
        return 1 if failed else 2

    print("APK size by ABI (decimal MB; budget includes the complete APK):")
    print("ABI             APK size     Budget       Status")
    for apk, abi, size, _ in rows:
        budget = ABI_BUDGETS[abi]
        status = "PASS" if size <= budget else "FAIL"
        print(f"{abi:<15} {mb(size):<12} {mb(budget):<12} {status}  ({apk})")
        if size > budget:
            print(f"::error title=APK size budget exceeded::{apk.name} is {size} bytes; budget is {budget} bytes")
            failed = True

    print("\nLargest APK contributors by ABI (compressed ZIP payload):")
    columns = "ABI             " + "".join(f"{name:>17}" for name in CONTRIBUTOR_ORDER)
    print(columns)
    for _, abi, _, totals in rows:
        values = "".join(f"{mb(totals[name]):>17}" for name in CONTRIBUTOR_ORDER)
        print(f"{abi:<15} {values}")
    print("Contributor totals exclude ZIP headers and signing metadata.")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
