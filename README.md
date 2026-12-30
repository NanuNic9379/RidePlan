# RidePlan

**Motorcycle rides, from rider to rider.**
A free Android app to plan a ride, ride it with turn-by-turn guidance and share it with your friends.
No account, no ads, no usage statistics.

[![Buy me a coffee](https://img.shields.io/badge/Buy%20me%20a%20coffee-nanunic9379-FFDD00?logo=buymeacoffee&logoColor=black)](https://buymeacoffee.com/nanunic9379)

**[Website](https://nanunic9379.github.io/RidePlan/)** · **[Download](https://github.com/NanuNic9379/RidePlan/releases)** · **[Handbook](https://nanunic9379.github.io/RidePlan/handbook/)**

> Status: **beta** (version 0.5), Android 8.0 or later. It changes often. The first official version,
> 1.0, is planned for March 2027. There is no iPhone app.

<p>
  <img src="docs/screenshots/app-route-options.png" width="250" alt="Route options: Curvy, Fast, Balanced and Touring, and switches to avoid motorways, tolls and unpaved roads">
  <img src="docs/screenshots/app-garage.png" width="250" alt="Garage with two bikes and their next services">
  <img src="docs/screenshots/app-add-bike.png" width="250" alt="Adding a bike: make, model and year, with the data filled in">
</p>

## Who it is for

For anyone who rides a motorcycle or a scooter, first of all if you are new to it. You plan where to
go, RidePlan tells you what is worth knowing before you leave, then guides you there.

## What it does today

**Plan**
- Search a town, a pass or a street address, or tap the map to add stops. Import a GPX or KML file, a
  Google Maps link or a RidePlan link.
- Choose how to ride: **Curvy, Fast, Balanced or Touring** (Touring avoids tight hairpins, steep and
  narrow roads). Avoid motorways, tolls, ferries or unpaved roads. Your bike sets its own rules, for
  example no motorways under 150 cc where the country forbids them.
- Ask for a round ride from where you are, of the length or time you like.
- Long ride? RidePlan suggests where to end each day and where to refuel, and says why.
- Before you leave it checks: roads closed to motorcycles, passes closed in winter, restricted traffic
  zones (ZTL), country rules and vignettes, a long stretch without fuel, arrival after sunset, weather
  and cold. Fuel and toll costs are estimates.

**Ride**
- Turn-by-turn voice guidance with speed limit, re-routing and arrival time at the next stop.
- Warnings for low fuel range, tight hairpins and breaks; speed camera warnings only where the law
  allows them.
- **Ride Display**: a calm screen with large figures (Essential, Touring, Sport, Group).
- Optional voice commands, road reports (pothole, oil, gravel) and a crash alert that texts and calls
  the contacts you choose. It is not an emergency service.

**Without signal**
- The route is calculated on your phone. Road data is published for 110 areas on every continent
  except Antarctica.
- While you navigate, the roads and the map ahead are downloaded by themselves and removed at the end.
  Rides you save get their road data in the background, on Wi-Fi.

**Ride together**
- Groups of friends on the map, and live position sharing for a time you choose, encrypted on the phone.
  Riders close to you can also be seen over Bluetooth. Someone at home can follow with a link.
- Share a ride as a QR code, a link or a GPX file. Private zones hide where you live.
- Optional: publish a ride on [Nostr](docs/social.md), an open network, where others can rate and
  comment on it.

**Afterwards**
- Rides done, recorded outings (also without navigating, if you turn it on), statistics and, with the
  sensors on, curves and lean angle. Estimates from the phone, not a score.
- **Garage**: more than a thousand entries for 19 makes, with service limits taken from the makers'
  manuals where available, maintenance reminders and a logbook.
- Home screen widgets: start a ride, last and next ride, bike, fuel, saved places.
- Backup to a file, with a password if you want.

**Languages and units**: English, Italian, German, French, Spanish; km or miles; light and dark theme.

**Limits.** It is a beta. Road data comes from OpenStreetMap and can be wrong or old: the signs on the
road always win. Fuel prices per station exist only in Italy, France, Spain and Portugal.

## Install

1. Open [Releases](https://github.com/NanuNic9379/RidePlan/releases) and take the newest release named
   **RidePlan 0.5.x (beta)**. The list also holds `routing-…` releases: those are road data, not the app.
2. Download the `arm64-v8a` APK (almost all phones). `armeabi-v7a` is for old 32-bit phones, `x86_64`
   for emulators.
3. Open the file. Android asks you to allow "install unknown apps": that is normal for any app from
   outside Google Play. A Play Protect **"harmful app"** warning is *not* normal:
   [tell us](SECURITY.md#installing-the-apk-which-warning-is-it).

The [Latest release](https://github.com/NanuNic9379/RidePlan/releases/latest) link on GitHub may show an
older build. That is fine to install: RidePlan then offers you the newest one.

**Updates.** RidePlan tells you when there is a new version and asks before installing it. Choose
**Stable only** or **Stable + Beta** in Settings, About and updates.

**Verify the file** (optional): compare its SHA-256 with `SHA256SUMS.txt` in the release, or check the
signing certificate, as described in [SECURITY.md](SECURITY.md#verifying-the-apk).

**Android 13 or later:** the music controls need one extra step for apps installed from a file. See
[SECURITY.md](SECURITY.md#installing-the-apk-which-warning-is-it).

## Privacy

RidePlan collects no data and has no servers of its own. The app uses the internet for maps, road data,
updates, prices, weather and a few other things, and each of those sites sees your IP address.
[The full list, with what each one receives](docs/PRIVACY.md). Most can be turned off in Settings.

## Report a problem

In the app: Settings, About and updates, **Report a problem**. It opens a draft in your mail app and
nothing is sent until you press send. Or write to
[rideplan.app.assistance@gmail.com](mailto:rideplan.app.assistance@gmail.com) or open an
[issue](https://github.com/NanuNic9379/RidePlan/issues). Say the app version and the phone.

**Security flaws** go only through the private vulnerability report described in
[SECURITY.md](SECURITY.md), never in an issue or an email.

## Documentation

- [Handbook](https://nanunic9379.github.io/RidePlan/handbook/): what the app does, how it is built,
  [live group navigation](https://nanunic9379.github.io/RidePlan/handbook/live-group-navigation.html),
  [driving statistics](https://nanunic9379.github.io/RidePlan/handbook/driving-statistics.html).
  The rider pages are also [in Italian](https://nanunic9379.github.io/RidePlan/it/manuale.html).
- [How to contribute](CONTRIBUTING.md) · [Project and principles](docs/PROJECT.md) · [Release plan](docs/RELEASES.md)
- [Routing and curves](docs/ROUTING.md), [unpaved and bans](docs/surface-and-bans.md),
  [pass closures and speed cameras](docs/pass-closures-and-speed-cameras.md), [ZTL zones](docs/ztl.md),
  [country rules](docs/COUNTRY-RULES.md)
- [Offline map of a ride](docs/OFFLINE-MAP.md), [worldwide coverage](docs/WORLDWIDE-COVERAGE.md),
  [data sources and licences](docs/DATA-SOURCES.md)

## Licence

**Source available, not open source.** The code is public and free for personal and non-commercial use
under the [PolyForm Noncommercial License 1.0.0](LICENSE). That licence does not meet the OSI
definition of open source, because it does not allow commercial use. To sell RidePlan or use it in a
company's business you need a commercial licence: see [COMMERCIAL.md](COMMERCIAL.md).
Releases up to and including v0.1.513 remain available under the GPL-3.0. The name and logo are not
covered by the licence: see [TRADEMARKS.md](TRADEMARKS.md). Map data © OpenStreetMap contributors, ODbL.

## Building

You need JDK 21 and the Android SDK (platform 37).

```
./gradlew :androidApp:assembleGithubDebug   # APK in androidApp/build/outputs/apk/github/debug
./gradlew :shared:testAndroidHostTest       # tests of the common code
```

Two Android flavours:
- `github`: the APKs in the Releases, with the in-app update check (off in debug builds).
- `fdroid`: without the in-app update and without the permission to install apps. It is not published on
  F-Droid, which lists only free software.

Releases are signed with a key that lives only in the repository secrets. Without it, a release build is
signed with the debug key. The iPhone code (`iosApp/`) builds only on macOS with Xcode, for the
simulator; its CI job runs only when started by hand.

## Follow and support

News on [Instagram](https://www.instagram.com/rideplan.app/) and
[Facebook](https://www.facebook.com/profile.php?id=61597039382819). RidePlan is built in spare time: if
it helped you find a better road, you can [buy me a coffee](https://buymeacoffee.com/nanunic9379). Thank you!
