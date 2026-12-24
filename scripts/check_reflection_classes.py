#!/usr/bin/env python3
"""Fail when the minified release APK lost a class, or its constructor, that is only reached by reflection (#921).

Glance builds an ActionCallback from its class name (`getDeclaredConstructor().newInstance()`), the system builds the
widget receiver, WorkManager builds each worker. Nothing in the code calls those constructors, so R8 may remove them in
the release build while debug works (#916: "Filled up" did nothing). The classes are found by scanning the Kotlin
sources, so a new callback or worker is covered with no list to maintain.

    python3 scripts/check_reflection_classes.py androidApp/build/outputs/apk/github/release/*.apk

Standard library only: reads classes*.dex of the APK directly (needs no Android SDK tools). Needs unobfuscated names,
which is how the release build is configured (-dontobfuscate).
"""
import re
import struct
import sys
import zipfile
from pathlib import Path

SOURCES = Path(__file__).resolve().parent.parent / "androidApp" / "src" / "main"
# supertype -> constructor descriptor that the reflective caller uses
KINDS = {
    "ActionCallback": "()V",
    "GlanceAppWidgetReceiver": "()V",
    "CoroutineWorker": "(Landroid/content/Context;Landroidx/work/WorkerParameters;)V",
    "Worker": "(Landroid/content/Context;Landroidx/work/WorkerParameters;)V",
    "ListenableWorker": "(Landroid/content/Context;Landroidx/work/WorkerParameters;)V",
}
DECL = re.compile(r"^\s*(?:[\w ]*\s)?class\s+(\w+)\b[^{=]*?:\s*(?:[^{]*?[\s,])?(" + "|".join(KINDS) + r")\b", re.M)


def discover(root=SOURCES):
    """[(class name with package, constructor descriptor)] for every reflection-built class under root."""
    found = []
    for path in sorted(root.rglob("*.kt")):
        text = path.read_text(encoding="utf-8")
        pkg = re.search(r"^package\s+([\w.]+)", text, re.M)
        if not pkg:
            continue
        for m in DECL.finditer(text):
            found.append((pkg.group(1) + "." + m.group(1), KINDS[m.group(2)]))
    return found


def uleb(data, pos):
    result = shift = 0
    while True:
        b = data[pos]
        pos += 1
        result |= (b & 0x7F) << shift
        if not b & 0x80:
            return result, pos
        shift += 7


def dex_constructors(data):
    """{class descriptor: set of constructor descriptors} of one dex file."""
    u32 = lambda off: struct.unpack_from("<I", data, off)[0]
    u16 = lambda off: struct.unpack_from("<H", data, off)[0]
    str_n, str_off = u32(56), u32(60)
    type_n, type_off = u32(64), u32(68)
    proto_n, proto_off = u32(72), u32(76)
    meth_n, meth_off = u32(88), u32(92)
    cls_n, cls_off = u32(96), u32(100)

    def string(i):
        pos = u32(str_off + 4 * i)
        _, pos = uleb(data, pos)
        return data[pos:data.index(b"\0", pos)].decode("utf-8", "replace")

    def type_name(i):
        return string(u32(type_off + 4 * i))

    def proto(i):
        base = proto_off + 12 * i
        sig = "("
        params = u32(base + 8)
        if params:
            for k in range(u32(params)):
                sig += type_name(u16(params + 4 + 2 * k))
        return sig + ")" + type_name(u32(base + 4))

    ctors = {}
    for i in range(cls_n):
        base = cls_off + 32 * i
        name = type_name(u32(base))
        ctors.setdefault(name, set())
        class_data = u32(base + 24)
        if not class_data:
            continue
        sf, pos = uleb(data, class_data)
        inf, pos = uleb(data, pos)
        dm, pos = uleb(data, pos)
        vm, pos = uleb(data, pos)
        for _ in range(sf + inf):
            _, pos = uleb(data, pos)
            _, pos = uleb(data, pos)
        idx = 0
        for _ in range(dm):  # constructors are direct methods
            diff, pos = uleb(data, pos)
            _, pos = uleb(data, pos)
            _, pos = uleb(data, pos)
            idx += diff
            mb = meth_off + 8 * idx
            if string(u32(mb + 4)) == "<init>":
                ctors[name].add(proto(u16(mb + 2)))
    return ctors


def check(apk, expected):
    classes = {}
    with zipfile.ZipFile(apk) as z:
        for n in z.namelist():
            if re.fullmatch(r"classes\d*\.dex", n):
                for k, v in dex_constructors(z.read(n)).items():
                    classes.setdefault(k, set()).update(v)
    problems = []
    for name, ctor in expected:
        desc = "L" + name.replace(".", "/") + ";"
        if desc not in classes:
            problems.append(f"{name}: class is missing from the release build")
        elif ctor not in classes[desc]:
            problems.append(f"{name}: constructor <init>{ctor} was removed (R8) - add a -keepclassmembers rule")
    return problems


def main(argv):
    if not argv:
        print(__doc__)
        return 2
    expected = discover()
    if not expected:
        print("No reflection-built classes found: the source scan is broken.")
        return 1
    for name, ctor in expected:
        print(f"  {name} <init>{ctor}")
    failed = False
    for apk in argv:
        problems = check(apk, expected)
        if problems:
            failed = True
            print(f"\nFAILED {apk}:\n" + "\n".join("  " + p for p in problems))
        else:
            print(f"OK {apk}: {len(expected)} reflection-built classes keep their constructors.")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
