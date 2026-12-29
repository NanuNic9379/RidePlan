"""Tests of data/prices.py (#436): parsing the sources, merging and validating. Standard library only."""
import datetime
import io
import json
import os
import shutil
import tempfile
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


def station_prices(rows, date="2026-12-21"):
    """rows: (id, self flag, price, "dd/mm/yyyy")."""
    lines = ["Estrazione del " + date, "idImpianto|descCarburante|prezzo|isSelf|dtComu"]
    for sid, is_self, price, when in rows:
        lines.append("%d|Benzina|%s|%d|%s 20:00:06" % (sid, price, is_self, when))
        lines.append("%d|Gasolio|1.700|%d|%s 20:00:06" % (sid, is_self, when))  # diesel: ignored
    return "\n".join(lines)


def registry(rows):
    """rows: (id, brand, lat, lon)."""
    lines = ["Estrazione del 2026-12-21",
             "idImpianto|Gestore|Bandiera|Tipo Impianto|Nome Impianto|Indirizzo|Comune|Provincia|Latitudine|Longitudine"]
    for sid, brand, lat, lon in rows:
        lines.append("%d|G|%s|Stradale|N\tx|Via 1|Roma|RM|%s|%s" % (sid, brand, lat, lon))
    return "\n".join(lines)


ROWS = [(1, 1, "1.789", "21/12/2026"), (2, 1, "1.899", "19/12/2026"), (3, 1, "1.849", "10/12/2026"),
        (4, 0, "1.999", "21/12/2026"),    # served only: left out
        (5, 1, "1.700", "01/12/2026"),    # 20 days old: left out
        (6, 1, "18.99", "21/12/2026"),    # out of range
        (7, 1, "1.999", "21/12/2026"),    # no position in the registry
        (8, 1, "0.999", "21/12/2026"),    # typing error: far from the median
        (9, 1, "1.869", "21/12/2026")]    # outside Italy in the registry
REGISTRY = [(1, "Q8", "43.31", "10.52"), (2, "Eni", "43.3100001", "10.5200001"), (3, "Q8", "45.46", "9.19"),
            (4, "Eni", "43.0", "11.0"), (5, "Eni", "43.0", "11.0"), (6, "Eni", "43.0", "11.0"),
            (8, "Eni", "43.0", "11.0"), (9, "Eni", "0", "0")]


class StationsTest(unittest.TestCase):
    def build(self, **kw):
        return prices.build_stations(station_prices(ROWS), registry(REGISTRY), "2026-12-22", min_stations=1, **kw)

    def test_self_service_petrol_of_priced_stations_with_a_position(self):
        docs, index = self.build()
        self.assertEqual({"43_10", "45_9"}, set(docs))
        self.assertEqual({"43_10": 2, "45_9": 1}, index["tiles"])
        tile = docs["43_10"]
        self.assertEqual(["Q8", "Eni"], tile["brands"])
        # id, lat and lon offsets in 1e-5 degrees inside the tile, price in 0.001 EUR, days old, brand.
        self.assertEqual([[1, 31000, 52000, 1789, 0, 0], [2, 31000, 52000, 1899, 2, 1]], tile["stations"])
        self.assertEqual("2026-12-21", tile["extracted"])
        self.assertEqual([[3, 46000, 19000, 1849, 11, 0]], docs["45_9"]["stations"])

    def test_attribution_and_changes_are_in_the_index(self):
        _, index = self.build()
        self.assertEqual("IODL 2.0", index["sources"]["mimit"]["licence"])
        self.assertIn("IODL 2.0", index["attribution"])
        self.assertEqual("2026-12-22", index["generated"])
        self.assertEqual([], prices.validate_station_index(index))

    def test_latest_price_of_a_station_wins(self):
        rows = ROWS + [(1, 1, "1.759", "20/12/2026"), (1, 1, "1.700", "01/11/2026")]
        docs, _ = prices.build_stations(station_prices(rows), registry(REGISTRY), min_stations=1)
        self.assertEqual(1789, docs["43_10"]["stations"][0][3])

    def test_partial_export_is_refused(self):
        with self.assertRaises(ValueError):
            prices.build_stations(station_prices(ROWS), registry(REGISTRY))

    def test_missing_date_or_columns_are_refused(self):
        with self.assertRaises(ValueError):
            prices.build_stations(station_prices(ROWS).split("\n", 1)[1], registry(REGISTRY), min_stations=1)
        with self.assertRaises(ValueError):
            prices.build_stations(station_prices(ROWS), registry(REGISTRY).replace("Latitudine", "Lat"), min_stations=1)

    def test_tile_validation_catches_bad_rows(self):
        docs, _ = self.build()
        tile = json.loads(json.dumps(docs["43_10"]))
        self.assertEqual([], prices.validate_station_tile(tile))
        bad = dict(tile, stations=[[1, 31000, 52000, 99999, 0, 0]])
        self.assertTrue(prices.validate_station_tile(bad))
        bad = dict(tile, stations=[[1, 31000, 52000, 1789, 15, 0]])
        self.assertTrue(prices.validate_station_tile(bad))
        bad = dict(tile, stations=[[1, 31000, 52000, 1789, 0, 5]])
        self.assertTrue(prices.validate_station_tile(bad))
        bad = dict(tile, stations=[[1, 31000, 52000, 1789, 0, 0], [1, 31000, 52000, 1789, 0, 0]])
        self.assertTrue(prices.validate_station_tile(bad))
        self.assertTrue(prices.validate_station_tile(dict(tile, schema=2)))

    def test_written_files_are_compact_and_complete(self):
        docs, index = self.build()
        d = tempfile.mkdtemp()
        try:
            prices.write_stations(d, docs, index)
            self.assertEqual({"index.json", "43_10.json", "45_9.json"}, set(os.listdir(os.path.join(d, "it"))))
            with open(os.path.join(d, "it", "43_10.json"), encoding="utf-8") as f:
                text = f.read()
            self.assertNotIn(" ", text.replace("Q8", "").replace("Eni", ""))
            self.assertEqual(docs["43_10"], json.loads(text))
        finally:
            shutil.rmtree(d)

    def test_tile_key_is_the_floor_of_the_degrees(self):
        self.assertEqual("43_10", prices.tile_key(4399999, 1000000))
        self.assertEqual("44_10", prices.tile_key(4400000, 1099999))


def fr_feed(pdvs, zipped=True):
    """A small prix-carburants instant feed: pdvs = [(id, lat, lon, [(name, price, "maj")])]."""
    out = ['<?xml version="1.0" encoding="ISO-8859-1" standalone="yes"?>', "<pdv_liste>"]
    for sid, lat, lon, fuels in pdvs:
        out.append('<pdv id="%s" latitude="%s" longitude="%s" cp="75001" pop="R"><adresse>1 rue \xe9t\xe9</adresse>'
                   "<services><service>Wifi</service></services>" % (sid, lat, lon))
        out.extend('<prix nom="%s" id="5" maj="%s" valeur="%s"/>' % (n, maj, v) for n, v, maj in fuels)
        out.append("</pdv>")
    out.append("</pdv_liste>")
    xml = "\n".join(out).encode("iso-8859-1")
    if not zipped:
        return xml
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        z.writestr("PrixCarburants_instantane.xml", xml)
    return buf.getvalue()


FR = [
    (1, "4818763", "330400", [("Gazole", "1.499", "2026-12-21 10:00:00"), ("E10", "1.889", "2026-12-21 09:34:31"),
                              ("SP95", "1.939", "2026-12-22 08:00:00")]),
    (2, "4357200.5", "701600", [("SP95", "1.959", "2026-12-12 09:00:00")]),  # only SP95, decimals in the position
    (3, "4462300", "-78700", [("E10", "1.849", "2026-12-20 12:00:00")]),  # west of Greenwich: negative tile
    (4, "4818763", "330400", [("Gazole", "1.700", "2026-12-21 10:00:00")]),  # no petrol: left out
    (5, "4818763", "330400", [("E10", "1.700", "2026-11-01 10:00:00")]),  # too old
    (6, "0", "0", [("E10", "1.700", "2026-12-21 10:00:00")]),  # no position
    (7, "4818763", "330400", [("E10", "9.999", "2026-12-21 10:00:00")]),  # not a price
]


class FranceTest(unittest.TestCase):
    def build(self, feed=None):
        return prices.build_stations_fr(feed or fr_feed(FR), "2026-12-23", min_stations=1)

    def test_cheapest_95_petrol_of_each_station(self):
        docs, index = self.build()
        self.assertEqual({"48_3", "43_7", "44_-1"}, set(docs))
        self.assertEqual({"48_3": 1, "43_7": 1, "44_-1": 1}, index["tiles"])
        # E10 when there is one (cheaper than SP95 here), no self-service flag and no brand in the feed.
        self.assertEqual([[1, 18763, 30400, 1889, 1, 0]], docs["48_3"]["stations"])
        self.assertEqual([""], docs["48_3"]["brands"])
        # SP95 when the station has no E10; the fraction of the position is rounded.
        self.assertEqual([2, 57200, 1600, 1959, 10, 0], docs["43_7"]["stations"][0])
        # West of Greenwich the offset stays inside the tile: lon = -1 + 21300/100000.
        self.assertEqual([[3, 62300, 21300, 1849, 2, 0]], docs["44_-1"]["stations"])

    def test_same_format_as_italy_with_country_and_attribution(self):
        docs, index = self.build()
        self.assertEqual("FR", index["country"])
        self.assertEqual("FR", docs["48_3"]["country"])
        self.assertEqual("prix-carburants", docs["48_3"]["source"])
        self.assertEqual("2026-12-22", index["extracted"])  # the latest price date of the feed
        self.assertEqual("2026-12-23", index["generated"])
        self.assertEqual("Licence Ouverte 2.0", index["sources"]["prix-carburants"]["licence"])
        self.assertIn("Licence Ouverte 2.0", index["attribution"])
        self.assertEqual([], prices.validate_station_index(index))
        for doc in docs.values():
            self.assertEqual([], prices.validate_station_tile(doc))
        # The Italy files are unchanged: same keys, "IT" and the MIMIT source.
        it_docs, it_index = prices.build_stations(station_prices(ROWS), registry(REGISTRY), min_stations=1)
        self.assertEqual(set(index), set(it_index))
        self.assertEqual(set(docs["48_3"]), set(it_docs["43_10"]))
        self.assertEqual("IT", it_index["country"])

    def test_bare_xml_is_accepted(self):
        docs, _ = self.build(fr_feed(FR, zipped=False))
        self.assertEqual(3, len(docs))

    def test_bad_feeds_are_refused(self):
        with self.assertRaises(ValueError):
            prices.build_stations_fr(fr_feed(FR), "2026-12-23")  # partial: far below the minimum
        with self.assertRaises(ValueError):
            prices.parse_prix_carburants(b"<html/>")
        with self.assertRaises(ValueError):
            prices.parse_prix_carburants(b"not xml")
        with self.assertRaises(ValueError):
            prices.parse_prix_carburants(fr_feed([(1, "4818763", "330400", [("Gazole", "1.5", "2026-12-21 10:00:00")])]))

    def test_written_into_its_own_folder(self):
        docs, index = self.build()
        d = tempfile.mkdtemp()
        try:
            prices.write_stations(d, docs, index)
            self.assertEqual({"index.json", "48_3.json", "43_7.json", "44_-1.json"}, set(os.listdir(os.path.join(d, "fr"))))
            self.assertFalse(os.path.exists(os.path.join(d, "it")))
        finally:
            shutil.rmtree(d)


class SpainTest(unittest.TestCase):
    SAMPLE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "fixtures", "miteco_sample.json")

    def sample(self):
        with open(self.SAMPLE, "rb") as f:
            return f.read()

    def build(self):
        return prices.build_stations_es(self.sample(), "2026-12-25", min_stations=1)

    def test_cheapest_95_petrol_of_each_station(self):
        docs, index = self.build()
        self.assertEqual({"38_-2", "41_2", "28_-17"}, set(docs))
        # E5 when there is no E10; west of Greenwich the offset stays inside the tile.
        self.assertEqual([[4617, 95319, 50444, 1539, 0, 0]], docs["38_-2"]["stations"])
        self.assertEqual([[200, 46800, 74600, 1419, 0, 0]], docs["28_-17"]["stations"])
        # E10 when there is one (cheaper than E5 here); brand tidied.
        self.assertEqual([[100, 38000, 17000, 1579, 0, 0]], docs["41_2"]["stations"])
        self.assertEqual(["Bp Oil"], docs["41_2"]["brands"])

    def test_rows_dropped(self):
        when, stations = prices.parse_miteco(self.sample())
        self.assertEqual(datetime.date(2026, 12, 24), when)
        # Restricted sale, no price, no position and an impossible price are left out.
        self.assertEqual({4617, 100, 200}, set(stations))
        self.assertEqual(1.579, stations[100][1][0])
        self.assertEqual(1.539, stations[4617][1][0])
        self.assertEqual("Bp Oil", stations[100][0][2])

    def test_format_and_attribution(self):
        docs, index = self.build()
        self.assertEqual("ES", index["country"])
        self.assertEqual("2026-12-24", index["extracted"])
        self.assertEqual([], prices.validate_station_index(index))
        for doc in docs.values():
            self.assertEqual("ES", doc["country"])
            self.assertEqual([], prices.validate_station_tile(doc))
        self.assertIn("miteco-geoportal", index["sources"])
        self.assertIn("Geoportal", index["attribution"])

    def test_bad_documents_are_refused(self):
        with self.assertRaises(ValueError):
            prices.build_stations_es(self.sample(), "2026-12-25")  # partial: below the minimum
        for bad in (b"<html/>", b"[]", b'{"ListaEESSPrecio":[],"Fecha":"24/12/2026 10:00:00"}',
                    b'{"ListaEESSPrecio":[],"Fecha":"x"}'):
            with self.assertRaises(ValueError):
                prices.parse_miteco(bad)

    def test_written_into_its_own_folder(self):
        docs, index = self.build()
        d = tempfile.mkdtemp()
        try:
            prices.write_stations(d, docs, index)
            self.assertTrue(os.path.exists(os.path.join(d, "es", "index.json")))
        finally:
            shutil.rmtree(d)


class PortugalTest(unittest.TestCase):
    SAMPLE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "fixtures", "dgeg_sample.json")

    def sample(self):
        with open(self.SAMPLE, "rb") as f:
            return f.read()

    def build(self):
        return prices.build_stations_pt(self.sample(), "2026-12-25", min_stations=1)

    def test_petrol_95_of_each_station_in_eur(self):
        docs, index = self.build()
        # Mainland, west of Greenwich (offsets stay inside the tile) and Madeira; the price is already EUR per litre.
        self.assertEqual({"41_-9", "39_-9", "32_-17"}, set(docs))
        self.assertEqual([[93389, 26460, 70740, 1638, 1, 0]], docs["41_-9"]["stations"])
        self.assertEqual([[95001, 65000, 9000, 1799, 0, 0]], docs["32_-17"]["stations"])
        self.assertEqual(["Plenergy Sa"], docs["39_-9"]["brands"])

    def test_rows_dropped(self):
        when, stations = prices.parse_dgeg(self.sample())
        self.assertEqual(datetime.date(2026, 12, 25), when)
        # Diesel, no position and an impossible price are left out; the stale one is left out by the build.
        self.assertEqual({93389, 94684, 95001, 95002}, set(stations))
        self.assertEqual(1.638, stations[93389][1][0])
        _, index = self.build()
        self.assertEqual(3, sum(index["tiles"].values()))

    def test_id_too_large_for_the_app_is_left_out(self):
        row = {"Id": 100_000_000, "Combustivel": "Gasolina simples 95", "Latitude": 38.7, "Longitude": -9.1,
               "Preco": "1,700 \u20ac", "DataAtualizacao": "2026-12-25 08:00", "Marca": "X"}
        ok = dict(row, Id=99_999_999)
        _, stations = prices.parse_dgeg(json.dumps({"status": True, "resultado": [row, ok]}))
        self.assertEqual({99_999_999}, set(stations))

    def test_format_and_attribution(self):
        docs, index = self.build()
        self.assertEqual("PT", index["country"])
        self.assertEqual("2026-12-25", index["extracted"])
        self.assertEqual([], prices.validate_station_index(index))
        for doc in docs.values():
            self.assertEqual("PT", doc["country"])
            self.assertEqual([], prices.validate_station_tile(doc))
        self.assertIn("dgeg-precos", index["sources"])
        self.assertIn("DGEG", index["attribution"])

    def test_bad_documents_are_refused(self):
        with self.assertRaises(ValueError):
            prices.build_stations_pt(self.sample(), "2026-12-25")  # partial: below the minimum
        for bad in (b"<html/>", b"[]", b'{"status":false,"resultado":[]}', b'{"status":true,"resultado":[]}'):
            with self.assertRaises(ValueError):
                prices.parse_dgeg(bad)

    def test_written_into_its_own_folder(self):
        docs, index = self.build()
        d = tempfile.mkdtemp()
        try:
            prices.write_stations(d, docs, index)
            self.assertTrue(os.path.exists(os.path.join(d, "pt", "index.json")))
        finally:
            shutil.rmtree(d)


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
        kotlin = os.path.join(root, "androidApp", "src", "main", "kotlin", "io", "github", "nanunic9379", "rideplan", "PublicFileDownload.kt")
        with open(kotlin, encoding="utf-8") as f:
            app = f.read()
        url = "https://raw.githubusercontent.com/NanuNic9379/RidePlan/prices-data/prices.json"
        self.assertIn(url, app)
        self.assertIn("prices-data", workflow)
        self.assertIn("stations/it", workflow)
        # Releases are immutable here: nothing may upload prices.json to one again.
        self.assertNotIn("gh release upload", workflow)


if __name__ == "__main__":
    unittest.main()
