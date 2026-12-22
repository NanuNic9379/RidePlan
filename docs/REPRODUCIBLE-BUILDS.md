# Reproducible release builds

Issue #185. Goal: anyone can rebuild a RidePlan release from source and get the same APK, apart
from the signature. This is what lets F-Droid ship the developer-signed APK.

## The check

`.github/workflows/reproducible-build.yml` builds `assembleGithubRelease` and `assembleFdroidRelease`
twice, each build on its own clean GitHub-hosted runner (no Gradle cache, no build cache, no
configuration cache, same commit). It runs on manual dispatch, weekly, and on pull requests that
touch build files. It uses no secrets and no self-hosted runner.

Without the release key the build is signed with each runner's own debug key, so the signatures
differ by design. `scripts/compare_apks.py` therefore compares every zip entry (name, order, CRC,
size, compression, timestamp) and ignores the signature. When it fails, `diffoscope` prints the
details.

## Result (2026-12-22, PR #715)

All APKs (github and fdroid flavours, arm64-v8a, armeabi-v7a, x86_64) are **identical apart from
the signature**: 1232 entries for github, 278 for fdroid.

## Sources of non-determinism

| Source | Status |
|---|---|
| Timestamps in the APK | Not a problem: AGP writes fixed entry times. |
| Baseline profile | The app ships none of its own; the profiles from libraries are identical across builds. |
| Native strip | Same NDK pinned in CI (`28.2.13676358`); stripped libraries are identical. |
| Git-dependent `versionCode` | Fixed: `RIDEPLAN_VERSION_CODE` overrides the commit count, so a build from a shallow clone or a source archive can match. Without it the number is the commit count (+100 for official Releases). |
| File ordering | Not a problem on Linux with the same toolchain. |

## What remains

- Compare the real release: the check uses the debug key; the official Release APK carries our
  v2/v3 signature. Verifying that needs `apksigcopier compare` against the published APK.
- The toolchain must match (JDK 21 Temurin, Android SDK, NDK as in the workflow). A different
  JDK or NDK can change the output.
- Asking F-Droid for reproducible builds with our signature is a separate step, not done here.
