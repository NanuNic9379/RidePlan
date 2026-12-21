# Worldwide coverage of offline data (#14)

Status as of November 2026. Numbers marked *measured* come from the published Release and
the workflow logs; numbers marked *estimate* are scaled from them and must be checked on the
first real build.

## What is published today

**Only Italy, only road data (routing).** The map is still online (see `OFFLINE-MAP.md`, #1).

| Item | Value |
|---|---|
| Workflow | `.github/workflows/routing-data.yml`, manual (`workflow_dispatch`), monthly (`schedule`, #70) or on changes to `data/routing-data.json` / `data/routing_data.py` |
| Source | `italy-latest.osm.pbf` from the openstreetmap.fr mirror (Geofabrik size: 2.1 GB) |
| Engine | Valhalla 3.9.2 in Docker, same version as valhalla-mobile 0.6.6 in the app |
| Build time | 21 min 34 s on the free `ubuntu-latest` runner, with 12 GB of swap added (*measured*, run 45261258357) |
| Output | Release `routing-data`: `cells.json` + 176 zip packs = **686 MB** (*measured*) |
| Packs | 158 cells of 1 degree (level 1) + 18 blocks of 4 degrees with main roads (level 0) |
| Cell sizes | 58 cells over 1 MB, median 9.2 MB, largest 43.8 MB; 100 tiny cells are sea with ferry lines |
| On the phone | 1.71 GB if every pack is extracted (about 2.5 times the download) |
| Downloads so far | 381 asset downloads in total (*measured*, 2026-11-24) |
| OSM data date | 2026-11-23 |

Ratios to scale from: routing packs are **about 0.33 times the PBF**, extracted tiles about
**0.8 times the PBF**.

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
| Alps | 2.2 GB | 0.7 GB | 1.8 GB | ~130 | 1 |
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
5. **Europe**: about 12-15 areas, each 0.2-2 GB of packs, all buildable for free, full
   rebuild about 5-8 runner hours per month (free for public repositories).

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
* **Expected Alps build** (*estimate* from Italy): about 25-35 min on the free runner,
  about 0.75 GB of packs, about 130-150 cells, about 1.9 GB if every pack is extracted.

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

## Monthly schedule (#70)

Both data workflows also run on a schedule, so the data on the phone is never much older than a
month: `routing-data.yml` (Italy) on the 1st of the month at 02:00 UTC, `routing-areas.yml` at
03:00 UTC. The scheduled areas run builds every area of `data/routing-areas.json` that has a
source, published or not (never Italy; #653: a new area no longer waits for a manual run), with the same matrix limits as a manual run (`fail-fast: false`, `max-parallel: 3`),
and the index job still runs. What is published does not change.

* **First build of a new area** (Balkans, Turkey...): `gh workflow run routing-areas.yml -f areas=new`
  builds every area without a complete published build yet, or name them: `-f areas=balkans,tr`.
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
