"""Publish a planet build over several GitHub Releases (#14). Standard library only; needs `gh`.

  python publish_planet.py WORK_DIR [--dry-run] [--notes=FILE] [--places=FILE] [--per-release=N]
                           [--cleanup-old] [--no-index]

WORK_DIR/out is what data/build_local.sh (SKIP_RELEASE_CHECK=1) made: packs, fuel lists and
cells.json. The planet does not fit one Release (2 GiB per file, 1000 files per Release), so:

  routing-planet-<digits>-1         cells.json, road-notes.json, places.tsv.gz: the area build the
                                    index names (<digits>: the digits of the build id)
  routing-planet-packs-<digits>-<n> the packs and fuel lists, at most --per-release files each
                                    (a pack and its fuel list always together)

Immutable releases (#653): every Release is created as a draft, filled, checked (count, size,
SHA-256) and only then published (data/routing_releases.py); a published Release is never changed
and its tag never reused. Every pack of the published cells.json carries "release": the Release
that holds it (the app reads it, RoutingPack.release). Order, so that the previous build stays
usable until the end:
  1. the pack Releases of the new build (new tags: the old build is never touched), each one
     published once complete; a failed run resumes the drafts when the same command runs again;
  2. the area Release: road notes, places and cells.json, published last (the switch), then the
     index is refreshed;
  3. with --cleanup-old, the Releases of older builds are deleted (the newest two area builds stay).
--dry-run prints the plan and touches nothing (no network).
"""
import json
import os
import re
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import release_upload  # noqa: E402
import routing_data  # noqa: E402
import routing_releases  # noqa: E402

AREA_RELEASE = "routing-planet"  # the old fixed tag of data/routing-areas.json (never published)
AREA_ID = "planet"
PACKS_PREFIX = "routing-planet-packs-"
PER_RELEASE = 950  # under the 1000 files of a Release; the new build never shares a Release with the old
RETRIES = 4
TAG_BUILD = re.compile(r"[^a-z0-9]+")


def build_slug(build):
    slug = TAG_BUILD.sub("-", build.lower()).strip("-")[:20].strip("-")
    if not slug:
        sys.exit(f"build id {build!r} makes no Release tag")
    return slug


def pack_files(pack):
    """The assets of a pack: the zip and, for a cell, its fuel list."""
    files = [(pack["file"], pack["bytes"])]
    if "fuel" in pack:
        files.append((pack["fuel"]["file"], pack["fuel"]["bytes"]))
    return files


def plan(manifest, per_release=PER_RELEASE):
    """[(tag, [pack, ...])]: packs in manifest order, a pack and its fuel list in the same Release."""
    if per_release < 2 or per_release > 990:
        sys.exit("--per-release must be between 2 and 990")
    slug = build_digits(manifest["build"])
    releases, current, names = [], [], set()
    for pack in manifest["packs"]:
        files = pack_files(pack)
        for name, size in files:
            if size >= routing_data.MAX_ASSET_BYTES:
                sys.exit(f"{name} is {size / 1e9:.2f} GB, over the 2 GiB per-file limit")
        # The cells of a block share one fuel file: it counts once per Release, and is uploaded
        # to every Release that holds a cell of the block (the app reads it from the cell's Release).
        new = {name for name, _ in files} - names
        if current and len(names) + len(new) > per_release:
            releases.append(current)
            current, names, new = [], set(), {name for name, _ in files}
        current.append(pack)
        names |= new
    if current:
        releases.append(current)
    tags = [f"{PACKS_PREFIX}{slug}-{i}" for i in range(1, len(releases) + 1)]
    for tag in tags:
        if not re.fullmatch(r"routing-[a-z0-9-]{1,40}", tag):
            sys.exit(f"invalid Release tag {tag}")
    return list(zip(tags, releases))


def build_digits(build):
    """The digits of the build id: they name the area Release and its pack Releases."""
    digits = re.sub(r"\D", "", build)[:15].lstrip("0")
    if not digits:
        sys.exit(f"build id {build!r} has no digits for the Release tags")
    return digits


def area_tag(build):
    """The area Release of a build: routing-planet-<digits of the build id>-1, a tag the index reads."""
    return routing_releases.build_tag(AREA_ID, build_digits(build), 1)


def published_manifest(manifest, releases):
    """cells.json as the app must read it: every pack says which Release holds it."""
    out = dict(manifest)
    out["packs"] = [dict(p, release=tag) for tag, packs in releases for p in packs]
    return out


def check_local(out_dir, manifest):
    """Every file of the manifest exists with the size it says; nothing is uploaded otherwise."""
    problems = []
    for pack in manifest["packs"]:
        for name, size in pack_files(pack):
            path = os.path.join(out_dir, name)
            if not os.path.isfile(path):
                problems.append(f"missing {name}")
            elif os.path.getsize(path) != size:
                problems.append(f"{name}: {os.path.getsize(path)} bytes, manifest says {size}")
    return problems


def release_files(packs):
    """[(name, size)] of the assets of a Release holding `packs`: a shared fuel file once."""
    return list(dict(f for p in packs for f in pack_files(p)).items())


def describe(releases, manifest):
    total = sum(s for _, packs in releases for _, s in release_files(packs))
    print(f"build {manifest['build']}: {len(manifest['packs'])} packs, {total / 1e9:.1f} GB, "
          f"{len(releases)} pack Releases + {area_tag(manifest['build'])} (cells.json, road notes, places)")
    for tag, packs in releases:
        files = release_files(packs)
        print(f"  {tag}: {len(files)} files, {sum(s for _, s in files) / 1e9:.1f} GB, "
              f"{packs[0]['id']} .. {packs[-1]['id']}")


def gh(*args, check=True):
    return subprocess.run(["gh", *args], check=check, capture_output=True, text=True)


def retry(fn):
    for attempt in range(RETRIES):
        try:
            return fn()
        except subprocess.CalledProcessError as e:
            if attempt == RETRIES - 1:
                sys.exit(f"gh failed: {e.stderr.strip()}")
            time.sleep(20 * (attempt + 1))


def publish(work, dry_run=False, notes=None, places=None, per_release=PER_RELEASE, cleanup_old=False, no_index=False):
    out_dir = os.path.join(work, "out")
    manifest = routing_data.load(os.path.join(out_dir, "cells.json"))
    releases = plan(manifest, per_release)
    describe(releases, manifest)
    problems = check_local(out_dir, manifest)
    if problems:
        sys.exit("\n".join(problems[:20]) + f"\n{len(problems)} problem(s): nothing uploaded")
    extra = []  # (path, name): the files of the area Release besides cells.json
    for key, path in (("roadNotes", notes or os.path.join(work, "notes", "road-notes.json")), ("places", places)):
        if key in manifest:
            if not path or not os.path.isfile(path):
                sys.exit(f"cells.json lists {key} ({manifest[key]['file']}) but the file is not given or missing "
                         f"(--{'notes' if key == 'roadNotes' else 'places'}=FILE)")
            if os.path.getsize(path) != manifest[key]["bytes"]:
                sys.exit(f"{path} does not match the size in cells.json")
            extra.append((path, manifest[key]["file"]))
    final = published_manifest(manifest, releases)
    print(f"{area_tag(manifest['build'])}: cells.json (+ {', '.join(n for _, n in extra) or 'nothing else'}) goes last")
    if dry_run:
        print("dry run: nothing written, nothing uploaded")
        return
    final_path = os.path.join(work, "publish", "cells.json")
    os.makedirs(os.path.dirname(final_path), exist_ok=True)
    with open(final_path, "w", encoding="utf-8") as f:
        json.dump(final, f, indent=2)

    text = ("Road data of the whole planet, split over several Releases. Data (c) OpenStreetMap "
            "contributors, ODbL licence (https://www.openstreetmap.org/copyright).")
    # Each pack Release is published only once it holds every file, checked (routing_releases.publish).
    for tag, packs in releases:
        state = routing_releases.release_state(tag)
        if state == "published":
            print(f"{tag}: already published, skipped")
            continue
        routing_releases.publish(tag, f"Routing data: planet packs {tag.rsplit('-', 1)[1]}",
                                 [os.path.join(out_dir, n) for n, _ in release_files(packs)], notes=text)
    # Then the area Release, the switch: its cells.json names the pack Releases above.
    area = area_tag(manifest["build"])
    routing_releases.publish(area, "Routing data: planet", [path for path, _ in extra] + [final_path], notes=text)
    print(f"cells.json published in {area}: the planet is live once the index names it")
    if not no_index:
        # The index job lists every area with a published build; the planet entry must be in main.
        retry(lambda: gh("workflow", "run", "routing-areas.yml", "-f", "areas="))
        print("index refresh requested (workflow routing-areas.yml)")
    if cleanup_old:
        cleanup(releases)


def cleanup(releases):
    """Older builds: area Releases beyond the newest two, and the pack Releases of no kept area build."""
    old, _ = routing_releases.cleanup(AREA_ID)
    listed = routing_releases.list_releases()
    kept = {t.split("-")[2] for t in routing_releases.builds(listed, AREA_ID) if t not in old}
    keep = {t for t, _ in releases}
    for item in listed:
        tag = item["tag"]
        if tag.startswith(PACKS_PREFIX) and tag not in keep and tag[len(PACKS_PREFIX):].split("-")[0] not in kept:
            retry(lambda: gh("release", "delete", tag, "--cleanup-tag", "-y"))
            print(f"deleted old {tag}")


if __name__ == "__main__":
    args = sys.argv[1:]
    flags = {a[2:] for a in args if a.startswith("--") and "=" not in a}
    options = dict(a[2:].split("=", 1) for a in args if a.startswith("--") and "=" in a)
    positional = [a for a in args if not a.startswith("--")]
    if len(positional) != 1:
        sys.exit(__doc__)
    publish(positional[0], dry_run="dry-run" in flags, notes=options.get("notes"), places=options.get("places"),
            per_release=int(options.get("per-release", PER_RELEASE)), cleanup_old="cleanup-old" in flags,
            no_index="no-index" in flags)
