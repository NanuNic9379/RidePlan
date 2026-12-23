#!/usr/bin/env bash
# Runs ./gradlew with the given arguments; if it fails only because a plugin or dependency
# could not be downloaded (transient network error on a CI runner), runs it again (up to twice, 60 s apart).
# Any other failure is reported at once. Dependency verification is never relaxed.
set -u
log=$(mktemp)
./gradlew "$@" 2>&1 | tee "$log"
status=${PIPESTATUS[0]}
transient='could not resolve plugin artifact|could not resolve all (files|dependencies)|could not (get|download) .*(maven|gradle|google)|plugin \[id: .*\] was not found'
cause='timed out|connection (reset|refused)|received status code 5|premature end|handshake|unknown host|could not (get|download)|could not resolve plugin artifact|was not found in any of the following sources'
for attempt in 1 2; do
  if [ "$status" -ne 0 ] && grep -qiE "$transient" "$log" && grep -qiE "$cause" "$log"; then
    echo "::warning::Transient Gradle download failure, retry $attempt of 2 in 60 s"
    sleep 60
    ./gradlew "$@" 2>&1 | tee "$log"
    status=${PIPESTATUS[0]}
  else
    break
  fi
done
rm -f "$log"
exit "$status"
