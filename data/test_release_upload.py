"""Self-tests of release_upload.py and the shared fuel lists (#653). Standard library only.

  python3 -m unittest discover -s data
"""
import contextlib
import io
import json
import os
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import release_upload  # noqa: E402
import routing_data  # noqa: E402

RATE = "HTTP 403: You have exceeded a secondary rate limit. Please wait a few minutes before you try again."


def done(out="", err="", code=0):
    return subprocess.CompletedProcess([], code, out, err)


class FakeGh:
    """A scripted `gh`: records the calls, answers uploads from a queue of results."""

    def __init__(self, assets=None, upload_results=()):
        self.assets = assets or []
        self.results = list(upload_results)
        self.calls = []

    def __call__(self, *args):
        self.calls.append(args)
        if args[:2] == ("release", "view"):
            return done(json.dumps({"assets": self.assets}))
        if args[:2] == ("release", "upload"):
            return self.results.pop(0) if self.results else done()
        return done()

    def uploads(self):
        return [os.path.basename(c[3]) for c in self.calls if c[:2] == ("release", "upload")]


class UploadTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.dir.cleanup)
        self.sleeps = []
        self.logs = []

    def file(self, name, data=b"abc"):
        path = os.path.join(self.dir.name, name)
        with open(path, "wb") as f:
            f.write(data)
        return path

    def asset(self, path, **over):
        a = {"name": os.path.basename(path), "size": os.path.getsize(path), "state": "uploaded",
             "digest": "sha256:" + release_upload.file_sha256(path)}
        a.update(over)
        return a

    def run_upload(self, gh, paths):
        return release_upload.upload("t", paths, run=gh, sleep=self.sleeps.append, pace=0.5,
                                     log=lambda *a, **k: self.logs.append(" ".join(map(str, a))))

    def test_files_go_one_by_one_with_a_pause_between(self):
        paths = [self.file(n) for n in ("a.zip", "b.zip", "c.zip")]
        gh = FakeGh()
        self.assertEqual((3, 0), self.run_upload(gh, paths))
        self.assertEqual(["a.zip", "b.zip", "c.zip"], gh.uploads())
        for c in gh.calls[1:]:
            self.assertEqual(4, len(c[:4]))  # a single file per call
            self.assertIn("--clobber", c)
        self.assertEqual([0.5, 0.5], self.sleeps)

    def test_resume_skips_what_is_already_there(self):
        a, b = self.file("a.zip"), self.file("b.zip", b"other")
        gh = FakeGh(assets=[self.asset(a)])
        self.assertEqual((1, 1), self.run_upload(gh, [a, b]))
        self.assertEqual(["b.zip"], gh.uploads())

    def test_same_size_is_not_enough(self):
        a = self.file("a.zip")
        for over in ({"digest": "sha256:" + "0" * 64}, {"digest": None}, {"state": "starter"}, {"size": 99}):
            gh = FakeGh(assets=[self.asset(a, **over)])
            self.assertEqual((1, 0), self.run_upload(gh, [a]), over)

    def test_retry_notes_stay_out_of_stdout(self):
        """routing_areas.py plan prints data a workflow captures: a note on stdout broke it (#986)."""
        answers = [subprocess.CompletedProcess([], 1, '{\n  "message": "x"\n}', "HTTP 504"),
                   subprocess.CompletedProcess([], 0, "ok", "")]
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            release_upload.call(["api", "x"], run=lambda *a: answers.pop(0), sleep=lambda s: None)
        self.assertEqual("", out.getvalue())
        self.assertEqual(1, err.getvalue().count("\n"))

    def test_rate_limit_waits_and_retries(self):
        a = self.file("a.zip")
        gh = FakeGh(upload_results=[done(err=RATE, code=1), done(err=RATE, code=1), done()])
        self.assertEqual((1, 0), self.run_upload(gh, [a]))
        self.assertEqual(3, len(gh.uploads()))
        self.assertEqual([60, 120], self.sleeps)

    def test_retry_after_is_honoured(self):
        self.assertEqual(300, release_upload.wait_seconds(0, RATE + " Retry-After: 300"))
        self.assertEqual(60, release_upload.wait_seconds(0, RATE))
        self.assertEqual(900, release_upload.wait_seconds(7, RATE))
        self.assertEqual(3600, release_upload.wait_seconds(0, "rate limit retry-after: 999999"))
        self.assertEqual(10, release_upload.wait_seconds(0, "connection reset"))
        self.assertEqual(120, release_upload.wait_seconds(6, "HTTP 502"))

    def test_gives_up_after_the_last_attempt(self):
        a = self.file("a.zip")
        gh = FakeGh(upload_results=[done(err=RATE, code=1)] * 20)
        with self.assertRaises(SystemExit):
            self.run_upload(gh, [a])
        self.assertEqual(release_upload.ATTEMPTS, len(gh.uploads()))

    def test_errors_that_waiting_cannot_fix_stop_at_once(self):
        a = self.file("a.zip")
        for err in ("HTTP 401: Bad credentials", "HTTP 403: Resource not accessible by integration", "HTTP 404: Not Found",
                    "HTTP 422: Validation Failed"):
            gh = FakeGh(upload_results=[done(err=err, code=1)] * 3)
            with self.assertRaises(SystemExit):
                self.run_upload(gh, [a])
            self.assertEqual(1, len(gh.uploads()), err)
        self.assertFalse(release_upload.is_fatal(RATE))
        self.assertFalse(release_upload.is_fatal("HTTP 422: already_exists"))

    def test_clean_deletes_only_old_packs_and_fuel_lists(self):
        manifest = self.file("cells.json", json.dumps({"packs": [
            {"file": "l1-1-9.zip", "fuel": {"file": "fuel-l0-5-9.tsv"}},
            {"file": "l1-2-9.zip", "fuel": {"file": "fuel-l0-5-9.tsv"}}]}).encode())
        names = ["l1-1-9.zip", "l1-2-9.zip", "fuel-l0-5-9.tsv", "l1-1-8.zip", "fuel-l1-1-8.tsv", "fuel-l0-5-8.tsv",
                 "cells.json", "road-notes.json", "places.tsv.gz"]
        gh = FakeGh(assets=[{"name": n} for n in names])
        deleted = release_upload.clean("t", manifest, run=gh, sleep=self.sleeps.append, log=lambda *a, **k: None)
        self.assertEqual(["l1-1-8.zip", "fuel-l1-1-8.tsv", "fuel-l0-5-8.tsv"], deleted)
        self.assertEqual(3, sum(1 for c in gh.calls if c[:2] == ("release", "delete-asset")))


class SharedFuelTest(unittest.TestCase):
    def test_one_file_per_four_degree_block(self):
        # Cells of 12-13 E and 13-14 E, 41-42 N, and one in another block (16-17 E, 41-42 N).
        a, b = routing_data.tile_id_at(1, 12.5, 41.5), routing_data.tile_id_at(1, 13.5, 41.5)
        far = routing_data.tile_id_at(1, 16.5, 41.5)
        stations = [(12.4, 41.9, "Q8", "x"), (13.5, 41.5, "", ""), (16.2, 41.2, "Eni", "y")]
        with tempfile.TemporaryDirectory() as out:
            entries = routing_data.write_fuel(out, "77", [a, b, far, routing_data.tile_id_at(1, 12.5, 40.5)], stations)
            files = sorted(os.listdir(out))
            self.assertEqual(2, len(files), files)  # 12-16 E / 40-44 N holds a, b and the empty one; 16-20 E holds far
            self.assertTrue(all(f.startswith("fuel-l0-") and f.endswith("-77.tsv") for f in files))
            self.assertEqual(entries[a], entries[b])
            self.assertNotEqual(entries[a]["file"], entries[far]["file"])
            self.assertEqual(os.path.getsize(os.path.join(out, entries[a]["file"])), entries[a]["bytes"])
            self.assertTrue(routing_data.FUEL_FILE.match(entries[a]["file"]))
            with open(os.path.join(out, entries[a]["file"]), encoding="utf-8") as f:
                text = f.read()
            self.assertTrue(text.startswith(routing_data.FUEL_HEADER + "\n"))
            self.assertIn(f"#cell\tl1-{a}\n41.9\t12.4\tQ8\tx\n", text)
            self.assertIn(f"#cell\tl1-{b}\n41.5\t13.5\t\t\n", text)
            self.assertNotIn("Eni", text)

    def test_empty_cell_still_has_a_section(self):
        cell = routing_data.tile_id_at(1, 12.5, 41.5)
        with tempfile.TemporaryDirectory() as out:
            entry = routing_data.write_fuel(out, "1", [cell], [])[cell]
            with open(os.path.join(out, entry["file"]), encoding="utf-8") as f:
                self.assertEqual(f"{routing_data.FUEL_HEADER}\n#cell\tl1-{cell}\n", f.read())

    def test_a_block_over_the_app_limit_stops_the_build(self):
        cell = routing_data.tile_id_at(1, 12.5, 41.5)
        stations = [(12.5 + i * 1e-5, 41.5, "B" * 70, "N" * 70) for i in range(40000)]
        with tempfile.TemporaryDirectory() as out, self.assertRaises(SystemExit):
            routing_data.write_fuel(out, "1", [cell], stations)

    def test_release_files_count_one_fuel_file_per_block(self):
        packs = [{"file": f"l1-{i}-1.zip", "bytes": 1, "fuel": {"file": "fuel-l0-5-1.tsv", "bytes": 1}} for i in range(10)]
        self.assertEqual([], routing_data.release_problems(packs))
        # A file per cell would need 2 * 2 * 497 + 3 files during an update; shared, one more than the packs.
        many = [dict(packs[0], file=f"l1-{i}-1.zip") for i in range(497)]
        self.assertEqual([], routing_data.release_problems(many))  # 2 * 498 + 3 = 999
        self.assertTrue(routing_data.release_problems(many + [dict(many[0], file="l1-9999-1.zip")]))  # 1001


if __name__ == "__main__":
    unittest.main()
