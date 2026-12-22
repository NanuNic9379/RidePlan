# RidePlan

**Motorcycle routes, from rider to rider.**
Plan the ride, share it with whoever you want, no account and no company in between.

[![Buy me a coffee](https://img.shields.io/badge/Buy%20me%20a%20coffee-nanunic9379-FFDD00?logo=buymeacoffee&logoColor=black)](https://buymeacoffee.com/nanunic9379)

**[Website](https://nanunic9379.github.io/RidePlan/)** · **[Download the beta](https://github.com/NanuNic9379/RidePlan/releases/latest)** · **[Handbook](https://nanunic9379.github.io/RidePlan/handbook/)**

> Status: beta, Android 8.0+. Offline road data covers Italy and the Alps; more areas are coming (#14).
> Android APK in the [Releases](https://github.com/NanuNic9379/RidePlan/releases): pick `arm64-v8a`.
> The app updates itself from the Releases (GitHub version).
> Android asks to "install unknown apps" for any APK outside Google Play: that is normal. A Play Protect
> "harmful app" warning is not; see [how to verify the APK and what to report](SECURITY.md#installing-the-apk-which-warning-is-it).
> On Android 13+ the music controls need one extra step for sideloaded installs ("Allow restricted settings" in App info, then notification access): see [SECURITY.md](SECURITY.md#installing-the-apk-which-warning-is-it).

<p>
  <img src="docs/screenshots/ride-map.png" width="260" alt="A ride on the map with distance, time, navigate button and country warnings">
  <img src="docs/screenshots/ride-detail.png" width="260" alt="Ride detail with stops and ride sheet">
  <img src="docs/screenshots/rides.png" width="260" alt="List of saved rides with search and filters">
</p>

## What it does today
- **Plan the ride** on the map: search a place or tap to add stops, drag them, or import a GPX, KML,
  Google Maps link or RidePlan link.
- **Route computed on the phone** (Valhalla, motorcycle profile), offline once the area is downloaded:
  riding modes (Fast, Balanced, Curvy), curve level, avoid motorways, tolls and ferries, unpaved roads
  avoided, allowed or preferred; the bike in your garage adds its rules (under 150 cc no motorways).
- **Without signal**: the road data and the map ahead of you are fetched by themselves while you navigate, and removed when you finish.
- **Turn-by-turn navigation**, offline, with voice, speed limit, re-route, arrival time at the next stop,
  low fuel warning, hairpin warnings, break reminders, guidance along a GPX track, an overview of the
  whole route, optional voice commands and crash alert.
- **Range and fuel stations** along the ride, from your tank size and consumption.
- **Unpaved stretches**, roads banned to motorcycles and **ZTL zones** flagged on the ride, with an
  alternative route that avoids the zone.
- **Per-country warnings** (vignettes, tolls, rules); fixed speed camera data only where the law
  allows it (Italy).
- **Stops with duration and meeting times**, a ride sheet for the group, versioned ride updates
  ("v3: landslide on the SP12"), **multi-day trips** split into balanced days.
- **Share from rider to rider**: QR code at the bar, link, or GPX file, with private zones that hide
  where you live. Optional publishing on Nostr with an external signer, no servers of ours.
- **Ride together**: share your live position with the group over end-to-end encrypted Nostr relays;
  sending is opt-in for each navigation.
- **Look back**: rides ridden, recorded outings, statistics in plain words and, with the sensors on,
  curves and lean angle after the ride. Garage with maintenance reminders.
- **GPX in and out**: routes come and go from Garmin, TomTom, Calimoto, Kurviger.
- **Languages and units**: English, Italian, German, French, Spanish; km or miles. Light and dark theme;
  the map follows daylight.

## Coming next
- More offline areas: France, Spain-Portugal, Germany-Austria-Switzerland, Balkans (#1, #14).
- Community ride discovery, ratings, comments and photos (#32).
- iPhone: the shared code builds for the simulator; a signed app needs the Apple Developer Program.

## What it will never do
- Ask for email, phone number or registration.
- Sell or collect location data.
- Ads.

## Documentation
- **[Handbook on GitHub Pages](https://nanunic9379.github.io/RidePlan/handbook/)**: product, architecture, detailed [live group navigation](https://nanunic9379.github.io/RidePlan/handbook/live-group-navigation.html) and [driving statistics](https://nanunic9379.github.io/RidePlan/handbook/driving-statistics.html), data flows, maintenance, security and privacy. The rider-facing pages are also [in Italian](https://nanunic9379.github.io/RidePlan/it/manuale.html).
- [Project and architecture](docs/PROJECT.md)
- [How to contribute](CONTRIBUTING.md)
- [Privacy](docs/PRIVACY.md): no data collected, what connects to the internet and why.
- [Social design](docs/social.md): Nostr identity, published rides, friends on the map, community (#3, #16, #32).
- [Routing and curves](docs/ROUTING.md), [unpaved and bans](docs/surface-and-bans.md), [pass closures and speed cameras](docs/pass-closures-and-speed-cameras.md), [ZTL zones](docs/ztl.md)
- [Offline map of a ride](docs/OFFLINE-MAP.md), [worldwide coverage](docs/WORLDWIDE-COVERAGE.md), [country rules](docs/COUNTRY-RULES.md), [data sources and licences](docs/DATA-SOURCES.md)
- [Stops and ride sheet](docs/stops-ride-sheet.md), [ride versions](docs/ride-versions.md)
- [Initial analysis](docs/ANALYSIS.md)
- [Security](SECURITY.md): how to report a flaw and verify the APK signature.

## License
Source available, free for personal and non-commercial use:
[PolyForm Noncommercial License 1.0.0](LICENSE). Selling it or using it in a company's business
needs a commercial license, available on request: see [COMMERCIAL.md](COMMERCIAL.md).
Releases up to and including v0.1.513 remain available under the GPL-3.0.
The name and logo are not covered by the license: see [TRADEMARKS.md](TRADEMARKS.md).
Map data © OpenStreetMap contributors, ODbL license.

## Building

You need JDK 21 and the Android SDK (platform 37).

```
./gradlew :androidApp:assembleGithubDebug   # APK in androidApp/build/outputs/apk/github/debug
./gradlew :shared:testAndroidHostTest       # tests of the common code
```

Two Android flavors:
- `github`: the Release APKs. On startup it asks GitHub for the latest Release
  and, if it is newer, offers the update (#30). It is the only contact with GitHub:
  no data sent beyond the IP address of every web request. Off in debug builds.
- `fdroid`: without the in-app update and without the permission to install apps, for phones
  without Google services. F-Droid itself only lists free software, so it is not published there.

Releases are signed with a key that lives only in the repo secrets, never in the code.
Without those secrets the release build is signed with the debug key.

The iPhone app (`iosApp/`) builds only on macOS with Xcode; the pipeline job that builds it for
the simulator, unsigned, is paused and runs only when started by hand.

## Report a problem
Bugs and suggestions: write to [rideplan.app.assistance@gmail.com](mailto:rideplan.app.assistance@gmail.com) or open an
[issue](https://github.com/NanuNic9379/RidePlan/issues). The app has a "Report a problem" row in Info
that opens a draft in your mail app; nothing is sent until you press send. Security flaws go only
through the private vulnerability report described in [SECURITY.md](SECURITY.md), never by email.

## Follow RidePlan
News, releases and ride ideas on [Instagram](https://www.instagram.com/rideplan.app/) and [Facebook](https://www.facebook.com/profile.php?id=61597039382819).

## Support
RidePlan is free for personal use, source available and built in spare time. If it helped you find a better road,
you can [buy me a coffee](https://buymeacoffee.com/nanunic9379). Thank you!
