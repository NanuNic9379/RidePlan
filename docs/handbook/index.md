---
title: RidePlan handbook
---

# RidePlan handbook

RidePlan plans motorcycle rides on the phone and shares them from rider to rider: no account, no
server of ours, route computed on the device. This handbook explains how it works today, for riders
who want details, for contributors and for the maintainer. It describes the repository as it is on
`main`; planned work is always marked as planned.

> Status: beta, Android. Offline road data is published for the 110 areas listed in
> [`data/routing-areas.json`](https://github.com/NanuNic9379/RidePlan/blob/main/data/routing-areas.json).
> The iPhone code builds for the simulator only.

[Leggi in italiano](../it/manuale.md): the rider-facing pages are also available in Italian.

## Start here

| I want to... | Read |
|---|---|
| Know what the app does, its settings and its limits | [Product](product.md) |
| Understand the layers, modules, storage and permissions | [Architecture](architecture.md) |
| Follow a flow: route planning, offline download, update, sharing, data and release pipelines | [Data flows](data-flows.md) |
| See what is stored on the phone | [Data model](data-model.md) |
| Build, test, release, run the data jobs, fix a failed run, update this handbook | [Maintainers and contributors](maintainers.md) |
| Check privacy, permissions, licences and data-use limits | [Security and privacy](security-privacy.md) |
| Trace group position sharing from opt-in to relay and map | [Live group navigation](live-group-navigation.md) |
| Understand GPS and sensor capture, curve analysis and statistics | [Driving statistics](driving-statistics.md) |
| Look up a term, a decision or a known gap | [Reference](reference.md) |
| Find a word anywhere | [Search](../search.md) |

## Existing design notes

These pages go deeper on one topic each and are the authority for it.

- [Project and principles](../PROJECT.md), [initial analysis](../ANALYSIS.md), [release plan](../RELEASES.md)
- [Routing and curves](../ROUTING.md), [unpaved roads and bans](../surface-and-bans.md),
  [pass closures and speed cameras](../pass-closures-and-speed-cameras.md), [ZTL zones](../ztl.md), [country rules](../COUNTRY-RULES.md), [speed-camera legality](../SPEED-CAMERAS.md)
- [Offline map of a ride](../OFFLINE-MAP.md), [data while you ride](../ready-without-signal.md),
  [worldwide coverage](../WORLDWIDE-COVERAGE.md)
- [Stops and ride sheet](../stops-ride-sheet.md), [ride versions](../ride-versions.md), [multi-day trips](../multi-day-trips.md), [sunset and cold warnings](../sunset-and-cold.md)
- [Social design (Nostr)](../social.md), [UX audit](../design/UX.md)
- [Riding telemetry definitions](riding-telemetry.md), [lean validation bench](lean-validation.md)
- [Privacy](../PRIVACY.md), [maintainer guide](../MAINTAINING.md), [field test checklist](../field-test.md)
- [Bug reports by email](../community/bug-reports.md), [social media](../community/social-media.md)

## Reporting problems

Bugs and suggestions: [rideplan.app.assistance@gmail.com](mailto:rideplan.app.assistance@gmail.com)
or a [GitHub issue](https://github.com/NanuNic9379/RidePlan/issues). The app also has
Settings, About and updates, "Report a problem", which opens a draft in your mail app; nothing is sent until you press send.
Security flaws never go by email: use the private report described in
[SECURITY.md](https://github.com/NanuNic9379/RidePlan/blob/main/SECURITY.md).

## Follow RidePlan

News and releases on [Instagram](https://www.instagram.com/rideplan.app/) and [Facebook](https://www.facebook.com/profile.php?id=61597039382819).

## About this site

It is plain Markdown in the `docs/` folder, built by GitHub Pages with Jekyll, with no theme, font,
script or analytics from another server. The diagram sources are versioned next to the rendered
images. How to change it: [Updating the handbook](maintainers.md#updating-the-handbook).
