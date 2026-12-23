# road-notes.json: format (version 1)

`road-notes.json` is built by `data/road_notes.py` in the "Road notes" step of `routing-data.yml`
and downloaded with the road data. The `format` number stays **1**: every key added later is
optional, and an older file simply lacks it. The app must treat a missing key as "no data" (never as
"no zone", "no rule" or "free to enter"). The ZTL feature is described in [ztl.md](ztl.md), the
closures and cameras in [pass-closures-and-speed-cameras.md](pass-closures-and-speed-cameras.md).

## Top level

| Key | Type | Notes |
|---|---|---|
| `format` | int | always `1` |
| `osmDate` | string | date of the OSM data |
| `closures` | list | seasonal closures |
| `cameras` | list | fixed speed cameras (Italy) |
| `ztl` | list | ZTL roads and zone rings, see below. Missing in files built before #287 |
| `lez` | list | **new, optional**: low-emission zones, see below. Missing in files built before this change |
| `averageSpeed` | list | optional, average-speed sections |

## `ztl` items

Existing keys: `id` (string, `"w123"`, `"r45"`, `"r45#2"` for the second outer ring of a relation),
then either `highway` + `line` (`[[lon, lat], ...]`) for a road, or `ring` for a zone boundary;
`tags` (raw access tags, values untouched); `names` (optional, `name`, `ref`, `name:it`...).

**New optional keys**, written only when `data/ztl-rules.json` has a rule for the zone:

| Key | Type | Values |
|---|---|---|
| `motorcycleRule` | string | `"allowed"`, `"not_allowed"` or `"partial"` |
| `mopedRule` | string | same values |
| `ruleCity` | string | city of the rule, e.g. `"Roma"` |
| `ruleNote` | string | short English note, shown to the rider as it is |
| `ruleSource` | string | `https://` URL of the official municipal page |
| `ruleChecked` | string | ISO date `YYYY-MM-DD` of the last manual check |

Meaning of the values: `allowed` = the municipal source says motorcycles (mopeds) may enter
without a permit; `not_allowed` = barred unless the rider holds a permit or is in an authorised
category; `partial` = depends on vehicle class, time or part of the zone (the note says how).
All six keys appear together or not at all. The rule is a hint from a hand-checked table, not a
legal statement: the app keeps the "check the signs" wording. A zone without these keys has no
checked rule (OSM data only).

## `lez` (new, optional)

Low-emission zones, OSM `boundary=low_emission_zone`. Information only: nothing here changes
routing. One item per outer ring, the same shape as a `ztl` ring item:

```json
{"id": "r123#1", "ring": [[9.1, 45.4], ...],
 "tags": {"vehicle:conditional": "no @ (Mo-Fr 07:30-19:30)"},
 "names": {"name": "Area B", "name:it": "Area B"}}
```

- `id`, `ring`: as for `ztl` (`#n` suffix when a relation has several outer rings).
- `tags`: the raw access tags, values untouched: `access`, `vehicle`, `motor_vehicle`,
  `motorcycle`, `moped` and their `:conditional` forms, plus `opening_hours` and `description`.
  May be `{}`.
- `names`: optional, `name`, `ref`, `name:*`.

An area that is both a low-emission zone and tagged or named as a ZTL appears in both lists.
`lez` is always written by new builds (possibly `[]`); an old file has no `lez` key.

## `data/ztl-rules.json`

The source of the rule fields: a list, each rule checked by hand against an official municipal
page. A city that cannot be verified from an official source is left out (no guessing).

```json
{"city": "Roma",
 "match": {"namePattern": "tridente|\\bA1\\b", "bbox": [12.35, 41.78, 12.62, 42.0]},
 "motorcycle": "not_allowed", "moped": "not_allowed",
 "note": "...", "source": "https://...", "checked": "2026-12-23"}
```

- `match.relations`: list of OSM ids (`"r123"`); matches an item whose id, without `#n`, is listed.
- `match.namePattern`: case-insensitive regex searched in the values of the item's `names`. It
  needs a `bbox` (the same name exists in other cities).
- `match.bbox`: `[lonMin, latMin, lonMax, latMax]`; the first point of the item must be inside.
  With a `bbox` and no pattern, every ZTL item in the box matches.
- The first matching rule wins. `data/test_pipeline.py` (`ZtlRulesTest`) checks the schema:
  required fields, allowed values, ISO dates, `https://` sources.
