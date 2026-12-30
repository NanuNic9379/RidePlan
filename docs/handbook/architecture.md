# Architecture

## System context

![System context: the rider, other riders, the app and the external services it talks to](../assets/diagrams/context.svg)

Source: [`context.mmd`](https://github.com/NanuNic9379/RidePlan/blob/main/docs/diagrams/context.mmd).
RidePlan has no backend. Every external party is a static file host (GitHub Releases, OpenFreeMap),
an optional public relay network (Nostr) or a link resolver (Google short links).

## Modules

| Module | What it holds |
|---|---|
| `shared/` | Kotlin Multiplatform library with Compose Multiplatform UI: almost all logic (ride model, GPX and link parsing, route options, navigation, profile, Nostr events). Targets Android and iOS. Strings live in `shared/src/commonMain/composeResources/values*/strings.xml`. |
| `androidApp/` | The Android application: activity, `Session` view model, services, Valhalla engine wrapper, MapLibre offline packs, the update code of the `github` flavor. |
| `iosApp/` | Xcode project that hosts the shared UI (`MainViewController`). Builds for the simulator on macOS; not distributed. |
| `data/` | Python scripts (standard library only) and JSON configuration of the road-data pipeline, with unit tests. |
| `scripts/` | CI helpers: APK size budget, permission allowlist check, docs check. |
| `.github/workflows/` | CI, release, road data, permissions, dependency verification and docs checks. |
| `docs/` | This handbook and the design notes, published with GitHub Pages. `docs/r/` is the static page that opens ride links. |

![Component diagram of the modules and main packages](../assets/diagrams/components.svg)

Source: [`components.mmd`](https://github.com/NanuNic9379/RidePlan/blob/main/docs/diagrams/components.mmd).

## Layers

1. **UI** (`shared`: `App.kt`, `personal/`, `ui/`, screens in `ride/`, `route/`, `nav/`): Compose
   screens, theme and motion. Text only through `stringResource`.
2. **Domain** (`shared`: `ride/`, `route/`, `nav/`, `profile/`, `log/`): pure Kotlin, covered by
   tests in `:shared:testAndroidHostTest`. Examples: `Ride`, `RideLink`, `RideImport`, `PrivateZones`,
   `RoutingAreas`, `BackgroundData` (what to fetch next while navigating), `RideMap` (tile corridor), `Navigator`, `ProfileData`.
3. **Platform interfaces** (`shared`): `NavigationPlatform`, `PlatformActions`, relay transport. The
   shared code asks, the platform answers (location, text-to-speech, files, URLs).
4. **Platform implementations** (`androidApp`): `RouteService`, `NavigationService`,
   `RideMapDownloads`, `RideIntake`, `AndroidNostrSigner`, `OkHttpRelayTransport`, update classes.
   iOS implementations are not written beyond the host controller.

## Android specifics

- **Flavors.** `github`: Release APKs with in-app update (`BuildConfig.UPDATE_REPO`), installs through
  `PackageInstaller`. `fdroid`: no updater and no permission to install apps. The permission lists
  of both are versioned in `androidApp/permissions/` and checked by CI.
- **Version.** `versionCode` is the number of commits on `main`, plus 100 for official release builds;
  `versionName` is `<major.minor>.<patch>` with `patch = versionCode - rideplan.versionPatchBase` (both in `gradle.properties`, #872); `versionCode` itself never resets.
- **ABI splits.** One APK per processor.
- **`Session`** (an `AndroidViewModel`) keeps the open ride, the `ProfileStore`, the route service and the
  ride-map downloads alive across activity recreation (theme, language, font changes).

## Persistence

| What | Where | Notes |
|---|---|---|
| Profile, rides, zones, garage, settings, recorded tracks | One JSON file read and written by `ProfileStore` | A corrupt file is set aside as a backup and the app starts from a new profile. Included in the user's backup file. See [Data model](data-model.md). |
| Nostr settings (relays, followed rides) | Separate file (`SocialStore`) | Not in the backup; removed by "Delete all data". |
| Road data | App files, one folder per area (`cells.json`, packs, fuel lists, `road-notes.json`, `places.tsv.gz`), one world place index `places-world.tsv.gz` | Checked against the Valhalla version of the app before use. |
| Offline ride maps | `maplibre.db` in the app files folder (MapLibre offline packs) | Pack metadata is a small JSON (`RideMapInfo`). Moved out of the cache folder so Android does not empty it. |
| Small preferences | `SharedPreferences` (`map`, `route`, `navigation`, `whats_new`, `updates`) | Route options, map state, update dismissals. |
| Downloaded update APK | `files/updates/` | One at a time; checksum and installed signer history verified before install handoff. |

## Background work and services

| Work | Mechanism | Trigger and limits |
|---|---|---|
| Location | One-shot fix for explicit map centering/planning when requested; foreground service of type `location` with a notification ("Stop navigation") for continuous navigation fixes | No continuous/background location outside navigation. Group sending is an explicit opt-in within navigation. |
| Update check | WorkManager periodic work (`UpdateCheckWorker`), GitHub flavor | Every 12 hours when online, only after the rider opts in and grants notifications. Network only. |
| Followed rides check | WorkManager periodic work (`FollowedRidesWorker`), all flavors | About once a day, unmetered network only, random delay, never while navigating, only after the rider opts in (Nostr settings) and grants notifications. One REQ per relay for all followed rides; notifies, never changes a ride. Rules in `DailyCheck`. |
| Update download | Worker (`UpdateDownloadWorker`) | Started by the rider's Update tap; survives the app UI going away. Downloads and verifies the APK; the install itself is confirmed by the rider in the system dialog. |
| Road data and map downloads | Coroutines in `Session` | Wi-Fi only by default. Ride maps stop themselves if they would pass 3,000 tiles or 50 MB. |
| Media controls bubble | `NotificationListenerService` | Optional; Android binds it only after the rider grants access. |

## Permissions

The authority is [PRIVACY.md](../PRIVACY.md); the code list is `androidApp/src/main/AndroidManifest.xml`
and `androidApp/permissions/*.txt`. In short: `INTERNET` and `ACCESS_NETWORK_STATE`; fine and coarse
location only for user-requested map fixes and navigation; `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_LOCATION`;
`POST_NOTIFICATIONS`; `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (optional prompt); `VIBRATE`, `WAKE_LOCK`
and `USE_FULL_SCREEN_INTENT`; `TURN_SCREEN_ON` for the navigation battery saver; and, for the crash alert only, `CALL_PHONE`, `SEND_SMS` and
`READ_PHONE_STATE`. There is no `ACCESS_BACKGROUND_LOCATION`.

## External integrations

| Service | Used for | Code |
|---|---|---|
| OpenFreeMap (`tiles.openfreemap.org`) | Map tiles and ride map download | `MapTiles.kt`, `RideMapDownloads.kt` |
| GitHub Releases | App updates (`rideplan-update.json`), road data (one `routing-<area>-<run>-<attempt>` Release per build, #653); area index on the `routing-index-data` branch | `GithubUpdater.kt`, `RouteService.kt` |
| Google short links (`maps.app.goo.gl`) | Only the redirects are read when importing a pasted link | `RideIntake.kt`, `ShortLink.kt` |
| Open-Meteo (`api.open-meteo.com`) | Weather along the ride, on the rider's tap: rounded stop points only, data CC BY 4.0 | `RideWeather.kt`, `WeatherFetch.kt` |
| Nostr relays | Optional publishing/following of rides and photo spots; encrypted live group position receive/send | `social/`, `live/`, `AndroidNostrSigner.kt` |
| Phone text-to-speech, geocoder, location | Voice, online place search (when the phone finds nothing, for addresses or on tap, #90; private zones only on tap), position | Android platform |

## iOS status

The shared module declares iOS targets and the Xcode project builds the app for the simulator on
macOS. The simulator build and tests are run by hand (the CI job is paused). `iosMain` holds only the
host controller and a few platform helpers, and the on-phone routing engine is still to be wired on
iPhone ([PROJECT.md](../PROJECT.md)), so the iPhone app is not usable for riding.
