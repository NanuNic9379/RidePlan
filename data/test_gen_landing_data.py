"""The landing page shows the version people read, not the tag (#872)."""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
import gen_landing_data as g  # noqa: E402


class ReleaseVersionTest(unittest.TestCase):
    def test_version_comes_from_the_arm64_apk_name(self):
        assets = [{"name": "SHA256SUMS.txt"}, {"name": "RidePlan-0.3.0-arm64-v8a.apk"}, {"name": "RidePlan-0.3.0-x86_64.apk"}]
        self.assertEqual(g.release_version("v0.3.1297", assets), "0.3.0")

    def test_old_release_where_the_tag_is_the_version(self):
        self.assertEqual(g.release_version("v0.2.1290", [{"name": "RidePlan-0.2.1290-arm64-v8a.apk"}]), "0.2.1290")

    def test_falls_back_to_the_tag(self):
        self.assertEqual(g.release_version("v1.0.0", []), "1.0.0")
        self.assertEqual(g.release_version("v0.3.1297", [{"name": "evil-arm64-v8a.apk"}]), "0.3.1297")


if __name__ == "__main__":
    unittest.main()
