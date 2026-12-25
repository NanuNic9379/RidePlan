# ZTL: restricted zones on the map and before entry (#287)

Italian "Zone a Traffico Limitato" (ZTL) can fine a rider who enters at the wrong time. RidePlan
shows the ones that OpenStreetMap knows about and warns before entering, in the same offline way
as the seasonal closures and speed cameras ([pass-closures-and-speed-cameras.md](pass-closures-and-speed-cameras.md)).

**The app never says a zone is free to enter.** OpenStreetMap is incomplete and hours, permits
and exemptions change: every text says "may be restricted, check the signs".

## Data

- Source: OpenStreetMap, (c) OpenStreetMap contributors, ODbL. The attribution is kept in the
  app's credits and on the map as for all OSM data.
- Built by `data/road_notes.py` in the "Road notes" step of `routing-data.yml`, from the same
  Italy extract, and published as the `"ztl"` list of `road-notes.json` (format stays 1; an
  older file simply has no `ztl` key). The app downloads it with the road data, never with the
  rider's position. The date of the data is the `osmDate` of the file (the road data's date).
- What is a ZTL for the pipeline:
  - an area or boundary relation tagged `boundary=limited_traffic_zone`, the tag documented on the
    OSM wiki (Tag:boundary=limited_traffic_zone) for the zone itself, with the vehicle rules on it
    (`vehicle=private` + `vehicle:conditional=yes @ (20:00-08:00)` and similar);
  - a road (`highway=*` for motor vehicles, as for closures) or an area whose `name`,
    `description`, `note`, `designation` or `zone:traffic` says "ZTL" or "zona a traffico
    limitato" (`zone:traffic=IT:ZTL` on Italian roads), or with a `ztl=*` tag. A building, shop,
    office or other place named after the zone ("Ufficio permessi ZTL") is not one.

  Also kept: `access`, `vehicle`, `motor_vehicle`, `motorcycle`, `moped` and their `:conditional`
  forms. A road that is a ZTL is not also written as a closure.
- Items: `{"id", "highway", "line": [[lon,lat],...]}` for a road, `{"id", "ring": [...]}` for an
  area boundary, each with `tags` and `names`. A zone made of several areas (a relation with more
  than one outer ring) gives one item per ring, `"r123#1"`, `"r123#2"`.
- Motorcycle rules checked by hand and low-emission zones (`lez`): see [data-format-road-notes.md](data-format-road-notes.md).
- Files built before this change have no `ztl` key: then the app says nothing about ZTL (it does
  not say "no ZTL"). Rebuilding the data (`routing-data.yml`, about 3-4 hours) publishes it.

### Coverage limits

What OpenStreetMap had in Italy at the start of December 2026 (taginfo for the Geofabrik Italy
extract, and an Overpass query of the relations):

| Tagging | Objects in Italy | Found before #287 part 2 | Found now |
| --- | --- | --- | --- |
| `boundary=limited_traffic_zone` | 277 (163 ways, 111 relations, 3 nodes) | 0 of the 109 relations checked (no name exactly "ZTL") | all areas and boundary relations |
| `zone:traffic=IT:ZTL` | 635 ways | only those named exactly "ZTL" | roads for motor vehicles |
| `name` containing "ZTL" | 267 distinct names ("ZTL Centro Storico", "ZTL Siena"...) | only `name=ZTL` (31) | all roads and areas (not buildings or offices) |
| `note` containing "ZTL" | `note=ZTL` alone on 450 ways | none | roads and areas |
| `boundary=low_emission_zone` | 17 | no | no: an emission zone (Area B in Milan) is a different rule, not a ZTL |

Of the 109 `boundary=limited_traffic_zone` relations, 93 are `type=boundary` (built into areas by
osmium like multipolygons), 14 are `type=enforcement` (cameras, no area: ignored), one is a
multipolygon and one a `type=site` (no area: ignored). About 40 carry `vehicle` and 30
`vehicle:conditional`, read by the app; the others are "may be restricted".

- Only what mappers tagged. Many ZTL are not in OSM, or only as a sign point or a camera.
- The osmium filter keeps `boundary=limited_traffic_zone`, `zone:traffic=IT:ZTL`, the `ztl` key,
  `designation=ztl`/`ZTL`, and `name`, `description` or `note` containing "ZTL", "Ztl", "ztl" or
  "traffico limitato" (`*` substring match); `road_notes.py` then keeps only the real zones.
- The numbers above are from taginfo; the real count of the published file is printed by the
  "Road notes" step of `routing-data.yml` and should be compared after the next data build.
- Hours are as mapped, often out of date. Sunrise, week numbers, days of the month, "PH +2 days"
  and vehicle weights are not understood: the answer is "unknown / may be restricted".
  Read since the checked-rules part: `PH +1 day` and `PH -1 day` (the day after or before a public
  holiday), hours with `off` (`Mo-Fr 08:00-20:00; Mo-Fr 12:00-14:00 off` cuts the lunch break out)
  and school holidays `SH`. School holidays differ by region and year and are not known, so a
  schedule whose answer depends on them says "maybe" on the dates where they can fall (summer
  6 June to 17 September, 22 December to 7 January, the days around Easter) and "no" on every
  other date; "maybe" is shown as "may be restricted, check the signs".
- Public holidays (`PH`) are the Italian national ones, counted on the phone (no download, no
  server): 1 and 6 January, Easter Sunday and Monday, 25 April, 1 May, 2 June, 15 August,
  1 November, 8, 25 and 26 December. A town's own feast (its patron saint) is not known: on that
  day a `PH off` rule still reads as restricted, a warning too many rather than one too few.

## App

- `route/Ztl.kt`: `ZtlSchedule` (months, weekdays, public holidays, hour spans, also across
  midnight, and `off`),
  `ZtlRule.check(tags, vehicle, time)` giving `ACTIVE`, `OUTSIDE_HOURS`, `ALLOWED` or `UNKNOWN`.
  The most specific vehicle key wins (`motorcycle`, then `motor_vehicle`, `vehicle`, `access`);
  `OUTSIDE_HOURS` means only "the mapped hours do not cover this time".
  Rules for ordinary days add up (two rules for the same weekday both count, the safer reading
  of a common mapping mistake); an `off` rule, or a `PH` rule on a holiday, replaces what the
  earlier rules said about that day, as in OpenStreetMap's `opening_hours`.
  `ItalianHolidays`: the national holidays and Easter (computed, no table to update).
- `route/ZtlMap.kt`: every zone of the file as map lines, and the zone under a tap (the smallest
  area containing it, or a restricted road within 16 points).
- `route/ZtlAlong.kt`: the zones a ride goes through (a boundary crossed for at least 30 m, or a
  restricted road followed like a closed road), with km and entry point; `ZtlWatch` for
  navigation.
- Ride sheet (`ride/RoadNotesUi.kt`): "Possible restricted zones (ZTL)" with the ride date and
  departure time (today and now unless changed), one entry per zone, the km, the text for that
  time, the original tags, and "Route avoiding this zone" (Valhalla `exclude_polygons`, the zone
  itself when its perimeter is under 8 km, otherwise a small square at the entry; not offered when
  the ride starts or ends inside). Existing routes are never changed without the rider asking.
- Map: every zone in the road-notes file is drawn as a thin amber line from zoom 11 (a town fills
  the screen), on the Explore map, on a ride and while navigating, so a detour or a wrong turn
  does not hide them. On a ride the part inside a zone is thicker. A tap inside a zone (or on a
  restricted road) opens what the mapped rules say now, the tags as written and "check the
  signs"; a long press still adds a stop there. The zones come from the file already on the
  phone: showing them asks nothing of any server.
- Navigation (`nav/ZtlAlerts.kt`): within the distance set in Settings, Maps and data, "ZTL warnings" (off,
  300 m, 500 m by default, 1 km), of a zone whose mapped rules are active or not readable (the
  current phone time is used) a banner "Possible ZTL in 300 m: check the signs" and the voice
  once; "You may be inside a ZTL" while inside. Zones mapped as open to motorcycles or outside
  their hours do not interrupt the ride.
- Off the route (`route/ZtlNearby.kt`): after a wrong turn, during a detour or while a new route
  is computed, the zones of the whole file are checked around the rider instead of along the
  line: inside a zone, or a zone straight ahead along the GPS course within the set distance
  (points every 20 m). A zone already named on the route is not said again. All on the phone,
  from the file already downloaded: the position is not sent anywhere.

## Checked city rules, low-emission zones and avoidance (#287, part 3)

Approved on the design canvas of #287 (five decisions).

- **Checked rule per city.** OpenStreetMap does not say whether motorcycles are exempt. The data
  build can add optional keys to each `ztl` item: `motorcycleRule` and `mopedRule`
  (`"allowed"`, `"not_allowed"` or `"partial"`), `ruleNote`, `ruleSource` (a link) and
  `ruleChecked` (a date). All are optional: an older file has none and the app falls back to the
  mapped tags. A zone whose rule is `allowed` for the rider's bike class is never warned about
  (no banner, no voice, not avoided); `not_allowed` and `partial` are shown as they are. The rule,
  its source and its date are shown in the tap sheet, in the ride sheet card and in the alert.
- **Low-emission zones (ZBE).** An optional top-level `lez` list of `road-notes.json`, with the same
  geometry as `ztl` (`ring` or `line`), `names` and the raw `tags`. A separate map layer with its
  own switch (grey outline and a faint fill, from zoom 11) and a tap sheet. Information only:
  no warning, no avoidance, because the motorcycle rules depend on the Euro class.
- **Avoidance.** "Restricted zones (ZTL)" in Route options (and the same default in Settings,
  Riding) is off by default. The first ZTL warning of a ride offers "Always avoid zones in new
  routes". The routing engine (Valhalla 3.9) does not enforce ZTL hours, so the app does it:
  route, find the zones on the route that are active or unreadable at the departure and not exempt
  (`ZtlAvoid.toAvoid`), route again with those areas excluded, at most three times
  (`ZtlAvoid.around`). If no way around exists the original route is kept and the card says so.
  The excluded areas are stored in the ride (`avoid`), like the ones of "Route avoiding this zone".
- **Ride Display alert.** A large distance, the zone, "Active now · Motorcycles: not exempt" and
  "Check the signs". Only zones that are active or unreadable; exempt zones stay silent. "Reroute
  around" and "Dismiss" appear only below 20 km/h (or stopped) while the zone is still ahead, and
  the reroute keeps the zone out of later reroutes of the same ride. "You may be inside a ZTL"
  is a state of its own.
- **Moped.** Garage, bike (up to 150 cc): "50 cc moped". The bike then reads `moped` tags and
  `mopedRule` instead of the motorcycle ones.
- **Honesty.** The sheet "How much can you trust this?" opens once at the first ZTL warning and
  from the data line of every ZTL surface and from Settings. "No warning does not mean no zone"
  must never be removed.
- **Switches.** Settings, Maps and data, Restricted zones: show zones on the map, warn in route planning,
  avoid zones in new routes, warn while riding (distance), show low-emission zones. The map layers
  sheet carries the zone and low-emission switches and the key to the outlines.
- **Map look.** A soft fill and an outline that says whether the zone applies at the time of
  looking: solid = active now, dashed = outside the mapped hours (or open to the bike's class,
  quieter, no fill), dotted = rules that cannot be read.

## Tests

`ZtlRulesTest` (checked rules, exemptions per vehicle class, optional keys, `lez`, avoidance with a
fake router) and `ZtlTest` (schedules, weekdays, midnight, months, unconditional, scheduled, vehicle-specific and
unknown rules, file parsing with and without `ztl`, matching along a ride, avoid polygons,
`ZtlWatch`, public holidays and Easter, `off` rules, tapping a zone on the map, `ZtlNearbyWatch`
off the route: ahead only, the set distance, once per zone, inside, open zones, restricted roads)
and `data/test_pipeline.py` (`test_ztl_lines_and_areas`, `test_ztl_boundary_relations_and_traffic_zone`).

## What is left

- The data build that fills `motorcycleRule`, `mopedRule`, `ruleNote`, `ruleSource`, `ruleChecked`
  and `lez` (`data/road_notes.py`): the app reads them, the hand-checked city table is a separate task.
- Avoidance while navigating uses only the areas stored in the ride; a new zone met on the way
  is offered with "Reroute around", not avoided on its own.
- Local feasts (patron saints) and ZTL hours given as free text.
- Avoiding ZTLs in the routing engine itself: Valhalla evaluates conditional restrictions only
  with a departure time and a slower algorithm (see [ROUTING.md](ROUTING.md)); today a zone is
  avoided only on request, from the ride sheet.
- Count the zones in the published file after the next data build (`routing-data.yml`, about
  3-4 hours) and compare with the table above; add `roadNotes` to the manifest checksum list
  (see the closures document).
