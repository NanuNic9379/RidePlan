#!/usr/bin/env bash
# Runs ./gradlew with the given arguments; if it fails only because a plugin or dependency
# could not be downloaded (transient network error on a CI runner), runs it again up to four times,
# 1, 2, 4 and 5 minutes apart. Retries pass --refresh-dependencies: without it Gradle reuses the
# cached "not found" and a retry fails in seconds while the repository is already back.
# Any other failure is reported at once. Dependency verification is never relaxed.
set -u
log=$(mktemp)
./gradlew "$@" 2>&1 | tee "$log"
status=${PIPESTATUS[0]}
transient='could not resolve plugin artifact|could not resolve all (files|dependencies)|could not (get|download) .*(maven|gradle|google)|plugin \[id: .*\] was not found'
cause='timed out|connection (reset|refused)|received status code 5|premature end|handshake|unknown host|could not (get|download)|could not resolve plugin artifact|was not found in any of the following sources'
attempt=0
for wait in 60 120 240 300; do
  attempt=$((attempt + 1))
  if [ "$status" -ne 0 ] && grep -qiE "$transient" "$log" && grep -qiE "$cause" "$log"; then
    echo "::warning::Transient Gradle download failure, retry $attempt of 4 in $wait s"
    sleep "$wait"
    ./gradlew --refresh-dependencies "$@" 2>&1 | tee "$log"
    status=${PIPESTATUS[0]}
  else
    break
  fi
done
rm -f "$log"
exit "$status"
