"""Writes the areas of the rest of the world (#666) into data/routing-areas.json, with their outlines.

Run by hand when the list below changes, never by a workflow (it needs shapely and the network):

  python -m venv .venv && .venv/bin/pip install shapely
  .venv/bin/python data/world_areas.py [--cache DIR]
  python3 -m unittest data/test_world_areas.py        # the checks, standard library only

Same method as data/europe_areas.py (#661): every area is a set of Geofabrik extracts ("core": the land
the area is for) plus the strips of its neighbours it carries ("carry": extracts downloaded and cut down to
STRIP_KM from the core). The outline is the core grown by STRIP_KM, cut to where the downloaded extracts
have data. The workflow merges the extracts and cuts the merged file to the outline (osmium extract).

Two areas that touch must overlap by at least 25 km (data/area_geometry.py), and only one side of each
border needs to carry the strip. Here the side is chosen by the script: the one whose extracts are smaller
(the cheaper strip). Areas of Europe (data/europe_areas.py) are never changed: where a world area meets
one, the world area carries the strip. Every area lists its "neighbours": the areas whose land is within
STRIP_KM of its own, so the tests can check each of those pairs.

Nothing here is built unless someone asks: every area is in the group "world" (never taken by "all", "new",
"stale" or the monthly schedule, see routing_areas.OPT_IN) and in one group per continent (world-na,
world-sa, world-af, world-as, world-oc) and, for the big countries, one for the country (world-us,
world-ca, world-ru, world-cn, world-in, world-br).

Sizes: download_mb is the sum of the extracts, build_mb estimates the merged file after the cut,
est_min the runner time (estimate_minutes, calibrated on the measured builds, #653).
"""
import argparse
import json
import math
import os
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import europe_areas  # noqa: E402  (constants and helpers; shapely is imported only by main)

HERE = europe_areas.HERE
AREAS = europe_areas.AREAS
OUTLINES = europe_areas.OUTLINES
INDEX_URL = europe_areas.INDEX_URL
STRIP_KM = europe_areas.STRIP_KM
SHRINK_KM = 1.0
# Wider than Europe's 0.3 km: the outlines of archipelagos (Nunavut, Indonesia, Pacific) are long, and the
# index of the areas carries every outline to the phone.
SIMPLIFY_KM = 1.0
MIN_PART_KM2 = 2.0
# An extract that reaches into the strip of an area only with a sliver (two polygons that touch at sea) is not a
# neighbour: less than this much of it inside the strip and it is left out.
MIN_STRIP_KM2 = 150.0

CONTINENTS = {"na": "North America", "sa": "South America", "af": "Africa", "as": "Asia", "oc": "Oceania"}

# Limits of a free runner (measured, #653: Italy 2.3 GB in 47 min, Balkans 2.0 GB in 34 min, Turkey 0.7 GB in
# 20 min, Alps 2.2 GB in 84 min of which 61 min of download; 6 h job limit, 16 GB memory, 12 GB swap).
MAX_DOWNLOAD_MB = 5000
MAX_BUILD_MB = 3500
JOB_LIMIT_MIN = 330


def estimate_minutes(download_mb, build_mb, slow_download=False):
    """Runner minutes of one area. Setup and publish ~10 min, the filter, the tiles and the packs ~12 min per GB
    of cut data, the download 5 min per GB from a fast source, 28 min per GB when Geofabrik is slow (Alps)."""
    return round(10 + 12 * build_mb / 1000 + (28 if slow_download else 5) * download_mb / 1000)


# id, name, continent, extra groups, core extracts (ids of the Geofabrik index). Keep ids under 21 characters.
WORLD = [
    # North America
    ("ca-west", "Canada west: British Columbia, Alberta, Yukon", "na", ["world-ca"],
     ["british-columbia", "alberta", "yukon"]),
    ("ca-north", "Canada north: Northwest Territories, Nunavut", "na", ["world-ca"],
     ["northwest-territories", "nunavut"]),
    ("ca-central", "Canada centre: Saskatchewan, Manitoba, Ontario", "na", ["world-ca"],
     ["saskatchewan", "manitoba", "ontario"]),
    ("ca-east", "Canada east: Quebec and the Atlantic provinces", "na", ["world-ca"],
     ["quebec", "new-brunswick", "nova-scotia", "prince-edward-island", "newfoundland-and-labrador"]),
    ("greenland", "Greenland", "na", [], ["greenland"]),
    ("us-pnw", "US Pacific North-West: Washington, Oregon, Idaho, Montana", "na", ["world-us"],
     ["us/washington", "us/oregon", "us/idaho", "us/montana"]),
    ("us-california", "US California and Nevada", "na", ["world-us"], ["us/california", "us/nevada"]),
    ("us-southwest", "US South-West: Arizona, New Mexico, Utah, Colorado, Wyoming", "na", ["world-us"],
     ["us/arizona", "us/new-mexico", "us/utah", "us/colorado", "us/wyoming"]),
    ("us-plains", "US Plains: Dakotas, Nebraska, Kansas, Missouri, Iowa, Minnesota", "na", ["world-us"],
     ["us/north-dakota", "us/south-dakota", "us/nebraska", "us/kansas", "us/missouri", "us/iowa",
      "us/minnesota"]),
    ("us-great-lakes", "US Great Lakes: Wisconsin, Michigan, Illinois, Indiana, Ohio", "na", ["world-us"],
     ["us/wisconsin", "us/michigan", "us/illinois", "us/indiana", "us/ohio"]),
    ("us-south-central", "US South Central: Texas, Louisiana, Arkansas, Oklahoma", "na", ["world-us"],
     ["us/texas", "us/louisiana", "us/arkansas", "us/oklahoma"]),
    ("us-southeast", "US South-East: Florida, Georgia, Carolina, Alabama, Tennessee, Mississippi", "na",
     ["world-us"],
     ["us/south-carolina", "us/georgia", "us/florida", "us/alabama", "us/tennessee", "us/mississippi"]),
    ("us-mid-atlantic", "US Mid-Atlantic: Virginia, Maryland, Kentucky, North Carolina", "na", ["world-us"],
     ["us/delaware", "us/maryland", "us/district-of-columbia", "us/virginia", "us/west-virginia",
      "us/kentucky", "us/north-carolina"]),
    ("us-northeast", "US North-East: New England, New York, New Jersey, Pennsylvania", "na", ["world-us"],
     ["us/maine", "us/new-hampshire", "us/vermont", "us/massachusetts", "us/rhode-island",
      "us/connecticut", "us/new-york", "us/new-jersey", "us/pennsylvania"]),
    ("us-alaska-hawaii", "Alaska and Hawaii", "na", ["world-us"], ["us/alaska", "us/hawaii"]),
    ("mexico", "Mexico", "na", [], ["mexico"]),
    ("central-america", "Central America and the Caribbean", "na", [],
     ["guatemala", "belize", "honduras", "el-salvador", "nicaragua", "costa-rica", "panama", "cuba",
      "haiti-and-domrep", "jamaica", "bahamas", "us/puerto-rico", "us/us-virgin-islands"]),
    # South America
    ("br-south", "Brazil south and centre-west", "sa", ["world-br"], ["sul", "centro-oeste"]),
    ("br-southeast", "Brazil south-east: Sao Paulo, Rio, Minas Gerais", "sa", ["world-br"], ["sudeste"]),
    # Brazil north-east and Argentina etc. were one area each, over the 1000-file limit of a Release
    # (run 51195006164: 1169 and 1211 files): split in two.
    ("br-northeast", "Brazil north-east", "sa", ["world-br"], ["nordeste"]),
    ("br-north", "Brazil north: Amazon", "sa", ["world-br"], ["norte"]),
    ("sa-north", "Colombia, Venezuela, Ecuador and the Guianas", "sa", [],
     ["colombia", "venezuela", "ecuador", "guyana", "suriname"]),
    ("sa-andes", "Peru and Bolivia", "sa", [], ["peru", "bolivia"]),
    ("sa-argentina", "Argentina", "sa", [], ["argentina"]),
    ("sa-chile", "Chile, Uruguay and Paraguay", "sa", [], ["chile", "uruguay", "paraguay"]),
    # Africa. Every Africa area was one of six, over the 1000-file limit of a Release (run 51357648760:
    # 1149 to 1505 files each; af-east, 472 files, was the only one that fitted): split in sixteen, each
    # estimated at 300 to 700 files (about 1.05 packs per 1-degree land cell of the outline, 2 x 1.08 files per pack).
    ("af-morocco", "Morocco, Western Sahara, Mauritania, Canary Islands", "af", [],
     ["morocco", "mauritania", "canary-islands"]),
    ("af-algeria", "Algeria", "af", [], ["algeria"]),
    ("af-libya", "Libya and Tunisia", "af", [], ["libya", "tunisia"]),
    ("af-egypt", "Egypt", "af", [], ["egypt"]),
    ("af-sudan", "Sudan and South Sudan", "af", [], ["sudan", "south-sudan"]),
    ("af-horn", "Eritrea, Ethiopia, Djibouti and Somalia", "af", [],
     ["eritrea", "ethiopia", "djibouti", "somalia"]),
    ("af-east", "Kenya, Uganda, Tanzania, Rwanda, Burundi", "af", [],
     ["kenya", "uganda", "tanzania", "rwanda", "burundi"]),
    ("af-west-gulf", "Nigeria, Benin, Togo, Ghana, Ivory Coast", "af", [],
     ["nigeria", "benin", "togo", "ghana", "ivory-coast"]),
    ("af-sahel", "Niger and Burkina Faso", "af", [], ["niger", "burkina-faso"]),
    ("af-west-atlantic", "Mali, Senegal, Gambia, Guinea, Guinea-Bissau, Sierra Leone, Liberia, Cape Verde", "af", [],
     ["mali", "senegal-and-gambia", "guinea", "guinea-bissau", "sierra-leone", "liberia", "cape-verde"]),
    ("af-central-north", "Chad, Cameroon, Central African Republic", "af", [],
     ["chad", "cameroon", "central-african-republic"]),
    ("af-congo", "Democratic Republic of the Congo", "af", [], ["congo-democratic-republic"]),
    ("af-central-west", "Angola, Gabon, Congo, Equatorial Guinea, Sao Tome and Principe", "af", [],
     ["angola", "gabon", "congo-brazzaville", "equatorial-guinea", "sao-tome-and-principe"]),
    ("af-southafrica", "South Africa, Lesotho, Eswatini", "af", [],
     ["south-africa-and-lesotho", "swaziland"]),
    ("af-southwest", "Namibia, Botswana, Zimbabwe", "af", [], ["namibia", "botswana", "zimbabwe"]),
    ("af-southeast", "Zambia, Malawi, Mozambique, Madagascar and the Indian Ocean islands", "af", [],
     ["zambia", "malawi", "mozambique", "madagascar", "mauritius", "comores", "seychelles"]),
    # Asia
    ("ru-urals", "Russia: Urals", "as", ["world-ru"], ["ural-fed-district"]),
    # Siberia, the Far East, Central Asia and west China were one area each, over the 1000-file limit of a
    # Release (run 51367367302: 1457 to 2485 files, 675 to 1126 packs; #852): split in smaller areas of 200 to
    # 400 packs (about 2.2 files per pack). The Russian federal districts are one Geofabrik extract each, so
    # their areas (and the two halves of Kazakhstan) share the extract and each is cut to its own range of longitude (CUTS below).
    ("ru-siberia-west", "Russia: West Siberia (Omsk, Novosibirsk, Tomsk, Altai)", "as", ["world-ru"],
     ["siberian-fed-district"]),
    ("ru-siberia-centre", "Russia: Central Siberia (Krasnoyarsk, Khakassia, Tuva)", "as", ["world-ru"],
     ["siberian-fed-district"]),
    ("ru-siberia-east", "Russia: East Siberia (Irkutsk)", "as", ["world-ru"], ["siberian-fed-district"]),
    ("ru-transbaikal", "Russia: Buryatia, Zabaikalsky and west Yakutia", "as", ["world-ru"],
     ["far-eastern-fed-district"]),
    ("ru-amur", "Russia: Amur, Primorsky and central Yakutia", "as", ["world-ru"], ["far-eastern-fed-district"]),
    ("ru-okhotsk", "Russia: Khabarovsk, Sakhalin and east Yakutia", "as", ["world-ru"],
     ["far-eastern-fed-district"]),
    ("ru-pacific-north", "Russia: Kamchatka, Magadan and Chukotka", "as", ["world-ru"],
     ["far-eastern-fed-district"]),
    ("cn-north", "China north and north-east", "as", ["world-cn"],
     ["beijing", "tianjin", "hebei", "shanxi", "inner-mongolia", "liaoning", "jilin", "heilongjiang",
      "shandong", "henan"]),
    ("cn-southeast", "China east and south", "as", ["world-cn"],
     ["shanghai", "jiangsu", "zhejiang", "anhui", "fujian", "jiangxi", "hubei", "hunan", "guangdong",
      "guangxi", "hainan", "hong-kong", "macau"]),
    ("cn-xinjiang", "China: Xinjiang", "as", ["world-cn"], ["xinjiang"]),
    ("cn-tibet", "China: Tibet and Qinghai", "as", ["world-cn"], ["tibet", "qinghai"]),
    ("cn-southwest", "China: Sichuan, Yunnan, Guizhou, Chongqing, Gansu, Shaanxi, Ningxia", "as", ["world-cn"],
     ["sichuan", "chongqing", "guizhou", "yunnan", "gansu", "shaanxi", "ningxia"]),
    ("japan", "Japan", "as", [], ["japan"]),
    ("korea", "South and North Korea", "as", [], ["south-korea", "north-korea"]),
    ("taiwan", "Taiwan", "as", [], ["taiwan"]),
    ("in-north", "India north", "as", ["world-in"], ["northern-zone"]),
    ("in-central-west", "India west and centre", "as", ["world-in"], ["western-zone", "central-zone"]),
    ("in-south", "India south", "as", ["world-in"], ["southern-zone"]),
    ("in-east", "India east and north-east", "as", ["world-in"], ["eastern-zone", "north-eastern-zone"]),
    ("himalaya-bengal", "Nepal, Bhutan and Bangladesh", "as", [], ["nepal", "bhutan", "bangladesh"]),
    ("pakistan-afghan", "Pakistan and Afghanistan", "as", [], ["pakistan", "afghanistan"]),
    ("sri-lanka", "Sri Lanka and Maldives", "as", [], ["sri-lanka", "maldives"]),
    ("sea-mainland", "Thailand, Vietnam, Cambodia, Laos, Myanmar", "as", [],
     ["thailand", "vietnam", "cambodia", "laos", "myanmar"]),
    ("my-sumatra", "Malaysia, Singapore, Brunei and Sumatra", "as", [],
     ["malaysia-singapore-brunei", "sumatra"]),
    ("id-java", "Java, Bali and Nusa Tenggara", "as", [], ["java", "nusa-tenggara"]),
    ("id-east", "Kalimantan, Sulawesi, Maluku, Papua, East Timor", "as", [],
     ["kalimantan", "sulawesi", "maluku", "papua", "east-timor"]),
    ("philippines", "Philippines", "as", [], ["philippines"]),
    ("levant-iraq", "Israel, Palestine, Jordan, Lebanon, Syria, Iraq", "as", [],
     ["israel-and-palestine", "jordan", "lebanon", "syria", "iraq"]),
    ("arabia", "Arabian Peninsula", "as", [], ["gcc-states", "yemen"]),
    ("iran", "Iran", "as", [], ["iran"]),
    ("kazakhstan-west", "Kazakhstan west of 67 degrees east", "as", [], ["kazakhstan"]),
    ("kazakhstan-east", "Kazakhstan east of 67 degrees east", "as", [], ["kazakhstan"]),
    ("mongolia", "Mongolia", "as", [], ["mongolia"]),
    ("central-asia-south", "Uzbekistan, Kyrgyzstan, Tajikistan, Turkmenistan", "as", [],
     ["uzbekistan", "kyrgyzstan", "tajikistan", "turkmenistan"]),
    # Oceania
    ("au-east", "Australia east: Queensland, New South Wales, Victoria, Tasmania", "oc", [],
     ["queensland", "new-south-wales", "act", "victoria", "tasmania"]),
    # Australia west and centre was one area, over the 1000-file limit of a Release (run 51316145402:
    # 1211 files): split in two.
    ("au-west", "Australia west: Western Australia", "oc", [], ["western-australia"]),
    ("au-centre", "Australia centre: South Australia, Northern Territory", "oc", [],
     ["south-australia", "northern-territory"]),
    ("nz", "New Zealand", "oc", [], ["new-zealand"]),
    ("melanesia", "Papua New Guinea, Solomon Islands, Vanuatu, New Caledonia, Fiji", "oc", [],
     ["papua-new-guinea", "solomon-islands", "vanuatu", "new-caledonia", "fiji"]),
    ("pacific-islands", "Polynesia, Micronesia and the small Pacific states", "oc", [],
     ["polynesie-francaise", "samoa", "american-oceania", "tonga", "kiribati", "micronesia",
      "marshall-islands", "palau", "nauru", "cook-islands", "niue", "tuvalu", "tokelau", "wallis-et-futuna"]),
]


# Areas that share one extract as their core: each keeps only the part of it inside these boxes
# (min lon, min lat, max lon, max lat), neighbours along the cut (the strip of 25 km each side comes from the
# extract, so they overlap there).
CUTS = {
    "kazakhstan-west": [(0, -90, 67, 90)],
    "kazakhstan-east": [(67, -90, 180, 90)],
    "ru-siberia-west": [(0, -90, 91, 90)],
    "ru-siberia-centre": [(91, -90, 102, 90)],
    "ru-siberia-east": [(102, -90, 180, 90)],
    "ru-transbaikal": [(0, -90, 125, 90)],
    "ru-amur": [(125, -90, 138, 90)],
    "ru-okhotsk": [(138, -90, 156, 90)],
    # Chukotka crosses the antimeridian.
    "ru-pacific-north": [(156, -90, 180, 90), (-180, -90, -160, 90)],
}
RU_FAR_EAST = ["ru-transbaikal", "ru-amur", "ru-okhotsk", "ru-pacific-north"]


# The Geofabrik outlines reach out over the sea, so two lands a strait apart look like neighbours. Pairs of
# areas that meet only across open sea (no road, no regular ferry on this scale) carry nothing of each other:
SEA_CONTACT = {frozenset(p) for p in [
    ("greenland", "ca-north"), ("greenland", "ca-east"),                    # Ellesmere, Labrador Sea
    *[(r, "us-alaska-hawaii") for r in RU_FAR_EAST], *[(r, "japan") for r in RU_FAR_EAST],  # Bering, La Perouse Strait
    ("japan", "korea"), ("japan", "taiwan"),                                # Tsushima, Ryukyu
    ("philippines", "taiwan"), ("philippines", "cn-southeast"), ("philippines", "sea-mainland"),
    ("philippines", "my-sumatra"), ("philippines", "id-east"),             # South China Sea, Sulu and Celebes seas
    ("in-south", "sri-lanka"), ("in-south", "sea-mainland"), ("in-south", "my-sumatra"),  # Palk strait, Andaman Sea
    ("id-east", "pacific-islands"), ("au-east", "id-east"), ("au-east", "melanesia"),     # Palau, Torres Strait
    ("nz", "au-east"), ("melanesia", "pacific-islands"), ("pacific-islands", "japan"),
    ("ca-north", "ca-east"), 
    ("us-southeast", "central-america"), ("af-egypt", "arabia"), ("af-horn", "arabia"),   # Florida Strait, Red Sea
    ("arabia", "iran"), ("af-algeria", "iberia"),   # Gulf, Mediterranean off Oran
]}
# Areas whose outlines meet at a corner too small to need a strip of its own extracts (under MIN_STRIP_KM2), but
# that are neighbours all the same: the tests then check that they overlap deep enough.
TOUCHING = {frozenset(p) for p in [
    ("kazakhstan-east", "mongolia"),   # the Altai, where Kazakhstan, Russia, China and Mongolia meet
]}
# Extracts a world area does not carry although its outline meets the strip: only sea (or an uninhabited
# island) is within STRIP_KM of the area there.
NO_STRIP = {
    "ca-north": {"ontario"}, "ca-east": {"qikiqtaaluk"}, "greenland": {"norway"},
    "us-southeast": {"bahamas"}, "sa-north": {"honduras", "nicaragua", "jamaica"},
    **{r: {"us/alaska", "hokkaido"} for r in RU_FAR_EAST}, "japan": {"south-korea", "american-oceania"},
    "taiwan": {"kyushu"}, "in-south": {"sri-lanka", "maldives", "myanmar", "sumatra"},
    "sea-mainland": {"hainan"}, "id-java": {"kalimantan", "sulawesi", "maluku"},
    "levant-iraq": {"cyprus"}, "arabia": {"israel-and-palestine"}, "af-horn": {"gcc-states", "yemen"},
    "af-algeria": {"andalucia"},
    "au-east": {"papua", "papua-new-guinea"}, "nz": {"tasmania"},
    "melanesia": {"tonga", "micronesia", "tuvalu", "wallis-et-futuna"},
}


def groups_of(continent, extra):
    return ["world", f"world-{continent}"] + extra


def main():
    from shapely import ops
    from shapely.geometry import MultiPolygon, Polygon, box, shape

    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", default=os.path.join(tempfile.gettempdir(), "rideplan-world-areas"))
    args = ap.parse_args()
    os.makedirs(args.cache, exist_ok=True)
    with open(europe_areas.fetch(INDEX_URL, os.path.join(args.cache, "index-v1.json")), encoding="utf-8") as f:
        feats = {x["properties"]["id"]: x for x in json.load(f)["features"]}
    children = {}
    for k, x in feats.items():
        children.setdefault(x["properties"].get("parent"), []).append(k)

    def url(k):
        return feats[k]["properties"]["urls"]["pbf"]

    geoms = {}

    def geom(k):
        if k not in geoms:
            geoms[k] = shape(feats[k]["geometry"]).buffer(0)
        return geoms[k]

    with open(AREAS, encoding="utf-8") as f:
        data = json.load(f)
    old_world = {a["id"] for a in data["areas"] if "world" in a.get("groups", [])}
    # Areas of Europe: never changed. Their core extracts are the neighbours a world area may carry.
    fixed = {a["id"]: a["core"] for a in data["areas"] if a["id"] not in old_world and a.get("core")}
    ids = [w[0] for w in WORLD]
    assert len(ids) == len(set(ids)) and not set(ids) & set(fixed), "repeated area id"
    core_of = {w[0]: w[4] for w in WORLD}
    used = [k for w in WORLD for k in w[4]]
    shared = {k for k in used if used.count(k) > 1}
    # An extract may be the core of several areas only when each of them is cut to its own part of it (CUTS).
    assert all(w[0] in CUTS for w in WORLD if set(w[4]) & shared), "an extract is the core of two areas: " + str(
        sorted(shared))
    for k in used:
        assert k in feats and url(k), f"no extract {k}"

    # One local plane per area: the same km as the app's local plane near each place (like europe_areas).
    planes, grown, core_geo = {}, {}, {}
    for area_id, name, continent, extra, core in WORLD:
        core_geo[area_id] = ops.unary_union([geom(k) for k in core])
        if area_id in CUTS:
            core_geo[area_id] = core_geo[area_id].intersection(
                ops.unary_union([box(*b) for b in CUTS[area_id]]))
        lon0 = (core_geo[area_id].bounds[0] + core_geo[area_id].bounds[2]) / 2
        planes[area_id] = lon0

    def fwd_for(lon0):
        return lambda x, y, z=None: ((x - lon0) * 111.32 * math.cos(math.radians(y)), y * 110.57)

    def back_for(lon0):
        def back(x, y, z=None):
            lat = y / 110.57
            return (x / (111.32 * math.cos(math.radians(lat))) + lon0, lat)
        return back

    def proj(g, lon0):
        f = fwd_for(lon0)
        return ops.transform(lambda xs, ys: tuple(zip(*[f(x, y) for x, y in zip(xs, ys)])), g)

    def unproj(g, lon0):
        b = back_for(lon0)
        return ops.transform(lambda xs, ys: tuple(zip(*[b(x, y) for x, y in zip(xs, ys)])), g)

    for area_id in ids:
        grown[area_id] = proj(core_geo[area_id], planes[area_id]).buffer(STRIP_KM, quad_segs=8)

    def leaves(k, area_id):
        """The smallest extracts under k that meet the strip of area_id (k itself if it has none)."""
        lon0 = planes[area_id]
        whole = proj(geom(k), lon0)
        if not whole.intersects(grown[area_id]):
            return []
        subs = [c for c in children.get(k, []) if feats[c]["properties"]["urls"].get("pbf")]
        hits = [c for c in subs if proj(geom(c), lon0).intersects(grown[area_id])]
        if not hits or ops.unary_union([proj(geom(c), lon0) for c in subs]).intersection(whole).area < 0.5 * whole.area:
            return [k]
        return [leaf for c in hits for leaf in leaves(c, area_id)]

    mb = europe_areas.sizes([x["properties"]["urls"]["pbf"] for x in feats.values()
                             if x["properties"]["urls"].get("pbf")], args.cache)

    def cost(leaf_list):
        return sum(mb[url(k)] for k in leaf_list)

    def strip_of(area_id, other_core):
        out = []
        for k in other_core:
            for leaf in leaves(k, area_id):
                if leaf in out or leaf in NO_STRIP.get(area_id, ()) or leaf in core_of[area_id]:
                    continue
                if proj(geom(leaf), planes[area_id]).intersection(grown[area_id]).area >= MIN_STRIP_KM2:
                    out.append(leaf)
        return out

    # The strip every world area must carry from Europe, and the choice of the carrier between world areas.
    carry = {i: [] for i in ids}
    neighbours = {i: [] for i in ids}
    for i in ids:
        for e, cores in fixed.items():
            leaf_list = strip_of(i, [k for k in cores if k in feats])
            if leaf_list:
                neighbours[i].append(e)
                carry[i] += [k for k in leaf_list if k not in carry[i] and k not in core_of[i]]
    for n, x in enumerate(ids):
        for y in ids[n + 1:]:
            if frozenset((x, y)) in SEA_CONTACT:
                continue
            if set(core_of[x]) & set(core_of[y]):   # two cuts of one extract: neighbours if they touch along the cut
                if proj(core_geo[y], planes[x]).intersects(grown[x]):
                    neighbours[x].append(y)
                    neighbours[y].append(x)
            # What x carries if x is the carrier. A cut area counts only where its own part of the extract is.
            x_gets = strip_of(x, core_of[y]) if y not in CUTS or proj(core_geo[y], planes[x]).intersects(grown[x]) else []
            y_gets = strip_of(y, core_of[x]) if x not in CUTS or proj(core_geo[x], planes[y]).intersects(grown[y]) else []
            if frozenset((x, y)) in TOUCHING and not set(core_of[x]) & set(core_of[y]):
                neighbours[x].append(y)
                neighbours[y].append(x)
            if not x_gets and not y_gets:
                continue
            if not set(core_of[x]) & set(core_of[y]):
                neighbours[x].append(y)
                neighbours[y].append(x)
            if x_gets and (not y_gets or cost(x_gets) <= cost(y_gets)):
                carry[x] += [k for k in x_gets if k not in carry[x]]
            else:
                carry[y] += [k for k in y_gets if k not in carry[y]]

    out = []
    for area_id, name, continent, extra, core in WORLD:
        lon0 = planes[area_id]
        strips = carry[area_id]
        core_p = proj(core_geo[area_id], lon0)
        data_p = ops.unary_union([proj(geom(k), lon0) for k in core + strips]).buffer(-SHRINK_KM)
        outline = grown[area_id].intersection(data_p).simplify(SIMPLIFY_KM)
        parts = [p for p in getattr(outline, "geoms", [outline]) if isinstance(p, Polygon) and p.area >= MIN_PART_KM2]
        outline = unproj(MultiPolygon(parts), lon0)
        srcs = [url(k) for k in core + strips]
        build = 0.0
        for k in core + strips:
            g = proj(geom(k), lon0)
            share = 1.0 if k in core and area_id not in CUTS else min(1.0, g.intersection(proj(outline, lon0)).area / g.area)
            build += mb[url(k)] * share
        europe_areas.write_poly(os.path.join(OUTLINES, f"{area_id}.poly"), area_id, outline)
        b = outline.bounds
        entry = {
            "id": area_id,
            "name": name,
            "release": f"routing-{area_id}",
            "groups": groups_of(continent, extra),
            "core": core,
            "carry": strips,
            "clip": True,
            "sources": srcs,
            "poly": f"data/outlines/{area_id}.poly",
            "bbox": [math.floor(b[0] * 10) / 10, math.floor(b[1] * 10) / 10, math.ceil(b[2] * 10) / 10,
                     math.ceil(b[3] * 10) / 10],
            "download_mb": round(sum(mb[u] for u in srcs) / 1e6),
            "build_mb": round(build / 1e6),
            "neighbours": sorted(set(neighbours[area_id])),
        }
        entry["est_min"] = estimate_minutes(entry["download_mb"], entry["build_mb"])
        print(f"{area_id:18} download {entry['download_mb']:5} MB  build ~{entry['build_mb']:5} MB  "
              f"~{entry['est_min']:3} min  strips {strips}")
        out.append(entry)

    # An area that was in the list and is not any more (split into others) goes away with its outline.
    gone = old_world - set(ids)
    for g in gone:
        if os.path.exists(os.path.join(OUTLINES, g + ".poly")):
            os.remove(os.path.join(OUTLINES, g + ".poly"))
    rest = [a for a in data["areas"] if a["id"] not in set(ids) | gone]
    # Before the placeholder "planet" (bbox only): it stays last.
    tail = [a for a in rest if a["id"] == "planet"]
    data["areas"] = [a for a in rest if a["id"] != "planet"] + out + tail
    data["overlap_exceptions"] = {k: v for k, v in data.get("overlap_exceptions", {}).items()
                                  if not set(k.split("/")) & (set(ids) | gone)}
    write(data)
    data["overlap_exceptions"].update(exceptions(ids))
    data["overlap_exceptions"] = dict(sorted(data["overlap_exceptions"].items()))
    write(data)


def write(data):
    with open(AREAS, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


# Pairs that touch on land but have a longer taper than the generic rule allows, with the reason.
SPECIAL = {
    "id-east/id-java": "East Timor (id-east) and West Timor (id-java) share one land border; the rest of the strip "
                       "is the sea along the Nusa Tenggara coast, which the East Timor extract reaches over",
}
# A land border may taper at a coast or where a third area starts, so some places of a strip are thin. At most
# this share of the overlap, however (the overlap is deep everywhere else).
MAX_THIN_SHARE = 0.10


def exceptions(ids):
    """overlap_exceptions for the pairs of the world areas that touch but fail the strip check of
    data/area_geometry.py: a reason for each, measured here and checked again by test_world_areas.py."""
    import area_geometry
    import routing_areas

    areas = {a["id"]: a for a in routing_areas.areas(AREAS)}
    out, unknown = {}, []
    for x, y, o in area_geometry.pairs(area_geometry.load_outlines(AREAS)):
        if not {x, y} & set(ids) or area_geometry.fine(o):
            continue
        key = f"{x}/{y}"
        share = len(o["thin"]) / o["places"]
        neighbours = y in areas[x].get("neighbours", []) or x in areas[y].get("neighbours", [])
        if key in SPECIAL:
            out[key] = SPECIAL[key]
        elif neighbours:
            if o["depth"] >= area_geometry.DEEP_KM and share <= MAX_THIN_SHARE:
                out[key] = (f"land border, strip {2 * o['depth']:.0f} km wide; {len(o['thin'])} of {o['places']} "
                            f"places ({share:.0%}) are thin, where the strip tapers at a coast or where a third "
                            f"area starts")
            else:
                unknown.append(key)
        elif frozenset((x, y)) in SEA_CONTACT:
            out[key] = ("they meet only across the sea (no road crosses): Geofabrik extracts reach out over the "
                        "water, so the outlines overlap there; the overlap is water")
        else:
            unknown.append(key)
    if unknown:
        sys.exit("pairs that need a look (a SEA_CONTACT or SPECIAL entry, or a wider strip): " + ", ".join(unknown))
    return out


if __name__ == "__main__":
    sys.exit(main())
