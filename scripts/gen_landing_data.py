#!/usr/bin/env python3
"""Writes docs/_data/release.json for the landing page (#620).

Inputs, all already in the repo or in the latest GitHub Release:
  --release  JSON from `gh release view --json tagName,publishedAt,url,assets`
  the whats_new_* strings of the app (English and Italian), newest first.
The landing layout falls back to /releases/latest when the file is missing, so a plain
`jekyll build` of a checkout still works.
"""
import argparse
import html
import json
import re
import sys
from pathlib import Path

RES = Path("shared/src/commonMain/composeResources")
ITEM = re.compile(r'<string name="whats_new_(\d+)_([a-z0-9_]+)">(.*?)</string>', re.S)


def clean(raw: str) -> str:
    text = re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), raw)
    text = text.replace("\\'", "'").replace('\\"', '"').replace("\\n", " ").replace("\\@", "@")
    return " ".join(html.unescape(text).split())


def highlights(folder: str, limit: int):
    found = {}
    for number, key, body in ITEM.findall((RES / folder / "strings.xml").read_text(encoding="utf-8")):
        found[(int(number), key)] = clean(body)
    newest = sorted(found, reverse=True)[:limit]
    return {f"{n}_{k}": found[(n, k)] for n, k in newest}


APK_VERSION = re.compile(r"^RidePlan-([0-9]{1,4}(?:\.[0-9]{1,6}){1,3})-arm64-v8a\.apk$")


def release_version(tag: str, assets: list) -> str:
    """The version people read (#872): the tag keeps the build number (v0.3.1297), the APK name has "0.3.0"."""
    for asset in assets:
        m = APK_VERSION.match(asset.get("name", ""))
        if m:
            return m.group(1)
    return tag[1:]


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--release", required=True)
    ap.add_argument("--out", default="docs/_data/release.json")
    ap.add_argument("--limit", type=int, default=5)
    args = ap.parse_args()

    rel = json.loads(Path(args.release).read_text(encoding="utf-8"))
    tag = rel["tagName"]
    if not re.fullmatch(r"v\d+\.\d+\.\d+", tag):
        print(f"unexpected tag {tag!r}", file=sys.stderr)
        return 1
    apks = {}
    for asset in rel.get("assets", []):
        m = re.fullmatch(r"RidePlan-.*-(arm64-v8a|armeabi-v7a|x86_64)\.apk", asset["name"])
        if m:
            apks[m.group(1)] = asset["url"]
    if "arm64-v8a" not in apks:
        print("latest release has no arm64-v8a APK", file=sys.stderr)
        return 1

    en = highlights("values", args.limit)
    it = highlights("values-it", 200)
    data = {
        "version": release_version(tag, rel.get("assets", [])),
        "tag": tag,
        "date": rel["publishedAt"][:10],
        "url": rel["url"],
        "apk_arm64": apks["arm64-v8a"],
        "apks": apks,
        "whats_new": {
            "en": list(en.values()),
            # Missing Italian strings fall back to English, like the app does.
            "it": [it.get(k, v) for k, v in en.items()],
        },
    }
    Path(args.out).write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {args.out} for {tag}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
