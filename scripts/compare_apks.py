#!/usr/bin/env python3
"""Compare two APKs entry by entry, ignoring signatures (#185).

Usage: compare_apks.py A.apk B.apk
Exit 0 if every entry (name, order, CRC, size, compression, timestamp) matches, 1 otherwise.
The APK Signing Block (v2/v3) lives outside the zip entries, so it is never compared; META-INF
signature files (v1) are skipped too.
"""
import sys
import zipfile


def entries(path):
    with zipfile.ZipFile(path) as z:
        return [
            (i.filename, i.CRC, i.file_size, i.compress_type, i.date_time)
            for i in z.infolist()
            if not i.filename.startswith("META-INF/") or not i.filename.endswith((".SF", ".RSA", ".DSA", ".EC", ".MF"))
        ]


def main():
    a, b = entries(sys.argv[1]), entries(sys.argv[2])
    ok = True
    names_a, names_b = [e[0] for e in a], [e[0] for e in b]
    if names_a != names_b:
        ok = False
        print("Entry names or order differ")
        for n in sorted(set(names_a) ^ set(names_b)):
            print("  only in one:", n)
    da, db = {e[0]: e for e in a}, {e[0]: e for e in b}
    for n in names_a:
        if n in db and da[n] != db[n]:
            ok = False
            print("DIFF", n, da[n][1:], db[n][1:])
    print("IDENTICAL (ignoring signature)" if ok else "DIFFERENT", f"- {len(a)} entries")
    return 0 if ok else 1


sys.exit(main())
