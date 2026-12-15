"""Tests of data/prices.py (#436): parsing the sources, merging and validating. Standard library only."""
import io
import os
import sys
import unittest
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import prices  # noqa: E402


def mimit_csv(n=1200, price="1.899"):
    lines = ["Estrazione del 2026-12-06", "idImpianto|descCarburante|prezzo|isSelf|dtComu"]
    for i in range(n):
        lines.append("%d|Benzina|%s|1|05/12/2026 11:45:26" % (i, price))
        lines.append("%d|Benzina|2.300|0|05/12/2026 11:45:26" % i)  # served: ignored
        lines.append("%d|Gasolio|1.800|1|05/12/2026 11:45:26" % i)  # diesel: ignored
    return "\n".join(lines)


def bulletin_xlsx(rows, header="Euro-super 95  (I)", unit="1000 l", day="46356"):
    """A minimal .xlsx like the bulletin's: inline numbers, strings in sharedStrings.xml."""
    strings = []

    def s(text):
        strings.append(text)
        return '<c r="%s" t="s"><v>%d</v></c>'

    cells = []
    cells.append('<row r="1">%s%s</row>' % (s("in EUR") % ("A1", 0), s(header) % ("B1", 1)))
    cells.append('<row r="2"><c r="A2"><v>%s</v></c>%s</row>' % (day, s(unit) % ("B2", 2)))
    for i, (country, value) in enumerate(rows, start=3):
        idx = len(strings)
        strings.append(country)
        cells.append('<row r="%d"><c r="A%d" t="s"><v>%d</v></c><c r="B%d"><v>%s</v></c></row>' % (i, i, idx, i, value))
    ns = 'xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"'
    sheet = '<worksheet %s><sheetData>%s</sheetData></worksheet>' % (ns, "".join(cells))
    shared = '<sst %s>%s</sst>' % (ns, "".join("<si><t>%s</t></si>" % t for t in strings))
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        z.writestr("xl/worksheets/sheet1.xml", sheet)
        z.writestr("xl/sharedStrings.xml", shared)
    return buf.getvalue()


EU = [("Austria", "1531"), ("Belgium", "1680.78"), ("Croatia", "1585.17"), ("France", "1959.35"),
      ("Germany", "1927"), ("Italy", "1927.6"), ("Spain", "1497.17"), ("Portugal", "1823"),
      ("Slovenia", "1434.6"), ("Greece", "1885"), ("Poland", "1275.7"),
      ("CE/EC/EG EUR27_2020 (IV)", "1745.39")]

TOLLS = {"IT": {"perKm": 0.08, "currency": "EUR", "date": "2026-12", "source": "approximate"}}


class MimitTest(unittest.TestCase):
    def test_median_of_self_service_petrol(self):
        self.assertEqual(("2026-12-06", 1.899), prices.parse_mimit(mimit_csv()))

    def test_partial_export_is_refused(self):
        with self.assertRaises(ValueError):
            prices.parse_mimit(mimit_csv(n=10))

    def test_missing_date_is_refused(self):
        with self.assertRaises(ValueError):
            prices.parse_mimit(mimit_csv().split("\n", 1)[1])

    def test_prices_out_of_range_are_dropped(self):
        with self.assertRaises(ValueError):
            prices.parse_mimit(mimit_csv(price="1899"))


class BulletinTest(unittest.TestCase):
    def test_petrol_per_litre_by_country(self):
        date, by_country = prices.parse_bulletin(bulletin_xlsx(EU))
        self.assertEqual("2026-11-30", date)
        self.assertEqual(1.531, by_country["AT"])
        self.assertEqual(1.928, by_country["IT"])
        self.assertNotIn("CE/EC/EG EUR27_2020 (IV)", by_country)
        self.assertEqual(11, len(by_country))

    def test_other_unit_is_refused(self):
        with self.assertRaises(ValueError):
            prices.parse_bulletin(bulletin_xlsx(EU, unit="t"))

    def test_missing_petrol_column_is_refused(self):
        with self.assertRaises(ValueError):
            prices.parse_bulletin(bulletin_xlsx(EU, header="Gas oil"))


class BuildTest(unittest.TestCase):
    def test_mimit_wins_for_italy(self):
        doc = prices.build("2026-12-08", ("2026-12-06", 1.899), ("2026-11-30", {"IT": 1.928, "FR": 1.959}), TOLLS)
        self.assertEqual({"petrol": 1.899, "date": "2026-12-06", "source": "mimit"}, doc["fuel"]["IT"])
        self.assertEqual("eu-oil-bulletin", doc["fuel"]["FR"]["source"])
        self.assertEqual(1, doc["schema"])
        self.assertEqual(TOLLS, doc["tolls"])

    def test_missing_source_keeps_previous_prices(self):
        previous = prices.build("2026-12-07", ("2026-12-05", 1.9), ("2026-11-30", {"FR": 1.959}), TOLLS)
        doc = prices.build("2026-12-08", None, ("2026-12-07", {"FR": 1.95, "IT": 1.93}), TOLLS, previous)
        # The previous MIMIT price is older than the new bulletin: the bulletin wins.
        self.assertEqual("eu-oil-bulletin", doc["fuel"]["IT"]["source"])
        doc = prices.build("2026-12-08", None, None, TOLLS, previous)
        self.assertEqual(previous["fuel"], doc["fuel"])

    def test_without_fuel_nothing_is_built(self):
        with self.assertRaises(ValueError):
            prices.build("2026-12-08", None, None, TOLLS)

    def test_bad_toll_rate_is_refused(self):
        bad = {"IT": dict(TOLLS["IT"], perKm=8)}
        with self.assertRaises(ValueError):
            prices.build("2026-12-08", ("2026-12-06", 1.899), None, bad)

    def test_committed_toll_rates_are_valid(self):
        doc = prices.build("2026-12-08", ("2026-12-06", 1.899), None)
        self.assertIn("IT", doc["tolls"])
        self.assertEqual([], prices.validate(doc))

    def test_app_downloads_from_the_branch_the_workflow_publishes(self):
        root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
        with open(os.path.join(root, ".github", "workflows", "prices.yml"), encoding="utf-8") as f:
            workflow = f.read()
        kotlin = os.path.join(root, "androidApp", "src", "main", "kotlin", "io", "github", "nanunic9379", "rideplan", "PriceDownloads.kt")
        with open(kotlin, encoding="utf-8") as f:
            app = f.read()
        url = "https://raw.githubusercontent.com/NanuNic9379/RidePlan/prices-data/prices.json"
        self.assertIn(url, app)
        self.assertIn("prices-data", workflow)
        # Releases are immutable here: nothing may upload prices.json to one again.
        self.assertNotIn("gh release upload", workflow)


if __name__ == "__main__":
    unittest.main()
