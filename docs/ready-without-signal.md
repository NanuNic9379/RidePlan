# Without signal: data fetched while you ride (#521, replaces #67, #68)

The rider never downloads anything by hand and the phone does not fill up: what the stretches
without signal need arrives by itself while navigating and goes away when it ends.

## What the rider sees

- No "Without signal" row in Route options, no download card, no "Download now / Navigate anyway"
  question when pressing Go.
- When navigation starts, the road data (routing cells, which also carry fuel stations and
  closures) and the map tiles along the road are fetched in the background, in stretches of about
  40 km: the stretch the rider is on first, then the ones ahead, while there is signal. Each stretch
  shows on the map as it arrives.
- When navigation ends, what was fetched for it is deleted. After a crash or a killed app it is
  deleted at the next start. Saved rides are different: see "Saved rides" below.
- If the signal is lost before a stretch has arrived, the navigation goes on. A new route from
  there is not possible without road data, so the planned line is followed, as it always was in
  an area with no data. The app tries the stretch again after 15 s, 30 s, up to every 2 minutes.

## Saved rides (#723)

A ride the rider saves gets its road data in the background too, so it is ready before the day.

- A worker (`RoadDataWorker`, WorkManager) runs when a saved ride is saved, imported or changed, and
  checks the upcoming rides at app start. No new switch: it follows "Get road data automatically" and
  the mobile-data choice. With the switch off, the manual download card applies.
- `AutoData.plan` decides: Wi-Fi always; mobile data only under the chosen limit (Never / Up to
  50 MB / Always; "Download only on Wi-Fi" caps Always to the limit). A download that is too big for
  mobile data waits for Wi-Fi. The free-space check comes first and is never skipped.
- The ride's route card shows the state: ready, downloading N %, waiting for Wi-Fi (with
  **Download now**, which forces it but never past the space check) or no space. A plain progress
  notification shows while it downloads; there is no foreground service.
- **Navigate** with the data missing asks to download first (Download now / Not now) and starts by
  itself when the route is ready. There is no "navigate anyway": without data there is no route.
- The data is kept for the ride (ledger holder `ride:<id>`) until the day after the ride date; a ride
  without a date keeps it until the ride is deleted. On arrival at the finish it is released and
  cleaned at once; stopping before arrival keeps it.

## Network rules

- Road data follows `AutoData.decide`: "Get road data automatically" and, on mobile data, the
  choice Never / Up to 50 MB / Always, applied to the size of each stretch.
- Everything in this page has one more switch, "Fetch ahead on mobile data" (Settings, Maps and
  routes, next to the two above). On: on mobile data only the stretches within 120 km ahead of the
  rider are fetched, the next ones when the rider has moved on; Wi-Fi fetches the whole road.
  Off: only on Wi-Fi.

## How it works

Decided in `route/BackgroundData.kt` (pure code, tested in `BackgroundDataTest`):

- `stretches`: the calculated road cut into stretches of about 40 km, each starting where the one
  before ends; a short rest at the end joins the last stretch.
- `progressKm`: where the rider is along the road (the nearest point within 50 km of the last
  progress, so a loop that comes back to its start is not taken for finished).
- `next`: the first stretch not done that the rider has not passed yet; none when the mobile data
  rules say wait.
- `retryMs`: 15 s, doubling to 2 minutes, for a stretch that failed (no signal).
- `removableMap`: which map packs go (the temporary ones at the end; all of them at app start).

The phone does the rest (`androidApp/.../Session.kt`): one loop for road data and one for the map,
each over the stretches. Road data of a stretch is planned with the same corridor as for routing
(`RoutingCells.touched`) and fetched into the ledger of `AutoData` with the holder `navigation`;
the maps are temporary MapLibre packs, one per stretch (`RideMapDownloads`). When navigation ends
the holder is released and `AutoData.cleanup` deletes the packs nothing else needs: the ones the
open ride needs for its own route stay until that ride is closed. Packs the rider downloaded on
purpose before this change (the download button of the route card) are never in the ledger and
stay until deleted in Downloaded map data.

## Left for later

- Prefetching when the route is computed while the ride sheet is open (it would also be
  temporary).
- iOS has no navigation fetching yet.
