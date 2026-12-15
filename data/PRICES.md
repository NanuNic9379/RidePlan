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
| Motorcycle toll rate per km | None: `data/toll-rates.json`, kept by hand | PolyForm Noncommercial 1.0.0 (this repository) | Approximate figures, not verified against the operators. |

Changes made to the data: averages and medians are computed and units are converted, as described
above. The app's Licences page credits both fuel sources.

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

## Running it locally

    python3 data/prices.py build prices.json
    python3 data/prices.py build prices.json --mimit=prezzo_alle_8.csv --bulletin=bulletin.xlsx --previous=old.json
    python3 -m unittest data/test_prices.py

If the schedule stops (GitHub turns schedules off after 60 days without activity in the
repository), turn it back on in Actions > Prices. The app keeps working with its last copy. A
failed scheduled run opens (or comments on) one "Prices build failed" issue.
