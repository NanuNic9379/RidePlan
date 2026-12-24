"""Tests for scripts/check_reflection_classes.py (#921)."""
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "scripts"))
import check_reflection_classes as crc  # noqa: E402

WORKER = "(Landroid/content/Context;Landroidx/work/WorkerParameters;)V"


class DiscoverTest(unittest.TestCase):
    def test_finds_every_kind_in_a_scratch_tree(self):
        with tempfile.TemporaryDirectory() as tmp:
            (Path(tmp) / "A.kt").write_text(
                "package a.b\n"
                "class One : ActionCallback {\n}\n"
                "class Two(context: Context, p: WorkerParameters) : CoroutineWorker(context, p) {\n}\n"
                "class Three : GlanceAppWidgetReceiver() {\n}\n"
                "class Plain : Runnable {\n}\n",
                encoding="utf-8",
            )
            self.assertEqual(
                crc.discover(Path(tmp)),
                [("a.b.One", "()V"), ("a.b.Two", WORKER), ("a.b.Three", "()V")],
            )

    def test_real_sources_cover_the_widget_callbacks(self):
        names = {n for n, _ in crc.discover()}
        for expected in ("FilledUpAction", "UndoFilledUpAction", "RidePlanWidgetReceiver", "UndoExpiryWorker"):
            self.assertIn("io.github.nanunic9379.rideplan.widget." + expected, names)

    def test_every_action_callback_in_the_source_is_found(self):
        # Independent of the declaration regex: any file mentioning ActionCallback as a supertype must yield a class.
        found = {n.rsplit(".", 1)[1] for n, _ in crc.discover()}
        for path in crc.SOURCES.rglob("*.kt"):
            for line in path.read_text(encoding="utf-8").splitlines():
                if line.lstrip().startswith("class ") and "ActionCallback" in line:
                    self.assertIn(line.split()[1].split("(")[0], found)


class CheckTest(unittest.TestCase):
    def run_check(self, dex):
        with mock.patch.object(crc.zipfile, "ZipFile") as z, mock.patch.object(crc, "dex_constructors", return_value=dex):
            z.return_value.__enter__.return_value.namelist.return_value = ["classes.dex"]
            z.return_value.__enter__.return_value.read.return_value = b""
            return crc.check("x.apk", [("p.Cb", "()V")])

    def test_passes_when_the_constructor_survives(self):
        self.assertEqual(self.run_check({"Lp/Cb;": {"()V"}}), [])

    def test_fails_when_the_constructor_was_removed(self):
        problems = self.run_check({"Lp/Cb;": set()})
        self.assertEqual(len(problems), 1)
        self.assertIn("constructor", problems[0])

    def test_fails_when_the_class_is_gone(self):
        self.assertIn("missing", self.run_check({})[0])


if __name__ == "__main__":
    unittest.main()
