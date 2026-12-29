# Data sources, licences and terms (#180)

Every outside data source or service that RidePlan (the app) or its data pipeline (GitHub
Actions and `data/`) uses, with the licence or terms it comes under, what it asks us to show,
and where the code does that. RidePlan itself is source available under PolyForm Noncommercial
1.0.0 (`LICENSE`); the libraries are listed in the app under Settings > About > Licences
(`Licences.kt`, checked by `data/test_licences.py`) and are not repeated here.

Checked on 2026-12-22 against the code of `main`. Terms change: the "terms" links are the
pages to re-read when a source is added or the use grows. What the app sends to each server is in
[PRIVACY.md](PRIVACY.md).

## At a glance

| Source | Used for | Licence or terms | Credit required |
|---|---|---|---|
| OpenStreetMap | roads, places, closures, speed cameras, ZTL, circuits, fuel stations | ODbL 1.0 | yes, share-alike on our packs |
| Geofabrik | download of OSM extracts (build only) | ODbL data; free download | no (the OSM credit covers it) |
| openstreetmap.fr | mirror of the extracts (build only) | ODbL data; free download | no |
| OpenFreeMap | online map and the offline map along a ride | OpenFreeMap terms, OpenMapTiles, ODbL | yes |
| Natural Earth | country borders (build) | public domain | no |
| GeoNames | world place search: places, passes, peaks, countries and regions with their names (build) | CC BY 4.0 | yes |
| Overpass API (and mirror) | details of a place, circuit check | ODbL data; usage policy | yes (OSM) |
| OpenStreetMap API | last resort for place details | ODbL data; API usage policy | yes (OSM) |
| Wikidata, Wikimedia Commons | photo of a viewpoint | CC0 (Wikidata); per-file licences (Commons) | yes, per photo |
| Open-Meteo | weather along a ride | CC BY 4.0, free tier non-commercial | yes |
| AWS Terrain Tiles (SRTM and other open DEMs) | elevation gain and highest point of a ride | public domain (SRTM, USGS 3DEP) and open licences per source | yes |
| EU Weekly Oil Bulletin | petrol price per EU country | CC BY 4.0 | yes |
| MIMIT prezzi carburanti | petrol price in Italy | IODL 2.0 | yes |
| Prix des carburants en France (data.gouv.fr) | petrol price per station in France | Licence Ouverte 2.0 | yes |
| MITECO Geoportal de gasolineras (Spain) | petrol price per station in Spain | Spanish public sector information reuse (Ley 37/2007, RD 1495/2011): attribution | yes |
| DGEG Precos dos Combustiveis (Portugal) | petrol price per station in Portugal | DGEG site terms: free reuse, identify DGEG, give date and time | yes |
| Toll rates | motorcycle toll per km | our own table, no source | no |
| Vosk speech models | offline voice commands | Apache-2.0 | yes (notice) |
| Nostr relays | share rides and photo spots, group positions | no data licence; each relay's own rules | no |
| GitHub | road data, price file, area index, updates | GitHub terms | no |
| Google Maps links | importing a shared stop list | Google terms; only the link is read | no |

## OpenStreetMap (and its extract providers)

* **Licence**: Open Database Licence (ODbL) 1.0, <https://opendatacommons.org/licenses/odbl/>.
  Copyright: <https://www.openstreetmap.org/copyright>.
* **What we use**: the whole road network and its tags for routing; fuel stations, viewpoints,
  photo spots, peaks and passes (`data/places.py`); seasonal closures, fixed speed cameras and
  ZTL zones (`data/road_notes.py`); off-road surface and bans; race circuits and place details
  (live, see Overpass).
* **What the licence asks**:
  * **Attribution**: "© OpenStreetMap contributors" wherever the data is shown or shared.
  * **Share-alike**: the Valhalla packs, the fuel lists and the road notes are a *derived
    database* of OSM. We publish them under the same licence, openly, in the GitHub Releases of
    this repository, and the Release text says so ("Data (c) OpenStreetMap contributors, ODbL
    licence"). Anyone can download them; nothing is behind a login.
  * **Produced works** (a route, a map image) need only the attribution, not share-alike.
* **Where the code honours it**:
  * Release text: the body written by `data/routing_releases.py`, `data/publish_planet.py` and the
    workflows (`routing-areas.yml`, `routing-data.yml`).
  * App: Settings > About > Licences > Data lists "OpenStreetMap contributors, ODbL 1.0"
    (`Licences.kt`); the map's "Map data credits" button (`MapChrome.kt`, `CompactAttribution`);
    "OpenStreetMap data of ..." under a computed route (`route_done_note`); "From OpenStreetMap"
    on closures, speed cameras, ZTL and off-road legends.
  * What leaves the phone: `OsmCredit.kt` adds "© OpenStreetMap contributors" to the ride sheet
    text (`StopPlan.kt`), the share preview (`SharePreviewUi.kt`) and a `<copyright>` element
    with the ODbL link in the exported GPX (`GpxExport.kt`), for rides computed on the phone.
    An imported GPX or KML keeps its own file and gets no credit from us.
* **Extract providers (build only)**:
  * **Geofabrik** (<https://download.geofabrik.de>): free extracts of OSM, same ODbL. Their
    site asks to be used reasonably (no mass mirroring; a monthly build of a few areas is fine).
    Terms: <https://www.geofabrik.de/geofabrik/openstreetmap.html>. The build checks the MD5 of
    every download (`data/fetch.sh`).
  * **openstreetmap.fr** (<https://download.openstreetmap.fr/extracts/>): the same data, used
    when Geofabrik is unreachable and for the Italy extract (`data/osm_mirrors.py`,
    `routing-data.yml`). Terms: <https://www.openstreetmap.fr/mentions-legales/>.
  * The extracts are listed in the app as "Geofabrik extracts, ODbL 1.0".

## OpenFreeMap (map tiles and style)

* **What**: the vector tiles and the "Liberty" and dark styles
  (`MapDefaults.STYLE`, `DARK_STYLE` in `App.kt`), host `tiles.openfreemap.org`. Data is OSM
  rendered in the OpenMapTiles schema.
* **Terms**: <https://openfreemap.org/tos/>. The service is free with no key; attribution is
  required: "OpenFreeMap © OpenMapTiles Data from OpenStreetMap" (the style carries it).
  Offline downloads (checked 2026-11-24): at most **3,000 tiles and 50 MB per download**, at most
  **4 requests in parallel**, a **User-Agent that names the app**; bigger areas must be split
  into downloads each started by the user (`docs/OFFLINE-MAP.md`).
* **Where the code honours it**:
  * `MapTiles.kt`: `OPENFREEMAP_MAX_TILES`, `OPENFREEMAP_MAX_BYTES`, `OPENFREEMAP_MAX_PARALLEL`.
  * `RideMapDownloads.kt`: the map ahead of a ride is split into stretches within those limits,
    with the RidePlan User-Agent.
  * Attribution: the style's own attribution text is shown by the "Map data credits" button
    (`MapChrome.kt`); Licences lists OpenFreeMap.
* **Not shipped yet**: step 2 of the offline map (our own PMTiles cut from OpenFreeMap's weekly
  planet file, `OFFLINE-MAP.md`) is only designed. Before it ships, re-read the terms for
  re-hosting tiles; the ToS covers using the service, not republishing its tiles.

## Natural Earth (country borders)

* **Licence**: public domain, <https://www.naturalearthdata.com/about/terms-of-use/>. No credit is
  required.
* **Use**: the 1:10m "Admin 0 - Countries" polygons, simplified into the polyline text of
  `CountryBorders.kt` by `data/country_borders.py`, for country rules and border crossings.
* **Land of the world**: `data/world_land.py` simplifies the same polygons into `route/WorldLand.kt`, simplified to about 2 km:
  only to tell land from sea where there is no country outline, so that a ride does not change area at sea.
* **Credit anyway**: listed under Licences > Data ("Natural Earth, Public domain").

## GeoNames (world place search, #90)

* **Licence**: Creative Commons Attribution 4.0, <https://www.geonames.org/export/>. Reuse with
  credit and a note of changes. No key; the dumps are free to download.
* **Use**: `data/places_geonames.py` reads the `allCountries` dump and `alternateNamesV2` (only the
  app's five languages, never historic or colloquial names) and writes `places-world.tsv.gz` with
  `world.json` (size and SHA-256) on the `places-data` branch, built by
  `.github/workflows/places-world.yml` (manual run and the 5th of each month). The app downloads
  it once and keeps it, so a place anywhere in the world is found offline whether or not that area
  has road data. What it holds, measured on the dump of 2026-12-23 (716,000 places, **11.0 MB**,
  cap 20 MB):
  * populated places with a known population (about 520,000) as city, town, village or hamlet, and
    every administrative seat;
  * all 45,700 mountain passes, with elevation and up to two more names GeoNames lists without a
    language ("Stilfser Joch");
  * 123,000 peaks, mountains and volcanoes of 2,000 m or more (1,000 m would add about 150,000);
  * 239 countries and territories, placed at their **capital** (the `PPLC` of the same country,
    else the point GeoNames gives);
  * 3,800 first-level regions and 47,800 second-level ones (provinces), placed at the point
    GeoNames gives them, usually the seat.
  Left out: the 4.7 million GeoNames places with **no known population** (mostly unnamed
  hamlets of a few countries). Adding them gives 67.7 MB, over the cap, and there is no fair way to
  pick part of them. Villages and hamlets of a downloaded area come from its OSM place index.
* **Credit**: listed under Licences > Data ("GeoNames ... CC BY 4.0"). The file is a compacted
  derivative (fewer columns, five languages, three kinds): the Licences line says "compacted by
  RidePlan".
* **What the phone sends**: a plain GET of two files on `raw.githubusercontent.com`, no text typed.

## Overpass API, OpenStreetMap API (live, on request)

* **What**: `overpass-api.de` for race-circuit checks (`CircuitCheck.kt`) and the details of a
  viewpoint or photo spot (`PlaceInfo.kt`); the mirror `maps.mail.ru` when the main server is
  busy; `api.openstreetmap.org` as the last resort (`PlaceInfo.kt`, `OVERPASS_SERVERS`,
  `OSM_MAP`). One small request per tap; nothing in the background.
* **Terms**: Overpass main instance policy
  <https://wiki.openstreetmap.org/wiki/Overpass_API#Public_Overpass_API_instances> (a few
  thousand queries a day is the fair-use size; keep requests small); OSM API
  <https://operations.osmfoundation.org/policies/api/> (no heavy use; the app makes one request
  per sheet at most). Data is ODbL, so the OSM credit applies.
* **Where the code honours it**: one query per user action and a switch to turn the place
  details off ("Load details and photo online"); the plain `RidePlan` User-Agent is sent on place
  requests (`WeatherFetch.kt`). Credit: place sheet text "what OpenStreetMap knows".

## Wikidata and Wikimedia Commons (photo of a viewpoint)

* **Licence**: Wikidata is CC0. Each Commons file has its own licence and author
  (CC BY, CC BY-SA, public domain...), <https://commons.wikimedia.org/wiki/Commons:Reuse_of_content_outside_Wikimedia>.
* **Use**: when the OSM element names a Wikidata item or a Commons file, the place sheet shows
  the thumbnail (`PlaceInfo.kt`, `COMMONS`, `WIKIDATA`; hosts `commons.wikimedia.org`,
  `upload.wikimedia.org`, `www.wikidata.org`).
* **Where the code honours it**: the sheet reads the file's author and licence from Commons
  (`Artist`, `LicenseShortName`) and shows "Photo: ..." (`place_photo_credit`) with a link to the
  file page.

## Open-Meteo (weather)

* **Licence**: forecast data CC BY 4.0, <https://open-meteo.com/en/license>. The **free API is
  for non-commercial use** and limited to about 10,000 calls a day for all users of one IP;
  terms <https://open-meteo.com/en/terms>.
* **Use**: `api.open-meteo.com/v1/forecast`, one request when a ride with a day is opened (or on Retry)
  (`RideWeather.kt`, `WeatherFetch.kt`). Coordinates are rounded; no key.
* **Where the code honours it**: the footer "Forecast from Open-Meteo for the time you pass
  here." on the ride sheet (`weather_footer`) and "Weather data by Open-Meteo.com" under
  Licences > Data.
* **Watch**: RidePlan is non-commercial (PolyForm NC), so the free tier fits. If a paid version
  or sponsorship ever exists (`COMMERCIAL.md`), a commercial Open-Meteo plan is needed first.

## Elevation data (terrain tiles, #84)

* **Source**: the public "Terrain Tiles" dataset of the AWS Open Data programme, the Skadi layer:
  one gzipped SRTM `.hgt` file per 1 degree square, global, no key, no account
  (<https://registry.opendata.aws/terrain-tiles/>,
  `https://s3.amazonaws.com/elevation-tiles-prod/skadi/N46/N46E010.hgt.gz`). The tiles blend SRTM
  (public domain, NASA/NGA, distributed by USGS) with other open models where SRTM has no coverage
  or is weak: USGS 3DEP and GMTED2010 (public domain), Copernicus EU-DEM, ArcticDEM, Canadian CDED
  (Open Government Licence - Canada), Geoscience Australia, LINZ, Kartverket, Environment Agency and
  others. Each has its own credit line: the list is kept by the dataset's maintainers at
  <https://github.com/tilezen/joerd/blob/master/docs/attribution.md> and is what we repeat.
* **Use**: `ElevationDownloads.kt`. Only while navigating, in the background, for the squares a
  ride crosses, never on its own. The tile name is the only thing in the request (e.g.
  `N46E010`); the route and the rider's position never leave the phone. A tile is stored as 3
  arc-second samples (about 90 m) in the app's files, capped at 150 MB with the oldest used going
  first, and removed by "Delete all data". The host is one constant (`URL_BASE`) so the tiles can
  move to our own host later.
* **Where the code honours it**: Settings > About > Licences > Data lists the terrain data with a
  link to the full list of credits (`Licences.kt`). The elevation numbers are computed on the phone
  and are not part of the shared GPX; the shared ride text carries only the figures.
* **Watch**: the figures are estimates (a DEM is 30 to 90 m wide and has voids and errors on bridges
  and in tunnels); the app says "gain" and "max altitude", not a surveyed height. Switches: Settings >
  Maps and data > "Download elevation data", "Show elevation gain and altitude", "Include in shared text".

## Fuel prices and toll rates (`prices.json`, #436)

* **EU Weekly Oil Bulletin**, European Commission, CC BY 4.0 (reuse with credit and a note of
  changes), <https://energy.ec.europa.eu/data-and-analysis/weekly-oil-bulletin_en>: petrol
  (Euro-super 95) per country. Read by `data/prices.py`.
* **MIMIT "prezzi carburanti"**, Italian Ministry of Enterprises, IODL 2.0 (Italian Open Data
  Licence: reuse with credit), <https://www.mimit.gov.it/it/open-data/elenco-dataset/carburanti-prezzi-praticati-e-anagrafica-degli-impianti>:
  the median self-service petrol price in Italy, and (#743) the self-service petrol price of each
  station joined with the station registry (`anagrafica_impianti_attivi.csv`: position, brand),
  published as 1-degree tiles under `stations/it/` of the `prices-data` branch (format in
  `data/PRICES.md`). Changes made: only self-service petrol, coordinates rounded to 1e-5 degrees,
  tiled, rows with an implausible price, position or age dropped. Read by `data/prices.py`.
* **Ministere de l'Economie, "Prix des carburants en France, flux instantane"** (data.gouv.fr /
  data.economie.gouv.fr), Licence Ouverte 2.0 (reuse with credit and a note of changes),
  <https://www.data.gouv.fr/datasets/prix-des-carburants-en-france-flux-instantane-v2-amelioree>
  (feed `https://donnees.roulez-eco.fr/opendata/instantane`, a ZIP with one XML): the latest price
  of each station, published as 1-degree tiles under `stations/fr/` of the `prices-data` branch
  (#750, format in `data/PRICES.md`). Changes made: of the two Euro-super 95 prices the cheaper is
  kept (SP95-E10, or SP95 when the station has no E10), the feed has no self-service flag or brand
  (prices are self-service by default, brand left empty), coordinates converted from 1e-5 degrees,
  stations outside metropolitan France with Corsica dropped, rows with an implausible price or age
  (more than 14 days) or far from the national median dropped, tiled. Read by `data/prices.py`.
* **Ministerio para la Transicion Ecologica y el Reto Demografico (MITECO), Geoportal de
  gasolineras / "Precio de carburantes en las gasolineras espanolas"** (#934), no key,
  <https://geoportalgasolineras.es>, REST feed
  `https://sedeaplicaciones.minetur.gob.es/ServiciosRESTCarburantes/PreciosCarburantes/EstacionesTerrestres/`
  (JSON, every land station, one date for the whole feed). Terms: general reuse regime of Spanish
  public sector information (Ley 37/2007, RD 1495/2011): reuse allowed, cite the source and the
  date, do not alter the meaning, do not imply endorsement. The Ministry page states no named
  licence (checked 2026-12-25): confirm before relying on it. Published as 1-degree tiles under
  `stations/es/`. Changes made: of the two Euro-super 95 prices the cheaper is kept (95 E10, or 95 E5),
  restricted-sale stations dropped, decimal commas converted, brand tidied, coordinates rounded to
  1e-5 degrees, rows with an implausible price or position or far from the national median
  dropped, tiled. Read by `data/prices.py`.
* **Direcao-Geral de Energia e Geologia (DGEG), Precos dos Combustiveis** (#934), no key,
  <https://precoscombustiveis.dgeg.gov.pt>, the JSON search the public site itself calls:
  `https://precoscombustiveis.dgeg.gov.pt/api/PrecoComb/PesquisarPostos?idsTiposComb=3201&qtdPorPagina=100000&pagina=1`
  (every station with a "Gasolina simples 95" price, about 2900, with position, brand, price in EUR
  with a decimal comma and the day and time of the last update). Terms (the site's "Politica de
  Privacidade e Seguranca", checked 2026-12-25): information free and usable freely; reuse must
  identify DGEG, give the date and time of the last price update and reproduce the information
  faithfully; content under copyright; prices are the responsibility of the station holders. No
  named licence, and the API is undocumented: confirm with `precoscombustiveis@dgeg.gov.pt` before
  relying on it. Published as 1-degree tiles under `stations/pt/`. Changes made: 95 petrol only,
  brand tidied, coordinates rounded to 1e-5 degrees, rows with an implausible price or position,
  older than 14 days or far from the national median dropped, tiled. Read by `data/prices.py`.
  Not used: Austria (E-Control's Spritpreisrechner FAQ says its data may not be reused by third-party
  apps or sites, and there is no official API or terms), Germany (Tankerkoenig needs a key) and
  Slovenia (goriva.si allows reuse with credit, but its API needs an account and key from the ministry,
  and its station prices carry no date),
  Croatia (the ministry's price finder mzoe-gor.hr serves a public `data.gz` with coordinates, but it
  has no date on any price, no stated terms of reuse and no data.gov.hr dataset), Greece (only daily
  PDF averages, no per-station data), Denmark (no national register: each brand runs its own API with
  its own format and terms), Luxembourg (only monthly national averages), Belgium (only EU Oil Bulletin
  averages), the Netherlands (CBS publishes monthly averages only) and Switzerland (no open
  per-station source found).
* **Toll rates**: `data/toll-rates.json`, kept by hand. No operator publishes motorcycle rates as
  open data; every row carries its date and a source note, most are marked "approximate"
  (`data/PRICES.md`). Rates are facts, but see the gaps below.
* **Where the code honours it**: Licences > Data lists both price sources with their licences;
  the source names, licences and URLs are also written into `prices.json`
  (`data/prices.py`); the daily file is published on the `prices-data` branch by
  `.github/workflows/prices.yml`.

## Vosk speech models (offline voice commands)

* **Licence**: Apache-2.0 for the small models used (`vosk-model-small-en-us-0.15`,
  `-it-0.22`, `-de-0.15`...), <https://alphacephei.com/vosk/models>. The library (Vosk, Kaldi) is
  Apache-2.0 too.
* **Use**: downloaded only when the rider taps Download in the voice settings, from
  `alphacephei.com`, with a size and SHA-256 check (`OfflineVoice.kt`, `VoskModels.kt`).
* **Where the code honours it**: Licences lists "Vosk" and "Vosk speech models"; the voice
  settings note names alphacephei.com and Apache 2.0 (`voice_model_note`).

## Nostr relays (social sharing)

* **What**: default relays `wss://relay.damus.io`, `wss://nos.lol`, `wss://relay.primal.net`,
  `wss://offchain.pub` (`Relays.kt`); the rider can change the list. Used for published rides,
  photo spots, follow links and the encrypted ride-group positions.
* **Licence**: none for the protocol or the events. Each relay has its own rules and may keep or
  delete events at will; a published ride is public by design. There is no contract with any of
  them, and none is needed to use the app.
* **Where the code honours it**: publishing is off by default and says what becomes public
  (`docs/social.md`, `docs/PRIVACY.md`); private zones and the first and last kilometres are cut
  before publishing.

## GitHub (hosting, not a data source of its own)

* **Used for**: the routing Releases (`routing-<area>-<run>-<attempt>`), the area index
  (`routing-index-data` branch), the price file (`prices-data` branch), update checks
  (`api.github.com`) and the build runners.
* **Terms**: GitHub Terms of Service and Acceptable Use, <https://docs.github.com/en/site-policy>.
  There is no published bandwidth cap for public Releases, but they are not a general CDN:
  `WORLDWIDE-COVERAGE.md` keeps the file and size limits in view. The build fails before it
  publishes when a limit would be hit.

## Google Maps links

* The app reads a pasted or shared Google Maps link (`maps.app.goo.gl`, `google.com/maps`) to
  get its stops. It does not use the Google Maps API, tiles or data, and does not store Google
  content beyond the stops the rider imports.
* **Terms**: <https://www.google.com/intl/en/help/terms_maps/>. No credit is required for
  following a link the rider provides.

## Bike models and maintenance limits (`bike-models.json`, #1043)

Collected by this project, from the manuals of the manufacturers. No collection made by others is
used, not even as a starting point.

- Only the figures are taken (km, months, engine, drive, tank): no text, tables or drawings.
- Every model names the manual: title, edition and page. The rider sees them next to the limits.
- `url` is set only to a page of the manufacturer; it stays null when the manual was read elsewhere.
- Every figure is read twice, on the page itself: text taken out of a PDF can shift the rows of a table.
- Distances stay as the manual gives them. A manual for another market can have other intervals.
- A manual with no date printed has no `edition`. Its model gets only the current year, and only if it is in the current range;
  a manual the importer files under a year, or put online in one, starts from that year.
- A task is either a job of the service (`jobs`) or on its own (`others`), never both: the app would hide the second one.
- A model whose oil interval cannot be read is left out. A `twoStroke` has no oil to change.
- What the manual does not say stays out, and the app calls its own values "suggested".
- A model with no manual is left out: the rider adds it by hand.
- A site that refuses programs, asks for an account or a licence is not read by a program.
- The file is `shared/src/commonMain/composeResources/files/bike-models.json`, one model a line. It ships with the app,
  and the app downloads the one of the `main` branch (at most once a week, when a bike is added): a merged change
  reaches every rider without a release. Keep its path and `version`, and raise `revision` with every change, or the app keeps
  the older one. `BikeModelsFile` leaves out a model with an impossible figure, `BikeModelsDataTest` fails on it.
- The manuals themselves are never stored in the repository: they belong to the manufacturers.

| Models | Manual | Read on | Official link |
|---|---|---|---|
| BMW Motorrad, 2018-2027 | rider's manuals, maintenance schedule read by eye | 2026-12-29 | https://manuals.bmw-motorrad.com/ |
| KTM road models, 2010-2027 | owner's manuals, service schedule | 2026-12-29 | https://www.ktm.com/en-int/service/manuals.html |
| Voge, current models | Italian manuals and maintenance tables, read by eye | 2026-12-29 | https://vogeitaly.it/ |
| Yamaha motorcycles and scooters, 2010-2026 | owner's manuals, periodic maintenance charts | 2026-12-29 | https://www.yamaha-motor.eu/gb/en/service-support/owner-manuals/library/ |
| Benelli, 2008-2026 | owner's manuals, maintenance tables | 2026-12-29 | https://media.benellimoto.com/ |
| CFMoto, 2022-2026 | owner's manuals of the importers of Sweden, Estonia, Croatia and Romania | 2026-12-29 | https://cfmoto.se/manualer/ |
| Ducati Hypermotard 698 Mono and V2, 2024-2026 | owner's manuals, downloaded by hand | 2026-12-29 | https://www.ducati.com/ww/en/service-maintenance/manuals-genuine-parts-and-maintenance-schedules |
| Fantic Caballero 500 and 700, Stealth, XEF and XMF 125 | owner's manuals of the Japanese importer | 2026-12-29 | https://motorists.jp/manual-dl/ |
| Honda, 1996-2026 | owner's manuals of Honda Spain | 2026-12-29 | https://motos.honda.es/manuales/ |
| Husqvarna and GasGas road models, 2016-2027 | owner's manuals, service schedule | 2026-12-29 | https://www.husqvarna-motorcycles.com/en-gb/service/user-manuals.html |
| Kawasaki, 1995-2027, not every year | owner's manuals for Europe | 2026-12-29 | https://pws.ktivs.net/manuals |
| Kymco, 2011-2026 | manuals of the importers of Italy and, for models they do not have, Greece | 2026-12-29 | https://kymco.it/ |
| Moto Morini, 2022-2026 | owner's manuals, maintenance charts | 2026-12-29 | https://motomorini.eu/documents-and-reviews/ |
| Royal Enfield, 2016-2026 | owner's manuals for Europe | 2026-12-29 | https://www.royalenfield.com/ |
| Suzuki, 2016-2027 | owner's manuals of Suzuki Austria and Germany, chart for Europe | 2026-12-29 | https://www.suzuki.at/zubehoer-service/dokumente/motorrad/fahrerhandbuecher |
| SYM, 2021-2026 | manuals of the German importer and of the maker | 2026-12-29 | https://sym-motor.de/downloads/ |
| Zontes, 2020-2026 | manuals of the importers of Portugal and Mexico | 2026-12-29 | https://zontes.pt/ |
| Moto Guzzi V7 Racer, V7 Special, V7 Stone (2012) | workshop manual, 2012-07, p. 42 | 2026-12-29 | none yet: read on a site that is not the manufacturer's |

## Not used

Checked in the code on 2026-12-22: there is **no** external elevation service (elevation comes
from the OSM `ele` tag), no geocoding or search service (no Nominatim or Photon), no routing
service (Valhalla runs on the phone), no analytics, ads, crash reporting or advertising network.

## Adding a source

1. Read its licence and terms; write the row here and in the table at the top.
2. Add it to `Licences.kt` (data list) so the app credits it, and to `PRIVACY.md` if the app
   contacts a server.
3. Keep any limit the terms give in code (like `MapTiles.OPENFREEMAP_MAX_*`) with a test.
4. If the data is OSM-derived and we publish it, say "Data (c) OpenStreetMap contributors, ODbL"
   in the Release text.
