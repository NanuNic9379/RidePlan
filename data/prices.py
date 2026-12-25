"""Fuel prices and motorcycle toll rates for the ride estimates (#436). Standard library only.

    python3 data/prices.py build OUT.json [--previous=PREVIOUS.json] [--mimit=FILE] [--bulletin=FILE]
                                          [--registry=FILE] [--stations=DIR] [--prix-carburants=FILE] [--miteco=FILE]
                                          [--dgeg=FILE]

Builds the small prices.json the app downloads at most once a day from the "prices-data" branch:
- Petrol (Euro-super 95) per litre, in EUR, for each EU country from the EU Weekly Oil Bulletin
  (European Commission, CC BY 4.0), the average price with taxes of the bulletin's Monday.
- Italy from the MIMIT open data "prezzi carburanti" (IODL 2.0): the median self-service petrol
  price of every station at 8:00 of the extraction day, more recent than the bulletin.
- Motorcycle toll rates from data/toll-rates.json, kept by hand (no open source, data/PRICES.md).

With --stations=DIR (and the MIMIT registry, --registry=FILE or downloaded) it also writes the
per-station Italy price tiles of #743 into DIR/it/ (format in data/PRICES.md); the workflow
publishes them next to prices.json on the same branch. With --prix-carburants=FILE (the ZIP of
the French instant feed, or downloaded) it writes the France tiles into DIR/fr/ in the same
format (#750). With --miteco=FILE (the Geoportal JSON, or downloaded) it writes the Spain tiles into
DIR/es/ (#934). With --dgeg=FILE (the DGEG JSON, or downloaded) it writes the Portugal tiles into
DIR/pt/ (#934). Tiles are optional: if they cannot be built, prices.json is still published.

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
MIMIT_REGISTRY_URL = "https://www.mimit.gov.it/images/exportCSV/anagrafica_impianti_attivi.csv"
# Official French instant feed (ZIP with one XML), Licence Ouverte 2.0.
FR_URL = "https://donnees.roulez-eco.fr/opendata/instantane"
# Official Spanish service of the Geoportal (MITECO), JSON of every land station, no key.
ES_URL = "https://sedeaplicaciones.minetur.gob.es/ServiciosRESTCarburantes/PreciosCarburantes/EstacionesTerrestres/"
# Official Portuguese DGEG price search (JSON, every station selling "Gasolina simples 95"), no key.
# The page size is large enough for all of them (about 2900 stations), so one request is enough.
PT_URL = ("https://precoscombustiveis.dgeg.gov.pt/api/PrecoComb/PesquisarPostos?idsTiposComb=3201&idMarca="
          "&idTipoPosto=&idDistrito=&idsMunicipios=&qtdPorPagina=100000&pagina=1")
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
    "prix-carburants": {
        "name": "Ministere de l'Economie, prix des carburants en France, flux instantane (data.economie.gouv.fr)",
        "url": "https://www.data.gouv.fr/datasets/prix-des-carburants-en-france-flux-instantane-v2-amelioree",
        "licence": "Licence Ouverte 2.0",
    },
    "miteco-geoportal": {
        "name": "Ministerio para la Transicion Ecologica y el Reto Demografico, Geoportal de gasolineras (precios de carburantes)",
        "url": "https://geoportalgasolineras.es",
        "licence": "Spanish public sector information reuse (Ley 37/2007, RD 1495/2011): attribution, keep the date",
    },
    "dgeg-precos": {
        "name": "Direcao-Geral de Energia e Geologia (DGEG), Precos dos Combustiveis",
        "url": "https://precoscombustiveis.dgeg.gov.pt",
        "licence": "DGEG site terms: free reuse, identify DGEG, state the date and time of the last price update, reproduce faithfully",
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

# Per-station price tiles (#743), format in data/PRICES.md.
STATIONS_SCHEMA = 1
TILE_DEG = 1  # a tile is a 1 degree x 1 degree square, named "<floor lat>_<floor lon>"
E5 = 100000  # coordinates are stored in 1e-5 degrees
# A price older than this at the extraction is not published (the app also ignores it: 14 days).
MAX_PRICE_AGE_DAYS = 14
# Italy with a margin: a registry row outside it has a wrong or swapped coordinate.
ITALY_BOX = (35.3, 47.2, 6.4, 18.9)  # min lat, max lat, min lon, max lon
# Metropolitan France with Corsica and a margin (the feed has no overseas stations in it).
FRANCE_BOX = (41.0, 51.5, -5.6, 10.0)
# Spain with the Balearics, the Canaries, Ceuta and Melilla, and a margin.
SPAIN_BOX = (27.4, 44.0, -18.4, 4.6)
# Portugal with Madeira and the Azores, and a margin.
PORTUGAL_BOX = (32.0, 42.3, -31.6, -6.0)
# A price outside this band around the median is a typing error of the station.
OUTLIER_BAND = (0.6, 1.6)
# Fewer priced stations than this means a broken or partial export.
STATIONS_MIN = 5000
# Portugal has only about 2900 stations in all.
STATIONS_MIN_PT = 2000
# The app keeps a Portuguese id as -(id + 2_000_000_000) in a 32-bit Int: larger DGEG ids would overflow it.
PT_ID_MAX = 100_000_000
BRAND_MAX_LEN = 40
# What differs between the countries of the station tiles: folder, source, attribution.
COUNTRIES = {
    "IT": {
        "source": "mimit",
        "attribution": "Prezzi: MIMIT, Osservatorio prezzi carburanti, IODL 2.0. Rielaborati da RidePlan: "
                       "solo benzina self-service, coordinate arrotondate a 1e-5 gradi, divisi in tessere di 1 grado.",
    },
    "FR": {
        "source": "prix-carburants",
        "attribution": "Prix : Ministere de l'Economie, prix des carburants en France (flux instantane), "
                       "Licence Ouverte 2.0. Modifies par RidePlan : SP95-E10 (a defaut SP95, le moins cher des deux), "
                       "coordonnees arrondies a 1e-5 degre, decoupes en tuiles de 1 degre.",
    },
    "ES": {
        "source": "miteco-geoportal",
        "attribution": "Precios: Ministerio para la Transicion Ecologica y el Reto Demografico, Geoportal de gasolineras "
                       "(reutilizacion de informacion del sector publico). Modificados por RidePlan: gasolina 95 E10 "
                       "(a falta de ella 95 E5, la mas barata de las dos), solo venta al publico, coordenadas redondeadas "
                       "a 1e-5 grados, divididos en teselas de 1 grado.",
    },
    "PT": {
        "source": "dgeg-precos",
        "attribution": "Precos: Direcao-Geral de Energia e Geologia (DGEG), Precos dos Combustiveis; os precos sao da "
                       "responsabilidade dos titulares dos postos. Modificados por RidePlan: gasolina simples 95, "
                       "coordenadas arredondadas a 1e-5 graus, divididos em tesselas de 1 grau; cada posto indica a "
                       "data e hora da sua ultima atualizacao.",
    },
}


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


def _csv_rows(text, what):
    """(extraction date, header, rows) of a MIMIT CSV: "Estrazione del <date>", a header, then rows."""
    lines = text.splitlines()
    if len(lines) < 3 or not lines[0].startswith("Estrazione del "):
        raise ValueError("%s: no extraction date on the first line" % what)
    date = datetime.date.fromisoformat(lines[0][len("Estrazione del "):].strip()[:10])
    return date, lines[1].split("|"), (line.split("|") for line in lines[2:])


def _column(header, name, what):
    try:
        return header.index(name)
    except ValueError:
        raise ValueError("%s: unexpected columns %r" % (what, header))


def _comm_date(text):
    """The date of a "dd/mm/yyyy hh:mm:ss" dtComu, None when it cannot be read."""
    try:
        return datetime.datetime.strptime(text.strip()[:10], "%d/%m/%Y").date()
    except ValueError:
        return None


def parse_station_prices(text):
    """(extraction date, {station id: (price, date)}): the latest self-service petrol price of each
    station. A station without a self-service price is left out (#743 uses the self-service price).
    Raises ValueError."""
    date, header, rows = _csv_rows(text, "MIMIT prices")
    sid = _column(header, "idImpianto", "MIMIT prices")
    fuel = _column(header, "descCarburante", "MIMIT prices")
    price = _column(header, "prezzo", "MIMIT prices")
    selfc = _column(header, "isSelf", "MIMIT prices")
    comm = _column(header, "dtComu", "MIMIT prices")
    out = {}
    for cols in rows:
        if len(cols) < len(header) or cols[fuel] != "Benzina" or cols[selfc] != "1":
            continue
        try:
            station = int(cols[sid])
            p = round(float(cols[price]), 3)
        except ValueError:
            continue
        when = _comm_date(cols[comm])
        if when is None or when > date or not PETROL_RANGE[0] <= p <= PETROL_RANGE[1]:
            continue
        if (date - when).days > MAX_PRICE_AGE_DAYS:
            continue
        if station not in out or when > out[station][1]:
            out[station] = (p, when)
    return date, out


def parse_registry(text):
    """{station id: (lat, lon, brand)} of the active stations of anagrafica_impianti_attivi.csv.
    Rows with a coordinate outside Italy are dropped. Raises ValueError."""
    _, header, rows = _csv_rows(text, "MIMIT registry")
    sid = _column(header, "idImpianto", "MIMIT registry")
    brand = _column(header, "Bandiera", "MIMIT registry")
    lat = _column(header, "Latitudine", "MIMIT registry")
    lon = _column(header, "Longitudine", "MIMIT registry")
    out = {}
    for cols in rows:
        if len(cols) < len(header):
            continue
        try:
            station = int(cols[sid])
            la = float(cols[lat].replace(",", "."))
            lo = float(cols[lon].replace(",", "."))
        except ValueError:
            continue
        if not (ITALY_BOX[0] <= la <= ITALY_BOX[1] and ITALY_BOX[2] <= lo <= ITALY_BOX[3]):
            continue
        out[station] = (la, lo, cols[brand].strip()[:BRAND_MAX_LEN])
    return out


def tile_key(lat_e5, lon_e5):
    """The tile "<lat>_<lon>" of a point in 1e-5 degrees (floor of the degrees)."""
    return "%d_%d" % (lat_e5 // E5, lon_e5 // E5)


def build_stations(price_text, registry_text, source_date=None, min_stations=STATIONS_MIN):
    """({tile key: tile document}, index document) of the Italy price tiles. Raises ValueError.

    A station is published when the registry has its position and the price file has a plausible
    self-service petrol price at most MAX_PRICE_AGE_DAYS old at the extraction.
    """
    extracted, priced = parse_station_prices(price_text)
    registry = parse_registry(registry_text)
    joined = {sid: (registry[sid], pr) for sid, pr in priced.items() if sid in registry}
    if len(joined) < min_stations:
        raise ValueError("MIMIT stations: only %d priced stations with a position" % len(joined))
    return _tiles("IT", extracted, joined, source_date)


def _tiles(country, extracted, joined, source_date):
    """The tile documents and index of a country from {station id: ((lat, lon, brand), (price, date))}."""
    median = statistics.median(pr[0] for _, pr in joined.values())
    low, high = median * OUTLIER_BAND[0], median * OUTLIER_BAND[1]
    tiles = {}
    for sid in sorted(joined):
        (la, lo, brand), (p, when) = joined[sid]
        if not low <= p <= high:
            continue
        lat_e5, lon_e5 = round(la * E5), round(lo * E5)
        key = tile_key(lat_e5, lon_e5)
        tile = tiles.setdefault(key, {"brands": [], "stations": []})
        if brand not in tile["brands"]:
            tile["brands"].append(brand)
        tile["stations"].append([sid, lat_e5 % E5, lon_e5 % E5, round(p * 1000),
                                 (extracted - when).days, tile["brands"].index(brand)])
    source = COUNTRIES[country]["source"]
    docs = {}
    for key, tile in sorted(tiles.items()):
        docs[key] = {
            "schema": STATIONS_SCHEMA, "country": country, "tile": key,
            "extracted": extracted.isoformat(), "fuel": "petrol", "self": True,
            "brands": tile["brands"], "stations": tile["stations"],
            "source": source,
        }
    index = {
        "schema": STATIONS_SCHEMA, "country": country, "extracted": extracted.isoformat(),
        "generated": source_date or extracted.isoformat(), "tileDeg": TILE_DEG,
        "fuel": "petrol", "self": True,
        "tiles": {k: len(d["stations"]) for k, d in docs.items()},
        "sources": {source: SOURCES[source]},
        "attribution": COUNTRIES[country]["attribution"],
    }
    problems = validate_station_index(index)
    for key, doc in docs.items():
        problems += validate_station_tile(doc)
    if problems:
        raise ValueError("; ".join(problems[:10]))
    return docs, index


def parse_prix_carburants(data):
    """(feed date, {station id: ((lat, lon, brand), (price, date))}) of the French instant feed.

    [data] is the ZIP (or the bare XML). Per station the price of SP95-E10, or of SP95 when the
    station has no E10, whichever is cheaper (both are Euro-super 95). The feed has no self-service
    flag (prices are self-service by default) and no brand, so the brand is empty. The feed date is
    the latest price date in it. Raises ValueError.
    """
    if data[:2] == b"PK":
        z = zipfile.ZipFile(io.BytesIO(data))
        names = [n for n in z.namelist() if n.lower().endswith(".xml")]
        if not names:
            raise ValueError("prix-carburants: no XML in the ZIP")
        data = z.read(names[0])
    try:
        root = ET.fromstring(data)
    except ET.ParseError as e:
        raise ValueError("prix-carburants: bad XML (%s)" % e)
    if root.tag != "pdv_liste":
        raise ValueError("prix-carburants: unexpected root %r" % root.tag)
    stations = {}
    latest = None
    for pdv in root.iter("pdv"):
        try:
            sid = int(pdv.get("id"))
            # Position in 1e-5 degrees, sometimes with decimals.
            la, lo = float(pdv.get("latitude")) / E5, float(pdv.get("longitude")) / E5
        except (TypeError, ValueError):
            continue
        if not (FRANCE_BOX[0] <= la <= FRANCE_BOX[1] and FRANCE_BOX[2] <= lo <= FRANCE_BOX[3]):
            continue
        best = None
        for prix in pdv.findall("prix"):
            if prix.get("nom") not in ("E10", "SP95"):
                continue
            try:
                p = round(float(prix.get("valeur")), 3)
                when = datetime.date.fromisoformat((prix.get("maj") or "")[:10])
            except ValueError:
                continue
            if not PETROL_RANGE[0] <= p <= PETROL_RANGE[1]:
                continue
            if latest is None or when > latest:
                latest = when
            if best is None or p < best[0] or (p == best[0] and when > best[1]):
                best = (p, when)
        if best is not None:
            stations[sid] = ((la, lo, ""), best)
    if latest is None:
        raise ValueError("prix-carburants: no petrol price")
    return latest, stations


def build_stations_fr(data, source_date=None, min_stations=STATIONS_MIN):
    """({tile key: tile document}, index document) of the France price tiles. Raises ValueError."""
    extracted, joined = parse_prix_carburants(data)
    joined = {sid: v for sid, v in joined.items()
              if v[1][1] <= extracted and (extracted - v[1][1]).days <= MAX_PRICE_AGE_DAYS}
    if len(joined) < min_stations:
        raise ValueError("prix-carburants: only %d priced stations" % len(joined))
    return _tiles("FR", extracted, joined, source_date)


def parse_miteco(data):
    """(feed date, {station id: ((lat, lon, brand), (price, date))}) of the Spanish Geoportal JSON.

    Per station the price of "Gasolina 95 E10", or of "Gasolina 95 E5" when it has no E10,
    whichever is cheaper. Numbers use a decimal comma. Stations that sell only to a restricted
    public ("Tipo Venta" R) are left out. The feed has one date for every price ("Fecha", day first),
    so every station gets it. [data] is the bytes or text of the JSON. Raises ValueError.
    """
    try:
        doc = json.loads(data)
    except (ValueError, UnicodeDecodeError) as e:
        raise ValueError("miteco: bad JSON (%s)" % e)
    if not isinstance(doc, dict) or doc.get("ResultadoConsulta") not in (None, "OK") \
            or not isinstance(doc.get("ListaEESSPrecio"), list):
        raise ValueError("miteco: unexpected document")
    try:
        when = datetime.datetime.strptime(str(doc.get("Fecha"))[:10], "%d/%m/%Y").date()
    except ValueError:
        raise ValueError("miteco: no date")

    def number(v):
        return float(str(v).replace(",", "."))

    stations = {}
    for row in doc["ListaEESSPrecio"]:
        if not isinstance(row, dict) or row.get("Tipo Venta") == "R":
            continue
        try:
            sid = int(row["IDEESS"])
            la, lo = number(row["Latitud"]), number(row["Longitud (WGS84)"])
        except (KeyError, TypeError, ValueError):
            continue
        if sid <= 0 or not (SPAIN_BOX[0] <= la <= SPAIN_BOX[1] and SPAIN_BOX[2] <= lo <= SPAIN_BOX[3]):
            continue
        best = None
        for name in ("Precio Gasolina 95 E10", "Precio Gasolina 95 E5"):
            try:
                p = round(number(row.get(name)), 3)
            except (TypeError, ValueError):
                continue
            if PETROL_RANGE[0] <= p <= PETROL_RANGE[1] and (best is None or p < best):
                best = p
        if best is not None:
            brand = " ".join(str(row.get("R\u00f3tulo") or "").split()).title()[:BRAND_MAX_LEN]
            stations[sid] = ((la, lo, brand), (best, when))
    if not stations:
        raise ValueError("miteco: no petrol price")
    return when, stations


def build_stations_es(data, source_date=None, min_stations=STATIONS_MIN):
    """({tile key: tile document}, index document) of the Spain price tiles. Raises ValueError."""
    extracted, joined = parse_miteco(data)
    if len(joined) < min_stations:
        raise ValueError("miteco: only %d priced stations" % len(joined))
    return _tiles("ES", extracted, joined, source_date)


def parse_dgeg(data):
    """(latest update day, {station id: ((lat, lon, brand), (price, date))}) of the DGEG JSON.

    One row per station with the price of "Gasolina simples 95", in EUR with a decimal comma
    ("1,638 EUR"), and the day and time it was last updated ("DataAtualizacao"). [data] is the
    bytes or text of the JSON. Raises ValueError.
    """
    try:
        doc = json.loads(data)
    except (ValueError, UnicodeDecodeError) as e:
        raise ValueError("dgeg: bad JSON (%s)" % e)
    if not isinstance(doc, dict) or doc.get("status") is not True or not isinstance(doc.get("resultado"), list):
        raise ValueError("dgeg: unexpected document")
    stations = {}
    latest = None
    for row in doc["resultado"]:
        if not isinstance(row, dict) or row.get("Combustivel") != "Gasolina simples 95":
            continue
        try:
            sid = int(row["Id"])
            la, lo = float(row["Latitude"]), float(row["Longitude"])
            p = round(float(str(row["Preco"]).replace("\u20ac", "").replace(",", ".").strip()), 3)
            when = datetime.date.fromisoformat(str(row["DataAtualizacao"])[:10])
        except (KeyError, TypeError, ValueError):
            continue
        if not 0 < sid < PT_ID_MAX or not (PORTUGAL_BOX[0] <= la <= PORTUGAL_BOX[1] and PORTUGAL_BOX[2] <= lo <= PORTUGAL_BOX[3]):
            continue
        if not PETROL_RANGE[0] <= p <= PETROL_RANGE[1]:
            continue
        if latest is None or when > latest:
            latest = when
        brand = " ".join(str(row.get("Marca") or "").split()).title()[:BRAND_MAX_LEN]
        stations[sid] = ((la, lo, brand), (p, when))
    if latest is None:
        raise ValueError("dgeg: no petrol price")
    return latest, stations


def build_stations_pt(data, source_date=None, min_stations=STATIONS_MIN_PT):
    """({tile key: tile document}, index document) of the Portugal price tiles. Raises ValueError."""
    extracted, joined = parse_dgeg(data)
    joined = {sid: v for sid, v in joined.items()
              if v[1][1] <= extracted and (extracted - v[1][1]).days <= MAX_PRICE_AGE_DAYS}
    if len(joined) < min_stations:
        raise ValueError("dgeg: only %d priced stations" % len(joined))
    return _tiles("PT", extracted, joined, source_date)


def validate_station_tile(doc):
    """What is wrong with a station tile: empty when it can be published."""
    problems = []
    key = doc.get("tile")
    if doc.get("schema") != STATIONS_SCHEMA:
        problems.append("tile schema")
    country = COUNTRIES.get(doc.get("country"))
    if country is None or doc.get("fuel") != "petrol" or doc.get("self") is not True:
        problems.append("tile %s header" % key)
    if not isinstance(doc.get("extracted"), str) or not _date_ok(doc["extracted"]) or len(doc["extracted"]) != 10:
        problems.append("tile %s extracted" % key)
    if country is None or doc.get("source") != country["source"]:
        problems.append("tile %s source" % key)
    brands = doc.get("brands")
    if not isinstance(brands, list) or not all(isinstance(b, str) and len(b) <= BRAND_MAX_LEN for b in brands):
        problems.append("tile %s brands" % key)
        return problems
    stations = doc.get("stations")
    if not isinstance(stations, list) or not stations:
        problems.append("tile %s stations" % key)
        return problems
    seen = set()
    for row in stations:
        ok = (isinstance(row, list) and len(row) == 6 and all(isinstance(v, int) and not isinstance(v, bool) for v in row)
              and 0 <= row[1] <= E5 and 0 <= row[2] <= E5
              and PETROL_RANGE[0] * 1000 <= row[3] <= PETROL_RANGE[1] * 1000
              and 0 <= row[4] <= MAX_PRICE_AGE_DAYS and 0 <= row[5] < len(brands) and row[0] > 0)
        if not ok or row[0] in seen:
            problems.append("tile %s row %r" % (key, row))
        else:
            seen.add(row[0])
    return problems


def validate_station_index(index):
    """What is wrong with the stations index: empty when it can be published."""
    problems = []
    country = COUNTRIES.get(index.get("country"))
    if index.get("schema") != STATIONS_SCHEMA or country is None or index.get("tileDeg") != TILE_DEG:
        problems.append("index header")
    for field in ("extracted", "generated"):
        if not _date_ok(index.get(field)) or len(index[field]) != 10:
            problems.append("index %s" % field)
    tiles = index.get("tiles")
    if not isinstance(tiles, dict) or not tiles:
        problems.append("index tiles")
    else:
        for key, n in tiles.items():
            parts = key.split("_")
            if len(parts) != 2 or not all(p.lstrip("-").isdigit() for p in parts) or not isinstance(n, int) or n < 1:
                problems.append("index tile %r" % key)
    if country is None or country["source"] not in (index.get("sources") or {}) or not index.get("attribution"):
        problems.append("index attribution")
    return problems


def write_stations(directory, docs, index):
    """Writes DIR/<country>/index.json and DIR/<country>/<tile>.json (compact JSON)."""
    out = os.path.join(directory, index["country"].lower())
    os.makedirs(out, exist_ok=True)
    for name in os.listdir(out):
        if name.endswith(".json"):
            os.remove(os.path.join(out, name))
    for key, doc in docs.items():
        with open(os.path.join(out, key + ".json"), "w", encoding="utf-8") as f:
            json.dump(doc, f, ensure_ascii=False, separators=(",", ":"))
    with open(os.path.join(out, "index.json"), "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, indent=1)
        f.write("\n")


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
    mimit_text = None
    try:
        raw = _read(opts["mimit"]) if "mimit" in opts else fetch(MIMIT_URL)
        mimit_text = raw.decode("utf-8", errors="replace")
        mimit = parse_mimit(mimit_text)
        print("MIMIT: %s petrol %.3f" % mimit)
    except Exception as e:  # noqa: BLE001 - one source down must not stop the other
        print("MIMIT not used: %s" % e, file=sys.stderr)
    if "stations" in opts:
        # Optional: a failure leaves the tiles published last time (the workflow keeps them).
        try:
            if mimit_text is None:
                raise ValueError("no MIMIT price file")
            raw = _read(opts["registry"]) if "registry" in opts else fetch(MIMIT_REGISTRY_URL)
            docs, index = build_stations(mimit_text, raw.decode("utf-8", errors="replace"),
                                         datetime.date.today().isoformat())
            write_stations(opts["stations"], docs, index)
            print("Stations: %s, %d tiles, %d stations" % (index["extracted"], len(docs), sum(index["tiles"].values())))
        except Exception as e:  # noqa: BLE001
            print("Station tiles not built: %s" % e, file=sys.stderr)
        try:
            raw = _read(opts["prix-carburants"]) if "prix-carburants" in opts else fetch(FR_URL)
            docs, index = build_stations_fr(raw, datetime.date.today().isoformat())
            write_stations(opts["stations"], docs, index)
            print("Stations FR: %s, %d tiles, %d stations" % (index["extracted"], len(docs), sum(index["tiles"].values())))
        except Exception as e:  # noqa: BLE001
            print("France station tiles not built: %s" % e, file=sys.stderr)
        try:
            raw = _read(opts["miteco"]) if "miteco" in opts else fetch(ES_URL)
            docs, index = build_stations_es(raw, datetime.date.today().isoformat())
            write_stations(opts["stations"], docs, index)
            print("Stations ES: %s, %d tiles, %d stations" % (index["extracted"], len(docs), sum(index["tiles"].values())))
        except Exception as e:  # noqa: BLE001
            print("Spain station tiles not built: %s" % e, file=sys.stderr)
        try:
            raw = _read(opts["dgeg"]) if "dgeg" in opts else fetch(PT_URL)
            docs, index = build_stations_pt(raw, datetime.date.today().isoformat())
            write_stations(opts["stations"], docs, index)
            print("Stations PT: %s, %d tiles, %d stations" % (index["extracted"], len(docs), sum(index["tiles"].values())))
        except Exception as e:  # noqa: BLE001
            print("Portugal station tiles not built: %s" % e, file=sys.stderr)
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
