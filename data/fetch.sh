#!/usr/bin/env bash
# Download one file with retries, backoff, resume and mirrors (#653). Used for every OpenStreetMap
# extract and outline (Geofabrik, openstreetmap.fr): run 50881082777 lost the Balkans build to one
# "curl: (7) Failed to connect to download.geofabrik.de", run 50953320670 the Switzerland one after
# 16 minutes of the same error from the GitHub runner.
#
#   bash data/fetch.sh URL OUT [MD5]      MD5: required | optional | none (default none)
#
# * sources: URL first, then the verified mirrors of data/osm_mirrors.py (and FETCH_EXTRA_SOURCES,
#   space separated). A source that refuses the connection or times out (curl 6, 7, 28) is left at
#   once for the next one, and a round that tried them all waits before the next: FETCH_DELAY
#   (30 s), 60 s, 120 s... up to FETCH_TRIES (5) rounds. The log says which source gave the file;
# * a partial file is resumed (curl -C -) only from the source that wrote it;
# * a source written A+B (a mirror that has the extract only in pieces, #666) is fetched piece by piece, each
#   piece checked against its own .md5, and merged with osmium merge; the date of the first piece is
#   left in OUT.date (a merged file has none);
# * MD5: the checksum published next to the extract (SOURCE.md5), checked on the source used. A mirror
#   must publish one when MD5 is not none. A file that does not match is deleted and fetched again.
#   "optional": a missing .md5 on the first source is not an error, a wrong one still is.
set -u
url=$1
out=$2
md5=${3:-none}
tries=${FETCH_TRIES:-5}
delay=${FETCH_DELAY:-30}
here=$(dirname "$0")
# --speed-limit/--speed-time abort a transfer that stalls (under 1 KB/s for 2 minutes), so a hung
# connection becomes a retry instead of a job that waits until its timeout. The retries are the
# loop's: a dead host must not hold the job for minutes before the next source is tried.
curl_args=(-sSfL --connect-timeout 15 --speed-limit 1024 --speed-time 120 --retry 2 --retry-delay 5)

sources=$(python3 "$here/osm_mirrors.py" sources "$url" 2>/dev/null) || sources=$url
sources="$sources ${FETCH_EXTRA_SOURCES:-}"

# Sets $md5_status: 0 ok, 1 checksum unreachable, 2 wrong file. $1: source URL, $2: its index.
check_md5() {
  local src=$1 idx=$2 mode=$md5 rc=0
  [ "$mode" = none ] && return 0
  [ "$idx" -gt 1 ] && mode=required
  curl "${curl_args[@]}" -o "$out.md5" "$src.md5" || rc=$?
  if [ "$rc" != 0 ]; then
    rm -f "$out.md5"
    if [ "$mode" = optional ] && [ "$rc" != 6 ] && [ "$rc" != 7 ] && [ "$rc" != 28 ]; then
      echo "no checksum for $src"; return 0
    fi
    echo "cannot download $src.md5 (curl $rc)"
    return 1
  fi
  want=$(cut -d' ' -f1 "$out.md5" | tr -d '\r\n')
  got=$(md5sum "$out" | cut -d' ' -f1)
  rm -f "$out.md5"
  if [ "$want" != "$got" ]; then
    echo "checksum differs for $src (want $want, got $got)"
    return 2
  fi
  echo "checksum ok: $out"
}

# A source A+B+...: every piece downloaded (resumed from its own partial file) and checked, then merged into $out.
# Returns a curl exit code, 1 for a failed merge, 2 for a wrong checksum. Needs osmium (the workflow installs it).
fetch_pieces() {
  local pieces piece i=0 files=() rc=0 want got
  IFS=+ read -r -a pieces <<< "$1"
  for piece in "${pieces[@]}"; do
    i=$((i + 1))
    files+=("$out.piece$i")
    [ -e "$out.piece$i.ok" ] && continue  # checked in an earlier round
    curl "${curl_args[@]}" -C - -o "$out.piece$i" "$piece" || return $?
    if [ "$md5" != none ]; then
      curl "${curl_args[@]}" -o "$out.md5" "$piece.md5" || { rc=$?; rm -f "$out.md5"; echo "cannot download $piece.md5 (curl $rc)"; return "$rc"; }
      want=$(cut -d' ' -f1 "$out.md5" | tr -d '\r\n'); got=$(md5sum "$out.piece$i" | cut -d' ' -f1)
      rm -f "$out.md5"
      if [ "$want" != "$got" ]; then
        echo "checksum differs for $piece (want $want, got $got)"
        rm -f "$out.piece$i"
        return 2
      fi
    fi
    touch "$out.piece$i.ok"
  done
  osmium fileinfo -g header.option.osmosis_replication_timestamp "${files[0]}" > "$out.date" 2> /dev/null || rm -f "$out.date"
  osmium merge "${files[@]}" -o "$out" --overwrite || { rm -f "$out"; return 1; }
  rm -f "${files[@]}" "$out".piece*.ok
  echo "checksums ok: ${#files[@]} pieces merged into $out"
}

wait_s=$delay
part_src=  # the source that wrote the file now on disk
have=0     # 1: that file is complete, only its checksum is still missing
started=$SECONDS
rm -f "$out" "$out".piece* "$out.date"  # a file left by an earlier step is never trusted
for round in $(seq 1 "$tries"); do
  idx=0
  for src in $sources; do
    idx=$((idx + 1))
    [ "$src" = "$part_src" ] || { rm -f "$out"; part_src=; have=0; }
    rc=0
    if [ "$have" = 0 ]; then
      if [[ $src == *+* ]]; then fetch_pieces "$src" || rc=$?; else curl "${curl_args[@]}" -C - -o "$out" "$src" || rc=$?; fi
    fi
    if [ "$rc" = 0 ] && [[ $src == *+* ]]; then
      secs=$((SECONDS - started)); echo "downloaded $out from $src in ${secs} s"
      exit 0  # the pieces were checked one by one
    elif [ "$rc" = 2 ] && [[ $src == *+* ]]; then
      echo "round $round/$tries: $src has a wrong piece, next source"; part_src=
    elif [ "$rc" = 0 ]; then
      secs=$((SECONDS - started)); bytes=$(wc -c < "$out" | tr -d ' ')
      # Time and speed of every download (#657), to compare sources and runs.
      echo "downloaded $out from $src: $bytes bytes in ${secs} s ($((bytes / 1048576 / (secs > 0 ? secs : 1))) MB/s)"
      have=1
      part_src=$src
      check_md5 "$src" "$idx"
      case $? in
        0) exit 0 ;;
        2) rm -f "$out"; part_src=; have=0 ;;  # wrong file: start again from zero
      esac
    else
      part_src=$src
      case $rc in
        6|7|28) echo "round $round/$tries: $src unreachable (curl $rc), next source" ;;
        *) echo "round $round/$tries: $src failed (curl $rc), next source" ;;
      esac
    fi
  done
  if [ "$round" -lt "$tries" ]; then
    echo "waiting ${wait_s} s"
    sleep "$wait_s"
    wait_s=$((wait_s * 2))
  fi
done
echo "giving up on $url after $tries rounds"
exit 1
