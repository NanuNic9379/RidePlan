"""Geometry checks on the outlines of the areas (#660, #661). Standard library only.

  python area_geometry.py overlaps AREAS.json      -> the overlap of every pair of areas that touch
  python area_geometry.py covers   AREAS.json      -> the probe places in no outline

The app passes a ride from one area into the next at a hidden junction at least
CrossArea.DEEP_KM (10 km) inside both outlines. So two areas that touch must overlap with a strip
at least OVERLAP_KM (25 km) wide along the whole shared border, not only somewhere.

Distances use the same local plane as the app (CrossArea.edgeKm): km per degree of longitude
scaled by cos(latitude). The outlines are .poly files (routing_areas.parse_poly), even-odd rule.
"""
import bisect
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # also under `python -I`

import routing_areas  # noqa: E402

KM_PER_DEG_LAT = 110.57
KM_PER_DEG_LON = 111.32

# CrossArea.DEEP_KM is 10 km inside both outlines: a strip 25 km wide leaves a few km of margin.
OVERLAP_KM = 25.0
DEEP_KM = OVERLAP_KM / 2
# A place where the two outlines overlap must be this close to a place deep enough in both: far
# from one, the border there has no strip (one side carries none).
REACH_KM = 40.0
# Spacing of the places tried inside the overlap.
STEP_KM = 4.0
# Distances to an edge are searched up to here: deeper counts as this deep.
CAP_KM = 50.0
BUCKET_DEG = 0.5
# Where three borders meet the strips taper: a few thin places are tolerated (each stands for a
# square STEP_KM wide). A pair with more must be listed in overlap_exceptions, with the reason.
MAX_THIN = 8

# Places every European area together must cover (lon, lat): capitals, border towns, islands.
PROBES = {
    "Lisbon": (-9.14, 38.72), "Porto": (-8.61, 41.15), "Madrid": (-3.70, 40.42), "Seville": (-5.98, 37.39),
    "Barcelona": (2.17, 41.39), "Andorra la Vella": (1.52, 42.51), "Bilbao": (-2.93, 43.26),
    "Paris": (2.35, 48.86), "Lyon": (4.84, 45.76), "Marseille": (5.37, 43.30), "Bordeaux": (-0.58, 44.84),
    "Brest": (-4.49, 48.39), "Strasbourg": (7.75, 48.58), "Ajaccio": (8.74, 41.92), "Monaco": (7.42, 43.73),
    "Calais": (1.86, 50.95), "London": (-0.13, 51.51), "Edinburgh": (-3.19, 55.95), "Belfast": (-5.93, 54.60),
    "Dublin": (-6.26, 53.35), "Cork": (-8.47, 51.90), "Brussels": (4.35, 50.85), "Amsterdam": (4.90, 52.37),
    "Luxembourg": (6.13, 49.61), "Berlin": (13.40, 52.52), "Hamburg": (9.99, 53.55), "Cologne": (6.96, 50.94),
    "Munich": (11.58, 48.14), "Frankfurt": (8.68, 50.11), "Dresden": (13.74, 51.05), "Leipzig": (12.37, 51.34),
    "Nuremberg": (11.08, 49.45), "Kassel": (9.48, 51.31), "Bern": (7.45, 46.95), "Zurich": (8.54, 47.37),
    "Geneva": (6.14, 46.20), "Vaduz": (9.52, 47.14), "Vienna": (16.37, 48.21), "Innsbruck": (11.40, 47.27),
    "Budapest": (19.04, 47.50), "Prague": (14.42, 50.09), "Bratislava": (17.11, 48.15), "Kosice": (21.26, 48.72),
    "Warsaw": (21.01, 52.23), "Krakow": (19.94, 50.06), "Gdansk": (18.65, 54.35), "Rome": (12.50, 41.90),
    "Milan": (9.19, 45.46), "Palermo": (13.36, 38.12), "Cagliari": (9.11, 39.22), "Trieste": (13.78, 45.65),
    "Bari": (16.87, 41.12), "Ljubljana": (14.51, 46.06), "Zagreb": (15.98, 45.81), "Split": (16.44, 43.51),
    "Sarajevo": (18.41, 43.86), "Belgrade": (20.46, 44.79), "Podgorica": (19.26, 42.44), "Tirana": (19.82, 41.33),
    "Durres": (19.45, 41.32), "Pristina": (21.17, 42.66), "Skopje": (21.43, 42.00), "Athens": (23.73, 37.98),
    "Thessaloniki": (22.94, 40.64), "Heraklion": (25.14, 35.34), "Sofia": (23.32, 42.70), "Varna": (27.91, 43.21),
    "Edirne": (26.56, 41.68), "Istanbul": (28.98, 41.01), "Ankara": (32.85, 39.93), "Van": (43.38, 38.50),
    "Bucharest": (26.10, 44.43), "Cluj-Napoca": (23.60, 46.77), "Chisinau": (28.86, 47.01), "Kyiv": (30.52, 50.45),
    "Lviv": (24.03, 49.84), "Odesa": (30.72, 46.48), "Minsk": (27.56, 53.90), "Brest (Belarus)": (23.69, 52.10),
    "Vilnius": (25.28, 54.69), "Riga": (24.11, 56.95), "Tallinn": (24.75, 59.44), "Kaliningrad": (20.51, 54.71),
    "Helsinki": (24.94, 60.17), "Rovaniemi": (25.73, 66.50), "Stockholm": (18.07, 59.33), "Malmo": (13.00, 55.60),
    "Kiruna": (20.23, 67.86), "Copenhagen": (12.57, 55.68), "Aarhus": (10.20, 56.16), "Oslo": (10.75, 59.91),
    "Bergen": (5.32, 60.39), "Tromso": (18.96, 69.65), "Kirkenes": (30.05, 69.73), "Reykjavik": (-21.94, 64.15),
    "Torshavn": (-6.77, 62.01), "Saint Petersburg": (30.32, 59.94), "Moscow": (37.62, 55.76),
    "Murmansk": (33.08, 68.97), "Nizhny Novgorod": (44.00, 56.33), "Kazan": (49.11, 55.80), "Volgograd": (44.52, 48.71),
    "Rostov-on-Don": (39.72, 47.22), "Sochi": (39.73, 43.60), "Simferopol": (34.10, 44.95), "Tbilisi": (44.79, 41.72),
    "Yerevan": (44.51, 40.18), "Baku": (49.87, 40.41), "Nicosia": (33.36, 35.17), "Valletta": (14.51, 35.90),
}


class Outline:
    """The rings of one outline, with what makes the checks fast: the crossings of every ring with
    a line of latitude (point in polygon) and the edges in buckets of BUCKET_DEG (distance)."""

    def __init__(self, rings):
        self.rings = [ring for _, ring in rings]  # holes are plain rings: even-odd rule
        pts = [p for r in self.rings for p in r]
        self.box = (min(p[0] for p in pts), min(p[1] for p in pts), max(p[0] for p in pts), max(p[1] for p in pts))
        self.edges = []
        for r in self.rings:
            for i in range(len(r)):
                self.edges.append((r[i - 1], r[i]))
        self.buckets = {}
        for k, ((x1, y1), (x2, y2)) in enumerate(self.edges):
            for bx in range(_b(min(x1, x2)), _b(max(x1, x2)) + 1):
                for by in range(_b(min(y1, y2)), _b(max(y1, y2)) + 1):
                    self.buckets.setdefault((bx, by), []).append(k)
        self._rows = {}

    def crossings(self, lat):
        """Longitudes where the rings cross the line of latitude, sorted."""
        xs = self._rows.get(lat)
        if xs is None:
            xs = []
            for (x1, y1), (x2, y2) in self.edges:
                if (y1 > lat) != (y2 > lat):
                    xs.append(x1 + (lat - y1) / (y2 - y1) * (x2 - x1))
            xs.sort()
            self._rows[lat] = xs
        return xs

    def contains(self, lon, lat):
        if not (self.box[0] <= lon <= self.box[2] and self.box[1] <= lat <= self.box[3]):
            return False
        # Same rule as RoutingArea.covers: the crossings east of the point.
        xs = self.crossings(lat)
        return (len(xs) - bisect.bisect_right(xs, lon)) % 2 == 1

    def edge_km(self, lon, lat, cap=CAP_KM):
        """Distance in km to the nearest edge, at most `cap`."""
        kx = KM_PER_DEG_LON * math.cos(math.radians(lat))
        ky = KM_PER_DEG_LAT
        rx = int(cap / max(kx, 1e-6) / BUCKET_DEG) + 1
        ry = int(cap / ky / BUCKET_DEG) + 1
        best = cap
        seen = set()
        bx0, by0 = _b(lon), _b(lat)
        for bx in range(bx0 - rx, bx0 + rx + 1):
            for by in range(by0 - ry, by0 + ry + 1):
                for k in self.buckets.get((bx, by), ()):
                    if k in seen:
                        continue
                    seen.add(k)
                    (x1, y1), (x2, y2) = self.edges[k]
                    d = _segment_km((x1 - lon) * kx, (y1 - lat) * ky, (x2 - lon) * kx, (y2 - lat) * ky)
                    if d < best:
                        best = d
        return best


def _b(v):
    return int(math.floor(v / BUCKET_DEG))


def _segment_km(ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    len2 = dx * dx + dy * dy
    t = 0.0 if len2 == 0 else max(0.0, min(1.0, (-ax * dx - ay * dy) / len2))
    return math.hypot(ax + t * dx, ay + t * dy)


def km(a, b):
    kx = KM_PER_DEG_LON * math.cos(math.radians((a[1] + b[1]) / 2))
    return math.hypot((a[0] - b[0]) * kx, (a[1] - b[1]) * KM_PER_DEG_LAT)


def overlap(a, b, step_km=STEP_KM):
    """How two outlines overlap: None when they do not touch, else a dict with
    depth: the deepest place inside both (km, capped), width = 2 * depth;
    thin: places inside both but further than REACH_KM from any place DEEP_KM inside both
    (a stretch of border where the overlap is only a sliver)."""
    box = (max(a.box[0], b.box[0]), max(a.box[1], b.box[1]), min(a.box[2], b.box[2]), min(a.box[3], b.box[3]))
    if box[0] >= box[2] or box[1] >= box[3]:
        return None
    dlat = step_km / KM_PER_DEG_LAT
    both, deep = [], []
    lat = box[1] + dlat / 2
    while lat < box[3]:
        dlon = step_km / (KM_PER_DEG_LON * math.cos(math.radians(lat)))
        lon = box[0] + dlon / 2
        while lon < box[2]:
            if a.contains(lon, lat) and b.contains(lon, lat):
                d = min(a.edge_km(lon, lat), b.edge_km(lon, lat))
                both.append((lon, lat, d))
                if d >= DEEP_KM:
                    deep.append((lon, lat))
            lon += dlon
        lat += dlat
    if not both:
        return None
    # Deep places in buckets, to find the nearest one quickly.
    grid = {}
    for p in deep:
        grid.setdefault((_b(p[0]), _b(p[1])), []).append(p)
    thin = []
    for lon, lat, d in both:
        if d >= DEEP_KM:
            continue
        near = False
        r = int(REACH_KM / (KM_PER_DEG_LON * math.cos(math.radians(lat))) / BUCKET_DEG) + 1
        for bx in range(_b(lon) - r, _b(lon) + r + 1):
            for by in range(_b(lat) - r, _b(lat) + r + 1):
                if any(km((lon, lat), q) <= REACH_KM for q in grid.get((bx, by), ())):
                    near = True
                    break
            if near:
                break
        if not near:
            thin.append((round(lon, 2), round(lat, 2)))
    return {"depth": round(max(d for _, _, d in both), 1), "places": len(both), "thin": thin}


def load_outlines(path, root=None):
    """{id: Outline} for every area whose outline is a file of this repository."""
    root = root or os.path.join(os.path.dirname(os.path.abspath(path)), "..")
    out = {}
    for a in routing_areas.areas(path):
        poly = a.get("poly", "")
        if poly and not poly.startswith("http"):
            with open(os.path.join(root, poly), encoding="utf-8") as f:
                out[a["id"]] = Outline(routing_areas.parse_poly(f.read()))
    return out


def pairs(outlines):
    """(a, b, overlap) for every pair of outlines that touch, in a stable order."""
    ids = sorted(outlines)
    out = []
    for i, x in enumerate(ids):
        for y in ids[i + 1:]:
            o = overlap(outlines[x], outlines[y])
            if o:
                out.append((x, y, o))
    return out


def fine(o):
    return o["depth"] >= DEEP_KM and len(o["thin"]) <= MAX_THIN


def problems(path, allowed=None):
    """Pairs that touch without a strip OVERLAP_KM wide along all their shared border. `allowed`:
    {"a/b": reason} from the areas file ("overlap_exceptions"), pairs known not to need one."""
    if allowed is None:
        allowed = routing_areas.load(path).get("overlap_exceptions", {})
    bad = []
    for x, y, o in pairs(load_outlines(path)):
        if f"{x}/{y}" in allowed:
            continue
        if not fine(o):
            bad.append((x, y, o))
    return bad


def uncovered(path, probes=PROBES):
    """The probe places ({name: (lon, lat)}) inside no outline."""
    outlines = load_outlines(path)
    return [name for name, (lon, lat) in probes.items() if not any(o.contains(lon, lat) for o in outlines.values())]


def main(argv):
    cmd, path = argv[0], argv[1]
    if cmd == "overlaps":
        allowed = routing_areas.load(path).get("overlap_exceptions", {})
        for x, y, o in pairs(load_outlines(path)):
            note = allowed.get(f"{x}/{y}", "")
            flag = "ok" if fine(o) else ("allowed" if note else "TOO THIN")
            print(f"{x:>14} / {y:<14} width {2 * o['depth']:5.1f} km  thin places {len(o['thin']):4}  {flag} {note}")
    elif cmd == "covers":
        missing = uncovered(path, PROBES)
        print("\n".join(missing) or f"all {len(PROBES)} probe places covered")
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
