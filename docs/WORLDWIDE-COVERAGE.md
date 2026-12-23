# Worldwide coverage of offline data (#14)

Status as of 22 December 2026 (Europe areas: #661; build analysis: #653). Numbers marked *measured* come from the published Release and
the workflow logs; numbers marked *estimate* are scaled from them and must be checked on the
first real build.

## What is published today

Road data (routing) for **6 of the 28 areas**; the map is still online (see `OFFLINE-MAP.md`, #1).
Every build is its own immutable Release `routing-<area>-<run id>-<attempt>` (#653); the index
`areas.json` on the `routing-index-data` branch points at the latest complete build of each area.
Numbers below are *measured* from the Releases (`gh release view`), the workflow runs
(`gh api .../actions/runs/<id>/jobs`) and `data/area_geometry.py` (read on 2026-12-22).

| Area | Build (Release tag) | Built (UTC) | Packs | Size | Biggest pack | Job time |
|---|---|---|---:|---:|---:|---:|
| `it` Italy | `routing-it-51008172230-1` | 2026-12-22 | 128 | 693 MB | 43.9 MB | 27 min |
| `alps` Alps | `routing-alps-50913684874-1` | 2026-12-21 | 68 | 581 MB | 35.0 MB | 43 min |
| `balkans` Balkans and Greece | `routing-balkans-50953320670-1` | 2026-12-22 | 191 | 780 MB | 19.3 MB | 63 min |
| `tr` Turkey | `routing-tr-50902469244-1` | 2026-12-21 | 163 | 430 MB | 19.3 MB | 20 min |
| `switzerland` Switzerland | `routing-switzerland-51011350932-1` | 2026-12-22 | 26 | 187 MB | 36.7 MB | 18 min |
| `malta` Malta | `routing-malta-50953320670-1` | 2026-12-22 | 7 | 3.9 MB | 3.2 MB | 3 min |
| **Sum of the six** | | | | **2,676 MB** | | |

* "Packs" counts the files of the Release (cell packs, `cells.json`, fuel lists); "Size" is the
  sum of all of them. Italy has 128 files because the cells moved from 1 to 2 degrees since the
  first build (176 files, 686 MB, November 2026); the old fixed Release `routing-data` is still
  read by old app versions.
* Earlier builds of the same areas are still on GitHub (Balkans 742 MB on 2026-12-21, Italy
  693 MB the same day); the app only uses the build the index names.
* Switzerland's first build (run 50953320670) failed after 21 min; the rerun (run 51011350932)
  succeeded.
* Tool versions: Valhalla 3.9.2 in Docker, the same as valhalla-mobile 0.6.6 in the app.
  Workflows: `routing-data.yml` (Italy), `routing-areas.yml` (every other area), by hand or
  monthly (#70).

### Total Europe size

| | Size | Status |
|---|---:|---|
| Built so far (6 areas) | 2.68 GB | *measured* |
| Not built yet: 22 areas (`iberia`, `france-north`, `france-south`, `benelux`, `uk-ireland`, `germany-nw`, `germany-east`, `germany-south`, `czechia-slovakia`, `austria-hungary`, `poland`, `nordics`, `norway`, `iceland`, `baltics`, `russia-northwest`, `russia-central`, `russia-south`, `romania`, `ukraine-belarus`, `caucasus`, `cyprus`) | about 11 GB | *estimate*: 35.4 GB of cut files (table below) times 0.3 |
| Europe, all 28 areas | **about 13 GB** | *estimate* |

The 0.3 is not tight. The packs of the four built areas that are not Italy are 0.26 (Switzerland),
0.36 (Balkans), 0.43 (Malta) and 0.61 (Turkey) times the estimated cut file, so the unbuilt
areas may come to 9-21 GB and Europe to 12-24 GB. Treat 13 GB as the low end until the
`west` and `north` batches are built. The sizes of two touching areas do not add up to the land
they cover: they overlap on purpose (next section), so the sum counts the border strips twice.

### Overlap between the built areas

From the outlines in `data/routing-areas.json` (`python3 data/area_geometry.py overlaps ...`;
width = how deep both outlines reach, capped at 100 km). The rule is at least 25 km along the
whole shared border (#660). These are outline widths: the packs of both areas hold roads there.

| Pair | Overlap width | Note |
|---|---:|---|
| `it` / `alps` | 100 km (cap) | the Alps outline is narrow on the Trieste karst (exception listed) |
| `it` / `switzerland` | 46 km | |
| `alps` / `switzerland` | 100 km (cap) | the Alps outline leaves out the Geneva basin (exception listed) |
| `alps` / `balkans` | 62 km | |
| `balkans` / `it` | 100 km (cap) | Apulia is in both (Bari - Durres ferry) |
| `balkans` / `tr` | 59 km | the Thrace land border is wide; thin only over the Aegean sea |
| `malta` | none | an island; no neighbour area |

Italy, the Alps and Switzerland are the biggest overlap: a ride from Milan to Zurich is in one
area (the smallest holding both stops is chosen), so nothing is downloaded twice for it.

Ratios to scale from (Italy, measured): routing packs are **about 0.33 times the PBF**;
extracted tiles about **0.8 times the PBF**.

### What a build costs on the free runner (measured)

* **Alps, run 46739595507 (2026-12-01, analysis #653)**: job 1 h 24 min, of which **download
  61 min** (Geofabrik is slow), filter 1.4 min, Valhalla build 7.5 min, cells 8.4 min, publish
  2 min. Compute is cheap; download and publish dominate. That led to the mirror list
  (`data/osm_mirrors.py`, #683).
* **Alps again, run 50913684874 (2026-12-21)**: job 43 min with the faster download.
* **Runner disk**: 145 GB root with about 94 GB free after cleanup, although the docs say 14 GB.
* The other measured job times are in the table above (Balkans 63 min for 780 MB of packs,
  Italy 27 min for 693 MB).

## Limits that shape the plan

* **GitHub Releases**: each file under 2 GiB; at most 1,000 files per Release. During an
  update the new packs sit next to the old ones until the manifest is replaced, so an area
  may have at most about 499 packs. No published total-size or bandwidth cap for public
  repositories, and no bill, but GitHub can object if Releases are used as a heavy CDN.
  `routing_data.py` now fails the build *before* publishing when either limit would be hit
  (`release_problems`).
* **Free runner**: 4 vCPU, 16 GB RAM, about 14 GB free on `/` (more after the cleanup step,
  plus `/mnt`), **6 hours per job**. Italy (2.1 GB) already needs swap.
* **One build per manifest**: cells of different builds must never be mixed (road and
  junction numbering at cell edges changes with every build, see `RoutingCells`). So any
  split into several builds means several independent areas, not one seamless grid.

## How big Europe and the world are

Geofabrik PBF sizes on 2026-11-24 and the scaled outputs (*estimate*):

| Area | PBF | Routing packs | Routing on phone (all) | 1-degree cells | Releases needed (≤ 499 packs) |
|---|---|---|---|---|---|
| Italy (today) | 2.1 GB | 0.69 GB (*measured*) | 1.7 GB | 158 | 1 |
| Alps | 2.2 GB | 0.58 GB (*measured*) | 1.8 GB | ~130 | 1 |
| Germany | 4.6 GB | 1.5 GB | 3.7 GB | ~110 | 1 |
| France | 4.8 GB | 1.6 GB | 3.8 GB | ~150 | 1 |
| Europe | 33.1 GB | ~11 GB | ~27 GB | ~2,000 | ≥ 5 |
| Planet | 96 GB | ~32 GB | ~77 GB | ~15,000 | ≥ 35 |

Map PMTiles (zoom 0-14, OpenMapTiles schema) are of the same order as the PBF: Italy about
1.5-2.5 GB, Europe about 30 GB, planet 80-100 GB (*estimate*).

Nobody downloads a whole area: a rider downloads the cells around a ride, typically
20-80 MB of road data plus 15-50 MB of map. The table matters for building and hosting,
not for the phone.

## Plan

### Phase 1: several areas instead of one (Europe, step by step)

1. **Areas file** `data/routing-areas.json`: a list of areas, each with id, Geofabrik (or
   openstreetmap.fr) source URL(s), bounding box and Release tag, for example
   `it` (today), `alps`, `fr`, `es-pt`, `de-at-ch`, `benelux`, `uk-ie`, `balkans`,
   `pyrenees`, `scandinavia`, `east`. Areas that cross borders are built on purpose
   (Alps, Pyrenees, Balkans), as #14 asks; they overlap with the country areas.
2. **Workflow matrix**: one job per area (same steps as today), each publishing to its own
   Release `routing-<area>` with its own `cells.json`. An area that would break a limit
   fails before publishing. Monthly schedule (`cron`) once the owner agrees; today it stays
   manual. Areas fitting the free runner: anything up to about 5-6 GB of PBF (Germany,
   France, Alps). Splitting bigger ones uses `osmium extract --bbox`.
3. **Index** `areas.json` in a small Release `routing-index`: per area its bounding box,
   build, total size and manifest URL.
4. **App**:
   * reads the index, picks the **smallest area whose cells cover every stop**
     (`RoutingCells.outside` is the check, already used to name uncovered stops);
   * keeps **one tile directory per area** (`routing/cells/<area>/`), so a ride in the Alps
     does not wipe the cells of Italy;
   * if no single area covers the ride, says which stops are outside (done now for the
     single area) and, later, offers the area covering most of them.
   * a **configurable mirror** URL (Settings, advanced) replaces the GitHub base URL.
5. **Europe**: done as 25 areas with border strips (#661), each under 5 GB of download, about
   16 runner hours a month: see "Europe: 25 areas" below.

### Phase 2: the map for the same areas

* Step 1 of `OFFLINE-MAP.md` (map along the ride from OpenFreeMap, within their offline
  limits) works worldwide from day one, with no build at all.
* Region maps: per area, `pmtiles extract` from OpenFreeMap's weekly planet PMTiles with
  range requests (no planet download on the runner), split into 4-degree blocks to stay
  under 2 GiB, published next to the routing packs. The alternative is Protomaps' daily
  planet builds (same technique, different schema, would need a Protomaps style instead of
  Liberty): not recommended, it would change the look of the map.
* Cutting PMTiles directly on the phone: possible in principle (PMTiles is range-request
  friendly), but needs a native PMTiles writer in the app; the MapLibre offline pack over
  OpenFreeMap (Step 1) already gives the "cut on the phone" result without new code.

### Phase 3: the world

* Continents in areas of at most about 5 GB of PBF: about 40-60 areas in total; the biggest
  countries (USA, Russia, Brazil, India, China, Canada) split by state or by grid with
  `osmium extract`.
* Full monthly rebuild: about 40-80 runner hours. Free on a public repository, but slow in
  the queue (20 parallel jobs at most). Alternatives in the decisions below.
* Hosting at this size (~32 GB routing + ~90 GB maps, ~70 Releases) is where GitHub becomes
  a risk; a mirror is advisable.

## Costs

| Option | Build | Storage | Bandwidth | Notes |
|---|---|---|---|---|
| GitHub Actions free + Releases (today) | 0 € | 0 € | 0 € | Limits above; GitHub may object at world scale |
| GitHub larger runner (16 cores, 64 GB) for one seamless Europe build | ~10 € per build (~2-3 h at about 0.06 $/min, check current price) | 0 € in Releases | 0 € | Needs a paid plan with a spending limit; avoids area splitting in Europe |
| Cloudflare R2 mirror | — | ~0.015 $/GB-month: Europe (~40 GB) ~0.6 $/month, world (~130 GB) ~2 $/month | Egress free; ~0.36 $ per million downloads | Account and card needed; configurable mirror in the app |
| Owner's PC builds | electricity | — | — | Europe needs ~64 GB RAM and ~200 GB disk; not automated |

Bandwidth reference: 10,000 active riders × ~300 MB a year ≈ 3 TB a year, free on GitHub and R2.

## What was added now

* `RoutingCells.outside(points)` and `outsideStops(...)`: the ride sheet names the stops
  that fall outside the published data, instead of "no data for this area" (`Coverage.kt`,
  tests in `CoverageTest`).
* The download card also shows the space the data takes on the phone (about 2.5 times the
  download).
* `routing_data.py`: `release_problems` stops a build that would exceed 2 GiB per file or
  1,000 files per Release before anything is uploaded. Note: changing this file triggers
  the routing-data workflow on the next push to `main` (a normal Italy rebuild, ~22 min).
* `MapTiles.kt`: tile counts for areas and ride corridors, used for the numbers above.

## Areas: first slice (Alps)

Owner decisions taken: order Alps, France, Spain-Portugal, Germany-Austria-Switzerland,
Balkans; GitHub Releases while Europe-only; one free runner per area.

* **Areas file** `data/routing-areas.json`: Italy (`it`, Release `routing-data`, still built by
  `routing-data.yml`, untouched) and the Alps (`alps`, Geofabrik `europe/alps-latest.osm.pbf`,
  2.34 GB on 2026-11-24, Release `routing-alps`). Each area has the `.poly` outline of its
  extract.
* **Workflow** `routing-areas.yml`: matrix with one free runner per area given by hand
  (`gh workflow run routing-areas.yml -f areas=alps`), same steps as Italy (cells, fuel lists,
  road notes, Release-limit check, MD5 check of the Geofabrik download), then the index job.
  A push to `main` that changes the areas file only refreshes the index; it never builds an area.
  Italy can not be built from here (`routing_areas.py matrix` refuses it).
* **Index** `areas.json` on the `routing-index-data` branch (in the Release `routing-index` until
  immutable releases, see below): per published area its id, name, the Release of its latest
  complete build, bounding box and outline (encoded polylines, 3 decimals; Alps 0.5 kB, Italy 2.5 kB).
* **App** (`RoutingAreas.kt`, `RouteService.kt`):
  * reads the index (keeps a copy for offline use); without it, only Italy as before;
  * prefers the area whose outline holds every stop: a 1-degree cell at the edge of an area
    exists even where only part of its roads was in the extract (Lugano in Italy's data);
  * among those, the smallest download (data already on the phone costs nothing), then the
    smaller area; a border cell of an area that does not hold every stop is never used (it has
    only that area's side of the roads);
  * a ride that no single area holds is split into legs, one area each (see below);
  * one folder per area: Italy stays in `routing/cells` (no re-download after the update),
    other areas in `routing/areas/<id>`; a new build wipes only its own area;
  * "Data on the phone" lists one item per area (named only when there are several);
  * old app versions keep reading `routing-data/cells.json`, which is not touched.
* **Alps build** (*measured*, run 50913684874, 2026-12-21): 43 min on the free runner, 68 files,
  581 MB of packs (the first estimate was 25-35 min and 0.75 GB).

### Rides across areas (`CrossArea.kt`)

Each area is its own build, so the engine cannot route from one into another. When no single
area holds every stop (Milan - Lugano: Italy holds Milan, only the Alps hold Lugano):

* **Legs**: the stops are split into consecutive legs, each inside one area's outline. A leg
  goes on as long as its area holds the stops in a row (the area holding more of them first,
  then the smaller). If the next stop is in both areas the ride changes area there.
* **Hidden junction**: otherwise a point inside both outlines, near the straight line between
  the two stops: the first one at least 10 km inside both, or the deepest (at least 1 km);
  if the line misses the overlap, up to 80 km to the side, the smallest detour. The junction is
  a stop for the engine only: never in the stop list, the GPX or a link.
* **Routing**: each leg with its own area's tiles; the shapes, km, times, turn instructions
  (no arrival or departure at a junction), speed limits and unpaved stretches are joined into
  one route. The download offer covers the cells of each area along its legs.
* **Navigation**: re-routing on the move uses the data on the phone the same way, so the first
  leg is the area of the current position.
* **No way across**: a stop in no area, or two areas that do not overlap, names the stops
  outside the data, as before. Without the index (only Italy, no outline) the country decides:
  a stop abroad is named, its part needs another area.

Not done yet: a mirror URL, the next areas (add an entry to
`routing-areas.json` and run the workflow).

### Ferries, the Balkans and Turkey (#270)

Field report: Bari - Tirana could not be planned, and a ride in Turkey said only "no data".

* **Ferries survive the build.** Both workflows keep `w/route=ferry r/route=ferry` in the
  road filter, Valhalla builds them into the tiles and the motorcycle costing uses them
  (unless "avoid ferries" is on). The sea cells on the straight line between two stops are
  part of the download, and the 5,000 km motorcycle distance limit is far away.
* **But a ferry only joins the shores of one build.** Areas join only where their outlines
  overlap (hidden junction above), never across the sea, and `routing_data.py` drops the ferry
  ends outside an outline. Bari - Durres needs one build holding Apulia *and* Albania.
* **Area `balkans`** (Release `routing-balkans`): eleven Geofabrik extracts merged with
  `osmium merge` (`sources` in `routing-areas.json`): Southern Italy, Albania, Montenegro,
  Kosovo, North Macedonia, Bosnia and Herzegovina, Serbia, Croatia, Slovenia, Greece, Bulgaria.
  About 2.0 GB of PBF on 2026-12-08, the size of Italy (about 21 min, *estimate*). Its outline,
  `data/outlines/balkans.poly`, is the union of the eleven Geofabrik `.poly` files (Apulia and
  the Balkans are two parts, the sea between them is under the 0.1 degree margin, so the
  Adriatic and Ionian ferry cells are kept). It overlaps Italy (Bari, Naples) and the Alps
  (Slovenia, Croatia), so rides from the north join there.
  To redraw it: download the `.poly` of each extract, `shapely.ops.unary_union`, drop holes
  smaller than 0.001 square degrees, write it in Osmosis `.poly` format.
* **Area `tr`** (Turkey, builds `routing-tr-<run>-<attempt>`; the fixed `routing-tr` is an empty
  immutable Release left by run 50881082777 and is never used): one extract, 655 MB (about 8 min, *estimate*).
  Its outline overlaps the Balkans one along the Greek and Bulgarian borders (Thrace and the
  Aegean coast, about 0.7 square degrees), on the straight line Thessaloniki - Istanbul too,
  so that ride goes from `balkans` into `tr` through a hidden junction. Cyprus is not built.
* **The app names what is missing.** When a stop, or the land between two covered stops, has
  no area, the message names the country ("Turkey is not covered yet", `MissingCoverage.kt`)
  from the bundled country outlines; Turkey and Cyprus are outlined only to be named (no
  rules, no warnings). A stop at sea still names the stops, as before.

To publish: `gh workflow run routing-areas.yml -f areas=balkans,tr` (the index is refreshed at
the end of the run). Check Bari - Tirana (ferry Bari - Durres), Brindisi - Igoumenitsa, a ride
inside Istanbul, Thessaloniki - Istanbul (junction in Thrace).

## Europe: 25 areas (#661)

Phase 1 covers Europe with the areas below (the figures in the Time column are *estimates*; the measured ones are at the top), each its own build on one free runner. They are written
by `data/europe_areas.py` (run by hand, needs `shapely`; never by a workflow) into
`data/routing-areas.json` and `data/outlines/<id>.poly`. Italy (`it`) and the Alps (`alps`) keep
their extract and outline; the Balkans (`balkans`) and Turkey (`tr`) keep their ids and old
Release tags but are now built like the others.

**How an area is made.** `core`: the Geofabrik extracts the area is for. `carry`: extracts of a
neighbour, downloaded only for a **border strip 35 km deep**; an extract with Geofabrik
subregions is replaced by the subregions that meet the strip (Bavaria becomes Upper Palatinate,
Lower Bavaria...). The workflow merges every source (`osmium merge`) and, as the area has
`"clip": true`, cuts the merged file to the outline (`osmium extract -p`, `smart` strategy, so
boundaries crossing the outline stay whole). The outline is the core grown by 35 km, cut to where
the downloaded extracts have data: data and outline agree, so the app never picks an area for a
stop its data does not hold.

**Overlap (#660).** A ride crossing a border is split at a hidden junction at least
`CrossArea.DEEP_KM` (10 km) inside both outlines. So every two areas that touch overlap by at least
**25 km along their whole shared border**; only one side carries the strip (the cheaper one), so
the overlap is about 35 km. `data/area_geometry.py` (standard library) checks every pair on a 4 km
grid: the deepest place in both outlines must be at least 12.5 km from both edges, and every place
in both must be within 40 km of such a deep place (a sliver elsewhere on the border is a "thin
place"; up to 8 are tolerated where three borders meet). Pairs that need no strip are listed in
`overlap_exceptions` with the reason: they meet only at sea, or the land there is narrower than the
strip (the Pasvik valley between Norway and Russia, the Trieste karst in the Alps outline), or they
are not neighbours (two strips touching). `data/test_area_geometry.py` runs the check in CI, with
110 probe places (capitals, border towns, islands) that must each be in some outline.

```sh
python3 data/area_geometry.py overlaps data/routing-areas.json   # every pair, its width and thin places
python3 data/area_geometry.py covers data/routing-areas.json     # probe places in no outline
```

**Sea crossings.** Areas never join across the sea, so both ends of a frequent ferry are in one
area: the United Kingdom and Ireland include Nord-Pas-de-Calais (Dover - Calais, the tunnel), the
Nordics include Estonia (Helsinki - Tallinn), the Balkans include Apulia (Bari - Durres, #270).
Other ferries (Germany - Scandinavia, Italy - Greece, the Channel west of Calais) are inside one
area only when both shores happen to be; a ride using them shows the stops outside.

**Sizes.** Download = sum of the extracts (Geofabrik, December 2026); cut = estimate of the merged
file after the cut (each extract counted by the share of its outline inside the area's outline).
Time is an *estimate* scaled from the measured builds (#653, run 50902469244): Balkans as merged
before, 2.0 GB, 34 min (download 8, tiles 7, cells 6.5, publish 9; 186 files, 708 MB released);
Turkey 0.66 GB, 20 min (163 files, 410 MB); Italy 2.3 GB, 47 min (128 files). Formula: 5 min +
6 min per GB downloaded (download and cut) + 12 min per GB cut (filter, tiles, cells, publish).
Every area is far under the 330-minute job limit; `test_area_geometry.py` keeps each under 5 GB of
download and 3.5 GB cut. The first builds write the real numbers (build report below).

| Area | Name | Batch | Download | Cut | Strips carried | Time |
|---|---|---|---:|---:|---:|---:|
| `balkans` | Balkans and Greece | southeast | 3.3 GB | 2.2 GB | 3 | ~51 min |
| `tr` | Turkey | southeast | 1.2 GB | 0.7 GB | 2 | ~21 min |
| `switzerland` | Switzerland | central | 1.8 GB | 0.7 GB | 2 | ~24 min |
| `iberia` | Spain and Portugal | west | 1.9 GB | 1.9 GB | 0 | ~40 min |
| `france-north` | France north | west | 4.2 GB | 3.0 GB | 5 | ~67 min |
| `france-south` | France south | west | 4.6 GB | 2.7 GB | 9 | ~65 min |
| `benelux` | Belgium, Netherlands and Luxembourg | west | 4.3 GB | 2.8 GB | 10 | ~64 min |
| `uk-ireland` | United Kingdom and Ireland | west | 2.9 GB | 2.9 GB | 0 | ~57 min |
| `germany-nw` | Germany north-west | central | 3.1 GB | 2.0 GB | 6 | ~48 min |
| `germany-east` | Germany east | central | 1.5 GB | 1.2 GB | 3 | ~28 min |
| `germany-south` | Germany south | central | 3.6 GB | 2.6 GB | 6 | ~57 min |
| `czechia-slovakia` | Czechia and Slovakia | central | 3.8 GB | 2.0 GB | 11 | ~52 min |
| `austria-hungary` | Austria and Hungary | central | 4.2 GB | 1.7 GB | 10 | ~51 min |
| `poland` | Poland | central | 2.1 GB | 2.1 GB | 0 | ~43 min |
| `nordics` | Denmark, Sweden and Finland | north | 4.5 GB | 2.8 GB | 6 | ~65 min |
| `norway` | Norway | north | 1.4 GB | 1.4 GB | 0 | ~30 min |
| `iceland` | Iceland and Faroe Islands | north | 0.1 GB | 0.1 GB | 0 | ~6 min |
| `baltics` | Estonia, Latvia and Lithuania | north | 1.8 GB | 0.6 GB | 5 | ~23 min |
| `russia-northwest` | Russia north-west | north | 3.1 GB | 0.8 GB | 5 | ~25 min |
| `russia-central` | Russia centre | north | 3.2 GB | 1.0 GB | 4 | ~30 min |
| `russia-south` | Russia south and Volga | southeast | 1.4 GB | 1.3 GB | 2 | ~29 min |
| `romania` | Romania and Moldova | southeast | 1.2 GB | 0.6 GB | 3 | ~19 min |
| `ukraine-belarus` | Ukraine and Belarus | southeast | 3.4 GB | 1.6 GB | 10 | ~44 min |
| `caucasus` | Georgia, Armenia and Azerbaijan | southeast | 0.9 GB | 0.2 GB | 1 | ~13 min |
| `cyprus` | Cyprus | southeast | 0.0 GB | 0.0 GB | 0 | ~6 min |
| `malta` | Malta | southeast | 0.0 GB | 0.0 GB | 0 | ~5 min |

Total about 16 runner hours a month for the 25 areas (free on a public repository), plus
Italy and the Alps. Released packs are about 0.3 times the cut file: about 15 GB for Europe.

**Build report (#659).** Every build samples memory, swap and disk every 15 s and marks the start
of each step (`data/build_report.py`). At the end, also when a step failed or timed out, the job
summary shows the minutes and peak memory of each step, the peak disk, the sizes (sources, cut,
roads, tiles, release) and the number of packs; the same numbers are kept as the artifact
`build-report-<id>` (90 days), and the index job puts one table of every area of the run in the
run summary. Use them to correct the table above and to split an area that grows too big
(edit `EUROPE` in `data/europe_areas.py`, run it, commit the file and the outlines).

**Selecting areas (#662).** The `areas` input of the workflow takes ids and selectors
(`routing_areas.py plan`): `europe` (every European area but Italy), a batch (`west`, `central`,
`north`, `southeast`), `all`, `new` (no published build yet), or several separated by commas. The
matrix starts the biggest downloads first, at most 6 at a time (20 free runners for the account;
6 also spreads the uploads, about 200 files per area, under the API rate limits), `fail-fast` off:
one failed area never stops the others, and "Re-run failed jobs" builds only those, as a new
Release (attempt 2).

## The rest of the world: 72 areas (#666)

Phase 3 is written into `data/routing-areas.json` like Europe, by `data/world_areas.py` (same method as
`data/europe_areas.py`: core extracts plus the border strips of the neighbours, an outline, a cut). **Nothing
is built by adding them**: every world area is in the group `world` and in one group per continent, and
`all`, `new`, `stale` and the four European schedule lines never take the group (`routing_areas.OPT_IN`), so they
stay as they were. Only the world schedule below (`WORLD_SCHEDULE`) builds them by itself. By hand, one continent
at a time:

```
gh workflow run routing-areas.yml -f areas=world-sa      # a continent
gh workflow run routing-areas.yml -f areas=world-us      # a country (world-us, -ca, -ru, -cn, -in, -br)
gh workflow run routing-areas.yml -f areas=br-south,nz   # single areas
```

| Continent | Group | Areas | Download | Runner time | Longest area |
|---|---|---|---|---|---|
| North America | `world-na` | 17 | 32.5 GB | 9.8 h | 47 min (ca-east) |
| South America | `world-sa` | 8 | 8.3 GB | 2.9 h | 31 min (br-southeast) |
| Africa | `world-af` | 16 | 14.1 GB | 5.5 h | 45 min (af-east) |
| Asia | `world-as` | 35 | 29.2 GB | 11.4 h | 54 min (japan) |
| Oceania | `world-oc` | 6 | 1.8 GB | 1.4 h | 24 min (au-east) |
| World | `world` | 82 | 85.8 GB | 31.1 h | 54 min |

The runner time is an *estimate* (`world_areas.estimate_minutes`, calibrated on the measured Italy, Balkans,
Turkey and Alps builds): 10 min of setup and publishing, 12 min per GB of cut data, 5 min per GB of download
(28 min per GB when Geofabrik is slow, as in the Alps run: the whole world is then about 57 runner hours). With
6 jobs at a time a whole continent is 0.4 to 1.6 hours of wall time, the world about 4.5 hours. No area has
more than 3.4 GB of download or 2.6 GB of cut data (limits 5 GB and 3.5 GB, tested). A world run downloads
about 86 GB from Geofabrik: run a continent at a time and stagger them.

* **Big countries**: the US in 10 areas (groups of states), Canada in 4 (provinces), Russia east of the Urals in
  7 (the Siberian and Far Eastern federal districts, each cut by longitude), China in 5 and India in 4 (Geofabrik provinces and zones), Brazil in 3 (regions).
  Russia west of the Urals is in Europe already.
* **Neighbours**: where two areas meet on land, one of them carries the other's border strip (35 km) so the
  outlines overlap by at least 25 km, like in Europe. The script picks the side with the smaller extracts;
  against a European area the world area always carries the strip (Europe is never changed). Each world area
  lists its `neighbours`; the tests check every pair. Geofabrik outlines reach out over the sea, so two lands a
  strait apart look like neighbours: `SEA_CONTACT` and `NO_STRIP` in the script list those on purpose, and the
  overlaps that stay (water only) are in `overlap_exceptions` with the reason.
* **Not covered**: Trinidad and the Lesser Antilles, French Guiana, Reunion and Mayotte, the Falklands, Saint
  Helena, Pitcairn (Geofabrik has no extract of them outside the French one under Europe), Antarctica.
* **Files per Release**: a Release holds at most 1000 files (about one per populated 1-degree cell). The areas
  with the most cells inside their outline are the Far East, Siberia and Canada north (mostly sea, forest or ice,
  so most cells have no road; by land area they should stay below the limit, but this is *not measured yet*):
  a build that would break the limit stops before publishing, and the area is then split (the Russian
  districts already are; Russia north-west and centre, one area at first, had 1171 files in run 51134095303 and is now
  `russia-northwest` and `russia-central`; Brazil north-east
  (1169 files) and South America south (1211 files, run 51195006164) became `br-northeast` + `br-north` and
  `sa-argentina` + `sa-chile`; the five Africa areas that failed in run 51357648760, 1149 to 1505 files
  each, became sixteen with at most about 700 files each, estimated from the 1-degree land cells of each outline;
  the four Asian areas that failed in run 51367367302 (#852: `ru-far-east` 2485 files, `central-asia` 1967,
  `ru-siberia` 1853, `cn-west` 1457) became fourteen: `ru-siberia-west`, `-centre`, `-east`, `ru-transbaikal`,
  `ru-amur`, `ru-okhotsk`, `ru-pacific-north`, `kazakhstan-west`, `kazakhstan-east`, `mongolia`,
  `central-asia-south`, `cn-xinjiang`, `cn-tibet` and `cn-southwest`, each estimated at 470 to 770 files except
  `ru-siberia-east` (about 800). A Russian federal district is one Geofabrik extract, so its areas share it as
  their core and each is cut to a range of longitude (`CUTS` in the script); the estimate is 0.8 packs per land
  cell of the outline in Russia, 1.1 elsewhere, calibrated on the four failed areas, and 2 x 1.084 files per pack).
* **Mirrors**: `data/osm_mirrors.py` now knows the openstreetmap.fr file of about 180 more Geofabrik extracts
  (checked), and three sources that exist there only in pieces (britain-and-ireland, the Gulf states, Malaysia
  and Brunei...) are fetched piece by piece and merged by `data/fetch.sh`. Where the site has no equivalent cut
  (US states, Canadian Yukon and PEI, the Indian zones, South Africa with Lesotho) there is none.
* **Add or change an area**: edit `WORLD` in `data/world_areas.py`, run it with shapely, commit the file and the
  outlines (see the header of the script).

## Monthly schedule (#70)

Both data workflows also run on a schedule, so the data on the phone is never much older than a
month: `routing-data.yml` (Italy) on the 1st of the month at 02:00 UTC, `routing-areas.yml` one
batch a week at 03:00 UTC (#662): `west` on the 1st, `central` on the 8th, `north` on the 15th,
`southeast` on the 22nd (`routing_areas.SCHEDULE`, matched to the cron lines by a test). A batch
builds its areas published or not (never Italy; #653: a new area no longer waits for a manual run);
an area in no batch is built with the first one. Same matrix limits as a manual run
(`fail-fast: false`, `max-parallel: 6`), and the index job still runs.

**The rest of the world** (`routing_areas.WORLD_SCHEDULE`, five more cron lines, 03:00 UTC, on days Europe
does not use): `world-na` on the 4th, `world-sa` on the 11th, `world-af` on the 18th, `world-as` on the 25th
(the longest, 25 areas) and `world-oc` on the 28th. Each line runs monthly but builds only the areas of its
continent that were never published (so a first build that failed or was never done is picked up within a
month) or whose build is older than `WORLD_STALE_DAYS` = 90 days (no "rarely downloaded" extra wait), most
downloaded first; the others are listed as skipped in the summary of the "Areas to build" job. So every world
area is rebuilt about once a quarter, and the first scheduled run after the areas were added builds the whole
continent. Europe keeps its own lines and thresholds. All lines share the `routing-areas` concurrency group
(`cancel-in-progress: false`): GitHub keeps only one pending run in a group, so the world days are far from the
European ones (a European batch takes 1 to 3 hours). A world area that breaks the 330-minute job limit or the
runner disk fails alone (`fail-fast: false`); the failed-run issue below opens as for Europe and the area is
tried again at the next monthly line, until it is split or fixed. To keep the world off, remove the five lines
(and `WORLD_SCHEDULE`; a test keeps them equal).

* **First build of a new area**: `gh workflow run routing-areas.yml -f areas=new`
  builds every area without a complete published build yet, or name them: `-f areas=balkans,tr`,
  or a batch: `-f areas=north`.
* **Publishing** (#653): see "Immutable releases" below. `data/release_upload.py` sends the files
  one at a time, waits and retries when GitHub answers "secondary rate limit" (the Italy runs of
  2026-12-08 and 2026-12-09 failed that way with hundreds of uploads at once) and skips what is
  already in the draft with the same SHA-256, so running the job again resumes.
* **Downloads** (#653): every OpenStreetMap extract and outline goes through `data/fetch.sh`:
  up to 6 attempts with a doubling wait (30 s, 60 s, ...), each resuming the partial file
  (`curl -C -`), and the `.md5` checksum of the mirror (a wrong file is fetched again from zero;
  required for Italy, used when present for Geofabrik). Run 50881082777 lost the Balkans build to a
  single `curl: (7) Failed to connect to download.geofabrik.de`. Fuel lists are one file per 4-degree block
  (`fuel-l0-<block>-<build>.tsv`, a `#cell` section per 1-degree cell) instead of one per cell,
  about half the files. App versions from before this change read only the per-cell names: they show
  the stations as unknown on data built after it, and route as before.
* **Failures**: a failed scheduled run opens a single open issue titled "Data build failed", or
  adds a comment with the run link if one is already open. Close it once the data is rebuilt.
* **60-day auto-disable**: GitHub turns scheduled workflows off after 60 days without activity in
  the repository and sends a mail. To turn them back on: Actions > Routing data (or Routing data
  areas) > "Enable workflow", or `gh workflow enable routing-data.yml` and
  `gh workflow enable routing-areas.yml`. No keep-alive commit is added on purpose.
* **Check after two runs**: the build id of every `cells.json` changes and the app marks the
  downloaded cells as outdated; this is verified on the first real monthly runs.

## Immutable releases: one Release per build (#653)

The repository has GitHub immutable releases on (Settings > General > Releases): once a Release
is published its assets and tag can never change, and the tag of a deleted immutable Release can
never be used again. The old way (one fixed Release per area, files replaced every month) fails
there: run 50881082777 created `routing-tr` published and empty, which became immutable at once,
and the upload failed with "HTTP 422: Cannot upload assets to an immutable release". Italy
(`routing-data`), the Alps (`routing-alps`) and `routing-index` worked only because they were
published before the setting.

So, in both data workflows and `data/publish_planet.py` (`data/routing_releases.py`):

1. **Every build is a new Release** `routing-<area>-<run id>-<run attempt>` (Italy:
   `routing-it-...`). The run id is unique in the repository and a re-run gets a new attempt
   number, so a tag is never reused, also not one burned by a deleted Release. Area ids stay under
   21 characters so the tag fits the app's limit (`routing-` + 40).
2. It is created as a **draft** (a draft has no tag yet and can still change), every file is
   uploaded, the assets are **checked against `cells.json`** (no file missing or extra, same size,
   same SHA-256 when GitHub reports a digest) and only then the draft is **published**. A failed
   run leaves a draft that nobody sees; nothing is ever uploaded to a published Release.
3. **Index**: `data/update_index.sh` lists every area with a complete published build (the newest
   `routing-<area>-<run>-<attempt>` holding a `cells.json`; until an area has one, its old fixed
   Release if that holds a `cells.json`) and force-pushes `areas.json` to the orphan branch
   `routing-index-data`. The app reads
   `https://raw.githubusercontent.com/NanuNic9379/RidePlan/routing-index-data/areas.json`
   (`RoutingIndex.kt`). An area without a complete build is never listed (`routing-tr` is not).
4. **Retention**: after the index names the new builds, `routing_releases.py cleanup <area>
   --keep=2` deletes the older builds of each built area (Release and tag), keeping the newest two
   (the one in use and the one before, for a download still running), and the drafts of failed
   runs. The old fixed Releases match no build tag: they are never deleted by the workflows.
   By hand: `python3 data/routing_releases.py cleanup alps --dry-run` prints what it would delete.

Why a branch for the index, and not versioned index Releases found through the GitHub API:
the app would have to list the Releases (60 requests per hour without a token, and dozens of app
Releases a day push the data Releases off the first page), while a branch file is one plain GET
with no API limit, exactly like `prices.json` on `prices-data`. The branch rules protect only
`main`, so the workflow token can push it. GitHub Pages builds from `main`, which only pull
requests can change, so it cannot hold a file the data runs rewrite.

**Older app versions** read the fixed `routing-index` Release, which is now frozen (never updated
again): they keep Italy from `routing-data` and the Alps from `routing-alps` as last published,
and do not see new builds or new areas until they update. Neither Release is deleted.

## Publishing the planet build (local)

The planet is built on the owner's PC (`data/build_local.sh WORK_DIR URL`, with
`SKIP_RELEASE_CHECK=1`) because it is too big for a free runner, and it is too big for one
Release (~15,000 packs plus ~14,500 fuel lists, ~32 GB; limits 2 GiB per file and 1000 files per
Release). `data/publish_planet.py` splits it:

* `routing-planet-<digits>-1` (the digits of the build id): `cells.json`, `road-notes.json`,
  `places.tsv.gz`. This is a build of the area `planet` in `data/routing-areas.json` (bbox only,
  no source: no workflow builds it, the monthly run skips it, the index lists it once published).
* `routing-planet-packs-<digits>-<n>`: the packs and fuel lists, at most 950 files each, a pack always
  with its fuel list. About 30-34 Releases (estimate: ~29,500 files / 950). A new build gets
  new tags, so it never shares a Release with the old one and nothing needs the "twice the packs"
  room of `release_problems`.
* The published `cells.json` has `"release": "<tag>"` on every pack (the app reads it:
  `RoutingPack.release`, also for the fuel list of the pack). Packs without it are in the Release
  of `cells.json`, as before, so every other area is unchanged.

Steps:

1. Merge this change and let the app version with `RoutingPack.release` reach the riders
   (an older app would look for the packs in `routing-planet` and get a 404).
2. Build: `SKIP_RELEASE_CHECK=1 data/build_local.sh WORK_DIR https://planet.openstreetmap.org/pbf/planet-latest.osm.pbf`.
3. Plan, offline: `python3 data/publish_planet.py WORK_DIR --dry-run` (checks every file and
   size of `out/`, prints the Releases with files, GB and pack range). Notes come from
   `WORK_DIR/notes/road-notes.json`, or `--notes=FILE`; `--places=FILE` if `cells.json` lists
   places.
4. Publish (needs `gh auth login` with write access): `python3 data/publish_planet.py WORK_DIR`.
   Each pack Release is a draft until it holds every file (checked size and SHA-256), then
   published; after an interruption (network, rate limit) just run it again, the drafts are
   resumed. Then the area Release (notes, places, `cells.json`) is published the same way (the
   switch: the old build stays live until the index names the new one), then it asks
   `routing-areas.yml` to refresh the index (`--no-index` to skip). Expect many hours for ~32 GB.
5. After the next build: `--cleanup-old` deletes area builds beyond the newest two and the pack
   Releases no kept build uses (and their tags).

The rewritten manifest is kept in `WORK_DIR/publish/cells.json`.

## Owner decisions

1. **Order of areas** after Italy: recommended Alps (cross-border, most requested by riders),
   then France, Spain-Portugal, Germany-Austria-Switzerland, Balkans.
2. **Hosting**: stay on GitHub Releases for Europe (free) and add an R2 mirror before the
   world phase (~2 $/month). Decide whether to open a Cloudflare account.
3. **Build machine for Europe**: areas on free runners (recommended, 0 €) or one seamless
   Europe build on a paid larger runner (~10 € a month).
4. **Monthly schedule**: switch on the `cron` once the area matrix exists (free).
5. **Map regions** (Phase 2): agree to publish PMTiles blocks cut from OpenFreeMap; consider
   sponsoring OpenFreeMap, whose servers the cut and the per-ride map rely on.
