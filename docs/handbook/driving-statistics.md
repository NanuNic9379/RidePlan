---
title: Driving statistics
---

# Driving statistics

This page follows the full path from opt-in and sensor capture to the outing page, curve detail,
history, trends and exported report. The figures describe the recorded outing and the quality of its
inputs; they are estimates and are not a score of rider safety. Mathematical definitions and exact
thresholds are in [Riding telemetry](riding-telemetry.md).

## Purpose and opt-ins

**Curves and lean** (`settings.leanStats`) is the opt-in that enables motion recording and the derived
lean/curve analysis. With it off, navigation still records the basic GPS track in memory for an outing,
but it does not collect motion samples or compute lean. **Keep raw data of the last ride** is a second,
independent opt-in (`keepRawRide`): after a ride is marked done it retains one raw `.rec` file for the
rider to share or inspect. It does not control whether summary statistics are computed.

The system has three separate outputs:

1. **Outing track and ride facts:** where and when the rider travelled, distance, duration, speed,
   climb and stops, subject to GPS filtering.
2. **Lean and curve estimates:** motion-derived lean series, curve boundaries and per-curve figures.
3. **Recording quality:** a description of GPS and sensor coverage/errors. It qualifies the evidence;
   it does not rate riding.

The resulting `OutingTrack` is saved in the local profile when the rider marks the ride as done.
Nothing is uploaded automatically. Optional profile backup may carry derived outing data, while the
raw recording is explicitly outside profile backup and Android device backup/transfer.

## Capture architecture

`NavigationSession` owns capture for a navigation session. `startGuidance()` starts location, begins a
temporary `RideRecording` when lean recording is enabled, and starts the platform motion source. On
Android, GPS fixes come from `LocationManager`; motion samples combine gyroscope rotation rate and
accelerometer specific force in the phone's axes, averaged in 50 ms windows (20 Hz). GPS and motion
use monotonic elapsed-realtime timestamps, allowing interpolation without wall-clock changes. iOS
contains a CoreMotion adapter but does not yet wire up navigation.

Each navigation fix goes to `TrackRecorder` (which applies its own validity filters) and, when enabled,
the raw recording. Each motion sample goes to the raw recording; if a recording file is
unavailable it is buffered in memory, capped at six hours. The same sensor stream can also feed crash
detection when that feature is enabled. These consumers share sensor acquisition but do not share
their analysis purpose.

`TrackRecorder` rejects inaccurate fixes (over 30 m), non-increasing timestamps and impossible jumps
(over 90 m/s). It caps at 43,200 fixes (12 hours), counts omissions, samples moving points at roughly
5 m intervals plus endpoints, omits stationary jitter from distance, then simplifies the track to at
most 2,500 points. The resulting track is a compact ride history, while full fixes remain available
for curve analysis during finalization.

## Durable recording and finalization

With lean recording enabled, `RideRecording` writes a temporary app-private file at
`filesDir/recording/ride.tmp`, excluded from backup. It stores every accepted fix and each 20 Hz motion
sample using a 32 KiB buffer. The RPRC v1 format is little-endian, with tagged fix and motion records;
the file is capped at 48 MiB. On app restart, abandoned temporary recordings are discarded. A write
failure/cap marks the motion coverage truncated rather than silently presenting it as complete.

At **Mark as done**, sensors stop and the recording is sealed. `RecordedRide.build` runs off the UI
thread: it reads motion samples back from the sealed file (memory is the fallback), performs lean
analysis, combines it with the GPS track and quality counters, and creates `OutingTrack`. Temporary
data is deleted after analysis by default. If the second raw-data opt-in is on, the file is retained as
`last-ride.rec`, replacing the prior one. Sharing/deleting this file is an explicit user action. If
navigation is exited without marking done, no outing statistics are committed and the temporary file
is discarded; an interrupted `.tmp` is cleaned at next startup.

When no sensor hardware exists, the outing reports `NO_SENSORS`; when hardware started but yielded no
samples, it reports `NO_DATA`. Analysis also requires at least 60 seconds of motion and 30 GPS fixes;
shorter/inadequate recordings return `TOO_SHORT`. A phone that moved during the ride is marked
`NOT_MOUNTED`. These statuses prevent missing data from becoming a misleading zero-degree result.

## Analysis pipeline

The shared, platform-independent `LeanAnalysis` consumes motion samples and GPS fixes:

1. **Build GPS speed/acceleration and turn-rate estimates.** Sparse GPS speeds are interpolated onto
   the sensor timeline; GPS also supplies forward acceleration signs.
2. **Check mounting.** Straight, steady, gravity-like acceleration samples estimate the bike's up axis.
   Scatter and differences across ride thirds detect a phone that was loose or repositioned. At least
   five seconds of candidate samples are needed.
3. **Find forward direction when possible.** Acceleration/braking on straight sections estimates the
   bike's forward axis, separating pitch from lean. If unclear, the algorithm falls back to tilt size
   and turning side.
4. **Estimate vertical and lean.** Gyroscope integration tracks true vertical. Accelerometer
   correction is applied only in calm, non-turning conditions so lateral acceleration in a curve does
   not erase the apparent lean. A still-bike gyroscope bias is tracked. Output is resampled at 10 Hz.
5. **Detect curves and calculate measures.** A curve must pass configured lean, speed, duration and
   peak-lean thresholds; boundaries extend to a lower lean threshold. The analysis adds speeds,
   physics-derived lean, lateral acceleration, GPS deceleration, trail-braking heuristic, reopening
   time, lean changes, and a 5 Hz chart series with event markers.
6. **Align lean to the compact track.** Each stored track point gets a lean value when sensor coverage
   exists for its timestamp; unavailable points are explicitly recorded as gaps.
7. **Calculate recording quality.** GPS accuracy, rejected fixes, jumps and signal gaps are combined
   with sensor coverage/rate and mounting diagnostics.

All core math lives in `shared/.../log/Lean.kt`, `RecordingQuality.kt` and `TrackRecorder.kt` so Android
and iOS can share definitions. GPS is typically about 1 Hz, so derived speed/braking and curve timing
are less precise than the 20 Hz motion input. Trees, tunnels, phone placement and road vibration can
reduce quality. Lean is an estimate, not a calibrated instrument reading.

## Where results appear

- **Outing page:** route, summary, GPS/sensor recording-quality levels, lean distribution and curve
  list. Missing/incomplete values are shown as missing with a reason.
- **Curve detail:** enlarged curve path, metric explanations and a chart aligned around curve entry,
  apex, exit and strongest GPS deceleration. Definitions include unit and whether a value is measured,
  estimated or calculated.
- **Ride history:** monthly counts, distance, recorded riding time and curve/lean-band counts, with
  bike/surface filters and partial-data labels.
- **Technique trend:** only comparable outings meeting minimum curve and quality rules are included.
  It reports trend estimates for smoothness, consistency on repeat curves, speed set before curves and
  braking before leaning. It avoids interpreting higher lean/speed as inherently better.
- **PDF:** local ride report includes ride summary/track and numbered curves. Each curve page places
  the enlarged GPS trace above its charts; its GPS coordinate detail list follows on subsequent page(s).
  Saved report comparison uses available PDFs for the same outing.
- **CSV:** curve figures and anonymized chart/track series can be exported through explicit share
  actions. Position-bearing exports are separately identified in the UI.

The exact formulas, thresholds, quality bands and trend statistics are maintained in
[Riding telemetry](riding-telemetry.md). The validation fixtures and their limitations are described
in the [lean validation bench](lean-validation.md).

## Code and tests

- Capture/finalization: `shared/.../nav/NavigationSession.kt`, `log/RideRecording.kt`,
  `log/TrackRecorder.kt`, plus Android `MainActivity` and platform location/motion adapters.
- Storage: `shared/.../profile/Profile.kt` / `OutingTrack`; ride-group and Nostr stores are separate.
- Analysis and quality: `shared/.../log/Lean.kt`, `RecordingQuality.kt`, `OutingTrack.kt`.
- History/trend: `shared/.../profile/RideHistory.kt`, `TechniqueTrend.kt`.
- Views and exports: `personal/OutingPage.kt`, `RideReport.kt`, `RideReportPdf.kt`, CSV exporters.
- Tests: `commonTest/.../log/` and `commonTest/.../profile/`; Android host tests cover recording-file
  lifecycle and PDF document pagination.
