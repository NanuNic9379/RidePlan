"""Writes the areas of Europe (#661) into data/routing-areas.json, with their outlines (#660).

Run by hand when the list below changes, never by a workflow (it needs shapely and the network):

  python -m venv .venv && .venv/bin/pip install shapely
  .venv/bin/python data/europe_areas.py [--cache DIR]
  .venv/bin/python data/europe_areas.py --kotlin-fixture   # only the app's test outlines (EuropeFixture.kt)
  python3 -m unittest data/test_area_geometry.py      # the overlap check, standard library only

Each area is a set of Geofabrik extracts ("core": the land the area is for) plus the strips it
carries ("carry"): extracts of a neighbour, downloaded and cut down to STRIP_KM from the core.
The outline is the core grown by STRIP_KM, cut to where the downloaded extracts have data (minus
SHRINK_KM, as the Geofabrik outlines in index-v1.json are slightly simplified). The workflow merges
every source and cuts the merged file to the outline (osmium extract), so data and outline agree.

Two neighbours overlap where one of them carries the other's border: a strip STRIP_KM wide. The
app needs a junction 10 km inside both outlines (CrossArea.DEEP_KM), so 25 km is the least
(data/area_geometry.py checks every pair that touches). Only one side of each border needs to
carry it: the cheaper one (smaller extracts). A carried extract with Geofabrik subregions is
replaced by the subregions that meet the strip (Bavaria -> Upper Palatinate, Lower Bavaria...).

Areas joined across the sea (a ferry, the Channel) take the other shore into their core: the
United Kingdom and Ireland take Nord-Pas-de-Calais, the Nordics take Estonia (Helsinki - Tallinn).

Sizes: download_mb is the sum of the extracts; build_mb estimates the merged file after the cut
(each extract counted by the share of its outline inside the area's outline). Measured on the
free runner: Italy 2.3 GB in 47 min, Balkans 2.0 GB in 34 min, Turkey 0.66 GB in 20 min (#653).
"""
import argparse
import concurrent.futures
import json
import math
import os
import sys
import tempfile
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
FIXTURE = os.path.join(HERE, "..", "shared", "src", "commonTest", "kotlin", "io", "github", "nanunic9379", "rideplan",
                       "route", "EuropeFixture.kt")
AREAS = os.path.join(HERE, "routing-areas.json")
OUTLINES = os.path.join(HERE, "outlines")
INDEX_URL = "https://download.geofabrik.de/index-v1.json"

STRIP_KM = 35.0
SHRINK_KM = 1.0
SIMPLIFY_KM = 0.3
MIN_PART_KM2 = 1.0

# id, name, groups, core extracts, extracts whose border strip the area carries.
# Groups: "europe" (every area of phase 1) and one of the four monthly batches (west, central,
# north, southeast; see routing_areas.SCHEDULE). Keep ids under 21 characters.
EUROPE = [
    # Built before #661 as plain merges (#270); now cut with strips like the others, same ids.
    ("balkans", "Balkans and Greece", "southeast",
     ["sud", "albania", "montenegro", "kosovo", "macedonia", "bosnia-herzegovina", "serbia", "croatia", "slovenia",
      "greece", "bulgaria"],
     ["italy"]),
    ("tr", "Turkey", "southeast", ["turkey"], ["greece", "bulgaria"]),
    ("switzerland", "Switzerland", "central", ["switzerland", "liechtenstein"], ["italy"]),
    ("iberia", "Spain and Portugal", "west", ["spain", "portugal", "andorra"], []),
    ("france-north", "France north", "west",
     ["nord-pas-de-calais", "picardie", "haute-normandie", "basse-normandie", "bretagne", "pays-de-la-loire",
      "centre", "ile-de-france", "champagne-ardenne", "lorraine", "alsace", "bourgogne", "franche-comte"],
     ["poitou-charentes", "limousin", "auvergne", "rhone-alpes", "switzerland"]),
    ("france-south", "France south", "west",
     ["aquitaine", "poitou-charentes", "limousin", "auvergne", "rhone-alpes", "provence-alpes-cote-d-azur",
      "languedoc-roussillon", "midi-pyrenees", "corse", "monaco"],
     ["spain", "andorra", "italy", "switzerland"]),
    ("benelux", "Belgium, Netherlands and Luxembourg", "west", ["belgium", "netherlands", "luxembourg"],
     ["france", "germany"]),
    ("uk-ireland", "United Kingdom and Ireland", "west", ["britain-and-ireland", "nord-pas-de-calais"], []),
    ("germany-nw", "Germany north-west", "central",
     ["schleswig-holstein", "hamburg", "bremen", "niedersachsen", "nordrhein-westfalen"],
     ["hessen", "rheinland-pfalz", "sachsen-anhalt", "thueringen", "brandenburg", "mecklenburg-vorpommern"]),
    ("germany-east", "Germany east", "central",
     ["mecklenburg-vorpommern", "berlin", "brandenburg", "sachsen-anhalt", "sachsen", "thueringen"],
     ["poland"]),
    ("germany-south", "Germany south", "central",
     ["hessen", "rheinland-pfalz", "saarland", "baden-wuerttemberg", "bayern"],
     ["thueringen", "sachsen", "france", "switzerland"]),
    ("czechia-slovakia", "Czechia and Slovakia", "central", ["czech-republic", "slovakia"],
     ["poland", "sachsen", "bayern", "austria", "hungary"]),
    ("austria-hungary", "Austria and Hungary", "central", ["austria", "hungary"],
     ["bayern", "italy", "slovenia", "croatia", "serbia", "switzerland", "liechtenstein"]),
    ("poland", "Poland", "central", ["poland"], []),
    ("nordics", "Denmark, Sweden and Finland", "north", ["denmark", "sweden", "finland", "estonia"],
     ["schleswig-holstein", "norway", "northwestern-fed-district"]),
    ("norway", "Norway", "north", ["norway"], []),
    ("iceland", "Iceland and Faroe Islands", "north", ["iceland", "faroe-islands"], []),
    ("baltics", "Estonia, Latvia and Lithuania", "north", ["estonia", "latvia", "lithuania", "kaliningrad"],
     ["poland", "belarus", "northwestern-fed-district"]),
    # One area was too big: its 536 packs and their side files were 1171 files, over the 1000-file
    # limit of a Release (run 51134095303). Split in two; the north-west carries a strip of the centre.
    ("russia-northwest", "Russia north-west", "north", ["northwestern-fed-district"],
     ["central-fed-district", "volga-fed-district", "norway", "belarus"]),
    ("russia-central", "Russia centre", "north", ["central-fed-district"],
     ["volga-fed-district", "south-fed-district", "belarus", "ukraine"]),
    ("russia-south", "Russia south and Volga", "southeast",
     ["south-fed-district", "north-caucasus-fed-district", "crimean-fed-district", "volga-fed-district"],
     ["georgia", "azerbaijan"]),
    ("romania", "Romania and Moldova", "southeast", ["romania", "moldova"], ["serbia", "bulgaria", "hungary"]),
    ("ukraine-belarus", "Ukraine and Belarus", "southeast", ["ukraine", "belarus"],
     ["poland", "slovakia", "hungary", "romania", "moldova", "south-fed-district", "crimean-fed-district"]),
    ("caucasus", "Georgia, Armenia and Azerbaijan", "southeast", ["georgia", "armenia", "azerbaijan"],
     ["turkey"]),
    ("cyprus", "Cyprus", "southeast", ["cyprus"], []),
    ("malta", "Malta", "southeast", ["malta"], []),
]

# Parts of a core extract left to another area: Kaliningrad is in the North-Western district's
# extract, but its roads are routed with the Baltics (it borders Poland and Lithuania only).
EXCLUDE = {"russia-northwest": ["kaliningrad"]}

# The areas built before #661 keep their id, sources and build; their outline becomes a file of
# this repository (the same .poly, so the index and the overlap check never need the network).
LEGACY = {
    "it": ("https://download.openstreetmap.fr/polygons/europe/italy.poly", "central"),
    "alps": ("https://download.geofabrik.de/europe/alps.poly", "central"),
}


def fetch(url, path):
    if not os.path.exists(path):
        req = urllib.request.Request(url, headers={"User-Agent": "rideplan-areas"})
        with urllib.request.urlopen(req, timeout=120) as r, open(path, "wb") as f:
            f.write(r.read())
    return path


def sizes(urls, cache):
    path = os.path.join(cache, "sizes.json")
    known = json.load(open(path)) if os.path.exists(path) else {}

    def head(u):
        req = urllib.request.Request(u, method="HEAD", headers={"User-Agent": "rideplan-areas"})
        with urllib.request.urlopen(req, timeout=60) as r:
            return u, int(r.headers["Content-Length"])

    todo = [u for u in urls if u not in known]
    with concurrent.futures.ThreadPoolExecutor(8) as ex:
        known.update(dict(ex.map(head, todo)))
    with open(path, "w") as f:
        json.dump(known, f, indent=0, sort_keys=True)
    return known


def main():
    from shapely import ops
    from shapely.geometry import MultiPolygon, Polygon, shape

    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", default=os.path.join(tempfile.gettempdir(), "rideplan-europe-areas"))
    ap.add_argument("--kotlin-fixture", action="store_true")
    args = ap.parse_args()
    if args.kotlin_fixture:
        return write_fixture()
    os.makedirs(args.cache, exist_ok=True)
    with open(fetch(INDEX_URL, os.path.join(args.cache, "index-v1.json")), encoding="utf-8") as f:
        feats = {x["properties"]["id"]: x for x in json.load(f)["features"]}
    children = {}
    for k, x in feats.items():
        children.setdefault(x["properties"].get("parent"), []).append(k)

    def url(k):
        return feats[k]["properties"]["urls"]["pbf"]

    def geom(k):
        return shape(feats[k]["geometry"]).buffer(0)

    with open(AREAS, encoding="utf-8") as f:
        data = json.load(f)
    by_id = {a["id"]: a for a in data["areas"]}

    out = []
    for area_id, name, batch, core, carry in EUROPE:
        core_geo = ops.unary_union([geom(k) for k in core])
        gone = [geom(k).buffer(0.05) for k in EXCLUDE.get(area_id, [])]
        if gone:
            core_geo = core_geo.difference(ops.unary_union(gone))
        lon0 = (core_geo.bounds[0] + core_geo.bounds[2]) / 2

        # Sinusoidal plane around the area: the same km as the app's local plane near each place.
        def fwd(x, y, z=None):
            return ((x - lon0) * 111.32 * math.cos(math.radians(y)), y * 110.57)

        def back(x, y, z=None):
            lat = y / 110.57
            return (x / (111.32 * math.cos(math.radians(lat))) + lon0, lat)

        def proj(g):
            return ops.transform(lambda xs, ys: tuple(zip(*[fwd(x, y) for x, y in zip(xs, ys)])), g)

        core_p = proj(core_geo)
        grown = core_p.buffer(STRIP_KM, quad_segs=8)

        def leaves(k):
            """The smallest extracts under k that meet the strip (k itself if it has none)."""
            whole = proj(geom(k))
            if not whole.intersects(grown):
                return []
            subs = [c for c in children.get(k, []) if feats[c]["properties"]["urls"].get("pbf")]
            hits = [c for c in subs if proj(geom(c)).intersects(grown)]
            # Only subregions that together make k (Kaliningrad alone is not the North-Western
            # district): their outlines differ a little from k's out at sea, and France has its overseas regions too: half is enough.
            if not hits or ops.unary_union([proj(geom(c)) for c in subs]).intersection(whole).area < 0.5 * whole.area:
                return [k]
            return [leaf for c in hits for leaf in leaves(c)]

        strips = []
        for k in carry:
            for leaf in leaves(k):
                if leaf not in strips and leaf not in core:
                    strips.append(leaf)
        data_p = ops.unary_union([proj(geom(k)) for k in core + strips]).buffer(-SHRINK_KM)
        if gone:
            data_p = data_p.difference(proj(ops.unary_union(gone)))
        outline = grown.intersection(data_p).simplify(SIMPLIFY_KM)
        parts = [p for p in getattr(outline, "geoms", [outline]) if isinstance(p, Polygon) and p.area >= MIN_PART_KM2]
        outline = ops.transform(lambda xs, ys: tuple(zip(*[back(x, y) for x, y in zip(xs, ys)])), MultiPolygon(parts))

        srcs = [url(k) for k in core + strips]
        mb = sizes(srcs, args.cache)
        build = 0.0
        for k in core + strips:
            g = proj(geom(k))
            share = 1.0 if k in core else min(1.0, g.intersection(proj(outline)).area / g.area)
            build += mb[url(k)] * share
        write_poly(os.path.join(OUTLINES, f"{area_id}.poly"), area_id, outline)
        b = outline.bounds
        entry = {
            "id": area_id,
            "name": name,
            "release": by_id.get(area_id, {}).get("release", f"routing-{area_id}"),
            "groups": ["europe", batch],
            "core": core,
            "carry": strips,
            "clip": True,
            "sources": srcs,
            "poly": f"data/outlines/{area_id}.poly",
            "bbox": [math.floor(b[0] * 10) / 10, math.floor(b[1] * 10) / 10, math.ceil(b[2] * 10) / 10, math.ceil(b[3] * 10) / 10],
            "download_mb": round(sum(mb[u] for u in srcs) / 1e6),
            "build_mb": round(build / 1e6),
        }
        print(f"{area_id:18} download {entry['download_mb']:5} MB  build ~{entry['build_mb']:5} MB  strips {strips}")
        out.append(entry)

    for area_id, (poly_url, batch) in LEGACY.items():
        a = by_id[area_id]
        if poly_url:
            fetch(poly_url, os.path.join(OUTLINES, f"{area_id}.poly"))
            a["poly"] = f"data/outlines/{area_id}.poly"
        a["groups"] = ["europe", batch]

    keep = [by_id[k] for k in LEGACY]
    new_ids = {e["id"] for e in out}
    rest = [a for a in data["areas"] if a["id"] not in LEGACY and a["id"] not in new_ids]
    data["areas"] = keep + out + rest
    with open(AREAS, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


def write_fixture():
    """The outlines of the areas file, simplified (about 1.5 km), for the app's tests: a real
    catalogue of 28 areas without the 2 MB of the full outlines (RoutingAreasEuropeTest)."""
    from shapely import ops
    from shapely.geometry import Polygon

    sys.path.insert(0, HERE)
    import routing_areas

    with open(AREAS, encoding="utf-8") as f:
        data = json.load(f)
    lines = []
    for a in data["areas"]:
        if not a.get("poly") or a["poly"].startswith("http") or "world" in a.get("groups", []):
            continue  # the world areas (#666) are not in the app's Europe fixture
        with open(os.path.join(HERE, "..", a["poly"]), encoding="utf-8") as f:
            rings = routing_areas.parse_poly(f.read())
        pts = [p for _, r in rings for p in r]
        lon0 = sum(p[0] for p in pts) / len(pts)

        def fwd(x, y):
            return ((x - lon0) * 111.32 * math.cos(math.radians(y)), y * 110.57)

        def back(x, y):
            lat = y / 110.57
            return (x / (111.32 * math.cos(math.radians(lat))) + lon0, lat)

        outer = ops.unary_union([Polygon([fwd(*p) for p in r]).buffer(0) for hole, r in rings if not hole])
        holes = [Polygon([fwd(*p) for p in r]).buffer(0) for hole, r in rings if hole]
        if holes:
            outer = outer.difference(ops.unary_union(holes))
        # 1 km inside first: the simplified outline then never holds more than the real one.
        g = outer.buffer(-1).simplify(1.5)
        enc = []
        for part in [q for q in getattr(g, "geoms", [g]) if q.area > 400]:
            for ring in [part.exterior] + list(part.interiors):
                enc.append(routing_areas.encode([back(x, y) for x, y in ring.coords[:-1]]))
        rings_kt = ", ".join(f'"""{e}"""' for e in enc)
        lines.append(f'        Triple("{a["id"]}", "{a["name"]}", listOf({rings_kt})),')
    with open(FIXTURE, "w", encoding="utf-8", newline="\n") as f:
        f.write('''package io.github.nanunic9379.rideplan.route

/**
 * The areas of data/routing-areas.json (#661) with their outlines simplified to about 1.5 km and
 * 1 km inside the real ones, encoded like the index (3 decimals). Written by
 * `python data/europe_areas.py --kotlin-fixture`: do not edit by hand.
 */
object EuropeFixture {
    /** id, name, encoded rings. */
    val areas: List<Triple<String, String, List<String>>> = listOf(
''' + "\n".join(lines) + '''
    )
}
''')


def write_poly(path, name, multipolygon):
    """Osmosis .poly: one section per ring, holes start with '!'."""
    lines, n = [name], 0
    for p in multipolygon.geoms:
        for i, ring in enumerate([p.exterior, *p.interiors]):
            n += 1
            lines.append(f"!{n}" if i else str(n))
            pts = [(round(x, 4), round(y, 4)) for x, y in ring.coords]
            lines += [f"   {x:.4f}   {y:.4f}" for x, y in pts]
            lines.append("END")
    lines.append("END")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")


if __name__ == "__main__":
    sys.exit(main())
