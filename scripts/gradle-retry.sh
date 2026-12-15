#!/usr/bin/env bash
# Runs ./gradlew with the given arguments; if it fails only because a plugin or dependency
# could not be downloaded (transient network error on a CI runner), runs it once more.
# Any other failure is reported at once. Dependency verification is never relaxed.
set -u
log=$(mktemp)
./gradlew "$@" 2>&1 | tee "$log"
status=${PIPESTATUS[0]}
if [ "$status" -ne 0 ] && grep -qiE "could not resolve plugin artifact|could not resolve all (files|dependencies)|could not (get|download) .*(maven|gradle|google)" "$log" \
   && grep -qiE "timed out|connection (reset|refused)|received status code 5|premature end|handshake|unknown host|could not (get|download)|could not resolve plugin artifact" "$log"; then
  echo "::warning::Transient Gradle download failure, retrying once"
  sleep 20
  ./gradlew "$@"
  status=$?
fi
rm -f "$log"
exit "$status"
