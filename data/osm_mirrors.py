"""Where else to fetch a Geofabrik extract when download.geofabrik.de is unreachable (#653).

  python3 data/osm_mirrors.py sources URL     one URL per line: URL first, then its mirrors

GitHub runners are sometimes refused by Geofabrik ("curl: (7) Failed to connect", for 16 minutes).
Public mirrors checked with curl -I (2026-12): no mirror copies Geofabrik's tree and its .md5 files
for the regions we use (ftp5.gwdg.de has only europe, germany and north-america; ftp.snt.utwente.nl
only europe and the planet). download.openstreetmap.fr publishes country and region extracts with an
.md5 next to each, under another layout (underscores, no "-latest"), so those are mapped explicitly.
The extents and the date differ a little from Geofabrik's (the fr Switzerland file is 9 days older
and bigger): a mirror is the last resort, never the first choice. Standard library only.
"""
import re
import sys

GEOFABRIK = "https://download.geofabrik.de/"
FR = "https://download.openstreetmap.fr/extracts/"

# Countries listed in https://download.openstreetmap.fr/extracts/europe/ (Geofabrik path: europe/<name>/<name>-latest).
FR_COUNTRIES = frozenset("""andorra austria belgium czech_republic denmark finland france germany gibraltar
guernesey ireland italy jersey luxembourg monaco netherlands norway poland portugal san_marino slovakia
spain sweden switzerland turkey ukraine vatican_city""".split())
# Geofabrik names that differ from the fr file name.
FR_RENAMED = {"great-britain": "united_kingdom"}
# The 22 French regions (old names, the same on both sides, hyphens become underscores).
FR_FRANCE = frozenset("""alsace aquitaine auvergne basse_normandie bourgogne bretagne centre champagne_ardenne corse
franche_comte haute_normandie ile_de_france languedoc_roussillon limousin lorraine midi_pyrenees
nord_pas_de_calais pays_de_la_loire picardie poitou_charentes provence_alpes_cote_d_azur rhone_alpes""".split())

_PATH = re.compile(r"^(?P<dir>(?:[a-z0-9-]+/)+)(?P<name>[a-z0-9-]+)-latest\.osm\.pbf$")


def mirrors(url):
    """Verified mirror URLs for a Geofabrik extract URL, best first. Empty when none is known."""
    if not url.startswith(GEOFABRIK):
        return []
    m = _PATH.match(url[len(GEOFABRIK):])
    if not m:
        return []
    parts = m["dir"].strip("/").split("/")
    name = m["name"].replace("-", "_")
    if len(parts) == 2 and parts == ["europe", m["name"]]:
        name = FR_RENAMED.get(m["name"], name)
        if name in FR_COUNTRIES or name == "united_kingdom":
            return [f"{FR}europe/{name}.osm.pbf"]
    if parts[0] == "europe" and len(parts) == 3 and parts[1] == "france" and parts[2] == m["name"] and name in FR_FRANCE:
        return [f"{FR}europe/france/{name}.osm.pbf"]
    return []


def sources(url):
    return [url] + mirrors(url)


def main(argv):
    if len(argv) != 3 or argv[1] != "sources":
        print(__doc__)
        return 2
    print("\n".join(sources(argv[2])))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
