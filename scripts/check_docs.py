#!/usr/bin/env python3
"""Validate the handbook before publication (#289). Standard library only.

Checks, for every Markdown file under docs/:
  - relative links and images point to files that exist (anchors and external URLs are not fetched);
  - links to other pages stay inside docs/ (use a full GitHub URL for files outside it).
And for the diagrams:
  - every docs/diagrams/*.mmd has docs/assets/diagrams/<name>.svg whose first line holds the current
    source hash (render with scripts/render_diagrams.py);
  - every rendered SVG has a source, and is used by at least one page.
Also checks that the navigation in docs/_data/nav.yml points at existing pages.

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


def check_nav(errors: list[str]) -> None:
    for url in re.findall(r"url:\s*(\S+)", (DOCS / "_data" / "nav.yml").read_text(encoding="utf-8")):
        page = DOCS / url.lstrip("/")
        if not (page.with_suffix(".md")).exists():
            errors.append(f"docs/_data/nav.yml: no page for {url}")


def main() -> int:
    errors: list[str] = []
    used: set[pathlib.Path] = set()
    check_links(errors, used)
    check_diagrams(errors, used)
    check_nav(errors)
    for e in errors:
        print(f"ERROR: {e}", file=sys.stderr)
    print(f"docs check: {len(errors)} problem(s)")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
