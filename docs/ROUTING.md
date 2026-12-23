# Routing: curves, safety and vehicle bans

Decision document for #4 ("does the motorcycle profile really pick the curves?") and status of
#8 ("vehicle profile: engine size and bans"). Written from the engine source code
(Valhalla 3.9.2, the version inside valhalla-mobile 0.6.6 and used to build the road data),
not from memory or from the online docs, which in places promise more than the code does.

Files: `src/sif/motorcyclecost.cc`, `src/sif/dynamiccost.cc`, `valhalla/sif/dynamiccost.h`,
`src/mjolnir/util.cc` (`compute_curvature`), `src/mjolnir/countryaccess.cc`, `src/loki/worker.cc`,
`lua/graph.lua`, all at tag `3.9.2`.

## What RidePlan sends

Every route uses `costing: motorcycle`. The `motorcycle` costing options built by
`ValhallaRoute.request` (`shared/.../route/Routing.kt`):

| Option | When | Value | Effect in the engine |
|---|---|---|---|
| `use_trails` | unpaved: Avoid 0, Allow 0.5, Prefer 1 | 0 by default | Avoid: bad surfaces cost the most the engine allows (see below); Allow: neutral; Prefer: small bonus (#9) |
| `use_tracks` | unpaved: Avoid 0, Allow 0.5, Prefer 1 | 0 by default | Avoid: tracks cost ×4 and 300 s to enter one; Allow: neutral; Prefer: ×0.8 |
| `exclude_unpaved` | unpaved = Avoid | true | **ignored by the motorcycle costing in 3.9.2** (only `auto` applies it); sent for newer engines |
| `destination_only_penalty` | always | 1800 s | entering a road open only to reach a destination (default 600 s) |
| `use_curvature` | curves | More 0.6, Lots 0.75, Max 1.0 | see "What drives the curves" |
| `use_highways` | avoid motorways / under 150 cc | 0 | motorway cost +8, trunk +4 (additive factors) |
| `use_highways` | Balanced / Curvy mode, motorways allowed | 0.25 / 0.1 | motorway +2 / +5.1, trunk half of that |
| `use_tolls` | avoid tolls | 0 | toll roads cost +2 |
| `use_ferry` | avoid ferries | 0 | ferries very expensive |
| `use_living_streets`, `service_penalty` | avoid towns | 0, 60 s | living streets ×3 + 500 s, service roads +60 s |
| `use_highways` | Touring mode, motorways allowed | 0.5 | motorway +4 (between Normal and Balanced) |
| `service_penalty` | Touring mode (towns avoided) | 300 s | service roads +5 min instead of +60 s |
| `exclude_highways` | under 150 cc | true | **hard ban** on motorway-class roads (needs `allow_hard_exclusions`, set in `RouteService`) |
| location `search_filter.max_road_class` | under 150 cc | `trunk` | no stop is snapped onto a motorway |

Never sent: `shortest`, `ignore_restrictions`, `ignore_access`, `ignore_oneways`,
`ignore_closures`, `ignore_non_vehicular_restrictions`. The engine defaults respect access tags,
turn restrictions and one-ways. A unit test (`RoutingTest.curvesNeverLeaveTheTarmac`) builds the
request for every combination of switches and checks all of the above.

`motorcycle` costing has no `use_primary` and no `use_hills` (those belong to `motor_scooter`).

## What drives the curves

Valhalla 3.9.2 does have a twistiness weight, but a simple one.

**The data.** At build time every road edge (the stretch between two junctions) gets a
`curvature` from 0 to 15 (`compute_curvature`): for each three consecutive shape points the
radius of the circle through them is scored `1500 / radius` (0 above 1 km, capped at 25), the
scores are averaged over the edge and capped at 15. Consequences:
- an edge drawn with only 2 points is "straight" (0), whatever the real road;
- one hairpin on a long edge is averaged away; a dense sequence of bends scores high;
- the score depends on how finely OpenStreetMap mappers drew the road;
- no elevation, no road width, no "scenic" or "pass" information.

**The cost.** With `use_curvature` above 0.5 the edge cost is multiplied by a factor that
*penalises straight roads* rather than rewarding curvy ones
(`1 + 6 · strength · straightness²`, strength = ((step − 10) / 10)², step = round(u · 20)):

| Level | `use_curvature` | straight rural road | perfectly curvy road | road in a town (density ≥ 7) |
|---|---|---|---|---|
| Normal | not sent | ×1 | ×1 | ×1 |
| More | 0.6 | ×1.24 | ×1 | ×2.5 |
| Lots | 0.75 | ×2.5 | ×1 | ×5 |
| Max | 1.0 | ×7 | ×1 | ×14 |

Suburban edges (density 3–6) get the same factor plus up to 10%. Only plain roads count:
ramps, roundabouts, tracks, service roads and living streets are treated as straight, so with
curves on they are penalised like the straightest road.

So a higher curves level in RidePlan means: straight and urban roads become expensive, the route
drifts towards rural roads drawn with many bends. It does not know a pass from a winding
suburban lane, and it cannot prefer a famous road over an anonymous one. The owner's test ride
(San Basilio → Padula) got about +14% km at Lots and +24% at Max.

## Safety: dirt, tracks, unnamed roads, limited traffic zones

What the engine **guarantees** (hard rules):
- roads with `access=no` / `motor_vehicle=no` / `motorcycle=no`, footways, paths, cycleways,
  steps and `smoothness=impassable` are never used;
- turn restrictions and one-ways are respected;
- under 150 cc, motorway-class roads are never used in the middle of a route.

What is only **made expensive** (a cost, not a ban):
- **unpaved roads.** The motorcycle costing allows every surface except impassable. With
  `use_trails=0` the factor added to the edge is: compacted +0.8, dirt +1.6, gravel +4, path +8
  (a normal road is about 1). `exclude_unpaved` would make it a ban but motorcycle costing in
  3.9.2 does not check it;
- **tracks** (`highway=track`): ×4 plus 5 minutes to enter, plus "straight" for the curves;
- **residents-only / destination-only roads and private roads**: 30 minutes to enter
  (RidePlan), so they are used only to reach a stop placed on them;
- **living streets** and **service roads**: default penalties, stronger with "avoid towns".

**The real risk is at "Max".** A curvy unpaved road classified as a normal road (e.g. an
`unclassified` *strada bianca* with `surface=dirt`) costs about 2.6; a straight paved road at
Max costs 7. So at Max the engine can prefer the curvy dirt road when the paved alternative is
straight. At Lots the two are about even (2.6 against 2.5), at More the paved road always wins.
Gravel (about 5) only beats a perfectly straight paved road at Max. Tracks never win.

What the engine **cannot see**:
- **unnamed roads**: there is no cost for a road without a name; only tracks and service roads
  are penalised by type;
- **surface not mapped**: an `unclassified` road without `surface` is taken as paved;
- **time-based limited traffic zones** (`motor_vehicle:conditional=no @ (...)`, the usual
  tagging of Italian ZTLs): conditional restrictions are evaluated only when the request has a
  departure time. RidePlan sends one only when the ride has a saved day (see "Ride day" below, #150), so for a ride without a date these ZTLs are not enforced. ZTLs tagged as
  `destination`/`private` get the 30-minute penalty; the town penalty of Lots/Max (×5/×14 in
  dense areas) also keeps the route out of historic centres in practice.

## Comparison with Kurviger

Not done in this round: there are no road data tiles and no Valhalla engine on the PC used for
this analysis, and downloading them was out of scope. Protocol for the field check (to be done
on the phone, where the engine and the data are):
1. Rides: Lombard Prealps (Lecco → Valsassina → Passo San Marco), Tuscan-Emilian Apennines
   (Pistoia → Abetone → Pievepelago), Dolomites (Bolzano → Passo Sella → Passo Gardena →
   Corvara), plus one Tuscan *strade bianche* area (Siena → Montalcino) to test the dirt risk.
2. For each ride: RidePlan at Normal / More / Lots / Max and Kurviger "curvy" / "extra curvy";
   export the GPX of each.
3. Note km, time, share of the route on roads that Kurviger also uses, and any stretch on
   unpaved, track, unnamed or residents-only roads (check on the OpenStreetMap map).
4. Fail if Max uses any unpaved stretch that Kurviger avoids.

## Recommendation

**Keep Valhalla, with the tuned options above.** Reasons:
- it is the only one of the three engines that runs offline on both Android and iPhone
  (valhalla-mobile ships both); GraphHopper and BRouter are Java, so no iPhone;
- the app already ships it, with turn instructions in five languages, speed limits, and the
  road data pipeline (`routing-data.yml`);
- since 3.9 it has a real curvature cost, which was the reason for this issue.

Follow-ups, in order of value:
1. **Check the result, not only the request.** Done in #9 (`CurvesFallback`, `route/Unpaved.kt`): with
   unpaved roads avoided at Max, a route with at least 300 m of unpaved road away from the stops is
   computed again at More and kept if it has at least 100 m less; the ride sheet says so. Original
   note: Valhalla marks every maneuver that touches an
   unpaved or rough stretch (`rough` in the maneuver; to verify on 3.9.2). If a Lots/Max route
   has one in the middle, compute it again one level lower and tell the rider. This turns
   "dirt is expensive" into "dirt is never shown silently". It belongs with #9 (surface).
2. **Cap "Max" or warn.** If the field check shows dirt at Max, lower Max to 0.85–0.9
   (straight factor about 4–5) or label it "may use white roads".
3. **Update valhalla-mobile** when a version applies `exclude_unpaved` to the motorcycle
   costing: RidePlan already sends it.
4. Consider a departure time for conditional ZTLs once the ride has a date (#12 multi-day).

Alternatives, if the field check fails:

| Engine | Curves | Bans on surface | Offline on phone | Against |
|---|---|---|---|---|
| Valhalla 3.9 (now) | edge curvature, penalises straight roads | cost only for motorcycle | Android + iPhone | twistiness is coarse, no hard unpaved ban |
| GraphHopper (custom model) | `curvature` encoded value, any formula | hard (`surface` → priority 0) | Android only (Java), large graph, more RAM | no iPhone; second data pipeline; Kurviger is built on it |
| BRouter | profile scripts, no native curvature | hard, per profile | Android only (Java), small segment files | no iPhone; no turn instructions of our quality; curvature must be emulated |

Moving engine would cost the iPhone version and the existing pipeline; it is justified only if
Valhalla fails the field check on curves, not for the dirt risk, which can be closed with the
result check above.

## #8: engine size and bans

| Criterion | Status | Where |
|---|---|---|
| Profiles 125 / over 150 / electric | done | `profile/Garage.kt` (`Engine`), bike page in "You" |
| 125: bans applied automatically | done: motorways are banned outright (`exclude_highways`), stops never snapped onto them, trunk roads (where Italian *superstrade* and many ring roads sit) heavily penalised; the "avoid motorways" switch is locked on | `forBike`, `ValhallaRoute.request`, `RouteSettingsUi` |
| `motor_scooter` costing "or equivalent" | equivalent: motorcycle costing plus hard ban | see below |
| "Fastest" besides "more curves" | done: riding mode Fast | `route/RidingModes.kt` |

Why not only `motor_scooter`: it forbids motorways and `motorroad=yes` roads at the data level (moped
access), which is the full Italian rule; but in 3.9.2 it ignores `use_curvature` (no curves for
125 riders), caps the speed at 120 km/h with a 45 km/h default, avoids primary roads by default,
and follows `moped=no` signs that do not apply to 125 cc motorcycles.

## #77: `motorroad=yes` under 150 cc

Both options of the issue, because each has a hole alone:

- **Route** (switch "Keep off motorroads" in the route settings, on by default, only shown for a
  bike under 150 cc): the request uses `motor_scooter` costing with `top_speed` 110 (default 45),
  `use_primary` 1 (default 0.5 avoids primary roads) and the same hard motorway exclusion. The price
  is no curve preference, said in the switch's own text. Off: the motorcycle costing as before.
- **Check** (`route/Motorroads.kt`, always for a bike under 150 cc): after the route, its trunk and
  primary edges (the only classes where `motorroad=yes` removes moped access in the data) are
  matched again with `motor_scooter` and `map_snap`; a way the moped match cannot use is a
  motorroad. The ride sheet lists these stretches with their road names (`Ride.motorroads`). Only
  when the match of the window around the edge worked is anything claimed. The same check runs
  for imported tracks (`BanKind.MOTORROAD`).

Not verified on a real engine yet: the unit tests use canned `trace_attributes` answers.

Known gaps:
- **Low-power electric bikes**: in Italy electric motorcycles under 11 kW have the same
  motorway ban. The garage has one "electric" class, which is treated like over 150 cc. A power
  class (or a "below 11 kW" switch) would close it.
- **Per-country rules** (#15): the 150 cc threshold is the Italian one; see #148 below for the other countries.
- **Per-section avoidance** (#148 out of scope): one forbidding country switches the ban on for the whole route.

## Memory and storage with several areas (#111)

What the code does today:
- **One directory per area, one engine.** Each area keeps its tiles in its own directory and the
  engine is built over the cells a ride needs (`RouteService`, cross-area routing #14). Valhalla
  reads tiles lazily from disk through a tile cache; it does not load every cell at start.
- **Tile cache bounded** (`RoutingMemory`): `mjolnir.max_cache_size` is set from the phone's RAM
  (about 1/24, 64 MB to 256 MB, the minimum on low-RAM phones) instead of the 1 GB default. A smaller cache
  costs speed, not routes.
- **Full phone** (`StorageFull`): `ENOSPC` / `EDQUOT` (also wrapped in other exceptions) while
  downloading or unpacking cells, a region, or while the engine writes its config, is reported as
  `RouteError.NO_SPACE` ("not enough free space", translated en/it/de/es/fr), never as a network
  error. Partial files (`staging`, `.tar.part`) are always deleted. Before a download the free
  space must cover the data plus 200 MB, checked again before each cell is unpacked.

Not known, needs a real 3 GB device test (the #111 "done when"):
- Peak resident memory of a long ride routed across Alps + Italy cells in one engine, with the
  cache at 128 MB. The cache bound caps tile memory only; the engine's own graph reader, the
  matching for `trace_attributes` and the map renderer add to it and have not been measured.
- Whether the number of open tile files or directories across areas slows the first route.
- Whether the 200 MB headroom is enough on phones whose free space is reported high but whose
  quota is lower (`EDQUOT` is handled after the fact, not predicted).

Not done here: the storage cleanup screen (total per area, delete area, offer to delete unused
cells). It needs a canvas first.

## Ride day and the curves fallback (#150, #141)

- A ride with a saved date sends Valhalla `date_time` (`type` 1, depart at, `YYYY-MM-DDT09:00`, local time of the first stop), so timed zones and conditional closures of that weekday apply. The ride keeps only a day, so a 09:00 start is assumed. Switch: "Route for the ride day" in the route settings (`RouteOptions.byRideDate`, link code `z` when off).
- `CurvesFallback` goes Max, then Lots, then More while the route just computed still has 300 m or more of unpaved road in the middle; a lower level is kept only if it cuts at least 100 m against the best route so far. The ride sheet names the level used.

## #148: motorway ban per country

A bike under 150 cc used to avoid motorways on every route. Now the ban (`noMotorways`, which
sends `use_highways` 0 and `exclude_highways`, and the #77 `motor_scooter` costing with the
motorroad check) is set only when a country the route crosses forbids the bike. The switch
"Motorways by country" in the route settings (`RouteOptions.motorwaysByCountry`, on by default,
shown for a bike under 150 cc) turns it off: the ban then applies everywhere, as before.

- **Countries**: `MotorwayCountries.of(stops)` takes `Countries.at` of every stop plus the countries
  crossed by the straight lines between the stops. After the route is computed the real road is
  checked too (`Countries.crossed`); if it wandered into a forbidding country the route is
  computed again with the ban. A stop outside every known country keeps the ban (safe side).
- **Rule**: `CountryRules.forbidsSmallBike`. The garage only has the class "up to 150 cc", so the
  bike is read as a 125 class bike (design speed at least `SMALL_BIKE_SPEED_KMH` = 90 km/h):
  a cc rule (`motorwayMinCc`) bans it; a speed rule (`motorwayMinSpeedKmh`) bans it only if the
  minimum is above 90.
- **Where it applies**: the whole route (per-section avoidance is not done); the ride sheet's
  country list says which country forbids the bike ("MotorwaysAvoidedForBike").

| Country | Field | Rule | Source |
|---|---|---|---|
| IT | `motorwayMinCc` 120 | motorcycles under 150 cc banned; from 120 cc allowed since L. 177/2024, adults only, so a bike of the class is still treated as banned | Codice della strada art. 175 c. 2 and 2-bis, https://www.normattiva.it/uri-res/N2Ls?urn:nir:stato:decreto.legislativo:1992-04-30;285~art175 |
| DE | `motorwayMinSpeedKmh` 60 | design speed (bauartbedingte Höchstgeschwindigkeit) above 60 km/h | StVO § 18 (1), https://www.gesetze-im-internet.de/stvo_2013/__18.html |
| AT | `motorwayMinSpeedKmh` 60 | design speed at least 60 km/h | StVO 1960 § 46 (1), https://www.ris.bka.gv.at (Straßenverkehrsordnung 1960, § 46) |
| CH | `motorwayMinSpeedKmh` 80 | motor vehicles able to reach at least 80 km/h | SSV (Signalisationsverordnung) Art. 35 Abs. 1, https://www.fedlex.admin.ch/eli/cc/1979/237_237_237/de |
| FR | none | only mopeds under 50 cc are barred (Code de la route R421-2) | https://www.legifrance.gouv.fr/codes/article_lc/LEGIARTI000006842313 |

The DE, AT and CH minimums were read from the table in `CountryRules` (checked by hand in #78);
the AT and CH article numbers above are from the statutes' own texts and were not re-opened on
the official site in #148, so re-check them before relying on them in new countries.

## #152: Touring mode (two-up, luggage)

Wish: a route without 15% ramps and single-lane hairpin roads. What the data allows:

**Checked in the engine (3.9.2) and the tiles RidePlan builds:**
- *Grade*: Valhalla edges can carry `weighted_grade`, but only when the tile build had elevation
  data (Skadi/SRTM tiles). RidePlan's builds have none (see "What drives the curves": no
  elevation). Even with grade data, the `motorcycle` costing has no `use_hills` and no grade
  penalty (they exist for bicycle, pedestrian and `motor_scooter` only). So steep roads **cannot be
  penalised**; no option is sent for it.
- *Width / lanes*: edges have a road class, `use` and `surface`, but no width. Single-lane and
  narrow roads are not visible; the class is the proxy (`tertiary`, `unclassified` and
  `residential` are the narrow ones, with no way to tell them from wide ones).
- *Hairpins*: only through `curvature` (an averaged score, see above): one hairpin on a long edge
  is not seen.

**What the Touring mode does** (`RidingMode.TOURING`, one tile like the other modes):

| Switch | Value | Why |
|---|---|---|
| `use_curvature` | 0.6 (More) | pleasant roads without the ×2.5 to ×7 pull towards the narrowest twisty ones that Lots and Max give |
| `use_tracks` | 0 (unpaved Avoid, default) | tracks cost ×4 plus 5 min to enter |
| `service_penalty` | 300 s | service roads (yards, car parks, narrow access lanes) |
| towns avoided | on | `use_living_streets` 0: narrow historic streets |
| `use_tolls` | 0 | tolls avoided |
| `use_highways` | 0.5 | a motorway when it saves real time, loaded bikes tire on long minor-road days |

If the rider allows unpaved roads the track setting follows that choice (their switch wins).
The mode sheet text says what it avoids and does not claim to avoid steep or narrow roads.

**Field check (not done yet, by the owner):** three known two-up rides, compare Touring with
Balanced: km, minutes, and whether the route takes tracks, service roads, or roads that are too
steep or narrow for the load. Notes go here.
