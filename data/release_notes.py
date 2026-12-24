"""Release notes and pruning of old app Releases (#182). Standard library only.

  python release_notes.py notes PR_JSON FALLBACK_SUBJECT   print "title" and the rider line as JSON
  python release_notes.py prune TAGS_FILE KEEP             print the tags to delete, one per line
  python release_notes.py promote-notes RELEASES_JSON PREV_CODE CODE VERSION
                                                           notes of a Stable Release from the betas it brings (#183)
  python release_notes.py promote-manifest BETA_MANIFEST VERSION REPO
                                                           the Stable manifest of a promoted beta (#183)
  python release_notes.py check-fix-pr EVENT_JSON          fails a PR labelled release:fix without a "For the rider" line (#891)
  python release_notes.py last-beta RELEASES_JSON          newest published (non-draft) app tag "v0.M.N", or nothing (#891)
  python release_notes.py gate NEW_KT OLD_KT RELEASES_JSON FIX_PRS_JSON NEW_COMMITS_FILE
                                                           does the daily beta train have anything to publish? (#891)
  python release_notes.py draft-tags RELEASES_JSON         leftover draft app tags, one per line (#891)
  python release_notes.py train-notes PRS_JSON NEW_COMMITS_FILE
                                                           notes of a daily beta from the PRs merged since the last one (#891)
  python release_notes.py stable-check RELEASES_JSON P1_BUGS_JSON NOW [BETA_TAG]
                                                           is a beta old enough, with no open P1 bug, to become Stable? (#891)

PR_JSON is the answer of `gh api repos/OWNER/REPO/commits/SHA/pulls` (a list; the first PR is
used) or a single PR object. An empty or unreadable file falls back to FALLBACK_SUBJECT.

Pruning only ever selects tags that match ^v0\\.M\\.\\d+$ for any minor M (the app Releases). Anything else, such
as `routing-*` or a Stable Release "vX.Y.Z" (X at least 1), is never returned, whatever KEEP is.
"""
import collections
import datetime
import json
import re
import sys

# A beta becomes a candidate for Stable after this many days out with no open P1 bug (#891).
# The one place the number lives; docs/RELEASES.md and promote.yml refer to this constant.
STABLE_AFTER_DAYS = 7

APP_TAG = re.compile(r"^v0\.[0-9]+\.([0-9]+)$")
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
    app = sorted(
        {(int(m.group(1)), t) for t in tags if (m := APP_TAG.match(t.strip()))}, reverse=True
    )
    return [t for _, t in app[keep:]]


STABLE_VERSION = re.compile(r"^[1-9][0-9]*\.[0-9]+\.[0-9]+$")


def beta_code(tag):
    """Version code of a beta tag "v0.M.N", or None."""
    m = APP_TAG.match((tag or "").strip())
    return int(m.group(1)) if m else None


def beta_headline(body, fallback=""):
    """One line about a beta from its Release body: the rider line when there is one, else the title."""
    parts = [p.strip() for p in (body or "").replace("\r\n", "\n").split("\n\n") if p.strip()]
    if len(parts) > 1 and not parts[1].startswith("**"):
        return _one_line(parts[1])
    return _one_line(parts[0]) if parts else _one_line(fallback)


def beta_rider_lines(body, fallback=""):
    """The rider notes of a beta from its Release body, in order.

    A daily beta lists one "- ..." item per PR; an older beta has one rider paragraph. Both come
    after the title paragraph and before the "**Which APK to download**" block. With none, the
    title (or [fallback]) stands in, so every beta is represented.
    """
    parts = [p.strip() for p in (body or "").replace("\r\n", "\n").split("\n\n") if p.strip()]
    out = []
    for part in parts[1:]:
        if part.startswith("**"):
            break
        lines = [ln.strip() for ln in part.split("\n") if ln.strip()]
        if all(ln.startswith("- ") for ln in lines):
            out += [_one_line(ln[2:]) for ln in lines]
        else:
            out.append(_one_line(part))
    out = [x for x in out if x]
    if out:
        return out
    title = _one_line(parts[0]) if parts else _one_line(fallback)
    if GENERATED_TITLE.match(title):
        return []  # the title of a daily beta says nothing a rider can use
    return [title] if title else []


def promote_notes(releases, prev_code, code, version):
    """Notes of Stable [version] (#891): the union of the rider notes of every beta after the last
    Stable, up to the promoted one (prev_code, code], newest beta first, each note once."""
    picked = []
    for r in releases:
        n = beta_code(r.get("tag"))
        if n is not None and prev_code < n <= code:
            picked.append((n, r))
    seen = set()
    notes = []
    for _, r in sorted(picked, key=lambda x: -x[0]):
        for line in beta_rider_lines(r.get("body"), r.get("name") or r.get("tag") or ""):
            key = re.sub(r"\W+", " ", line).strip().lower()
            if key and key not in seen:
                seen.add(key)
                notes.append(line)
    promoted = next((r.get("tag") for _, r in picked if _ == code), None)
    lines = ["RidePlan %s" % version, ""]
    if notes:
        lines.append("**What changed since the last Stable version**")
        lines += ["- " + n for n in notes]
        lines.append("")
    lines += [
        "This Release is a tested beta, promoted without a rebuild: the files are the ones of `%s`, byte for byte." % (promoted or "the beta with version code %d" % code),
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


BRIDGE_MARK = "(beta, bridge)"  # in the title of the one bridge Release; release.yml writes it
GENERATED_TITLE = re.compile(r"^\d+ changes? since the last beta$")
WHATS_NEW_CODE = re.compile(r"WhatsNewRelease\(\s*(\d+)\s*,")


def whats_new_added(old_text, new_text):
    """How many What's New entries [new_text] has that [old_text] (WhatsNewHighlights.kt) did not."""
    old = collections.Counter(WHATS_NEW_CODE.findall(old_text or ""))
    new = collections.Counter(WHATS_NEW_CODE.findall(new_text or ""))
    return sum((new - old).values())


def published_app_releases(releases):
    """The non-draft Releases whose tag is an app tag "v0.M.N"; drafts are leftovers, never published."""
    return [r for r in releases or [] if not r.get("isDraft") and beta_code(r.get("tagName")) is not None]


def last_beta_tag(releases):
    """The published app tag with the highest version code, or None."""
    pub = published_app_releases(releases)
    return max(pub, key=lambda r: beta_code(r["tagName"]))["tagName"] if pub else None


def beta_gate(old_kt, new_kt, releases, fix_prs, new_commits):
    """Should the daily train publish a beta? (#891)

    Yes when something rider-visible landed since the last published beta: [new_kt] (the current
    WhatsNewHighlights.kt) gained What's New entries against [old_kt] (the file at that beta's tag),
    or a merged PR labelled `release:fix` has its merge commit in [new_commits] (the commits after
    that tag). Drafts never count as published. The first beta (no published tag) always publishes.
    "bridge" is true until a pre-release beta or a bridge build (its title has BRIDGE_MARK) exists:
    the first daily beta is then also published as "latest", so installs from before the channels
    (which follow only "latest") update into a build that has them. Later betas are pre-releases.
    Returns {"publish": bool, "reason": str, "last_tag": str|None, "bridge": bool}.
    """
    last = last_beta_tag(releases)
    pub = published_app_releases(releases)
    # The bridge build is not a pre-release, so its title carries the durable marker (BRIDGE_MARK).
    bridge = not any(r.get("isPrerelease") or BRIDGE_MARK in (r.get("name") or "") for r in pub)
    out = {"last_tag": last, "bridge": bridge}
    if last is None:
        return dict(out, publish=True, reason="no beta published yet")
    if not new_commits:
        return dict(out, publish=False, reason="no commits since %s" % last)
    added = whats_new_added(old_kt, new_kt)
    if added > 0:
        return dict(out, publish=True, reason="%d new What's New entr%s since %s" % (added, "y" if added == 1 else "ies", last))
    commits = set(new_commits)
    fixes = sorted(
        pr["number"] for pr in (fix_prs or [])
        if ((pr.get("mergeCommit") or {}).get("oid") or "") in commits
    )
    if fixes:
        return dict(out, publish=True, reason="release:fix PR(s) merged: " + ", ".join("#%d" % n for n in fixes))
    return dict(out, publish=False, reason="nothing rider-visible since %s" % last)


def _parse_time(text):
    return datetime.datetime.fromisoformat(text.replace("Z", "+00:00"))


def stable_eligibility(beta_tag, releases, open_p1_bugs, now, days=STABLE_AFTER_DAYS):
    """(eligible, reason) for promoting [beta_tag] to Stable (#891).

    [releases] is `gh release list --json tagName,isPrerelease,publishedAt`; [open_p1_bugs] the open
    issues labelled both `P1` and `bug`. Any open P1 bug blocks, whichever beta it was found on.
    """
    beta = next((r for r in releases if r.get("tagName") == beta_tag and not r.get("isDraft")), None)
    if beta is None or not beta.get("isPrerelease") or not beta.get("publishedAt"):
        return False, "%s is not a published beta" % beta_tag
    age = _parse_time(now) - _parse_time(beta["publishedAt"])
    if age < datetime.timedelta(days=days):
        return False, "%s has been out %.1f days, %d needed" % (beta_tag, age.total_seconds() / 86400, days)
    if open_p1_bugs:
        return False, "open P1 bug(s): " + ", ".join("#%d" % b["number"] for b in open_p1_bugs)
    return True, "%s has been out %d+ days with no open P1 bug" % (beta_tag, days)


def newest_eligible(releases, open_p1_bugs, now, days=STABLE_AFTER_DAYS):
    """The newest beta tag that [stable_eligibility] accepts, or None."""
    betas = sorted(
        (r["tagName"] for r in releases
         if r.get("isPrerelease") and not r.get("isDraft") and r.get("publishedAt") and beta_code(r.get("tagName")) is not None),
        key=beta_code, reverse=True,
    )
    for tag in betas:
        if stable_eligibility(tag, releases, open_p1_bugs, now, days)[0]:
            return tag
    return None


def train_notes(prs, new_commits):
    """{"title", "rider", "banner"} of a daily beta from the PRs merged since the last one (#891).

    [prs] is `gh pr list --state merged --json number,title,body,mergeCommit`; only those whose merge
    commit is in [new_commits] count. The rider text joins their "For the rider" lines, oldest PR
    first. A PR without such a line adds no rider text, whatever its labels: a PR title never reaches
    riders (#841). A `release:fix` PR must carry the line (see check_fix_pr); if it does not, the beta
    still publishes, with the generic banner.
    """
    commits = set(new_commits)
    picked = sorted(
        (pr for pr in (prs or []) if ((pr.get("mergeCommit") or {}).get("oid") or "") in commits),
        key=lambda pr: pr.get("number", 0),
    )
    riders = []
    for pr in picked:
        line = rider_line(pr.get("body"))
        if line:
            riders.append(line)
    title = "%d change%s since the last beta" % (len(picked), "" if len(picked) == 1 else "s")
    rider = " ".join(r if r[-1] in ".!?" else r + "." for r in riders)
    return {"title": title, "rider": rider, "riders": riders, "banner": banner_note(title, rider)}


def check_fix_pr(event):
    """Problem text for a pull request event that must not merge, or "" (#891).

    A PR labelled `release:fix` triggers a beta and is described to riders only by its "For the
    rider" line, so the line is required.
    """
    pr = (event or {}).get("pull_request") or {}
    labels = [l.get("name") for l in pr.get("labels") or []]
    if "release:fix" in labels and not rider_line(pr.get("body")):
        return 'PR labelled release:fix needs a "## For the rider" section: one line saying what changes for the rider.'
    return ""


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
    if len(argv) == 4 and argv[1] == "train-notes":
        with open(argv[3], encoding="utf-8") as f:
            commits = [line.strip() for line in f if line.strip()]
        print(json.dumps(train_notes(_load_pr(argv[2]) or [], commits)))
        return 0
    if len(argv) == 3 and argv[1] == "check-fix-pr":
        problem = check_fix_pr(_load_pr(argv[2]))
        if problem:
            print("::error::" + problem)
            return 1
        return 0
    if len(argv) == 3 and argv[1] == "last-beta":
        with open(argv[2], encoding="utf-8") as f:
            print(last_beta_tag(json.load(f)) or "")
        return 0
    if len(argv) == 3 and argv[1] == "draft-tags":
        with open(argv[2], encoding="utf-8") as f:
            for r in json.load(f):
                if r.get("isDraft") and beta_code(r.get("tagName")) is not None:
                    print(r["tagName"])
        return 0
    if len(argv) == 7 and argv[1] == "gate":
        with open(argv[2], encoding="utf-8") as f:
            new_kt = f.read()
        try:
            with open(argv[3], encoding="utf-8") as f:
                old_kt = f.read()
        except OSError:
            old_kt = ""
        with open(argv[4], encoding="utf-8") as f:
            releases = json.load(f)
        fix_prs = _load_pr(argv[5]) or []
        with open(argv[6], encoding="utf-8") as f:
            commits = [line.strip() for line in f if line.strip()]
        print(json.dumps(beta_gate(old_kt, new_kt, releases, fix_prs, commits)))
        return 0
    if len(argv) in (5, 6) and argv[1] == "stable-check":
        with open(argv[2], encoding="utf-8") as f:
            releases = json.load(f)
        with open(argv[3], encoding="utf-8") as f:
            bugs = json.load(f)
        if len(argv) == 6:
            ok, reason = stable_eligibility(argv[5], releases, bugs, argv[4])
            print(reason)
            return 0 if ok else 1
        tag = newest_eligible(releases, bugs, argv[4])
        print(tag or "")
        return 0 if tag else 1
    print(__doc__, file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
