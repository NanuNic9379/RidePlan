# Security and privacy

The authoritative records are [PRIVACY.md](../PRIVACY.md) and
[SECURITY.md](https://github.com/NanuNic9379/RidePlan/blob/main/SECURITY.md); this page is a map to them.

## Privacy in one paragraph

RidePlan collects no data: no accounts, ads, usage statistics or automatic crash reporting. Rides, stops
and settings stay on the phone, and the route is computed there. A location is read when you ask to
centre the map or plan from where you are, during navigation, and, only if you turn them on, by
automatic ride detection and crash detection. Recorded outings and lean figures stay in the profile and
in your own backup ("Your recorded outings" in [PRIVACY.md](../PRIVACY.md)). The internet is used for
maps, road data, updates, prices, weather, elevation, place lookups and, only if you turn it on, Nostr.
Each contacted server sees the phone's IP address and request time, as for any web page. The complete
list, with what each one receives, is the table in [PRIVACY.md](../PRIVACY.md).

## Permissions at a glance

| Permission | Why | When |
|---|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | The uses above; Wi-Fi-only downloads | Always declared |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | Map centering and planning fix, navigation, opt-in ride and crash detection | Requested when needed; continuous updates only during navigation or those detections |
| `ACCESS_BACKGROUND_LOCATION`, `RECEIVE_BOOT_COMPLETED` | Restart an opt-in detection after a reboot | Optional; asked only next to those two switches |
| `BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE` | Riders nearby over Bluetooth | Off by default |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION` | Keep guidance running with the screen off | While navigating |
| `POST_NOTIFICATIONS` | Navigation notification, optional update alerts | Android 13+ |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Optional battery exemption so guidance is not killed | Explained at first navigation; optional |
| `CALL_PHONE`, `SEND_SMS`, `READ_PHONE_STATE`, `USE_FULL_SCREEN_INTENT` | Crash alert texting and calling the rider's own emergency contacts | Only if the rider turns the crash alert on |
| `VIBRATE`, `WAKE_LOCK` | Alarm and keeping crash detection alive during navigation | During navigation |
| `TURN_SCREEN_ON` | Battery saver: wakes the screen before the next turn | During navigation, only with the battery saver on |
| `RECORD_AUDIO` | Voice commands, recognized on the phone only | Only if the rider turns voice commands on; the microphone opens only after a tap or a headset button press (the intercom's microphone when one is connected) |
| `REQUEST_INSTALL_PACKAGES`, `FOREGROUND_SERVICE_DATA_SYNC` | Downloading and installing an update from GitHub Releases, optional periodic checks | GitHub flavor only; Android always asks before installing |

CI checks the merged permissions against the
allowlists in `androidApp/permissions/`.

## Sharing and Nostr

Private zones, the first and last km cut and the preview apply to every way of sharing. Nostr publishing
is off by default, public, copied to relays run by others and cannot really be deleted; the app says so
before publishing. The Nostr private key stays in an external signer app; RidePlan stores only the public key.

## Security reporting and verification

- Report a flaw only through "Report a vulnerability" in the repository's Security tab. Reply within 7
  days; fix or plan within 90 days. Never by email and never in a public issue.
- Ordinary bugs and suggestions: rideplan.app.assistance@gmail.com or a public issue.
- Official APKs are signed with the certificate whose SHA-256 fingerprint is in
  [SECURITY.md](https://github.com/NanuNic9379/RidePlan/blob/main/SECURITY.md); verify with `apksigner verify --print-certs`.
- The in-app updater checks the APK SHA-256 against the manifest and verifies its signing-certificate
  history against the installed app before handing it to Android's installer; Android checks
  compatibility again.
- Supply chain: Gradle dependency verification (`gradle/verification-metadata.xml`), pinned action SHAs,
  least-privilege workflow permissions, owner approval on every change (CODEOWNERS).

## Licences and attribution

| Item | Licence |
|---|---|
| RidePlan | PolyForm Noncommercial 1.0.0, commercial licenses on request ([LICENSE](https://github.com/NanuNic9379/RidePlan/blob/main/LICENSE), [COMMERCIAL.md](https://github.com/NanuNic9379/RidePlan/blob/main/COMMERCIAL.md)); releases up to v0.1.513 remain under GPL-3.0 |
| Libraries | Listed with licences in the app (Settings, About, Licences), generated from `Licences.kt` and checked by `data/test_licences.py` |
| Map and road data | OpenStreetMap contributors, ODbL 1.0; extracts from openstreetmap.fr and Geofabrik |
| Map tiles | OpenFreeMap (OpenMapTiles); the OSM credit is shown on the map |
| Country borders | Natural Earth, public domain |

## External services and data-use limits

- **OpenFreeMap:** ride map downloads follow their offline rules: at most four parallel requests, an
  identifying user agent, and a cap of 3,000 tiles and 50 MB per ride.
- **OpenStreetMap data:** attribution and share-alike apply to the published road data.
- **Speed cameras:** fixed speed camera data is used only where the law allows it (Italy today); see
  [pass-closures-and-speed-cameras.md](../pass-closures-and-speed-cameras.md).
- **Google links:** only the redirects of a pasted short link are read, not the page.
- **GitHub:** Releases host APKs and data; GitHub sees the IP address and request time.
- Data-source licence and terms review is tracked in #180; it is not complete, so treat the table above as the
  current practice and not as legal advice.
