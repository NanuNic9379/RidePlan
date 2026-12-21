#!/usr/bin/env bash
# Writes the index of the areas (areas.json) and publishes it on the routing-index-data branch (#653).
# Run by routing-areas.yml (job "Index of the areas") and routing-data.yml after a build.
#
#   GH_TOKEN=... GITHUB_REPOSITORY=owner/repo bash data/update_index.sh [--dry-run]
#
# The index lists every area that has a complete published build: the newest Release
# routing-<id>-<run>-<attempt> with a cells.json, else the old fixed Release of the areas file when
# it has one (routing-data, routing-alps). An area without either (routing-tr, published empty
# before immutable releases) is not listed, so the app never picks an empty area.
#
# Why a branch and not a Release: with immutable releases a published Release can never get a new
# areas.json, and its tag can never be used again once deleted. The branch rules of this repository
# protect only the default branch, so an orphan branch holding only areas.json, force-pushed, is the
# simplest place that can change (same as prices.json on prices-data). The app reads
# https://raw.githubusercontent.com/<repo>/routing-index-data/areas.json: one plain GET, no API
# rate limit, no listing of Releases. The old routing-index Release is left as it is for older app
# versions (it predates immutable releases) and is no longer updated.
set -euo pipefail
dry_run=${1:-}
branch=routing-index-data
export GH_REPO="${GH_REPO:-${GITHUB_REPOSITORY:-}}"
[ -n "$GH_REPO" ] || unset GH_REPO

published=$(python3 data/routing_releases.py published data/routing-areas.json | tr -d '\r')
echo "published builds:"
echo "$published"
[ -n "$published" ] || { echo "no area has a published build: index not changed"; exit 1; }

rm -rf polys index
mkdir -p polys index
for row in $(python3 -c "import json; [print(a['id'] + ',' + a.get('poly', '')) for a in json.load(open('data/routing-areas.json'))['areas']]" | tr -d '\r'); do
  id=${row%%,*}; poly=${row#*,}
  echo "$published" | grep -q "^$id=" || continue
  case "$poly" in
    http*) FETCH_TRIES=4 FETCH_DELAY=15 bash data/fetch.sh "$poly" "polys/$id.poly" || echo "no outline for $id" ;;
    ?*) cp "$poly" "polys/$id.poly" || echo "no outline for $id" ;;
  esac
done
python3 data/routing_areas.py index data/routing-areas.json polys "$(echo "$published" | paste -sd, -)" index/areas.json

if [ "$dry_run" = --dry-run ]; then
  echo "dry run: index/areas.json not published"
  exit 0
fi
cd index
git init -q -b "$branch"
git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
git add areas.json
git commit -q -m "Index of the areas, $(date -u +%F)"
for attempt in 1 2 3 4; do
  if git push -q --force "https://x-access-token:${GH_TOKEN}@github.com/${GITHUB_REPOSITORY}.git" "$branch"; then
    echo "index published on $branch"
    exit 0
  fi
  sleep $((attempt * 20))
done
echo "could not push $branch"
exit 1
