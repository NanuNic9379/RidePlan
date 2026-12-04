# Riding telemetry

Definitions of the figures on the outing page (#296), for developers. The app explains the same
figures to riders in plain words ("How is this calculated" and the (i) next to each figure, strings
`lean_how_*` and `lean_info_*`); when a definition changes here, change those texts in every locale too.
The figures describe the recording and the road; they never judge the riding.

Code: `shared/.../log/Lean.kt` (`LeanAnalysis`, `CurveStat`), `log/RecordingQuality.kt`,
`log/RideRecording.kt`, `log/TrackRecorder.kt`. Tests: `commonTest/.../log/`.

## Inputs

| Input | Rate | Source |
|---|---|---|
| GPS fix: position, speed, bearing, accuracy, altitude | about 1 Hz | `LocationManager` (no Google services) |
| Motion sample: mean turn rate (rad/s) and specific force (m/s²), phone axes | 20 Hz (50 ms windows) | gyroscope and accelerometer |

Both are on the same monotonic clock (elapsed realtime). Fixes less accurate than 30 m, or implying more
than 90 m/s, are left out (`TrackRecorder.MAX_ACCURACY_M`, `MAX_SPEED_MPS`).

iPhone (not wired yet: the iPhone app has no navigation): `iosMain/.../nav/IosMotion.kt` reads
CoreMotion device motion at 20 Hz, one reading per sample rather than a 50 ms mean. `log/CoreMotionSample.kt`
converts it to the Android meaning: same axes and rotation rate; specific force
= −(gravity + userAcceleration) × 9.80665, since CoreMotion gives g with the opposite sign; time =
CoreMotion's uptime in ms, so the iPhone fixes must be stamped on that clock (`IosMotion.uptimeMs`).

## Lean and curves

- **Lean**: angle between the true vertical and the bike's axis, around the forward axis, in degrees,
  positive to the right. The gravity direction comes from the gyroscope integrated over time, corrected
  by the accelerometer only when there is no turning force; the mount is found from the phone's mean
  "up" while riding straight. An estimate: a few degrees off is normal.
- **Curve**: a stretch of at least 1.5 s (`MIN_CURVE_S`) above 5 m/s (`CURVE_SPEED`, 18 km/h) with
  |lean| over 8° (`CURVE_LEAN`), widened to where |lean| falls under 3° (`EDGE_LEAN`), and reaching at
  least 10° (`MIN_CURVE_MAX`). Left or right comes from the sign of the lean.
- **Average lean**: mean |lean| over the curve.
- **Lean the speed asks for** (`physicsLean`): atan(v·ω/g), with v the GPS speed, ω the turn rate around
  the true vertical and g = 9.81 m/s²; the same as atan(v²/(g·r)) with r = v/ω. It is the largest value
  inside the curve, which can be a different moment from the maximum lean. It ignores tyre width and the
  rider's body position, so it differs from the measured lean.
- **Entry → slowest → exit**: GPS speed at the start, minimum and end of the curve.
- **Strongest slowing down (from GPS)** (`brake`, `brakeAt`): the largest deceleration of the GPS speed from 4 s before the curve to its slowest
  point, in m/s², and when (seconds from the entry; negative = before). From the GPS speed, so engine
  braking and climbs count too.
- **Deceleration in lean (from GPS)** (`trailBraking`): yes when at least 5 samples at 10 Hz
  (`TRAIL_SAMPLES`, half a second) inside the curve have |lean| over 10° (`TRAIL_LEAN`) and GPS
  deceleration over 1 m/s² (`TRAIL_DECEL`). It is not read from the brake lever.
- **Back on the throttle** (`reopenS`): seconds from the slowest point to the first GPS acceleration over
  0.3 m/s², looking up to 3 s after the curve; null when none.
- **Lean changes** (`corrections`): inside the curve, how many times |lean| was decreasing and then
  increased again, counting only rates of change of |lean| of at least 3°/s (`CORRECTION_RATE`). See
  `LeanAnalysis.countCorrections`. A count, not a judgement.

Limits: GPS speed arrives about once a second and is interpolated; accuracy gets worse under trees, in
tunnels and between buildings. Very short lean changes are smoothed by the filter. Where there is no
sensor data the lean is absent, never 0° (`leanGaps`, `leanUntilS`).

## Curve sheet

Opened from a curve row of the outing page or from "Open curve" on a point of the map
(`Dest.Curve`, `CurveSheetPage`); the pure part is `CurveSheet` in `log/CurveSheet.kt`. Curves are
numbered in the order they were ridden, as on the map. Every figure shows its unit and its origin:

| Figure | Unit | Origin |
|---|---|---|
| Side, duration, most and average lean, lean changes | –, s, ° | Estimated (motion sensors) |
| Entry, slowest, exit speed | km/h or mph | Measured (GPS) |
| Lean the speed asks for, strongest slowing down, deceleration in lean, back on the throttle | °, m/s², s | Calculated |
| Most sideways acceleration (`lateral`) | m/s² and g | Calculated: v·ω at the moment of `physicsLean`, so g·tan of it |

A figure that cannot be computed shows "–" and why, never 0. `lateral`, `marks` and `gpsGapS` were added
to `CurveStat` as optional fields: on older outings they are null and the sheet says they were not saved.
The curves CSV has a `lateral_mps2` column at the end (empty on older curves).

**Chart.** Lean (°, right above zero), speed and deceleration on a shared time axis, seconds from the
entry, at 5 Hz (`CHART_HZ`) from up to 2 s before the entry (`CHART_MARGIN_S`) to 2 s after the exit.
The samples are aligned to the entry time, so `ChartMarks.entry` is exactly the sample of `entryKmh`;
`apex`, `exit` and `brake` are the samples nearest to the moments of `apexKmh`, `exitKmh` and `brake`
(within 100 ms). Curves saved before `marks` get them back only when the chart has its full margins
(then the slowest point is the lowest km/h inside the curve); otherwise the chart has no markers and
says so. The deceleration trace is the change of the chart's GPS speed over ±1 s (`DECEL_HALF`),
positive when slowing down; it is missing (the line stops) where that window runs past the chart.
Below the chart the key values at each marker are listed as text.

**Recording of this curve** (`CurveSheet.quality`): about the recording, never the riding.
**Limited** when the longest wait between GPS positions from 4 s before the curve to its end
(`gpsGapS`) is over 5 s (`RecordingQuality.GAP_S`); **Fair** when it is 2.5 s or more (`GAP_FAIR_S`) or
the curve lasted under 3 s (`SHORT_S`); the GPS and sensor levels of the whole outing count too.

**Left / right.** Each side shows how many curves are behind its average. With fewer than 5 curves on
a side (`MIN_SIDE_CURVES`) the page says there are not enough curves to compare.

### Threshold calibration

Checked on the simulated ride of `LeanAnalysisTest` (three curves at 30°, 40° and 20°, 1 Hz GPS, seeds
1-3) and on a synthetic slowing down in `theDecelerationTraceShowsARealSlowingDown`:

| Threshold | Value | Why |
|---|---|---|
| `MIN_BRAKE` | 0.5 m/s² | Whole km/h over 2 s move the trace by about 0.14 m/s² per km/h; on the steady curves of the simulation it stays below 0.5, while 20 → 12 m/s in 3 s peaks at 2.7 m/s². Under it the sheet says "no clear slowing down". |
| `DECEL_HALF` | ±1 s | Two GPS positions apart: smooths the steps of the 1 Hz speed without hiding a 3 s slowing down. |
| `GAP_FAIR_S` | 2.5 s | The simulation (and a normal phone) gives 1.0 s; 2.5 s means at least one position missing on each side. |
| `SHORT_S` | 3 s | Three GPS positions or fewer inside the curve. |
| `MIN_SIDE_CURVES` | 5 | A product choice: under it an average says more about chance than about the rider. |

Also checked there: the markers fall within one sample (0.2 s) of the times of entry, exit and
strongest slowing down, the speeds at the markers are within 1 km/h of `entryKmh`, `apexKmh` and
`exitKmh`, and atan(`lateral`/g) is within 4° of the simulated lean. These values come from simulation
only; they are to be revisited with real recordings (A6).

## Recording quality

`RecordingQuality`, saved as `OutingTrack.quality` beside the lean summary (under 200 bytes of JSON;
null on outings saved before it existed). It speaks about the recording, never the riding.

| Field | Meaning |
|---|---|
| `accM`, `acc90M` | Median and 90th percentile of the accuracy of the kept fixes, metres |
| `badFixes`, `jumps` | Fixes left out: accuracy over 30 m; impossible jumps |
| `gaps`, `gapS` | Intervals of more than 5 s between kept fixes, and their total seconds |
| `fixesCut` | The recorder hit `MAX_FIXES` (12 hours) |
| `sensorPct` | Share of the first-to-last-fix span covered by motion samples at most 1 s apart, % |
| `sensorHz` | Samples per second where covered |
| `mountDeg`, `mountMovedDeg` | Scatter of the phone's "up" and how far it moved during the ride, degrees (over 8° = not mounted) |
| `forward` | The forward direction was found; without it the side of the lean comes from the turn |

Levels shown on the outing page:

- GPS: **Limited** if `accM` > 15 m, gaps over 10 % of the outing, or `fixesCut`; **Fair** if `accM` > 8 m,
  `acc90M` > 15 m, gaps over 2 %, or more than 60 fixes left out; otherwise **Good**.
- Sensors: **Limited** if coverage < 80 % or the status is not mounted; **Fair** if coverage < 97 %,
  under 15 Hz, no forward direction, or mount scatter over 4°; otherwise **Good**.

## Personal history and technique trend

Code: `profile/RideHistory.kt` (E5), `profile/TechniqueTrend.kt`; UI in the Statistics page
(`personal/HistoryTrendUi.kt`). Tests: `commonTest/.../profile/RideHistoryTest.kt`, `TechniqueTrendTest.kt`.

**Month by month** (E5): per month, outings, km (recorded where there is a track, planned otherwise),
riding time (recorded outings only), curves and the greatest lean of each curve in the `LeanScale` bands
(outings with lean `OK` only). Filterable by bike and road surface. A figure no outing of the month can give
is shown as missing, never 0; a partial one says how many outings it comes from.

**Technique trend**: how the riding changes over outings, never "more lean" or "more speed".

- An outing counts when lean is `OK` with at least 5 curves and both quality levels are known and not
  **Limited** (no quality = not counted). Like with like: one bike and one road surface; without a filter
  the (bike, surface) group with the most counted outings is used, and the others are said to be left out.
  Nothing is shown before 5 counted outings; the page says how many more are needed.
- Metrics, one value per outing (median over its curves, at least 3 curves):
  - **Smoothness**: lean corrections per curve (`corrections`). Lower is better.
  - **Consistency**: on curves passed on at least 2 other counted outings (`OutingFacts.sameCurve`), the
    distance in degrees between the curve's max lean and the median of all its passages. Lower is better.
  - **Speed set before the curve**: `apexKmh / entryKmh`, curves entered at 20 km/h or more. Higher is better.
  - **Braking before leaning in**: share of curves without `trailBraking`. Higher is better.
- Statistics, over outing index (oldest = 0): Theil–Sen slope with Sen's 90 % confidence interval, and the
  Mann–Kendall test (tie-corrected variance, continuity correction). Verdict: **stable** when the whole
  interval of the change over the series is within the metric's tolerance (0.3 corrections, 1.5°, 0.03,
  0.10); **improving / worsening** when Mann–Kendall p < 0.1; otherwise **no clear trend**.
- The chart: one dot per outing (brand colour) and the dashed trend line (text colour), with the verdict
  in words. The page says it is an estimate from phone sensors and not a judgement of safety.

## Recording file

With Curves and lean on, `RideRecording` writes every fix and motion sample of the navigation to
`filesDir/recording/ride.tmp` (app-private, excluded from Android backup and device transfer, not in the
profile backup). It is deleted at Mark as done or when navigation is left, and at the next app start if
the app was killed. With the opt-in setting `keepRawRide` it is renamed to `last-ride.rec` at Mark as
done, replacing the previous one; the rider can share or delete it in Settings. Writes go through a
32 kB buffer, so a killed app loses at most the last 32 kB; the file stops growing at 48 MB.

Format (little-endian): header `RPRC` and a version byte (1), then records:

| Tag | Record | Bytes |
|---|---|---|
| 1 | fix: time ms (i64), lat, lon (f64), speed m/s, bearing °, accuracy m, altitude m (f32, NaN = unknown) | 41 |
| 2 | motion: time ms (i64), gyroscope x, y, z (rad/s), accelerometer x, y, z (m/s²) (f32), phone axes | 33 |

`RecordingCodec.decode` reads a file back, including one cut in the middle of a record. At finalization,
`RecordedRide.build` reads the sealed recording off the UI thread, analyzes it and combines the result
with the outing track. To check the analysis on real rides, see the [lean validation bench](lean-validation.md).
See [Driving statistics](driving-statistics.md) for the capture-to-report architecture and lifecycle.

## Automatic recording without navigation (#391)

The **You** tab offers **Automatic ride detection**. The rider explicitly confirms the first start;
RidePlan then requests location permission and, on Android 13+, notification permission. The feature
uses a foreground location service with an ongoing notification. It can also be started from a pinned
launcher shortcut. The shortcut opens RidePlan, which checks consent and permissions before starting
the service; Android may decline to pin shortcuts if the launcher does not support them.

While enabled, GPS is sampled about every five seconds. A provisional recording begins when reported
or GPS-derived speed reaches 5 m/s. It becomes a ride after at least 12 seconds and 100 m of movement;
short movement candidates are discarded. A confirmed ride ends after ten minutes without movement,
or immediately when the rider taps **Stop detection** in the notification or in the You tab. The
service is paused while turn-by-turn navigation is active, so the two recorders do not compete for
the same ride. If a ride was already underway, it is finalized before the navigation recorder takes
over. Detection resumes after navigation ends while the feature remains enabled.

The service uses the same `TrackRecorder`, lean/curve analysis and `OutingTrack` format as navigation.
It saves an automatically named GPX ride in the local profile and marks an outing, making it available
in history, statistics and reports like a navigation recording. **Curves and lean** controls whether
gyroscope and accelerometer data are captured for lean and curve statistics. **Keep raw data of the
last ride** controls retention of the temporary raw file; otherwise it is discarded after analysis.
An enabled crash alert also uses motion sensors and the existing emergency settings. No motion sensor
permission is required.

The service records only after the rider enables it. GPS and enabled sensor data stay in app-private
storage; no background-location permission or server upload is used. A visible notification explains
whether the service is waiting, recording or paused for navigation and always provides a stop action.
Continuous GPS and sensors can increase battery use. Android can still stop a service under severe
resource pressure; in that case, the next app start removes any incomplete temporary recording.
