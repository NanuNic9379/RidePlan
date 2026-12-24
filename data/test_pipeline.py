"""Self-tests of the data scripts (#60, #61, #62). Standard library only.

  python3 -m unittest discover -s data
"""
import contextlib
import hashlib
import io
import json
import os
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import road_notes  # noqa: E402
import routing_areas  # noqa: E402
import routing_data  # noqa: E402

# Packs reported outside the Alps by the failed run 45444361349 of routing-areas.yml (#60):
# ferry lines to the Balearics, Spain, Algeria, Tunisia, Sardinia, Corsica and Sicily.
FAILED_RUN_OUTSIDE = [
    "l1-46264", "l1-46260", "l1-46261", "l1-46268", "l1-46267", "l1-46265", "l1-46266", "l1-46263",
    "l1-47703", "l1-45536", "l1-45539", "l1-45537", "l1-45179", "l1-45901", "l1-45905", "l1-45909",
    "l1-45900", "l1-45907", "l1-45899", "l1-45906", "l1-45903", "l1-46623", "l1-46625", "l1-46624",
    "l1-46620", "l1-46621", "l1-46627", "l1-46626", "l1-46622", "l1-46628", "l1-46985", "l1-46988",
    "l1-46986", "l1-46983", "l1-46989", "l1-46982", "l1-46984", "l1-45535", "l1-45534", "l1-46262",
    "l1-46269", "l1-45540", "l1-45545", "l1-45538", "l1-45898", "l1-45910", "l1-46987", "l1-46259",
    "l1-47344", "l1-47342", "l1-47346", "l1-47349", "l1-47348", "l1-47343", "l1-47345", "l1-45546",
    "l1-45543", "l1-45550", "l1-45547", "l1-47347", "l1-46981", "l1-45174", "l0-2835", "l0-2834",
    "l0-2837", "l0-2833", "l0-2927", "l0-2925", "l0-2836",
]

# A coarse hand-drawn outline of the Geofabrik Alps extract (lon, lat).
ALPS = [[(4.9, 43.1), (6.5, 42.9), (7.6, 43.7), (9.5, 44.1), (12.5, 44.2), (13.6, 45.5),
         (16.7, 45.9), (16.7, 48.4), (12.0, 48.4), (7.5, 48.0), (5.5, 47.5), (4.9, 46.0)]]


def key(name):
    level, tile_id = name[1:].split("-")
    return int(level), int(tile_id)


def alps_cells():
    """The 1-degree cells and 4-degree blocks inside the Alps outline, as Valhalla would build them."""
    cells = {(1, routing_data.tile_id_at(1, lon + 0.5, lat + 0.5)) for lon in range(6, 16) for lat in range(45, 48)}
    blocks = {(0, routing_data.tile_id_at(0, lon, lat)) for lon in (6, 10, 14) for lat in (45, 47)}
    return cells | blocks


class ChecksumTest(unittest.TestCase):
    def test_published_md5_accepts_the_download(self):
        with tempfile.TemporaryDirectory() as tmp:
            data = os.path.join(tmp, "all.osm.pbf")
            checksum = os.path.join(tmp, "all.osm.pbf.md5")
            with open(data, "wb") as f:
                f.write(b"valid OSM extract")
            expected = hashlib.md5(b"valid OSM extract").hexdigest()
            with open(checksum, "w", encoding="ascii") as f:
                f.write(f"{expected}  italy.osm.pbf\n")

            self.assertEqual(expected, routing_data.verify_md5(data, checksum))

    def test_corrupt_download_fails_checksum_verification(self):
        with tempfile.TemporaryDirectory() as tmp:
            data = os.path.join(tmp, "all.osm.pbf")
            checksum = os.path.join(tmp, "all.osm.pbf.md5")
            with open(data, "wb") as f:
                f.write(b"truncated OSM extract")
            with open(checksum, "w", encoding="ascii") as f:
                f.write(f"{hashlib.md5(b'complete OSM extract').hexdigest()}  italy.osm.pbf\n")

            with self.assertRaisesRegex(ValueError, "MD5 checksum mismatch"):
                routing_data.verify_md5(data, checksum)

    def test_invalid_checksum_file_fails_closed(self):
        with tempfile.TemporaryDirectory() as tmp:
            data = os.path.join(tmp, "all.osm.pbf")
            checksum = os.path.join(tmp, "all.osm.pbf.md5")
            with open(data, "wb") as f:
                f.write(b"OSM")
            with open(checksum, "w", encoding="ascii") as f:
                f.write("not-a-checksum\n")

            with self.assertRaisesRegex(ValueError, "invalid MD5 checksum file"):
                routing_data.verify_md5(data, checksum)


class AreaTest(unittest.TestCase):
    def test_failed_run_ferry_ends_are_dropped(self):
        sizes = {k: 5_000_000 for k in alps_cells()}
        sizes.update({key(n): 20_000 for n in FAILED_RUN_OUTSIDE})
        self.assertGreater(len(FAILED_RUN_OUTSIDE) * 2, len(sizes))  # the old check failed here
        kept, dropped = routing_data.split_area(sizes, [4.5, 42.5, 17.0, 48.5], ALPS)
        self.assertEqual(sorted(key(n) for n in FAILED_RUN_OUTSIDE), dropped)
        self.assertEqual(alps_cells(), kept)

    def test_bbox_when_there_is_no_outline(self):
        sizes = {k: 5_000_000 for k in alps_cells()}
        sizes[key("l1-45550")] = 20_000  # Tunisia
        kept, dropped = routing_data.split_area(sizes, [4.5, 42.5, 17.0, 48.5])
        self.assertEqual([key("l1-45550")], dropped)
        self.assertEqual(alps_cells(), kept)

    def test_wrong_numbering_still_fails(self):
        sizes = {k: 1_000 for k in alps_cells()}
        sizes.update({key(n): 5_000_000 for n in FAILED_RUN_OUTSIDE})
        with self.assertRaises(SystemExit):
            routing_data.split_area(sizes, [4.5, 42.5, 17.0, 48.5], ALPS)

    def test_edge_cell_meets_the_outline(self):
        # The square touches the outline only within the margin.
        self.assertTrue(routing_data.meets([16.75, 46.0, 17.75, 47.0], ALPS))
        self.assertFalse(routing_data.meets([17.0, 46.0, 18.0, 47.0], ALPS))


class CellsTest(unittest.TestCase):
    def test_manifest_lists_road_notes_and_drops_ferry_ends(self):
        with tempfile.TemporaryDirectory() as tmp:
            tiles = os.path.join(tmp, "tiles")
            inside = routing_data.tile_id_at(1, 10.5, 46.5)
            ferry = routing_data.tile_id_at(1, 10.5, 36.5)
            for rel, size in ((f"1/{inside // 1000:03d}/{inside % 1000:03d}.gph", 4000),
                              (f"1/{ferry // 1000:03d}/{ferry % 1000:03d}.gph", 100)):
                os.makedirs(os.path.dirname(os.path.join(tiles, rel)), exist_ok=True)
                with open(os.path.join(tiles, rel), "wb") as f:
                    f.write(b"x" * size)
            config = os.path.join(tmp, "area.json")
            with open(config, "w") as f:
                json.dump({"source": "", "bbox": [4.5, 42.5, 17.0, 48.5]}, f)
            poly = os.path.join(tmp, "area.poly")
            with open(poly, "w") as f:
                f.write("alps\n1\n" + "".join(f"  {x} {y}\n" for x, y in ALPS[0]) + "END\nEND\n")
            notes = os.path.join(tmp, "road-notes.json")
            with open(notes, "w") as f:
                f.write('{"format":1,"osmDate":"x","closures":[],"cameras":[]}')
            out = os.path.join(tmp, "out")
            routing_data.cells(config, tiles, out, "42", "2026-11-24", "3.9.2", None, outline=poly, notes=notes)
            with open(os.path.join(out, "cells.json")) as f:
                data = json.load(f)
            self.assertEqual([f"l1-{inside}"], [p["id"] for p in data["packs"]])
            with open(notes, "rb") as f:
                body = f.read()
            self.assertEqual({"file": "road-notes.json", "bytes": len(body),
                              "sha256": hashlib.sha256(body).hexdigest()}, data["roadNotes"])
            self.assertFalse(os.path.exists(os.path.join(out, f"l1-{ferry}-42.zip")))


class SplitPacksTest(unittest.TestCase):
    """Route first (#898): --split adds the packs of format 2 next to the unchanged cells.json."""

    @staticmethod
    def tile(tiles, level, tile_id, size):
        digits = f"{tile_id:09d}" if level == 2 else f"{tile_id:06d}"
        rel = f"{level}/" + "/".join(digits[i:i + 3] for i in range(0, len(digits), 3)) + ".gph"
        os.makedirs(os.path.dirname(os.path.join(tiles, rel)), exist_ok=True)
        with open(os.path.join(tiles, rel), "wb") as f:
            f.write(b"x" * size)

    def build(self, tmp, split):
        tiles = os.path.join(tmp, "tiles")
        cell = routing_data.tile_id_at(1, 10.5, 46.5)
        self.tile(tiles, 0, routing_data.tile_id_at(0, 10.5, 46.5), 3000)
        self.tile(tiles, 1, cell, 4000)
        self.tile(tiles, 2, routing_data.tile_id_at(2, 10.4, 46.6), 9000)
        self.tile(tiles, 2, routing_data.tile_id_at(2, 10.9, 46.1), 9000)
        config = os.path.join(tmp, "area.json")
        with open(config, "w") as f:
            json.dump({"source": "", "bbox": [4.5, 42.5, 17.0, 48.5]}, f)
        out = os.path.join(tmp, "out")
        routing_data.cells(config, tiles, out, "42", "2026-11-24", "3.9.2", None, split=split)
        return out, cell

    def test_without_split_nothing_changes(self):
        with tempfile.TemporaryDirectory() as tmp:
            out, cell = self.build(tmp, None)
            self.assertFalse(os.path.exists(os.path.join(out, "cells-v2.json")))
            self.assertFalse(os.path.exists(os.path.join(out, f"s1-{cell}-42.zip")))

    def test_old_manifest_keeps_the_combined_packs_and_the_new_one_splits_them(self):
        with tempfile.TemporaryDirectory() as tmp:
            out, cell = self.build(tmp, "yes")
            old = routing_data.load(os.path.join(out, "cells.json"))
            new = routing_data.load(os.path.join(out, "cells-v2.json"))
            self.assertEqual(1, old["format"])
            self.assertEqual(2, new["format"])
            self.assertEqual(["l0", f"l1-{cell}"], [p["id"][:2] if p["level"] == 0 else p["id"] for p in old["packs"]])
            self.assertEqual([0, 1, 2], sorted(p["level"] for p in new["packs"]))
            by_id = {p["id"]: p for p in new["packs"]}
            self.assertEqual(f"s1-{cell}-42.zip", by_id[f"l1-{cell}"]["file"])
            self.assertEqual(f"s2-{cell}-42.zip", by_id[f"l2-{cell}"]["file"])
            # The combined pack of the old manifest holds both: nothing is lost for old apps.
            with zipfile.ZipFile(os.path.join(out, f"l1-{cell}-42.zip")) as z:
                combined = sorted(z.namelist())
            with zipfile.ZipFile(os.path.join(out, f"s1-{cell}-42.zip")) as z:
                core = z.namelist()
            with zipfile.ZipFile(os.path.join(out, f"s2-{cell}-42.zip")) as z:
                details = z.namelist()
            self.assertEqual(combined, sorted(core + details))
            self.assertTrue(all(n.startswith("1/") for n in core))
            self.assertEqual(2, len(details))
            self.assertTrue(all(n.startswith("2/") for n in details))
            # Same checksum as the file: the app checks it before installing.
            self.assertEqual(routing_data.sha256(os.path.join(out, f"s2-{cell}-42.zip")), by_id[f"l2-{cell}"]["sha256"])
            # The block pack is the same file in both manifests.
            self.assertEqual([p for p in old["packs"] if p["level"] == 0], [p for p in new["packs"] if p["level"] == 0])


def camera(osm_id, lon, lat):
    return json.dumps({"type": "Feature", "id": osm_id, "properties": {"highway": "speed_camera"},
                       "geometry": {"type": "Point", "coordinates": [lon, lat]}})


class CameraDirectionTest(unittest.TestCase):
    def tagged(self, osm_id, **tags):
        line = json.dumps({"type": "Feature", "id": osm_id, "properties": {"highway": "speed_camera", **tags},
                           "geometry": {"type": "Point", "coordinates": [9.19, 45.46]}})
        return road_notes.notes([line])[1][0]

    def test_direction_is_kept_as_tagged_and_optional(self):
        self.assertEqual("90", self.tagged("n1", direction="90")["direction"])
        self.assertEqual("NE", self.tagged("n2", direction="NE")["direction"])
        self.assertEqual("both", self.tagged("n3", direction="both")["direction"])
        self.assertEqual("forward", self.tagged("n4", direction="forward")["direction"])
        self.assertNotIn("direction", self.tagged("n5", maxspeed="50"))

    # Way w1 runs north along x=9.19 through n11 (the camera) and n12; w2 runs east through n21.
    OPL = [
        "n10 x9.19 y45.45", "n11 x9.19 y45.46", "n12 x9.19 y45.47",
        "n20 x9.18 y45.46", "n21 x9.19 y45.46", "n22 x9.20 y45.46",
        "w1 Thighway=primary Nn10,n11,n12",
        "w2 Thighway=residential Nn20,n21,n22",
        "w3 Tbuilding=yes Nn10,n12",
    ]

    def test_way_bearings_from_the_parent_way(self):
        b = road_notes.way_bearings(self.OPL[:3] + ["w1 Thighway=primary Nn10,n11,n12"])
        self.assertAlmostEqual(0.0, b["n11"], places=3)
        self.assertAlmostEqual(0.0, b["n10"], places=3)
        e = road_notes.way_bearings([self.OPL[3], self.OPL[4], self.OPL[5], self.OPL[7]])
        self.assertAlmostEqual(90.0, e["n21"], places=1)

    def test_junction_with_disagreeing_ways_is_unknown(self):
        nodes = self.OPL[:6]
        crossing = nodes + ["w1 Thighway=primary Nn10,n11,n12", "w2 Thighway=residential Nn20,n11,n22"]
        self.assertNotIn("n11", road_notes.way_bearings(crossing))
        # a way that is not a highway (w3, a building) does not count
        self.assertAlmostEqual(0.0, road_notes.way_bearings(self.OPL)["n10"], places=3)

    def test_forward_and_backward_become_degrees(self):
        cams = [{"id": "n11", "direction": "forward"}, {"id": "n11", "direction": "backward"},
                {"id": "n11", "direction": "both"}, {"id": "n99", "direction": "forward"},
                {"id": "n11", "direction": "90"}, {"id": "n11"}]
        road_notes.resolve_relative_directions(cams, {"n11": 350.0})
        self.assertEqual(["350", "170", "both", "forward", "90"], [c["direction"] for c in cams[:5]])
        self.assertNotIn("direction", cams[5])


class CamerasTest(unittest.TestCase):
    def test_only_italian_cameras_and_every_closure(self):
        keep = road_notes.camera_country_check(road_notes.load_borders())
        lines = [
            camera("n1", 9.19, 45.46),   # Milan
            camera("n2", 8.54, 47.37),   # Zurich
            camera("n3", 7.26, 43.70),   # Nice
            camera("n4", 11.58, 48.14),  # Munich
            camera("n5", 12.45, 43.94),  # San Marino (a hole in Italy)
            camera("n6", 12.0, 41.0),    # open sea
            json.dumps({"type": "Feature", "id": "w1",
                        "properties": {"highway": "secondary", "motor_vehicle:conditional": "no @ (Nov-May)"},
                        "geometry": {"type": "LineString", "coordinates": [[7.75, 46.23], [7.76, 46.24]]}}),  # CH
        ]
        closures, cameras = road_notes.notes(lines, keep)
        self.assertEqual(["n1"], [c["id"] for c in cameras])
        self.assertEqual(["w1"], [c["id"] for c in closures])

    def test_ztl_lines_and_areas(self):
        def feat(i, props, geometry):
            return json.dumps({"type": "Feature", "id": i, "properties": props, "geometry": geometry})
        line = {"type": "LineString", "coordinates": [[11.25, 43.77], [11.26, 43.78]]}
        ring = {"type": "Polygon", "coordinates": [[[11.2, 43.7], [11.3, 43.7], [11.3, 43.8], [11.2, 43.7]]]}
        lines = [
            feat("w1", {"highway": "residential", "name": "ZTL Centro", "access": "no",
                        "motorcycle:conditional": "yes @ (Mo-Fr 20:00-07:00)", "wheelchair": "yes"}, line),
            feat("w2", {"highway": "service", "description": "Zona a Traffico Limitato", "access:conditional": "no @ (Mo-Fr 07:30-19:30)"}, line),
            feat("w3", {"highway": "residential", "name": "Via Roma", "motor_vehicle:conditional": "no @ (Nov-May)"}, line),
            feat("w4", {"highway": "footway", "name": "ZTL"}, line),
            feat("w5", {"highway": "residential", "name": "Via Ztlx"}, line),
            feat("r1", {"name": "ZTL Centro Storico", "boundary": "low_emission_zone"}, ring),
            feat("r2", {"building": "yes", "name": "Palazzo"}, ring),
        ]
        closures, cameras, ztl = road_notes.notes_all(lines)
        self.assertEqual(["r1", "w1", "w2"], [z["id"] for z in ztl])
        self.assertEqual(["w3"], [c["id"] for c in closures])
        first = next(z for z in ztl if z["id"] == "w1")
        self.assertEqual("no", first["tags"]["access"])
        self.assertNotIn("wheelchair", first["tags"])
        self.assertIn("ring", next(z for z in ztl if z["id"] == "r1"))
        self.assertEqual(2, len(road_notes.notes(lines)))

    def test_ztl_boundary_relations_and_traffic_zone(self):
        def feat(i, props, geometry):
            return json.dumps({"type": "Feature", "id": i, "properties": props, "geometry": geometry})
        line = {"type": "LineString", "coordinates": [[11.25, 43.77], [11.26, 43.78]]}
        a = [[11.2, 43.7], [11.3, 43.7], [11.3, 43.8], [11.2, 43.7]]
        b = [[11.4, 43.7], [11.5, 43.7], [11.5, 43.8], [11.4, 43.7]]
        lines = [
            # The documented zone tag, without "ZTL" in the name: a boundary relation of two parts.
            feat("r7", {"type": "boundary", "boundary": "limited_traffic_zone", "name": "Centro storico",
                        "vehicle": "private", "vehicle:conditional": "yes @ (20:00-08:00)"},
                 {"type": "MultiPolygon", "coordinates": [[a], [b]]}),
            feat("w8", {"boundary": "limited_traffic_zone", "name": "Borgo"}, {"type": "Polygon", "coordinates": [a]}),
            # Italian roads marked with zone:traffic=IT:ZTL.
            feat("w9", {"highway": "residential", "zone:traffic": "IT:ZTL", "motor_vehicle": "destination"}, line),
            feat("w10", {"highway": "residential", "zone:traffic": "IT:urban"}, line),
            # The boundary tag on an open way (a member drawn on its own) is no ring and no road.
            feat("w11", {"boundary": "limited_traffic_zone"}, line),
            feat("w12", {"office": "government", "name": "Ufficio permessi ZTL"}, {"type": "Polygon", "coordinates": [a]}),
        ]
        _, _, ztl = road_notes.notes_all(lines)
        self.assertEqual(["r7#1", "r7#2", "w8", "w9"], [z["id"] for z in ztl])
        first = ztl[0]
        self.assertEqual({"vehicle": "private", "vehicle:conditional": "yes @ (20:00-08:00)"}, first["tags"])
        self.assertEqual("Centro storico", first["names"]["name"])
        self.assertEqual(a, first["ring"])
        self.assertEqual(b, ztl[1]["ring"])
        self.assertEqual("residential", ztl[3]["highway"])

    def test_border_margin(self):
        borders = {"IT": [[(10.0, 45.0), (11.0, 45.0), (11.0, 46.0), (10.0, 46.0)]],
                   "CH": [[(11.0, 45.0), (12.0, 45.0), (12.0, 46.0), (11.0, 46.0)]]}
        keep = road_notes.camera_country_check(borders)
        km = 1 / (111.32 * 0.7)  # about 1 km of longitude at 45.5 N, in degrees
        self.assertTrue(keep(10.5, 45.5))
        self.assertTrue(keep(10.0 - 0.5 * km, 45.5))   # just off the coarse outline, no other country
        self.assertFalse(keep(10.0 - 3 * km, 45.5))    # too far
        self.assertFalse(keep(11.0 + 0.5 * km, 45.5))  # close, but inside the neighbour

    def test_decode(self):
        # The example of Google's polyline documentation.
        points = road_notes.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@", 5)
        self.assertEqual([(-120.2, 38.5), (-120.95, 40.7), (-126.453, 43.252)],
                         [(round(x, 3), round(y, 3)) for x, y in points])


def zone(i, props, geometry):
    return json.dumps({"type": "Feature", "id": i, "properties": props, "geometry": geometry})


def square(lon, lat, size=0.01):
    return {"type": "Polygon", "coordinates": [[[lon, lat], [lon + size, lat], [lon + size, lat + size],
                                                 [lon, lat + size], [lon, lat]]]}


class ZtlRulesTest(unittest.TestCase):
    """Hand-checked motorcycle rules (#287) merged into the ztl items, and low-emission zones."""

    def test_rule_is_merged_by_name_and_place(self):
        rules = road_notes.load_rules()
        lines = [
            zone("w1", {"boundary": "limited_traffic_zone", "name": "ZTL Tridente"}, square(12.47, 41.90)),
            # Same name in another city: the bbox keeps the Rome rule off it.
            zone("w2", {"boundary": "limited_traffic_zone", "name": "ZTL Tridente"}, square(9.19, 45.46)),
            zone("w3", {"boundary": "limited_traffic_zone", "name": "ZTL Centro"}, square(11.25, 43.77)),
        ]
        ztl = road_notes.apply_rules(road_notes.notes_all(lines)[2], rules)
        first, other, florence = ztl
        self.assertEqual(("not_allowed", "not_allowed", "Roma"),
                         (first["motorcycleRule"], first["mopedRule"], first["ruleCity"]))
        self.assertTrue(first["ruleSource"].startswith("https://"))
        self.assertRegex(first["ruleChecked"], r"^\d{4}-\d{2}-\d{2}$")
        self.assertTrue(first["ruleNote"])
        self.assertNotIn("motorcycleRule", other)
        # A rule with only a bbox covers every zone of the city.
        self.assertEqual("allowed", florence["motorcycleRule"])
        self.assertEqual("Firenze", florence["ruleCity"])

    def test_rule_by_relation_id_and_ring_suffix(self):
        rules = [{"city": "X", "match": {"relations": ["r5"]}, "motorcycle": "partial", "moped": "allowed",
                  "note": "n", "source": "https://example.org", "checked": "2026-01-01", "_re": None}]
        multi = {"type": "MultiPolygon", "coordinates": [square(1, 1)["coordinates"], square(2, 2)["coordinates"]]}
        ztl = road_notes.apply_rules(road_notes.notes_all(
            [zone("r5", {"boundary": "limited_traffic_zone", "name": "A"}, multi)])[2], rules)
        self.assertEqual(["r5#1", "r5#2"], [z["id"] for z in ztl])
        self.assertTrue(all(z["motorcycleRule"] == "partial" and z["mopedRule"] == "allowed" for z in ztl))

    def test_city_without_rule_has_no_rule_keys(self):
        rules = road_notes.load_rules()
        lines = [zone("w1", {"boundary": "limited_traffic_zone", "name": "ZTL Centro"}, square(7.0, 44.0))]
        item = road_notes.apply_rules(road_notes.notes_all(lines)[2], rules)[0]
        for key in ("motorcycleRule", "mopedRule", "ruleCity", "ruleNote", "ruleSource", "ruleChecked"):
            self.assertNotIn(key, item)

    def test_low_emission_zones(self):
        a, b = square(9.1, 45.4)["coordinates"][0], square(9.3, 45.4)["coordinates"][0]
        lines = [
            zone("r1", {"boundary": "low_emission_zone", "name": "Area B", "name:it": "Area B Milano",
                        "vehicle:conditional": "no @ (Mo-Fr 07:30-19:30)", "wheelchair": "yes"}, square(9.1, 45.4)),
            zone("r2", {"boundary": "low_emission_zone", "name": "Two parts", "motor_vehicle": "destination"},
                 {"type": "MultiPolygon", "coordinates": [[a], [b]]}),
            # Not an area: no ring, nothing to draw.
            zone("w3", {"boundary": "low_emission_zone", "name": "Line"},
                 {"type": "LineString", "coordinates": [[9.1, 45.4], [9.2, 45.5]]}),
        ]
        closures, cameras, ztl, lez = road_notes.notes_full(lines)
        self.assertEqual([], ztl)
        self.assertEqual(["r1", "r2#1", "r2#2"], [z["id"] for z in lez])
        self.assertEqual({"vehicle:conditional": "no @ (Mo-Fr 07:30-19:30)"}, lez[0]["tags"])
        self.assertEqual({"name": "Area B", "name:it": "Area B Milano"}, lez[0]["names"])
        self.assertEqual(a, lez[1]["ring"])
        self.assertEqual({"motor_vehicle": "destination"}, lez[1]["tags"])
        # notes_all keeps its three lists.
        self.assertEqual(3, len(road_notes.notes_all(lines)))

    def test_rules_file_schema(self):
        import datetime
        import re
        with open(road_notes.RULES, encoding="utf-8") as f:
            rules = json.load(f)
        self.assertIsInstance(rules, list)
        self.assertTrue(rules)
        for rule in rules:
            self.assertEqual({"city", "match", "motorcycle", "moped", "note", "source", "checked"}, set(rule), rule)
            self.assertTrue(rule["city"].strip())
            self.assertIn(rule["motorcycle"], road_notes.RULE_VALUES)
            self.assertIn(rule["moped"], road_notes.RULE_VALUES)
            self.assertTrue(rule["note"].strip())
            self.assertTrue(rule["source"].startswith("https://"), rule["source"])
            datetime.date.fromisoformat(rule["checked"])
            self.assertRegex(rule["checked"], r"^\d{4}-\d{2}-\d{2}$")
            match = rule["match"]
            self.assertTrue(match, rule["city"])
            self.assertLessEqual(set(match), {"relations", "namePattern", "bbox"})
            for rel in match.get("relations", []):
                self.assertRegex(rel, r"^r\d+$")
            if "namePattern" in match:
                re.compile(match["namePattern"])
            if "bbox" in match:
                lon0, lat0, lon1, lat1 = match["bbox"]
                self.assertTrue(-180 <= lon0 < lon1 <= 180 and -90 <= lat0 < lat1 <= 90, rule["city"])
            # No bare name pattern: it could hit the same name in another country.
            if "namePattern" in match:
                self.assertIn("bbox", match, rule["city"])


class AreasFileTest(unittest.TestCase):
    """data/routing-areas.json (#270): merged extracts and outlines kept in the repository."""
    HERE = os.path.dirname(os.path.abspath(__file__))
    AREAS = os.path.join(HERE, "routing-areas.json")

    def config(self, area_id):
        with tempfile.TemporaryDirectory() as d:
            out = os.path.join(d, "area.json")
            routing_areas.config(self.AREAS, area_id, out)
            with open(out, encoding="utf-8") as f:
                return json.load(f)

    def test_balkans_merge_apulia_and_albania_in_one_build(self):
        # Areas join only where their outlines overlap: the Bari - Durres ferry needs both shores.
        cfg = self.config("balkans")
        self.assertEqual(cfg["source"], cfg["sources"][0])
        names = [u.rsplit("/", 1)[1] for u in cfg["sources"]]
        self.assertIn("sud-latest.osm.pbf", names)
        self.assertIn("albania-latest.osm.pbf", names)
        self.assertIn("greece-latest.osm.pbf", names)

    def test_single_source_areas_are_unchanged(self):
        # Alps is still one extract, not cut; Turkey now carries the Greek and Bulgarian border (#660).
        cfg = self.config("alps")
        self.assertEqual([cfg["source"]], cfg["sources"])
        self.assertFalse(cfg["clip"])
        cfg = self.config("tr")
        self.assertEqual("turkey-latest.osm.pbf", cfg["source"].rsplit("/", 1)[1])
        self.assertTrue(cfg["clip"])
        self.assertEqual(["alps", "balkans", "tr"],
                         routing_areas.buildable(self.AREAS, "alps,balkans,tr"))

    def test_routing_data_prints_every_source(self):
        with tempfile.TemporaryDirectory() as d:
            path = os.path.join(d, "area.json")
            with open(path, "w", encoding="utf-8") as f:
                json.dump({"sources": ["a", "b"], "bbox": [0, 0, 1, 1]}, f)
            out = io.StringIO()
            with contextlib.redirect_stdout(out):
                routing_data.source(path)
            self.assertEqual("a\nb\n", out.getvalue())

    def test_local_outlines_exist_and_hold_both_shores(self):
        for a in routing_areas.areas(self.AREAS):
            poly = a.get("poly", "")
            if not poly or poly.startswith("http"):
                continue
            with open(os.path.join(self.HERE, "..", poly), encoding="utf-8") as f:
                rings = routing_areas.parse_poly(f.read())
            box = routing_areas.outline_bbox(rings)
            # The outline stays inside the sanity bbox of the area.
            self.assertTrue(a["bbox"][0] <= box[0] and box[2] <= a["bbox"][2], a["id"])
            self.assertTrue(a["bbox"][1] <= box[1] and box[3] <= a["bbox"][3], a["id"])

        with open(os.path.join(self.HERE, "outlines", "balkans.poly"), encoding="utf-8") as f:
            rings = routing_areas.parse_poly(f.read())

        def inside(lon, lat):
            hit = False
            for _, ring in rings:
                j = len(ring) - 1
                for i in range(len(ring)):
                    (xi, yi), (xj, yj) = ring[i], ring[j]
                    if (yi > lat) != (yj > lat) and lon < xi + (lat - yi) / (yj - yi) * (xj - xi):
                        hit = not hit
                    j = i
            return hit

        self.assertTrue(inside(16.87, 41.12))   # Bari
        self.assertTrue(inside(19.45, 41.32))   # Durres
        self.assertTrue(inside(19.82, 41.33))   # Tirana
        self.assertTrue(inside(23.73, 37.98))   # Athens
        self.assertFalse(inside(12.50, 41.90))  # Rome: the Italy area


if __name__ == "__main__":
    unittest.main()
