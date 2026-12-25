# Fuel prices and toll rates (#436)

The ride sheet estimates the fuel cost (#405) and the motorway tolls for a motorcycle (#404). The
prices and rates behind these estimates come from a small public file, `prices.json`. The app
downloads it at most once a day from the `prices-data` branch of this repository:

    https://raw.githubusercontent.com/NanuNic9379/RidePlan/prices-data/prices.json

It is a branch and not a Release because Releases of this repository are immutable: a file
uploaded to a Release can never be replaced, so a daily file cannot live there (the first
`prices` Release stayed empty for that reason). The branch holds one commit with `prices.json`,
force-pushed by the workflow on every run; the branch rules protect only `main`.

The **Prices** workflow (`.github/workflows/prices.yml`) rebuilds the file every day with
`data/prices.py`. The script uses only the Python standard library. Its tests are in
`data/test_prices.py`.

## In the app

- The download is a plain GET of a static file and sends nothing about the rider (see
  `docs/PRIVACY.md`). When "road data only on Wi-Fi" is on, the app waits for Wi-Fi. A failed
  download is retried after an hour at the earliest.
- The file is checked before it is used: schema version, country codes, dates, and prices and
  rates within sane ranges. A bad file is never kept. A single bad entry is dropped and the
  built-in value is used in its place.
- The last good copy stays on the phone. Offline, the app uses that copy. Before the first
  download, it uses the values built into the app (`PriceBooks.BUILT_IN` in
  `shared/.../route/PriceBook.kt`).
- Settings > "Update fuel prices and toll rates" turns the download off. The app then uses only
  the built-in values.
- A fuel price the rider typed is never replaced. The average is used only when the price field
  is empty, and the sheet shows its date ("prices of 6 Dec 2026"). The toll note shows the date
  of the rates.

## Sources

| Data | Source | Licence | Use |
|---|---|---|---|
| Petrol (Euro-super 95) per litre, EU-27 | European Commission, DG ENER, [Weekly Oil Bulletin](https://energy.ec.europa.eu/data-and-analysis/weekly-oil-bulletin_en), "Prices with taxes, latest prices" (XLSX) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), under the Commission's reuse policy ([legal notice](https://commission.europa.eu/legal-notice_en), Decision 2011/833/EU) | Average consumer price with taxes for the bulletin's Monday. Converted from EUR per 1000 l to EUR per litre and rounded to 0.001. |
| Petrol per litre, Italy | Ministero delle Imprese e del Made in Italy, [open data "Carburanti - prezzi praticati e anagrafica degli impianti"](https://www.mimit.gov.it/it/open-data/elenco-dataset/carburanti-prezzi-praticati-e-anagrafica-degli-impianti), `prezzo_alle_8.csv` | [IODL 2.0](https://www.dati.gov.it/iodl/2.0/) (attribution) | Median self-service petrol ("Benzina", `isSelf=1`) price of every station at 8:00 on the extraction day. More recent than the bulletin, so it replaces the bulletin's figure for Italy. |
| Petrol price per station, Italy (#743) | Same dataset: `prezzo_alle_8.csv` joined with `anagrafica_impianti_attivi.csv` (station registry with position and brand) | [IODL 2.0](https://www.dati.gov.it/iodl/2.0/) (attribution) | Latest self-service petrol price of every active station, with the date the station reported it. Published as the station tiles below. |
| Petrol price per station, France (#750) | Ministere de l'Economie, [Prix des carburants en France, flux instantane](https://www.data.gouv.fr/datasets/prix-des-carburants-en-france-flux-instantane-v2-amelioree) (`https://donnees.roulez-eco.fr/opendata/instantane`, ZIP with one XML) | [Licence Ouverte 2.0](https://www.etalab.gouv.fr/licence-ouverte-open-licence/) (attribution) | Latest SP95-E10 (or SP95) price of every station, with the date the station reported it. Published as the station tiles below. |
| Petrol price per station, Spain (#934) | Ministerio para la Transicion Ecologica y el Reto Demografico, [Geoportal de gasolineras](https://geoportalgasolineras.es) (`https://sedeaplicaciones.minetur.gob.es/ServiciosRESTCarburantes/PreciosCarburantes/EstacionesTerrestres/`, JSON) | Spanish public sector information reuse regime (Ley 37/2007, attribution and date); no named licence on the page | Latest 95 E10 (or 95 E5) price of every public-sale station, dated with the feed's date. Published as the station tiles below. |
| Petrol price per station, Portugal (#934) | Direcao-Geral de Energia e Geologia, [Precos dos Combustiveis](https://precoscombustiveis.dgeg.gov.pt) (`PesquisarPostos` JSON search of the site, fuel 3201 "Gasolina simples 95", no key) | DGEG site terms (no named licence): free reuse, identify DGEG, state the date and time of the last update, reproduce faithfully | Latest 95 petrol price of every station, with the date the station reported it (at most 14 days old). Published as the station tiles below. |
| Motorcycle toll rate per km | None: `data/toll-rates.json`, kept by hand | PolyForm Noncommercial 1.0.0 (this repository) | Approximate figures, not verified against the operators. |

Changes made to the data: averages and medians are computed and units are converted, as described
above. For the station tiles: only self-service petrol is kept (stations that report no self-service
price are left out), coordinates are rounded to 1e-5 degrees, prices to 0.001 EUR, stations are
split into 1-degree tiles, and rows are dropped when the price is out of range, more than 14 days
old, far from the national median or when the position is missing or outside Italy. France: of the
two Euro-super 95 prices the cheaper is kept (SP95-E10, or SP95 when a station has no E10), the
position is converted from 1e-5 degrees, and stations outside metropolitan France are dropped. The
app's Licences page credits all the fuel sources.

### Why the toll rates are not automatic

No motorway operator or authority in the countries covered (IT, FR, ES, PT, HR) publishes
motorcycle per-km rates as open data with a clear licence. The operators publish tariff tables
and calculators (for example Autostrade per l'Italia, the A22 PDF and the French concessions), but
not under a reuse licence. Rates averaged from those tables would be our own approximations
anyway. So the rates stay in `data/toll-rates.json`, each with its date and source, and the
workflow copies them into `prices.json`. To update one:

1. Edit `perKm`, `date` (YYYY-MM or YYYY-MM-DD) and, if needed, `source` and `note` in
   `data/toll-rates.json`.
2. Keep `TollRates.rates` in `shared/.../route/TollEstimate.kt` in step with it: those are the
   built-in values.
3. Merge to main. The workflow republishes the file on that push.

If an open source turns up for a country, add a parser to `prices.py` with its licence in
`SOURCES`, as for fuel.

## The file

```json
{
 "schema": 1,
 "generated": "2026-12-08",
 "fuel": {"IT": {"petrol": 1.893, "date": "2026-12-06", "source": "mimit"}},
 "tolls": {"IT": {"perKm": 0.08, "currency": "EUR", "date": "2026-12", "source": "approximate"}},
 "sources": {"mimit": {"name": "...", "url": "...", "licence": "IODL 2.0"}}
}
```

- `schema`: the app reads only version 1. A change that is not backward compatible needs a new
  number, and older apps will then keep their last copy or built-in values.
- Ranges checked by the script and by the app: petrol 0.3–5.0 EUR/l, tolls 0.005–0.5 per km.
- When a source is down, its countries keep the prices of the previous published file (the most
  recent date wins). Without any fuel price the build fails and nothing is published.

## Per-station prices: the station tiles (#743)

For the cheapest fuel stops the same branch holds small per-station price files for Italy
(`stations/it/`) and France (`stations/fr/`, #750). They sit next to `prices.json`:

    https://raw.githubusercontent.com/NanuNic9379/RidePlan/prices-data/stations/it/index.json
    https://raw.githubusercontent.com/NanuNic9379/RidePlan/prices-data/stations/it/43_10.json
    https://raw.githubusercontent.com/NanuNic9379/RidePlan/prices-data/stations/fr/index.json
    https://raw.githubusercontent.com/NanuNic9379/RidePlan/prices-data/stations/fr/48_3.json

The two countries use the very same format (schema 1, the same fields and ranges); only the folder
(`stations/<country, lower case>/`), the `country` field and the source differ, so the app needs no
change to read France: it asks for `stations/fr/index.json` for a route that touches France. France
adds nothing to the format and nothing that an older app would misread. Each country is split into **tiles of 1 degree x 1 degree**. A tile is named `<lat>_<lon>`, the two
integers being the floor of the latitude and the longitude of its south-west corner (`43_10` covers
43.0..44.0 N, 10.0..11.0 E; negative values keep their sign). The app works out on the phone which
tiles the route's bounding box touches and downloads only those, so no position or route is sent
and the server sees only the name of a tile. Real size on 21 Dec 2026, Italy: 71 tiles, 20 003 stations,
604 KB in all (266 KB gzip), the largest tile (`45_9`, Lombardy) 47 KB. France on 22 Dec 2026: 89
tiles, 8 658 stations, 463 KB on disk.

`index.json` (small, always downloaded first; it says which tiles exist and how fresh they are):

```json
{
 "schema": 1,
 "country": "IT",
 "extracted": "2026-12-21",
 "generated": "2026-12-22",
 "tileDeg": 1,
 "fuel": "petrol",
 "self": true,
 "tiles": {"43_10": 2, "45_9": 1},
 "sources": {"mimit": {"name": "...", "url": "...", "licence": "IODL 2.0"}},
 "attribution": "Prezzi: MIMIT, Osservatorio prezzi carburanti, IODL 2.0. Rielaborati da RidePlan: ..."
}
```

`<lat>_<lon>.json` (one line of compact JSON):

```json
{"schema":1,"country":"IT","tile":"43_10","extracted":"2026-12-21","fuel":"petrol","self":true,
 "brands":["Q8","Eni"],
 "stations":[[1,31000,52000,1789,0,0],[2,31000,52000,1899,2,1]],
 "source":"mimit"}
```

- `extracted`: the date of the MIMIT extraction (the prices are the state of 8:00 that day). `generated`
  (index only): the day the file was built, equal to or later than `extracted`.
- `brands`: the station flags (`Bandiera` of the registry, at most 40 characters) used in this tile.
  The French feed has no brand: `brands` is `[""]` and every station has index 0 (an empty brand is
  "unknown").
- Each station is an array of six integers `[id, latOff, lonOff, price, ageDays, brand]`:
  1. `id`: the MIMIT `idImpianto` (France: the `id` of the `pdv`), positive and unique in the tile.
  2. `latOff`: latitude in 1e-5 degrees **inside the tile**: `lat = tileLat + latOff / 100000`.
  3. `lonOff`: longitude in the same way, `lon = tileLon + lonOff / 100000`.
  4. `price`: self-service petrol (Euro-super 95, "Benzina") in thousandths of EUR per litre
     (`1789` is 1.789 EUR/L). The range is 300..5000. France: the cheaper of SP95-E10 and SP95 (see
     below).
  5. `ageDays`: whole days between the day the station reported the price (`dtComu`) and
     `extracted`, 0..14. The date of the price is `extracted - ageDays`.
  6. `brand`: index into `brands`.
- A station appears at most once: when MIMIT lists several self-service petrol prices for it, the
  most recent one is kept. A station with no self-service petrol price is not in the file.
- The ranges above are checked by the script (`validate_station_tile`, `validate_station_index`) and
  must be checked again by the app: a bad tile is dropped, the last good copy of it is kept. The
  app ignores a price older than 14 days at the day of the ride (age = ride date - price date) and
  warns after 3 days; it matches these stations to the OpenStreetMap fuel stations of the route
  within 150 m.
- `schema`: the app reads only version 1.
- If a source (MIMIT with its registry, or the French feed) cannot be read on a day, the workflow
  keeps that country's tiles published the day before (they carry their own `extracted` date) and
  `prices.json` is still published. The build never fails because of the tiles.
- Other fields of the index, for France: `"country": "FR"`, `extracted` is the latest price date in
  the feed (the feed is instant), `sources` holds `prix-carburants` and `attribution` is in French.
  Tile names can have a negative longitude: `44_-1` covers 44..45 N, 1..0 W (the offsets are still
  0..100000 from the south-west corner).

### France: which fuel, self-service

The feed (`PrixCarburants_instantane.xml`, ISO-8859-1) lists, per `pdv` (station): `id`,
`latitude` and `longitude` (in 1e-5 degrees, sometimes with decimals) and `prix` elements with
`nom` (Gazole, SP95, E10, E85, SP98, GPLc), `maj` (the time the station reported it) and `valeur`.
There is no self-service flag: prices are self-service by default in France (an attended price is
not distinguished), so the tiles keep `"self": true`. There is no brand either.

Choice for the Italian "Benzina" (Euro-super 95): per station the **cheaper of E10 and SP95**.
E10 (SP95-E10, up to 10 % ethanol) is the most common 95 in France (7 688 of 9 850 stations on 22 Dec
2026) and usually cheaper; 2 852 stations sell SP95 (E5) and 1 679 of them have no E10, so the
fallback keeps them. Caveat: some older motorcycles do not accept E10, and the tile does not say which
of the two the price is. SP98 is not used.

Attribution: the app's Licences page credits "Ministere de l'Economie, prix des carburants en France,
flux instantane" (Licence Ouverte 2.0) and states the changes above; `index.json` repeats the source,
licence and changes.
- Attribution: the app's Licences page credits MIMIT (IODL 2.0) and states the changes listed above;
  `index.json` repeats them in `sources` and `attribution`. Italy, France,
  Spain and Portugal only: Germany is not used (Tankerkoenig needs a key) and Austria forbids reuse
  (E-Control's Spritpreisrechner FAQ). Slovenia's goriva.si needs a ministry API key.
  Also checked and not used (#934): Croatia (mzoe-gor.hr `data.gz` has coordinates but no date per
  price and no terms of reuse), Greece, Luxembourg, Belgium, the Netherlands (averages only, no
  per-station data), Denmark (one API per brand, no national register) and Switzerland (nothing open).

## Running it locally

    python3 data/prices.py build prices.json
    python3 data/prices.py build prices.json --mimit=prezzo_alle_8.csv --bulletin=bulletin.xlsx --previous=old.json
    python3 data/prices.py build prices.json --mimit=prezzo_alle_8.csv --registry=anagrafica_impianti_attivi.csv --stations=stations
    python3 data/prices.py build prices.json --prix-carburants=PrixCarburants_instantane.zip --stations=stations
    python3 -m unittest data/test_prices.py

If the schedule stops (GitHub turns schedules off after 60 days without activity in the
repository), turn it back on in Actions > Prices. The app keeps working with its last copy. A
failed scheduled run opens (or comments on) one "Prices build failed" issue.
