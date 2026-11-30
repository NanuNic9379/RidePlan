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

1. **Plan.** Tap the map to add stops, drag them, or import a GPX, KML, a Google Maps link or a
   RidePlan link. The route is computed on the phone with Valhalla using the motorcycle profile.
2. **Tune.** Curve level, avoid motorways, tolls and ferries, riding modes, and the vehicle profile
   (engine size: under 150 cc motorways are a hard ban) from the garage.
3. **Prepare.** The ride shows distance and time, fuel stations and range from the tank size and
   consumption, unpaved stretches and roads banned to motorcycles, per-country warnings, stops with
   duration and meeting times, and a ride sheet for the group. Long rides can be split into days with
   overnight stops.
4. **Get ready without signal.** One button downloads the road data around the ride and a map
   corridor along it, and reports what is still missing.
5. **Ride.** Turn-by-turn navigation with voice, speed limit, re-routing when you leave the route,
   an overview of the whole route, break reminders, hairpin warnings and optional crash alert.
6. **Share.** QR code, link or GPX file, with private zones that hide where you live. A received ride
   waits in "Received" until you keep or discard it. A new version of a ride ("v3: landslide on the
   SP12") can replace the old one.
7. **Look back.** Rides ridden, recorded outings and, if the sensors are enabled, curves and lean
   after the ride. Backup and restore of the profile file.

Flows in detail: [Data flows](data-flows.md).

## Shipped capabilities and where they are described

| Area | Shipped today | Details |
|---|---|---|
| Routing | On-phone Valhalla, curves level, avoid motorways, tolls, ferries, riding modes, safety settings (no trails or tracks, restrictions never ignored) | [ROUTING.md](../ROUTING.md) |
| Road data | Italy and other configured areas, built monthly, downloaded per grid cell with the size shown first | [WORLDWIDE-COVERAGE.md](../WORLDWIDE-COVERAGE.md) |
| Offline | Road data cells, fuel stations, road notes, and a MapLibre offline map per ride | [OFFLINE-MAP.md](../OFFLINE-MAP.md), [ready-without-signal.md](../ready-without-signal.md) |
| Navigation | Offline guidance, voice (phone text-to-speech), speed limit, re-route, foreground service so it continues with the screen off | [Architecture](architecture.md) |
| Surface and bans | Unpaved stretches and roads banned to motorcycles flagged on the ride | [surface-and-bans.md](../surface-and-bans.md) |
| Country rules | Warnings (vignettes, tolls, rules) for the countries a ride crosses | [COUNTRY-RULES.md](../COUNTRY-RULES.md) |
| Seasonal closures, speed cameras | Closures from road notes; fixed speed cameras only where the law allows it (Italy) | [pass-closures-and-speed-cameras.md](../pass-closures-and-speed-cameras.md) |
| Stops and versions | Stop kinds, plans (purpose, time, pause, note), ride sheet, versioned updates | [stops-ride-sheet.md](../stops-ride-sheet.md), [ride-versions.md](../ride-versions.md) |
| Multi-day | Balanced days with overnight stops, daily cap | [multi-day-trips.md](../multi-day-trips.md) |
| Import and export | GPX in and out, KML and Google Maps link in, QR and link out. GPX carries no timestamps | [Data flows](data-flows.md#sharing-and-importing-a-ride) |
| Updates | GitHub flavor checks the latest Release, downloads, verifies SHA-256 and hands the APK to Android's installer | [Data flows](data-flows.md#update-download-and-install) |
| Languages and units | English, Italian, German, French, Spanish; km or miles | [CONTRIBUTING.md](https://github.com/NanuNic9379/RidePlan/blob/main/CONTRIBUTING.md#translations) |

## Settings

Stored in the profile file ([Data model](data-model.md)); defaults are those in code.

| Setting | Default | Meaning |
|---|---|---|
| Units | Automatic | Km or miles, from the phone country when automatic |
| Theme | System | System, light or dark |
| Download only on Wi-Fi | On | Road data can weigh tens of MB |
| Check for updates at start | On | GitHub flavor only |
| Background update checks | Off | About every 12 hours, needs notification permission on Android 13+ |
| Speed cameras | On | Only where allowed (Italy) |
| Fuel stations on the map | On | Adding one to the ride is a separate action |
| Break reminder | 120 min | Zero turns it off |
| Hairpin warnings | Sound | Off, sound or voice |
| Photo spots on the map | Off | Locally saved photographer spots |
| Now-playing bubble | Off | Shows the Android media session while navigating; media text is never saved |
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
- Offline road data exists only for the areas configured and built so far; a ride outside them cannot
  be routed offline. Check the Releases for what is currently published.
- The map is vector tiles from OpenFreeMap, saved along each ride; whole-region maps are not shipped.
- Fixed speed camera data is only used where the law allows it.
- Routing quality on twisty roads is a coarse per-road score in Valhalla; the field check against
  Kurviger is still open (#4).

## Planned, not shipped

Listed in the README and in the issues; none of these should be read as available:

- More offline areas (Alps first, then France, Spain-Portugal, Germany-Austria-Switzerland, Balkans) (#1, #14).
- Unpaved roads: avoid, allow or prefer, and a map layer (#9).
- Publishing rides on Nostr with an external signer is in progress (#3, #11); friends on the map and
  community rides are planned (#16, #32).
- iPhone app (release v1.4).
