# Stops, meeting points and ride sheet (#10)

## Done (first slice)

- **Stop plan** (`ride/StopPlan.kt`): any stop can have an optional plan with a
  purpose (meeting point, fuel, coffee, lunch, photo stop), a time (`08:30`), a pause
  (0–720 min) and a short note for the group. `Stop.plan` is optional with a default, so
  older data and other branches are not affected. Planning a dragged point (`VIA`) turns
  it into a real stop.
- **Timetable**: arrival and departure for every stop. The riding time comes from the
  computed route. Since #83 each leg uses the router's own time (Valhalla
  `legs[i].summary.time`), so a motorway leg and a mountain pass of the same length get
  different times. Valhalla makes one leg per "break" stop (start, finish and every `STOP`);
  a leg through dragged points or towns (`VIA`, `PASS`, "through" for the engine) is shared
  among them by distance. A ride across road-data areas (#14) or a very long one merges the
  legs at the hidden junctions. The per-stop seconds are saved with the ride
  (`SavedRide.legSeconds`). GPX tracks, rides saved before #83, or legs that do not match
  the stops fall back to splitting the total time by leg length along the track (as the
  crow flies without a track). Without a route it falls back to 50 km/h and the sheet says
  so. A planned time sets the
  clock, a late arrival is flagged, and pauses push every later arrival. A planned time
  past midnight lands on the next day.
- **Ride sheet** in the ride detail (`personal/RideSheetSection.kt`): rows you can tap to
  edit a stop's plan (chips for purpose and pause, a time field and a note), the totals
  (riding time / time with stops, arrival), toll and unpaved road (#85, "Toll roads 34 km ·
  Unpaved 3 km (3%)"), and **Share ride sheet**. The shared text has
  no coordinates and no link. Stops inside a private zone read "Private place".
- **The plan travels**:
  - in the link/QR as field 7 (field 8 is the version, see #11). Older apps and the web
    page `docs/r/` read only fields 0–6, so they still open the ride;
  - in the GPX: `wpt`/`rtept` get a `type`, a `cmt` and a `desc`, plus
    `<extensions><rideplan:stop time= pause=/>`. On import, other apps' `type` and `cmt`
    become the purpose and the note.
- **Toll and unpaved road (#85)**: the `trace_attributes` walk that already gives speed
  limits, surfaces and toll stretches (#31, #9, #404) also tells whether the road was walked
  at all. The toll km and the unpaved km (the same stretches as the unpaved note) are saved
  with the ride (`SavedRide.tollKm`, `SavedRide.unpavedKm`) and shown on the sheet and in the
  shared text, with the unpaved share of the whole ride ("<1%" for a little that would round
  to 0). When the walk fails, or for GPX tracks and rides saved before #85, the values are
  unknown and the line is left out: never "0 km". Settings > "Toll and unpaved km on the
  ride sheet" turns the line off.
- Tests: `commonTest/.../ride/StopPlanTest.kt`, `route/LegTimesTest.kt`,
  `profile/RideVersionTest.kt`.

## Left

- **Sheet numbers that need more data**: elevation gain, max altitude, difficulty. They
  need elevation (DEM or Valhalla `height`). Owner decision: which source, and if it works
  offline.
- **Plan editing on the map** (the stop toolbar), not only in the ride detail.
- **Printable layout / PDF** of the sheet, and optionally a link in the shared sheet once
  it can be cut for privacy zones.
- The web page `docs/r/` could show the plans (field 7).
- When the private-zone cut moves the first or last stop, that stop loses its plan. This
  is intended for privacy, but worth a note in the UI.
