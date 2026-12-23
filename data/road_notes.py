"""Road notes for the app (#13, #287): seasonal closures, fixed speed cameras and ZTL zones. Standard library only.

  python road_notes.py IN.geojsonseq OUT.json OSM_DATE [BORDERS] [--average-speed IN.opl] [--ways IN.opl]

IN is `osmium export -f geojsonseq --add-unique-id=type_id` of the ways and nodes kept by the
"Road notes" step of routing-data.yml. Out of those only two things are written:
  - closures: roads (highway=*) with a seasonal or time-conditional ban for motor vehicles,
    e.g. a pass closed in winter (`motor_vehicle:conditional=no @ (Nov-May)`, `seasonal=yes`,
    `opening_hours=May-Oct`). The original tags are kept: the app shows and interprets them.
  - cameras: highway=speed_camera nodes (fixed cameras), with maxspeed and direction if tagged.
    Only cameras in Italy are written (#62, owner decision): no file on the phone holds camera
    positions for countries where carrying them is illegal (CH, FR, DE...). Border rule, on the
    same coarse outlines the app uses (CountryBorders.kt, about 500 m): a camera is kept when it
    is inside Italy's outline, or within COAST_KM of it and inside no other country's outline
    (shore roads that the coarse outline cuts off). Closures are kept for every country.
    See docs/pass-closures-and-speed-cameras.md.
  - direction: kept as tagged (degrees, "N".."NNW", "both", ...). "forward"/"backward" only mean
    something with the parent way, so `--ways` (an OPL file of the highways that contain a camera
    node, with their member nodes) turns them into degrees (forward = the way's bearing at the
    camera, backward = the opposite). Without the way, or when the camera sits on a junction of
    ways that disagree, the word is kept as it is and the app treats it as unknown.
  - ztl (#287): Italian "Zona a Traffico Limitato" roads (lines) and zone boundaries (rings) as
    mapped on OpenStreetMap: `boundary=limited_traffic_zone` (areas and boundary relations, one
    item per outer ring), or a name, description, note, designation or `zone:traffic` that says
    ZTL / "zona a traffico limitato". The access tags are kept as they are (access, motor_vehicle, motorcycle,
    vehicle, moped and their `:conditional` forms): the app reads schedules and vehicles. A road
    that is a ZTL is not also written as a closure. OSM coverage is partial: see docs/ztl.md.
    Where data/ztl-rules.json (hand-checked, official municipal sources) has a rule for the zone, the
    item also carries motorcycleRule, mopedRule, ruleCity, ruleNote, ruleSource and ruleChecked.
  - lez (#287): low-emission zones, OSM `boundary=low_emission_zone` (one item per outer ring, same
    shape as ztl rings, with `names` and the raw access tags). Information only.
    Format of both: docs/data-format-road-notes.md.

  - averageSpeed (#155): Italian average-speed ("Tutor") sections, OSM relations `type=enforcement` +
    `enforcement=average_speed` with a `from` and a `to` member node (the two gantries). Relations are
    not exported by osmium as GeoJSON, so they come from `--average-speed`, an OPL file (`osmium cat
    -f opl`) of the relations and their members. Only the two end points and the tagged `maxspeed`
    are kept; the stretch is the ride's own line between them. A relation without exactly one `from`
    and one `to` node is skipped, like one whose start is not in Italy (same border rule as cameras).
    Without --average-speed the key is left out of the file: the app then says nothing about Tutor.

The optional BORDERS argument is the CountryBorders.kt to read (default: the app's own file).
"""
import json
import math
import os
import re
import sys
from pathlib import Path

FORMAT = 1  # change only if the app can no longer read the file

# Tags that can close a road for part of the year. The values are kept as they are.
CLOSURE_KEYS = (
    "motor_vehicle:conditional",
    "motorcycle:conditional",
    "vehicle:conditional",
    "access:conditional",
    "seasonal",
    "opening_hours",
)

# ZTL (#287): the words that mark a road or an area as a limited traffic zone.
ZTL_RE = re.compile(r"(?<![a-z0-9])(ztl|zona\s+(?:a\s+)?traffico\s+limitato)(?![a-z0-9])", re.I)
ZTL_TEXT_KEYS = ("name", "description", "note", "designation", "zone:traffic", "traffic_zone", "ztl")

# A building, shop or office whose name says ZTL is not the zone (real names seen in Italy).
NOT_A_ZONE = ("building", "amenity", "shop", "office", "craft", "tourism", "leisure", "man_made", "healthcare")

# Access tags kept for a ZTL. The values are kept as they are.
ACCESS_BASES = ("access", "vehicle", "motor_vehicle", "motorcycle", "moped")
ZTL_KEYS = tuple(k for b in ACCESS_BASES for k in (b, b + ":conditional")) + ("opening_hours", "description")

# Roads a motorcycle can use: closures on footways or cycleways do not matter to the app.
MOTOR_ROADS = {
    "motorway", "motorway_link", "trunk", "trunk_link", "primary", "primary_link",
    "secondary", "secondary_link", "tertiary", "tertiary_link", "unclassified",
    "residential", "living_street", "service", "track", "road",
}

# Name tags copied to the file, to say which road is closed.
NAME_KEYS = ("name", "ref", "name:it", "name:en", "name:de", "name:fr", "name:es")

# Coordinates with 6 decimals: about 10 cm, more than enough.
DIGITS = 6

# Speed cameras (#62): the only country whose cameras are published.
CAMERA_COUNTRY = "IT"

# Outside Italy's coarse outline but this close to it, and in no other country: still Italy.
COAST_KM = 1.0

# Hand-checked motorcycle rules per city (#287). See docs/data-format-road-notes.md.
RULES = Path(__file__).resolve().parent / "ztl-rules.json"
RULE_VALUES = ("allowed", "not_allowed", "partial")

BORDERS = Path(__file__).resolve().parent.parent / \
    "shared/src/commonMain/kotlin/io/github/nanunic9379/rideplan/route/CountryBorders.kt"


def decode(text, precision):
    """Google encoded polyline (latitude first) to [(lon, lat)]."""
    factor = 10 ** precision
    points, values, i = [], [], 0
    while i < len(text):
        result = shift = 0
        while True:
            b = ord(text[i]) - 63
            i += 1
            result |= (b & 0x1F) << shift
            shift += 5
            if b < 0x20:
                break
        values.append(~(result >> 1) if result & 1 else result >> 1)
    lat = lon = 0
    for dlat, dlon in zip(values[::2], values[1::2]):
        lat, lon = lat + dlat, lon + dlon
        points.append((lon / factor, lat / factor))
    return points


def load_borders(path=BORDERS):
    """{ISO code: [ring of (lon, lat)]} from the generated CountryBorders.kt."""
    text = Path(path).read_text(encoding="utf-8")
    precision = int(re.search(r"const val PRECISION = (\d+)", text).group(1))
    borders = {}
    for code, body in re.findall(r'"([A-Z]{2})" to listOf\((.*?)\n\s*\),', text, re.S):
        borders[code] = [decode(r, precision) for r in re.findall(r'"""(.*?)"""', body)]
    if CAMERA_COUNTRY not in borders:
        sys.exit(f"no {CAMERA_COUNTRY} outline in {path}")
    return borders


class Ring(list):
    """A ring of (lon, lat) points with its box (lon min, lat min, lon max, lat max)."""

    def __init__(self, points):
        super().__init__(points)
        self.box = (min(p[0] for p in self), min(p[1] for p in self), max(p[0] for p in self), max(p[1] for p in self))


def inside(rings, lon, lat):
    """Even-odd rule over every ring (San Marino and the Vatican are holes in Italy), like the app."""
    hit = False
    for ring in rings:
        # Outside the ring's latitudes no edge is crossed; past its east end none either; west of
        # it the crossings come in pairs. So a ring whose box misses the point changes nothing.
        if not ring.box[1] <= lat <= ring.box[3] or not ring.box[0] <= lon <= ring.box[2]:
            continue
        j = len(ring) - 1
        for i in range(len(ring)):
            (xi, yi), (xj, yj) = ring[i], ring[j]
            if (yi > lat) != (yj > lat) and lon < xi + (lat - yi) / (yj - yi) * (xj - xi):
                hit = not hit
            j = i
    return hit


def km_to(rings, lon, lat):
    """Shortest distance in km from the point to the rings' edges (flat Earth, fine for a few km)."""
    kx, ky = 111.32 * math.cos(math.radians(lat)), 110.57
    best = math.inf
    for ring in rings:
        for i in range(len(ring)):
            (ax, ay), (bx, by) = ring[i - 1], ring[i]
            ax, ay, bx, by = (ax - lon) * kx, (ay - lat) * ky, (bx - lon) * kx, (by - lat) * ky
            dx, dy = bx - ax, by - ay
            t = 0.0 if dx == dy == 0 else max(0.0, min(1.0, -(ax * dx + ay * dy) / (dx * dx + dy * dy)))
            best = min(best, math.hypot(ax + t * dx, ay + t * dy))
    return best


def camera_country_check(borders):
    """A function (lon, lat) -> True for a camera that may be published (see the module doc)."""
    home = [Ring(r) for r in borders[CAMERA_COUNTRY]]
    others = [[Ring(r) for r in rings] for code, rings in borders.items() if code != CAMERA_COUNTRY]

    def keep(lon, lat):
        if inside(home, lon, lat):
            return True
        if any(inside(rings, lon, lat) for rings in others):
            return False
        return km_to(home, lon, lat) <= COAST_KM
    return keep


def closes(tags):
    """True if the tags of a road describe a closure for part of the year."""
    if tags.get("highway") not in MOTOR_ROADS:
        return False
    for key in ("motor_vehicle:conditional", "motorcycle:conditional", "vehicle:conditional", "access:conditional"):
        value = tags.get(key, "")
        # "no @ (Nov-May)", "no @ (Dec-Apr); destination @ (...)": a ban at some time.
        if any(part.strip().startswith(("no", "private")) for part in value.split(";")):
            return True
    if tags.get("seasonal", "no") not in ("no", ""):
        return True
    # opening_hours on a road (not on a shop): the road itself opens and closes.
    return "opening_hours" in tags


def is_ztl(tags):
    """True if the tags say the road or area is a ZTL. A bare `ztl=no` is not one.

    `boundary=limited_traffic_zone` is the documented OSM tag for the zone itself (wiki
    Tag:boundary=limited_traffic_zone); `zone:traffic=IT:ZTL` is used on Italian roads.
    """
    if tags.get("ztl") in ("no", "none"):
        return False
    if tags.get("ztl") or tags.get("boundary") == "limited_traffic_zone":
        return True
    # "Ufficio permessi ZTL", "ZTL - Biciclette e Accessori": a place named after the zone.
    if any(k in tags for k in NOT_A_ZONE):
        return False
    return any(ZTL_RE.search(tags.get(k, "")) for k in ZTL_TEXT_KEYS)


def camera(tags):
    return tags.get("highway") == "speed_camera"


def opl_unescape(text):
    """OPL escapes spaces, commas, `=`, `@`... as %hex%."""
    return re.sub(r"%([0-9a-fA-F]+)%", lambda m: chr(int(m.group(1), 16)), text)


def opl_tags(field):
    tags = {}
    for pair in field.split(",") if field else []:
        key, _, value = pair.partition("=")
        tags[opl_unescape(key)] = opl_unescape(value)
    return tags


AVERAGE_SPEED_MEMBER = re.compile(r"^([nwr])(\d+)@(.*)$")


def average_speed(lines, keep=lambda lon, lat: True):
    """Average-speed sections (#155) of an OPL file with the relations and their member nodes.

    One item per relation: {"id": "r123", "from": [lon, lat], "to": [lon, lat], "maxspeed": "130"}.
    """
    nodes, relations = {}, []
    for line in lines:
        line = line.rstrip("\n")
        if not line or line[0] not in "nr":
            continue
        fields = line.split(" ")
        kind, osm_id = fields[0][0], fields[0][1:]
        by_letter = {f[0]: f[1:] for f in fields[1:] if f}
        if kind == "n":
            if "x" in by_letter and "y" in by_letter and by_letter["x"] and by_letter["y"]:
                nodes[osm_id] = (float(by_letter["x"]), float(by_letter["y"]))
        else:
            relations.append((osm_id, opl_tags(by_letter.get("T", "")), by_letter.get("M", "")))
    sections = []
    for osm_id, tags, members in relations:
        if tags.get("type") != "enforcement" or tags.get("enforcement") != "average_speed":
            continue
        ends = {"from": [], "to": []}
        for member in members.split(",") if members else []:
            m = AVERAGE_SPEED_MEMBER.match(member)
            if m and m.group(1) == "n" and opl_unescape(m.group(3)) in ends:
                ends[opl_unescape(m.group(3))].append(m.group(2))
        if len(ends["from"]) != 1 or len(ends["to"]) != 1:
            continue
        start, end = nodes.get(ends["from"][0]), nodes.get(ends["to"][0])
        if start is None or end is None or start == end or not keep(*start):
            continue
        item = {"id": f"r{osm_id}", "from": [round(start[0], DIGITS), round(start[1], DIGITS)],
                "to": [round(end[0], DIGITS), round(end[1], DIGITS)]}
        if tags.get("maxspeed"):
            item["maxspeed"] = tags["maxspeed"]
        sections.append(item)
    sections.sort(key=lambda a: a["id"])
    return sections


def way_bearing(a, b):
    """Compass bearing in degrees [0, 360) from (lon, lat) a to b (flat, as the app does)."""
    dx = (b[0] - a[0]) * math.cos(math.radians((a[1] + b[1]) / 2))
    dy = b[1] - a[1]
    return (math.degrees(math.atan2(dx, dy)) + 360.0) % 360.0


def way_bearings(lines):
    """Bearing of the way at each node of an OPL file of ways and their nodes: {"n123": degrees}.

    A node on several ways whose bearings differ by more than 20 degrees (a junction) is left out:
    "forward" would not be one direction.
    """
    nodes, ways = {}, []
    for line in lines:
        line = line.rstrip("\n")
        if not line or line[0] not in "nw":
            continue
        fields = line.split(" ")
        by_letter = {f[0]: f[1:] for f in fields[1:] if f}
        if line[0] == "n":
            if by_letter.get("x") and by_letter.get("y"):
                nodes[fields[0][1:]] = (float(by_letter["x"]), float(by_letter["y"]))
        elif "highway" in opl_tags(by_letter.get("T", "")):
            ways.append([r for r in by_letter.get("N", "").split(",") if r.startswith("n")])
    found = {}
    for refs in ways:
        ids = [r[1:] for r in refs]
        for i, node in enumerate(ids):
            before = nodes.get(ids[i - 1]) if i > 0 else None
            here, after = nodes.get(node), nodes.get(ids[i + 1]) if i + 1 < len(ids) else None
            if here is None or (before is None and after is None):
                continue
            found.setdefault("n" + node, []).append(way_bearing(before or here, after or here))
    out = {}
    for node, values in found.items():
        if all(min(abs(v - values[0]) % 360, 360 - abs(v - values[0]) % 360) <= 20 for v in values):
            out[node] = values[0]
    return out


def resolve_relative_directions(cameras, bearings):
    """forward/backward of cameras become degrees when the way is known (in place)."""
    for cam in cameras:
        word = str(cam.get("direction", "")).strip().lower()
        if word in ("forward", "backward") and str(cam["id"]) in bearings:
            deg = (bearings[str(cam["id"])] + (180.0 if word == "backward" else 0.0)) % 360.0
            cam["direction"] = str(int(round(deg)) % 360)


def rounded(coords):
    return [[round(c[0], DIGITS), round(c[1], DIGITS)] for c in coords]


def load_rules(path=RULES):
    """The rules of ztl-rules.json, each with its name pattern compiled. Exits on a bad file."""
    rules = json.loads(Path(path).read_text(encoding="utf-8"))
    for rule in rules:
        match = rule["match"]
        pattern = match.get("namePattern")
        rule["_re"] = re.compile(pattern, re.I) if pattern else None
    return rules


def first_point(item):
    points = item.get("ring") or item.get("line") or [[0, 0]]
    return points[0]


def rule_for(item, rules):
    """The first rule that matches a ztl item, or None (no rule: the app says nothing about motorcycles).

    A rule matches when the OSM id of the item (without the `#n` ring suffix) is in match.relations,
    or when match.namePattern is found in one of the item's names, or when the rule has only a bbox.
    A bbox, if present, must contain the first point of the item for a pattern or bbox-only match.
    """
    osm_id = str(item["id"]).split("#")[0]
    names = list((item.get("names") or {}).values())
    for rule in rules:
        match = rule["match"]
        if osm_id in match.get("relations", []):
            return rule
        box = match.get("bbox")
        if box:
            lon, lat = first_point(item)
            if not (box[0] <= lon <= box[2] and box[1] <= lat <= box[3]):
                continue
        if rule.get("_re") is not None:
            if any(rule["_re"].search(n) for n in names):
                return rule
        elif box:
            return rule
    return None


def apply_rules(ztl, rules):
    """Adds the optional rule fields to every ztl item that has a matching rule."""
    for item in ztl:
        rule = rule_for(item, rules)
        if rule:
            item["motorcycleRule"] = rule["motorcycle"]
            item["mopedRule"] = rule["moped"]
            item["ruleCity"] = rule["city"]
            item["ruleNote"] = rule["note"]
            item["ruleSource"] = rule["source"]
            item["ruleChecked"] = rule["checked"]
    return ztl


def notes(lines, keep_camera=lambda lon, lat: True):
    """Closures and cameras of the GeoJSON lines; cameras only where keep_camera(lon, lat)."""
    return notes_all(lines, keep_camera)[:2]


def notes_all(lines, keep_camera=lambda lon, lat: True):
    """Closures, cameras and ZTL zones of the GeoJSON lines."""
    return notes_full(lines, keep_camera)[:3]


def notes_full(lines, keep_camera=lambda lon, lat: True):
    """Closures, cameras, ZTL zones and low-emission zones (lez) of the GeoJSON lines."""
    closures, cameras, ztl, lez = [], [], [], []
    for line in lines:
        line = line.strip().lstrip("\x1e")  # geojsonseq may start each record with RS
        if not line:
            continue
        feature = json.loads(line)
        tags = feature.get("properties") or {}
        geometry = feature.get("geometry") or {}
        osm_id = feature.get("id")
        if tags.get("boundary") == "low_emission_zone" and geometry.get("type") in ("Polygon", "MultiPolygon"):
            outers = [geometry["coordinates"][0]] if geometry["type"] == "Polygon" \
                else [polygon[0] for polygon in geometry["coordinates"]]
            outers = [ring for ring in outers if len(ring) >= 4]
            for i, ring in enumerate(outers):
                item = {"id": osm_id if len(outers) == 1 else f"{osm_id}#{i + 1}", "ring": rounded(ring),
                        "tags": {k: tags[k] for k in ZTL_KEYS if k in tags}}
                names = {k: tags[k] for k in NAME_KEYS if k in tags}
                if names:
                    item["names"] = names
                lez.append(item)
        if geometry.get("type") == "Point" and camera(tags):
            lon, lat = geometry["coordinates"]
            if not keep_camera(lon, lat):
                continue
            item = {"id": osm_id, "lat": round(lat, DIGITS), "lon": round(lon, DIGITS)}
            for key in ("maxspeed", "direction"):
                if key in tags:
                    item[key] = tags[key]
            cameras.append(item)
        elif geometry.get("type") in ("LineString", "Polygon", "MultiPolygon") and is_ztl(tags) and (
                geometry["type"] != "LineString" or tags.get("highway") in MOTOR_ROADS):
            kept = {k: tags[k] for k in ZTL_KEYS if k in tags}
            names = {k: tags[k] for k in NAME_KEYS if k in tags}
            if geometry["type"] == "LineString":
                parts = [{"id": osm_id, "highway": tags["highway"], "line": rounded(geometry["coordinates"])}]
            else:
                # A zone mapped as a relation can have several outer rings: one item each.
                outers = [geometry["coordinates"][0]] if geometry["type"] == "Polygon"                     else [polygon[0] for polygon in geometry["coordinates"]]
                parts = [{"id": osm_id if len(outers) == 1 else f"{osm_id}#{i + 1}", "ring": rounded(ring)}
                         for i, ring in enumerate(outers) if len(ring) >= 4]
            for item in parts:
                item["tags"] = dict(kept)
                if names:
                    item["names"] = dict(names)
                ztl.append(item)
        elif geometry.get("type") == "LineString" and closes(tags):
            item = {"id": osm_id, "highway": tags["highway"], "line": rounded(geometry["coordinates"])}
            item["tags"] = {k: tags[k] for k in CLOSURE_KEYS if k in tags}
            for key in NAME_KEYS:
                if key in tags:
                    item.setdefault("names", {})[key] = tags[key]
            closures.append(item)
    closures.sort(key=lambda c: str(c["id"]))
    cameras.sort(key=lambda c: str(c["id"]))
    ztl.sort(key=lambda z: str(z["id"]))
    lez.sort(key=lambda z: str(z["id"]))
    return closures, cameras, ztl, lez


def main(argv):
    args = list(argv)
    opl = None
    if "--average-speed" in args:
        i = args.index("--average-speed")
        if i + 1 >= len(args):
            sys.exit(__doc__)
        opl = args[i + 1]
        del args[i:i + 2]
    ways = None
    if "--ways" in args:
        i = args.index("--ways")
        if i + 1 >= len(args):
            sys.exit(__doc__)
        ways = args[i + 1]
        del args[i:i + 2]
    if len(args) not in (4, 5):
        sys.exit(__doc__)
    src, out, osm_date = args[1:4]
    keep = camera_country_check(load_borders(*args[4:]))
    with open(src, encoding="utf-8") as f:
        closures, cameras, ztl, lez = notes_full(f, keep)
    if ways is not None and os.path.exists(ways):
        with open(ways, encoding="utf-8") as f:
            resolve_relative_directions(cameras, way_bearings(f))
    apply_rules(ztl, load_rules())
    document = {"format": FORMAT, "osmDate": osm_date, "closures": closures, "cameras": cameras, "ztl": ztl,
                "lez": lez}
    tutor = None
    if opl is not None:
        with open(opl, encoding="utf-8") as f:
            tutor = document["averageSpeed"] = average_speed(f, keep)
    with open(out, "w", encoding="utf-8") as f:
        json.dump(document, f, ensure_ascii=False, separators=(",", ":"))
    print(f"{len(closures)} seasonal closures, {len(cameras)} speed cameras, {len(ztl)} ZTL ({sum('motorcycleRule' in z for z in ztl)} with a rule), {len(lez)} LEZ"
          + ("" if tutor is None else f", {len(tutor)} average-speed sections"))


if __name__ == "__main__":
    main(sys.argv)
