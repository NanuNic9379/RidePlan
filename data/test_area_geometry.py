"""Tests of the European areas (#660, #661, #662, #659): the outlines overlap enough, cover Europe,
agree with the areas file; the selectors of the workflow; the build report. Standard library only."""
import io
import json
import contextlib
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import area_geometry  # noqa: E402
import build_report  # noqa: E402
import routing_areas  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
AREAS = os.path.join(HERE, "routing-areas.json")
BATCHES = set(routing_areas.SCHEDULE.values())


def square(lon0, lat0, lon1, lat1):
    return area_geometry.Outline([(False, [(lon0, lat0), (lon1, lat0), (lon1, lat1), (lon0, lat1)])])


class OverlapTest(unittest.TestCase):
    def test_a_wide_strip_is_deep_and_has_no_thin_place(self):
        # Two areas sharing a band 0.6 degrees wide at 46 N: about 46 km.
        o = area_geometry.overlap(square(5, 45, 10.3, 47), square(9.7, 45, 15, 47))
        self.assertGreater(o["depth"], area_geometry.DEEP_KM)
        self.assertEqual([], o["thin"])
        self.assertTrue(area_geometry.fine(o))

    def test_a_sliver_is_too_thin(self):
        # 0.1 degrees: about 8 km, less than the 25 km a junction 10 km inside both needs.
        o = area_geometry.overlap(square(5, 45, 10.05, 47), square(9.95, 45, 15, 47))
        self.assertLess(o["depth"], area_geometry.DEEP_KM)
        self.assertFalse(area_geometry.fine(o))

    def test_a_strip_only_at_one_end_leaves_the_rest_of_the_border_thin(self):
        # The two areas share a sliver along 6 degrees of latitude, wide only at the south end.
        a = area_geometry.Outline([(False, [(5, 40), (10.05, 40), (10.05, 46), (5, 46)])])
        b = area_geometry.Outline([(False, [(9.4, 40), (15, 40), (15, 46), (9.95, 46), (9.95, 41), (9.4, 41)])])
        o = area_geometry.overlap(a, b)
        self.assertGreater(o["depth"], area_geometry.DEEP_KM)
        self.assertGreater(len(o["thin"]), area_geometry.MAX_THIN)

    def test_areas_apart_do_not_touch(self):
        self.assertIsNone(area_geometry.overlap(square(0, 0, 1, 1), square(2, 0, 3, 1)))


class EuropeOutlinesTest(unittest.TestCase):
    """The outlines in data/outlines (written by data/europe_areas.py)."""

    @classmethod
    def setUpClass(cls):
        cls.data = routing_areas.load(AREAS)
        cls.areas = {a["id"]: a for a in routing_areas.areas(AREAS)}
        cls.outlines = area_geometry.load_outlines(AREAS)
        cls.pairs = area_geometry.pairs(cls.outlines)

    def test_every_pair_of_areas_that_touch_overlaps_by_25_km(self):
        allowed = self.data.get("overlap_exceptions", {})
        bad = [f"{x}/{y}: width {2 * o['depth']} km, {len(o['thin'])} thin places, e.g. {o['thin'][:3]}"
               for x, y, o in self.pairs if f"{x}/{y}" not in allowed and not area_geometry.fine(o)]
        self.assertEqual([], bad)

    def test_exceptions_name_pairs_that_touch_and_give_a_reason(self):
        touching = {f"{x}/{y}" for x, y, _ in self.pairs}
        for pair, reason in self.data.get("overlap_exceptions", {}).items():
            self.assertIn(pair, touching)
            self.assertGreater(len(reason), 20, pair)

    def test_land_borders_of_neighbours_overlap(self):
        # A few borders a ride crosses often: each pair must be wide and deep (no exception).
        allowed = self.data.get("overlap_exceptions", {})
        found = {f"{x}/{y}": o for x, y, o in self.pairs}
        for pair in ["france-south/iberia", "france-north/germany-south", "benelux/germany-nw", "germany-east/poland",
                     "austria-hungary/germany-south", "czechia-slovakia/germany-east", "baltics/poland",
                     "nordics/norway", "romania/ukraine-belarus", "balkans/romania", "balkans/tr",
                     "caucasus/russia-south", "austria-hungary/balkans", "it/switzerland", "france-south/it"]:
            self.assertIn(pair, found)
            self.assertGreaterEqual(found[pair]["depth"], area_geometry.DEEP_KM, pair)
            if pair not in allowed:
                self.assertTrue(area_geometry.fine(found[pair]), pair)

    def test_every_probe_place_is_in_some_area(self):
        self.assertEqual([], area_geometry.uncovered(AREAS))

    def test_ferry_shores_are_in_one_area(self):
        # Areas never join across the sea (CrossArea): both ends of a ferry are in one outline.
        for area_id, ends in {"balkans": [(16.87, 41.12), (19.45, 41.32)],       # Bari - Durres
                              "uk-ireland": [(1.86, 50.95), (1.31, 51.13)],     # Calais - Dover
                              "nordics": [(24.94, 60.17), (24.75, 59.44)]}.items():  # Helsinki - Tallinn
            for lon, lat in ends:
                self.assertTrue(self.outlines[area_id].contains(lon, lat), (area_id, lon, lat))

    def test_the_balkans_hold_apulia_but_not_rome(self):
        balkans = self.outlines["balkans"]
        self.assertTrue(balkans.contains(16.87, 41.12))
        self.assertFalse(balkans.contains(12.50, 41.90))


class AreasFileTest(unittest.TestCase):
    """data/routing-areas.json agrees with itself and with the outlines."""

    @classmethod
    def setUpClass(cls):
        cls.areas = routing_areas.areas(AREAS)

    def test_ids_are_short_and_groups_are_known(self):
        for a in self.areas:
            self.assertLess(len(a["id"]), 21, a["id"])
            if a["id"] == "planet":
                continue
            groups = a.get("groups", [])
            if routing_areas.OPT_IN in groups:
                # The world areas (#666) are built only when named: in no monthly batch (test_world_areas.py).
                self.assertNotIn("europe", groups, a["id"])
                self.assertEqual(0, len(BATCHES & set(groups)), a["id"])
                continue
            self.assertIn("europe", groups, a["id"])
            self.assertEqual(1, len(BATCHES & set(groups)), a["id"])

    def test_cut_areas_list_core_and_strips_as_sources(self):
        cut = [a for a in self.areas if a.get("clip")]
        self.assertGreaterEqual(len(cut), 25)  # Europe, and the world areas (#666)
        for a in cut:
            names = [u.rsplit("/", 1)[1].replace("-latest.osm.pbf", "") for u in a["sources"]]
            # An id of the Geofabrik index may start with its parent (us/texas): the file is named texas.
            self.assertEqual([k.rsplit("/", 1)[-1] for k in a["core"] + a["carry"]], names, a["id"])
            self.assertTrue(all(u.startswith("https://download.geofabrik.de/") for u in a["sources"]), a["id"])
            self.assertEqual(f"data/outlines/{a['id']}.poly", a["poly"])
            self.assertTrue(os.path.isfile(os.path.join(HERE, "..", a["poly"])), a["id"])

    def test_every_area_fits_the_free_runner(self):
        # Measured (#653): Italy 2.3 GB in 47 min, Balkans 2.0 GB in 34 min, on a 6 h runner with
        # 16 GB of memory and about 90 GB of disk. 5 GB of sources keeps every build far below.
        for a in self.areas:
            if a.get("clip"):
                self.assertLessEqual(a["download_mb"], 5000, a["id"])
                self.assertLessEqual(a["build_mb"], 3500, a["id"])

    def test_outlines_stay_inside_the_bbox(self):
        for area_id, outline in area_geometry.load_outlines(AREAS).items():
            box = next(a["bbox"] for a in self.areas if a["id"] == area_id)
            self.assertTrue(box[0] <= outline.box[0] and outline.box[2] <= box[2], area_id)
            self.assertTrue(box[1] <= outline.box[1] and outline.box[3] <= box[3], area_id)

    def test_old_ids_and_releases_are_kept(self):
        by_id = {a["id"]: a for a in self.areas}
        self.assertEqual("routing-data", by_id["it"]["release"])
        self.assertEqual("routing-alps", by_id["alps"]["release"])
        self.assertEqual("routing-balkans", by_id["balkans"]["release"])
        self.assertEqual("routing-tr", by_id["tr"]["release"])
        self.assertEqual("planet", self.areas[-1]["id"])


class SelectTest(unittest.TestCase):
    """routing_areas.select: what the workflow builds (#662)."""

    @classmethod
    def setUpClass(cls):
        cls.areas = routing_areas.areas(AREAS)

    def test_europe_is_every_area_with_a_source_but_italy(self):
        ids = routing_areas.select(self.areas, "europe")
        self.assertNotIn("it", ids)
        self.assertNotIn("planet", ids)
        self.assertEqual(len(ids), len(set(ids)))
        self.assertEqual(sorted(ids), sorted(routing_areas.select(self.areas, "all")))
        self.assertGreaterEqual(len(ids), 25)

    def test_biggest_download_first(self):
        ids = routing_areas.select(self.areas, "malta,iberia,cyprus")
        self.assertEqual(["iberia", "cyprus", "malta"], ids)

    def test_groups_ids_and_new_mix_without_repeats(self):
        ids = routing_areas.select(self.areas, "west,iberia,new,malta", published={"iberia": "x", "malta": "y"})
        self.assertEqual(len(ids), len(set(ids)))
        self.assertIn("malta", ids)  # named, so built even if published
        self.assertIn("cyprus", ids)  # new
        self.assertNotIn("alps", routing_areas.select(self.areas, "new", published={"alps": "routing-alps"}))

    def test_schedule_builds_one_batch_per_line_and_every_area_once(self):
        seen = []
        for cron, batch in routing_areas.SCHEDULE.items():
            ids = routing_areas.select(self.areas, "ignored", cron=cron)
            self.assertTrue(ids, batch)
            seen += ids
        self.assertEqual(sorted(routing_areas.select(self.areas, "all")), sorted(seen))

    def test_area_in_no_batch_is_built_with_the_first_line(self):
        areas = [{"id": "x", "sources": ["u"], "groups": []}, {"id": "y", "sources": ["u"], "groups": ["north"]}]
        first, *_ = routing_areas.SCHEDULE
        self.assertEqual(["x"], routing_areas.select(areas, "", cron=first))
        self.assertEqual(["y"], routing_areas.select(areas, "", cron="0 3 15 * *"))

    def test_unknown_names_and_italy_stop_the_run(self):
        for wanted in ["atlantis", "it", "planet"]:
            with self.assertRaises(SystemExit):
                routing_areas.select(self.areas, wanted)
        with self.assertRaises(SystemExit):
            routing_areas.select(self.areas, "", cron="0 0 * * *")

    def test_stale_builds_only_old_areas_most_downloaded_first(self):
        import datetime
        now = datetime.datetime(2026, 12, 22, tzinfo=datetime.timezone.utc)
        areas = [{"id": i, "sources": ["u"], "download_mb": mb, "groups": ["north"]}
                 for i, mb in (("a", 100), ("b", 900), ("c", 50), ("d", 10))]
        stats = {"a": {"published_at": "2026-12-01T00:00:00Z", "downloads": 50},   # 21 days, popular
                 "b": {"published_at": "2026-12-20T00:00:00Z", "downloads": 90},   # 2 days: fresh
                 "c": {"published_at": "2026-12-12T00:00:00Z", "downloads": 1}}    # 10 days, rare: allowed 14
        skipped = []
        ids = routing_areas.select(areas, "stale", stats=stats, stale_days=7, now=now, skipped=skipped)
        self.assertEqual(["a", "d"], ids)  # d was never built
        self.assertEqual(["b", "c"], sorted(s[0] for s in skipped))
        text = routing_areas.summary(ids, skipped)
        self.assertIn("| b |", text)
        self.assertIn("Skipped", text)

    def test_stale_without_dates_stops_and_named_areas_ignore_age(self):
        with self.assertRaises(SystemExit):
            routing_areas.select(self.areas, "stale")
        self.assertEqual(["malta"], routing_areas.select(self.areas, "malta"))

    def test_scheduled_run_skips_fresh_areas_of_its_batch(self):
        import datetime
        now = datetime.datetime(2026, 12, 22, tzinfo=datetime.timezone.utc)
        first = routing_areas.select(self.areas, "", cron="0 3 1 * *")
        fresh = {i: {"published_at": "2026-12-20T00:00:00Z", "downloads": 5} for i in first}
        fresh[first[0]]["published_at"] = "2026-10-01T00:00:00Z"
        ids = routing_areas.select(self.areas, "", cron="0 3 1 * *", stats=fresh, now=now)
        self.assertEqual([first[0]], ids)

    def test_empty_input_builds_nothing(self):
        self.assertEqual([], routing_areas.select(self.areas, " , "))

    def test_workflow_crons_match_the_schedule(self):
        with open(os.path.join(HERE, "..", ".github", "workflows", "routing-areas.yml"), encoding="utf-8") as f:
            text = f.read()
        crons = [line.split('"')[1] for line in text.splitlines() if line.strip().startswith("- cron:")]
        self.assertEqual(list(routing_areas.SCHEDULE) + list(routing_areas.WORLD_SCHEDULE), crons)

    def test_world_crons_never_share_a_day_with_europe(self):
        day = lambda c: c.split()[2]
        europe = {day(c) for c in routing_areas.SCHEDULE}
        world = [day(c) for c in routing_areas.WORLD_SCHEDULE]
        self.assertFalse(europe & set(world))
        self.assertEqual(len(world), len(set(world)))
        # Europe's batches finish within hours: no world day is the day after one either, but Asia's is
        self.assertEqual({"world-na", "world-sa", "world-af", "world-as", "world-oc"},
                         set(routing_areas.WORLD_SCHEDULE.values()))

    def test_world_cron_builds_its_continent_only(self):
        for cron, group in routing_areas.WORLD_SCHEDULE.items():
            ids = routing_areas.select(self.areas, "", cron=cron)
            self.assertTrue(ids, group)
            for i in ids:
                self.assertIn(group, next(a for a in self.areas if a["id"] == i)["groups"])
        # all continents together are the whole world group
        every = set()
        for cron in routing_areas.WORLD_SCHEDULE:
            every |= set(routing_areas.select(self.areas, "", cron=cron))
        self.assertEqual({a["id"] for a in self.areas if "world" in a.get("groups", [])}, every)

    def test_world_cron_builds_stale_after_90_days_and_never_published(self):
        import datetime
        now = datetime.datetime(2026, 12, 25, tzinfo=datetime.timezone.utc)
        areas = [{"id": i, "sources": ["u"], "download_mb": 1, "groups": ["world", "world-as"]}
                 for i in ("old", "fresh", "mid", "new", "rare")]
        areas.append({"id": "other", "sources": ["u"], "groups": ["world", "world-sa"]})
        stats = {"old": {"published_at": "2026-09-01T00:00:00Z", "downloads": 9},    # 115 days
                 "fresh": {"published_at": "2026-12-01T00:00:00Z", "downloads": 9},  # 24 days
                 "mid": {"published_at": "2026-10-20T00:00:00Z", "downloads": 9},    # 66 days
                 "rare": {"published_at": "2026-09-20T00:00:00Z", "downloads": 0},   # 96 days, not 180
                 "other": {"published_at": "2026-01-01T00:00:00Z", "downloads": 1}}
        skipped = []
        ids = routing_areas.select(areas, "", cron="0 3 25 * *", stats=stats, now=now, skipped=skipped)
        self.assertEqual(["old", "new", "rare"], ids)  # "new": no published build at all
        self.assertEqual(["fresh", "mid"], sorted(s[0] for s in skipped))
        # without dates the whole continent is built
        self.assertEqual(5, len(routing_areas.select(areas, "", cron="0 3 25 * *")))

    def test_config_says_when_to_cut(self):
        with tempfile.TemporaryDirectory() as d:
            out = os.path.join(d, "a.json")
            routing_areas.config(AREAS, "switzerland", out)
            with open(out) as f:
                cfg = json.load(f)
        self.assertTrue(cfg["clip"])
        self.assertEqual("data/outlines/switzerland.poly", cfg["poly"])


class BuildReportTest(unittest.TestCase):
    def test_steps_peaks_and_packs(self):
        with tempfile.TemporaryDirectory() as d:
            rep, out = os.path.join(d, "report"), os.path.join(d, "out")
            os.makedirs(rep)
            os.makedirs(out)
            gb = build_report.GB
            with open(os.path.join(rep, "marks.tsv"), "w") as f:
                f.write("1000\tdownload\n1600\ttiles\n")
            with open(os.path.join(rep, "samples.tsv"), "w") as f:
                f.write(f"1000\t{2 * gb}\t0\t{10 * gb}\t{80 * gb}\n")
                f.write(f"1700\t{15 * gb}\t{3 * gb}\t{30 * gb}\t{60 * gb}\n")
            build_report.note(rep, "sources_bytes", "2000000000")
            with open(os.path.join(out, "cells.json"), "w") as f:
                json.dump({"packs": [{}, {}, {}]}, f)
            with open(os.path.join(out, "a.zip"), "wb") as f:
                f.write(b"x" * 100)
            r = build_report.report(rep, "malta", out, now=2200)
        self.assertEqual(20.0, r["minutes"])
        self.assertEqual("tiles", r["last_step"])
        self.assertEqual([10.0, 10.0], [s["minutes"] for s in r["steps"]])
        self.assertEqual(2.0, r["steps"][0]["peak_memory_gb"])
        self.assertEqual(15.0, r["peak_memory_gb"])
        self.assertEqual(3.0, r["peak_swap_gb"])
        self.assertEqual(60.0, r["least_free_disk_gb"])
        self.assertEqual(3, r["packs"])
        self.assertEqual(2000000000, r["sources_bytes"])
        self.assertIn("| tiles | 10.0 |", build_report.markdown(r))
        self.assertIn("| malta | 20.0 |", build_report.table([r]))

    def test_a_build_that_failed_early_still_reports(self):
        with tempfile.TemporaryDirectory() as d:
            build_report.mark(d, "setup")
            r = build_report.report(d, "x", os.path.join(d, "none"))
            self.assertEqual("setup", r["last_step"])
            self.assertNotIn("packs", r)
            out = io.StringIO()
            with contextlib.redirect_stdout(out):
                build_report.main(["table", d])
            self.assertIn("No build report", out.getvalue())


if __name__ == "__main__":
    unittest.main()
