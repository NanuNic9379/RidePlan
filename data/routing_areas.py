"""Areas of road data beyond Italy (#14). Standard library only.

  python routing_areas.py matrix  AREAS.json "alps,fr"         -> JSON list of the areas to build
  python routing_areas.py plan    AREAS.json WANTED [CRON]      -> the same, from selectors (below)
  python routing_areas.py config  AREAS.json ID OUT.json       -> config for routing_data.py (sources, bbox)
  python routing_areas.py release AREAS.json ID                -> the old fixed Release tag of the area
  python routing_areas.py index   AREAS.json POLY_DIR IDS OUT.json
                                                               -> the index the app reads (areas.json)

Selectors (plan, #662): area ids, group names ("europe", the monthly batches "west", "central",
"north", "southeast"; "world" and "world-na", "world-sa", "world-af", "world-as", "world-oc", #666),
"all" (every area with a source, but the world areas), "new" (those without a published
build, but the world areas) and "stale" (#665: built more than N days ago, N = the stale_days input, default 7; most
downloaded first; the world areas never). A scheduled run passes its cron line: each line of SCHEDULE builds one batch, so
a month's areas are spread over four days instead of one queue of 25 builds; since #665 it builds
only the areas of its batch that are stale (SCHEDULE_STALE_DAYS), so an area rebuilt by hand a
few days ago is skipped. The skipped areas are listed in the run summary.
The lines of WORLD_SCHEDULE (days that are not Europe's) build one continent of the world each,
the areas never published or older than WORLD_STALE_DAYS (quarterly refresh).

Every area is an independent build with its own cells.json (cells of different builds never mix).
Since immutable releases (#653) every build is a new Release, routing-<id>-<run>-<attempt>
(data/routing_releases.py); "release" in the areas file is the old fixed Release (routing-data,
routing-alps...), still read when an area has no versioned build yet. The build itself is the same
as Italy's: routing_data.py splits it into packs. Italy (id "it") is built by routing-data.yml,
never from here.

The index lists, for every area with a complete published build (IDS: comma-separated id=tag),
the tag of that build, its bounding box and outline (the .poly of the extract as encoded polylines,
same encoding as CountryBorders.kt). Inside the outline the data is complete: the app prefers
the area whose outline holds every stop of the ride, because the 1-degree cells at the edge of
an area also exist where only part of their roads was in the extract.
"""
import datetime
import json
import os
import re
import sys

FORMAT = 1  # change only if the app can no longer read the index

# Encoded polylines with 3 decimals (about 110 m), like the country outlines.
PRECISION = 3

# Same limits as the app: no id or tag can build a path or a URL outside its place.
AREA_ID = re.compile(r"^[a-z0-9][a-z0-9-]{0,31}$")
RELEASE = re.compile(r"^routing-[a-z0-9-]{1,40}$")

# The area built by routing-data.yml (today's Italy). Never rebuilt here.
LEGACY = "it"

# The areas of the rest of the world (#666, data/world_areas.py) are in this group. Nothing builds them
# unless the dispatch names them: an area id, "world" or one of its continent groups (world-na, world-sa,
# world-af, world-as, world-oc, and world-us, world-ca, world-ru, world-cn, world-in, world-br). "all",
# "new", "stale" and the Europe schedule skip them, so adding 59 areas never queues 59 builds by itself.
# Only the WORLD_SCHEDULE lines below build them by themselves, one continent per line.
OPT_IN = "world"

# Monthly schedule (#662): cron line of routing-areas.yml -> the group it builds. Areas in none
# of these groups are built with the first line, so no area is ever left out of the schedule.
SCHEDULE = {
    "0 3 1 * *": "west",
    "0 3 8 * *": "central",
    "0 3 15 * *": "north",
    "0 3 22 * *": "southeast",
}

# World schedule: cron line of routing-areas.yml -> the continent group it builds, on days Europe
# does not use (1, 8, 15, 22), so a world run never queues behind or on top of a European batch
# (the concurrency group keeps only one pending run). Every line runs monthly but builds only the
# areas never published (a first build that failed or was never done is picked up within a month)
# or older than WORLD_STALE_DAYS, so each area is rebuilt about once a quarter. Asia (25 areas) is
# on the 25th, the longest batch, with the most days before the next European run on the 1st.
WORLD_SCHEDULE = {
    "0 3 4 * *": "world-na",
    "0 3 11 * *": "world-sa",
    "0 3 18 * *": "world-af",
    "0 3 25 * *": "world-as",
    "0 3 28 * *": "world-oc",
}
WORLD_STALE_DAYS = 90

# Freshness policy (#665). The age an area may reach before a scheduled run rebuilds it: this many
# days for the most downloaded half of the areas, twice as many for the rest (few people download
# them, an older build is fine). Manual "stale" runs use their own N for the popular half.
SCHEDULE_STALE_DAYS = 14
RARELY_DOWNLOADED_FACTOR = 2


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def areas(path):
    """The areas of the file, checked: unique ids, valid tags, a bbox of four numbers."""
    out = load(path)["areas"]
    seen = set()
    for a in out:
        if not AREA_ID.match(a["id"]) or a["id"] in seen:
            sys.exit(f"invalid or repeated area id: {a['id']!r}")
        seen.add(a["id"])
        if not RELEASE.match(a["release"]):
            sys.exit(f"invalid Release tag for {a['id']}: {a['release']!r}")
        box = a["bbox"]
        if len(box) != 4 or not (box[0] < box[2] and box[1] < box[3]):
            sys.exit(f"invalid bbox for {a['id']}: {box}")
    return out


def find(path, area_id):
    for a in areas(path):
        if a["id"] == area_id:
            return a
    sys.exit(f"unknown area: {area_id}")


def sources(a):
    """The extracts of an area: "sources" (merged into one build, #270) or the single "source"."""
    return a.get("sources") or ([a["source"]] if a.get("source") else [])


def buildable(path, wanted):
    """The ids of `wanted` (comma-separated), checked: known, with a source, not Italy."""
    ids = [w.strip() for w in wanted.split(",") if w.strip()]
    if not ids:
        sys.exit("no area given")
    out = []
    for area_id in ids:
        a = find(path, area_id)
        if area_id == LEGACY:
            sys.exit("Italy is built by routing-data.yml, not here")
        if not sources(a):
            sys.exit(f"area {area_id} has no source")
        if area_id not in out:
            out.append(area_id)
    return out


def matrix(path, wanted):
    print(json.dumps(buildable(path, wanted)))


def parse_time(text):
    return datetime.datetime.fromisoformat(text.replace("Z", "+00:00"))


def stale_ids(ids, stats, days, now=None, rare_factor=None):
    """(stale ids, skipped) among `ids`: stale = no published build, or one older than the allowed
    age. `stats`: {id: {"published_at": ISO time, "downloads": n}} (routing_releases.stats). The
    allowed age is `days` for the areas downloaded at least as often as the median, twice as long
    for the others (`rare_factor` replaces the 2, e.g. 1 for the world schedule). skipped: [(id, age in days, allowed days, downloads)]."""
    now = now or datetime.datetime.now(datetime.timezone.utc)
    factor = RARELY_DOWNLOADED_FACTOR if rare_factor is None else rare_factor
    counts = sorted(stats.get(i, {}).get("downloads", 0) for i in ids)
    median = counts[len(counts) // 2] if counts else 0
    picked, skipped = [], []
    for i in ids:
        st = stats.get(i)
        if not st or not st.get("published_at"):
            picked.append(i)
            continue
        age = (now - parse_time(st["published_at"])).total_seconds() / 86400
        allowed = days if st.get("downloads", 0) >= median else days * factor
        if age > allowed:
            picked.append(i)
        else:
            skipped.append((i, round(age, 1), allowed, st.get("downloads", 0)))
    return picked, skipped


def select(areas_list, wanted, published=(), cron="", stats=None, stale_days=7, now=None, skipped=None):
    """The ids to build, biggest download first (the long builds start first; with `stats`, the
    most downloaded areas first): `wanted` is a comma-separated list of selectors, `published` the
    ids with a published build (for "new"), `cron` the schedule line of a scheduled run (then
    `wanted` is ignored), `stats` the build date and download count of every published area (for
    "stale" and for a scheduled run, #665). `skipped`: a list that receives the areas left out
    because they are fresh."""
    by_id = {a["id"]: a for a in areas_list}
    named = [a["id"] for a in areas_list if a["id"] != LEGACY and sources(a)]
    # What "all", "new", "stale" and the schedule build: not the opt-in areas (#666).
    can = [i for i in named if OPT_IN not in by_id[i].get("groups", [])]
    groups = {g for a in areas_list for g in a.get("groups", [])}
    if cron in WORLD_SCHEDULE:
        # A continent of the world: never published or older than WORLD_STALE_DAYS (no
        # "rarely downloaded" extra wait: the whole world follows the same quarter).
        picked = [i for i in named if WORLD_SCHEDULE[cron] in by_id[i].get("groups", [])]
        if stats is not None:
            picked, left = stale_ids(picked, stats, WORLD_STALE_DAYS, now, rare_factor=1)
            if skipped is not None:
                skipped += left
    elif cron:
        if cron not in SCHEDULE:
            sys.exit(f"unknown schedule: {cron!r}")
        batches = set(SCHEDULE.values())
        first = cron == next(iter(SCHEDULE))
        picked = [i for i in can if SCHEDULE[cron] in by_id[i].get("groups", [])
                  or (first and not batches & set(by_id[i].get("groups", [])))]
        if stats is not None:
            picked, left = stale_ids(picked, stats, SCHEDULE_STALE_DAYS, now)
            if skipped is not None:
                skipped += left
    else:
        picked = []
        for w in (w.strip() for w in wanted.split(",")):
            if not w:
                continue
            if w == "all":
                ids = can
            elif w == "stale":
                if stats is None:
                    sys.exit("stale needs the build dates of the published areas")
                ids, left = stale_ids(can, stats, stale_days, now)
                if skipped is not None:
                    skipped += left
            elif w == "new":
                ids = [i for i in can if i not in published]
            elif w in by_id:
                if w == LEGACY:
                    sys.exit("Italy is built by routing-data.yml, not here")
                if w not in named:
                    sys.exit(f"area {w} has no source")
                ids = [w]
            elif w in groups:
                ids = [i for i in named if w in by_id[i].get("groups", [])]
            else:
                sys.exit(f"unknown area or group: {w}")
            picked += [i for i in ids if i not in picked]
    downloads = (lambda i: stats.get(i, {}).get("downloads", 0)) if stats is not None else (lambda i: 0)
    return sorted(picked, key=lambda i: (-downloads(i), -by_id[i].get("download_mb", 0)))


def summary(picked, skipped):
    """Markdown for the run summary: what is built, what is skipped as fresh (#665)."""
    lines = [f"### Areas to build: {len(picked)}", ", ".join(picked) or "none", ""]
    if skipped:
        lines += [f"### Skipped, built recently: {len(skipped)}", "| area | age (days) | rebuilt after (days) | downloads |",
                  "|---|---|---|---|"]
        lines += [f"| {i} | {age} | {allowed} | {n} |" for i, age, allowed, n in skipped]
    return "\n".join(lines) + "\n"


def plan(path, wanted, cron="", stale_days="7"):
    """Prints the JSON list of the ids to build. Asks GitHub for the published builds only for "new",
    "stale" and scheduled runs; the skipped fresh areas go to the job summary."""
    list_ = areas(path)
    selectors = [w.strip() for w in wanted.split(",")]
    published, stats = (), None
    if cron or "new" in selectors or "stale" in selectors:
        import routing_releases  # noqa: needs gh and GH_TOKEN
        releases = routing_releases.list_releases()
        published = routing_releases.latest(releases, list_)
        stats = routing_releases.stats(releases, list_)
    skipped = []
    picked = select(list_, wanted, published, cron, stats, float(stale_days or 7), skipped=skipped)
    print(json.dumps(picked))
    if stats is not None:
        text = summary(picked, skipped)
        print(text, file=sys.stderr)
        if os.environ.get("GITHUB_STEP_SUMMARY"):
            with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as f:
                f.write(text)


def config(path, area_id, out_path):
    """The config routing_data.py expects (same keys as routing-data.json; poly: outline of the extract, #60).
    sources: every extract of the area, the workflow merges them into one file (#270)."""
    a = find(path, area_id)
    urls = sources(a)
    if not urls:
        sys.exit(f"area {area_id} has no source")
    with open(out_path, "w", encoding="utf-8") as f:
        # clip: cut the merged extracts to poly (osmium extract), for areas made of a core and the
        # border strips of its neighbours (#660): the outline is then exactly where the data is.
        json.dump({"source": urls[0], "sources": urls, "bbox": a["bbox"], "poly": a.get("poly", ""),
                   "clip": bool(a.get("clip"))}, f, indent=2)


def release(path, area_id):
    print(find(path, area_id)["release"])


def parse_poly(text):
    """Osmosis .poly: [(is_hole, [(lon, lat), ...]), ...]. Sections starting with '!' are holes."""
    lines = [line.strip() for line in text.splitlines()]
    rings, i = [], 1  # line 0 is the polygon name
    while i < len(lines):
        head = lines[i]
        i += 1
        if not head or head == "END":
            continue
        ring = []
        while i < len(lines) and lines[i] != "END":
            parts = lines[i].split()
            if len(parts) >= 2:
                ring.append((float(parts[0]), float(parts[1])))
            i += 1
        i += 1  # the section's END
        if len(ring) > 1 and ring[0] == ring[-1]:
            ring = ring[:-1]
        if len(ring) >= 3:
            rings.append((head.startswith("!"), ring))
    if not any(not hole for hole, _ in rings):
        raise ValueError("no outer ring in the polygon")
    return rings


def encode(ring):
    """Google encoded polyline of (lon, lat) points, latitude first, PRECISION decimals."""
    factor = 10 ** PRECISION
    out, last = [], (0, 0)
    for lon, lat in ring:
        cur = (round(lat * factor), round(lon * factor))
        for v in (cur[0] - last[0], cur[1] - last[1]):
            v = ~(v << 1) if v < 0 else v << 1
            while v >= 0x20:
                out.append(chr((0x20 | (v & 0x1F)) + 63))
                v >>= 5
            out.append(chr(v + 63))
        last = cur
    return "".join(out)


def outline_bbox(rings):
    pts = [p for hole, ring in rings if not hole for p in ring]
    return [min(p[0] for p in pts), min(p[1] for p in pts), max(p[0] for p in pts), max(p[1] for p in pts)]


def index_data(areas_list, polys, published):
    """The index: only areas with a published build, in the order of the areas file. `published`:
    {id: Release tag of its latest complete build} (a set of ids: the fixed tag of the areas file)."""
    if not isinstance(published, dict):
        published = {i: None for i in published}
    entries = []
    for a in areas_list:
        if a["id"] not in published:
            continue
        tag = published[a["id"]] or a["release"]
        if not RELEASE.match(tag):
            sys.exit(f"invalid Release tag for {a['id']}: {tag!r}")
        entry = {"id": a["id"], "name": a["name"], "release": tag, "bbox": a["bbox"]}
        rings = polys.get(a["id"])
        if rings:
            # Holes are plain rings too: the app uses the even-odd rule.
            entry["bbox"] = [round(v, 3) for v in outline_bbox(rings)]
            entry["outline"] = {"precision": PRECISION, "rings": [encode(r) for _, r in rings]}
        entries.append(entry)
    return {"format": FORMAT, "areas": entries}


def index(path, poly_dir, published_ids, out_path):
    """POLY_DIR/<id>.poly for every area that has one (a missing outline only means bbox only).
    IDS: comma-separated "id=tag" (the build to read, data/routing_releases.py published) or bare ids."""
    published = {}
    for p in (p.strip() for p in published_ids.replace("\n", ",").split(",")):
        if p:
            area_id, _, tag = p.partition("=")
            published[area_id] = tag or None
    polys = {}
    for a in areas(path):
        try:
            with open(f"{poly_dir}/{a['id']}.poly", encoding="utf-8") as f:
                polys[a["id"]] = parse_poly(f.read())
        except (OSError, ValueError) as e:
            print(f"note: no outline for {a['id']}: {e}")
    data = index_data(areas(path), polys, published)
    if not data["areas"]:
        sys.exit("no published area: nothing to index")
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=1)
    print(", ".join(f"{e['id']} ({len(e.get('outline', {}).get('rings', []))} rings)" for e in data["areas"]))


if __name__ == "__main__":
    cmd, args = sys.argv[1], sys.argv[2:]
    {"matrix": matrix, "plan": plan, "config": config, "release": release, "index": index}[cmd](*args)
