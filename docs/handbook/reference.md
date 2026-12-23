# Reference

## Glossary

| Term | Meaning |
|---|---|
| Area | A published unit of road data (for example Italy, Alps): its own build, Release and `cells.json`. |
| Cell | A 1-degree (about 100 km) square of road data. The app downloads only the cells around a ride. |
| Pack | A file of Valhalla tiles inside a cell set. |
| `cells.json` | Manifest of an area: Valhalla version, build id, cells and packs. |
| `places-data` | Branch holding `world.json` and `places-world.tsv.gz`, the world place index from GeoNames (`places-world.yml`, #90). |
| `routing-index-data` | Branch holding `areas.json`, the list of published areas and the Release of each latest build (#653). The `routing-index` Release is the frozen copy older app versions read. |
| Valhalla | Open-source routing engine run on the phone with the motorcycle profile. |
| MapLibre | Open-source map renderer; also stores the offline ride maps. |
| OpenFreeMap | Free hosted vector tiles used for the map. |
| Ride map | The temporary offline map of one stretch of the road, fetched while navigating. |
| Stretch | About 40 km of the calculated road: the unit fetched in the background while navigating. |
| Riding mode | Fast, Balanced or Curvy: one tap sets every route switch. |
| Private zone | A circle around a place (home, garage) cut out of everything the rider shares. |
| Stop kind | How much the exact point of a stop matters (stop, via point, pass-around...). |
| Ride version | A numbered update of a ride ("v3: landslide on the SP12"). |
| Received | The list where a ride from someone else waits until kept or discarded. |
| Outing | One time a ride was ridden, with its recorded track. |
| ZTL | Zona a Traffico Limitato, a restricted traffic zone as mapped on OpenStreetMap. The app only says it may be restricted. |
| Flavor | Android build variant: `github` (self-update) or `fdroid`. |
| Nostr | Open protocol of signed events on public relays, used for optional ride publishing. |
| Signer | Separate app (such as Amber) that holds the Nostr private key. |
| ABI | Processor type of an APK (`arm64-v8a`, `armeabi-v7a`, `x86_64`). |

## Architectural decisions

| Decision | Why | Where |
|---|---|---|
| Kotlin Multiplatform with Compose Multiplatform | One codebase for Android and iPhone | [PROJECT.md](../PROJECT.md) |
| No servers of ours, no accounts | Privacy and no running cost; routes travel rider to rider | [PROJECT.md](../PROJECT.md) |
| Valhalla on the phone | Only engine of the candidates that runs offline on both platforms and has a curvature cost | [ROUTING.md](../ROUTING.md) |
| Road data per area in GitHub Releases | Whole-country data is too large; per-cell download with size shown first; no hosting cost | [WORLDWIDE-COVERAGE.md](../WORLDWIDE-COVERAGE.md) |
| Map from OpenFreeMap, fetched per stretch while navigating | Free, open tiles; bounded download | [OFFLINE-MAP.md](../OFFLINE-MAP.md) |
| Ride data after `#` in share links | Never sent to a web server | [Data flows](data-flows.md#sharing-and-importing-a-ride) |
| Nostr relays for public sharing, external signer | No server of ours; the app never holds the key | [social.md](../social.md) |
| Version code from commit count | Monotonic, so each Release is newer for the updater | [MAINTAINING.md](../MAINTAINING.md) |
| Handbook in `docs/` with Jekyll, SVG diagrams from Mermaid | No new service, no third-party scripts, diagrams reproducible | [Maintainers](maintainers.md#updating-the-handbook) |

## Known gaps

- Offline road data covers the configured areas only; most of the world is not routable offline.
- No signed iPhone app; the iPhone CI job is paused and the iPhone routing engine is not wired.
- Nostr is optional: publishing, following and encrypted group live positions work; finding rides
  from the community is still planned.
- Field comparison of curves with Kurviger is open (#75); the two-week release-candidate field ride before v1.0 is open (#792).
- Data-source licence and terms review (#180), a full release and maintenance guide (#181) and a refresh of
  older design notes (#119) are tracked separately. The older design notes are kept as history: for how the
  app is built and released, trust the code, the README and the workflow files.
- The Italian version covers the rider-facing pages only (home, product, security and privacy, glossary,
  search); the technical pages and the design notes are in English.
- Diagrams are drawn by hand from the code; they are checked for freshness against their source files
  but not against the code, so reviewers must update them with the code they describe.

## Source links

- Repository: <https://github.com/NanuNic9379/RidePlan>
- Issues and milestones: <https://github.com/NanuNic9379/RidePlan/issues>
- Releases: <https://github.com/NanuNic9379/RidePlan/releases>
- Workflows: [`.github/workflows/`](https://github.com/NanuNic9379/RidePlan/tree/main/.github/workflows)
- Shared code: [`shared/`](https://github.com/NanuNic9379/RidePlan/tree/main/shared), Android shell:
  [`androidApp/`](https://github.com/NanuNic9379/RidePlan/tree/main/androidApp), data scripts:
  [`data/`](https://github.com/NanuNic9379/RidePlan/tree/main/data)
- Related handbook issues: #119, #180, #181, #289.
