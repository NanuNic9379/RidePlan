"""Self-tests of the place index (#90). Standard library only.

  python3 -m unittest discover -s data
"""
import gzip
import hashlib
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import places  # noqa: E402
import routing_data  # noqa: E402


def point(lon, lat, **tags):
    return json.dumps({"type": "Feature", "properties": tags, "geometry": {"type": "Point", "coordinates": [lon, lat]}})


def area(lon, lat, **tags):
    ring = [[lon, lat], [lon + 0.01, lat], [lon + 0.01, lat + 0.01], [lon, lat + 0.01], [lon, lat]]
    return json.dumps({"type": "Feature", "properties": tags, "geometry": {"type": "Polygon", "coordinates": [ring]}})


def source(tmp, lines):
    path = os.path.join(tmp, "places.geojsonseq")
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    return path


class PlacesTest(unittest.TestCase):
    def test_kinds_names_and_elevation(self):
        with tempfile.TemporaryDirectory() as tmp:
            rows = places.places(source(tmp, [
                point(10.4867, 46.3792, mountain_pass="yes", name="Passo di Gavia", ele="2621"),
                point(10.4530, 46.5285, natural="saddle", name="Passo dello Stelvio", **{"name:de": "Stilfser Joch", "ele": "2757 m"}),
                point(10.3704, 46.4669, place="town", name="Bormio", ele="1225"),
                point(10.0, 46.0, natural="peak", name="Pizzo\tBernina|x", ele="4048.6"),
                point(10.1, 46.1, tourism="viewpoint", name="Belvedere"),
                point(10.2, 46.2, natural="peak", ele="3000"),  # no name: not kept
                point(10.3, 46.3, amenity="restaurant", name="Da Mario"),  # not a kind the index keeps
            ]))
        by_name = {r[4][0]: r for r in rows}
        self.assertEqual({"Passo di Gavia", "Passo dello Stelvio", "Bormio", "Pizzo Bernina x", "Belvedere"}, set(by_name))
        self.assertEqual((46.3792, 10.4867, "pass", "2621"), by_name["Passo di Gavia"][:4])
        self.assertEqual(["Passo dello Stelvio", "Stilfser Joch"], by_name["Passo dello Stelvio"][4])
        self.assertEqual("2757", by_name["Passo dello Stelvio"][3])
        self.assertEqual(("town", ""), by_name["Bormio"][2:4])  # elevation only for peaks and passes
        self.assertEqual("4048", by_name["Pizzo Bernina x"][3])
        self.assertEqual("viewpoint", by_name["Belvedere"][2])

    def test_point_and_area_of_the_same_village_are_kept_once(self):
        with tempfile.TemporaryDirectory() as tmp:
            rows = places.places(source(tmp, [
                point(10.0, 46.0, place="village", name="Livigno"),
                area(10.0, 46.0, place="village", name="Livigno"),
                point(10.5, 46.5, place="village", name="Livigno"),  # far away: another village
                area(10.2, 46.2, water="lake", natural="water", name="Lago Bianco"),
            ]))
        self.assertEqual(3, len(rows))
        lake = [r for r in rows if r[2] == "lake"][0]
        self.assertAlmostEqual(46.205, lake[0], places=3)

    def test_file_is_gzipped_tsv_and_stable(self):
        rows = [(46.3792, 10.4867, "pass", "2621", ["Passo di Gavia"]),
                (46.4669, 10.3704, "town", "", ["Bormio", "Worms"])]
        with tempfile.TemporaryDirectory() as tmp:
            a, b = os.path.join(tmp, "a.tsv.gz"), os.path.join(tmp, "b.tsv.gz")
            places.write(a, rows, "2026-12-01T00:00:00Z")
            places.write(b, list(reversed(rows)), "2026-12-01T00:00:00Z")
            with open(a, "rb") as f:
                body_a = f.read()
            with open(b, "rb") as f:
                self.assertEqual(body_a, f.read())
            lines = gzip.decompress(body_a).decode("utf-8").splitlines()
        self.assertEqual("#rideplan-places 1\t2026-12-01T00:00:00Z", lines[0])
        self.assertEqual(["46.3792\t10.4867\tpass\t2621\tPasso di Gavia", "46.4669\t10.3704\ttown\t\tBormio|Worms"], lines[1:])

    def test_manifest_lists_the_place_index(self):
        with tempfile.TemporaryDirectory() as tmp:
            tiles = os.path.join(tmp, "tiles")
            cell = routing_data.tile_id_at(1, 10.5, 46.5)
            rel = f"1/{cell // 1000:03d}/{cell % 1000:03d}.gph"
            os.makedirs(os.path.dirname(os.path.join(tiles, rel)))
            with open(os.path.join(tiles, rel), "wb") as f:
                f.write(b"x" * 100)
            config = os.path.join(tmp, "area.json")
            with open(config, "w") as f:
                json.dump({"source": "", "bbox": [10.0, 46.0, 11.0, 47.0]}, f)
            index = os.path.join(tmp, "places.tsv.gz")
            places.write(index, [(46.3792, 10.4867, "pass", "2621", ["Passo di Gavia"])], "x")
            out = os.path.join(tmp, "out")
            routing_data.cells(config, tiles, out, "42", "x", "3.9.2", places=index)
            with open(os.path.join(out, "cells.json")) as f:
                data = json.load(f)
            with open(index, "rb") as f:
                body = f.read()
            self.assertEqual({"file": "places.tsv.gz", "bytes": len(body), "sha256": hashlib.sha256(body).hexdigest()},
                             data["places"])
            # Without --places the manifest is as before: older builds keep working.
            routing_data.cells(config, tiles, out, "43", "x", "3.9.2")
            with open(os.path.join(out, "cells.json")) as f:
                self.assertNotIn("places", json.load(f))


if __name__ == "__main__":
    unittest.main()
