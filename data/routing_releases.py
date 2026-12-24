"""Versioned Releases of road data under GitHub immutable releases (#653). Standard library only;
needs `gh` and GH_TOKEN.

  python routing_releases.py tag     AREA RUN_ID ATTEMPT          -> routing-<area>-<run>-<attempt>
  python routing_releases.py publish TAG AREA_TITLE FILE... [--target=SHA]
                                                                  -> draft, upload, verify, publish
  python routing_releases.py published AREAS.json                 -> id=tag of every area with a
                                                                     complete published build
  python routing_releases.py cleanup AREA [--keep=2] [--dry-run]  -> delete older builds of AREA

Why: the repository has immutable releases on. Once a Release is published its assets and tag can
never change, and the tag of a deleted immutable Release can never be used again (GitHub docs,
"Immutable releases"). The old way (one fixed Release per area, "routing-tr", files replaced every
month) fails there with "HTTP 422: Cannot upload assets to an immutable release". So:

  * every build gets a NEW Release, tag routing-<area>-<run id>-<run attempt>: unique for ever, so it
    never collides with a tag already used (or burned by a deleted immutable Release);
  * the Release is created as a draft (drafts are mutable and have no tag yet), every file is
    uploaded with data/release_upload.py (one at a time, retries, resume), the assets are checked
    against the manifest (count, size, SHA-256) and only then the draft is published;
  * a published Release is never touched again; the index (areas.json on the routing-index-data
    branch) names the latest complete build of every area;
  * cleanup deletes the older builds of an area (keeping the newest --keep) only after the new one
    is published, plus drafts left by failed runs. The old fixed Releases (routing-data,
    routing-alps, routing-index...) match no build tag, so they are never deleted from here.
"""
import json
import os
import re
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # also under `python -I`

import release_upload  # noqa: E402
import routing_areas  # noqa: E402
import routing_data  # noqa: E402

KEEP = 2  # published builds kept per area (the newest first): the one in use and the one before
CELLS = "cells.json"
CELLS_V2 = routing_data.SPLIT_MANIFEST  # format 2 (#898): level 1 and level 2 packs apart, next to cells.json
MANIFESTS = (CELLS, CELLS_V2)
TAG_MAX = len("routing-") + 40  # the app reads tags of at most this length (RoutingAreas.RELEASE)

NOTES = """Road data for routing on the phone (area {area}, build {build}), split into squares of about 100 km.
The app downloads them by itself when needed: they need no manual install.

Data (c) OpenStreetMap contributors, ODbL licence (https://www.openstreetmap.org/copyright)."""


def build_tag(area_id, run_id, attempt=1):
    """The Release tag of one build: unique for ever, valid for the app."""
    if not routing_areas.AREA_ID.match(area_id):
        sys.exit(f"invalid area id {area_id!r}")
    if not str(run_id).isdigit() or not str(attempt).isdigit():
        sys.exit(f"run id and attempt must be numbers: {run_id!r} {attempt!r}")
    tag = f"routing-{area_id}-{int(run_id)}-{int(attempt)}"
    if len(tag) > TAG_MAX or not routing_areas.RELEASE.match(tag):
        sys.exit(f"Release tag {tag} too long for the app: shorten the area id")
    return tag


def build_pattern(area_id):
    """Tags of the builds of one area: exactly two numbers after the id (so "tr" never matches "tr-east")."""
    return re.compile(rf"^routing-{re.escape(area_id)}-(\d+)-(\d+)$")


def expected_assets(paths):
    """{name: (size, sha256)} of the local files that must be in the Release."""
    out = {}
    for p in paths:
        name = os.path.basename(p)
        if name in out:
            sys.exit(f"two files named {name}")
        out[name] = (os.path.getsize(p), release_upload.file_sha256(p))
    return out


def manifest_names(manifest):
    """Every file cells.json points at in its own Release: packs, fuel lists (a shared one once), notes, places."""
    names = set()
    for pack in manifest["packs"]:
        if pack.get("release"):
            continue  # in another Release (planet packs)
        names.add(pack["file"])
        if "fuel" in pack:
            names.add(pack["fuel"]["file"])
    for key in ("roadNotes", "places"):
        if key in manifest:
            names.add(manifest[key]["file"])
    return names


def check_manifest(manifest, expected):
    """Problems between cells.json and the files to upload: each listed file present, same size and SHA-256."""
    problems = []
    for pack in manifest["packs"]:
        if pack.get("release"):
            continue
        entries = [(pack["file"], pack["bytes"], pack["sha256"])]
        if "fuel" in pack:
            entries.append((pack["fuel"]["file"], pack["fuel"]["bytes"], pack["fuel"]["sha256"]))
        for name, size, sha in entries:
            have = expected.get(name)
            if have is None:
                problems.append(f"cells.json lists {name}, not among the files")
            elif have != (size, sha):
                problems.append(f"{name}: not the file cells.json describes")
    for key in ("roadNotes", "places"):
        if key in manifest:
            e = manifest[key]
            have = expected.get(e["file"])
            if have is None or have[0] != e["bytes"] or (e.get("sha256") and have[1] != e["sha256"]):
                problems.append(f"{e['file']}: missing or not the file cells.json describes")
    return problems


def verify(remote, expected, log=print):
    """Problems between the assets of a Release ({name: asset}) and the expected files: none missing,
    none extra, same size, finished, same SHA-256 when GitHub reports a digest."""
    problems = []
    for name, (size, sha) in sorted(expected.items()):
        a = remote.get(name)
        if a is None:
            problems.append(f"missing {name}")
            continue
        if a.get("state", "uploaded") != "uploaded":
            problems.append(f"{name}: state {a.get('state')}")
        if a.get("size") != size:
            problems.append(f"{name}: {a.get('size')} bytes, expected {size}")
        digest = a.get("digest") or ""
        if digest.startswith("sha256:"):
            if digest[7:].lower() != sha:
                problems.append(f"{name}: SHA-256 differs")
        else:
            log(f"  note: no digest for {name}, size checked only")
    for name in sorted(set(remote) - set(expected)):
        problems.append(f"unexpected asset {name}")
    return problems


def release_state(tag, run=release_upload.gh):
    """'draft', 'published' or None (no such Release). `gh release view` finds drafts by tag too."""
    r = run("release", "view", tag, "--json", "isDraft,tagName")
    if r.returncode != 0:
        text = (r.stderr or "") + (r.stdout or "")
        if "not found" in text.lower() or "HTTP 404" in text:
            return None
        sys.exit(f"cannot read Release {tag}: {text.strip()[:300]}")
    return "draft" if json.loads(r.stdout).get("isDraft") else "published"


NOT_ACCESSIBLE = "Resource not accessible by integration"


def create_draft(args, run=release_upload.gh, sleep=time.sleep, log=print):
    """`gh release create`, with a fallback for a build commit GitHub refuses to tag (#653).
    The Actions token cannot create a tag at some older commits (HTTP 403 "Resource not accessible by
    integration", whatever the token's Contents permission: seen on 2026-12-22 for commits whose
    .github/workflows differ from the recent ones, run 51134095303; main and later commits were fine).
    The data does not depend on the tag's commit, so retry once at the tip of the default branch."""
    if "--target" in args:
        r = run(*args)
        text = (r.stderr or "") + (r.stdout or "")
        if r.returncode == 0:
            return
        if NOT_ACCESSIBLE not in text:
            release_upload.call(args, run, sleep, log=log)  # retries what can pass, or exits
            return
        i = args.index("--target")
        log(f"  tagging {args[i + 1][:12]} refused ({NOT_ACCESSIBLE}); tagging the default branch instead",
            flush=True)
        args = args[:i] + args[i + 2:]
    release_upload.call(args, run, sleep, log=log)


def publish(tag, title, paths, target=None, notes=None, run=release_upload.gh, sleep=time.sleep, log=print):
    """Draft -> upload -> verify -> publish. A published Release is never changed: if `tag` is already
    published this stops (immutable, the tag cannot be used again). A draft left by a failed run of
    the same tag is resumed. cells.json, when given, must describe the other files exactly."""
    expected = expected_assets(paths)
    if CELLS in expected:
        problems, listed = [], set(MANIFESTS)
        for name in MANIFESTS:
            if name not in expected:
                continue
            manifest = routing_data.load(next(p for p in paths if os.path.basename(p) == name))
            problems += check_manifest(manifest, expected)
            listed |= manifest_names(manifest)
        problems += [f"{n}: not listed in {CELLS}" for n in sorted(set(expected) - listed)]
        if problems:
            sys.exit("\n".join(problems[:20]) + f"\n{len(problems)} problem(s): nothing uploaded")
    state = release_state(tag, run)
    if state == "published":
        sys.exit(f"{tag} is already published (immutable): a new build needs a new tag")
    if state is None:
        args = ["release", "create", tag, "--draft", "--prerelease", "--latest=false", "--title", title,
                "--notes", notes or title]
        if target:
            args += ["--target", target]
        create_draft(args, run, sleep, log)
        log(f"{tag}: draft created", flush=True)
    else:
        log(f"{tag}: resuming the draft of a failed run", flush=True)
    # Packs and fuel lists first, cells.json last (only a habit now: nothing is visible before publishing).
    ordered = sorted(paths, key=lambda p: os.path.basename(p) in MANIFESTS)
    release_upload.upload(tag, ordered, run, sleep, log=log)
    problems = verify(release_upload.remote_assets(tag, run, sleep), expected, log)
    if problems:
        sys.exit(f"{tag}: draft not published, {len(problems)} problem(s) (run again to resume):\n"
                 + "\n".join(problems[:20]))
    release_upload.call(["release", "edit", tag, "--draft=false"], run, sleep, log=log)
    if release_state(tag, run) != "published":
        sys.exit(f"{tag}: still a draft after publishing")
    log(f"{tag}: published, {len(expected)} files", flush=True)


def list_releases(run=release_upload.gh, sleep=time.sleep):
    """Every Release of the repository (drafts too, with GH_TOKEN): [{tag, draft, published_at, assets}]."""
    r = release_upload.call(["api", "--paginate", "repos/{owner}/{repo}/releases?per_page=100", "--jq",
                             ".[] | {tag: .tag_name, draft: .draft, published_at: .published_at, "
                             "assets: [.assets[] | {name, state, size, download_count}]}"], run, sleep)
    return [json.loads(line) for line in r.stdout.splitlines() if line.strip()]


def has_cells(rel):
    return any(a["name"] == CELLS and a.get("state", "uploaded") == "uploaded" for a in rel.get("assets", []))


def builds(releases, area_id):
    """The complete published builds of an area, newest first (publication time, then run, attempt)."""
    pattern = build_pattern(area_id)
    found = []
    for rel in releases:
        m = pattern.match(rel["tag"])
        if m and not rel.get("draft") and rel.get("published_at") and has_cells(rel):
            found.append((rel["published_at"], int(m.group(1)), int(m.group(2)), rel["tag"]))
    return [t for *_, t in sorted(found, reverse=True)]


def latest(releases, areas_list):
    """{area id: tag} of the Release the app must read for every area that has a complete build:
    the newest versioned build, else the old fixed Release of the areas file when it holds a
    cells.json (routing-data for Italy, routing-alps...). An area with neither is left out, so the
    index never advertises an empty area (routing-tr, published empty, has no cells.json)."""
    by_tag = {r["tag"]: r for r in releases}
    out = {}
    for a in areas_list:
        found = builds(releases, a["id"])
        if found:
            out[a["id"]] = found[0]
        else:
            legacy = by_tag.get(a["release"])
            if legacy and not legacy.get("draft") and has_cells(legacy):
                out[a["id"]] = a["release"]
    return out


def stats(releases, areas_list):
    """{area id: {"published_at", "downloads"}} of the build the app reads (as latest()): when it
    was published and how many times its assets were downloaded (freshness policy, #665)."""
    by_tag = {r["tag"]: r for r in releases}
    out = {}
    for area_id, tag in latest(releases, areas_list).items():
        rel = by_tag[tag]
        out[area_id] = {"published_at": rel.get("published_at"),
                        "downloads": sum(a.get("download_count", 0) or 0 for a in rel.get("assets", []))}
    return out


def stale(releases, area_id, keep=KEEP, current=None):
    """(published builds to delete, drafts to delete) of an area. The newest `keep` builds stay; so
    does `current` (a draft being published right now)."""
    if keep < 1:
        sys.exit("--keep must be at least 1")
    old = builds(releases, area_id)[keep:]
    pattern = build_pattern(area_id)
    drafts = [r["tag"] for r in releases if r.get("draft") and pattern.match(r["tag"]) and r["tag"] != current]
    return old, drafts


def cleanup(area_id, keep=KEEP, dry_run=False, current=None, run=release_upload.gh, sleep=time.sleep, log=print):
    old, drafts = stale(list_releases(run, sleep), area_id, keep, current)
    for tag in old:
        log(f"{'would delete' if dry_run else 'deleting'} old build {tag}", flush=True)
        if not dry_run:
            # The tag goes too: an immutable Release's tag can never be used again anyway.
            release_upload.call(["release", "delete", tag, "--cleanup-tag", "-y"], run, sleep, log=log)
    for tag in drafts:
        log(f"{'would delete' if dry_run else 'deleting'} draft {tag} of a failed run", flush=True)
        if not dry_run:
            release_upload.call(["release", "delete", tag, "-y"], run, sleep, log=log)
    return old, drafts


def main(argv):
    opts = dict(a[2:].split("=", 1) for a in argv if a.startswith("--") and "=" in a)
    flags = {a[2:] for a in argv if a.startswith("--") and "=" not in a}
    args = [a for a in argv if not a.startswith("--")]
    if len(args) == 4 and args[0] == "tag":
        print(build_tag(args[1], args[2], args[3]))
    elif len(args) >= 4 and args[0] == "publish":
        files = args[3:]
        missing = [f for f in files if not os.path.isfile(f)]
        if missing:
            sys.exit("not a file: " + ", ".join(missing[:5]))
        m = re.search(r"-(\d+-\d+)$", args[1])
        publish(args[1], f"Routing data: {args[2]}", files, target=opts.get("target"),
                notes=NOTES.format(area=args[2], build=m.group(1) if m else args[1]))
    elif len(args) == 2 and args[0] == "published":
        for area_id, tag in latest(list_releases(), routing_areas.areas(args[1])).items():
            print(f"{area_id}={tag}")
    elif len(args) == 2 and args[0] == "cleanup":
        cleanup(args[1], int(opts.get("keep", KEEP)), "dry-run" in flags, opts.get("current"))
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
