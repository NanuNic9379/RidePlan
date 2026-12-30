# Product

## What RidePlan is

A source-available Android app (beta), free for personal and non-commercial use, to plan a motorcycle ride, ride it with turn-by-turn
guidance and share it with other riders. Principles (from [PROJECT.md](../PROJECT.md)): from rider to
rider with no servers of ours, offline first, open formats (GPX), no data collected, PolyForm Noncommercial 1.0.0 with commercial licenses on request, global.

## Platforms

| Platform | State |
|---|---|
| Android 8.0+ (`minSdk 26`) | The shipped app. Signed APKs per processor (`arm64-v8a`, `armeabi-v7a`, `x86_64`) are published as GitHub Releases as a beta at most once a day ([Release cadence](../RELEASES.md#release-cadence-891)). |
| Android, `fdroid` flavor | Builds from the same code without the in-app updater and without the permission to install apps. It is not published on F-Droid, which lists only free software. |
| iPhone | The shared Compose code and an Xcode project (`iosApp/`) build for the simulator, unsigned. There is no signed or distributed iPhone app: it needs the Apple Developer Program. The CI job for it is currently paused and runs only by hand. Planned for release v1.4 ([RELEASES.md](../RELEASES.md)). |

## Main journeys

1. **Plan.** Search for a town, a pass or a street address, or tap the map to add stops, drag them, or import a GPX, KML, a Google
   Maps link or a RidePlan link. The route is computed on the phone with Valhalla using the motorcycle profile.
2. **Tune.** A riding mode (Fast, Balanced, Curvy, Touring) sets every switch in one tap; then curve level,
   motorways, tolls, ferries and unpaved roads (avoid, allow or prefer) can be changed by hand. The bike
   chosen in the garage adds its rules (under 150 cc motorways are banned where the country forbids them).
3. **Prepare.** The ride shows distance and time, fuel stations and range from the tank size and
   consumption (in Italy, France, Spain and Portugal also the cheapest refuel stop by station prices), unpaved stretches and roads banned to motorcycles, per-country warnings, the weather and cold along the way, arrival after sunset, possible ZTL
   (restricted traffic) zones, stops with
   duration and meeting times, and a ride sheet for the group. For long rides the app suggests where each
   day ends and where to refuel, and says why. It can also propose round rides from where you are.
4. **Without signal.** Nothing to download: once you start navigating, the road data and the map
   ahead of you are fetched by themselves, nearest first, and removed when you finish.
5. **Ride.** Turn-by-turn navigation with voice, speed limit, re-routing when you leave the route,
   arrival time at the next stop, a low fuel range warning, an overview of the whole route, break
   reminders, hairpin warnings and, if turned on, voice commands and crash alert. With a GPX track the
   app says to follow it and, when you leave it, how to rejoin it. A battery saver lets the screen
   sleep on long stretches and wakes it about 1 km before each turn; at the finish the app says how
   much battery the ride used.
6. **Share.** QR code, link or GPX file, with private zones that hide where you live. A received ride
   waits in "Received" until you keep or discard it. A new version of a ride ("v3: landslide on the
   SP12") can replace the old one. Optional: publish a ride on Nostr.
7. **Look back.** Rides ridden, recorded outings and, if the sensors are enabled, curves and lean
   after the ride. A bike is added in three steps: make, model and year from lists (or a few questions when it is not listed), its distance and last service, then its limits, from the manufacturer's manual when the app has them. Outings can also be recorded without navigating, if the rider turns that on. Garage with maintenance reminders: each bike card shows its next three services with how far they are, and "Done today" writes an item in the logbook in one tap, with Undo. A saved bike’s page shows the odometer, the next two services and one row for each part (fuel and range, tires, data, plate, logbook). The service is one interval with the jobs the rider chooses, each done every one to six services; any limit changes with minus and plus or three quick values. Intervals are suggested values to check in the manual; valves, spark plugs and the air filter are only offered in "Add item". Nothing runs while riding. Backup and restore of the profile file, with a password if wanted.

On first start the app offers a short guided tour, which can be reopened from Settings, About and updates.

Opened from its icon when it is not already running (a cold start), the app plays a short opening
animation of its logo (about 5 s, tap anywhere to skip) while it loads underneath. It does not play
when the app comes back from the background, after a rotation, when a link, notification or shortcut
opens it, during a navigation, with animations removed or Reduce motion on, with Battery Saver on or
with TalkBack on. The system splash before it is orange with the helmet nodding and closing its visor.

Flows in detail: [Data flows](data-flows.md).

## Shipped capabilities and where they are described

| Area | Shipped today | Details |
|---|---|---|
| Routing | On-phone Valhalla, curves level, riding modes, motorways, tolls, ferries and unpaved roads avoidable, access restrictions never ignored | [ROUTING.md](../ROUTING.md) |
| Road data | 110 areas on every continent except Antarctica, rebuilt on a monthly schedule, downloaded per grid cell | [WORLDWIDE-COVERAGE.md](../WORLDWIDE-COVERAGE.md) |
| Place search | The places in the road data and a world index on the phone, without signal; street addresses and businesses through the phone's own search service (online, can be turned off) | [PRIVACY.md](../PRIVACY.md) |
| Groups and live position | Groups of friends on the map, position sharing for a chosen time, encrypted over Nostr relays (and Bluetooth nearby), follow link for home | [Live group navigation](live-group-navigation.md) |
| Offline | Road data cells, fuel stations, road notes, and temporary MapLibre maps along the ride while navigating; optional automatic removal of unused road data | [OFFLINE-MAP.md](../OFFLINE-MAP.md), [ready-without-signal.md](../ready-without-signal.md) |
| Navigation | Offline guidance, voice (phone text-to-speech), speed limit, re-route, guidance along a GPX track, foreground service so it continues with the screen off | [Architecture](architecture.md) |
| Automatic ride detection | Opt-in foreground service and optional home-screen shortcut; detects rides without starting navigation, pauses while navigation is active, and saves outings for history, statistics and reports | [Riding telemetry](riding-telemetry.md#automatic-recording-without-navigation-391), [Privacy](../PRIVACY.md) |
| Voice commands | Repeat, next stop, how far, nearest fuel, skip the stop, mute, unmute, end navigation, share my position / stop sharing (group rides); recognized on the phone only, microphone (the intercom's when connected) opened only after a tap or a headset button press | [PRIVACY.md](../PRIVACY.md) |
| Surface and bans | Unpaved stretches and roads banned to motorcycles flagged on the ride; map layer of unpaved and closed roads | [surface-and-bans.md](../surface-and-bans.md) |
| ZTL zones | Restricted traffic zones mapped on OpenStreetMap: soft fill and an outline (solid, dashed or dotted) on the map, a tap sheet with the checked motorcycle rule, its source and date, a warning on the ride for the departure time, "Restricted zones (ZTL)" in Route options (off by default) that routes around the zones that matter, an alert on the Ride Display (distance set in Settings, also off the route; "Reroute around" only below 20 km/h; silent where the bike class is exempt), low-emission zones (ZBE) as an information-only layer, a "50 cc moped" choice in the Garage, and the honest sheet "How much can you trust this?". Switches in Settings, Maps and data, Restricted zones | [ztl.md](../ztl.md) |
| Road condition reports | Manual and offline, no account or backend: a Report button on the Ride Display saves a pothole, oil, gravel or roadworks with one tap; details can be added later. Reports stay on the phone, show source, confidence and expiry, appear on the map and in the ride sheet, and warn (on screen, voice optional) when you ride the same road again. Switches in Settings, Riding | [Data model](data-model.md#road-conditions) |
| Ride report files | Settings, Rides and bike, Ride report, with **Always**: next to the PDF the app can save the ride's GPX (on when Always is turned on) and a ZIP with both (off). One flat folder, the PDF's name with .gpx or .zip. The GPX always has the private zones cut out and keeps the first and last km; the manual export is the one that trims them. Writes are checked and retried once; if the folder is refused or fails, a clear message appears and the Report ready dialog opens for that ride. The notification lists the files (Open the PDF, Share all). Google Drive and Dropbox cannot be picked as a folder: use Share; Syncthing or FolderSync can sync the chosen folder. No account, no upload by the app | [Privacy](../PRIVACY.md) |
| Average-speed (Tutor) sections | Italy only: start and end warning while navigating, with the limit when mapped, and the stretch on the map; from OSM `enforcement=average_speed` relations (`data/road_notes.py`); switch in Settings, Riding | [SPEED-CAMERAS.md](../SPEED-CAMERAS.md) |
| Country rules | Warnings (vignettes, tolls, rules) for the countries a ride crosses | [COUNTRY-RULES.md](../COUNTRY-RULES.md) |
| Seasonal closures, speed cameras | Closures from road notes; fixed speed cameras only where the law allows it (Italy) | [pass-closures-and-speed-cameras.md](../pass-closures-and-speed-cameras.md) |
| Stops and versions | Stop kinds, plans (purpose, time, pause, note), ride sheet, versioned updates | [stops-ride-sheet.md](../stops-ride-sheet.md), [ride-versions.md](../ride-versions.md) |
| Multi-day | Balanced days with overnight stops, daily cap | [multi-day-trips.md](../multi-day-trips.md) |
| Sunset and cold warnings | One card on the ride sheet before leaving: arrival after sunset (computed on the phone for the ride's date) and cold or ice from the forecast, with "Fix it" (leave earlier with preview and Undo, a gear checklist) and a timeline of light and temperature along the route. One verdict per day of a multi-day trip. On the Ride Display, a banner and one voice prompt per ride when the cold point is within 25 km. Thresholds are presets in Settings | [sunset-and-cold.md](../sunset-and-cold.md) |
| Import and export | GPX in and out, KML and Google Maps link in, QR and link out. GPX carries no timestamps | [Data flows](data-flows.md#sharing-and-importing-a-ride) |
| Nostr | Optional public publishing of rides and photo spots, new versions of followed rides, ratings and comments; the key stays in an external signer app | [social.md](../social.md) |
| Updates | GitHub flavor checks the latest Release, verifies APK SHA-256 and signer history, then hands it to Android's installer | [Data flows](data-flows.md#update-download-and-install) |
| Languages and units | English, Italian, German, French, Spanish; km or miles | [CONTRIBUTING.md](https://github.com/NanuNic9379/RidePlan/blob/main/CONTRIBUTING.md#translations) |

## Settings

Stored in the profile file ([Data model](data-model.md)); defaults are those in code.

In the app every setting is one line (`SettingRow`): its name and a switch or its current value. Tapping the row or its "i" opens a sheet with the explanation, a few key facts, the sub-options and the same switch. Settings has seven pages: Riding, Planning, Maps and data, Rides and bike, Groups and sharing, Privacy and backup, Look and language, then About and updates. Each page has titled cards (Safety, Routes, Restricted zones, Recording...) and, where it has rarely changed rows, a collapsed "Advanced" group at the end (closed on every visit, not saved). Every row is found by the settings search, which says "Page › Advanced" for the ones in an Advanced group.

| Setting | Default | Meaning |
|---|---|---|
| Units | Automatic | Km or miles, from the phone country when automatic |
| Theme | System | System, light or dark; app screens only |
| Opening animation | On | The logo animation on a cold start from the app icon |
| Map colours | Follow daylight | Light map by day, dark from civil dusk to civil dawn (sun 6° below the horizon) at the phone's position, else the map centre or the ride start, checked every minute; or always light, always dark. Without any position the map follows the theme |
| Download only on Wi-Fi | On | Road data can weigh tens of MB |
| Check for updates at start | On | GitHub flavor only |
| Background update checks | Off | About every 12 hours, needs notification permission on Android 13+ |
| Remove unused map data | Never | After 30, 60 or 90 days without use; only data that can be downloaded again is removed |
| Speed cameras | On | Only where allowed (Italy) |
| Fuel stations on the map | On | Adding one to the ride is a separate action |
| Cheapest fuel stops | On | Italy, France, Spain and Portugal. Needs "Update prices". The ride sheet suggests the cheapest refuel stops from the price each station on the route reported to the ministry (MIMIT in Italy, the open data of France, Spain and Portugal; the French price is the cheaper of E10 and SP95), only when they save at least 1 € with a detour of 3 km or less (to the station and back) and never beyond 85 % of the tank range. Prices older than 3 days carry "check at the pump", older than 14 days are ignored. The station price tiles are downloaded like the average prices (once a day, only on Wi-Fi when "Download only on Wi-Fi" is on); which tiles is decided on the phone, so no position is sent. Chips with the price appear on the stations of the active route, and navigation and the Ride Display can remind you of the next cheap fill-up (never spoken, dismissible). See [PRICES.md](https://github.com/NanuNic9379/RidePlan/blob/main/data/PRICES.md) |
| Sunset warnings | On | The ride sheet says when you arrive after dark, for the ride's own date; navigation warns once if the arrival moves past it. "Count as dark": at sunset (default), 15 or 30 min before |
| Cold warnings | On | Cold and ice risk on the ride sheet and a hint on the Ride Display when the cold point is within 25 km. Needs "Weather along the ride". "Warn me at or below": 3, 5 (default) or 8 °C; ice risk is fixed at 1 °C |
| Hints on the Ride Display | On | The sunset and cold banner under the turn arrow |
| Say each hint once | On | The hint is also spoken once per ride; follows the voice mute button |
| Break reminder | 2 h | Off, 1.5 h, 2 h or 3 h of riding |
| Hairpin warnings | Sound | Off, sound or voice; bends with a radius under 25 m |
| Battery saver while navigating | Automatic | Off, automatic (20% battery or less, not charging) or always. See [Battery saver](#battery-saver) |
| ZTL warnings | 500 m | Off, 300 m, 500 m or 1 km before a possible ZTL, on the route and after a detour |
| Show ZTL zones on the map | On | Soft fill and outline, from zoom 11 (also a switch of the map layers) |
| Warn about ZTL in route planning | On | A line in Things to know |
| Avoid ZTL zones in new routes | Off | The default of the Restricted zones switch in Route options; offered once at the first warning |
| Show low-emission zones (ZBE) | On | Information only, never a warning or a reason to reroute |
| Photo spots on the map | Off | Locally saved photographer spots |
| Now-playing bubble | Off | Shows the Android media session while navigating: a round icon that opens the controls, folding back 30 s after the last touch or with its arrow; a long press hides it until the next track. Media text is never saved |
| Voice commands | Off | Needs Android 12 or later and the offline speech pack of the language |
| Lean statistics | Off | Records gyroscope and accelerometer while navigating |
| Crash alert and emergency contacts | Off | Set up by the rider; see [Security and privacy](security-privacy.md) |
| Publish on Nostr | Off | Public sharing, external signer; see [social.md](../social.md) |

## Home screen widget (Android, #643, #695)

One RidePlan widget, that the rider sets up when placing it and again from
long-press, Reconfigure (Android 12 and later). Steps: a preset (Start ride, Last ride, Next ride, Bike,
Fuel, Places, Custom), the data of each slot, and the tap action, hide option and theme. Every widget has a
header (RidePlan mark, context such as the bike or "Last ride · 20 Dec", and "~ est." with the time of
the last update), an icon and a label above each value, in light or dark. Custom starts with a ready mix
(this week, this month, odometer, next service); an unfilled slot is a "+ Add" tile and a custom widget
with no slot says "Choose what to show". Step 2 keeps the live preview on top and lists the data by
category with icons. The Fuel preset shows the safe range (tank × km per litre × 0.85 from the Garage),
the litres and estimated cost of the next planned ride (typed price, else the built-in average of the
countries crossed, offline; only the final numbers reach the widget, never a country), whether the ride
is longer than the safe range ("Refuel stop") and the km since the last refuel. That last number comes
from the "Refueled" tap while navigating, which now saves the bike's odometer and the time on the phone
(`Bike.lastRefuelKm`, `lastRefuelAt`, backup only). Missing data is said, never a zero: "Set up in
Garage", "No price", "No ride", "No refuel yet". Each widget keeps its own
set-up, so two widgets can show different things. It draws only a small summary the app saves
(km totals, last ride, next planned ride, bike odometer and service estimate, marked "~"): numbers
and dates, never a place, a route or a position. The summary is saved only after the rider turns on
"Home screen widgets" in Settings (off by default; the set-up screen offers it), and it is written
only while a widget is placed. "Hide data on home screen widgets" blanks the values. The widget never
starts GPS, location or network work and a tap never starts recording or navigation by itself.
The summary and the set-ups live in a private preferences file that is excluded from every backup,
so a widget restored on a new phone asks to be set up again.

### Saved places on the home screen (#755)

The widget can hold "Go to" tiles for the saved places (#170). The set-up has a **Places** preset, and
Custom widgets have a **Places** group in the slot picker ("Next saved place", the first one not already
on the widget, or a named place). Tiles follow the order of the Home row and the size: 1, 3, 3, 6, 9 and
12 tiles at 2x1, 2x2, 4x1, 4x2, 4x3 and 4x4. 2x1, 2x2 and 4x1 draw one-line chips; 4x2 and taller draw
tiles with the pin the rider picked above the name, and an "Add" tile while there is room. With no
places the widget offers "Add a place" (opens Saved places); with the existing "Go to" switch off it says
so. There is no separate master switch.

A tile starts a quick trip from the rider's position in Fast mode, the same flow as the Rides page. It
is the first widget tap that starts navigation, so it is guarded: the intent is explicit (our own
activity), carries only the place id (`PlaceShortcut`), and the app looks the place up; a deleted place
opens Saved places and says "The place is no longer saved". When the road data is on the phone the trip
opens the Ride Display after a 4-second Cancel strip (a tap in a pocket can be undone); otherwise the
sheet of the quick trip shows the download with progress, no GPS (Try again, Choose another start),
waiting for Wi-Fi, no space and area not covered. During a navigation the tap changes nothing.
The names and pins are saved for the widget in the private widget preferences (never the coordinates),
only while a widget is placed. **Hide place names** (per widget, and "Hide data on home screen widgets")
shows a pin and "Place 1", "Place 2" instead.

**Launcher shortcuts** (Settings, off by default) adds dynamic shortcuts for the first four places to the
app icon's long-press menu, and a place's menu on the Saved places page offers "Add to home screen" to
pin one. Both refresh when a place is saved, renamed, reordered or deleted (`keepPlaceShortcutsInSync`,
same pattern as ride shortcuts); a pinned shortcut of a deleted place is disabled with "The place is no
longer saved", and all of them are turned off with "Turned off in Settings" when the switch goes off.

### Fuel left on the widget (#878)

The Fuel preset starts with **Fuel left** (litres, a fill bar and the state "Reserve") and **Range left**
(km, the cautious 85 % of the range, `FuelRange.USABLE`) and **Last refuel** (Today / Yesterday / N days ago / date, "–" when unknown; then the header no longer repeats the fill-up); all are also in the Custom picker. They come from one
function, `FuelRange.tankLeft`, which the Garage, the widget summary and the Ride Display all call:
litres after the last fill-up minus km since then divided by km per litre, clamped to 0..tank. The Ride Display
counts down from the same km (`Bike.rangeStartKm`, `RangeLeft(startLeftKm)`), so the two always agree. A missing
tank, consumption, fill-up, odometer, or the odometer from rides being off gives "–"; a consumption is never guessed.
The bike keeps `litresAfterRefuel`, `previousRefuel` (for Undo), `reserveLitres` (default 15 % of the tank) and the
switches `fuelEstimate`, `reserveOnWidget`, `reserveNotification`. Each widget has a **Fuel buttons** switch
(`WidgetConfig.fuelButtons`, on by default for the Fuel preset; `WidgetConfig.migrated()` moves saved version-1 Fuel widgets
to the current default tiles when they still had an older default list, and turns the buttons on once): "Filled up" (a Glance `ActionCallback` that updates the profile with `durable = true`;
Undo for 2 minutes replaces it) and, only in reserve, "Station". They take the bottom row (3 slots on 4x2, 1 on 4x1 and 2x2; on 4x3 and taller their own row, never a tile row; tiles that need a planned ride give way to the next ones) and never appear on 2x1. Partial fills and fixing the estimate are in the bike page only.
"Station" sends the internal action `FUEL_STATION` (no position); the app reads the position, searches within
min(15 km, 80 % of the range left), at least 5 km (`FuelNearby`), and takes the cheapest station with a usable price
(the age rule of `FuelPlanner.candidates`: older than 14 days is ignored), preferring a closer one when the saving is
under 2 cents a litre. No price gives the nearest station and says so. The trip waits behind the 4-second Cancel
strip of the quick trip host. The reserve notice is off by default and has no figures.

## Ride Display (#638, #641, #707)

Navigation shows the map at full size with a few large figures at the edges. Four profiles choose the
data: Essential (turn, speed, arrival), Touring (adds next stop and range), Sport (big speed and
limit) and Group (speed and the riders; offered only during a group ride). The default profile is in
Settings, Riding, Navigation screen, Ride Display; it can also be switched while riding without stopping navigation or
recording. Mute, voice, skip stop, group and end are in the menu button.

**Ride screens** (Settings, Riding, Advanced, Ride screens) lets the rider choose, for each screen, which data
sits in each of the four slots (two at the top, two at the bottom) and its size: Compact (value only),
Standard (name and value) or Extended (also takes the slot beside it), starting from a preset such as
City. The defaults never change: a customised screen is a copy, and **Use default screen** or Reset
brings the original back. Editing is locked during navigation and while moving (it unlocks a few
seconds after stopping). A layout the app cannot read falls back to the default while riding. Lean
angle is listed but unavailable: the app has no live sensor for it. Code: `cockpit/RideLayouts.kt`,
`personal/RideLayoutPages.kt`.

## Battery saver

During navigation the battery goes mostly to the screen, then to drawing the map, then to the GPS.
With the battery saver on (always, or by itself at 20% or less while not charging; it goes off again
over 25%):

- **Screen.** It is no longer kept on: Android turns it off after its usual timeout. About 1 km
  before each turn (40 seconds ahead on fast roads), before a stop, a tight hairpin or a speed camera,
  the app turns it on again, over the lock screen, and keeps it on until the turn is behind you. Off the
  route, while recalculating or at the finish it stays on.
- **Map.** The arrow moves once per GPS position instead of gliding smoothly, and the map is drawn
  at most 20 times a second.
- **GPS.** On a long stretch at over 30 km/h with nothing ahead for at least 30 seconds before the
  first announcement, one position every 3 seconds instead of every second. Back to every second well
  before the next turn.
- **Sharing with the group.** One position a minute.

What never changes: every turn is still announced by voice, also with the screen off. With the crash
alert or the lean statistics on, the GPS stays at one position a second, because both need it. A
banner on the navigation screen says when the saver is on; **Turn off** keeps the screen on for the
rest of the ride. At the finish the arrival dialog shows the battery used and, after 15 minutes or
more, the use per hour.

## Offline behavior

- Without signal the app needs two things on the phone: the **road data** for the area of the ride
  (routing, re-routing, fuel stations, road notes) and the **map** of the ride. While you navigate
  both are fetched ahead of you, stretch by stretch, and removed when you finish. Where a stretch has
  not arrived, a new route follows the planned line.
- Normal map browsing needs the network (OpenFreeMap). The map fetched for a navigation is used
  without network until the navigation ends.
- Navigation uses the position on the phone; with a ride group, receiving friends' positions requires
  relay access and sending yours requires the per-navigation sharing opt-in.
- Import of a Google Maps short link and Nostr features need the network; everything else is local.

## Known limitations

- Beta software. Release v1.0 is targeted for 2027-03-15; the criteria are in [RELEASES.md](../RELEASES.md).
- Android only. No signed iPhone app.
- A ride can be routed only where road data is published (110 areas, see
  [worldwide coverage](../WORLDWIDE-COVERAGE.md)). Routes are only as good as OpenStreetMap there.
- The map is vector tiles from OpenFreeMap, saved along each ride; whole-region maps are not shipped.
- Fixed speed camera data is only used where the law allows it.
- ZTL data comes from OpenStreetMap, which is incomplete: hours, permits and exemptions change. The app
  always says "may be restricted, check the signs", never that access is allowed.
- Routing quality on twisty roads is a coarse per-road score in Valhalla; the field comparison with
  Kurviger is still open (#75).

## Adding a saved place or a private zone (#897)

Both dialogs use one place input (`PlaceInput`, state in `PlaceInputState`): the planner's search field
(`PlaceSearchState`: the phone's place lists first, then online for what they lack; a picked result fills
Name). In the private zone dialog the text goes online only when the rider taps the search button or the
keyboard's Search key. With "Online place search" off only the phone is searched. Then "Where I am
now", and coordinates (lat, lon) folded under "Enter coordinates". The private zone dialog also has "One of
my saved places" (one tap turns, for example, Home into a zone, and fills Name), then Name (30 characters)
and the 500 / 750 / 1000 m radius. Save is enabled only when the last choice gives a point. The dialogs
never propose where saved rides start or finish: they save a point or an area, not a route.

## Quick trips to saved places (#170)

"Go to" chips (the first four saved places, same as the Explore row, behind the saved places switch) sit
under the title of the Rides page and under the search pill of the Explore map. A tap routes from the
current position in Fast mode, without saving the trip to Your rides. With the road data on the phone it
opens the Ride Display at once; otherwise a sheet shows what it waits for: road data downloading by
itself (progress, then the trip starts), waiting for Wi-Fi (with "Download on mobile data"), no space,
"Get road data automatically" off (a Download button), no road, or no position (Retry, Start from another
point, Cancel). A sheet with time, distance, arrival and the mode (Fast, Balanced, Curvy) shows only when
there is something to choose. Place names stay on the phone. The decision logic is `QuickTripFlow`.

## Road report data: export and import (#739)

Settings, Riding, Advanced, "Road report data" (only while Road condition reports are on): a page with the
counts (live, finished, imported) and two buttons, laid out like Backup. It is not part of the profile backup.

- **Export** opens a sheet. Default: live reports the rider made. Finished reports, reports imported from others
  and notes are opt-in. The rider id and the reviews are never written, and no ride track. Positions stay exact
  (the sheet warns about reports made near home or a garage). The file name (`road-reports-YYYY-MM-DD.json`) and
  size are shown before "Share..." (system share sheet, same route as GPX) or "Save to file" (document picker).
- **Import** reads a file, shows a preview (to add, already on the phone, expired, unreadable) and writes nothing
  until the rider taps Import; an Undo snackbar follows. Imported reports get source Imported and confidence 40%,
  never count as a confirmation, and keep their expiry (never longer than a new report of that kind).
- **Skipped**: same id; same category within 30 m with a compatible heading (same tolerance as route matching);
  expired or finished; unreadable entries (counted). The store cap of 2,000 holds: finished reports on the phone
  make room first, the rest is left out.
- **Errors**: nothing to export, not a road reports file, file from a newer format, nothing new to import. None
  changes data.

## Planned, not shipped

None of these should be read as available:

- An automatic backup (#1069) and a card for a tapped place (#1073).
- Exploring rides published by the community (#98).
- iPhone app (release v1.4).
