# Data flows

Each diagram has an editable Mermaid source in
[`docs/diagrams/`](https://github.com/NanuNic9379/RidePlan/tree/main/docs/diagrams) and a rendered SVG in
`docs/assets/diagrams/`. See [Updating the handbook](maintainers.md#updating-the-handbook).

## Route planning

![Sequence: route planning with local data or after a download](../assets/diagrams/seq-route-planning.svg)

Source: [`seq-route-planning.mmd`](https://github.com/NanuNic9379/RidePlan/blob/main/docs/diagrams/seq-route-planning.mmd).

- `RouteService.localData` looks for installed cells that cover every stop: first an area whose outline
  holds all stops, then a ride across areas (each leg uses its own area's engine and the legs are
  joined), then, if allowed, an area whose cells merely cover the stops, then whole regions from before
  the area scheme.
- Without local data, `publishedAreas` reads the area index and each candidate's `cells.json`, keeps
  those whose Valhalla version is compatible with the app, and `plan` computes what to download. With
  no network but usable local data, the local data is used.
- The motorcycle profile, curve level and avoid options come from `RouteOptions` and the garage;
  fixed safety settings are always sent ([ROUTING.md](../ROUTING.md)). Very long rides are split to
  stay under Valhalla's distance limit.

## Without signal: data fetched while navigating

- While navigating, `Session` cuts the calculated road into stretches (`BackgroundData`) and, for
  each one, nearest to the rider first, fetches its road data (`RouteService`, packs from the GitHub
  Release of the area) and its map (`RideMapDownloads`, a temporary MapLibre pack from OpenFreeMap).
  A stretch that fails for lack of signal is tried again later.
- When navigation ends, the road data packs fetched for it (the `navigation` holder in the
  `AutoData` ledger) and the temporary maps are deleted; at the next start of the app whatever a
  killed navigation left goes too. See [the page on data while you ride](../ready-without-signal.md).
- The map of one stretch is the set of zoom-14 tiles within 5 km of the road plus their parents down
  to zoom 5, with the highest max zoom that stays within 3,000 tiles and 50 MB
  ([OFFLINE-MAP.md](../OFFLINE-MAP.md)). Requests to OpenFreeMap are limited to four at a time and carry a
  `RidePlan/<version>` user agent.
- Road-data files come from the GitHub Release of the area; the manifest lists the packs and the app
  skips what it already has.

## Update download and install

![Sequence: update check, download, verification and install](../assets/diagrams/seq-update.svg)

Source: [`seq-update.mmd`](https://github.com/NanuNic9379/RidePlan/blob/main/docs/diagrams/seq-update.mmd).

- Only the `github` flavor. The F-Droid flavor checks nothing and shows an "Open F-Droid" button.
- Two channels (#183), chosen in About and updates. **Stable** reads the static asset
  `rideplan-update.json` of GitHub's latest Release (never a pre-release), so the anonymous REST API
  rate limit is not involved; a 404 means "No Stable version yet". **Beta** reads the app's tags (`v...`)
  from the GitHub API, then the Release of the newest one that is a published pre-release; it also looks at
  Stable, so a promoted version is still offered.
- `UpdateRules.isNewer` compares the manifest's `version_code` (never the text of a Stable tag) with the
  installed version code, so a switch to Stable never downgrades; `pickApk` chooses the APK for the
  phone's ABI. An asset with no SHA-256 digest is never installed.
- Existing installs stay on Beta with a one-time notice; new installs follow Beta until a Stable Release
  exists. Background notifications on Beta are at most one a day. What's New opens on Stable only.
- The APK is downloaded into app-private storage; SHA-256 and signing-certificate history are
  verified against the installed app before Android's installer is opened. Android checks update
  compatibility again and asks the rider to confirm. Certificate fingerprint:
  [SECURITY.md](https://github.com/NanuNic9379/RidePlan/blob/main/SECURITY.md).

## Sharing and importing a ride

![Sequence: sharing through a QR code, link or GPX file and importing on another phone](../assets/diagrams/seq-share-import.svg)

Source: [`seq-share-import.mmd`](https://github.com/NanuNic9379/RidePlan/blob/main/docs/diagrams/seq-share-import.mmd).

- **Private zones and cuts** are applied to every way of sharing; the preview shows what goes out and
  nothing can be shared if the whole ride is inside the zones.
- **Link and QR:** the ride is in the part after `#` of `https://nanunic9379.github.io/RidePlan/r/#...`,
  which a browser never sends to a server. A calculated route travels as its stops (every phone
  recalculates it); a GPX track travels simplified, up to 150 points so the QR stays scannable. The
  page `docs/r/` is static and hands the data to the app (`rideplan://r?d=...`).
- **GPX:** GPX 1.1 without timestamps, so it does not tell when the rider left home.
- **Import:** `RideImport` reads GPX and KML; `RideLink` reads RidePlan links; pasted Google Maps links are
  resolved (short links follow redirects only). Files are size-limited (`RideArchive.MAX_BYTES`) and
  invalid input produces an `ImportError`, never a crash. An imported ride waits in "Received".
- **Nostr publishing** is optional and off by default; see [social.md](../social.md) and
  [Security and privacy](security-privacy.md).

## Navigation states

![State diagram of a navigation session](../assets/diagrams/state-navigation.svg)

Source: [`state-navigation.mmd`](https://github.com/NanuNic9379/RidePlan/blob/main/docs/diagrams/state-navigation.mmd).

`NavigationSession` holds the state shown on screen (`permission`, `rerouting`, `rerouteFailed`, `paused`,
`arrived`). A one-shot location may also be requested by explicit map-centering/planning actions;
continuous location is used during navigation. With a group ride, incoming positions are received
while its map/feed is active, and outgoing positions are sent only after per-navigation opt-in.
Re-routing needs road data; without
it the rider is guided along the original track. The background service stops at the finish, on Exit,
when the app is swiped away, or after a long stop (paused to save battery).

See [Live group navigation](live-group-navigation.md) for the relay protocol and lifecycle and
[Driving statistics](driving-statistics.md) for GPS/sensor recording and analysis.

## Road data pipeline

![Flowchart: OSM extract to Valhalla tiles, grid cells, Releases and the app](../assets/diagrams/pipeline-data.svg)

Source: [`pipeline-data.mmd`](https://github.com/NanuNic9379/RidePlan/blob/main/docs/diagrams/pipeline-data.mmd).

| Stage | Where |
|---|---|
| Choose areas | `data/routing-areas.json` (Europe written by `data/europe_areas.py`); `routing_areas.py plan`/`config`; overlap checked by `data/area_geometry.py` |
| Download OSM extract, record its date | `routing-data.yml` (Italy, openstreetmap.fr) and `routing-areas.yml` (Geofabrik and others) |
| Fuel stations, road notes (seasonal closures, speed cameras) | `data/routing_data.py`, `data/road_notes.py` |
| Merge the extracts of an area and cut them to its outline (border strips, #660) | `osmium merge`, `osmium extract` in `routing-areas.yml` |
| Filter roads, ferries, turn restrictions, boundaries | `osmium` in the workflow |
| Build Valhalla tiles | Engine version pinned by `valhalla-engine` in `gradle/libs.versions.toml`; `data/valhalla_version.py --check` keeps data and app in step |
| Split into 1-degree grid cells and packs, write `cells.json` | `routing_data.py cells` |
| Check Release size and file count, publish | `routing_data.py`, `gh release` |
| Publish each build as a new Release (draft, checked, then published) | `data/routing_releases.py`, from both workflows |
| Publish the area index (`areas.json` on the `routing-index-data` branch) and delete older builds | `data/update_index.sh`, job `Index of the areas` in both workflows |
| Report a failed scheduled run | Opens or updates the "Data build failed" issue |
| World place index for search (`places-world.tsv.gz` and `world.json`, `places-data` branch), from GeoNames, independent of the areas | `data/places_geonames.py`, `places-world.yml` |

Schedules: Italy on the 1st of each month at 02:00 UTC, other areas one batch a week at 03:00 UTC (days 1, 8, 15, 22); the rest of the world one continent a month at 03:00 UTC (days 4, 11, 18, 25, 28), only areas never built or older than 90 days. Every area build writes a build report (job summary and artifact). Procedures and
failure diagnosis: [maintainer guide](../MAINTAINING.md).

## CI and release pipeline

![Flowchart: pull request checks, merge to main, release and data workflows, Pages](../assets/diagrams/release-ci.svg)

Source: [`release-ci.mmd`](https://github.com/NanuNic9379/RidePlan/blob/main/docs/diagrams/release-ci.mmd).

| Workflow | Purpose |
|---|---|
| `ci.yml` | Data script tests, Valhalla version check, Gradle build of debug and GitHub release APKs, host tests, screenshot check, APK size budget, R8 reflection check, Android emulator launch and routing smoke tests. Text-only changes are skipped. The iPhone job runs only by hand. |
| `ci.yml` (job "Merged manifest allowlist") | Compares the merged manifest permissions with the allowlists. |
| `release.yml` | On every app-affecting push to `main`: signed APKs per ABI kept as an Actions artifact. Once a day, if something rider-visible landed: the pre-release `v0.M.N` (beta) with `rideplan-update.json`. Needs the signing secrets. |
| `promote.yml` | By hand: copies a tested beta to the Stable Release `vX.Y.Z` (latest), without a rebuild (#183). |
| `routing-data.yml`, `routing-areas.yml` | Road data builds described above. |
| `pages.yml` | Builds and deploys the site (landing page and handbook) from `docs/`, with the newest published app release (betas included) on the landing page. |
| `prices.yml`, `places-world.yml` | Daily fuel prices and monthly world place index, on their own branches. |
| `data-tests.yml` | Tests of the data scripts and `actionlint` on the workflows. |
| `release-fix-note.yml`, `reproducible-build.yml`, `ui-audit.yml` | "For the rider" line on `release:fix` pull requests; weekly build comparison; manual screen audit. |
| `dependency-verification.yml` | Manual: regenerates `gradle/verification-metadata.xml` on clean Linux and macOS runners, keeping entries other hosts added. |
| `docs.yml` | Checks the handbook: links, diagram sources and rendered images. |

All workflows use pinned action SHAs and `permissions: contents: read` by default (#122).
