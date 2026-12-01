#!/usr/bin/env python3
"""Validate the handbook before publication (#289). Standard library only.

Checks, for every Markdown file under docs/:
  - relative links and images point to files that exist (anchors and external URLs are not fetched);
  - links to other pages stay inside docs/ (use a full GitHub URL for files outside it).
And for the diagrams:
  - every docs/diagrams/*.mmd has docs/assets/diagrams/<name>.svg whose first line holds the current
    source hash (render with scripts/render_diagrams.py);
  - every rendered SVG has a source, and is used by at least one page.
Also checks that the navigation in docs/_data/nav.yml and the language pairs in
docs/_data/translations.yml point at existing pages.

    python3 scripts/check_docs.py
"""
import hashlib
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
DOCS = ROOT / "docs"
LINK = re.compile(r"!?\[[^\]]*\]\(([^)\s]+)(?:\s+\"[^\"]*\")?\)")
FENCE = re.compile(r"^```.*?^```", re.S | re.M)
HASH = re.compile(r"^<!-- source-sha256: ([0-9a-f]{64}) -->")


def source_hash(path: pathlib.Path) -> str:
    return hashlib.sha256(path.read_bytes().replace(b"\r\n", b"\n")).hexdigest()


def check_links(errors: list[str], used_images: set[pathlib.Path]) -> None:
    for md in sorted(DOCS.rglob("*.md")):
        text = FENCE.sub("", md.read_text(encoding="utf-8"))
        for target in LINK.findall(text):
            if re.match(r"^(https?:|mailto:|#|rideplan:)", target) or "{{" in target:
                continue
            path = target.split("#", 1)[0].split("?", 1)[0]
            if not path:
                continue
            resolved = (DOCS / path.lstrip("/") if path.startswith("/") else md.parent / path).resolve()
            where = md.relative_to(ROOT)
            if not resolved.exists():
                errors.append(f"{where}: broken link {target}")
            elif DOCS.resolve() not in resolved.parents and resolved != DOCS.resolve():
                errors.append(f"{where}: link leaves docs/ (use a GitHub URL): {target}")
            else:
                used_images.add(resolved)


def check_diagrams(errors: list[str], used: set[pathlib.Path]) -> None:
    sources = {p.stem: p for p in (DOCS / "diagrams").glob("*.mmd")}
    rendered = {p.stem: p for p in (DOCS / "assets" / "diagrams").glob("*.svg")}
    for name, src in sorted(sources.items()):
        svg = rendered.get(name)
        if svg is None:
            errors.append(f"docs/diagrams/{name}.mmd has no rendered docs/assets/diagrams/{name}.svg")
            continue
        found = HASH.match(svg.read_text(encoding="utf-8").split("\n", 1)[0])
        if not found or found.group(1) != source_hash(src):
            errors.append(f"docs/assets/diagrams/{name}.svg is stale: run scripts/render_diagrams.py")
        if svg.resolve() not in used:
            errors.append(f"docs/assets/diagrams/{name}.svg is not used by any page")
    for name in sorted(set(rendered) - set(sources)):
        errors.append(f"docs/assets/diagrams/{name}.svg has no source docs/diagrams/{name}.mmd")


def page_for(url: str) -> pathlib.Path:
    """The source of a site URL: /a/b.html -> docs/a/b.md, /a/ -> docs/a/index.md (or index.html,
    the landing pages)."""
    path = url.lstrip("/")
    if not path or path.endswith("/"):
        md = DOCS / path / "index.md"
        return md if md.exists() else DOCS / path / "index.html"
    return (DOCS / path).with_suffix(".md")


def check_nav(errors: list[str]) -> None:
    for url in re.findall(r"url:\s*(\S+)", (DOCS / "_data" / "nav.yml").read_text(encoding="utf-8")):
        if not page_for(url).exists():
            errors.append(f"docs/_data/nav.yml: no page for {url}")


def check_translations(errors: list[str]) -> None:
    """Every pair in _data/translations.yml names an English and an Italian page that exist."""
    text = (DOCS / "_data" / "translations.yml").read_text(encoding="utf-8")
    pairs = re.findall(r"^- en:\s*(\S+)\s+it:\s*(\S+)", text, re.M)
    if len(pairs) != len(re.findall(r"^- ", text, re.M)):
        errors.append("docs/_data/translations.yml: every entry must be '- en: <url>' then 'it: <url>'")
    for en, it in pairs:
        for url in (en, it):
            if not page_for(url).exists():
                errors.append(f"docs/_data/translations.yml: no page for {url}")
        if not it.startswith("/it/"):
            errors.append(f"docs/_data/translations.yml: Italian page outside /it/: {it}")


def main() -> int:
    errors: list[str] = []
    used: set[pathlib.Path] = set()
    check_links(errors, used)
    check_diagrams(errors, used)
    check_nav(errors)
    check_translations(errors)
    for e in errors:
        print(f"ERROR: {e}", file=sys.stderr)
    print(f"docs check: {len(errors)} problem(s)")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
