import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import release_notes as rn  # noqa: E402

TEMPLATE_BODY = """## For the rider

<!-- What changes for the person on the bike. -->
The music bubble no longer jumps.
Second line.

## Done when

Check it.
"""


class RiderLine(unittest.TestCase):
    def test_heading_form(self):
        self.assertEqual(rn.rider_line(TEMPLATE_BODY), "The music bubble no longer jumps. Second line.")

    def test_inline_form(self):
        self.assertEqual(rn.rider_line("x\n**For the rider:** Faster maps.\n"), "Faster maps.")

    def test_missing_or_empty(self):
        self.assertEqual(rn.rider_line("Closes #1\n\nSome text"), "")
        self.assertEqual(rn.rider_line("## For the rider\n\n<!-- todo -->\n\n## Done when\nx"), "")
        self.assertEqual(rn.rider_line(None), "")

    def test_crlf(self):
        self.assertEqual(rn.rider_line("## For the rider\r\n\r\nHello there\r\n\r\n## Tests"), "Hello there")


class BuildNotes(unittest.TestCase):
    def test_from_pr_list(self):
        pr = [{"title": "Calm bubble", "body": TEMPLATE_BODY}]
        self.assertEqual(rn.build_notes(pr, "Merge pull request #1")[0], "Calm bubble")

    def test_fallback_without_pr(self):
        self.assertEqual(rn.build_notes([], "Direct push"), ("Direct push", ""))
        self.assertEqual(rn.build_notes(None, "Direct push"), ("Direct push", ""))

    def test_banner_prefers_rider_and_is_short(self):
        self.assertEqual(rn.banner_note("Title", "Rider text"), "Rider text")
        self.assertEqual(rn.banner_note("Title", ""), "")
        long = "word " * 100
        out = rn.banner_note("t", long)
        self.assertLessEqual(len(out), rn.MAX_NOTE)
        self.assertTrue(out.endswith("\u2026"))


class Prune(unittest.TestCase):
    TAGS = [
        "v0.1.100", "v0.1.101", "v0.1.99", "v0.1.1000", "routing-europe", "routing-2026-12",
        "v0.1.5-beta", "v1.0.0", "v0.x.1", "v0.1.", "xv0.1.7", "v0.1.7\nv0.1.8",
    ]

    def test_keeps_newest_numerically(self):
        self.assertEqual(rn.select_prune(self.TAGS, 2), ["v0.1.100", "v0.1.99"])

    def test_never_touches_other_tags(self):
        deleted = set(rn.select_prune(self.TAGS, 1))
        self.assertTrue(all(rn.APP_TAG.match(t) for t in deleted))
        self.assertFalse(any(t.startswith("routing-") for t in deleted))
        self.assertNotIn("v1.0.0", deleted)

    def test_prunes_every_beta_minor(self):
        tags = ["v0.1.340", "v0.1.341", "v0.2.342", "v0.2.343", "routing-europe", "v1.0.0", "v0.2.344-beta"]
        self.assertEqual(rn.select_prune(tags, 2), ["v0.1.341", "v0.1.340"])
        self.assertEqual(rn.select_prune(tags, 1), ["v0.2.342", "v0.1.341", "v0.1.340"])
        self.assertEqual(rn.beta_code("v0.2.343"), 343)

    def test_prune_orders_minor_3_after_minor_2_by_minor_then_number(self):
        # v0.3.1 (build 1301) is newer than v0.2.1299 although 1 < 1299: the minor decides first (#872).
        tags = ["v0.2.1298", "v0.2.1299", "v0.3.0", "v0.3.1"]
        self.assertEqual(rn.select_prune(tags, 2), ["v0.2.1299", "v0.2.1298"])
        self.assertEqual(rn.select_prune(tags, 3), ["v0.2.1298"])

    def test_beta_code_reads_the_build_line_from_minor_3(self):
        self.assertEqual(rn.beta_code("v0.2.343"), 343)
        self.assertIsNone(rn.beta_code("v0.3.4"))
        self.assertEqual(rn.beta_code("v0.3.4", "Title\n\n**Which APK**\n\nBuild 1350\n"), 1350)
        self.assertIsNone(rn.beta_code("v0.3.4", "A build 12 note"))

    def test_nothing_to_prune(self):
        self.assertEqual(rn.select_prune(self.TAGS, 50), [])

    def test_keep_must_be_positive(self):
        with self.assertRaises(ValueError):
            rn.select_prune(self.TAGS, 0)


class Promote(unittest.TestCase):
    BETA = {
        "tag_name": "v0.1.340",
        "notes": "Fuel stops show price age.",
        "assets": [{
            "name": "RidePlan-0.1.340-arm64-v8a.apk",
            "browser_download_url": "https://github.com/o/r/releases/download/v0.1.340/RidePlan-0.1.340-arm64-v8a.apk",
            "digest": "sha256:" + "a" * 64,
            "size": 5,
        }],
    }

    def test_manifest_keeps_files_and_checksums_and_gets_its_own_number(self):
        m = rn.promote_manifest(self.BETA, "1.0.0", "o/r")
        self.assertEqual(m["tag_name"], "v1.0.0")
        self.assertEqual(m["version_code"], 340)
        self.assertEqual(m["channel"], "stable")
        self.assertEqual(m["promoted_from"], "v0.1.340")
        a = m["assets"][0]
        self.assertEqual(a["digest"], "sha256:" + "a" * 64)
        self.assertEqual(a["name"], "RidePlan-0.1.340-arm64-v8a.apk")
        self.assertEqual(a["browser_download_url"], "https://github.com/o/r/releases/download/v1.0.0/RidePlan-0.1.340-arm64-v8a.apk")

    def test_explicit_version_code_wins(self):
        m = rn.promote_manifest(dict(self.BETA, version_code=341), "1.0.1", "o/r")
        self.assertEqual(m["version_code"], 341)

    def test_a_beta_version_cannot_be_the_stable_one(self):
        for bad in ("0.1.341", "v1.0.0", "1.0", "x"):
            with self.assertRaises(ValueError):
                rn.promote_manifest(self.BETA, bad, "o/r")

    def test_notes_list_the_betas_since_the_last_stable(self):
        releases = [
            {"tag": "v0.1.338", "body": "Old\n\nAlready in the last Stable."},
            {"tag": "v0.1.339", "body": "Title B\n\nRider line B.\n\n**Which APK to download**"},
            {"tag": "v0.1.340", "body": "Title C\n\n**Which APK to download**"},
            {"tag": "v0.1.341", "body": "Newer than the promoted one."},
            {"tag": "routing-x"},
        ]
        notes = rn.promote_notes(releases, 338, 340, "1.0.0")
        self.assertIn("- Title C", notes)
        self.assertIn("- Rider line B.", notes)
        self.assertNotIn("Already in the last Stable", notes)
        self.assertNotIn("Newer than", notes)
        self.assertLess(notes.index("Title C"), notes.index("Rider line B."))

    def test_stable_tags_are_never_pruned(self):
        tags = ["v0.1.%d" % n for n in range(300, 345)] + ["v1.0.0", "v1.1.0", "v10.2.3"]
        self.assertFalse({"v1.0.0", "v1.1.0", "v10.2.3"} & set(rn.select_prune(tags, 1)))


if __name__ == "__main__":
    unittest.main()
