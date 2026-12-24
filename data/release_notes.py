"""Release notes and pruning of old app Releases (#182). Standard library only.

  python release_notes.py notes PR_JSON FALLBACK_SUBJECT   print "title" and the rider line as JSON
  python release_notes.py prune TAGS_FILE KEEP             print the tags to delete, one per line
  python release_notes.py promote-notes RELEASES_JSON PREV_CODE CODE VERSION
                                                           notes of a Stable Release from the betas it brings (#183)
  python release_notes.py promote-manifest BETA_MANIFEST VERSION REPO
                                                           the Stable manifest of a promoted beta (#183)

PR_JSON is the answer of `gh api repos/OWNER/REPO/commits/SHA/pulls` (a list; the first PR is
used) or a single PR object. An empty or unreadable file falls back to FALLBACK_SUBJECT.

Pruning only ever selects tags that match ^v0\\.M\\.\\d+$ for any minor M (the app Releases). Anything else, such
as `routing-*` or a Stable Release "vX.Y.Z" (X at least 1), is never returned, whatever KEEP is.
"""
import json
import re
import sys

APP_TAG = re.compile(r"^v0\.([0-9]+)\.([0-9]+)$")
# Up to minor 2 a tag ends in the version code ("v0.2.1234"); from minor 3 it ends in a patch number that
# restarts at 0 with every minor, and the code is the "Build N" line of the Release notes (#872).
LEGACY_TAG_MAX_MINOR = 2
BUILD_LINE = re.compile(r"^Build ([0-9]+)\s*$", re.M)
RIDER_HEADING = re.compile(r"^\s{0,3}#{1,6}\s*for the rider\s*:?\s*$", re.I)
RIDER_INLINE = re.compile(r"^\s*(?:[-*]\s*)?(?:\*\*)?for the rider(?:\*\*)?\s*:\s*(?:\*\*)?\s*(.+?)\s*$", re.I)
HEADING = re.compile(r"^\s{0,3}#{1,6}\s")
PLACEHOLDER = re.compile(r"^\s*<!--.*-->\s*$")
MAX_NOTE = 160  # the update banner shows a short text


def rider_line(body):
    """The text under "## For the rider" (or after "For the rider:"), one line, or ''."""
    lines = (body or "").replace("\r\n", "\n").split("\n")
    for i, line in enumerate(lines):
        inline = RIDER_INLINE.match(line)
        if inline and not RIDER_HEADING.match(line):
            return _one_line(inline.group(1))
        if RIDER_HEADING.match(line):
            parts = []
            for nxt in lines[i + 1:]:
                if HEADING.match(nxt):
                    break
                if not nxt.strip():
                    if parts:
                        break
                    continue
                if PLACEHOLDER.match(nxt):
                    continue
                parts.append(nxt.strip())
            return _one_line(" ".join(parts))
    return ""


def _one_line(text):
    text = re.sub(r"<!--.*?-->", "", text)
    return re.sub(r"\s+", " ", text).strip()


def shorten(text, limit=MAX_NOTE):
    text = _one_line(text)
    if len(text) <= limit:
        return text
    cut = text[: limit - 1].rsplit(" ", 1)[0] or text[: limit - 1]
    return cut.rstrip(" ,;:.-") + "\u2026"


def build_notes(pr, fallback_subject):
    """(title, rider) from the merged PR, or the commit subject when there is no PR."""
    if isinstance(pr, list):
        pr = pr[0] if pr else None
    if not isinstance(pr, dict) or not _one_line(pr.get("title") or ""):
        return _one_line(fallback_subject), ""
    return _one_line(pr["title"]), rider_line(pr.get("body"))


def banner_note(title, rider):
    """Short text for the update banner: only the rider line. A PR title is developer wording
    ("CI: ...", "Fix ...") and never reaches the rider; without a rider line the banner has no text."""
    return shorten(rider) if rider else ""


def select_prune(tags, keep):
    """Tags of app Releases to delete: all but the newest [keep] that match ^v0.M.N$ (any minor)."""
    if keep < 1:
        raise ValueError("keep must be at least 1")
    # Newest first: by minor, then by the number at the end of the tag (patch, or code before minor 3).
    app = sorted(
        {((int(m.group(1)), int(m.group(2))), t) for t in tags if (m := APP_TAG.match(t.strip()))}, reverse=True
    )
    return [t for _, t in app[keep:]]


STABLE_VERSION = re.compile(r"^[1-9][0-9]*\.[0-9]+\.[0-9]+$")


def beta_code(tag, body=None):
    """Version code of a beta Release: the "Build N" line of its notes, else the number of a legacy tag
    "v0.M.N" (M up to 2), else None."""
    m = BUILD_LINE.search((body or "").replace("\r\n", "\n"))
    if m and int(m.group(1)) > 0:
        return int(m.group(1))
    m = APP_TAG.match((tag or "").strip())
    return int(m.group(2)) if m and int(m.group(1)) <= LEGACY_TAG_MAX_MINOR else None


def beta_headline(body, fallback=""):
    """One line about a beta from its Release body: the rider line when there is one, else the title."""
    parts = [p.strip() for p in (body or "").replace("\r\n", "\n").split("\n\n") if p.strip()]
    if len(parts) > 1 and not parts[1].startswith("**"):
        return _one_line(parts[1])
    return _one_line(parts[0]) if parts else _one_line(fallback)


def promote_notes(releases, prev_code, code, version):
    """Notes of Stable [version]: what the betas after the last Stable (prev_code, code] brought, newest first."""
    picked = []
    for r in releases:
        n = beta_code(r.get("tag"), r.get("body"))
        if n is not None and prev_code < n <= code:
            picked.append((n, r))
    lines = ["RidePlan %s" % version, ""]
    if picked:
        lines.append("**What changed since the last Stable version**")
        for _, r in sorted(picked, key=lambda x: -x[0]):
            lines.append("- " + beta_headline(r.get("body"), r.get("name") or r.get("tag") or ""))
        lines.append("")
    lines += [
        "This Release is a tested beta, promoted without a rebuild: the files are the ones of build %d, byte for byte." % code,
        "Verify the download: compare the SHA-256 of the file with `SHA256SUMS.txt` (`sha256sum -c SHA256SUMS.txt`).",
        "The signing certificate is listed in [SECURITY.md](https://github.com/NanuNic9379/RidePlan/blob/main/SECURITY.md#verifying-the-apk).",
    ]
    return "\n".join(lines) + "\n"


def promote_manifest(beta, version, repo):
    """The manifest of Stable [version]: the beta's files and checksums under the new tag, with its version code."""
    if not STABLE_VERSION.match(version):
        raise ValueError("version must be X.Y.Z with X at least 1")
    code = beta.get("version_code") or beta_code(beta.get("tag_name"))
    if not code:
        raise ValueError("the beta manifest has no version code")
    tag = "v" + version
    assets = []
    for a in beta["assets"]:
        name = a["name"]
        assets.append(dict(a, browser_download_url="https://github.com/%s/releases/download/%s/%s" % (repo, tag, name)))
    out = {"tag_name": tag, "version_code": int(code), "channel": "stable", "promoted_from": beta["tag_name"], "assets": assets}
    if beta.get("notes"):
        out["notes"] = beta["notes"]
    return out


def _load_pr(path):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return None


def main(argv):
    if len(argv) == 4 and argv[1] == "notes":
        title, rider = build_notes(_load_pr(argv[2]), argv[3])
        print(json.dumps({"title": title, "rider": rider, "banner": banner_note(title, rider)}))
        return 0
    if len(argv) == 4 and argv[1] == "prune":
        with open(argv[2], encoding="utf-8") as f:
            tags = [line.strip() for line in f if line.strip()]
        for tag in select_prune(tags, int(argv[3])):
            print(tag)
        return 0
    if len(argv) == 6 and argv[1] == "promote-notes":
        with open(argv[2], encoding="utf-8") as f:
            releases = json.load(f)
        sys.stdout.write(promote_notes(releases, int(argv[3]), int(argv[4]), argv[5]))
        return 0
    if len(argv) == 5 and argv[1] == "promote-manifest":
        with open(argv[2], encoding="utf-8") as f:
            beta = json.load(f)
        print(json.dumps(promote_manifest(beta, argv[3], argv[4])))
        return 0
    print(__doc__, file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
