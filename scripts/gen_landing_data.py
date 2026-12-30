#!/usr/bin/env python3
"""Writes docs/_data/release.json for the landing page (#620).

Inputs, all already in the repo or in the GitHub Releases:
  --list  JSON from `gh release list --limit 1000 --json tagName,publishedAt,isDraft,isPrerelease`
  --repo  OWNER/NAME, to read the chosen release with `gh release view`
  the whats_new_* strings of the app (English and Italian), newest first.
The download is the newest published app release, betas included: not GitHub's "latest", which is
the newest Stable one and can be much older. A release counts when it is not a draft, its tag is
vM.N.B (road data releases have other tags) and it has the arm64-v8a APK; the newest publish date
wins. The landing layout links to the list of releases when the file is missing, which is what
happens when no release counts, and in a plain `jekyll build` of a checkout.
The list is asked for without the files on purpose: road data releases have hundreds each.
"""
import argparse
import html
import json
import re
import subprocess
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


APK_ASSET = re.compile(r"^RidePlan-[0-9.]+-(arm64-v8a|armeabi-v7a|x86_64)\.apk$")
APP_TAG = re.compile(r"^v\d+\.\d+\.\d+$")


def apk_urls(assets: list) -> dict:
    apks = {}
    for asset in assets:
        m = APK_ASSET.match(asset.get("name", ""))
        if m:
            apks[m.group(1)] = asset["url"]
    return apks


def newest_release(releases: list, view):
    """The newest published app release with an arm64-v8a APK, or None.

    releases: the entries of `gh release list`; view(tag) returns that release with its assets.
    """
    candidates = [
        r for r in releases
        if not r.get("isDraft") and r.get("publishedAt") and APP_TAG.fullmatch(r.get("tagName", ""))
    ]
    # ISO 8601 in UTC sorts as text.
    for entry in sorted(candidates, key=lambda r: r["publishedAt"], reverse=True):
        release = view(entry["tagName"])
        if "arm64-v8a" in apk_urls(release.get("assets", [])):
            return release
    return None


def gh_view(repo: str, tag: str) -> dict:
    out = subprocess.run(
        ["gh", "release", "view", tag, "--repo", repo, "--json", "tagName,publishedAt,url,assets,isPrerelease"],
        check=True, capture_output=True, encoding="utf-8",
    ).stdout
    return json.loads(out)


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--list", required=True)
    ap.add_argument("--repo", required=True)
    ap.add_argument("--out", default="docs/_data/release.json")
    ap.add_argument("--limit", type=int, default=5)
    args = ap.parse_args()

    listed = json.loads(Path(args.list).read_text(encoding="utf-8"))
    rel = newest_release(listed, lambda tag: gh_view(args.repo, tag))
    if rel is None:
        # The site is still built: its button then opens the list of releases.
        print("::warning::no published release with an arm64-v8a APK; no release data written", file=sys.stderr)
        return 0
    tag = rel["tagName"]
    apks = apk_urls(rel["assets"])

    en = highlights("values", args.limit)
    it = highlights("values-it", 200)
    data = {
        "version": release_version(tag, rel["assets"]),
        "tag": tag,
        "beta": bool(rel.get("isPrerelease")),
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
