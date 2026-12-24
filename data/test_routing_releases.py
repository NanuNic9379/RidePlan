"""Self-tests of routing_releases.py: versioned Releases under immutable releases (#653).
Standard library only.

  python3 -m unittest discover -s data
"""
import contextlib
import hashlib
import io
import json
import os
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import routing_areas  # noqa: E402
import routing_releases  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))


def done(out="", err="", code=0):
    return subprocess.CompletedProcess([], code, out, err)


def rel(tag, published="2026-12-01T00:00:00Z", draft=False, cells=True):
    assets = [{"name": "l1-1-1.zip", "state": "uploaded", "size": 5}]
    if cells:
        assets.append({"name": "cells.json", "state": "uploaded", "size": 9})
    return {"tag": tag, "draft": draft, "published_at": None if draft else published, "assets": assets}


class FakeGitHub:
    """A scripted `gh` holding Releases in memory, enforcing immutability like GitHub does."""

    def __init__(self, releases=None):
        self.releases = releases or {}  # tag -> {"draft": bool, "assets": {name: asset}}
        self.calls = []
        self.corrupt = set()  # names uploaded with a wrong digest

    def __call__(self, *args):
        self.calls.append(args)
        cmd, tag = args[:2], args[2] if len(args) > 2 else None
        r = self.releases.get(tag)
        if cmd == ("release", "view"):
            if r is None:
                return done(err="release not found", code=1)
            if "isDraft,tagName" in args:
                return done(json.dumps({"isDraft": r["draft"], "tagName": tag}))
            return done(json.dumps({"assets": list(r["assets"].values())}))
        if cmd == ("release", "create"):
            self.releases[tag] = {"draft": "--draft" in args, "assets": {}}
            return done()
        if cmd == ("release", "upload"):
            if not r["draft"]:
                return done(err="HTTP 422: Cannot upload assets to an immutable release", code=1)
            path = args[3]
            name = os.path.basename(path)
            with open(path, "rb") as f:
                sha = hashlib.sha256(f.read()).hexdigest()
            if name in self.corrupt:
                sha = "0" * 64
            r["assets"][name] = {"name": name, "state": "uploaded", "size": os.path.getsize(path),
                                 "digest": "sha256:" + sha}
            return done()
        if cmd == ("release", "edit"):
            r["draft"] = False
            return done()
        if cmd == ("release", "delete"):
            del self.releases[tag]
            return done()
        if cmd[0] == "api":
            lines = [json.dumps({"tag": t, "draft": v["draft"],
                                 "published_at": None if v["draft"] else v.get("published_at", "2026-12-21T00:00:00Z"),
                                 "assets": [{"name": a["name"], "state": a["state"], "size": a["size"]}
                                            for a in v["assets"].values()]})
                     for t, v in self.releases.items()]
            return done("\n".join(lines))
        return done(err=f"unexpected {args}", code=1)

    def commands(self, *prefix):
        return [c for c in self.calls if c[:len(prefix)] == prefix]


def build_dir(tmp, extra_unlisted=False):
    """A tiny build: two packs (one with a fuel list), road notes, places and cells.json."""
    def write(name, data):
        path = os.path.join(tmp, name)
        with open(path, "wb") as f:
            f.write(data)
        return path, len(data), hashlib.sha256(data).hexdigest()

    files = []
    packs = []
    for i in (1, 2):
        path, size, sha = write(f"l1-{i}-7.zip", b"zip%d" % i)
        files.append(path)
        pack = {"id": f"l1-{i}", "level": 1, "bbox": [0, 0, 1, 1], "file": os.path.basename(path), "bytes": size,
                "tileBytes": 9, "sha256": sha}
        if i == 1:
            fpath, fsize, fsha = write("fuel-l1-1-7.tsv", b"fuel")
            files.append(fpath)
            pack["fuel"] = {"file": "fuel-l1-1-7.tsv", "bytes": fsize, "sha256": fsha}
        packs.append(pack)
    npath, nsize, nsha = write("road-notes.json", b"{}")
    ppath, psize, psha = write("places.tsv.gz", b"pl")
    files += [npath, ppath]
    if extra_unlisted:
        files.append(write("l1-9-7.zip", b"stray")[0])
    manifest = {"format": 1, "build": "7", "osmDate": "x", "valhalla": "3.9.2", "packs": packs,
                "roadNotes": {"file": "road-notes.json", "bytes": nsize, "sha256": nsha},
                "places": {"file": "places.tsv.gz", "bytes": psize, "sha256": psha}}
    cpath = os.path.join(tmp, "cells.json")
    with open(cpath, "w", encoding="utf-8") as f:
        json.dump(manifest, f)
    return files + [cpath]


def quiet(*_, **__):
    pass


class TagTest(unittest.TestCase):
    def test_a_build_tag_is_unique_and_valid_for_the_app(self):
        tag = routing_releases.build_tag("balkans", "50881082777", "2")
        self.assertEqual("routing-balkans-50881082777-2", tag)
        self.assertRegex(tag, routing_areas.RELEASE)
        self.assertLessEqual(len(tag), routing_releases.TAG_MAX)

    def test_never_the_fixed_tags_of_before(self):
        # routing-tr was published empty and is immutable: its tag can never be used again.
        for a in routing_areas.areas(os.path.join(HERE, "routing-areas.json")):
            tag = routing_releases.build_tag(a["id"], "50881082777", "1")
            self.assertNotEqual(a["release"], tag)
            self.assertNotIn(tag, {"routing-data", "routing-index", "routing-tr", "routing-alps"})
            self.assertIsNone(routing_releases.build_pattern(a["id"]).match(a["release"]))

    def test_too_long_or_wrong_ids_stop(self):
        with self.assertRaises(SystemExit):
            routing_releases.build_tag("a" * 30, "50881082777", "1")
        with self.assertRaises(SystemExit):
            routing_releases.build_tag("alps", "abc", "1")
        with self.assertRaises(SystemExit):
            routing_releases.build_tag("Alps", "1", "1")

    def test_an_area_pattern_never_matches_another_area(self):
        p = routing_releases.build_pattern("tr")
        self.assertTrue(p.match("routing-tr-50881082777-1"))
        self.assertIsNone(p.match("routing-tr-east-50881082777-1"))
        self.assertIsNone(p.match("routing-tr"))
        self.assertIsNone(routing_releases.build_pattern("planet").match("routing-planet-packs-20261215-3"))


class PublishTest(unittest.TestCase):
    def test_draft_upload_verify_then_publish(self):
        with tempfile.TemporaryDirectory() as tmp:
            files = build_dir(tmp)
            gh = FakeGitHub()
            routing_releases.publish("routing-alps-1-1", "Routing data: alps", files, target="abc", run=gh,
                                     sleep=quiet, log=quiet)
            create = gh.commands("release", "create")[0]
            self.assertIn("--draft", create)
            self.assertIn("--latest=false", create)
            self.assertEqual("abc", create[create.index("--target") + 1])
            self.assertFalse(gh.releases["routing-alps-1-1"]["draft"])
            self.assertEqual(len(files), len(gh.releases["routing-alps-1-1"]["assets"]))
            # Published only after every upload.
            order = [c[:2] for c in gh.calls if c[:2] in (("release", "upload"), ("release", "edit"))]
            self.assertEqual(("release", "edit"), order[-1])
            self.assertEqual("cells.json", os.path.basename(gh.commands("release", "upload")[-1][3]))

    def test_a_refused_target_commit_falls_back_to_the_default_branch(self):
        with tempfile.TemporaryDirectory() as tmp:
            files = build_dir(tmp)
            gh = FakeGitHub()
            real = gh.__call__

            def refusing(*args):
                if args[:2] == ("release", "create") and "--target" in args:
                    gh.calls.append(args)
                    return done(err="HTTP 403: Resource not accessible by integration", code=1)
                return real(*args)

            routing_releases.publish("routing-alps-1-1", "t", files, target="abc", run=refusing,
                                     sleep=quiet, log=quiet)
            creates = gh.commands("release", "create")
            self.assertEqual(2, len(creates))
            self.assertIn("--target", creates[0])
            self.assertNotIn("--target", creates[1])
            self.assertFalse(gh.releases["routing-alps-1-1"]["draft"])

    def test_a_published_release_is_never_touched(self):
        with tempfile.TemporaryDirectory() as tmp:
            files = build_dir(tmp)
            gh = FakeGitHub({"routing-tr-1-1": {"draft": False, "assets": {}}})
            with self.assertRaises(SystemExit):
                routing_releases.publish("routing-tr-1-1", "t", files, run=gh, sleep=quiet, log=quiet)
            self.assertEqual([], gh.commands("release", "upload"))
            self.assertEqual([], gh.commands("release", "create"))

    def test_a_draft_of_a_failed_run_is_resumed(self):
        with tempfile.TemporaryDirectory() as tmp:
            files = build_dir(tmp)
            gh = FakeGitHub()
            gh.releases["routing-tr-1-1"] = {"draft": True, "assets": {}}
            # The first file is already there, complete.
            gh("release", "upload", "routing-tr-1-1", files[0])
            gh.calls.clear()
            routing_releases.publish("routing-tr-1-1", "t", files, run=gh, sleep=quiet, log=quiet)
            self.assertEqual([], gh.commands("release", "create"))
            self.assertEqual(len(files) - 1, len(gh.commands("release", "upload")))
            self.assertFalse(gh.releases["routing-tr-1-1"]["draft"])

    def test_a_wrong_checksum_keeps_the_draft(self):
        with tempfile.TemporaryDirectory() as tmp:
            files = build_dir(tmp)
            gh = FakeGitHub()
            gh.corrupt.add("l1-2-7.zip")
            with self.assertRaises(SystemExit) as e:
                routing_releases.publish("routing-tr-1-1", "t", files, run=gh, sleep=quiet, log=quiet)
            self.assertIn("SHA-256", str(e.exception))
            self.assertTrue(gh.releases["routing-tr-1-1"]["draft"])
            self.assertEqual([], gh.commands("release", "edit"))

    def test_files_that_do_not_match_cells_json_stop_before_any_upload(self):
        with tempfile.TemporaryDirectory() as tmp:
            files = build_dir(tmp, extra_unlisted=True)
            gh = FakeGitHub()
            with self.assertRaises(SystemExit):
                routing_releases.publish("routing-tr-1-1", "t", files, run=gh, sleep=quiet, log=quiet)
            self.assertEqual([], gh.calls)
        with tempfile.TemporaryDirectory() as tmp:
            files = [f for f in build_dir(tmp) if not f.endswith(".tsv")]  # fuel list missing
            gh = FakeGitHub()
            with self.assertRaises(SystemExit):
                routing_releases.publish("routing-tr-1-1", "t", files, run=gh, sleep=quiet, log=quiet)
            self.assertEqual([], gh.calls)

    def test_a_format_2_manifest_lists_its_own_packs_next_to_cells_json(self):
        with tempfile.TemporaryDirectory() as tmp:
            files = build_dir(tmp)
            data = b"s1pack"
            with open(os.path.join(tmp, "s1-1-7.zip"), "wb") as f:
                f.write(data)
            manifest = {"format": 2, "build": "7", "osmDate": "x", "valhalla": "3.9.2", "packs": [
                {"id": "l1-1", "level": 1, "bbox": [0, 0, 1, 1], "file": "s1-1-7.zip", "bytes": len(data),
                 "tileBytes": 9, "sha256": hashlib.sha256(data).hexdigest()}]}
            v2 = os.path.join(tmp, "cells-v2.json")
            with open(v2, "w", encoding="utf-8") as f:
                json.dump(manifest, f)
            both = files + [os.path.join(tmp, "s1-1-7.zip"), v2]
            gh = FakeGitHub()
            routing_releases.publish("routing-tr-1-1", "t", both, run=gh, sleep=quiet, log=quiet)
            self.assertEqual("cells-v2.json", os.path.basename(gh.commands("release", "upload")[-1][3]))
        with tempfile.TemporaryDirectory() as tmp:
            # A split pack that no manifest lists stops the publication before any upload.
            files = build_dir(tmp)
            with open(os.path.join(tmp, "s1-1-7.zip"), "wb") as f:
                f.write(b"stray")
            gh = FakeGitHub()
            with self.assertRaises(SystemExit):
                routing_releases.publish("routing-tr-1-1", "t", files + [os.path.join(tmp, "s1-1-7.zip")],
                                         run=gh, sleep=quiet, log=quiet)
            self.assertEqual([], gh.calls)

    def test_verify_counts_sizes_and_extra_assets(self):
        expected = {"a.zip": (3, "aa"), "cells.json": (2, "cc")}
        remote = {"a.zip": {"name": "a.zip", "state": "uploaded", "size": 3, "digest": "sha256:aa"},
                  "cells.json": {"name": "cells.json", "state": "uploaded", "size": 2, "digest": "sha256:cc"}}
        self.assertEqual([], routing_releases.verify(remote, expected, quiet))
        self.assertTrue(routing_releases.verify(dict(remote, **{"b.zip": {"size": 1}}), expected, quiet))
        self.assertTrue(routing_releases.verify({"a.zip": remote["a.zip"]}, expected, quiet))
        bad = dict(remote, **{"a.zip": dict(remote["a.zip"], size=4)})
        self.assertTrue(routing_releases.verify(bad, expected, quiet))
        half = dict(remote, **{"a.zip": dict(remote["a.zip"], state="starter")})
        self.assertTrue(routing_releases.verify(half, expected, quiet))


class DiscoveryTest(unittest.TestCase):
    AREAS = [{"id": "it", "release": "routing-data"}, {"id": "alps", "release": "routing-alps"},
             {"id": "tr", "release": "routing-tr"}, {"id": "balkans", "release": "routing-balkans"}]

    def test_latest_complete_build_per_area(self):
        releases = [
            rel("routing-data"),
            rel("routing-alps"),
            rel("routing-alps-100-1", "2026-12-01T03:00:00Z"),
            rel("routing-alps-200-1", "2027-01-01T03:00:00Z"),
            rel("routing-alps-300-1", draft=True),  # still uploading
            rel("routing-tr", cells=False),  # published empty before immutable releases
            rel("routing-balkans-200-1", cells=False),  # no cells.json: never complete
            rel("v0.1.779"),
        ]
        self.assertEqual({"it": "routing-data", "alps": "routing-alps-200-1"},
                         routing_releases.latest(releases, self.AREAS))

    def test_the_empty_turkey_release_is_never_advertised(self):
        self.assertNotIn("tr", routing_releases.latest([rel("routing-tr", cells=False)], self.AREAS))
        later = [rel("routing-tr", cells=False), rel("routing-tr-50881082777-2")]
        self.assertEqual("routing-tr-50881082777-2", routing_releases.latest(later, self.AREAS)["tr"])

    def test_italy_moves_to_its_builds(self):
        releases = [rel("routing-data"), rel("routing-it-500-1")]
        self.assertEqual("routing-it-500-1", routing_releases.latest(releases, self.AREAS)["it"])

    def test_index_uses_the_tag_of_the_build(self):
        areas_list = [{"id": "it", "name": "Italy", "release": "routing-data", "bbox": [6, 35, 19, 48]},
                      {"id": "tr", "name": "Turkey", "release": "routing-tr", "bbox": [25, 35, 45, 42]},
                      {"id": "alps", "name": "Alps", "release": "routing-alps", "bbox": [4, 42, 17, 48]}]
        data = routing_areas.index_data(areas_list, {}, {"it": "routing-it-5-1", "alps": "routing-alps"})
        self.assertEqual([("it", "routing-it-5-1"), ("alps", "routing-alps")],
                         [(e["id"], e["release"]) for e in data["areas"]])
        # Bare ids (as before): the fixed tag of the areas file.
        self.assertEqual("routing-alps", routing_areas.index_data(areas_list, {}, {"alps"})["areas"][0]["release"])

    def test_index_command_reads_id_equals_tag(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = os.path.join(tmp, "areas.json")
            with contextlib.redirect_stdout(io.StringIO()):
                routing_areas.index(os.path.join(HERE, "routing-areas.json"), tmp,
                                    "it=routing-data\nalps=routing-alps-9-1", out)
            with open(out, encoding="utf-8") as f:
                data = json.load(f)
            self.assertEqual({"it": "routing-data", "alps": "routing-alps-9-1"},
                             {e["id"]: e["release"] for e in data["areas"]})


class StatsTest(unittest.TestCase):
    """Build date and downloads of the build the app reads (#665)."""

    def test_stats_of_the_latest_build_sum_the_downloads(self):
        old = rel("routing-alps-1-1", "2026-11-01T00:00:00Z")
        new = rel("routing-alps-2-1", "2026-12-01T00:00:00Z")
        old["assets"][0]["download_count"] = 100
        new["assets"][0]["download_count"] = 7
        new["assets"][1]["download_count"] = 3
        areas = [{"id": "alps", "release": "routing-alps"}, {"id": "tr", "release": "routing-tr"}]
        got = routing_releases.stats([old, new], areas)
        self.assertEqual({"alps": {"published_at": "2026-12-01T00:00:00Z", "downloads": 10}}, got)


class CleanupTest(unittest.TestCase):
    def test_keeps_the_newest_two_and_never_the_fixed_releases(self):
        releases = [rel("routing-alps"), rel("routing-alps-1-1", "2026-10-01T00:00:00Z"),
                    rel("routing-alps-2-1", "2026-11-01T00:00:00Z"), rel("routing-alps-3-1", "2026-12-01T00:00:00Z"),
                    rel("routing-alps-4-1", draft=True), rel("routing-alps-5-1", draft=True),
                    rel("routing-alps-east-1-1", "2026-09-01T00:00:00Z"), rel("routing-data")]
        old, drafts = routing_releases.stale(releases, "alps", keep=2, current="routing-alps-5-1")
        self.assertEqual(["routing-alps-1-1"], old)
        self.assertEqual(["routing-alps-4-1"], drafts)
        with self.assertRaises(SystemExit):
            routing_releases.stale(releases, "alps", keep=0)

    def test_cleanup_deletes_tags_of_old_builds_and_dry_run_deletes_nothing(self):
        gh = FakeGitHub({
            "routing-tr-1-1": {"draft": False, "published_at": "2026-10-01T00:00:00Z",
                               "assets": {"cells.json": {"name": "cells.json", "state": "uploaded", "size": 1}}},
            "routing-tr-2-1": {"draft": False, "published_at": "2026-11-01T00:00:00Z",
                               "assets": {"cells.json": {"name": "cells.json", "state": "uploaded", "size": 1}}},
            "routing-tr-3-1": {"draft": False, "published_at": "2026-12-01T00:00:00Z",
                               "assets": {"cells.json": {"name": "cells.json", "state": "uploaded", "size": 1}}},
            "routing-tr": {"draft": False, "assets": {}},
        })
        routing_releases.cleanup("tr", dry_run=True, run=gh, sleep=quiet, log=quiet)
        self.assertEqual([], gh.commands("release", "delete"))
        routing_releases.cleanup("tr", run=gh, sleep=quiet, log=quiet)
        self.assertEqual([("release", "delete", "routing-tr-1-1", "--cleanup-tag", "-y")],
                         gh.commands("release", "delete"))
        self.assertIn("routing-tr", gh.releases)


if __name__ == "__main__":
    unittest.main()
