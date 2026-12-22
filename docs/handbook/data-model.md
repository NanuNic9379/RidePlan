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
| `Bike` | Garage entry: name, type, engine class, tank and consumption or electric range, drive and cooling, odometer, maintenance rules and log. Drives engine-size rules and range. |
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
| Backup | The user saves and restores the profile file; a corrupt file is moved aside and a fresh profile starts. "Delete all data" overwrites it with a new profile. |

## What leaves the phone

Only what the rider shares, publishes or downloads: see [Security and privacy](security-privacy.md)
and [PRIVACY.md](../PRIVACY.md). Private zones, the exact home location, contacts and recorded tracks are
never part of a shared ride.
