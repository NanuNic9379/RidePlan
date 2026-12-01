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
- What is a ZTL for the pipeline: a road (`highway=*` for motor vehicles, as for closures) or an
  area whose `name`, `description`, `note`, `designation` or `zone:traffic` says "ZTL" or "zona
  a traffico limitato", or with a `ztl=*` tag. Also kept: `access`, `vehicle`, `motor_vehicle`,
  `motorcycle`, `moped` and their `:conditional` forms. A road that is a ZTL is not also written
  as a closure.
- Items: `{"id", "highway", "line": [[lon,lat],...]}` for a road, `{"id", "ring": [...]}` for an
  area boundary, each with `tags` and `names`.
- Files built before this change have no `ztl` key: then the app says nothing about ZTL (it does
  not say "no ZTL"). Rebuilding the data (`routing-data.yml`, about 3-4 hours) publishes it.

### Coverage limits

- Only what mappers tagged. Many ZTL are not in OSM, or only as a sign point, or are tagged
  without the words above, or only by their `access:conditional` (those are found only if they
  have a name or description with the words).
- The osmium filter matches `name=ZTL` / `description=ZTL` exactly (plus the `ztl` key and
  `designation=ztl`/`ZTL`), so names such as "ZTL Centro Storico" without another tag may be
  missed. Coverage should be measured on the first run and the filter widened if needed.
- Hours are as mapped, often out of date. School holidays, sunrise, week numbers, days of the
  month, "PH +1 day" and vehicle weights are not understood: the answer is "unknown / may be
  restricted".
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
- Navigation (`nav/ZtlAlerts.kt`): within 500 m of a zone whose mapped rules are active or not
  readable (the current phone time is used) a banner "Possible ZTL in 300 m: check the signs" and
  the voice once; "You may be inside a ZTL" while inside. Zones mapped as open to motorcycles or
  outside their hours do not interrupt the ride.

## Tests

`ZtlTest` (schedules, weekdays, midnight, months, unconditional, scheduled, vehicle-specific and
unknown rules, file parsing with and without `ztl`, matching along a ride, avoid polygons,
`ZtlWatch`, public holidays and Easter, `off` rules, tapping a zone on the map) and `data/test_pipeline.py` (`test_ztl_lines_and_areas`).

## What is left

- Bike profile: motorcycles are assumed; a 50 cc moped class (`moped=*`) is supported by the rule
  but the garage does not tell mopeds from a 125 yet.
- Local feasts (patron saints) and ZTL hours given as free text.
- Warn while navigating also for zones off the planned route (after a detour), not only for
  those the route goes through.
- Measure OSM coverage on the real Italy extract and widen the filter; add `roadNotes` to the
  manifest checksum list (see the closures document).
