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

    def test_stable_notes_are_the_union_of_every_beta_once(self):
        tail = "\n\n**Which APK to download**\n- x"
        releases = [
            {"tag": "v0.2.1300", "body": "3 changes since the last beta\n\n- Rides can be searched.\n- Fuel widget fixed." + tail},
            {"tag": "v0.2.1310", "body": "1 change since the last beta\n\n- fuel widget fixed!\n- Day by day shows progress." + tail},
            {"tag": "v0.2.1320", "body": "Older style\n\nOne paragraph rider note." + tail},
            {"tag": "v0.2.1330", "body": "Newer than the promoted beta\n\n- Must not appear." + tail},
            {"tag": "v0.2.1290", "body": "Already in the last Stable\n\n- Old note." + tail},
        ]
        notes = rn.promote_notes(releases, 1290, 1320, "1.0.0")
        for wanted in ("Rides can be searched.", "Day by day shows progress.", "One paragraph rider note."):
            self.assertIn("- " + wanted, notes)
        self.assertEqual(notes.lower().count("fuel widget fixed"), 1)
        self.assertNotIn("Must not appear", notes)
        self.assertNotIn("Old note", notes)
        self.assertIn("`v0.2.1320`", notes)

    def test_stable_tags_are_never_pruned(self):
        tags = ["v0.1.%d" % n for n in range(300, 345)] + ["v1.0.0", "v1.1.0", "v10.2.3"]
        self.assertFalse({"v1.0.0", "v1.1.0", "v10.2.3"} & set(rn.select_prune(tags, 1)))

def _rel(tag, pre=True, draft=False, name=""):
    return {"tagName": tag, "isPrerelease": pre, "isDraft": draft, "name": name}


def _kt(*codes):
    return "class WhatsNewRelease(val code: Int)\n" + "".join(" WhatsNewRelease(\n  %d,\n  x),\n" % c for c in codes)


class DailyTrainTests(unittest.TestCase):
    REL = [_rel("v0.2.1300"), _rel("v0.2.1290"), _rel("v1.0.0", pre=False), _rel("routing-x", pre=False)]

    def test_first_beta_always_publishes(self):
        self.assertTrue(rn.beta_gate("", _kt(5), [], [], [])["publish"])

    def test_no_new_commit_never_publishes(self):
        self.assertFalse(rn.beta_gate(_kt(1), _kt(1, 2), self.REL, [], [])["publish"])

    def test_new_whats_new_entry_in_the_diff_publishes(self):
        self.assertTrue(rn.beta_gate(_kt(1), _kt(1, 2), self.REL, [], ["a"])["publish"])

    def test_old_entries_do_not_publish_whatever_their_code(self):
        # A code above the last tag that was already there at that tag changes nothing.
        self.assertFalse(rn.beta_gate(_kt(1, 1400), _kt(1, 1400), self.REL, [], ["a"])["publish"])

    def test_fix_pr_since_last_tag_publishes(self):
        prs = [{"number": 7, "mergeCommit": {"oid": "a"}}]
        gate = rn.beta_gate(_kt(1), _kt(1), self.REL, prs, ["a", "b"])
        self.assertTrue(gate["publish"])
        self.assertIn("#7", gate["reason"])

    def test_fix_pr_older_than_last_tag_is_ignored(self):
        prs = [{"number": 7, "mergeCommit": {"oid": "old"}}]
        self.assertFalse(rn.beta_gate(_kt(1), _kt(1), self.REL, prs, ["a"])["publish"])

    def test_entries_are_counted_from_the_kotlin_table(self):
        self.assertEqual(rn.whats_new_added(_kt(1299), _kt(1299, 1303)), 1)
        self.assertEqual(rn.whats_new_added("", ""), 0)

    def test_drafts_are_not_published_betas(self):
        rels = [_rel("v0.2.1300"), _rel("v0.2.1400", draft=True)]
        self.assertEqual(rn.last_beta_tag(rels), "v0.2.1300")
        self.assertFalse(rn.beta_gate(_kt(1), _kt(1, 2), [_rel("v0.2.1400", draft=True)], [], ["a"])["last_tag"])

    def test_bridge_ends_once_a_bridge_build_is_published(self):
        bridge = _rel("v0.2.1310", pre=False, name="RidePlan 0.2.1310 (beta, bridge)")
        old = [bridge, _rel("v0.2.1300", pre=False)]
        self.assertFalse(rn.beta_gate(_kt(1), _kt(1, 2), old, [], ["a"])["bridge"])
        # A bridge that is still a draft does not count.
        draft = [_rel("v0.2.1310", pre=False, draft=True, name="RidePlan (beta, bridge)"), _rel("v0.2.1300", pre=False)]
        self.assertTrue(rn.beta_gate(_kt(1), _kt(1, 2), draft, [], ["a"])["bridge"])

    def test_release_fix_pr_without_rider_line_adds_no_text(self):
        prs = [
            {"number": 1, "title": "Fix crash on resume", "body": "", "mergeCommit": {"oid": "a"}, "labels": [{"name": "release:fix"}]},
            {"number": 2, "title": "CI tweak", "body": "", "mergeCommit": {"oid": "b"}, "labels": []},
        ]
        notes = rn.train_notes(prs, ["a", "b"])
        self.assertEqual(notes["riders"], [])
        self.assertEqual(notes["banner"], "")
        self.assertEqual(notes["title"], "2 changes since the last beta")

    def test_ci_requires_the_rider_line_on_a_release_fix_pr(self):
        def ev(body, *labels):
            return {"pull_request": {"body": body, "labels": [{"name": n} for n in labels]}}
        self.assertTrue(rn.check_fix_pr(ev("", "release:fix")))
        self.assertTrue(rn.check_fix_pr(ev("## For the rider\n\n<!-- What changes. -->\n\n## Done", "release:fix")))
        self.assertFalse(rn.check_fix_pr(ev("## For the rider\nFixes the crash.", "release:fix")))
        self.assertFalse(rn.check_fix_pr(ev("", "bug")))
        self.assertFalse(rn.check_fix_pr({}))

    def test_generated_title_is_not_a_rider_note(self):
        self.assertEqual(rn.beta_rider_lines("2 changes since the last beta\n\n**Which APK to download**"), [])
        self.assertEqual(rn.beta_rider_lines("1 change since the last beta"), [])
        self.assertEqual(rn.beta_rider_lines("Fix crash\n\n**Which APK to download**"), ["Fix crash"])

    def test_bridge_until_a_prerelease_beta_exists(self):
        old = [_rel("v0.2.1300", pre=False), _rel("v0.2.1290", pre=False)]
        self.assertTrue(rn.beta_gate(_kt(1), _kt(1, 2), old, [], ["a"])["bridge"])
        self.assertFalse(rn.beta_gate(_kt(1), _kt(1, 2), self.REL, [], ["a"])["bridge"])

    def test_train_notes_join_the_rider_lines_of_the_new_prs(self):
        prs = [
            {"number": 9, "title": "B", "body": "## For the rider\nSecond thing", "mergeCommit": {"oid": "b"}},
            {"number": 8, "title": "A", "body": "For the rider: First thing.", "mergeCommit": {"oid": "a"}},
            {"number": 7, "title": "Old", "body": "For the rider: Old news.", "mergeCommit": {"oid": "old"}},
            {"number": 10, "title": "Dev only", "body": "", "mergeCommit": {"oid": "c"}},
        ]
        notes = rn.train_notes(prs, ["a", "b", "c"])
        self.assertEqual(notes["title"], "3 changes since the last beta")
        self.assertEqual(notes["rider"], "First thing. Second thing.")
        self.assertNotIn("Old", notes["banner"])


class StableCheckTests(unittest.TestCase):
    NOW = "2026-12-31T12:00:00Z"
    RELEASES = [
        {"tagName": "v0.2.1310", "isPrerelease": True, "publishedAt": "2026-12-30T08:00:00Z"},
        {"tagName": "v0.2.1300", "isPrerelease": True, "publishedAt": "2026-12-24T08:00:00Z"},
        {"tagName": "v1.0.0", "isPrerelease": False, "publishedAt": "2026-12-01T08:00:00Z"},
    ]

    def test_default_is_seven_days(self):
        self.assertEqual(rn.STABLE_AFTER_DAYS, 7)

    def test_old_beta_without_p1_is_eligible(self):
        self.assertTrue(rn.stable_eligibility("v0.2.1300", self.RELEASES, [], self.NOW)[0])

    def test_young_beta_is_not(self):
        self.assertFalse(rn.stable_eligibility("v0.2.1310", self.RELEASES, [], self.NOW)[0])

    def test_open_p1_bug_blocks(self):
        ok, reason = rn.stable_eligibility("v0.2.1300", self.RELEASES, [{"number": 5}], self.NOW)
        self.assertFalse(ok)
        self.assertIn("#5", reason)

    def test_drafts_and_missing_dates_are_never_eligible(self):
        rels = [
            {"tagName": "v0.2.1400", "isPrerelease": True, "isDraft": True, "publishedAt": "2026-12-01T08:00:00Z"},
            {"tagName": "v0.2.1390", "isPrerelease": True, "isDraft": False, "publishedAt": None},
            {"tagName": "v0.2.1380", "isPrerelease": True, "isDraft": False, "publishedAt": ""},
        ]
        for tag in ("v0.2.1400", "v0.2.1390", "v0.2.1380"):
            self.assertFalse(rn.stable_eligibility(tag, rels, [], self.NOW)[0])
        self.assertIsNone(rn.newest_eligible(rels, [], self.NOW))

    def test_stable_or_unknown_tag_is_not_a_beta(self):
        self.assertFalse(rn.stable_eligibility("v1.0.0", self.RELEASES, [], self.NOW)[0])
        self.assertFalse(rn.stable_eligibility("v0.2.9", self.RELEASES, [], self.NOW)[0])

    def test_newest_eligible_skips_young_betas(self):
        self.assertEqual(rn.newest_eligible(self.RELEASES, [], self.NOW), "v0.2.1300")
        self.assertIsNone(rn.newest_eligible(self.RELEASES, [{"number": 1}], self.NOW))


if __name__ == "__main__":
    unittest.main()
