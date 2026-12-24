"""Helpers for the routing data pipeline (#3, #45). Standard library only.

  python routing_data.py source CONFIG.json                     -> URL of the OpenStreetMap data
  python routing_data.py poly   CONFIG.json                     -> URL of the outline of the extract (.poly), or nothing
  python routing_data.py cells  CONFIG.json TILES_DIR OUTDIR BUILD OSM_DATE VALHALLA [FUEL.geojsonseq]
                                [--outline=AREA.poly] [--notes=road-notes.json] [--places=places.tsv.gz]
                                [--split=yes]
                                                               -> one .zip pack per grid cell, plus cells.json
                                                                  (and one fuel station list per cell, #7);
                                                                  with --split also the packs of format 2 and cells-v2.json
  python routing_data.py stale  CELLS.json < NAMES             -> old packs to remove from the Release
  python routing_data.py verify-md5 PBF CHECKSUM            -> fail if a download differs from its MD5

The data is built once for the whole of Italy, so downloaded cells always fit together
(same build = same numbering of roads and junctions at the edges).
The Valhalla tile directory is then split into packs:
  - one pack per 1-degree cell (the level-1 tile plus its 16 level-2 tiles);
  - one pack per 4-degree block with the main roads (level 0), shared by the cells inside it.
The app downloads only the packs around the ride and puts them all into the same directory.

Route first (#898): with --split the build also publishes the same data in two packs per cell, apart:
`s1-<cell id>-<build>.zip` holds the level-1 tile (main roads of the cell, enough to compute a route) and
`s2-<cell id>-<build>.zip` the 16 level-2 tiles (local roads, about 84% of the bytes), both listed in
`cells-v2.json` (format 2; level 1 and level 2 packs share the cell number: l1-752, l2-752; the level-0
blocks, fuel lists, road notes and places are the very same files). `cells.json` and its combined cell
packs stay exactly as before, so app versions that do not know format 2 keep working; newer apps read
cells-v2.json when it exists and fall back to cells.json. The combined packs can go once those app
versions are retired (the Release then holds the split packs only).

Fuel stations (#7): Valhalla keeps no points of interest, so the stations (amenity=fuel, from
`osmium export ... -f geojsonseq`) go into a small text file per 4-degree block (#653), with a
`#cell<TAB>l1-<id>` section per 1-degree cell. Each cell's manifest entry names its block's file under
"fuel". Every cell gets a section, even an empty one: on the phone a missing section means "unknown",
never "no stations". Builds before #653 had one `fuel-l1-<cell>` file per cell: apps read both, and
app versions that only know the per-cell names ignore a block file (fuel stations unknown there).
Fewer files matter: the GitHub secondary rate limit rejected hundreds of small uploads.

Only packs that meet the area are published (#60): ferry lines leave the extract and Valhalla
builds small packs where they go (Balearics, Tunisia, Sardinia...). Those "ferry ends" are dropped,
measured on the outline of the extract (--outline, grown by OUTLINE_MARGIN) or, without one, on the
config bbox. The tile numbering check then compares bytes, not pack counts. (Clipping roads.osm.pbf
with `osmium extract -p` before the build was the alternative: it would also cut the ferry lines
that start inside the area, and costs one more pass over the data. Dropping packs keeps the build
as it is and only changes what is published.)

Road notes (#61): with --notes, cells.json lists road-notes.json with its size and SHA-256, so the
app keeps only the exact file of this build.

Place index (#90): with --places, cells.json lists places.tsv.gz (data/places.py) the same way,
under "places". One file per area, so search works on the whole area once its road data is on
the phone. App versions without #90 ignore the extra field; builds without it still work in the
app, which then offers only the online search.
"""
import hashlib
import json
import os
import re
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # also under `python -I`
from routing_areas import parse_poly  # noqa: E402

FORMAT = 1  # change only if the app can no longer read the manifest
FORMAT_SPLIT = 2  # cells-v2.json: level 1 and level 2 packs apart (#898)
SPLIT_MANIFEST = "cells-v2.json"

# Tile side in degrees for each Valhalla level (world grid with origin -180, -90).
TILE_SIZE = {0: 4.0, 1: 1.0, 2: 0.25}

# A tile inside the directory: level/digits in groups of three.gph, e.g. 2/000/752/345.gph
TILE_PATH = re.compile(r"^([012])/((?:\d{3}/)*\d{3})\.gph$")

# A published pack: l<level>-<tile id>-<build>.zip
PACK_FILE = re.compile(r"^l[01]-\d+-[\w.]+\.zip$")

# A published fuel station list (#7): fuel-l1-<cell id>-<build>.tsv (one per cell, builds before #653) or
# fuel-l0-<block id>-<build>.tsv (one per 4-degree block, all its cells in sections).
FUEL_FILE = re.compile(r"^fuel-l[01]-\d+-[\w.]+\.tsv$")

# A bigger block list is refused by the app (RouteService.MAX_FUEL_BYTES): fail the build instead.
MAX_FUEL_BLOCK_BYTES = 4_000_000

# Section line of a block list: `#cell<TAB>l1-<cell id>`, followed by the stations of that cell.
FUEL_CELL_MARK = "#cell"

# First line of a fuel file: format and columns. Change the number only if the app can no longer read it.
FUEL_HEADER = "#rideplan-fuel 1\tlat\tlon\tbrand\tname"

# Stations closer than this (degrees, about 30 m) are the same one mapped twice (point and area).
FUEL_SAME = 0.0003

# GitHub Release limits (#14): each file under 2 GiB, at most 1000 files per Release. During an
# update the new packs sit next to the old ones before these are removed, so twice the packs
# (plus cells.json) must fit. Checked before publishing, so a too-big area fails the build
# instead of leaving a half-uploaded Release.
MAX_ASSET_BYTES = 2 * 1024 ** 3
MAX_RELEASE_ASSETS = 1000

# Same limit as the app (RoadNotes.MAX_BYTES): a bigger file would be refused on the phone.
MAX_NOTES_BYTES = 16_000_000

# Same limit as the app (PlaceIndex.MAX_BYTES) and data/places.py.
MAX_PLACES_BYTES = 32_000_000

# A pack is kept when its square meets the outline grown by this much (degrees, about 10 km):
# cells along the edge hold part of the area's roads.
OUTLINE_MARGIN = 0.1


def release_problems(packs):
    """What would not fit in one Release; empty list if everything is fine."""
    problems = [f"{p['file']} is {p['bytes'] / 1e9:.2f} GB, over the 2 GiB per-file limit"
                for p in packs if p["bytes"] >= MAX_ASSET_BYTES]
    # Each cell carries a fuel station list (#7), shared by the cells of a 4-degree block: one file per block.
    files = len(packs) + len({p["fuel"]["file"] for p in packs if "fuel" in p})
    # Plus cells.json, road-notes.json (#13) and places.tsv.gz (#90), replaced in place.
    if 2 * files + 3 > MAX_RELEASE_ASSETS:
        problems.append(f"{len(packs)} packs and their side files: an update needs {2 * files + 3} files, "
                        f"over the {MAX_RELEASE_ASSETS}-file limit of a Release; split the area")
    return problems


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def verify_md5(data_path, checksum_path):
    """Fail unless data_path matches the MD5 published in checksum_path."""
    with open(checksum_path, encoding="ascii") as f:
        fields = f.read().split()
    if not fields or not re.fullmatch(r"[0-9a-fA-F]{32}", fields[0]):
        raise ValueError(f"invalid MD5 checksum file: {checksum_path}")
    expected = fields[0].lower()
    digest = hashlib.md5()
    with open(data_path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            digest.update(chunk)
    actual = digest.hexdigest()
    if actual != expected:
        raise ValueError(f"MD5 checksum mismatch for {data_path}: expected {expected}, got {actual}")
    return actual


def verify_md5_cli(data_path, checksum_path):
    print(f"MD5 checksum OK: {verify_md5(data_path, checksum_path)}")


def source(config_path):
    """The extracts to download, one URL per line: several are merged into one build (#270)."""
    cfg = load(config_path)
    for url in cfg.get("sources") or [cfg["source"]]:
        print(url)


def poly(config_path):
    print(load(config_path).get("poly", ""))


def tile_bbox(level, tile_id):
    """lon min, lat min, lon max, lat max of the tile."""
    size = TILE_SIZE[level]
    cols = int(round(360 / size))
    row, col = divmod(tile_id, cols)
    lon, lat = -180 + col * size, -90 + row * size
    return [lon, lat, lon + size, lat + size]


def tile_id_at(level, lon, lat):
    size = TILE_SIZE[level]
    cols = int(round(360 / size))
    return int((lat + 90) // size) * cols + int((lon + 180) // size)


def intersects(a, b):
    return a[0] < b[2] and b[0] < a[2] and a[1] < b[3] and b[1] < a[3]


def inside(rings, lon, lat):
    """Even-odd rule over every ring (holes included), like the app."""
    hit = False
    for ring in rings:
        j = len(ring) - 1
        for i in range(len(ring)):
            (xi, yi), (xj, yj) = ring[i], ring[j]
            if (yi > lat) != (yj > lat) and lon < xi + (lat - yi) / (yj - yi) * (xj - xi):
                hit = not hit
            j = i
    return hit


def _crosses(p1, p2, q1, q2):
    def side(a, b, c):
        v = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
        return (v > 0) - (v < 0)
    a, b, c, d = side(p1, p2, q1), side(p1, p2, q2), side(q1, q2, p1), side(q1, q2, p2)
    if a == b == c == d == 0:  # on one line: they meet only if they overlap
        return (min(p1[0], p2[0]) <= max(q1[0], q2[0]) and min(q1[0], q2[0]) <= max(p1[0], p2[0])
                and min(p1[1], p2[1]) <= max(q1[1], q2[1]) and min(q1[1], q2[1]) <= max(p1[1], p2[1]))
    return a * b <= 0 and c * d <= 0


def meets(box, rings, margin=OUTLINE_MARGIN):
    """True if the square `box` grown by `margin` degrees touches the outline `rings` ([[(lon, lat)]])."""
    b = [box[0] - margin, box[1] - margin, box[2] + margin, box[3] + margin]
    corners = [(b[0], b[1]), (b[2], b[1]), (b[2], b[3]), (b[0], b[3])]
    if any(inside(rings, x, y) for x, y in corners):
        return True
    for ring in rings:
        if any(b[0] <= x <= b[2] and b[1] <= y <= b[3] for x, y in ring):
            return True
        for i in range(len(ring)):
            if any(_crosses(ring[i - 1], ring[i], corners[k - 1], corners[k]) for k in range(4)):
                return True
    return False


def split_area(sizes, area_bbox, rings=None):
    """The packs ({(level, id): tile bytes}) that meet the area, and the sorted ones outside it
    (ferry ends). Exits when most bytes fall outside: then the tile numbering is wrong, not the ferries."""
    if rings:
        kept = {k for k in sizes if meets(tile_bbox(*k), rings)}
    else:
        kept = {k for k in sizes if intersects(tile_bbox(*k), area_bbox)}
    dropped = sorted(set(sizes) - kept)
    kept_bytes = sum(sizes[k] for k in kept)
    total = sum(sizes.values())
    if not any(level == 1 for level, _ in kept) or kept_bytes * 2 < total:
        sys.exit(f"{len(dropped)} of {len(sizes)} packs ({(total - kept_bytes) / 1e6:.1f} of {total / 1e6:.1f} MB) "
                 "outside the covered area: wrong tile numbering?")
    return kept, dropped


def notes_entry(path, limit=MAX_NOTES_BYTES):
    """The cells.json entry of road-notes.json (#61) or places.tsv.gz (#90): name in the Release, size, SHA-256."""
    size = os.path.getsize(path)
    if not 0 < size <= limit:
        sys.exit(f"{path} is {size} bytes: the app reads only 1 to {limit}")
    return {"file": os.path.basename(path), "bytes": size, "sha256": sha256(path)}


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def centroid(geometry):
    """A representative point of a GeoJSON geometry: the point itself, or the mean of the outer ring's vertices."""
    kind, coords = geometry.get("type"), geometry.get("coordinates")
    if kind == "Point":
        return coords
    if kind == "LineString":
        ring = coords
    elif kind == "Polygon":
        ring = coords[0] if coords else None
    elif kind == "MultiPolygon":
        ring = coords[0][0] if coords and coords[0] else None
    else:
        return None
    if not ring:
        return None
    if len(ring) > 1 and ring[0] == ring[-1]:
        ring = ring[:-1]
    return [sum(p[0] for p in ring) / len(ring), sum(p[1] for p in ring) / len(ring)]


def clean(text):
    """A tag value fit for one TSV field."""
    return " ".join(str(text or "").replace("\t", " ").split())[:80]


def sells_petrol(tags):
    """False only when the tags say there is no petrol (e.g. gas only): unknown counts as yes."""
    petrol = ("fuel:octane_95", "fuel:octane_98", "fuel:octane_100", "fuel:e5", "fuel:e10")
    if any(tags.get(k) == "yes" for k in petrol):
        return True
    return tags.get("fuel:octane_95") != "no"


def fuel_stations(path):
    """Stations from a GeoJSON sequence: [(lon, lat, brand, name)], without private, disused or duplicate ones."""
    stations, seen = [], set()
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip().lstrip("\x1e")
            if not line:
                continue
            feature = json.loads(line)
            tags = feature.get("properties") or {}
            if tags.get("amenity") != "fuel" or tags.get("access") in ("private", "no"):
                continue
            if tags.get("disused") == "yes" or not sells_petrol(tags):
                continue
            point = centroid(feature.get("geometry") or {})
            if not point:
                continue
            lon, lat = round(point[0], 5), round(point[1], 5)
            key = (round(lon / FUEL_SAME), round(lat / FUEL_SAME))
            if key in seen:
                continue
            seen.add(key)
            stations.append((lon, lat, clean(tags.get("brand") or tags.get("operator")), clean(tags.get("name"))))
    return stations


def fuel_rows(rows):
    """The lines of one cell: lat, lon, brand, name, sorted."""
    return [f"{lat}\t{lon}\t{brand}\t{name}\n" for lat, lon, brand, name in sorted(rows)]


def write_fuel(outdir, build, cell_ids, stations):
    """The fuel lists, one file per 4-degree block with a section per cell (#653: a file per cell made
    ~30,000 uploads for the planet and hit the GitHub secondary rate limit). Empty cells get a section
    too. Returns {cell id: manifest entry}; the cells of a block share the entry of its file."""
    by_cell = {cell: [] for cell in cell_ids}
    for lon, lat, brand, name in stations:
        cell = tile_id_at(1, lon, lat)
        if cell in by_cell:
            by_cell[cell].append((lat, lon, brand, name))
    blocks = {}
    for cell in sorted(by_cell):
        b = tile_bbox(1, cell)
        blocks.setdefault(tile_id_at(0, (b[0] + b[2]) / 2, (b[1] + b[3]) / 2), []).append(cell)
    entries = {}
    for block, cells_of_block in sorted(blocks.items()):
        file = f"fuel-l0-{block}-{build}.tsv"
        path = os.path.join(outdir, file)
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write(FUEL_HEADER + "\n")
            for cell in cells_of_block:
                f.write(f"{FUEL_CELL_MARK}\tl1-{cell}\n")
                f.writelines(fuel_rows(by_cell[cell]))
        size = os.path.getsize(path)
        if size > MAX_FUEL_BLOCK_BYTES:
            sys.exit(f"{file} is {size} bytes: the app reads fuel lists up to {MAX_FUEL_BLOCK_BYTES}")
        entry = {"file": file, "bytes": size, "sha256": sha256(path)}
        for cell in cells_of_block:
            entries[cell] = entry
    return entries


def write_pack(path, tiles_dir, rels):
    """Zips the tiles `rels` (relative paths) into `path`; returns the tile bytes (space used once extracted)."""
    tile_bytes = 0
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for rel in sorted(rels):
            full = os.path.join(tiles_dir, rel)
            tile_bytes += os.path.getsize(full)
            z.write(full, rel)
    return tile_bytes


def split_packs(groups, tiles_dir, outdir, build, fuel):
    """The packs of format 2 (#898) for every 1-degree cell of `groups`: the level-1 tile alone ("l1-<id>",
    file s1-...) and the level-2 tiles ("l2-<id>", file s2-..., none for a cell without local roads).
    The level-0 blocks are not repeated here: the same pack file serves both formats."""
    out = []
    for (level, tile_id), rels in sorted(groups.items()):
        if level != 1:
            continue
        for pack_level, prefix in ((1, "1/"), (2, "2/")):
            part = [r for r in rels if r.startswith(prefix)]
            if not part:
                continue
            file = f"s{pack_level}-{tile_id}-{build}.zip"
            path = os.path.join(outdir, file)
            tile_bytes = write_pack(path, tiles_dir, part)
            pack = {
                "id": f"l{pack_level}-{tile_id}",
                "level": pack_level,
                "bbox": tile_bbox(1, tile_id),
                "file": file,
                "bytes": os.path.getsize(path),
                "tileBytes": tile_bytes,
                "sha256": sha256(path),
            }
            if pack_level == 1 and tile_id in fuel:
                pack["fuel"] = fuel[tile_id]
            out.append(pack)
    return out


def cells(config_path, tiles_dir, outdir, build, osm_date, valhalla, fuel_path=None, outline=None, notes=None,
          places=None, split=None):
    area = load(config_path)["bbox"]
    groups = {}  # (pack level, id) -> [relative paths]
    sizes = {}  # (pack level, id) -> tile bytes
    for root, _, files in os.walk(tiles_dir):
        for name in files:
            rel = os.path.relpath(os.path.join(root, name), tiles_dir).replace(os.sep, "/")
            m = TILE_PATH.match(rel)
            if not m:
                continue  # indexes and other build files: the app does not need them
            level, tile_id = int(m.group(1)), int(m.group(2).replace("/", ""))
            if level == 0:
                key = (0, tile_id)
            else:
                # The 1-degree cell containing the tile (from its centre, to avoid the edge).
                b = tile_bbox(level, tile_id)
                key = (1, tile_id_at(1, (b[0] + b[2]) / 2, (b[1] + b[3]) / 2))
            groups.setdefault(key, []).append(rel)
            sizes[key] = sizes.get(key, 0) + os.path.getsize(os.path.join(root, name))
    if not any(level == 1 for level, _ in groups):
        sys.exit("no cell built")

    # Ferry ends (Tunisia, Balearics, Corsica...) are not published; a numbering mistake, which
    # would send the cells to the other side of the world, still stops the build.
    rings = None
    if outline:
        with open(outline, encoding="utf-8") as f:
            rings = [ring for _, ring in parse_poly(f.read())]
    kept, dropped = split_area(sizes, area, rings)
    for level, tile_id in dropped:
        print(f"note: ferry end dropped, pack l{level}-{tile_id} outside the area: {tile_bbox(level, tile_id)}")
    print(f"{len(dropped)} ferry-end packs dropped ({sum(sizes[k] for k in dropped) / 1e6:.2f} MB), "
          f"{len(kept)} kept, measured on the {'outline' if rings else 'bbox'}")
    groups = {k: v for k, v in groups.items() if k in kept}

    os.makedirs(outdir, exist_ok=True)
    fuel = {}
    if fuel_path:
        stations = fuel_stations(fuel_path)
        fuel = write_fuel(outdir, build, [tile_id for level, tile_id in groups if level == 1], stations)
        print(f"{len(stations)} fuel stations in {len(fuel)} cells, {len({e['file'] for e in fuel.values()})} files")
    packs = []
    for (level, tile_id), rels in sorted(groups.items()):
        bbox = tile_bbox(level, tile_id)
        file = f"l{level}-{tile_id}-{build}.zip"
        path = os.path.join(outdir, file)
        tile_bytes = write_pack(path, tiles_dir, rels)
        pack = {
            "id": f"l{level}-{tile_id}",
            "level": level,
            "bbox": bbox,
            "file": file,
            "bytes": os.path.getsize(path),
            "tileBytes": tile_bytes,  # space used on the phone after extraction
            "sha256": sha256(path),
        }
        if level == 1 and tile_id in fuel:
            pack["fuel"] = fuel[tile_id]
        packs.append(pack)
    detail = split_packs(groups, tiles_dir, outdir, build, fuel) if split else []
    # Both formats sit in the same Release: the budget counts the files of both.
    problems = release_problems(packs + detail)
    if problems:
        sys.exit("\n".join(problems))
    data = {"format": FORMAT, "build": build, "osmDate": osm_date, "valhalla": valhalla, "packs": packs}
    if notes:
        data["roadNotes"] = notes_entry(notes)
    if places:
        data["places"] = notes_entry(places, MAX_PLACES_BYTES)
    with open(os.path.join(outdir, "cells.json"), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
    if detail:
        v2 = dict(data, format=FORMAT_SPLIT, packs=[p for p in packs if p["level"] == 0] + detail)
        with open(os.path.join(outdir, SPLIT_MANIFEST), "w", encoding="utf-8") as f:
            json.dump(v2, f, indent=2)
        l2 = [p for p in detail if p["level"] == 2]
        print(f"format 2: {len(detail)} packs, level 1 {sum(p['bytes'] for p in detail if p['level'] == 1) / 1e6:.0f} MB, "
              f"level 2 {sum(p['bytes'] for p in l2) / 1e6:.0f} MB")
    cell_sizes = sorted(p["bytes"] for p in packs if p["level"] == 1)
    print(f"{len(packs)} packs, {sum(p['bytes'] for p in packs) / 1e6:.0f} MB in total; "
          f"average cell {sum(cell_sizes) / len(cell_sizes) / 1e6:.1f} MB, largest {cell_sizes[-1] / 1e6:.1f} MB")
    for p in packs:
        if p["level"] == 0:
            print(f"main roads {p['id']}: {p['bytes'] / 1e6:.1f} MB")


def stale_names(packs, names):
    """From the Release file names, those of packs and fuel lists no longer in the manifest `packs`."""
    keep = {p["file"] for p in packs} | {p["fuel"]["file"] for p in packs if "fuel" in p}  # one fuel file per block
    return [name for name in (n.strip() for n in names)
            if (PACK_FILE.match(name) or FUEL_FILE.match(name)) and name not in keep]


def stale(manifest_path):
    """From the Release file names (one per line on stdin), those no longer in the manifest."""
    for name in stale_names(load(manifest_path)["packs"], sys.stdin):
        print(name)


if __name__ == "__main__":
    cmd, args = sys.argv[1], sys.argv[2:]
    # Options --name=value (only cells has any); the rest are positional.
    options = dict(a[2:].split("=", 1) for a in args if a.startswith("--"))
    args = [a for a in args if not a.startswith("--")]
    commands = {"source": source, "poly": poly, "cells": cells, "stale": stale,
                "verify-md5": verify_md5_cli}
    commands[cmd](*args, **options)
