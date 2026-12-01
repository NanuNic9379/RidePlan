# Lean validation bench

How to check the lean analysis ([Riding telemetry](riding-telemetry.md)) against real rides (#296 A6).
A real recording is anonymized, added to the repository as a test fixture with its expected results,
and from then on every run of `:shared:testAndroidHostTest` analyses it again: a change to
`LeanAnalysis` that moves a curve, flips a side or changes a max lean beyond the tolerance fails the
build. A lean series from another app or a datalogger can sit next to it to measure the error.

Code: `shared/.../log/RecordingAnonymizer.kt`, `RecordingCodec.encode` in `log/RideRecording.kt`;
tests `commonTest/.../log/LeanBench.kt` (expected results, reference comparison) and
`androidHostTest/.../log/LeanFixtureBenchTest.kt` (the files). Fixtures:
`shared/src/androidHostTest/fixtures/lean/`.

## 1. Record a ride

1. In the app, Settings, **Curves and lean**: turn on Curves and lean, then **Keep raw data of the last
   ride**.
2. Mount the phone firmly on the bike and ride with navigation on. Mark the ride as done at the end:
   the recording becomes `last-ride.rec`, replacing the previous one. About 2.5 MB per hour.
3. Same page, **Share raw data of the last ride**: the share sheet sends the file.

The raw file holds every real GPS position of the ride. Send it privately (to the maintainer's email,
for example), never to a public issue, and commit only the anonymized copy.

## 2. Anonymize it and add it as a fixture

From the repository root, with the file saved somewhere outside it:

```
./gradlew :shared:testAndroidHostTest --tests '*LeanFixtureBenchTest.importARecording' \
  -PleanFixtures.import=/path/to/last-ride.rec -PleanFixtures.name=pass-ride-2026-07
```

This writes `shared/src/androidHostTest/fixtures/lean/pass-ride-2026-07.rec` (lower case letters,
digits and dashes; an existing name is refused). The anonymizer:

- turns the whole track as a rigid body on the sphere to a random point between 60° S and 60° N with a
  random heading: every distance and every angle is kept, the place is gone. GPS bearings turn with it;
- shifts all times so that the first record is at 0 (the recording clock is never wall-clock time, but
  this also drops how long the phone had been on);
- makes altitudes relative to the first one;
- keeps speeds, accuracy and the motion samples (they are in the phone's own axes).

The random origin and heading are not stored. Delete the raw file once the fixture is committed. A
long ride makes a large fixture (2.5 MB per hour): prefer a stretch of 10 to 30 minutes with curves.

## 3. Write the expected results

A new fixture has no expected results, and the bench fails until it has them:

```
./gradlew :shared:testAndroidHostTest --tests '*LeanFixtureBenchTest*' -PleanFixtures.regenerate=true
```

It writes `<name>.expected.json` next to each fixture from today's analysis: status, and for each curve
its start (`t`, seconds from the first GPS fix), side (`L` or `R`) and max lean (degrees, positive to the
right). Read it before committing: these are the numbers future changes are held to. The tolerances in
the file (`leanToleranceDeg`, default 2; `timeToleranceS`, default 3) can be edited and are kept when the
file is written again.

Without the flag nothing is ever written. When a change to the analysis is meant to change the results,
run the same command, review the diff of the `.expected.json` files and commit them with the change,
saying why in the pull request.

Without any fixture the bench passes and prints that there was nothing to check. The repository has one
synthetic fixture, `synthetic-three-curves`, made from the simulated ride of the unit tests
(`RideSimulation`); `-PleanFixtures.synthetic=true` writes it again.

## 4. Compare with another app or a datalogger

Put `<name>.reference.csv` next to the fixture:

```
# optional comments
time_s,lean_deg
0.0,0.4
0.1,0.6
```

- `time_s`: seconds from the **first GPS fix** of the recording (the zero of the curve starts), in
  increasing order. Any rate works; 10 Hz or more is best.
- `lean_deg`: lean in degrees, **positive to the right**.
- The header line, empty lines and `#` comments are optional. The separator can be a comma, a semicolon
  or a tab; the decimal mark is a point.

For each curve the bench takes the reference's largest lean between the curve's start and end (plus one
second) and prints a table: our max lean, the reference's, the error (|ours| − |reference|), and the
share of curves within ±5°. Curves the reference does not cover are listed but not counted. If the
reference lines up better with a shifted clock, the bench says by how much: fix the `time_s` column, or
the comparison is between different moments.

The report only prints, unless `referenceMinWithin` (0 to 1) is set in `<name>.expected.json`: then a
share of curves within ±5° below it fails the build. The synthetic fixture uses 1.0.

## What it does not do

The bench checks that the analysis is stable on the recordings it has and, with a reference, how far it
is from another measurement. It does not say which of the two is right: a datalogger or an app has its
own errors. Results from one phone and one mount do not hold for every phone.
