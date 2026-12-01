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
- **Hardest braking**: the largest deceleration of the GPS speed from 4 s before the curve to its slowest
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

`RecordingCodec.decode` reads a file back, including one cut in the middle of a record. The analysis does
not read the file yet; the ride report (#344) will.
