"""Robust upload of files to a GitHub Release (#653). Standard library only; needs `gh` and GH_TOKEN.

  python release_upload.py upload TAG FILE...        upload what is not yet there, one file at a time
  python release_upload.py clean  TAG CELLS.json     delete the packs and fuel lists of earlier builds

Why: `gh release upload` sends several files at once, and hundreds of uploads in a row made GitHub
answer "HTTP 403: secondary rate limit" (Routing data runs of 2026-12-08 and 2026-12-09 failed in
Publish). So here:
  * files go one by one, with a short pause between two (--pace, default 1 s);
  * a rate limit (403/429, "secondary rate limit") is retried after the Retry-After the answer gives
    or, without one, an exponential wait (60 s, 120 s, ... up to 15 min), up to 8 attempts;
    other transient errors (network, 5xx) are retried with shorter waits;
  * resume: an asset already in the Release with state "uploaded", the same size and the same SHA-256
    (the "digest" GitHub reports) is skipped, so a run that failed halfway, or was started again,
    only sends what is missing. Without a digest the file is sent again: never trust the size alone;
  * `--clobber` still replaces a half-sent or changed asset of the same name.
"""
import hashlib
import json
import os
import re
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # also under `python -I`

import routing_data  # noqa: E402

ATTEMPTS = 8
PACE = 1.0  # seconds between two uploads
RATE_WAIT = 60  # first wait after a rate limit, doubled each time
RATE_WAIT_MAX = 900
ERROR_WAIT = 10  # first wait after another transient error, doubled each time
ERROR_WAIT_MAX = 120

RATE_LIMIT = re.compile(r"secondary rate limit|rate limit|abuse detection|HTTP 429", re.I)
RETRY_AFTER = re.compile(r"retry[- ]after\W+(\d+)", re.I)
# Errors that waiting does not fix (a rate limit is also an HTTP 403, but is checked first).
FATAL = re.compile(r"HTTP (401|403|404)|Bad credentials", re.I)
MAX_HINT = 3600  # never wait longer than an hour on a server's word


def gh(*args):
    return subprocess.run(["gh", *args], capture_output=True, text=True)


def retry_after(text):
    """Seconds the server asks to wait (a Retry-After header or text), or None."""
    m = RETRY_AFTER.search(text or "")
    return int(m.group(1)) if m else None


def is_rate_limit(text):
    return bool(RATE_LIMIT.search(text or ""))


def wait_seconds(attempt, text):
    """How long to wait after failed attempt number `attempt` (0 = the first), given the error text."""
    hinted = min(retry_after(text) or 0, MAX_HINT)
    if is_rate_limit(text):
        return max(hinted, min(RATE_WAIT * 2 ** attempt, RATE_WAIT_MAX))
    return max(hinted, min(ERROR_WAIT * 2 ** attempt, ERROR_WAIT_MAX))


def is_fatal(text):
    """A new attempt cannot fix it: bad credentials, no permission, not found, an invalid request."""
    if is_rate_limit(text):
        return False
    return bool(FATAL.search(text)) or ("HTTP 422" in text and "already_exists" not in text)


def note(*args, **kwargs):
    """Prints to stderr: the stdout of the callers may be captured as data (#986)."""
    print(*args, file=sys.stderr, **kwargs)


def call(args, run=gh, sleep=time.sleep, attempts=ATTEMPTS, log=note):
    """Run `gh args`; retry what can pass; returns the CompletedProcess or exits after the last attempt."""
    for attempt in range(attempts):
        r = run(*args)
        if r.returncode == 0:
            return r
        text = (r.stderr or "") + (r.stdout or "")
        if attempt == attempts - 1 or is_fatal(text):
            sys.exit(f"gh {' '.join(args[:3])} failed: {text.strip()[:500]}")
        pause = wait_seconds(attempt, text)
        log(f"  attempt {attempt + 1}/{attempts} failed ({' '.join(text.split())[:160]}); waiting {pause} s", flush=True)
        sleep(pause)


def file_sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def remote_assets(tag, run=gh, sleep=time.sleep):
    """{name: asset} of a Release (as `gh release view --json assets` lists them)."""
    r = call(["release", "view", tag, "--json", "assets"], run, sleep)
    return {a["name"]: a for a in json.loads(r.stdout)["assets"]}


def is_uploaded(path, asset, sha=file_sha256):
    """True when the Release already holds this file: finished, same size, same SHA-256."""
    if not asset or asset.get("state", "uploaded") != "uploaded" or asset.get("size") != os.path.getsize(path):
        return False
    digest = asset.get("digest") or ""
    return digest.startswith("sha256:") and digest[7:].lower() == sha(path)


def upload(tag, paths, run=gh, sleep=time.sleep, pace=PACE, log=print):
    """Upload `paths` to Release `tag`, skipping what is already there. Returns (sent, skipped)."""
    have = remote_assets(tag, run, sleep)
    todo = [p for p in paths if not is_uploaded(p, have.get(os.path.basename(p)))]
    log(f"{tag}: {len(paths) - len(todo)} already there, {len(todo)} to upload", flush=True)
    for i, path in enumerate(todo, 1):
        call(["release", "upload", tag, path, "--clobber"], run, sleep, log=log)
        if i % 25 == 0 or i == len(todo):
            log(f"  {tag}: {i}/{len(todo)}", flush=True)
        if i < len(todo):
            sleep(pace)
    return len(todo), len(paths) - len(todo)


def clean(tag, manifest_path, run=gh, sleep=time.sleep, pace=PACE / 2, log=print):
    """Delete the packs and fuel lists of earlier builds (a Release holds at most 1000 files)."""
    names = routing_data.stale_names(routing_data.load(manifest_path)["packs"], list(remote_assets(tag, run, sleep)))
    log(f"{tag}: {len(names)} old files to delete", flush=True)
    for name in names:
        call(["release", "delete-asset", tag, name, "-y"], run, sleep, log=log)
        sleep(pace)
    return names


def main(argv):
    pace = PACE
    args = []
    for a in argv:
        if a.startswith("--pace="):
            pace = float(a[7:])
        else:
            args.append(a)
    if len(args) >= 3 and args[0] == "upload":
        files = args[2:]
        missing = [f for f in files if not os.path.isfile(f)]
        if missing:
            sys.exit("not a file: " + ", ".join(missing[:5]))
        upload(args[1], files, pace=pace)
    elif len(args) == 3 and args[0] == "clean":
        clean(args[1], args[2], pace=pace / 2)
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
