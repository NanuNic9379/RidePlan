#!/usr/bin/env python3
"""Keep checksums that a refresh of gradle/verification-metadata.xml could not compute (#367).

`--write-verification-metadata` only records the artifacts the current host downloads. Some are
platform-specific: the macOS Kotlin/Native bundle, the iosArm64 resource archives resolved by the
Xcode build, the Windows aapt2 jar. A refresh on another host, or one that started from a blank
file, would leave them out and break the builds that need them. This script copies back every
artifact listed in OLD and missing from NEW, so the refreshed file only ever gains entries.
Checksums present in both files are taken from NEW. Standard library only.

    python3 scripts/merge_verification_metadata.py OLD NEW   # rewrites NEW in place
"""
import pathlib
import re
import sys

COMPONENT = re.compile(
    r'^( *)<component group="([^"]*)" name="([^"]*)" version="([^"]*)">\n(.*?)^\1</component>\n',
    re.S | re.M,
)
ARTIFACT = re.compile(r'^( *)<artifact name="([^"]*)">\n.*?^\1</artifact>\n', re.S | re.M)
COMPONENTS = re.compile(r"^( *)<components>\n(.*)^\1</components>\n", re.S | re.M)


def parse(text: str) -> dict[tuple[str, str, str], dict[str, str]]:
    block = COMPONENTS.search(text)
    if block is None:
        return {}
    return {
        (m.group(2), m.group(3), m.group(4)): {a.group(2): a.group(0) for a in ARTIFACT.finditer(m.group(5))}
        for m in COMPONENT.finditer(block.group(2))
    }


def render(key: tuple[str, str, str], artifacts: dict[str, str], indent: str) -> str:
    group, name, version = key
    body = "".join(artifacts[a] for a in sorted(artifacts))
    return f'{indent}<component group="{group}" name="{name}" version="{version}">\n{body}{indent}</component>\n'


def main(old_path: str, new_path: str) -> int:
    old_text = pathlib.Path(old_path).read_text(encoding="utf-8")
    new_file = pathlib.Path(new_path)
    new_text = new_file.read_text(encoding="utf-8")
    block = COMPONENTS.search(new_text)
    if block is None:
        print(f"{new_path}: no <components> section", file=sys.stderr)
        return 1
    old, new = parse(old_text), parse(new_text)
    if not new:
        print(f"{new_path}: no components found", file=sys.stderr)
        return 1
    indent = block.group(1) + "   "
    # Untouched components keep their text and order; only changed or added ones are rewritten.
    blocks = {
        (m.group(2), m.group(3), m.group(4)): m.group(0) for m in COMPONENT.finditer(block.group(2))
    }
    order = list(blocks)
    kept = []
    for key, artifacts in sorted(old.items()):
        target = new.get(key, {})
        missing = {a: xml for a, xml in artifacts.items() if a not in target}
        if not missing:
            continue
        if key not in blocks:  # a whole component: insert it where Gradle's sort would put it
            order.insert(next((i for i, k in enumerate(order) if k > key), len(order)), key)
        blocks[key] = render(key, {**target, **missing}, indent)
        kept.extend(f"{':'.join(key)} {a}" for a in sorted(missing))
    if not kept:
        print("No entries to keep: the refreshed file already lists every artifact.")
        return 0
    merged = new_text[: block.start(2)] + "".join(blocks[k] for k in order) + new_text[block.end(2) :]
    new_file.write_text(merged, encoding="utf-8", newline="\n")
    print(f"Kept {len(kept)} artifact(s) the refresh did not list:")
    for line in kept:
        print(f"  {line}")
    return 0


if __name__ == "__main__":
    if len(sys.argv) != 3:
        print(__doc__, file=sys.stderr)
        sys.exit(2)
    sys.exit(main(sys.argv[1], sys.argv[2]))
