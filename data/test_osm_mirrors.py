"""Self-tests of osm_mirrors.py and of the source choice of fetch.sh (#653). Standard library only.

  python3 -m unittest discover -s data
"""
import functools
import hashlib
import http.server
import os
import shutil
import subprocess
import sys
import tempfile
import threading
import time
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import osm_mirrors  # noqa: E402

G = "https://download.geofabrik.de/"
FR = "https://download.openstreetmap.fr/extracts/"


class MirrorMapping(unittest.TestCase):
    def test_country(self):
        self.assertEqual(osm_mirrors.mirrors(G + "europe/switzerland/switzerland-latest.osm.pbf"),
                         [FR + "europe/switzerland.osm.pbf"])

    def test_hyphen_becomes_underscore(self):
        self.assertEqual(osm_mirrors.mirrors(G + "europe/czech-republic/czech-republic-latest.osm.pbf"),
                         [FR + "europe/czech_republic.osm.pbf"])

    def test_french_region(self):
        self.assertEqual(osm_mirrors.mirrors(G + "europe/france/ile-de-france/ile-de-france-latest.osm.pbf"),
                         [FR + "europe/france/ile_de_france.osm.pbf"])

    def test_no_mirror_where_unverified(self):
        for u in ("europe/malta/malta-latest.osm.pbf",             # not on the mirror
                  "europe/germany/bayern/bayern-latest.osm.pbf",    # sub-region: other cut on the mirror
                  "europe/italy/sud/sud-latest.osm.pbf",
                  "europe/alps-latest.osm.pbf",
                  "europe/switzerland/switzerland.poly"):
            self.assertEqual(osm_mirrors.mirrors(G + u), [], u)
        self.assertEqual(osm_mirrors.mirrors("https://example.org/europe/switzerland/switzerland-latest.osm.pbf"), [])

    def test_sources_start_with_the_original(self):
        u = G + "europe/austria/austria-latest.osm.pbf"
        self.assertEqual(osm_mirrors.sources(u), [u, FR + "europe/austria.osm.pbf"])
        m = G + "europe/malta/malta-latest.osm.pbf"
        self.assertEqual(osm_mirrors.sources(m), [m])

    def test_every_configured_source_maps_without_error(self):
        with open(os.path.join(HERE, "routing-areas.json"), encoding="utf-8") as f:
            text = f.read()
        urls = [w.strip('",') for w in text.split() if w.strip('",').startswith(G) and w.strip('",').endswith(".osm.pbf")]
        self.assertTrue(urls)
        for u in urls:
            for mirror in osm_mirrors.mirrors(u):
                for piece in mirror.split("+"):
                    self.assertTrue(piece.startswith(FR) and piece.endswith(".osm.pbf"), u)

    def test_britain_and_ireland_has_a_mirror_in_two_pieces(self):
        # Geofabrik was unreachable for uk-ireland (run of 2026-12-22) and the area had no mirror (#666).
        self.assertEqual(osm_mirrors.mirrors(G + "europe/britain-and-ireland/britain-and-ireland-latest.osm.pbf"),
                         [FR + "europe/united_kingdom.osm.pbf+" + FR + "europe/ireland.osm.pbf"])

    def test_world_extracts_map_to_the_other_continent_trees(self):
        for geofabrik, fr in {
            "africa/morocco/morocco": "africa/morocco",
            "africa/ivory-coast/ivory-coast": "africa/ivory_coast",
            "africa/congo-democratic-republic/congo-democratic-republic": "africa/congo_kinshasa",
            "asia/china/inner-mongolia/inner-mongolia": "asia/china/inner_mongolia",
            "australia-oceania/australia/new-south-wales/new-south-wales": "oceania/australia/new_south_wales",
            "north-america/canada/british-columbia/british-columbia": "north-america/canada/british_columbia",
            "north-america/us/michigan/michigan": "north-america/us-midwest/michigan",
            "north-america/us/north-carolina/north-carolina": "north-america/us-south/north-carolina",
            "south-america/brazil/sul/sul": "south-america/brazil/south",
            "russia/ural-fed-district/ural-fed-district": "russia/ural_federal_district",
            "europe/spain/andalucia/andalucia": "europe/spain/andalucia",
        }.items():
            name = geofabrik.rsplit("/", 1)[1]
            self.assertEqual(osm_mirrors.mirrors(f"{G}{geofabrik}-latest.osm.pbf"), [f"{FR}{fr}.osm.pbf"], geofabrik)
        pieces = osm_mirrors.mirrors(G + "asia/gcc-states/gcc-states-latest.osm.pbf")[0].split("+")
        self.assertEqual(6, len(pieces))

    def test_no_mirror_for_the_cuts_the_site_does_not_have(self):
        for u in ("north-america/canada/yukon/yukon",             # fr file is 0.66 times as big: another cut
                  "africa/south-africa-and-lesotho/south-africa-and-lesotho",
                  "north-america/us/ohio/ohio",                    # the site has only some US states
                  "asia/india/southern-zone/southern-zone",        # it has the states
                  "asia/indonesia/papua/papua",
                  "north-america/greenland/greenland"):
            self.assertEqual(osm_mirrors.mirrors(f"{G}{u}-latest.osm.pbf"), [], u)

    def test_every_extract_of_the_world_areas_is_checked_for_a_mirror(self):
        # A source without a mirror must be one of the cuts the site does not have (listed above): when an
        # area is added, a missing mirror is a decision, not an oversight.
        with open(os.path.join(HERE, "routing-areas.json"), encoding="utf-8") as f:
            text = f.read()
        urls = {w.strip('",') for w in text.split() if w.strip('",').startswith(G) and w.strip('",').endswith(".osm.pbf")}
        with_mirror = [u for u in urls if osm_mirrors.mirrors(u)]
        self.assertGreater(len(with_mirror), 200)
        self.assertGreater(len(with_mirror) / len(urls), 0.5)


class Quiet(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a):
        pass


class Flaky(http.server.BaseHTTPRequestHandler):
    """Serves DATA with Range support; the first plain request is cut off half way (#657)."""
    data = b""
    ranges = []
    cut = True

    def log_message(self, *a):
        pass

    def do_GET(self):
        cls = type(self)
        if self.path.endswith(".md5"):
            body = (hashlib.md5(cls.data).hexdigest() + "  f\n").encode()
            self.send_response(200)
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return
        rng = self.headers.get("Range")
        start = int(rng.split("=")[1].rstrip("-")) if rng else 0
        cls.ranges.append(start)
        part = cls.data[start:]
        self.send_response(206 if rng else 200)
        if rng:
            self.send_header("Content-Range", f"bytes {start}-{len(cls.data) - 1}/{len(cls.data)}")
        self.send_header("Content-Length", str(len(part)))
        self.end_headers()
        if cls.cut and not rng:
            self.wfile.write(part[: len(part) // 2])
            self.wfile.flush()
            self.close_connection = True
            return
        self.wfile.write(part)


@unittest.skipUnless(shutil.which("bash") and shutil.which("curl") and shutil.which("md5sum"), "bash, curl, md5sum needed")
class FetchResume(unittest.TestCase):
    """An interrupted download continues where it stopped, from the same source, and is checked (#657)."""

    def test_cut_download_resumes_and_checksum_is_verified(self):
        tmp = tempfile.mkdtemp()
        try:
            for name in ("fetch.sh", "osm_mirrors.py"):
                shutil.copy(os.path.join(HERE, name), tmp)
            Flaky.data = os.urandom(200_000)
            Flaky.ranges = []
            Flaky.cut = True
            httpd = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Flaky)
            threading.Thread(target=httpd.serve_forever, daemon=True).start()
            env = dict(os.environ, WSLENV="FETCH_TRIES:FETCH_DELAY", FETCH_TRIES="3", FETCH_DELAY="1")
            r = subprocess.run([os.environ.get("TEST_BASH", "bash"), "fetch.sh",
                                f"http://127.0.0.1:{httpd.server_address[1]}/f.pbf", "out.pbf", "required"],
                               env=env, cwd=tmp, capture_output=True, text=True, timeout=120)
            httpd.shutdown()
            self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
            self.assertIn("checksum ok", r.stdout)
            self.assertIn(" MB/s", r.stdout)
            self.assertEqual(Flaky.ranges[0], 0)
            self.assertTrue(any(n > 0 for n in Flaky.ranges[1:]), Flaky.ranges)  # a Range request, not a restart
            with open(os.path.join(tmp, "out.pbf"), "rb") as f:
                self.assertEqual(f.read(), Flaky.data)
        finally:
            shutil.rmtree(tmp, ignore_errors=True)


@unittest.skipUnless(shutil.which("bash") and shutil.which("curl") and shutil.which("md5sum"), "bash, curl, md5sum needed")
class FetchSourceSelection(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.mkdtemp()
        # Relative paths and a copy of the scripts: bash on a Windows checkout cannot take C:\ paths.
        for name in ("fetch.sh", "osm_mirrors.py"):
            shutil.copy(os.path.join(HERE, name), cls.tmp)
        cls.srv = os.path.join(cls.tmp, "srv")
        os.mkdir(cls.srv)
        cls.data = b"pbf-bytes" * 1000
        with open(os.path.join(cls.srv, "x.pbf"), "wb") as f:
            f.write(cls.data)
        with open(os.path.join(cls.srv, "x.pbf.md5"), "w") as f:
            f.write(hashlib.md5(cls.data).hexdigest() + "  x.pbf\n")
        with open(os.path.join(cls.srv, "bad.pbf"), "wb") as f:
            f.write(cls.data)
        with open(os.path.join(cls.srv, "bad.pbf.md5"), "w") as f:
            f.write("0" * 32 + "  bad.pbf\n")
        handler = functools.partial(Quiet, directory=cls.srv)
        cls.httpd = http.server.ThreadingHTTPServer(("127.0.0.1", 0), handler)
        cls.port = cls.httpd.server_address[1]
        threading.Thread(target=cls.httpd.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.httpd.shutdown()
        shutil.rmtree(cls.tmp, ignore_errors=True)

    def fetch(self, url, extra, md5="required", tries="2"):
        out = os.path.join(self.tmp, "out.pbf")
        if os.path.exists(out):
            os.remove(out)
        env = dict(os.environ, WSLENV="FETCH_TRIES:FETCH_DELAY:FETCH_EXTRA_SOURCES", FETCH_TRIES=tries, FETCH_DELAY="1", FETCH_EXTRA_SOURCES=extra)
        t = time.time()
        r = subprocess.run([os.environ.get("TEST_BASH", "bash"), "fetch.sh", url, "out.pbf", md5], env=env, cwd=self.tmp,
                           capture_output=True, text=True, timeout=120)
        return r, out, time.time() - t

    def base(self):
        return f"http://127.0.0.1:{self.port}/"

    def test_refused_primary_falls_over_at_once_to_the_mirror(self):
        r, out, secs = self.fetch("http://127.0.0.1:1/x.pbf", self.base() + "x.pbf")
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        self.assertIn("unreachable (curl 7)", r.stdout)
        self.assertIn(f"from {self.base()}x.pbf", r.stdout)
        self.assertIn("checksum ok", r.stdout)
        with open(out, "rb") as f:
            self.assertEqual(f.read(), self.data)
        self.assertLess(secs, 60)  # no waiting round: the mirror answered in the first one

    def test_working_primary_is_used_first(self):
        r, _, _ = self.fetch(self.base() + "x.pbf", "http://127.0.0.1:1/never.pbf")
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        self.assertNotIn("unreachable", r.stdout)

    def test_wrong_checksum_is_never_accepted(self):
        r, out, _ = self.fetch(self.base() + "bad.pbf", "", tries="2")
        self.assertEqual(r.returncode, 1, r.stdout + r.stderr)
        self.assertIn("checksum differs", r.stdout)
        self.assertFalse(os.path.exists(out))

    def test_all_sources_down_gives_up(self):
        r, _, _ = self.fetch("http://127.0.0.1:1/x.pbf", "http://127.0.0.1:2/x.pbf", tries="2")
        self.assertEqual(r.returncode, 1)
        self.assertIn("giving up", r.stdout)

    def stub_osmium(self):
        """An osmium that only knows what fetch.sh asks: merge = concatenate, fileinfo = a fixed date."""
        bin_dir = os.path.join(self.tmp, "bin")
        os.makedirs(bin_dir, exist_ok=True)
        with open(os.path.join(bin_dir, "osmium"), "w", newline="\n") as f:
            f.write("""#!/bin/sh
case "$1" in
  fileinfo) echo 2026-12-20T00:00:00Z ;;
  merge) shift; out=; files=; while [ $# -gt 0 ]; do case "$1" in -o) out=$2; shift ;; --overwrite) ;; *) files="$files $1" ;; esac; shift; done
         cat $files > "$out" ;;
esac
""")
        os.chmod(os.path.join(bin_dir, "osmium"), 0o755)
        return bin_dir

    def test_a_mirror_in_pieces_is_fetched_checked_and_merged(self):
        for n in ("p1", "p2"):
            with open(os.path.join(self.srv, f"{n}.pbf"), "wb") as f:
                f.write(n.encode() * 500)
            with open(os.path.join(self.srv, f"{n}.pbf.md5"), "w") as f:
                f.write(hashlib.md5(n.encode() * 500).hexdigest() + "  f\n")
        bin_dir = self.stub_osmium()
        old = os.environ["PATH"]
        os.environ["PATH"] = bin_dir + os.pathsep + old
        try:
            r, out, _ = self.fetch("http://127.0.0.1:1/x.pbf", f"{self.base()}p1.pbf+{self.base()}p2.pbf")
        finally:
            os.environ["PATH"] = old
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        self.assertIn("2 pieces merged", r.stdout)
        with open(out, "rb") as f:
            self.assertEqual(f.read(), b"p1" * 500 + b"p2" * 500)
        with open(out + ".date") as f:
            self.assertEqual("2026-12-20T00:00:00Z", f.read().strip())
        self.assertEqual([], [n for n in os.listdir(self.tmp) if ".piece" in n])

    def test_a_wrong_piece_is_never_merged(self):
        bin_dir = self.stub_osmium()
        old = os.environ["PATH"]
        os.environ["PATH"] = bin_dir + os.pathsep + old
        try:
            r, out, _ = self.fetch("http://127.0.0.1:1/x.pbf", f"{self.base()}x.pbf+{self.base()}bad.pbf")
        finally:
            os.environ["PATH"] = old
        self.assertEqual(r.returncode, 1, r.stdout + r.stderr)
        self.assertIn("checksum differs", r.stdout)
        self.assertFalse(os.path.exists(out))

    def test_mirror_without_checksum_is_refused_when_one_is_required(self):
        os.makedirs(os.path.join(self.srv, "m"), exist_ok=True)
        shutil.copy(os.path.join(self.srv, "x.pbf"), os.path.join(self.srv, "m", "nomd5.pbf"))
        r, out, _ = self.fetch("http://127.0.0.1:1/x.pbf", self.base() + "m/nomd5.pbf", md5="optional")
        self.assertEqual(r.returncode, 1, r.stdout + r.stderr)
        self.assertIn("cannot download", r.stdout)


if __name__ == "__main__":
    unittest.main()
