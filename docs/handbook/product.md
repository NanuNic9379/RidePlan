# Product

## What RidePlan is

A free, open-source Android app (beta) to plan a motorcycle ride, ride it with turn-by-turn
guidance and share it with other riders. Principles (from [PROJECT.md](../PROJECT.md)): from rider to
rider with no servers of ours, offline first, open formats (GPX), no data collected, GPL-3.0, global.

## Platforms

| Platform | State |
|---|---|
| Android 8.0+ (`minSdk 26`) | The shipped app. Signed APKs per processor (`arm64-v8a`, `armeabi-v7a`, `x86_64`) are published as GitHub Releases on every app-affecting merge to `main`. |
| Android, F-Droid flavor | Builds from the same code without the in-app updater and without the permission to install apps. The F-Droid submission is planned (#126). |
| iPhone | The shared Compose code and an Xcode project (`iosApp/`) build for the simulator, unsigned. There is no signed or distributed iPhone app: it needs the Apple Developer Program. The CI job for it is currently paused and runs only by hand. Planned for release v1.4 ([RELEASES.md](../RELEASES.md)). |

## Main journeys

1. **Plan.** Search for a place or tap the map to add stops, drag them, or import a GPX, KML, a Google
   Maps link or a RidePlan link. The route is computed on the phone with Valhalla using the motorcycle profile.
2. **Tune.** A riding mode (Fast, Balanced, Curvy) sets every switch in one tap; then curve level,
   motorways, tolls, ferries and unpaved roads (avoid, allow or prefer) can be changed by hand. The bike
   chosen in the garage adds its rules (engine size: under 150 cc motorways are a hard ban).
3. **Prepare.** The ride shows distance and time, fuel stations and range from the tank size and
   consumption, unpaved stretches and roads banned to motorcycles, per-country warnings, possible ZTL
   (restricted traffic) zones, stops with
   duration and meeting times, and a ride sheet for the group. Long rides can be split into days with
   overnight stops.
4. **Get ready without signal.** One button downloads the road data around the ride and a map
   corridor along it, and reports what is still missing.
5. **Ride.** Turn-by-turn navigation with voice, speed limit, re-routing when you leave the route,
   arrival time at the next stop, a low fuel range warning, an overview of the whole route, break
   reminders, hairpin warnings and, if turned on, voice commands and crash alert. With a GPX track the
   app says to follow it and, when you leave it, how to rejoin it.
6. **Share.** QR code, link or GPX file, with private zones that hide where you live. A received ride
   waits in "Received" until you keep or discard it. A new version of a ride ("v3: landslide on the
   SP12") can replace the old one. Optional: publish a ride on Nostr.
7. **Look back.** Rides ridden, recorded outings and, if the sensors are enabled, curves and lean
   after the ride. Garage with maintenance reminders. Backup and restore of the profile file.

On first start the app offers a short guided tour, which can be reopened from You, About and updates.

Flows in detail: [Data flows](data-flows.md).

## Shipped capabilities and where they are described

| Area | Shipped today | Details |
|---|---|---|
| Routing | On-phone Valhalla, curves level, riding modes, motorways, tolls, ferries and unpaved roads avoidable, access restrictions never ignored | [ROUTING.md](../ROUTING.md) |
| Road data | Italy and the Alps, built monthly, downloaded per grid cell with the size shown first | [WORLDWIDE-COVERAGE.md](../WORLDWIDE-COVERAGE.md) |
| Offline | Road data cells, fuel stations, road notes, and a MapLibre offline map per ride; optional automatic removal of unused data | [OFFLINE-MAP.md](../OFFLINE-MAP.md), [ready-without-signal.md](../ready-without-signal.md) |
| Navigation | Offline guidance, voice (phone text-to-speech), speed limit, re-route, guidance along a GPX track, foreground service so it continues with the screen off | [Architecture](architecture.md) |
| Voice commands | Repeat, next stop, how far, skip the stop, mute, unmute, end navigation; recognized on the phone only, microphone opened only after a tap | [PRIVACY.md](../PRIVACY.md) |
| Surface and bans | Unpaved stretches and roads banned to motorcycles flagged on the ride; map layer of unpaved and closed roads | [surface-and-bans.md](../surface-and-bans.md) |
| ZTL zones | Restricted traffic zones mapped on OpenStreetMap: warning on the ride for the departure time, alternative route that avoids the zone, warning while navigating (distance set in Settings, also off the route) | [ztl.md](../ztl.md) |
| Country rules | Warnings (vignettes, tolls, rules) for the countries a ride crosses | [COUNTRY-RULES.md](../COUNTRY-RULES.md) |
| Seasonal closures, speed cameras | Closures from road notes; fixed speed cameras only where the law allows it (Italy) | [pass-closures-and-speed-cameras.md](../pass-closures-and-speed-cameras.md) |
| Stops and versions | Stop kinds, plans (purpose, time, pause, note), ride sheet, versioned updates | [stops-ride-sheet.md](../stops-ride-sheet.md), [ride-versions.md](../ride-versions.md) |
| Multi-day | Balanced days with overnight stops, daily cap | [multi-day-trips.md](../multi-day-trips.md) |
| Import and export | GPX in and out, KML and Google Maps link in, QR and link out. GPX carries no timestamps | [Data flows](data-flows.md#sharing-and-importing-a-ride) |
| Nostr | Optional public publishing of rides and photo spots, new versions of followed rides; the key stays in an external signer app | [social.md](../social.md) |
| Updates | GitHub flavor checks the latest Release, downloads, verifies SHA-256 and hands the APK to Android's installer | [Data flows](data-flows.md#update-download-and-install) |
| Languages and units | English, Italian, German, French, Spanish; km or miles | [CONTRIBUTING.md](https://github.com/NanuNic9379/RidePlan/blob/main/CONTRIBUTING.md#translations) |

## Settings

Stored in the profile file ([Data model](data-model.md)); defaults are those in code.

| Setting | Default | Meaning |
|---|---|---|
| Units | Automatic | Km or miles, from the phone country when automatic |
| Theme | System | System, light or dark; app screens only |
| Map colours | Follow daylight | Light map by day, dark from civil dusk to civil dawn (sun 6° below the horizon) at the phone's position, else the map centre or the ride start, checked every minute; or always light, always dark. Without any position the map follows the theme |
| Download only on Wi-Fi | On | Road data can weigh tens of MB |
| Check for updates at start | On | GitHub flavor only |
| Background update checks | Off | About every 12 hours, needs notification permission on Android 13+ |
| Remove unused map data | Never | After 30, 60 or 90 days without use; only data that can be downloaded again is removed |
| Speed cameras | On | Only where allowed (Italy) |
| Fuel stations on the map | On | Adding one to the ride is a separate action |
| Break reminder | 2 h | Off, 1.5 h, 2 h or 3 h of riding |
| Hairpin warnings | Sound | Off, sound or voice; bends with a radius under 25 m |
| ZTL warnings | 500 m | Off, 300 m, 500 m or 1 km before a possible ZTL, on the route and after a detour |
| Photo spots on the map | Off | Locally saved photographer spots |
| Now-playing bubble | Off | Shows the Android media session while navigating; media text is never saved |
| Voice commands | Off | Needs Android 12 or later and the offline speech pack of the language |
| Lean statistics | Off | Records gyroscope and accelerometer while navigating |
| Crash alert and emergency contacts | Off | Set up by the rider; see [Security and privacy](security-privacy.md) |
| Publish on Nostr | Off | Public sharing, external signer; see [social.md](../social.md) |

## Offline behavior

- Without signal the app needs two things on the phone: the **road data** for the area of the ride
  (routing, re-routing, fuel stations, road notes) and the **map** of the ride. The ride screen says
  which of them is missing, and whether the saved map is older than the published tiles.
- Normal map browsing needs the network (OpenFreeMap). A saved ride map is used without network.
- Navigation uses the position only on the phone; no network is needed once the data is there.
- Import of a Google Maps short link and Nostr features need the network; everything else is local.

## Known limitations

- Beta software. Release v1.0 criteria are in [RELEASES.md](../RELEASES.md).
- Android only. No signed iPhone app.
- Offline road data exists only for the areas configured and built so far (Italy and the Alps); a ride
  outside them cannot be routed offline. Check the Releases for what is currently published.
- The map is vector tiles from OpenFreeMap, saved along each ride; whole-region maps are not shipped.
- Fixed speed camera data is only used where the law allows it.
- ZTL data comes from OpenStreetMap, which is incomplete: hours, permits and exemptions change. The app
  always says "may be restricted, check the signs", never that access is allowed.
- Routing quality on twisty roads is a coarse per-road score in Valhalla; the field comparison with
  Kurviger is still open (#75).

## Planned, not shipped

Listed in the README and in the issues; none of these should be read as available:

- More offline areas beyond Italy and the Alps.
- Friends' positions on the map during a ride (#16) and community rides with ratings, comments and
  photos (#32).
- F-Droid submission (#126).
- iPhone app (release v1.4).
