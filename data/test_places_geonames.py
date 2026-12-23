"""Self-tests of the GeoNames world place index (#90). Standard library only.

  python3 -m unittest discover -s data
"""
import gzip
import hashlib
import json
import os
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import places  # noqa: E402
import places_geonames  # noqa: E402


def city(geoname, name, lat, lon, code="PPL", population=1000, cls="P"):
    cols = [geoname, name, name, "", str(lat), str(lon), cls, code, "XX", "", "", "", "", "", str(population), "", "", "", ""]
    return "\t".join(cols)


def alt(geoname, lang, name, preferred="", short="", colloquial="", historic=""):
    return "\t".join(["1", geoname, lang, name, preferred, short, colloquial, historic, "", ""])


def zipped(path, name, lines):
    with zipfile.ZipFile(path, "w") as z:
        z.writestr(name, "\n".join(lines) + "\n")
    return path


class GeoNamesTest(unittest.TestCase):
    def files(self, tmp, cities, alternates):
        return (zipped(os.path.join(tmp, "cities500.zip"), "cities500.txt", cities),
                zipped(os.path.join(tmp, "alt.zip"), "alternateNamesV2.txt", alternates))

    def test_stockholm_is_found_by_its_italian_name(self):
        with tempfile.TemporaryDirectory() as tmp:
            c, a = self.files(tmp, [
                city("2673730", "Stockholm", 59.32938, 18.06871, "PPLC", 1515017),
                city("1", "Hill", 1.0, 2.0, cls="T", code="MT"),  # not a populated place
                city("2", "Tinyville", 3.0, 4.0, "PPL", 600),
                city("3", "Kiruna", 67.85, 20.2, "PPLA2", 18000),
            ], [
                alt("2673730", "it", "Stoccolma"), alt("2673730", "es", "Estocolmo"), alt("2673730", "de", "Stockholm"),
                alt("2673730", "ja", "ストックホルム"),  # not an app language
                alt("2673730", "fr", "Stockholm (hist)", historic="1"),
                alt("3", "it", "Chiruna", short="1"), alt("3", "it", "Kiruna città", preferred="1"),
                alt("999", "it", "Somewhere else"),
            ])
            rows = places_geonames.build(c, a)
        by_name = {r[4][0]: r for r in rows}
        self.assertEqual({"Stockholm", "Tinyville", "Kiruna"}, set(by_name))
        self.assertEqual(["Stockholm", "Stoccolma", "Estocolmo"], by_name["Stockholm"][4])
        self.assertEqual("city", by_name["Stockholm"][2])
        self.assertEqual("village", by_name["Tinyville"][2])
        self.assertEqual("town", by_name["Kiruna"][2])  # an administrative seat
        self.assertEqual(["Kiruna", "Kiruna città"], by_name["Kiruna"][4])  # preferred over short

    def test_kinds_follow_population_and_role(self):
        self.assertEqual("city", places_geonames.kind_of("PPL", 100_000))
        self.assertEqual("city", places_geonames.kind_of("PPLC", 5))
        self.assertEqual("town", places_geonames.kind_of("PPL", 15_000))
        self.assertEqual("town", places_geonames.kind_of("PPLA", 600))
        self.assertEqual("village", places_geonames.kind_of("PPL", 14_999))

    def test_the_file_is_the_area_format_and_the_manifest_names_it(self):
        with tempfile.TemporaryDirectory() as tmp:
            c, a = self.files(tmp, [city(str(i), f"Place {i}", i / 100, i / 100) for i in range(1, 5)], [])
            rows = places_geonames.build(c, a)
            target = os.path.join(tmp, "out", places_geonames.FILE)
            places.write(target, rows, "2026-12-23", max_bytes=places_geonames.MAX_BYTES)
            data = places_geonames.manifest(target, "2026-12-23")
            with open(target, "rb") as f:
                body = f.read()
            with open(os.path.join(tmp, "out", "world.json")) as f:
                self.assertEqual(data, json.load(f))
        self.assertEqual({"file": "places-world.tsv.gz", "bytes": len(body), "sha256": hashlib.sha256(body).hexdigest()},
                         {k: data[k] for k in ("file", "bytes", "sha256")})
        lines = gzip.decompress(body).decode().splitlines()
        self.assertEqual("#rideplan-places 1\t2026-12-23", lines[0])
        self.assertEqual(5, len(lines[1].split("\t")))

    def test_an_incomplete_download_is_never_written(self):
        with tempfile.TemporaryDirectory() as tmp:
            c, a = self.files(tmp, [city("1", "Only", 1, 1)], [])
            target = os.path.join(tmp, "w.tsv.gz")
            with self.assertRaises(SystemExit):
                places_geonames.main(c, a, target)
            self.assertFalse(os.path.exists(target))

    def test_the_cap_refuses_a_file_that_is_too_big(self):
        rows = [(i / 1000, i / 1000, "village", "", [f"Name {i} {os.urandom(6).hex()}"]) for i in range(3000)]
        with tempfile.TemporaryDirectory() as tmp:
            with self.assertRaises(SystemExit):
                places.write(os.path.join(tmp, "w.tsv.gz"), rows, "x", max_bytes=1000)

    def test_the_real_size_stays_under_the_cap(self):
        # 240,000 places (cities500 today: 238,000) with five different names each, the worst case:
        # random letters hardly compress. The real file is 3.5 MB.
        import random
        rnd = random.Random(1)
        rows = []
        for i in range(240_000):
            word = "".join(rnd.choice("abcdefghilmnoprstuvz") for _ in range(rnd.randint(5, 11))).title()
            rows.append((round(rnd.uniform(-60, 70), 5), round(rnd.uniform(-180, 180), 5), "village", "",
                         [word, word + "o", word + "en", word + "e", word + "a"]))
        with tempfile.TemporaryDirectory() as tmp:
            size = places.write(os.path.join(tmp, "w.tsv.gz"), rows, "x", max_bytes=places_geonames.MAX_BYTES)
        self.assertLess(size, places_geonames.MAX_BYTES)


if __name__ == "__main__":
    unittest.main()
