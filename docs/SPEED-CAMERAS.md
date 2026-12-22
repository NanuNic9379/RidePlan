# Speed-camera warnings: legality by country (#179)

**As of 2026-12-22.** This is a research note, **not legal advice**. Most rows rest on
secondary sources (device makers, motoring clubs, Wikipedia); only the ones marked
"primary" cite a law. Anything marked **?** is uncertain. Laws change: a person must check
the official text before the table is used to switch a country on.

## What RidePlan does today

- Camera warnings (map markers and in-navigation alerts) are **Italy only**, owner decision
  (#15, #62). `CountryRules.speedCameraWarningsAllowed(country)` is true only for `IT`, and only
  while the table says `speedCameraWarningsLegal = YES`. The road-notes build writes cameras
  for Italy only. See [country rules](COUNTRY-RULES.md) and
  [pass closures and speed cameras](pass-closures-and-speed-cameras.md).
- So no rider is shown a camera in a country where it may be illegal. The table below matters
  only if the owner ever extends the feature.
- The data comes from OpenStreetMap (`highway=speed_camera`): fixed cameras. The app has no
  mobile-control reports and does not read average-speed sections as such.

## Terms

- **Fixed**: a camera at a known place. **Mobile**: police van or tripod, place unknown in
  advance. **Section** (average speed, "Tutor", "tronçon"): two points, speed averaged between.
- **Detector** (radar/laser sensor in the vehicle) and **jammer** are a different thing from an
  app with a list of places. Detectors are illegal in most countries below; jammers almost
  everywhere. RidePlan is neither.
- Key legal question per country: is a *database of fixed places* allowed, is a *real-time
  report of mobile checks* (Waze-style) allowed, and what is the penalty.

## Table

Column "Code" is `speedCameraWarningsLegal` in `route/CountryRules.kt` today.

| Country | Fixed places | Mobile / real-time reports | Section control | Fine (reported) | Code |
|---|---|---|---|---|---|
| IT | Allowed (GPS databases). Fixed cameras must be signed and visible. | Detectors illegal; user reports tolerated **?** | Allowed (same as fixed) **?** | Detectors: up to about 3,300 EUR + confiscation | YES |
| FR | **Exact places forbidden.** Only "danger zones" (zones de danger) allowed | Same: zones only; no exact mobile positions | Zone only | Detectors/forbidden warning: 1,500 EUR, 6 points, device seized | NO |
| DE | Forbidden while driving (StVO §23 (1c)); owning is allowed | Forbidden while driving | Forbidden while driving | 75 EUR + 1 point (driver) | NO |
| AT | Apps tolerated, detectors illegal **?** | Unclear **?** | Unclear **?** | Detectors: 350-500 EUR reported | UNCLEAR |
| CH | **Forbidden**, also owning a warning device (SVG art. 98a, primary: not re-read, Fedlex needs JavaScript) | Forbidden | Forbidden | Fine (Busse) + confiscation; about 660 CHF reported | NO |
| ES | GPS databases of fixed cameras tolerated; detectors illegal | Unclear **?** | Unclear **?** | Detectors: up to 200 EUR + 3 points | YES |
| PT | Grey area **?**; detectors illegal | Unclear **?** | Unclear **?** | Detectors: 500-2,500 EUR reported | UNCLEAR |
| BE | Unclear **?**; detectors illegal. Vias asks to ban real-time reports (2024), so no ban on apps yet **?** | Unclear **?** | Unclear **?** | Detectors: confiscation, can be severe | NO |
| NL | Apps tolerated; detectors illegal | Tolerated **?** (Flitsmeister is a Dutch app) | Tolerated **?** | Detectors: 420 EUR + seizure | YES |
| LU | Reported illegal (single source) **?** | Reported illegal **?** | **?** | Fine, amount unknown | UNCLEAR |
| SI | No information found | **?** | **?** | Jammers up to 500 EUR (detectors legal) | UNCLEAR |
| HR | Reported tolerated; detectors illegal | **?** | **?** | Jammers 270 EUR | UNCLEAR |
| PL | Tolerated; using a detector while moving illegal | Tolerated **?** | Tolerated **?** | Not stated | YES |
| CZ | Not restricted for apps; jammers illegal | **?** | **?** | Jammers: up to 10,000 CZK | UNCLEAR |
| SK | No information on apps; using a detector in a vehicle illegal | **?** | **?** | 150 EUR for proven detector use | NO |
| HU | Reported tolerated; jammers illegal to use | **?** | **?** | Not stated | UNCLEAR |
| GR | Reported tolerated; detectors illegal | **?** | **?** | Detectors: 2,000 EUR, licence suspended 30 days | UNCLEAR |
| GB | Allowed (satnav databases); detectors legal, laser jammers illegal | Allowed | Allowed | Jammers: prosecution (perverting the course of justice) | YES |
| IE | No information on apps; detectors illegal (1991 regulations) | **?** | **?** | Confiscation + fine | UNCLEAR |

Also reported: Liechtenstein, Cyprus, North Macedonia and Turkey ban warnings outright
(TomTom, Saphe).

## Notes per country

- **France.** The strictest regime that still allows an app: since 2012 a driving-aid service
  must show only "danger zones" (reported lengths: 300 m in town, 2 km out of town, 4 km on
  motorways), never the exact camera; a 2023 text repeats that for fixed cameras
  ([Connexion, 2023](https://connexionfrance.com/practical/can-apps-such-as-waze-show-location-of-speed-cameras-on-french-roads/653108)).
  If RidePlan ever enabled France it would have to show zones, not points. The code today says
  NO, which is the safe reading. Primary text to check: Code de la route, art. R413-15.
- **Germany.** Possession is allowed, use of a device or app that warns of cameras while
  driving is not (StVO §23 (1c), [text](https://www.gesetze-im-internet.de/stvo_2013/__23.html)).
  Passengers using it is tolerated in practice **?**. Note that this also covers mobile and
  section warnings.
- **Switzerland.** Warning devices and apps are forbidden, with confiscation and criminal
  consequences ([TomTom](https://help.tomtom.com/hc/en-gb/articles/34671694910482-Are-Tom-speed-camera-warnings-legal)).
- **Italy.** GPS-based fixed-camera alerts are legal, radar detectors are not
  ([Confused.com](https://www.confused.com/car-insurance/guides/radar-detectors), UK site,
  older). Fixed cameras must be signalled. A 2025 national register of cameras (MIT) may make
  unregistered cameras unusable for fines **?**: the OSM data is therefore not a guarantee that a
  camera is active.
- **Spain, Netherlands, Poland, UK.** Apps with fixed places are legal in practice; detectors
  are banned in ES and NL.
- **EU level.** A Court of Justice ruling reported in Aug 2026 lets member states ban warning
  features in navigation apps; it does not force a ban
  ([Novinite, 2026-08-07](https://www.novinite.com/view_news.php?id=240022), news site, details
  not checked **?**). Expect national changes: recheck before enabling any country.

## Conclusion for the code

No entry of `CountryRules` clearly **contradicts** these findings, so the table is unchanged.
Where the code says YES (IT, ES, NL, PL, GB) the finding is "tolerated / legal for fixed
places", with mobile and section reports unclear. Because the feature is Italy only and shows
fixed cameras only, that is consistent. Before enabling a second country: (1) read the
primary law, (2) decide per country whether mobile or section data is shown, (3) for France
show zones only, (4) move the country into `SPEED_CAMERA_WARNINGS_COUNTRIES` and update
`CountryRulesTest`.

## Sources

- [Wikipedia, Radar detector (legality by country)](https://en.wikipedia.org/wiki/Radar_detector), read 2026-12-22.
- [TomTom, Are speed camera warnings legal?](https://help.tomtom.com/hc/en-gb/articles/34671694910482-Are-Tom-speed-camera-warnings-legal) (undated).
- [Saphe, Saphe abroad](https://saphe.com/world/articles/saphe-abroad) (undated).
- [TyreMap, Radar detectors and apps in Europe, 2026](https://tyremap.com/blog/radar-detector-apps-legal-europe/) (secondary, internally inconsistent).
- [VRT, Belgium speed checks reports](https://www.vrt.be/vrtnws/en/2024/01/23/speed-checks-belgium-ban-reports-waze-vias-coyote-flitsmeister0/), 2024-01-23.
- [Vias institute, Warning systems for speed cameras, report 2023-R-16-EN](https://www.vias.be/en/research/notre-publications/waarschuwingssystemen-voor-snelheidscameras/):
  has the international table of laws and fines; not read in full, the best next source.
- [StVO §23](https://www.gesetze-im-internet.de/stvo_2013/__23.html).

## Average-speed (Tutor) sections (#155)

Italy only, same border rule as the cameras. `data/road_notes.py --average-speed FILE.opl` keeps the
OSM relations `type=enforcement` + `enforcement=average_speed` with exactly one `from` and one `to`
member node (and the relation's `maxspeed`) as `averageSpeed` in `road-notes.json`; relations are not
exported as GeoJSON, so the workflows pass them as OPL text. In navigation the app warns at the start
and at the end (banner and voice, one warning slot with the cameras), says the limit when tagged, and
draws the stretch of the ride between the two gantries. Only when the ride follows the section in its
measured direction. Switch: Settings, Riding, Average-speed section warnings. Map data can be missing:
always check the signs.
