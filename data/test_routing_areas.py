"""Self-tests of routing_areas.py (area file checks, build matrix, stale policy, index) and of the
release problems / stale logic of routing_data.py and routing_releases.py, with tiny fixtures.
Standard library only.

  python3 -I -m unittest discover -s data
"""
import contextlib
import datetime
import io
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import routing_areas  # noqa: E402
import routing_data  # noqa: E402
import routing_releases  # noqa: E402

NOW = datetime.datetime(2026, 12, 20, tzinfo=datetime.timezone.utc)


def area(area_id, **extra):
    a = {"id": area_id, "name": area_id.title(), "release": f"routing-{area_id}", "bbox": [0, 0, 2, 2],
         "source": f"https://example.org/{area_id}.pbf"}
    a.update(extra)
    return a


def write_areas(directory, areas_list):
    path = os.path.join(directory, "areas.json")
    with open(path, "w", encoding="utf-8") as f:
        json.dump({"areas": areas_list}, f)
    return path


def exits(fn, *args):
    with contextlib.redirect_stderr(io.StringIO()), contextlib.redirect_stdout(io.StringIO()):
        try:
            fn(*args)
        except SystemExit as e:
            return e.code
    return None


class AreasFileTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)

    def path(self, areas_list):
        return write_areas(self.tmp.name, areas_list)

    def test_a_valid_file_is_read_in_order(self):
        got = routing_areas.areas(self.path([area("b"), area("a")]))
        self.assertEqual(["b", "a"], [a["id"] for a in got])

    def test_bad_ids_tags_and_boxes_stop_the_run(self):
        for bad in (area("Up"), area("../x"), area("a" * 40), area("a", release="routing-A"),
                    area("a", release="evil"), area("a", bbox=[0, 0, 0, 2]), area("a", bbox=[0, 0, 2]),
                    area("a", bbox=[3, 0, 2, 2])):
            self.assertTrue(exits(routing_areas.areas, self.path([bad])), bad)

    def test_a_repeated_id_stops_the_run(self):
        self.assertTrue(exits(routing_areas.areas, self.path([area("a"), area("a")])))

    def test_sources_prefer_the_list_over_the_single_source(self):
        self.assertEqual(["u1", "u2"], routing_areas.sources(area("a", sources=["u1", "u2"])))
        self.assertEqual(["https://example.org/a.pbf"], routing_areas.sources(area("a")))
        self.assertEqual([], routing_areas.sources(area("a", source="")))

    def test_buildable_checks_and_dedups(self):
        path = self.path([area("it"), area("a"), area("b"), area("nosrc", source="")])
        self.assertEqual(["a", "b"], routing_areas.buildable(path, "a, b,a"))
        for wanted in ("", " , ", "it", "nosrc", "missing"):
            self.assertTrue(exits(routing_areas.buildable, path, wanted), wanted)

    def test_matrix_prints_json(self):
        path = self.path([area("a")])
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            routing_areas.matrix(path, "a")
        self.assertEqual(["a"], json.loads(out.getvalue()))

    def test_config_and_release(self):
        path = self.path([area("a", sources=["u1", "u2"], poly="a.poly", clip=True), area("b")])
        out_path = os.path.join(self.tmp.name, "cfg.json")
        routing_areas.config(path, "a", out_path)
        with open(out_path, encoding="utf-8") as f:
            cfg = json.load(f)
        self.assertEqual({"source": "u1", "sources": ["u1", "u2"], "bbox": [0, 0, 2, 2], "poly": "a.poly", "clip": True}, cfg)
        routing_areas.config(path, "b", out_path)
        with open(out_path, encoding="utf-8") as f:
            self.assertFalse(json.load(f)["clip"])
        self.assertTrue(exits(routing_areas.config, path, "nope", out_path))
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            routing_areas.release(path, "b")
        self.assertEqual("routing-b", out.getvalue().strip())


class StaleIdsTest(unittest.TestCase):
    """The freshness policy of #665 (the area selectors are tested in test_area_geometry.py)."""

    def stats(self, **days_and_downloads):
        return {i: {"published_at": (NOW - datetime.timedelta(days=d)).isoformat(), "downloads": n}
                for i, (d, n) in days_and_downloads.items()}

    def test_an_area_never_built_is_stale(self):
        picked, skipped = routing_areas.stale_ids(["a", "b"], {"a": {"published_at": None}}, 7, NOW)
        self.assertEqual(["a", "b"], picked)
        self.assertEqual([], skipped)

    def test_popular_areas_wait_n_days_and_the_others_twice_as_long(self):
        stats = self.stats(pop=(10, 100), mid=(10, 50), rare=(10, 1), olrare=(15, 1))  # the median is 50
        picked, skipped = routing_areas.stale_ids(["pop", "mid", "rare", "olrare"], stats, 7, NOW)
        self.assertEqual(["pop", "mid", "olrare"], picked)
        self.assertEqual([("rare", 10.0, 14, 1)], skipped)

    def test_exactly_the_allowed_age_is_still_fresh(self):
        picked, skipped = routing_areas.stale_ids(["a"], self.stats(a=(7, 5)), 7, NOW)
        self.assertEqual([], picked)
        self.assertEqual(1, len(skipped))

    def test_z_suffix_times_parse(self):
        self.assertEqual(NOW, routing_areas.parse_time("2026-12-20T00:00:00Z"))

    def test_summary_lists_picked_and_skipped(self):
        text = routing_areas.summary(["a"], [("b", 1.5, 7, 3)])
        self.assertIn("### Areas to build: 1", text)
        self.assertIn("| b | 1.5 | 7 | 3 |", text)
        self.assertIn("none", routing_areas.summary([], []))


class IndexTest(unittest.TestCase):
    SQUARE = "name\n1\n 0.0 0.0\n 2.0 0.0\n 2.0 2.0\n 0.0 2.0\n 0.0 0.0\nEND\nEND\n"

    def test_poly_parsing_drops_the_closing_point_and_flags_holes(self):
        text = self.SQUARE.replace("END\nEND\n", "END\n!2\n 0.5 0.5\n 1.0 0.5\n 1.0 1.0\n 0.5 0.5\nEND\nEND\n")
        rings = routing_areas.parse_poly(text)
        self.assertEqual([False, True], [hole for hole, _ in rings])
        self.assertEqual(4, len(rings[0][1]))
        self.assertEqual([0.0, 0.0, 2.0, 2.0], routing_areas.outline_bbox(rings))

    def test_poly_without_an_outer_ring_is_refused(self):
        with self.assertRaises(ValueError):
            routing_areas.parse_poly("name\nEND\n")

    @staticmethod
    def decode(text):
        """Reference decoder of the encoded polyline format (latitude first), PRECISION decimals."""
        vals, i = [], 0
        while i < len(text):
            shift = result = 0
            while True:
                b = ord(text[i]) - 63
                i += 1
                result |= (b & 0x1F) << shift
                shift += 5
                if b < 0x20:
                    break
            vals.append(~(result >> 1) if result & 1 else result >> 1)
        lat = lon = 0
        out = []
        for k in range(0, len(vals), 2):
            lat += vals[k]
            lon += vals[k + 1]
            out.append((lon / 1000, lat / 1000))
        return out

    def test_encode_round_trips_at_three_decimals(self):
        pts = [(-120.2, 38.5), (-120.95, 40.7), (126.453, -43.252), (0.0, 0.0)]
        self.assertEqual(pts, self.decode(routing_areas.encode(pts)))
        self.assertEqual("", routing_areas.encode([]))

    def test_only_published_areas_are_indexed_with_their_build_tag(self):
        areas_list = [area("a"), area("b"), area("c")]
        data = routing_areas.index_data(areas_list, {}, {"c": "routing-c-9-1", "a": None})
        self.assertEqual(routing_areas.FORMAT, data["format"])
        self.assertEqual([("a", "routing-a"), ("c", "routing-c-9-1")], [(e["id"], e["release"]) for e in data["areas"]])
        self.assertNotIn("outline", data["areas"][0])

    def test_an_outline_replaces_the_bbox_and_is_encoded(self):
        rings = routing_areas.parse_poly(self.SQUARE)
        entry = routing_areas.index_data([area("a", bbox=[-5, -5, 9, 9])], {"a": rings}, {"a"})["areas"][0]
        self.assertEqual([0.0, 0.0, 2.0, 2.0], entry["bbox"])
        self.assertEqual({"precision": 3, "rings": [routing_areas.encode(rings[0][1])]}, entry["outline"])

    def test_a_tag_that_could_leave_its_place_is_refused(self):
        self.assertTrue(exits(routing_areas.index_data, [area("a")], {}, {"a": "../evil"}))

    def test_index_file_is_written_and_empty_index_refused(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = write_areas(tmp, [area("a"), area("b")])
            with open(os.path.join(tmp, "a.poly"), "w", encoding="utf-8") as f:
                f.write(self.SQUARE)
            out_path = os.path.join(tmp, "areas-out.json")
            with contextlib.redirect_stdout(io.StringIO()):
                routing_areas.index(path, tmp, "a=routing-a-1-1\n,b", out_path)
            with open(out_path, encoding="utf-8") as f:
                data = json.load(f)
            self.assertEqual(["routing-a-1-1", "routing-b"], [e["release"] for e in data["areas"]])
            self.assertIn("outline", data["areas"][0])
            self.assertNotIn("outline", data["areas"][1])  # no .poly: bbox only
            self.assertTrue(exits(routing_areas.index, path, tmp, "", out_path))


class ReleaseProblemsTest(unittest.TestCase):
    def pack(self, name="l1-1-1.zip", size=1, fuel=None):
        p = {"file": name, "bytes": size}
        if fuel:
            p["fuel"] = {"file": fuel, "bytes": 1}
        return p

    def test_no_packs_no_problems(self):
        self.assertEqual([], routing_data.release_problems([]))

    def test_a_pack_at_the_file_limit_is_reported_by_name(self):
        problems = routing_data.release_problems([self.pack("l1-2-2.zip", routing_data.MAX_ASSET_BYTES),
                                                  self.pack("l1-3-3.zip", routing_data.MAX_ASSET_BYTES - 1)])
        self.assertEqual(1, len(problems))
        self.assertIn("l1-2-2.zip", problems[0])

    def test_the_asset_budget_counts_updates_and_side_files(self):
        limit = routing_data.MAX_RELEASE_ASSETS
        fits = (limit - 3) // 2  # 2 * files + 3 == limit or limit - 1
        self.assertEqual([], routing_data.release_problems([self.pack(f"l1-{i}-1.zip") for i in range(fits)]))
        self.assertEqual(1, len(routing_data.release_problems([self.pack(f"l1-{i}-1.zip") for i in range(fits + 1)])))

    def test_stale_names_keeps_manifest_files_and_ignores_unrelated_ones(self):
        packs = [self.pack("l1-1-1.zip", fuel="fuel-l0-5-1.tsv")]
        names = ["l1-1-1.zip\n", "l1-9-9.zip", "fuel-l0-5-1.tsv", "fuel-l0-6-6.tsv", "cells.json", "places.tsv.gz", ""]
        self.assertEqual(["l1-9-9.zip", "fuel-l0-6-6.tsv"], routing_data.stale_names(packs, names))


class StaleBuildsTest(unittest.TestCase):
    @staticmethod
    def rel(tag, published="2026-12-01T00:00:00Z", draft=False, cells=True):
        assets = [{"name": "cells.json", "state": "uploaded"}] if cells else []
        return {"tag": tag, "draft": draft, "published_at": None if draft else published, "assets": assets}

    def test_builds_are_newest_first_and_skip_incomplete_ones(self):
        releases = [self.rel("routing-a-1-1", "2026-10-01T00:00:00Z"), self.rel("routing-a-2-1", "2026-12-01T00:00:00Z"),
                    self.rel("routing-a-3-1", cells=False), self.rel("routing-a-4-1", draft=True),
                    self.rel("routing-a"), self.rel("routing-ab-5-1")]
        self.assertEqual(["routing-a-2-1", "routing-a-1-1"], routing_releases.builds(releases, "a"))

    def test_same_publication_time_orders_by_run_then_attempt(self):
        releases = [self.rel("routing-a-9-1"), self.rel("routing-a-10-1"), self.rel("routing-a-10-2")]
        self.assertEqual(["routing-a-10-2", "routing-a-10-1", "routing-a-9-1"], routing_releases.builds(releases, "a"))

    def test_nothing_is_stale_within_the_keep_count(self):
        releases = [self.rel("routing-a-1-1")]
        self.assertEqual(([], []), routing_releases.stale(releases, "a", keep=2))

    def test_the_current_draft_is_never_stale_but_other_drafts_are(self):
        releases = [self.rel("routing-a-1-1"), self.rel("routing-a-2-1", draft=True), self.rel("routing-a-3-1", draft=True),
                    self.rel("routing-b-1-1", draft=True)]
        self.assertEqual(([], ["routing-a-2-1"]), routing_releases.stale(releases, "a", current="routing-a-3-1"))

    def test_an_area_without_a_published_build_falls_back_to_the_fixed_release(self):
        areas_list = [{"id": "a", "release": "routing-a"}, {"id": "b", "release": "routing-b"}]
        releases = [self.rel("routing-a"), self.rel("routing-b", cells=False)]
        self.assertEqual({"a": "routing-a"}, routing_releases.latest(releases, areas_list))


if __name__ == "__main__":
    unittest.main()
