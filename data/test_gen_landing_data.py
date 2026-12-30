"""The landing page shows the version people read, not the tag (#872), of the newest app release."""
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


def entry(tag, published, prerelease=True, draft=False):
    return {"tagName": tag, "publishedAt": published, "isPrerelease": prerelease, "isDraft": draft}


class NewestReleaseTest(unittest.TestCase):
    def pick(self, releases, without_arm64=()):
        def view(tag):
            arch = "x86_64" if tag in without_arm64 else "arm64-v8a"
            name = f"RidePlan-{tag[1:]}-{arch}.apk"
            return {"tagName": tag, "assets": [{"name": name, "url": f"https://example.invalid/{name}"}]}

        chosen = g.newest_release(releases, view)
        return chosen and chosen["tagName"]

    def test_a_newer_beta_wins_over_the_stable_github_calls_latest(self):
        releases = [entry("v0.4.1443", "2026-12-24T19:25:12Z", prerelease=False),
                    entry("v0.5.1830", "2026-12-30T12:54:20Z")]
        self.assertEqual(self.pick(releases), "v0.5.1830")

    def test_a_newer_stable_wins_by_being_newer(self):
        releases = [entry("v0.5.1830", "2026-12-30T12:54:20Z"),
                    entry("v1.0.1900", "2027-01-10T08:00:00Z", prerelease=False)]
        self.assertEqual(self.pick(releases), "v1.0.1900")

    def test_drafts_data_releases_and_releases_without_arm64_are_skipped(self):
        releases = [entry("routing-it-52335848782-1", "2027-03-01T00:00:00Z"),
                    entry("v0.5.3", "2027-02-01T00:00:00Z", draft=True),
                    entry("v0.5.2", "2027-01-01T00:00:00Z"),
                    entry("v0.5.1", "2026-12-01T00:00:00Z")]
        self.assertEqual(self.pick(releases, without_arm64={"v0.5.2"}), "v0.5.1")

    def test_nothing_usable(self):
        self.assertIsNone(self.pick([]))
        self.assertIsNone(self.pick([entry("v0.5.1", "2026-12-01T00:00:00Z")], without_arm64={"v0.5.1"}))


if __name__ == "__main__":
    unittest.main()
