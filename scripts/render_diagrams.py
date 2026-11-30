#!/usr/bin/env python3
"""Render the handbook diagrams (#289): docs/diagrams/*.mmd -> docs/assets/diagrams/*.svg.

Needs Node.js and a Chrome or Chromium. Set PUPPETEER_EXECUTABLE_PATH to the browser if
puppeteer has not downloaded one. Each SVG starts with a comment holding the SHA-256 of its
source, which scripts/check_docs.py compares to catch a diagram that was edited but not rendered.

    python3 scripts/render_diagrams.py            # render every diagram
    python3 scripts/render_diagrams.py context    # only docs/diagrams/context.mmd
"""
import hashlib
import json
import pathlib
import shutil
import subprocess
import sys
import tempfile

MERMAID_CLI = "@mermaid-js/mermaid-cli@11.4.2"
ROOT = pathlib.Path(__file__).resolve().parent.parent
SOURCES = ROOT / "docs" / "diagrams"
OUT = ROOT / "docs" / "assets" / "diagrams"


def source_hash(path: pathlib.Path) -> str:
    return hashlib.sha256(path.read_bytes().replace(b"\r\n", b"\n")).hexdigest()


def main(names: list[str]) -> int:
    npx = shutil.which("npx") or shutil.which("npx.cmd")
    if not npx:
        print("npx not found: install Node.js", file=sys.stderr)
        return 1
    sources = sorted(SOURCES.glob("*.mmd"))
    if names:
        sources = [s for s in sources if s.stem in names]
    OUT.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        puppeteer = pathlib.Path(tmp, "puppeteer.json")
        puppeteer.write_text(json.dumps({"args": ["--no-sandbox"]}))
        # Plain SVG text instead of foreignObject labels: renders the same everywhere.
        config = pathlib.Path(tmp, "mermaid.json")
        config.write_text(json.dumps({
            "theme": "neutral",
            "flowchart": {"htmlLabels": False},
            "sequence": {"useMaxWidth": True},
        }))
        for src in sources:
            target = OUT / (src.stem + ".svg")
            subprocess.run(
                [npx, "--yes", MERMAID_CLI, "-i", str(src), "-o", str(target),
                 "-p", str(puppeteer), "-c", str(config), "-b", "white", "--quiet"],
                check=True,
            )
            svg = target.read_text(encoding="utf-8")
            target.write_text(f"<!-- source-sha256: {source_hash(src)} -->\n{svg}", encoding="utf-8", newline="\n")
            print(f"rendered {target.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
