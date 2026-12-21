"""Publish a planet build over several GitHub Releases (#14). Standard library only; needs `gh`.

  python publish_planet.py WORK_DIR [--dry-run] [--notes=FILE] [--places=FILE] [--per-release=N]
                           [--cleanup-old] [--no-index]

WORK_DIR/out is what data/build_local.sh (SKIP_RELEASE_CHECK=1) made: packs, fuel lists and
cells.json. The planet does not fit one Release (2 GiB per file, 1000 files per Release), so:

  routing-planet                    cells.json, road-notes.json, places.tsv.gz (the area's Release,
                                    the one in data/routing-areas.json: the app reads cells.json here)
  routing-planet-<build>-<n>        the packs and fuel lists, at most --per-release files each
                                    (a pack and its fuel list always together)

Every pack of the published cells.json carries "release": the Release that holds it (the app
reads it, RoutingPack.release). Order, so that the previous build stays usable until the end:
  1. the pack Releases of the new build (new tags: the old build is never touched), skipping the
     assets already there with the same size and state "uploaded", so a failed run is resumed
     by running the same command again;
  2. every Release is listed again and must hold every asset with the right size;
  3. road notes and places, then cells.json (the switch), then the index is refreshed;
  4. with --cleanup-old, the pack Releases of older builds are deleted.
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

AREA_RELEASE = "routing-planet"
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
    slug = build_slug(manifest["build"])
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
    tags = [f"routing-planet-{slug}-{i}" for i in range(1, len(releases) + 1)]
    for tag in tags:
        if not re.fullmatch(r"routing-[a-z0-9-]{1,40}", tag):
            sys.exit(f"invalid Release tag {tag}")
    return list(zip(tags, releases))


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
          f"{len(releases)} pack Releases + {AREA_RELEASE} (cells.json, road notes, places)")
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


def ensure_release(tag, title, notes):
    if gh("release", "view", tag, check=False).returncode == 0:
        return
    retry(lambda: gh("release", "create", tag, "--target", "main", "--prerelease", "--latest=false",
                     "--title", title, "--notes", notes))


def uploaded(tag):
    """{name: size} of the assets of a Release that finished uploading."""
    r = retry(lambda: gh("release", "view", tag, "--json", "assets"))
    return {a["name"]: a["size"] for a in json.loads(r.stdout)["assets"] if a.get("state", "uploaded") == "uploaded"}


def upload(tag, out_dir, wanted):
    """Upload what is not yet there with the same size and SHA-256, one file at a time, with
    retries and backoff on a rate limit (data/release_upload.py); --clobber replaces a half-sent one."""
    release_upload.upload(tag, [os.path.join(out_dir, n) for n, _ in wanted])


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
    print(f"{AREA_RELEASE}: cells.json (+ {', '.join(n for _, n in extra) or 'nothing else'}) goes last")
    if dry_run:
        print("dry run: nothing written, nothing uploaded")
        return
    final_path = os.path.join(work, "publish", "cells.json")
    os.makedirs(os.path.dirname(final_path), exist_ok=True)
    with open(final_path, "w", encoding="utf-8") as f:
        json.dump(final, f, indent=2)

    text = ("Road data of the whole planet, split over several Releases. Data (c) OpenStreetMap "
            "contributors, ODbL licence (https://www.openstreetmap.org/copyright).")
    for tag, packs in releases:
        ensure_release(tag, f"Routing data: planet packs {tag.rsplit('-', 1)[1]}", text)
        upload(tag, out_dir, release_files(packs))
    # Everything is listed again before the switch: a pack missing here would be a 404 on the phone.
    missing = []
    for tag, packs in releases:
        have = uploaded(tag)
        missing += [f"{tag}/{n}" for p in packs for n, s in pack_files(p) if have.get(n) != s]
    if missing:
        sys.exit("not all uploaded, cells.json untouched (run again):\n" + "\n".join(missing[:20]))

    ensure_release(AREA_RELEASE, "Routing data: planet", text)
    release_upload.upload(AREA_RELEASE, [path for path, _ in extra] + [final_path])
    print("cells.json published: the planet is live")
    if not no_index:
        # The index job lists every area whose Release has a cells.json; the planet entry must be in main.
        retry(lambda: gh("workflow", "run", "routing-areas.yml", "-f", "areas="))
        print("index refresh requested (workflow routing-areas.yml)")
    if cleanup_old:
        cleanup(releases)


def cleanup(releases):
    keep = {t for t, _ in releases}
    r = retry(lambda: gh("release", "list", "--limit", "1000", "--json", "tagName"))
    for item in json.loads(r.stdout):
        tag = item["tagName"]
        if tag.startswith(AREA_RELEASE + "-") and tag not in keep:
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
