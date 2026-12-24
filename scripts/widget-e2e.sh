#!/usr/bin/env bash
# Launcher widget end-to-end test (#916); see scripts/widget_e2e.py for what it covers.
#   scripts/widget-e2e.sh -s emulator-5580 [-o outdir] [--only REGEX] [--sizes 4x2,2x2] [--slow]
PY=python; command -v python >/dev/null 2>&1 || PY=python3
exec "$PY" "$(dirname "$0")/widget_e2e.py" "$@"
