"""Fuel prices and motorcycle toll rates for the ride estimates (#436). Standard library only.

    python3 data/prices.py build OUT.json [--previous PREVIOUS.json] [--mimit FILE] [--bulletin FILE]

Builds the small prices.json the app downloads at most once a day from the "prices-data" branch:
- Petrol (Euro-super 95) per litre, in EUR, for each EU country from the EU Weekly Oil Bulletin
  (European Commission, CC BY 4.0), the average price with taxes of the bulletin's Monday.
- Italy from the MIMIT open data "prezzi carburanti" (IODL 2.0): the median self-service petrol
  price of every station at 8:00 of the extraction day, more recent than the bulletin.
- Motorcycle toll rates from data/toll-rates.json, kept by hand (no open source, data/PRICES.md).

A source that cannot be read leaves its countries to --previous (the file published last time),
so one bad day does not drop prices. Without any fuel price the build fails and nothing is
published. Every value is checked against the same ranges as the app (PriceBook.kt).
"""
import datetime
import io
import json
import os
import statistics
import sys
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

SCHEMA = 1
HERE = os.path.dirname(os.path.abspath(__file__))
TOLLS = os.path.join(HERE, "toll-rates.json")

MIMIT_URL = "https://www.mimit.gov.it/images/exportCSV/prezzo_alle_8.csv"
# "Prices with taxes, latest prices": the document id stays, the file name changes every week.
BULLETIN_URL = "https://energy.ec.europa.eu/document/download/264c2d0f-f161-4ea3-a777-78faae59bea0_en"

SOURCES = {
    "eu-oil-bulletin": {
        "name": "European Commission, Weekly Oil Bulletin (prices with taxes)",
        "url": "https://energy.ec.europa.eu/data-and-analysis/weekly-oil-bulletin_en",
        "licence": "CC BY 4.0",
    },
    "mimit": {
        "name": "Ministero delle Imprese e del Made in Italy, prezzi carburanti (open data)",
        "url": "https://www.mimit.gov.it/it/open-data/elenco-dataset/carburanti-prezzi-praticati-e-anagrafica-degli-impianti",
        "licence": "IODL 2.0",
    },
    "approximate": {
        "name": "RidePlan maintainers: approximate per-km rates, not verified against the operators",
        "url": "https://github.com/NanuNic9379/RidePlan/blob/main/data/toll-rates.json",
        "licence": "PolyForm-Noncommercial-1.0.0",
    },
}

# Country names of the bulletin's rows.
BULLETIN_COUNTRIES = {
    "Austria": "AT", "Belgium": "BE", "Bulgaria": "BG", "Croatia": "HR", "Cyprus": "CY",
    "Czechia": "CZ", "Czech Republic": "CZ", "Denmark": "DK", "Estonia": "EE", "Finland": "FI",
    "France": "FR", "Germany": "DE", "Greece": "GR", "Hungary": "HU", "Ireland": "IE",
    "Italy": "IT", "Latvia": "LV", "Lithuania": "LT", "Luxembourg": "LU", "Malta": "MT",
    "Netherlands": "NL", "Poland": "PL", "Portugal": "PT", "Romania": "RO", "Slovakia": "SK",
    "Slovenia": "SI", "Spain": "ES", "Sweden": "SE",
}

# Same ranges as PriceBook.kt: outside them a value is a unit or parsing error, never a price.
PETROL_RANGE = (0.3, 5.0)
TOLL_RANGE = (0.005, 0.5)
# Fewer stations than this in the MIMIT file means a broken or partial export.
MIMIT_MIN_STATIONS = 1000


def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "RidePlan-prices (GitHub Actions)"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def parse_mimit(text):
    """(date, median self-service petrol price) of a prezzo_alle_8.csv. Raises ValueError."""
    lines = text.splitlines()
    if not lines or not lines[0].startswith("Estrazione del "):
        raise ValueError("MIMIT: no extraction date on the first line")
    date = datetime.date.fromisoformat(lines[0][len("Estrazione del "):].strip()[:10]).isoformat()
    header = lines[1].split("|")
    try:
        fuel, price, self_service = header.index("descCarburante"), header.index("prezzo"), header.index("isSelf")
    except ValueError:
        raise ValueError("MIMIT: unexpected columns %r" % header)
    prices = []
    for line in lines[2:]:
        cols = line.split("|")
        if len(cols) < len(header) or cols[fuel] != "Benzina" or cols[self_service] != "1":
            continue
        try:
            p = float(cols[price])
        except ValueError:
            continue
        if PETROL_RANGE[0] <= p <= PETROL_RANGE[1]:
            prices.append(p)
    if len(prices) < MIMIT_MIN_STATIONS:
        raise ValueError("MIMIT: only %d petrol prices" % len(prices))
    return date, round(statistics.median(prices), 3)


def _xlsx_rows(data):
    """Rows of the first sheet of an .xlsx as {column letters: value}, without openpyxl."""
    ns = "{http://schemas.openxmlformats.org/spreadsheetml/2006/main}"
    z = zipfile.ZipFile(io.BytesIO(data))
    strings = []
    if "xl/sharedStrings.xml" in z.namelist():
        for si in ET.fromstring(z.read("xl/sharedStrings.xml")).iter(ns + "si"):
            strings.append("".join(t.text or "" for t in si.iter(ns + "t")))
    sheet = ET.fromstring(z.read("xl/worksheets/sheet1.xml"))
    for row in sheet.iter(ns + "row"):
        out = {}
        for c in row.iter(ns + "c"):
            v = c.find(ns + "v")
            if v is None or v.text is None:
                continue
            col = "".join(ch for ch in c.get("r", "") if ch.isalpha())
            out[col] = strings[int(v.text)] if c.get("t") == "s" else v.text
        yield out


def parse_bulletin(data):
    """(date, {country: petrol EUR/litre}) of the bulletin's "prices with taxes". Raises ValueError."""
    rows = list(_xlsx_rows(data))
    if len(rows) < 3:
        raise ValueError("bulletin: too few rows")
    col = next((k for k, v in rows[0].items() if "Euro-super 95" in v), None)
    if col is None or rows[0].get("A", "").strip() != "in EUR":
        raise ValueError("bulletin: no Euro-super 95 column in EUR")
    if rows[1].get(col, "").strip() != "1000 l":
        raise ValueError("bulletin: petrol not per 1000 l")
    # Excel day number of the bulletin's Monday.
    date = (datetime.date(1899, 12, 30) + datetime.timedelta(days=int(float(rows[1]["A"])))).isoformat()
    prices = {}
    for row in rows[2:]:
        code = BULLETIN_COUNTRIES.get(row.get("A", "").strip())
        if code is None or col not in row:
            continue
        try:
            p = round(float(row[col]) / 1000, 3)
        except ValueError:
            continue
        if PETROL_RANGE[0] <= p <= PETROL_RANGE[1]:
            prices[code] = p
    if len(prices) < 10:
        raise ValueError("bulletin: only %d countries" % len(prices))
    return date, prices


def load_tolls(path=TOLLS):
    with open(path, encoding="utf-8") as f:
        tolls = json.load(f)["tolls"]
    return {c: {k: v for k, v in t.items() if k != "note"} for c, t in tolls.items()}


def build(today, mimit=None, bulletin=None, tolls=None, previous=None):
    """The prices.json document. [mimit] and [bulletin] are the parsed sources, None when missing."""
    fuel = {}

    def put(code, entry):
        # The most recent price wins: the previous file may hold a newer MIMIT price than the bulletin.
        if code not in fuel or entry["date"] >= fuel[code]["date"]:
            fuel[code] = entry

    if previous:
        for code, entry in previous.get("fuel", {}).items():
            put(code, entry)
    if bulletin:
        date, prices = bulletin
        for code, p in prices.items():
            put(code, {"petrol": p, "date": date, "source": "eu-oil-bulletin"})
    if mimit:
        date, p = mimit
        put("IT", {"petrol": p, "date": date, "source": "mimit"})
    doc = {
        "schema": SCHEMA,
        "generated": today,
        "fuel": dict(sorted(fuel.items())),
        "tolls": dict(sorted((tolls if tolls is not None else load_tolls()).items())),
        "sources": SOURCES,
    }
    problems = validate(doc)
    if problems:
        raise ValueError("; ".join(problems))
    return doc


def _date_ok(value):
    if not isinstance(value, str):
        return False
    try:
        if len(value) == 7:
            datetime.date.fromisoformat(value + "-01")
        else:
            datetime.date.fromisoformat(value)
        return len(value) in (7, 10)
    except ValueError:
        return False


def validate(doc):
    """What is wrong with a prices document: empty when it can be published."""
    problems = []
    if doc.get("schema") != SCHEMA:
        problems.append("schema")
    if not _date_ok(doc.get("generated")):
        problems.append("generated")
    fuel = doc.get("fuel") or {}
    if not fuel:
        problems.append("no fuel prices")
    for code, e in fuel.items():
        if len(code) != 2 or not code.isupper():
            problems.append("fuel country %r" % code)
        p = e.get("petrol")
        if not isinstance(p, (int, float)) or not PETROL_RANGE[0] <= p <= PETROL_RANGE[1]:
            problems.append("fuel %s petrol %r" % (code, p))
        if not _date_ok(e.get("date")):
            problems.append("fuel %s date" % code)
        if e.get("source") not in SOURCES:
            problems.append("fuel %s source" % code)
    for code, t in (doc.get("tolls") or {}).items():
        if len(code) != 2 or not code.isupper():
            problems.append("toll country %r" % code)
        r = t.get("perKm")
        if not isinstance(r, (int, float)) or not TOLL_RANGE[0] <= r <= TOLL_RANGE[1]:
            problems.append("toll %s perKm %r" % (code, r))
        if not (isinstance(t.get("currency"), str) and len(t["currency"]) == 3):
            problems.append("toll %s currency" % code)
        if not _date_ok(t.get("date")):
            problems.append("toll %s date" % code)
        if t.get("source") not in SOURCES:
            problems.append("toll %s source" % code)
    return problems


def _read(path):
    with open(path, "rb") as f:
        return f.read()


def main(argv):
    if len(argv) < 2 or argv[0] != "build":
        print(__doc__, file=sys.stderr)
        return 2
    out = argv[1]
    opts = dict(a[2:].split("=", 1) for a in argv[2:] if a.startswith("--") and "=" in a)
    previous = None
    if opts.get("previous") and os.path.exists(opts["previous"]):
        try:
            with open(opts["previous"], encoding="utf-8") as f:
                previous = json.load(f)
            if validate(previous):
                previous = None
        except ValueError:
            previous = None
    mimit = bulletin = None
    try:
        raw = _read(opts["mimit"]) if "mimit" in opts else fetch(MIMIT_URL)
        mimit = parse_mimit(raw.decode("utf-8", errors="replace"))
        print("MIMIT: %s petrol %.3f" % mimit)
    except Exception as e:  # noqa: BLE001 - one source down must not stop the other
        print("MIMIT not used: %s" % e, file=sys.stderr)
    try:
        raw = _read(opts["bulletin"]) if "bulletin" in opts else fetch(BULLETIN_URL)
        bulletin = parse_bulletin(raw)
        print("Oil Bulletin: %s, %d countries" % (bulletin[0], len(bulletin[1])))
    except Exception as e:  # noqa: BLE001
        print("Oil Bulletin not used: %s" % e, file=sys.stderr)
    if mimit is None and bulletin is None and previous is None:
        print("No fuel source and no previous file: nothing to publish", file=sys.stderr)
        return 1
    doc = build(datetime.date.today().isoformat(), mimit, bulletin, previous=previous)
    with open(out, "w", encoding="utf-8") as f:
        json.dump(doc, f, ensure_ascii=False, indent=1, sort_keys=False)
        f.write("\n")
    print("Wrote %s: %d fuel prices, %d toll rates" % (out, len(doc["fuel"]), len(doc["tolls"])))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
