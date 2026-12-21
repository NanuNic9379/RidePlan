"""Areas of road data beyond Italy (#14). Standard library only.

  python routing_areas.py matrix  AREAS.json "alps,fr"         -> JSON list of the areas to build
  python routing_areas.py plan    AREAS.json WANTED [CRON]      -> the same, from selectors (below)
  python routing_areas.py config  AREAS.json ID OUT.json       -> config for routing_data.py (sources, bbox)
  python routing_areas.py release AREAS.json ID                -> the old fixed Release tag of the area
  python routing_areas.py index   AREAS.json POLY_DIR IDS OUT.json
                                                               -> the index the app reads (areas.json)

Selectors (plan, #662): area ids, group names ("europe", the monthly batches "west", "central",
"north", "southeast"), "all" (every area with a source) and "new" (those without a published
build). A scheduled run passes its cron line: each line of SCHEDULE builds one batch, so a month's
areas are spread over four days instead of one queue of 25 builds.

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
import json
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

# Monthly schedule (#662): cron line of routing-areas.yml -> the group it builds. Areas in none
# of these groups are built with the first line, so no area is ever left out of the schedule.
SCHEDULE = {
    "0 3 1 * *": "west",
    "0 3 8 * *": "central",
    "0 3 15 * *": "north",
    "0 3 22 * *": "southeast",
}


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


def select(areas_list, wanted, published=(), cron=""):
    """The ids to build, biggest download first (the long builds start first): `wanted` is a
    comma-separated list of selectors, `published` the ids with a published build (for "new"),
    `cron` the schedule line of a scheduled run (then `wanted` is ignored)."""
    by_id = {a["id"]: a for a in areas_list}
    can = [a["id"] for a in areas_list if a["id"] != LEGACY and sources(a)]
    groups = {g for a in areas_list for g in a.get("groups", [])}
    if cron:
        if cron not in SCHEDULE:
            sys.exit(f"unknown schedule: {cron!r}")
        batches = set(SCHEDULE.values())
        first = cron == next(iter(SCHEDULE))
        picked = [i for i in can if SCHEDULE[cron] in by_id[i].get("groups", [])
                  or (first and not batches & set(by_id[i].get("groups", [])))]
    else:
        picked = []
        for w in (w.strip() for w in wanted.split(",")):
            if not w:
                continue
            if w == "all":
                ids = can
            elif w == "new":
                ids = [i for i in can if i not in published]
            elif w in by_id:
                if w == LEGACY:
                    sys.exit("Italy is built by routing-data.yml, not here")
                if w not in can:
                    sys.exit(f"area {w} has no source")
                ids = [w]
            elif w in groups:
                ids = [i for i in can if w in by_id[i].get("groups", [])]
            else:
                sys.exit(f"unknown area or group: {w}")
            picked += [i for i in ids if i not in picked]
    return sorted(picked, key=lambda i: -by_id[i].get("download_mb", 0))


def plan(path, wanted, cron=""):
    """Prints the JSON list of the ids to build. Asks GitHub for the published builds only for "new"."""
    published = ()
    if not cron and "new" in [w.strip() for w in wanted.split(",")]:
        import routing_releases  # noqa: needs gh and GH_TOKEN
        published = routing_releases.latest(routing_releases.list_releases(), areas(path))
    print(json.dumps(select(areas(path), wanted, published, cron)))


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
