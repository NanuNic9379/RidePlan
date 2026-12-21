#!/usr/bin/env bash
# Download one file with retries, backoff and resume (#653). Used for every OpenStreetMap extract
# and outline (Geofabrik, openstreetmap.fr): run 50881082777 lost the Balkans build to a single
# "curl: (7) Failed to connect to download.geofabrik.de".
#
#   bash data/fetch.sh URL OUT [MD5]      MD5: required | optional | none (default none)
#
# * each attempt resumes what the last one left (curl -C -), and curl itself retries every error
#   a few times (--retry-all-errors);
# * between attempts the wait doubles: FETCH_DELAY (30 s), 60 s, 120 s... up to FETCH_TRIES (6) attempts;
# * MD5: the checksum the mirror publishes next to the extract (URL.md5). A file that does not match
#   (an extract replaced on the mirror while resuming, a broken transfer) is deleted and fetched
#   again from scratch. "optional": a missing .md5 is not an error, a wrong one still is.
set -u
url=$1
out=$2
md5=${3:-none}
tries=${FETCH_TRIES:-6}
delay=${FETCH_DELAY:-30}
# --speed-limit/--speed-time abort a transfer that stalls (under 1 KB/s for 2 minutes), so a hung
# connection becomes a retry instead of a job that waits until its timeout.
curl_args=(-sSfL --connect-timeout 30 --speed-limit 1024 --speed-time 120 --retry 3 --retry-all-errors --retry-delay 10)

check_md5() {
  [ "$md5" = none ] && return 0
  if ! curl "${curl_args[@]}" -o "$out.md5" "$url.md5"; then
    rm -f "$out.md5"
    if [ "$md5" = optional ]; then echo "no checksum for $url"; return 0; fi
    echo "cannot download $url.md5"
    return 1
  fi
  want=$(cut -d' ' -f1 "$out.md5" | tr -d '\r\n')
  got=$(md5sum "$out" | cut -d' ' -f1)
  rm -f "$out.md5"
  if [ "$want" != "$got" ]; then
    echo "checksum differs for $url (want $want, got $got)"
    return 2
  fi
  echo "checksum ok: $out"
}

wait_s=$delay
have=0  # 1: the file is complete, only its checksum is still missing
rm -f "$out"  # a file left by an earlier step is never trusted
for i in $(seq 1 "$tries"); do
  if [ "$have" = 1 ] || curl "${curl_args[@]}" -C - -o "$out" "$url"; then
    have=1
    check_md5
    case $? in
      0) exit 0 ;;
      2) rm -f "$out"; have=0 ;;  # wrong file: start again from zero
    esac
  else
    echo "attempt $i/$tries failed for $url"
  fi
  if [ "$i" -lt "$tries" ]; then
    echo "waiting ${wait_s} s"
    sleep "$wait_s"
    wait_s=$((wait_s * 2))
  fi
done
echo "giving up on $url after $tries attempts"
exit 1
