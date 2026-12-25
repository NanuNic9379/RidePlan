# Offline map of a region (#1)

Status as of December 2026. Step 1 (the map along a ride) is delivered and, since #521, is
fetched by itself while navigating instead of being saved by hand; Step 2 (whole regions) is
still open, so #1 stays open.

## What already works

| #1 criterion | State | Evidence |
|---|---|---|
| MapLibre on Android and iOS, OSM vector tiles | Done | `maplibre-compose` 0.20.0 (`gradle/libs.versions.toml`), style `MapDefaults.STYLE` = OpenFreeMap Liberty (OpenMapTiles schema, OSM data) in `App.kt` and `NavigationScreen.kt` |
| © OpenStreetMap attribution visible | Done | MapLibre's attribution button stays on the map (`viewportInsets` in `App.kt`); licences page lists OpenStreetMap, OpenFreeMap, MapLibre, Valhalla (`info_licences_text`) |
| Map along a ride, usable without network | **Done (Android, Step 1)** | Fetched in the background while navigating, stretch by stretch, and deleted at the end (`BackgroundData.kt`, `RideMapDownloads.kt`, `Session.kt`), MapLibre offline packs. Checked on the emulator in airplane mode: zoom 14 detail drawn along the ride. |
| Download a whole region | **Not done (Step 2)** | Needs a file we publish ourselves, see below. |
| iOS | Not done | The fetching lives in the Android app (`Session.kt`, `RideMapDownloads.kt`); iOS has nothing yet. |

The **road data for routing and navigation** (#3, #45) is offline as before: Valhalla tiles
in 1-degree cells (`RoutingCells.kt`, `RouteService.kt`, `.github/workflows/routing-data.yml`).

**#1 is not done.** It must stay open for Step 2.

## Constraints found

* **OpenFreeMap terms of service** (openfreemap.org/tos, checked 2026-11-24): an app may let
  users download areas for offline use if each download is **at most 3,000 tiles and 50 MB**,
  with **at most 4 parallel requests** and a **User-Agent identifying the app**. Larger areas
  or long routes must be split into **several downloads, each started by the user**.
* A whole region does not fit that: Italy at zoom 0-13 is about 129,000 tiles, at zoom 0-14
  about 515,000 tiles (computed with `MapTiles.count`, see `MapTilesTest`). A region map
  therefore needs a file we publish ourselves.
* `maplibre-compose` 0.20.0 ships the offline API (`org.maplibre.compose.offline`). No new
  dependency was needed.
* Recent MapLibre Native versions read `pmtiles://` sources, so a single PMTiles file per
  area can back the same Liberty style once downloaded. To be verified on the version
  bundled by maplibre-compose 0.20.0.

## Step 1: the map along the ride (delivered)

### What the rider sees

Nothing to do. When navigation starts, the map along the road is fetched in the background,
the stretch nearest to the rider first and the rest in order (about 40 km each), so it stays
ahead of the rider while there is signal. Each stretch shows on the map as soon as it has
arrived. When navigation ends the packs are removed (after a short grace so the map does not
go white, #300), and the packs of a killed navigation (and the saved maps of older versions)
go at the next start of the app.

* The "Without signal" row in Route options and the "Download map for this ride" card are gone.
* On mobile data a switch in Settings, Maps and data, Advanced, "Fetch ahead on mobile data", allows or
  forbids it; allowed, only the stretches within 120 km ahead are fetched, and the next one
  when the rider has moved on. On Wi-Fi the whole road is fetched.
* If the signal is lost before a stretch has arrived the navigation does not stop: the next try
  comes after 15 s, then 30 s, up to every 2 minutes, and a new route there follows the planned
  line.

### How it works

* `route/BackgroundData.kt` (pure, tested in `BackgroundDataTest`): cuts the road into stretches,
  finds the rider's progress along it, picks the next stretch to fetch (nearest first, never one
  already ridden, a few ahead on mobile data), the retry delay, and what may be removed.
* `route/RideMap.kt` (pure, tested in `RideMapTest`): the corridor of one stretch is the set of zoom 14
  tiles within 5 km of the track, plus all their parents down to zoom 5. It estimates bytes
  per zoom and picks the highest max zoom (14, else 13, 12, 11) that stays within 3,000
  tiles and 50 MB. The corridor is turned into rectangles (`areas`) that become one
  MultiPolygon for `OfflinePackDefinition.Shape`.
* `androidApp/.../RideMapDownloads.kt`: creates/resumes/deletes the MapLibre offline pack of
  one stretch, stores a small JSON (`RideMapInfo`, `temporary`) as pack metadata, watches
  progress and stops (and deletes) a pack that would pass the limit while downloading.
  `Session.kt` runs the loop over the stretches while navigating, together with the road data.
* `RideMapNetwork` replaces MapLibre's network for `tiles.openfreemap.org` during a ride map
  download: **at most 4 requests at a time**, `User-Agent: RidePlan/<version> (+repo url)`,
  ETag / Range support. Normal map browsing is untouched.
* The map database moved from the cache folder (Android may empty it) to the app files
  folder (`maplibre.db`); the old cache file is removed once. Offline packs live in that
  same database, so the normal map uses them without network.

### Measured sizes (emulator, 25 km ride east of Turin)

| Part | Size |
|---|---|
| Tiles z5-14 (222, estimate 223) | 11.5 MB |
| Fonts (Latin, Greek, Cyrillic, etc.) | 4.8 MB |
| Style, sprites | 0.2 MB |
| **Total** | **about 17 MB** |

Average tile size by zoom: z5-8 about 250 KB (they cover large areas, relief included),
z9-10 about 150 KB, z11-12 about 60 KB, z13-14 about 35-40 KB. The old guess "300 km = 15-50
MB at zoom 14" was too optimistic. With the measured numbers:

* up to about **150 km**: full detail (zoom 14), one download;
* about **200-300 km**: zoom 13 (country lanes still drawn, a few tiny streets missing);
* a multi-day tour of about **1,200 km**: zoom 11;
* longer tours: too long for one download, split into stages.

### Decisions taken while building

* **Fonts:** the style asks for every Unicode block of each font; downloading them all is
  over 44 MB. During a ride map download, font ranges from U+3000 up (CJK) are answered
  "no content, already expired", so they are fetched again the next time the phone is
  online. Latin, Greek, Cyrillic, Arabic etc. are kept.
* **Weekly data:** OpenFreeMap publishes new tiles every week under a new address
  (`.../planet/20261122_124456_pt/...`). The app remembers the newest version it has seen;
  a map fetched with an older version is no longer used. Maps are temporary now, so this only
  matters within one navigation, and the next navigation fetches the current tiles.
* **Size check during the download:** the estimate is calibrated on one ride; dense cities
  can be heavier. The download is stopped and deleted if it passes 3,000 tiles or 50 MB.

### Limits of this slice

* Each stretch is its own download, within the OpenFreeMap limits (3,000 tiles, 50 MB) and with
  at most 4 requests at a time, one stretch after the other. They are started by the app when the
  rider starts navigating, not by a tap per download: see the owner decisions.
* Android only.
* The estimate is calibrated on one rural ride; dense cities can come out larger (the
  runtime check protects the limit).

## Step 2 (needs a hosting decision): whole regions

* Source: OpenFreeMap's weekly planet PMTiles (same OpenMapTiles schema as the Liberty style).
* A workflow cuts each area with `pmtiles extract <planet url> <area>.pmtiles --bbox=... --maxzoom=14`;
  this uses HTTP range requests, so the runner downloads only the area, not the planet.
* Italy at zoom 14 is expected around 1.5-2.5 GB, too close to the 2 GiB Release limit:
  publish it in **4-degree blocks** (the same blocks as the main-road packs, about 12 for
  Italy, typically 50-300 MB each) so the rider downloads only the blocks wanted.
* The app shows each block with its size, downloads it, checks the SHA-256 and adds it as a
  `pmtiles://` source under the online style.
* Details, costs and the worldwide extension: see `WORLDWIDE-COVERAGE.md`.

## Owner decisions

1. **OpenFreeMap** is used under its offline terms (free, compliant, no server). It lives on
   donations: consider sponsoring it if usage grows.
2. **Automatic downloads (#521):** the OpenFreeMap terms ask that each larger download is
   started by the user. Navigation fetches stretch by stretch, each within the limits, when
   the rider presses Go. If that is judged too far from the terms, the fallback is to fetch only
   the stretch the rider is on, or to ask OpenFreeMap.
3. **Step 2 hosting**: GitHub Releases (free) or a mirror (see `WORLDWIDE-COVERAGE.md`).
