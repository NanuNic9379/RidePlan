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
                self.assertTrue(mirror.startswith(FR), u)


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

    def test_mirror_without_checksum_is_refused_when_one_is_required(self):
        os.makedirs(os.path.join(self.srv, "m"), exist_ok=True)
        shutil.copy(os.path.join(self.srv, "x.pbf"), os.path.join(self.srv, "m", "nomd5.pbf"))
        r, out, _ = self.fetch("http://127.0.0.1:1/x.pbf", self.base() + "m/nomd5.pbf", md5="optional")
        self.assertEqual(r.returncode, 1, r.stdout + r.stderr)
        self.assertIn("cannot download", r.stdout)


if __name__ == "__main__":
    unittest.main()
