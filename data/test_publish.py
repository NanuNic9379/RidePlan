"""Self-tests of publish_planet.py (#14): the split over Releases. Standard library only.

  python3 -m unittest discover -s data
"""
import contextlib
import io
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import publish_planet  # noqa: E402
import routing_areas  # noqa: E402
import routing_releases  # noqa: E402


def manifest(cells=3000, build="local-20261215"):
    packs = [{"id": "l0-1", "level": 0, "bbox": [0, 0, 4, 4], "file": f"l0-1-{build}.zip", "bytes": 10,
              "tileBytes": 20, "sha256": "ff"}]
    for i in range(cells):
        packs.append({"id": f"l1-{i}", "level": 1, "bbox": [0, 0, 1, 1], "file": f"l1-{i}-{build}.zip",
                      "bytes": 5, "tileBytes": 9, "sha256": "ff",
                      "fuel": {"file": f"fuel-l1-{i}-{build}.tsv", "bytes": 1, "sha256": "ff"}})
    return {"format": 1, "build": build, "osmDate": "x", "valhalla": "3.9.2", "packs": packs}


class PublishPlanTest(unittest.TestCase):
    def test_every_pack_in_one_release_within_the_limits(self):
        m = manifest()
        releases = publish_planet.plan(m)
        names = [n for _, packs in releases for p in packs for n, _ in publish_planet.pack_files(p)]
        self.assertEqual(len(names), len(set(names)))
        self.assertEqual(1 + 2 * 3000, len(names))
        for _, packs in releases:
            self.assertLessEqual(sum(len(publish_planet.pack_files(p)) for p in packs), publish_planet.PER_RELEASE)
        self.assertEqual(7, len(releases))  # 6001 files / 950
        self.assertEqual([p["id"] for p in m["packs"]], [p["id"] for _, packs in releases for p in packs])

    def test_a_shared_fuel_file_counts_once_per_release(self):
        m = manifest(cells=0)
        for i in range(10):
            m["packs"].append({"id": f"l1-{i}", "level": 1, "bbox": [0, 0, 1, 1], "file": f"l1-{i}-b.zip", "bytes": 5,
                               "tileBytes": 9, "sha256": "ff", "fuel": {"file": "fuel-l0-1-b.tsv", "bytes": 3, "sha256": "ee"}})
        releases = publish_planet.plan(m, per_release=6)
        # Per Release: the packs plus the shared fuel file once, never more than 6 files.
        for _, packs in releases:
            self.assertLessEqual(len(publish_planet.release_files(packs)), 6)
        self.assertEqual([6, 6, 2], [len(publish_planet.release_files(p)) for _, p in releases])
        # The file is uploaded to every Release holding one of its cells.
        self.assertTrue(all(("fuel-l0-1-b.tsv", 3) in publish_planet.release_files(p) for _, p in releases))

    def test_planet_size_needs_about_thirty_releases(self):
        # ~15,000 packs, ~14,500 of them cells with a fuel list.
        m = manifest(14500)
        m["packs"] += [dict(m["packs"][0], id=f"l0-{i}", file=f"l0-{i}-b.zip") for i in range(2, 500)]
        self.assertTrue(30 <= len(publish_planet.plan(m)) <= 34)

    def test_tags_follow_the_rules_of_the_app(self):
        for tag, _ in publish_planet.plan(manifest(cells=2000)):
            self.assertRegex(tag, r"^routing-[a-z0-9-]{1,40}$")
            self.assertTrue(tag.startswith("routing-planet-packs-20261215-"))
        self.assertEqual("a-b", publish_planet.build_slug("A_B!"))

    def test_area_release_is_a_versioned_build_the_index_reads(self):
        # Immutable releases (#653): a new tag per build, never the fixed routing-planet.
        tag = publish_planet.area_tag("local-20261215")
        self.assertEqual("routing-planet-20261215-1", tag)
        self.assertRegex(tag, routing_releases.build_pattern("planet"))
        # Pack Releases never look like an area build, so neither the index nor cleanup mistakes them.
        for pack_tag, _ in publish_planet.plan(manifest(cells=10)):
            self.assertIsNone(routing_releases.build_pattern("planet").match(pack_tag))
        with self.assertRaises(SystemExit):
            publish_planet.area_tag("local")

    def test_published_manifest_names_the_release_of_every_pack(self):
        m = manifest(cells=600)
        releases = publish_planet.plan(m)
        out = publish_planet.published_manifest(m, releases)
        self.assertNotIn("release", m["packs"][0])
        by_id = {p["id"]: p["release"] for p in out["packs"]}
        self.assertEqual(len(m["packs"]), len(by_id))
        self.assertEqual(releases[0][0], by_id["l0-1"])
        self.assertEqual(releases[-1][0], by_id["l1-599"])

    def test_too_big_file_stops_the_plan(self):
        m = manifest(cells=2)
        m["packs"][1]["bytes"] = 2 * 1024 ** 3
        with self.assertRaises(SystemExit):
            publish_planet.plan(m)

    def test_dry_run_prints_the_plan_and_writes_nothing(self):
        with tempfile.TemporaryDirectory() as work:
            out = os.path.join(work, "out")
            os.makedirs(out)
            m = manifest(cells=3)
            for p in m["packs"]:
                for name, size in publish_planet.pack_files(p):
                    with open(os.path.join(out, name), "wb") as f:
                        f.write(b"x" * size)
            with open(os.path.join(out, "cells.json"), "w", encoding="utf-8") as f:
                json.dump(m, f)
            buf = io.StringIO()
            with contextlib.redirect_stdout(buf):
                publish_planet.publish(work, dry_run=True)
            self.assertIn("1 pack Releases", buf.getvalue())
            self.assertEqual(["out"], os.listdir(work))

    def test_missing_file_stops_before_any_upload(self):
        with tempfile.TemporaryDirectory() as work:
            os.makedirs(os.path.join(work, "out"))
            with open(os.path.join(work, "out", "cells.json"), "w", encoding="utf-8") as f:
                json.dump(manifest(cells=1), f)
            with contextlib.redirect_stdout(io.StringIO()), self.assertRaises(SystemExit):
                publish_planet.publish(work, dry_run=True)

    def test_planet_is_an_area_of_the_index_without_a_build(self):
        areas = routing_areas.areas(os.path.join(os.path.dirname(os.path.abspath(__file__)), "routing-areas.json"))
        planet = next(a for a in areas if a["id"] == "planet")
        self.assertEqual(publish_planet.AREA_RELEASE, planet["release"])
        self.assertEqual([], routing_areas.sources(planet))


if __name__ == "__main__":
    unittest.main()
