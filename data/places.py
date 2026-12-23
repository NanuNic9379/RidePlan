"""Place index for search while planning (#90). Standard library only.

  python places.py PLACES.geojsonseq OUT.tsv.gz OSM_DATE

The input comes from the full area extract, before it is cut down to roads:

  osmium tags-filter all.osm.pbf nwr/place=city,town,village,hamlet \
      n/natural=peak,volcano,saddle n/mountain_pass=yes \
      nwr/tourism=viewpoint nwr/historic=castle nwr/water=lake -o places.osm.pbf
  osmium export places.osm.pbf -f geojsonseq -x print_record_separator=false \
      --geometry-types=point,polygon -o places.geojsonseq

The output is one gzipped TSV per area, published next to road-notes.json and listed in
cells.json under "places" with its size and SHA-256. The app reads it offline and scans it line
by line, so it stays small: one line per place, coordinates rounded to about 1 m, only named
places, and the same place mapped twice (point and area) kept once.

  #rideplan-places 1 <osm date>
  lat  lon  kind  ele  names

kind: city, town, village, hamlet, peak, pass, viewpoint, castle, lake. ele: metres, or empty.
names: the local name first, then other names (name:en, name:it...) separated by "|".
"""
import gzip
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # also under `python -I`
from routing_data import centroid  # noqa: E402

# Change the number only if the app can no longer read the file.
HEADER = "#rideplan-places 1"

# Same cap as the app (PlaceIndex.MAX_BYTES): a bigger file would be refused on the phone.
MAX_BYTES = 32_000_000

# Other names kept next to the local one: the app's languages.
LANGUAGES = ("en", "it", "de", "fr", "es")

# The same place mapped twice (village node and village area): same kind and name within this
# many degrees (about 2 km).
SAME = 0.02

PLACE_KINDS = {"city": "city", "town": "town", "village": "village", "hamlet": "hamlet"}


def kind_of(tags):
    """The kind of place, or None for anything the index does not keep."""
    if tags.get("place") in PLACE_KINDS:
        return PLACE_KINDS[tags["place"]]
    if tags.get("mountain_pass") == "yes" or tags.get("natural") == "saddle":
        return "pass"
    if tags.get("natural") in ("peak", "volcano"):
        return "peak"
    if tags.get("tourism") == "viewpoint":
        return "viewpoint"
    if tags.get("historic") == "castle":
        return "castle"
    if tags.get("water") == "lake":
        return "lake"
    return None


def clean(text):
    """A name fit for one field: no tabs, no "|", single spaces."""
    return " ".join(str(text or "").replace("\t", " ").replace("|", " ").split())[:80]


def names_of(tags):
    """Local name first, then the other languages; empty when the place has no name."""
    first = clean(tags.get("name"))
    out = [first] if first else []
    for lang in LANGUAGES:
        other = clean(tags.get(f"name:{lang}"))
        if other and other not in out:
            out.append(other)
    return out


def elevation(tags):
    """Whole metres from the ele tag ("2621", "2621 m", "2621.5"), or "" when not readable."""
    m = re.match(r"^\s*(-?\d{1,4})(?:[.,]\d+)?\s*(?:m)?\s*$", str(tags.get("ele") or ""))
    return m.group(1) if m else ""


def places(path):
    """[(lat, lon, kind, ele, [names])] from a GeoJSON sequence, without duplicates."""
    out, seen = [], set()
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip().lstrip("\x1e")
            if not line:
                continue
            feature = json.loads(line)
            tags = feature.get("properties") or {}
            kind = kind_of(tags)
            names = names_of(tags)
            if not kind or not names:
                continue
            point = centroid(feature.get("geometry") or {})
            if not point:
                continue
            lon, lat = round(point[0], 5), round(point[1], 5)
            key = (kind, names[0].lower(), round(lon / SAME), round(lat / SAME))
            if key in seen:
                continue
            seen.add(key)
            out.append((lat, lon, kind, elevation(tags) if kind in ("peak", "pass") else "", names))
    return out


def write(path, rows, osm_date, max_bytes=MAX_BYTES):
    """Gzipped TSV, the same bytes for the same rows (no time in the gzip header)."""
    body = HEADER + "\t" + clean(osm_date) + "\n" + "".join(
        f"{lat}\t{lon}\t{kind}\t{ele}\t{'|'.join(names)}\n"
        for lat, lon, kind, ele, names in sorted(rows, key=lambda r: (r[2], r[4][0], r[0], r[1])))
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    with open(path, "wb") as f:
        with gzip.GzipFile(filename="", mode="wb", fileobj=f, compresslevel=9, mtime=0) as z:
            z.write(body.encode("utf-8"))
    size = os.path.getsize(path)
    if size > max_bytes:
        sys.exit(f"{path} is {size} bytes: the app reads at most {max_bytes}")
    return size


def main(source, target, osm_date):
    rows = places(source)
    size = write(target, rows, osm_date)
    kinds = {}
    for row in rows:
        kinds[row[2]] = kinds.get(row[2], 0) + 1
    print(f"{len(rows)} places, {size / 1e6:.2f} MB: " + ", ".join(f"{k} {n}" for k, n in sorted(kinds.items())))


if __name__ == "__main__":
    main(*sys.argv[1:4])
