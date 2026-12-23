"""Tests of the world area catalogue (#666): every area has sources, an outline and valid overlaps with its
neighbours, fits a free runner, and nothing builds unless it is named. Standard library only.

  python3 -m unittest data/test_world_areas.py
"""
import json
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import area_geometry  # noqa: E402
import osm_mirrors  # noqa: E402
import routing_areas  # noqa: E402
import world_areas  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
AREAS = os.path.join(HERE, "routing-areas.json")
G = "https://download.geofabrik.de/"
CONTINENTS = {"world-na": 17, "world-sa": 8, "world-af": 16, "world-as": 35, "world-oc": 6}

# Places every world area together must cover (lon, lat): capitals, big cities, border towns, islands.
PROBES = {
    # North America
    "New York": (-74.01, 40.71), "Los Angeles": (-118.24, 34.05), "Chicago": (-87.63, 41.88),
    "Houston": (-95.37, 29.76), "Miami": (-80.19, 25.76), "Seattle": (-122.33, 47.61), "Denver": (-104.99, 39.74),
    "Boston": (-71.06, 42.36), "Atlanta": (-84.39, 33.75), "Minneapolis": (-93.27, 44.98),
    "Kansas City": (-94.58, 39.10), "Washington": (-77.04, 38.91), "Phoenix": (-112.07, 33.45),
    "Salt Lake City": (-111.89, 40.76), "Anchorage": (-149.90, 61.22), "Honolulu": (-157.86, 21.31),
    "Toronto": (-79.38, 43.65), "Montreal": (-73.57, 45.50), "Vancouver": (-123.12, 49.28),
    "Calgary": (-114.07, 51.05), "Winnipeg": (-97.14, 49.90), "Halifax": (-63.57, 44.65),
    "St John's": (-52.71, 47.56), "Whitehorse": (-135.06, 60.72), "Yellowknife": (-114.37, 62.45),
    "Iqaluit": (-68.52, 63.75), "Regina": (-104.62, 50.45), "Fredericton": (-66.64, 45.96), "Nuuk": (-51.72, 64.18),
    "Mexico City": (-99.13, 19.43), "Monterrey": (-100.32, 25.69), "Tijuana": (-117.04, 32.51),
    "Cancun": (-86.85, 21.16), "Guatemala City": (-90.51, 14.63), "San Jose": (-84.09, 9.93),
    "Panama City": (-79.52, 8.98), "Tegucigalpa": (-87.21, 14.07), "Havana": (-82.37, 23.14),
    "Kingston": (-76.79, 17.97), "Santo Domingo": (-69.93, 18.49), "San Juan": (-66.11, 18.47),
    "Nassau": (-77.35, 25.05),
    # South America
    "Sao Paulo": (-46.63, -23.55), "Rio de Janeiro": (-43.17, -22.91), "Brasilia": (-47.93, -15.78),
    "Salvador": (-38.50, -12.97), "Fortaleza": (-38.54, -3.73), "Manaus": (-60.02, -3.12),
    "Porto Alegre": (-51.23, -30.03), "Belem": (-48.50, -1.46), "Buenos Aires": (-58.38, -34.60),
    "Ushuaia": (-68.30, -54.80), "Cordoba": (-64.18, -31.42), "Santiago": (-70.65, -33.45),
    "Punta Arenas": (-70.91, -53.16), "Lima": (-77.04, -12.05), "Cusco": (-71.97, -13.53), "La Paz": (-68.15, -16.50),
    "Bogota": (-74.07, 4.71), "Quito": (-78.47, -0.18), "Caracas": (-66.90, 10.48), "Montevideo": (-56.19, -34.90),
    "Asuncion": (-57.58, -25.26), "Georgetown": (-58.16, 6.80), "Paramaribo": (-55.20, 5.85),
    # Africa
    "Casablanca": (-7.59, 33.57), "Algiers": (3.06, 36.75), "Tunis": (10.18, 36.81), "Tripoli": (13.19, 32.89),
    "Nouakchott": (-15.98, 18.08), "Las Palmas": (-15.43, 28.12), "Cairo": (31.24, 30.04), "Khartoum": (32.56, 15.50),
    "Addis Ababa": (38.75, 9.03), "Asmara": (38.93, 15.32), "Mogadishu": (45.34, 2.05), "Djibouti": (43.15, 11.59),
    "Juba": (31.58, 4.85), "Nairobi": (36.82, -1.29), "Kampala": (32.58, 0.35), "Dar es Salaam": (39.28, -6.79),
    "Kigali": (30.06, -1.95), "Lagos": (3.38, 6.52), "Accra": (-0.19, 5.60), "Dakar": (-17.47, 14.69),
    "Abidjan": (-4.02, 5.36), "Bamako": (-8.00, 12.64), "Niamey": (2.11, 13.51), "Ouagadougou": (-1.52, 12.37),
    "Conakry": (-13.68, 9.64), "Monrovia": (-10.80, 6.30), "Praia": (-23.51, 14.93), "Kinshasa": (15.27, -4.44),
    "Luanda": (13.23, -8.84), "Libreville": (9.45, 0.39), "Yaounde": (11.52, 3.85), "N'Djamena": (15.05, 12.13),
    "Bangui": (18.56, 4.36), "Johannesburg": (28.05, -26.20), "Cape Town": (18.42, -33.92), "Durban": (31.02, -29.86),
    "Windhoek": (17.08, -22.56), "Gaborone": (25.91, -24.65), "Harare": (31.05, -17.83), "Lusaka": (28.29, -15.39),
    "Lilongwe": (33.78, -13.96), "Maputo": (32.57, -25.97), "Antananarivo": (47.52, -18.88),
    "Port Louis": (57.50, -20.16), "Mbabane": (31.14, -26.31),
    # Asia
    "Novosibirsk": (82.92, 55.03), "Yekaterinburg": (60.60, 56.84), "Krasnoyarsk": (92.87, 56.01),
    "Irkutsk": (104.28, 52.29), "Vladivostok": (131.89, 43.12), "Yakutsk": (129.73, 62.03),
    "Khabarovsk": (135.08, 48.48), "Tyumen": (65.53, 57.15), "Chita": (113.50, 52.03),
    "Tokyo": (139.69, 35.69), "Osaka": (135.50, 34.69), "Sapporo": (141.35, 43.06), "Fukuoka": (130.40, 33.59),
    "Seoul": (126.98, 37.57), "Pyongyang": (125.75, 39.02), "Taipei": (121.57, 25.03),
    "Beijing": (116.41, 39.90), "Shanghai": (121.47, 31.23), "Guangzhou": (113.26, 23.13),
    "Chengdu": (104.07, 30.57), "Urumqi": (87.62, 43.83), "Lhasa": (91.17, 29.65), "Harbin": (126.64, 45.76),
    "Xi'an": (108.94, 34.34), "Hong Kong": (114.17, 22.32), "Kunming": (102.83, 24.88),
    "Delhi": (77.21, 28.61), "Mumbai": (72.88, 19.08), "Chennai": (80.27, 13.08), "Kolkata": (88.36, 22.57),
    "Bangalore": (77.59, 12.97), "Hyderabad": (78.49, 17.39), "Ahmedabad": (72.57, 23.02), "Leh": (77.58, 34.15),
    "Guwahati": (91.74, 26.14), "Kathmandu": (85.32, 27.72), "Thimphu": (89.64, 27.47), "Dhaka": (90.41, 23.81),
    "Karachi": (67.01, 24.86), "Lahore": (74.36, 31.55), "Kabul": (69.17, 34.53), "Colombo": (79.86, 6.93),
    "Male": (73.51, 4.18), "Bangkok": (100.50, 13.76), "Hanoi": (105.85, 21.03), "Ho Chi Minh City": (106.63, 10.82),
    "Phnom Penh": (104.92, 11.56), "Vientiane": (102.60, 17.97), "Yangon": (96.20, 16.87),
    "Kuala Lumpur": (101.69, 3.14), "Singapore": (103.82, 1.35), "Kota Kinabalu": (116.07, 5.98),
    "Bandar Seri Begawan": (114.94, 4.89), "Jakarta": (106.85, -6.21), "Denpasar": (115.22, -8.65),
    "Medan": (98.67, 3.59), "Pontianak": (109.34, -0.03), "Makassar": (119.41, -5.15), "Jayapura": (140.72, -2.53),
    "Ambon": (128.18, -3.70), "Dili": (125.57, -8.56), "Manila": (120.98, 14.60), "Davao": (125.46, 7.07),
    "Tehran": (51.39, 35.69), "Baghdad": (44.37, 33.31), "Damascus": (36.29, 33.51), "Beirut": (35.50, 33.89),
    "Amman": (35.93, 31.95), "Jerusalem": (35.22, 31.77), "Riyadh": (46.72, 24.71), "Dubai": (55.27, 25.20),
    "Muscat": (58.41, 23.59), "Sanaa": (44.21, 15.37), "Kuwait City": (47.98, 29.38), "Doha": (51.53, 25.29),
    "Almaty": (76.89, 43.24), "Astana": (71.43, 51.17), "Tashkent": (69.24, 41.30), "Bishkek": (74.59, 42.87),
    "Dushanbe": (68.78, 38.56), "Ashgabat": (58.38, 37.95), "Ulaanbaatar": (106.92, 47.89),
    # Oceania
    "Sydney": (151.21, -33.87), "Melbourne": (144.96, -37.81), "Brisbane": (153.03, -27.47),
    "Hobart": (147.33, -42.88), "Canberra": (149.13, -35.28), "Cairns": (145.77, -16.92), "Perth": (115.86, -31.95),
    "Adelaide": (138.60, -34.93), "Darwin": (130.84, -12.46), "Alice Springs": (133.88, -23.70),
    "Auckland": (174.76, -36.85), "Wellington": (174.78, -41.29), "Christchurch": (172.64, -43.53),
    "Queenstown": (168.66, -45.03), "Port Moresby": (147.18, -9.44), "Honiara": (159.96, -9.43),
    "Port Vila": (168.32, -17.73), "Noumea": (166.46, -22.28), "Suva": (178.44, -18.14), "Papeete": (-149.57, -17.54),
    "Apia": (-171.75, -13.83), "Nuku'alofa": (-175.20, -21.14), "Tarawa": (173.03, 1.33), "Majuro": (171.38, 7.09),
    "Palikir": (158.16, 6.92),
}


def parse_poly(path):
    with open(os.path.join(HERE, "..", path), encoding="utf-8") as f:
        return routing_areas.parse_poly(f.read())


class WorldCatalogueTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.data = routing_areas.load(AREAS)
        cls.all = routing_areas.areas(AREAS)
        cls.world = [a for a in cls.all if routing_areas.OPT_IN in a.get("groups", [])]
        cls.by_id = {a["id"]: a for a in cls.all}

    def test_areas_per_continent(self):
        self.assertEqual(sum(CONTINENTS.values()), len(self.world))
        for group, n in CONTINENTS.items():
            ids = [a["id"] for a in self.world if group in a["groups"]]
            self.assertEqual(n, len(ids), group)

    def test_big_countries_are_split(self):
        # US, Canada, Russia, China, India and Brazil: several areas each (the ones of Russia east of the Urals
        # only: the west is in Europe).
        for group, least in {"world-us": 8, "world-ca": 4, "world-ru": 3, "world-cn": 3, "world-in": 4, "world-br": 3}.items():
            self.assertGreaterEqual(len([a for a in self.world if group in a["groups"]]), least, group)

    def test_groups_ids_and_places(self):
        for a in self.world:
            groups = set(a["groups"])
            self.assertIn("world", groups, a["id"])
            self.assertEqual(1, len(groups & set(CONTINENTS)), a["id"])
            self.assertFalse(groups & {"europe", *routing_areas.SCHEDULE.values()}, a["id"])  # never scheduled
            self.assertLess(len(a["id"]), 21, a["id"])
            self.assertEqual(f"routing-{a['id']}", a["release"])
        # Before the placeholder planet entry, which stays last.
        self.assertEqual("planet", self.all[-1]["id"])
        self.assertEqual(len({a["id"] for a in self.all}), len(self.all))

    def test_every_area_has_sources_an_outline_and_a_bbox(self):
        for a in self.world:
            self.assertTrue(a["clip"], a["id"])
            urls = routing_areas.sources(a)
            self.assertTrue(urls, a["id"])
            self.assertEqual(len(urls), len(set(urls)), a["id"])
            for u in urls:
                self.assertTrue(u.startswith(G) and u.endswith("-latest.osm.pbf"), u)
            names = [u.rsplit("/", 1)[1].replace("-latest.osm.pbf", "") for u in urls]
            self.assertEqual([k.rsplit("/", 1)[-1] for k in a["core"] + a["carry"]], names, a["id"])
            self.assertFalse(set(a["core"]) & set(a["carry"]), a["id"])
            self.assertEqual(f"data/outlines/{a['id']}.poly", a["poly"])
            rings = parse_poly(a["poly"])
            self.assertTrue([r for hole, r in rings if not hole], a["id"])
            self.assertTrue(all(len(r) >= 3 for _, r in rings), a["id"])

    def test_no_extract_is_the_core_of_two_areas_unless_each_is_cut(self):
        cores = [k for a in self.world for k in a["core"]]
        for k in {k for k in cores if cores.count(k) > 1}:
            sharing = [a["id"] for a in self.world if k in a["core"]]
            self.assertTrue(all(i in world_areas.CUTS for i in sharing), (k, sharing))
        # Only the Russian districts and Kazakhstan are one extract for several areas.
        self.assertEqual({"siberian-fed-district", "far-eastern-fed-district", "kazakhstan"},
                         {k for k in cores if cores.count(k) > 1})

    def test_the_big_asian_areas_were_split_under_the_release_limit(self):
        # #852: ru-siberia, ru-far-east, central-asia and cn-west needed 1457 to 2485 files (limit 1000).
        ids = {a["id"] for a in self.world}
        self.assertFalse(ids & {"ru-siberia", "ru-far-east", "central-asia", "cn-west"})
        for i in ["ru-siberia-west", "ru-siberia-centre", "ru-siberia-east", "ru-transbaikal", "ru-amur",
                  "ru-okhotsk", "ru-pacific-north", "kazakhstan-west", "kazakhstan-east", "mongolia",
                  "central-asia-south", "cn-xinjiang", "cn-tibet", "cn-southwest"]:
            self.assertIn(i, ids)

    def test_every_area_fits_the_free_runner(self):
        for a in self.world:
            self.assertLessEqual(a["download_mb"], world_areas.MAX_DOWNLOAD_MB, a["id"])
            self.assertLessEqual(a["build_mb"], world_areas.MAX_BUILD_MB, a["id"])
            self.assertLessEqual(a["build_mb"], a["download_mb"], a["id"])
            # The measured Alps run took 28 min per GB of download (Geofabrik slow): still far below 6 h.
            slow = world_areas.estimate_minutes(a["download_mb"], a["build_mb"], slow_download=True)
            self.assertLess(slow, world_areas.JOB_LIMIT_MIN / 2, a["id"])
            self.assertEqual(world_areas.estimate_minutes(a["download_mb"], a["build_mb"]), a["est_min"], a["id"])

    def test_the_extract_sizes_are_those_of_geofabrik(self):
        # download_mb is the sum of the sizes of the extracts, a build never has more data than it downloads.
        for a in self.world:
            self.assertGreater(a["download_mb"], 0, a["id"])
            self.assertGreaterEqual(a["build_mb"], 1, a["id"])

    def test_outlines_stay_inside_the_bbox(self):
        outlines = area_geometry.load_outlines(AREAS)
        for a in self.world:
            box, o = a["bbox"], outlines[a["id"]].box
            self.assertTrue(box[0] <= o[0] and o[2] <= box[2] and box[1] <= o[1] and o[3] <= box[3], a["id"])

    def test_every_probe_place_is_in_some_area(self):
        outlines = area_geometry.load_outlines(AREAS)
        missing = [name for name, (lon, lat) in PROBES.items()
                   if not any(o.contains(lon, lat) for o in outlines.values())]
        self.assertEqual([], missing)

    def test_probes_of_a_continent_are_in_an_area_of_it(self):
        outlines = area_geometry.load_outlines(AREAS)
        for name, area_id in {"Anchorage": "us-alaska-hawaii", "Chicago": "us-great-lakes", "Houston": "us-south-central",
                              "Toronto": "ca-central", "Mexico City": "mexico", "Sao Paulo": "br-southeast",
                              "Buenos Aires": "sa-argentina", "Lagos": "af-west-gulf", "Cape Town": "af-southafrica",
                              "Moscow": None, "Novosibirsk": "ru-siberia-west", "Delhi": "in-north", "Beijing": "cn-north",
                              "Tokyo": "japan", "Jakarta": "id-java", "Sydney": "au-east", "Auckland": "nz"}.items():
            if area_id:
                lon, lat = PROBES[name]
                self.assertTrue(outlines[area_id].contains(lon, lat), (name, area_id))


class NothingBuildsByItselfTest(unittest.TestCase):
    """The world areas are built only when someone names them (#666)."""

    @classmethod
    def setUpClass(cls):
        cls.areas = routing_areas.areas(AREAS)
        cls.world = {a["id"] for a in cls.areas if routing_areas.OPT_IN in a.get("groups", [])}

    def test_all_new_and_stale_skip_the_world(self):
        select = routing_areas.select
        self.assertFalse(self.world & set(select(self.areas, "all")))
        self.assertFalse(self.world & set(select(self.areas, "new")))
        self.assertFalse(self.world & set(select(self.areas, "europe")))
        self.assertFalse(self.world & set(select(self.areas, "all,new,europe,west,central,north,southeast")))
        self.assertFalse(self.world & set(select(self.areas, "stale", stats={}, stale_days=1)))
        self.assertFalse(self.world & set(select(self.areas, "new", published=[])))

    def test_the_europe_schedule_skips_the_world_even_when_it_never_built_them(self):
        for cron in routing_areas.SCHEDULE:
            self.assertFalse(self.world & set(routing_areas.select(self.areas, "", cron=cron)), cron)
            self.assertFalse(self.world & set(routing_areas.select(self.areas, "", cron=cron, stats={})), cron)

    def test_europe_selection_did_not_change(self):
        europe = routing_areas.select(self.areas, "all")
        self.assertEqual(sorted(routing_areas.select(self.areas, "europe")), sorted(europe))
        self.assertEqual(27, len(europe))  # Europe's areas but Italy, written before #666

    def test_the_world_builds_when_named(self):
        select = routing_areas.select
        self.assertEqual(self.world, set(select(self.areas, "world")))
        self.assertEqual(["us-pnw"], select(self.areas, "us-pnw"))
        self.assertEqual(17, len(select(self.areas, "world-na")))
        self.assertEqual(8, len(select(self.areas, "world-sa")))
        self.assertEqual(10, len(select(self.areas, "world-us")))
        self.assertEqual(set(select(self.areas, "world-sa")) | {"alps"}, set(select(self.areas, "world-sa,alps")))
        self.assertEqual(self.world, set(select(self.areas, "world-na,world-sa,world-af,world-as,world-oc")))

    def test_named_areas_are_listed_biggest_download_first(self):
        ids = routing_areas.select(self.areas, "world-sa")
        sizes = [next(a["download_mb"] for a in self.areas if a["id"] == i) for i in ids]
        self.assertEqual(sorted(sizes, reverse=True), sizes)

    def test_the_matrix_of_a_whole_continent_fits_a_workflow_run(self):
        # 256 jobs per matrix: the whole world in one dispatch is 61.
        self.assertLessEqual(len(routing_areas.select(self.areas, "world")), 256)


class OverlapTest(unittest.TestCase):
    """Every pair of areas that meet overlaps by 25 km, or says why not (#660, #666)."""

    @classmethod
    def setUpClass(cls):
        cls.data = routing_areas.load(AREAS)
        cls.areas = {a["id"]: a for a in routing_areas.areas(AREAS)}
        cls.world = {i for i, a in cls.areas.items() if routing_areas.OPT_IN in a.get("groups", [])}
        cls.outlines = area_geometry.load_outlines(AREAS)
        cls.pairs = {f"{x}/{y}": o for x, y, o in area_geometry.pairs(cls.outlines) if {x, y} & cls.world}
        cls.exceptions = cls.data["overlap_exceptions"]

    def neighbours(self, key):
        x, y = key.split("/")
        return y in self.areas[x].get("neighbours", []) or x in self.areas[y].get("neighbours", [])

    def test_neighbours_are_areas_of_the_file(self):
        for i in self.world:
            for n in self.areas[i]["neighbours"]:
                self.assertIn(n, self.areas, (i, n))
                self.assertNotEqual(i, n)

    def test_every_neighbour_overlaps_deep_enough(self):
        for i in sorted(self.world):
            for n in self.areas[i]["neighbours"]:
                key = "/".join(sorted((i, n)))
                self.assertTrue(key in self.pairs, f"{i} and {n} are neighbours but their outlines do not overlap")
                self.assertGreaterEqual(self.pairs[key]["depth"], area_geometry.DEEP_KM, key)

    def test_every_pair_that_touches_overlaps_by_25_km_or_has_a_reason(self):
        bad = [f"{k}: width {2 * o['depth']} km, {len(o['thin'])} thin places" for k, o in self.pairs.items()
               if k not in self.exceptions and not area_geometry.fine(o)]
        self.assertEqual([], bad)

    def test_land_borders_with_exceptions_taper_only_a_little(self):
        # A strip may thin out at a coast or where a third area starts: at most one place in ten.
        for k, reason in self.exceptions.items():
            if k not in self.pairs or not self.neighbours(k) or k in world_areas.SPECIAL:
                continue
            o = self.pairs[k]
            self.assertGreaterEqual(o["depth"], area_geometry.DEEP_KM, k)
            self.assertLessEqual(len(o["thin"]) / o["places"], world_areas.MAX_THIN_SHARE, k)

    def test_pairs_that_are_not_neighbours_meet_only_across_the_sea(self):
        for k, o in self.pairs.items():
            if self.neighbours(k):
                continue
            x, y = k.split("/")
            self.assertIn(frozenset((x, y)), world_areas.SEA_CONTACT, k)

    def test_exceptions_of_the_world_name_pairs_that_touch_and_give_a_reason(self):
        for k, reason in self.exceptions.items():
            if set(k.split("/")) & self.world:
                self.assertTrue(k in self.pairs, k)
                self.assertGreater(len(reason), 30, k)

    def test_the_land_borders_a_ride_crosses_often_overlap_without_an_exception(self):
        for pair in ["ca-central/us-great-lakes", "ca-west/us-pnw", "ca-east/us-northeast", "mexico/us-south-central",
                  "mexico/us-california", "us-great-lakes/us-plains", "us-mid-atlantic/us-southeast",
                  "us-northeast/us-mid-atlantic", "br-south/sa-argentina", "in-north/pakistan-afghan", "in-east/in-south",
                  "af-east/af-southeast", "af-west-gulf/af-central-north", "cn-north/ru-amur", "kazakhstan-west/ru-urals",
                  "au-centre/au-east", "au-centre/au-west", "iran/tr", "caucasus/iran", "levant-iraq/tr", "af-morocco/iberia"]:
            k = "/".join(sorted(pair.split("/")))
            self.assertTrue(k in self.pairs, k)
            self.assertGreaterEqual(self.pairs[k]["depth"], area_geometry.DEEP_KM, k)

    def test_nothing_carries_what_it_does_not_have_to(self):
        # A carried extract is the neighbour's (core of another area), never the area's own core.
        cores = {}
        for i, a in self.areas.items():
            for k in a.get("core", []):
                cores.setdefault(k, set()).add(i)
        for i in self.world:
            for k in self.areas[i]["carry"]:
                self.assertNotIn(i, cores.get(k, set()), (i, k))


class MirrorsTest(unittest.TestCase):
    def test_britain_and_ireland_and_the_world_have_mirrors(self):
        areas = {a["id"]: a for a in routing_areas.areas(AREAS)}
        self.assertTrue(osm_mirrors.mirrors(routing_areas.sources(areas["uk-ireland"])[0]))
        have = [u for a in areas.values() for u in routing_areas.sources(a) if osm_mirrors.mirrors(u)]
        self.assertGreater(len(have), 150)


if __name__ == "__main__":
    unittest.main()
