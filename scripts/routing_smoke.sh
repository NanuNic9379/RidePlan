#!/usr/bin/env bash
# Routing smoke test on a running emulator (#189): installs the debug APK, starts the debug-only
# RoutingSmokeActivity (downloads Malta, routes Valletta to Mdina) and waits for its verdict in logcat.
set -eu
pkg=io.github.nanunic9379.rideplan
apk="$(find android-apks -type f -name '*x86_64*.apk' -print -quit)"
test -n "$apk"
adb install "$apk"
# The emulator can report boot completed before DNS works: wait for network (up to 90 s).
for _ in $(seq 1 30); do
  if adb shell ping -c1 -W2 github.com >/dev/null 2>&1; then break; fi
  sleep 3
done
adb logcat -c
adb shell am start -n "$pkg/.RoutingSmokeActivity"
for _ in $(seq 1 120); do
  line="$(adb logcat -d -s RoutingSmoke:I | grep 'RESULT' | tail -n 1 || true)"
  if [ -n "$line" ]; then
    echo "$line"
    case "$line" in *"RESULT OK"*) exit 0 ;; *) exit 1 ;; esac
  fi
  sleep 5
done
echo "No result from the routing smoke test in 10 minutes"
adb logcat -d | tail -n 80
exit 1
