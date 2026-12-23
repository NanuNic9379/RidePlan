"""World place index (#90) from GeoNames. Standard library only.

  python places_geonames.py allCountries.zip alternateNamesV2.zip OUT.tsv.gz [DATE]

What a rider searches for, anywhere in the world, with its names in the app's languages
(alternateNamesV2), in the same file format as the area place index (data/places.py), so the app
searches it with the same code. It does not depend on the road data of any area: a rider finds
Stockholm, the Stelvio or Tuscany whether or not the roads of that area are published or downloaded.

  city, town, village, hamlet  populated places with a known population (and every administrative
                               seat): city from 100,000 inhabitants or a capital, town from 15,000
                               or a seat, village from 500, hamlet below
  pass                         every GeoNames mountain pass, with its elevation
  peak                         peaks, mountains and volcanoes of 2,000 m or more
  country                      countries and dependent territories, placed at their capital
  region                       first-level regions (Toscana, Bayern) and second-level ones (provinces),
                               at the point GeoNames gives them (usually the seat)

Not in it: the 4.7 million GeoNames places with no known population (mostly unnamed hamlets of a few
countries: 57 MB more, over the cap). The place index of a downloaded area holds those, from OSM.

Measured on the dump of 2026-12-23: 716,000 places, 11.0 MB. See OPTIONS for the knobs.

GeoNames data is licensed CC BY 4.0 (https://www.geonames.org/): the app credits it in Licences.
"""
import hashlib
import io
import json
import os
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import places  # noqa: E402

FILE = "places-world.tsv.gz"

# Same cap as the app (PlaceIndex.WORLD_MAX_BYTES). The real file is about half of it.
MAX_BYTES = 20_000_000

# What the index keeps (see select). Measured on the GeoNames dump of 2026-12-23.
OPTIONS = {"min_population": 1, "peak_min": 2000, "admin2": True}

PEAKS = {"MT", "PK", "VLC"}
COUNTRIES = {"PCLI", "PCLD", "PCLS", "PCLF", "PCL"}

VILLAGE_POPULATION = 500
CITY_POPULATION = 100_000
TOWN_POPULATION = 15_000
CAPITALS = {"PPLC"}
SEATS = {"PPLA", "PPLA2", "PPLG"}

# A file with fewer places than this means a download that was cut or changed: never published.
MIN_PLACES = 400_000



def lines(path):
    """The text lines of a .txt or of the one .txt inside a .zip."""
    if path.endswith(".zip"):
        z = zipfile.ZipFile(path)
        name = next(n for n in z.namelist() if n.endswith(".txt") and not n.startswith("iso-"))
        return io.TextIOWrapper(z.open(name), encoding="utf-8", newline="")
    return open(path, encoding="utf-8", newline="")


def kind_of(code, population):
    if code in CAPITALS or population >= CITY_POPULATION:
        return "city"
    if code in SEATS or population >= TOWN_POPULATION:
        return "town"
    return "village" if population >= VILLAGE_POPULATION else "hamlet"


def number(text):
    try:
        return int(float(text))
    except ValueError:
        return None


def height(cols):
    """Whole metres from the elevation, else the digital elevation model, else ""."""
    for text in (cols[15], cols[16]):
        n = number(text)
        if n is not None and n > -9000:
            return str(n)
    return ""


def select(source, options=None):
    """{geoname id: (lat, lon, kind, ele, name, country, feature code, other names)} of everything the index keeps, from
    GeoNames allCountries (cities500 has the same columns), in one pass:

    * feature class P (populated places): city, town, village or hamlet by population and role;
      the ones under `min_population` and no administrative seat are left out;
    * T.PASS: mountain passes (with up to two more names GeoNames lists without a language); T.MT, T.PK, T.VLC: peaks of `peak_min` metres or more;
    * A.PCLI and the other independent or dependent countries: country;
    * A.ADM1 (regions, states) and, with `admin2`, A.ADM2 (provinces): region.
    """
    o = {**OPTIONS, **(options or {})}
    out = {}
    for line in lines(source):
        c = line.rstrip("\n").split("\t")
        if len(c) < 17:
            continue
        cls, code = c[6], c[7]
        if cls == "P":
            population = number(c[14]) or 0
            if population < o["min_population"] and code not in SEATS and code not in CAPITALS:
                continue
            kind, ele = kind_of(code, population), ""
        elif code == "PASS":
            kind, ele = "pass", height(c)
        elif code in PEAKS:
            ele = height(c)
            if not ele or int(ele) < o["peak_min"]:
                continue
            kind = "peak"
        elif code in COUNTRIES:
            kind, ele = "country", ""
        elif code == "ADM1" or (code == "ADM2" and o["admin2"]):
            kind, ele = "region", ""
        else:
            continue
        name = places.clean(c[1])
        try:
            lat, lon = round(float(c[4]), 5), round(float(c[5]), 5)
        except ValueError:
            continue
        if name:
            # A pass is often known by a name with no language ("Stilfser Joch"): the first two others stay.
            extra = [places.clean(n) for n in c[3].split(",")[:6] if n.strip()] if kind == "pass" else []
            out[c[0]] = (lat, lon, kind, ele, name, c[8], code, extra)
    return out


def capitals(found):
    """A country is placed at its capital (the PPLC of the same country), else at the point GeoNames gives it."""
    seat = {v[5]: v for v in found.values() if v[6] == "PPLC"}
    for key, v in list(found.items()):
        if v[2] == "country" and v[5] in seat:
            found[key] = (seat[v[5]][0], seat[v[5]][1]) + v[2:]
    return found


def alternates(path, wanted):
    """{geoname id: {language: name}} from alternateNamesV2: only the app's languages, never a
    historic or colloquial name; the preferred name wins, else the first (the short ones last)."""
    best = {}
    for line in lines(path):
        row = line.split("\t")
        if len(row) < 8 or row[2] not in places.LANGUAGES or row[1] not in wanted:
            continue
        if row[6] == "1" or row[7] == "1":
            continue
        name = places.clean(row[3])
        if not name:
            continue
        rank = (row[4] == "1", row[5] != "1")
        key = (row[1], row[2])
        if key not in best or rank > best[key][0]:
            best[key] = (rank, name)
    out = {}
    for (geoname, lang), (_, name) in best.items():
        out.setdefault(geoname, {})[lang] = name
    return out


def build(source, alternate_names, options=None):
    """[(lat, lon, kind, ele, [names])] for places.write: the GeoNames name first, then the app's
    languages."""
    found = capitals(select(source, options))
    other = alternates(alternate_names, found)
    rows = []
    for geoname, (lat, lon, kind, ele, name, _, _, extra) in found.items():
        names = [name]
        for lang in places.LANGUAGES:
            n = other.get(geoname, {}).get(lang)
            if n and n not in names:
                names.append(n)
        names += [n for n in extra if n and n not in names][:2]
        rows.append((lat, lon, kind, ele, names))
    return rows


def manifest(target, date):
    """world.json next to the file: its name, size and SHA-256, which the app checks (#90)."""
    with open(target, "rb") as f:
        body = f.read()
    data = {"format": 1, "file": os.path.basename(target), "bytes": len(body),
            "sha256": hashlib.sha256(body).hexdigest(), "date": date, "source": "GeoNames, CC BY 4.0"}
    with open(os.path.join(os.path.dirname(os.path.abspath(target)), "world.json"), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=1)
    return data


def main(source, alternate_names, target, date="GeoNames"):
    rows = build(source, alternate_names)
    if len(rows) < MIN_PLACES:
        sys.exit(f"only {len(rows)} places: the download is incomplete, nothing written")
    size = places.write(target, rows, date, max_bytes=MAX_BYTES)
    manifest(target, date)
    kinds = {}
    for row in rows:
        kinds[row[2]] = kinds.get(row[2], 0) + 1
    print(f"{len(rows)} places, {size / 1e6:.2f} MB: " + ", ".join(f"{k} {n}" for k, n in sorted(kinds.items())))


if __name__ == "__main__":
    main(*sys.argv[1:5])
