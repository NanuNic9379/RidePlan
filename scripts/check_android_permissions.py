#!/usr/bin/env python3
"""Fail when an Android variant's merged manifest diverges from its permission allowlist."""

from __future__ import annotations

import argparse
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


ANDROID_NS = "{http://schemas.android.com/apk/res/android}"


def read_allowlist(path: Path) -> set[str]:
    return {
        line.partition("#")[0].strip()
        for line in path.read_text(encoding="utf-8").splitlines()
        if line.partition("#")[0].strip()
    }


def read_permissions(path: Path) -> set[str]:
    root = ET.parse(path).getroot()
    permissions: set[str] = set()
    for element in root:
        tag = element.tag.rsplit("}", 1)[-1]
        if tag.startswith("uses-permission"):
            name = element.get(f"{ANDROID_NS}name")
            if name:
                permissions.add(name)
    return permissions


def manifests_under(path: Path) -> list[Path]:
    if path.is_file():
        return [path]
    return sorted(path.rglob("AndroidManifest.xml")) if path.is_dir() else []


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("allowlist", type=Path, help="one permission name per line")
    parser.add_argument("manifest_roots", nargs="+", type=Path, help="merged manifest files or directories")
    args = parser.parse_args()

    if not args.allowlist.is_file():
        print(f"::error::Permission allowlist not found: {args.allowlist}")
        return 1
    expected = read_allowlist(args.allowlist)
    manifest_files = [manifest for root in args.manifest_roots for manifest in manifests_under(root)]
    if not manifest_files:
        print("::error::No merged AndroidManifest.xml files found")
        return 1

    failed = False
    for manifest in manifest_files:
        actual = read_permissions(manifest)
        added = sorted(actual - expected)
        missing = sorted(expected - actual)
        if added or missing:
            failed = True
            print(f"::error title=Android permission allowlist mismatch::{manifest}")
            for permission in added:
                print(f"  Not allowlisted: {permission}")
            for permission in missing:
                print(f"  No longer requested: {permission}")
        else:
            print(f"Permissions match {args.allowlist}: {manifest}")

    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
