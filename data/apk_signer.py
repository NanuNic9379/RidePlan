"""Checks that Release APKs are signed with the certificate published in SECURITY.md (#125).

    python3 -I data/apk_signer.py SECURITY.md out/*.apk

Used by release.yml before a beta is published and by promote.yml before a beta becomes Stable.
It fails when the signers of an APK are not exactly the ones SECURITY.md lists, when v2 or v3 is
missing (#390), and when SECURITY.md lists no readable fingerprint: without a pin nothing may be published.
After a key rotation SECURITY.md lists both certificates, one "SHA-256: ..." line each, and an APK
needs both: phones with the rotated version refuse the old key alone, older Android the new key alone.
"""
import os
import pathlib
import re
import subprocess
import sys

SCHEMES = ("v2", "v3")


def published(security: str) -> set[str]:
    """The fingerprints on the "SHA-256: ..." lines of SECURITY.md, as lowercase hex."""
    found = set()
    for line in security.splitlines():
        if not line.startswith("SHA-256:"):
            continue
        digest = line.removeprefix("SHA-256:").replace(":", "").replace(" ", "").lower()
        if not re.fullmatch(r"[0-9a-f]{64}", digest):
            raise ValueError(f"SECURITY.md has a fingerprint that is not a SHA-256: {line.strip()}")
        found.add(digest)
    if not found:
        raise ValueError("SECURITY.md lists no signer certificate SHA-256")
    return found


def signers(output: str) -> set[str]:
    """Every signer certificate in the output of `apksigner verify -v --print-certs`.

    The words before "certificate" change with the apksigner version and with a rotated key:
    "Signer #1", "V3.0 Signer:", "Signer (minSdkVersion=33, maxSdkVersion=...)".
    """
    return {digest.lower() for digest in re.findall(r"certificate SHA-256 digest: ([0-9A-Fa-f]{64})\b", output)}


def problems(output: str, expected: set[str]) -> list[str]:
    """What is wrong with one APK, empty when it may be published."""
    found = signers(output)
    wrong = [f"signed by {digest}, which SECURITY.md does not list" for digest in sorted(found - expected)]
    wrong += [f"not signed by {digest}, which SECURITY.md lists" for digest in sorted(expected - found)]
    for scheme in SCHEMES:
        if not re.search(rf"^Verified using {scheme} scheme.*: true\s*$", output, re.MULTILINE):
            wrong.append(f"not signed with {scheme}")
    return wrong


def find_apksigner() -> str:
    """The apksigner of the newest build tools, or the one named in APKSIGNER."""
    if os.environ.get("APKSIGNER"):
        return os.environ["APKSIGNER"]
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or "/usr/local/lib/android/sdk"
    tools = list(pathlib.Path(sdk).glob("build-tools/*/apksigner"))
    if not tools:
        raise ValueError(f"no apksigner under {sdk}/build-tools")
    return str(max(tools, key=lambda path: [int(n) for n in re.findall(r"\d+", path.parent.name)]))


def main(args: list[str]) -> int:
    if len(args) < 2:
        print("::error::usage: apk_signer.py SECURITY.md APK...")
        return 2
    try:
        expected = published(pathlib.Path(args[0]).read_text(encoding="utf-8"))
        apksigner = find_apksigner()
    except (OSError, ValueError) as error:
        print(f"::error::{error}")
        return 1
    print(f"Using {apksigner}")
    status = 0
    for apk in args[1:]:
        run = subprocess.run([apksigner, "verify", "-v", "--print-certs", apk], capture_output=True, text=True)
        if run.returncode != 0:
            print(run.stdout + run.stderr)
            wrong = ["apksigner does not accept the signature"]
        else:
            wrong = problems(run.stdout, expected)
        for problem in wrong:
            print(f"::error::{apk}: {problem}")
        if wrong:
            status = 1
        else:
            print(f"{apk}: signed by {', '.join(sorted(signers(run.stdout)))}")
    return status


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
