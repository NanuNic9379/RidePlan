"""World place index (#90) from GeoNames. Standard library only.

  python places_geonames.py cities500.zip alternateNamesV2.zip OUT.tsv.gz [DATE]

Every populated place of the world with at least 500 inhabitants (GeoNames cities500, plus the seats
of administrative divisions), with its names in the app's languages (alternateNamesV2), in the same
file format as the area place index (data/places.py), so the app searches it with the same code.
It does not depend on the road data of any area: a rider finds Stockholm or Osaka whether or not
the roads of that area are published or downloaded.

GeoNames data is licensed CC BY 4.0 (https://www.geonames.org/): the app credits it in Licences.

kind: city (capitals and 100,000 inhabitants or more), town (administrative seats and 15,000 or
more), village (the rest). Passes and peaks are not here (GeoNames lists over a million peaks): the
place index of a downloaded area holds those.
"""
import csv
import hashlib
import io
import json
import os
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import places  # noqa: E402

FILE = "places-world.tsv.gz"

# Same cap as the app (PlaceIndex.WORLD_MAX_BYTES). The real file is about a third of it.
MAX_BYTES = 20_000_000

CITY_POPULATION = 100_000
TOWN_POPULATION = 15_000
CAPITALS = {"PPLC"}
SEATS = {"PPLA", "PPLA2", "PPLG"}

# A file with fewer places than this means a download that was cut or changed: never published.
MIN_PLACES = 100_000

csv.field_size_limit(1 << 24)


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
    return "village"


def populated(cities):
    """{geoname id: (lat, lon, kind, name)} of the populated places (feature class P)."""
    out = {}
    for row in csv.reader(lines(cities), delimiter="\t", quoting=csv.QUOTE_NONE):
        if len(row) < 15 or row[6] != "P":
            continue
        name = places.clean(row[1])
        try:
            lat, lon = round(float(row[4]), 5), round(float(row[5]), 5)
            population = int(row[14] or 0)
        except ValueError:
            continue
        if name:
            out[row[0]] = (lat, lon, kind_of(row[7], population), name)
    return out


def alternates(path, wanted):
    """{geoname id: {language: name}} from alternateNamesV2: only the app's languages, never a
    historic or colloquial name; the preferred name wins, else the first (the short ones last)."""
    best = {}
    for row in csv.reader(lines(path), delimiter="\t", quoting=csv.QUOTE_NONE):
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


def build(cities, alternate_names):
    """[(lat, lon, kind, ele, [names])] for places.write: the GeoNames name first, then the app's
    languages."""
    base = populated(cities)
    other = alternates(alternate_names, base)
    rows = []
    for geoname, (lat, lon, kind, name) in base.items():
        names = [name]
        for lang in places.LANGUAGES:
            n = other.get(geoname, {}).get(lang)
            if n and n not in names:
                names.append(n)
        rows.append((lat, lon, kind, "", names))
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


def main(cities, alternate_names, target, date="GeoNames"):
    rows = build(cities, alternate_names)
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
