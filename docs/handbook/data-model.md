# Data model

RidePlan has no database server and no cloud copy. Everything the rider creates is one JSON file on
the phone (`ProfileData`, written by `ProfileStore`), plus a few downloaded files. The shared
Kotlin classes are `@Serializable`, so the file stays readable and old files keep loading because
new fields have defaults.

![Entity-relationship diagram of the persisted profile data](../assets/diagrams/er-model.svg)

Source: [`er-model.mmd`](https://github.com/NanuNic9379/RidePlan/blob/main/docs/diagrams/er-model.mmd).
The diagram lists the main fields only; the code is the authority
(`shared/.../profile/Profile.kt`, `Garage.kt`, `log/OutingTrack.kt`).

## Entities

| Entity | Notes |
|---|---|
| `ProfileData` | Root. `version`, the profile, rides, private zones, photo spots, bikes, default bike, settings, recorded tracks. |
| `Profile` | Local name, bike label, welcome flag, creation time, colour. No email, phone or account. |
| `SavedRide` | A saved or received ride: name, stops, optional track (flat list of coordinates), km and seconds, source (`GPX`, `KML`, `GOOGLE_LINK`, `RIDEPLAN_LINK` or planned on the map), favourite, notes, `ridden` dates, optional day cap for multi-day trips, `version` and a pending `update` (ride versions), the route options used (`options`, link format), the router's riding seconds from each stop to the next (`legSeconds`), toll and unpaved km (`tollKm`, `unpavedKm`; all three null for older rides and GPX tracks) and, for a received ride, `received` (time and channel). |
| `SavedStop` | Name, coordinates, kind (how much the exact point matters), overnight flag, and the stop plan: purpose, time, pause, note. |
| `PrivateZone` | Name, centre (already moved by a random distance, so the real place is not stored) and radius (500 m, 750 m, 1 km). |
| `PhotoSpot` | Local spot of one of two kinds: a photographer saying "I am here" (who, where, time window, optional gallery link, no photo) or a place with a photo (picked on the phone and kept privately, or a https link). Name, coordinates, enabled, per-field "share" flags and the Nostr address if it was imported. Spots saved before the kinds existed are read as a photo place when they have a link, else as a photographer. |
| `Bike` | Garage entry: name, make, model and year when known, type, engine class, tank and consumption or electric range, drive and cooling, odometer, maintenance rules and log, the jobs of the service. Drives engine-size rules and range. |
| `AppSettings` | The settings of [Product](product.md#settings), plus `EmergencySettings` (crash alert and contacts). |
| `OutingTrack` | A ride actually ridden: ride id, day, start time, compact encoded points with time, speed and altitude, summary, optional lean summary and recording quality (see [Riding telemetry](riding-telemetry.md)). Phone and backup only. |

## Other persisted data

| Data | Shape |
|---|---|
| Nostr settings | Separate JSON (`SocialStore`): relays and followed rides. Not part of the backup. |
| Ride groups | Separate local `RideGroups` store: ride id, nickname, creation time and group secret; not part of profile backup. Leaving a group removes its local key. |
| Road data per area | `cells.json` manifest, packs, fuel lists, `road-notes.json`, place index `places.tsv.gz` (#90); see [Data flows](data-flows.md#road-data-pipeline). |
| Area index | `areas.json` from the `routing-index-data` branch (the frozen `routing-index` Release for older versions): id, name, Release of the latest build, bbox, outline. |
| Offline ride maps | MapLibre offline packs in `maplibre.db` with `RideMapInfo` metadata. |
| Road conditions | Separate local JSON (`RoadConditionStore`, `route/RoadCondition*.kt`, #731): manual reports of potholes, loose material, damaged asphalt, oil/wet, roadworks. Schema `version` with migration steps; a corrupt file is moved aside. Not part of the profile backup yet. See [Road conditions](#road-conditions). |
| Backup | The user saves and restores the profile file (encrypted with a password if wanted); a corrupt file is moved aside and a fresh profile starts. "Delete all data" overwrites it with a new profile. |

## Road conditions

Step 1 of Road Intelligence (#623): manual, offline, no backend, no automatic rerouting. UI: Report button in the Ride Display, markers on the map, list and detail in the ride sheet; switches in Settings, Riding.

- **Report**: category, severity (low/medium/high), position, travel direction (null = both),
  created/expiry time, source (`MANUAL`, `IMPORTED` reserved), optional note, author id (a local
  pseudonymous id, never an account) and other riders' reviews.
- **One-tap report** is saved as `PENDING` with category `UNSPECIFIED`; details are added later (`complete`).
- **Default expiry** (days, counted from the report): oil/wet 3, roadworks 30, pothole 90, damaged
  asphalt 90, loose material (gravel, sand, leaves) 14, other 14, to-complete 7. A confirmation by
  another rider renews the expiry.
- **Lifecycle**: `PENDING -> ACTIVE -> CONFIRMED / DISPUTED -> RESOLVED / EXPIRED`. The balance of other
  riders' opinions picks CONFIRMED, DISPUTED or back to ACTIVE; RESOLVED and EXPIRED are final.
- **Confidence** (0..1): 0.5 manual (0.4 imported, 0.3 to-complete), +0.15 per other rider confirming,
  -0.2 per other rider disputing. The author confirming their own report changes nothing.
- **Export/import file** (#739, `RoadConditionExchange`): the same JSON as the local store, version 1, plus
  `format: "rideplan.road-conditions"` and `exportedAt`. The local store file now carries the marker too (older
  files without it still load). Export removes `authorId` and `reviews` always, `note` unless asked. Import
  requires the marker, rejects a newer `version`, skips bad entries, and stores reports as `IMPORTED`, `ACTIVE`,
  no author, no reviews, expiry capped at a fresh report's default, creation time not in the future.
- **Matching to a route** (`RoadConditionsAlong`, #734): a live report within 30 m of the route line whose
  direction fits the way the route passes it (60 degrees tolerance, as for speed cameras) is returned with
  its metres along the route. `merge` puts these, the OSM unpaved stretches (`RoadSurfaces`) and the banned
  stretches of an imported track (`TrackBans`) into one list ordered along the route. Pure functions, no
  network; routing is untouched.

## What leaves the phone

Only what the rider shares, publishes or downloads: see [Security and privacy](security-privacy.md)
and [PRIVACY.md](../PRIVACY.md). Private zones, the exact home location, contacts and recorded tracks are
never part of a shared ride.
