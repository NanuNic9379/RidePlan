"""Where else to fetch a Geofabrik extract when download.geofabrik.de is unreachable (#653).

  python3 data/osm_mirrors.py sources URL     one URL per line: URL first, then its mirrors

A mirror that is two or more files (a Geofabrik extract that openstreetmap.fr offers only in pieces, for
example britain-and-ireland = united_kingdom + ireland) is one line with the files joined by "+": fetch.sh
downloads each piece, checks its .md5 and merges them with osmium (#666).

GitHub runners are sometimes refused by Geofabrik ("curl: (7) Failed to connect", for 16 minutes).
Public mirrors checked with curl -I (2026-12): no mirror copies Geofabrik's tree and its .md5 files
for the regions we use (ftp5.gwdg.de has only europe, germany and north-america; ftp.snt.utwente.nl
only europe and the planet). download.openstreetmap.fr publishes country and region extracts with an
.md5 next to each, under another layout (underscores, no "-latest"), so those are mapped explicitly.
The extents and the date differ a little from Geofabrik's (the fr Switzerland file is 9 days older
and bigger): a mirror is the last resort, never the first choice. Standard library only.

The other continents (#666): the same site has africa, asia, central-america, north-america, oceania,
russia and south-america trees. Every mirror below was checked with curl -I (the file and its .md5 answer)
on 2026-12-22 and its size is 0.9 to 1.3 times Geofabrik's, so it is the same cut (the fr files are always
a little bigger). Left out on purpose: Yukon, Prince Edward Island, Maluku and Papua (another cut), South
Africa and Lesotho (the fr South Africa is 1.4 times as big), the US states the site does not have, the
Indian zones (it has states), Greenland, Azerbaijan, Ukraine (broken file) and the other regions it lacks.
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

# fr tree of each Geofabrik continent directory.
FR_CONTINENTS = {"africa": "africa", "asia": "asia", "australia-oceania": "oceania", "central-america": "central-america",
                 "europe": "europe", "north-america": "north-america", "russia": "russia", "south-america": "south-america"}
# Geofabrik path (directories and name, the repeated last directory dropped) of the extracts whose fr file has
# the same name with hyphens as underscores, in the fr tree of the continent (africa/cape-verde -> africa/cape_verde).
FR_WORLD = frozenset("""africa/algeria africa/angola africa/benin africa/burkina-faso africa/burundi africa/cameroon
africa/cape-verde africa/central-african-republic africa/chad africa/congo-brazzaville africa/djibouti
africa/egypt africa/equatorial-guinea africa/eritrea africa/ethiopia africa/gabon africa/ghana africa/guinea
africa/ivory-coast africa/kenya africa/madagascar africa/malawi africa/mali africa/mauritania
africa/mauritius africa/morocco africa/mozambique africa/namibia africa/niger africa/nigeria africa/rwanda
africa/sao-tome-and-principe africa/seychelles africa/south-sudan africa/sudan africa/swaziland
africa/tanzania africa/togo africa/tunisia africa/uganda africa/zambia africa/zimbabwe asia/afghanistan
asia/armenia asia/bhutan asia/cambodia asia/china/anhui asia/china/beijing asia/china/chongqing
asia/china/fujian asia/china/gansu asia/china/guangdong asia/china/guangxi asia/china/guizhou
asia/china/hainan asia/china/hebei asia/china/heilongjiang asia/china/henan asia/china/hong-kong
asia/china/hubei asia/china/hunan asia/china/inner-mongolia asia/china/jiangsu asia/china/jiangxi
asia/china/jilin asia/china/liaoning asia/china/macau asia/china/ningxia asia/china/qinghai
asia/china/shaanxi asia/china/shandong asia/china/shanghai asia/china/shanxi asia/china/sichuan
asia/china/tianjin asia/china/tibet asia/china/xinjiang asia/china/yunnan asia/china/zhejiang
asia/east-timor asia/israel-and-palestine asia/japan asia/laos asia/lebanon asia/maldives asia/myanmar
asia/philippines australia-oceania/australia/new-south-wales australia-oceania/australia/northern-territory
australia-oceania/australia/queensland australia-oceania/australia/south-australia
australia-oceania/australia/tasmania australia-oceania/australia/victoria
australia-oceania/australia/western-australia australia-oceania/cook-islands
australia-oceania/marshall-islands australia-oceania/micronesia australia-oceania/nauru
australia-oceania/new-caledonia australia-oceania/niue australia-oceania/palau
australia-oceania/papua-new-guinea australia-oceania/samoa australia-oceania/solomon-islands
australia-oceania/tokelau australia-oceania/tonga australia-oceania/tuvalu australia-oceania/vanuatu
australia-oceania/wallis-et-futuna central-america/bahamas central-america/costa-rica
central-america/el-salvador central-america/honduras central-america/jamaica central-america/nicaragua
central-america/panama europe/germany/nordrhein-westfalen europe/poland/dolnoslaskie europe/poland/lubelskie
europe/poland/lubuskie europe/poland/malopolskie europe/poland/mazowieckie europe/poland/opolskie
europe/poland/podkarpackie europe/poland/podlaskie europe/poland/pomorskie europe/poland/slaskie
europe/poland/warminsko-mazurskie europe/poland/zachodniopomorskie europe/spain/andalucia
europe/spain/aragon north-america/canada/alberta north-america/canada/british-columbia
north-america/canada/manitoba north-america/canada/new-brunswick
north-america/canada/newfoundland-and-labrador north-america/canada/northwest-territories
north-america/canada/nova-scotia north-america/canada/nunavut north-america/canada/ontario
north-america/canada/quebec north-america/canada/saskatchewan north-america/mexico south-america/argentina
south-america/chile south-america/guyana south-america/paraguay south-america/suriname
south-america/venezuela""".split())
# Same cut, other path on the mirror.
FR_WORLD_RENAMED = {
    "africa/comores": "africa/comoros",
    "africa/congo-democratic-republic": "africa/congo_kinshasa",
    "australia-oceania/polynesie-francaise": "oceania/polynesie",
    "europe/georgia": "asia/georgia",
    "north-america/us/california": "north-america/us-west/california",
    "north-america/us/colorado": "north-america/us-west/colorado",
    "north-america/us/florida": "north-america/us-south/florida",
    "north-america/us/georgia": "north-america/us-south/georgia",
    "north-america/us/illinois": "north-america/us-midwest/illinois",
    "north-america/us/michigan": "north-america/us-midwest/michigan",
    "north-america/us/new-york": "north-america/us-northeast/new-york",
    "north-america/us/north-carolina": "north-america/us-south/north-carolina",
    "north-america/us/puerto-rico": "central-america/puerto_rico",
    "north-america/us/texas": "north-america/us-south/texas",
    "north-america/us/virginia": "north-america/us-south/virginia",
    "russia/central-fed-district": "russia/central_federal_district",
    "russia/far-eastern-fed-district": "russia/far_eastern_federal_district",
    "russia/north-caucasus-fed-district": "russia/north_caucasian_federal_district",
    "russia/northwestern-fed-district": "russia/northwestern_federal_district",
    "russia/siberian-fed-district": "russia/siberian_federal_district",
    "russia/south-fed-district": "russia/southern_federal_district",
    "russia/ural-fed-district": "russia/ural_federal_district",
    "russia/volga-fed-district": "russia/volga_federal_district",
    "south-america/brazil/centro-oeste": "south-america/brazil/central-west",
    "south-america/brazil/nordeste": "south-america/brazil/northeast",
    "south-america/brazil/norte": "south-america/brazil/north",
    "south-america/brazil/sudeste": "south-america/brazil/southeast",
    "south-america/brazil/sul": "south-america/brazil/south",
}
# The mirror has the extract in pieces: all of them are fetched and merged.
FR_COMBINED = {
    "africa/senegal-and-gambia": ("africa/senegal", "africa/gambia"),
    "asia/gcc-states": ("asia/bahrain", "asia/kuwait", "asia/oman", "asia/qatar", "asia/saudi_arabia", "asia/united_arab_emirates"),
    "asia/malaysia-singapore-brunei": ("asia/malaysia", "asia/singapore", "asia/brunei"),
    "australia-oceania/fiji": ("oceania/fiji_east", "oceania/fiji_west"),
    "australia-oceania/kiribati": ("oceania/kiribati_east", "oceania/kiribati_west"),
    "central-america/haiti-and-domrep": ("central-america/haiti", "central-america/dominican_republic"),
    "europe/britain-and-ireland": ("europe/united_kingdom", "europe/ireland"),
}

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
    key = world_key(url)
    if key in FR_COMBINED:
        return ["+".join(f"{FR}{piece}.osm.pbf" for piece in FR_COMBINED[key])]
    if key in FR_WORLD_RENAMED:
        return [f"{FR}{FR_WORLD_RENAMED[key]}.osm.pbf"]
    if key in FR_WORLD:
        parts = key.split("/")
        return [FR + "/".join([FR_CONTINENTS[parts[0]]] + [p.replace("-", "_") for p in parts[1:]]) + ".osm.pbf"]
    return []


def world_key(url):
    """directories/name of a Geofabrik extract URL, the last directory dropped when it repeats the name."""
    m = _PATH.match(url[len(GEOFABRIK):]) if url.startswith(GEOFABRIK) else None
    if not m:
        return ""
    parts = m["dir"].strip("/").split("/")
    return "/".join(parts if parts[-1] == m["name"] else parts + [m["name"]])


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
