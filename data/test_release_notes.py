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
        self.assertEqual(rn.banner_note("Title", ""), "Title")
        long = "word " * 100
        out = rn.banner_note("t", long)
        self.assertLessEqual(len(out), rn.MAX_NOTE)
        self.assertTrue(out.endswith("\u2026"))


class Prune(unittest.TestCase):
    TAGS = [
        "v0.1.100", "v0.1.101", "v0.1.99", "v0.1.1000", "routing-europe", "routing-2026-12",
        "v0.1.5-beta", "v0.2.1", "v1.0.0", "v0.1.", "xv0.1.7", "v0.1.7\nv0.1.8",
    ]

    def test_keeps_newest_numerically(self):
        self.assertEqual(rn.select_prune(self.TAGS, 2), ["v0.1.100", "v0.1.99"])

    def test_never_touches_other_tags(self):
        deleted = set(rn.select_prune(self.TAGS, 1))
        self.assertTrue(all(rn.APP_TAG.match(t) for t in deleted))
        self.assertFalse(any(t.startswith("routing-") for t in deleted))
        self.assertNotIn("v0.2.1", deleted)

    def test_nothing_to_prune(self):
        self.assertEqual(rn.select_prune(self.TAGS, 50), [])

    def test_keep_must_be_positive(self):
        with self.assertRaises(ValueError):
            rn.select_prune(self.TAGS, 0)


if __name__ == "__main__":
    unittest.main()
