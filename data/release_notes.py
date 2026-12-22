"""Release notes and pruning of old app Releases (#182). Standard library only.

  python release_notes.py notes PR_JSON FALLBACK_SUBJECT   print "title" and the rider line as JSON
  python release_notes.py prune TAGS_FILE KEEP             print the tags to delete, one per line

PR_JSON is the answer of `gh api repos/OWNER/REPO/commits/SHA/pulls` (a list; the first PR is
used) or a single PR object. An empty or unreadable file falls back to FALLBACK_SUBJECT.

Pruning only ever selects tags that match ^v0\\.1\\.\\d+$ (the app Releases). Anything else, such
as `routing-*`, is never returned, whatever KEEP is.
"""
import json
import re
import sys

APP_TAG = re.compile(r"^v0\.1\.(\d+)$")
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
    """Short text for the update banner: the rider line if any, otherwise the title."""
    return shorten(rider or title)


def select_prune(tags, keep):
    """Tags of app Releases to delete: all but the newest [keep] that match ^v0.1.N$."""
    if keep < 1:
        raise ValueError("keep must be at least 1")
    app = sorted(
        {(int(m.group(1)), t) for t in tags if (m := APP_TAG.match(t.strip()))}, reverse=True
    )
    return [t for _, t in app[keep:]]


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
    print(__doc__, file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
