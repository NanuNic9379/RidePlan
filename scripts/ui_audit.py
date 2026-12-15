#!/usr/bin/env python3
"""UI audit of RidePlan on an Android emulator (epic #497, UI redesign).

Drives the installed debug app with adb only (uiautomator dump, input, screencap,
screenrecord), checks the acceptance criteria of the epic and writes screenshots,
MP4 clips and report.md into the output directory. Standard library only.

    python3 scripts/ui_audit.py --apk-dir android-apks --out ui-audit

The labels the script looks for are read from the app's own strings.xml (all five
languages), so a reworded string does not break it; the app language is set with --lang (default English; Italian also sets metric units).
A flow that fails is recorded in the report and the next one still runs.
"""
import argparse
import contextlib
import datetime
import glob
import json
import os
import re
import subprocess
import sys
import time
import traceback
import xml.etree.ElementTree as ET

PKG = "io.github.nanunic9379.rideplan"
RIDE_LINK = "rideplan://r/?d=MQoKCnN7cXZHb21tdkB7ckVveEUKHwo"
LANG = "en"  # app language of the capture: en or it (set from --lang)
LOCALES = {"en": "en-US", "it": "it-IT"}
REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(REPO, "shared", "src", "commonMain", "composeResources")
LANG_DIRS = ["values", "values-it", "values-de", "values-es", "values-fr"]
# Milan, for "my position" (the emulator has no GPS).
HOME_LON, HOME_LAT = 9.1900, 45.4642
BOUNDS = re.compile(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")


# ---------------------------------------------------------------- strings

_strings = {}


def load_strings():
    for d in LANG_DIRS:
        path = os.path.join(RES, d, "strings.xml")
        if not os.path.exists(path):
            continue
        for el in ET.parse(path).getroot().iter("string"):
            text = (el.text or "").replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n")
            _strings.setdefault(el.get("name"), []).append(text)


def T(*keys):
    """A regex matching the text of any of these strings in any app language (no placeholders)."""
    options = []
    for key in keys:
        for s in _strings.get(key, []):
            if s and "%" not in s:
                options.append(re.escape(s.strip()))
    if not options:
        raise KeyError(f"no plain string for {keys}")
    return re.compile("|".join(dict.fromkeys(options)), re.I)


def prefix(*keys):
    """A regex for the start of strings like 'Dry, %1$s' in every language."""
    options = []
    for key in keys:
        for s in _strings.get(key, []):
            head = s.split("%")[0].strip()
            if head:
                options.append(re.escape(head))
    return re.compile("|".join(dict.fromkeys(options)), re.I)


def en(key):
    return (_strings.get(key) or [key])[0]


# ---------------------------------------------------------------- nodes


class Node:
    def __init__(self, el, parent):
        a = el.attrib
        self.text = a.get("text", "")
        self.desc = a.get("content-desc", "")
        self.rid = a.get("resource-id", "")
        self.cls = a.get("class", "")
        self.clickable = a.get("clickable") == "true"
        self.checkable = a.get("checkable") == "true"
        self.checked = a.get("checked") == "true"
        self.enabled = a.get("enabled") != "false"
        self.scrollable = a.get("scrollable") == "true"
        m = BOUNDS.match(a.get("bounds", ""))
        self.l, self.t, self.r, self.b = (int(x) for x in m.groups()) if m else (0, 0, 0, 0)
        self.parent = parent
        self.children = []

    @property
    def w(self):
        return self.r - self.l

    @property
    def h(self):
        return self.b - self.t

    @property
    def center(self):
        return (self.l + self.r) // 2, (self.t + self.b) // 2

    @property
    def label(self):
        return self.text or self.desc

    def labels(self):
        """Own text and description plus those of every descendant, in tree order."""
        out = [x for x in (self.text, self.desc) if x]
        for c in self.children:
            out.extend(c.labels())
        return out

    def clickable_self_or_parent(self):
        n = self
        while n is not None:
            if n.clickable:
                return n
            n = n.parent
        return None

    def has_clickable_ancestor(self):
        p = self.parent
        while p is not None:
            if p.clickable:
                return True
            p = p.parent
        return False

    def __repr__(self):
        return f"<{self.cls.split('.')[-1]} '{self.label[:40]}' [{self.l},{self.t},{self.r},{self.b}]{' C' if self.clickable else ''}>"


def parse_dump(xml_text):
    root = ET.fromstring(xml_text)
    nodes = []

    def walk(el, parent):
        n = Node(el, parent)
        nodes.append(n)
        if parent is not None:
            parent.children.append(n)
        for c in el.findall("node"):
            walk(c, n)

    for top in root.findall("node"):
        walk(top, None)
    return nodes


def label_matches(node, rx, mode="full"):
    parts = [x for x in (node.text, node.desc) if x]
    # Compose merges the texts of a row into one comma-separated label.
    for p in list(parts):
        parts.extend(s.strip() for s in p.split(",") if s.strip())
    for p in parts:
        p = p.strip()
        if (rx.fullmatch(p) if mode == "full" else rx.search(p)):
            return True
    return False


def find_all(nodes, rx, mode="full", clickable=None, enabled=None):
    if isinstance(rx, str):
        rx = re.compile(re.escape(rx), re.I)
    out = []
    for n in nodes:
        if n.w <= 0 or n.h <= 0:
            continue
        if clickable is not None and n.clickable != clickable:
            continue
        if enabled is not None:
            chain, p = n.enabled, n.parent
            while p is not None:
                chain = chain and p.enabled
                p = p.parent
            if chain != enabled:
                continue
        if label_matches(n, rx, mode):
            out.append(n)
    return out


def find(nodes, rx, mode="full", **kw):
    hits = find_all(nodes, rx, mode, **kw)
    if not hits:
        return None
    # The clickable one first, then the top-most.
    hits.sort(key=lambda n: (not (n.clickable or n.clickable_self_or_parent()), n.t, n.l))
    return hits[0]


# ---------------------------------------------------------------- device


class Device:
    def __init__(self, out):
        self.out = out
        self.shots = os.path.join(out, "screenshots")
        self.clips = os.path.join(out, "clips")
        self.dumps = os.path.join(out, "dumps")
        for d in (self.shots, self.clips, self.dumps):
            os.makedirs(d, exist_ok=True)
        self.n = 0
        self.taps = 0
        self.w, self.h = 1080, 2400
        self.density = 2.625

    def adb(self, *args, timeout=90, check=False, binary=False):
        p = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
        if check and p.returncode != 0:
            raise RuntimeError(f"adb {' '.join(args)} failed: {p.stderr.decode(errors='replace')}")
        return p.stdout if binary else p.stdout.decode(errors="replace")

    def sh(self, cmd, **kw):
        return self.adb("shell", cmd, **kw)

    def init_display(self):
        m = re.search(r"Physical size: (\d+)x(\d+)", self.sh("wm size"))
        if m:
            self.w, self.h = int(m.group(1)), int(m.group(2))
        d = re.search(r"Physical density: (\d+)", self.sh("wm density"))
        if d:
            self.density = int(d.group(1)) / 160.0

    def dp(self, px):
        return px / self.density

    def px(self, dp):
        return int(dp * self.density)

    # --- input
    def tap(self, x, y, count=True):
        if count:
            self.taps += 1
        self.sh(f"input tap {int(x)} {int(y)}")

    def tap_node(self, node, count=True):
        target = node.clickable_self_or_parent() or node
        self.tap(*target.center, count=count)

    def swipe(self, x1, y1, x2, y2, ms=450):
        self.sh(f"input swipe {int(x1)} {int(y1)} {int(x2)} {int(y2)} {ms}")

    def key(self, code):
        self.sh(f"input keyevent {code}")

    def back(self):
        self.key(4)

    def type_text(self, text):
        self.sh("input text " + text.replace(" ", "%s"))

    # --- screen
    def dump(self, tag=None, tries=6):
        last = ""
        for i in range(tries):
            out = self.sh("uiautomator dump /sdcard/ui.xml", timeout=60)
            last = out
            if "dumped" in out.lower():
                xml_text = self.adb("exec-out", "cat", "/sdcard/ui.xml")
                if xml_text.strip().startswith("<?xml") or "<hierarchy" in xml_text:
                    nodes = parse_dump(xml_text)
                    anr = find(nodes, re.compile(r"Wait"), clickable=True) if find(nodes, re.compile(r".*isn't responding.*"), "search") else None
                    if anr and tries > 0:
                        self.tap_node(anr, count=False)
                        time.sleep(2)
                        continue
                    if tag:
                        self.n += 1
                        with open(os.path.join(self.dumps, f"{self.n:03d}_{tag}.xml"), "w", encoding="utf-8") as f:
                            f.write(xml_text)
                    return nodes
            time.sleep(1.0)
        raise RuntimeError(f"uiautomator dump failed: {last.strip()[:200]}")

    def shot(self, name):
        data = self.adb("exec-out", "screencap", "-p", binary=True, timeout=60)
        with open(os.path.join(self.shots, name + ".png"), "wb") as f:
            f.write(data)
        return name + ".png"

    def wait_for(self, rx, timeout=30, mode="full", interval=1.0, **kw):
        end = time.time() + timeout
        nodes = []
        while True:
            try:
                nodes = self.dump()
            except RuntimeError:
                nodes = []
            hit = find(nodes, rx, mode, **kw) if nodes else None
            if hit or time.time() > end:
                return hit, nodes
            time.sleep(interval)

    def tap_label(self, rx, timeout=15, mode="full", count=True, **kw):
        hit, nodes = self.wait_for(rx, timeout, mode, **kw)
        if not hit:
            raise LookupError(f"not found on screen: {getattr(rx, 'pattern', rx)[:80]}")
        self.tap_node(hit, count)
        return nodes

    def scroll_to(self, rx, mode="full", tries=8, top=250, bottom=None):
        bottom = bottom or self.h - 250
        for _ in range(tries):
            nodes = self.dump()
            hit = find(nodes, rx, mode)
            if hit and hit.t >= top and hit.b <= bottom:
                return hit, nodes
            self.swipe(self.w // 2, int(self.h * 0.72), self.w // 2, int(self.h * 0.32))
            time.sleep(0.8)
        nodes = self.dump()
        return find(nodes, rx, mode), nodes

    # --- app
    def launch(self):
        self.sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1")

    def restart(self):
        self.sh(f"am force-stop {PKG}")
        time.sleep(1)
        self.launch()

    def grant(self):
        self.sh(f"cmd locale set-app-locales {PKG} --locales {LOCALES[LANG]}")
        for p in ("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "POST_NOTIFICATIONS", "RECORD_AUDIO"):
            self.sh(f"pm grant {PKG} android.permission.{p}")

    def seed(self, profile):
        """Fresh app data holding exactly this profile.json, the way ci.yml seeds it."""
        self.sh(f"am force-stop {PKG}")
        self.sh(f"pm clear {PKG}")
        self.grant()
        local = os.path.join(self.out, "profile.json")
        with open(local, "w", encoding="utf-8") as f:
            json.dump(profile, f)
        self.adb("push", local, "/data/local/tmp/rideplan-profile.json", check=True)
        self.sh(f"run-as {PKG} mkdir -p files")
        self.sh(f"run-as {PKG} cp /data/local/tmp/rideplan-profile.json files/profile.json")
        os.remove(local)

    def clear_overlays(self, rounds=4):
        """Closes the What's new summary, the tour offer, permission and ANR dialogs, if any."""
        closers = [
            T("whats_new_done"),
            T("tour_offer_later"),
            re.compile(r"While using the app|Allow|Wait|OK|Got it", re.I),
        ]
        for _ in range(rounds):
            try:
                nodes = self.dump()
            except RuntimeError:
                return
            for rx in closers:
                hit = find(nodes, rx, clickable=True) or find(nodes, rx)
                if hit and (hit.clickable or hit.clickable_self_or_parent()):
                    self.tap_node(hit, count=False)
                    time.sleep(1.2)
                    break
            else:
                return

    def pause(self, s=1.2):
        time.sleep(s)

    def to_top(self, tries=6):
        """Back until the bottom bar (Rides, Map, You) shows."""
        for _ in range(tries):
            try:
                nodes = self.dump()
            except RuntimeError:
                nodes = []
            if find(nodes, T("nav_you")) and find(nodes, T("nav_rides")) and find(nodes, T("nav_map")):
                return nodes
            self.back()
            time.sleep(1.2)
        return []

    def open_map(self):
        """The app opens on the Rides tab; the map (Explore) is one tab away."""
        self.to_top()
        self.tap_label(T("nav_map"), 15, count=False)
        self.pause(2.0)


@contextlib.contextmanager
def record(dev, name, limit=170):
    """Records the screen into clips/<name>.mp4 while the block runs."""
    remote = f"/sdcard/{name}.mp4"
    dev.sh(f"rm -f {remote}")
    p = subprocess.Popen(
        ["adb", "shell", "screenrecord", "--time-limit", str(limit), "--size", "720x1600", "--bit-rate", "5000000", remote],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    time.sleep(2.0)
    try:
        yield
    finally:
        time.sleep(1.0)
        dev.sh("pkill -2 screenrecord")
        try:
            p.wait(timeout=30)
        except subprocess.TimeoutExpired:
            p.kill()
        time.sleep(2.0)
        dev.adb("pull", remote, os.path.join(dev.clips, name + ".mp4"))
        dev.sh(f"rm -f {remote}")


# ---------------------------------------------------------------- report


class Report:
    def __init__(self):
        self.rows = []  # (id, criterion, status, measured, evidence)
        self.notes = []  # (flow, text)
        self.errors = []
        self.sections = []  # (title, lines)

    def criterion(self, cid, text, status, measured, evidence=""):
        print(f"[{status}] {cid} {text}: {measured}")
        self.rows.append((cid, text, status, measured, evidence))

    def note(self, flow, text):
        print(f"  ({flow}) {text}")
        self.notes.append((flow, text))

    def section(self, title, lines):
        self.sections.append((title, lines))

    def error(self, flow, exc):
        tb = traceback.format_exc(limit=4)
        print(f"!! flow {flow} failed: {exc}\n{tb}")
        self.errors.append((flow, f"{type(exc).__name__}: {exc}"))

    def write(self, path, header, files):
        L = ["# RidePlan UI audit (epic #497)", ""]
        L += header + [""]
        L += ["## Acceptance criteria", "", "| # | Criterion | Result | Measured | Evidence |", "|---|---|---|---|---|"]
        for cid, text, status, measured, evidence in self.rows:
            L.append(f"| {cid} | {text} | **{status}** | {md(measured)} | {md(evidence)} |")
        for title, lines in self.sections:
            L += ["", f"## {title}", ""] + lines
        if self.notes:
            L += ["", "## Notes per flow", ""]
            L += [f"- `{f}`: {t}" for f, t in self.notes]
        if self.errors:
            L += ["", "## Flows that did not complete", ""]
            L += [f"- `{f}`: {e}" for f, e in self.errors]
        L += ["", "## Files", ""] + [f"- `{x}`" for x in files]
        with open(path, "w", encoding="utf-8") as f:
            f.write("\n".join(L) + "\n")


def md(s):
    return str(s).replace("|", "\\|").replace("\n", "<br>")


# ---------------------------------------------------------------- demo data

# Real roads of the demo rides, from the public OSRM demo (driving) between the stops, thinned to one
# point every ~60 m and encoded like TrackCodec.encodeLatLon (1e-5 degrees, zigzag varint deltas).
# km and seconds are the figures OSRM gave for the same road; legs = seconds from each stop to the next.
ROADS = {
    "como": {"km": 59.1, "seconds": 5409, "legs": [3484, 1925],
           "shape": "o{qvGemmv@qB`BrAtC~BsB|AsAlApEjAhEoDzC|@nCtG}DpB[`BvDcH|OiAzBaB|AqDjDyEpEcDxC{CnCoBf@qD@wCAFvGFzERfEc@dDeBfAqBdAaBdAsAvBkA`EkAlCkBpAuBdAqCbCsAdByAjB{CrCoBOyAmB}@yD{AoGwAuBeBy@iE}BmEa@qBs@eCu@}BEyB]eBwAeCsBoBgA{BMmCyC}BaC_CqAiDU_CPwDk@iEkAkB[iBdBaAnDs@vDk@vCe@pC_A|BqAjBwC?yDTqJ}@mCiAsCgDuBiCyS}ZyFqHqBkE}A}EiAcEaB}F[yD@cD@aGYaFkAmGkAiD{CuEiFoD}C{BqBwA{DeCgE{CkBcAaCgAuF_CeBaAmAoCaAkDmAcDwAcB{DaEgAuCqAqBkEk@{Bs@aAkCD{GFoIOwDgBoEgAqCeAeC{A_D}AeB_E_IkAaCaAsEyA_DkAqBkA}EgA}DyB}AsBi@sAcB[iDR{Ca@eDmAqC}@wCGoEk@oCmAsBgBqEaAkCaCeEgAsB}@aCuCyJwAmFmAgEkAmCyC}FqAqCcCuFuDmImAmC_BkAmD}AkLgFkCqCiBeCcEgFoBeCwBs@sCRqBK}BsCyAmCgBoAgCWgCc@cBiA}BwAwBm@mBf@wCvB{BrAqB|@_C`B}AvBoAlCiB|DqClDeCxBmBdCwBvAmB\\yCxAuEhDwB~AyDlCiCtAmC~ByBlBiCjCqBvA}Bh@kBb@yBZmBRqBn@iBbBaEbAen@qJ_CKyCXqCp@_DDuBr@aDMuC[yCp@_C~@yBQyBCqCTyCzAqCz@aD`A{Bl@uAbBkBbBiCb@eCZ{B[aC_@_Dd@oBb@}CBoBSoD]sDr@cCXkBNiCLeB_AmCKaDZoBKcCBqBs@gCp@oBrAuC{BeB{B{AiC{BaFaAqCi@iEa@{Cw@qCoBsEwA{DkAsDeC}DsBmDgAwBgAyBqBuDmAyCaAcD{AeFgAkC}@sCsAcDaA{B{@iDcA}CgA}Dk@qCeAkCgAeDmAkE_AaDy@cD_@aDiA_C}A{Ac@oD]cDy@mCy@iFiBiC{@qCgCoD{AqBsAqBmAyEs@{CoIoIqBkBsAeBuAoBaBuBsAaBw@iDo@}C_AeDsByBaBeCaAkD_A}CaA}BX_Ex@yCvA{Cj@yCb@yCb@iENaELuDIeD@{Cr@iC}AsD{@cEs@oEo@uDu@oEu@kEm@mD}@}EaBiC_C{AcCcBkFiDsCsCiCiDwD{EeBwCiB_DkByCeBeFuAyBcC}DqAuBoCsB_BkB_BkCsAqD_A{CcA_EAeEj@cDIqDLsIYyCu@{DgAsCmAuC{@aC?iDj@kG^aD`AyDVwCF}Eo@{CkAqByAsCOwDcA}EiA{CeAwDiBmCmBaDqAwCm@yCcAsCuAcCwCcG_BcEoAyDsAeBiEuCsByAaE{B`DcA|CkCbBwB~@_Eh@iEhKegBJwFl@oDnBQr@qCnBnAbAaC}@iCaBgA~BDbBdAtBSzB`@jB@hCj@zBs@fCcA`EyCxC]~BXlBXfDZvEj@`BvAlBrA|ApAm@tCnAwBlBeApBxBPgFB}DbAqC`B}C|@sDxBm@fAcCrBUzBy@lBN~AiChDiBzBPhCtA`CVrAjBzF`BjCXpCHnCQpEqAjBE\\qEpAmCl@kCjCaDpG}AzBe@dAyCpAiBXyCvBuG`AkC|AoBnCuAbC}@rCoApCmA`BcAbCeAjBS|BoAzCCpBaAzBAbB}ApBg@tCu@|BQnCS|DqEzBiA`DmCdBkB`BeA~He@rBQbDAjE@fEQhCc@bB}@lB{BvBq@dCQdCVrBQhBm@fBmAjFg@`DcBlB{@fCLbE^pB_@|AcBfBeArBgAxB_CfBgA~CIjBs@`BsAvCkClCo@fCi@nB}AjCaCjAoCtF_FxDiBrBCpDEjBm@nCwApDs@hCm@xB{A~AeDhAeD|BaCbBsA`ByAtBiB|AwAdB}ArB}AnCeAlC}CtB{@hBc@vCoFbA{C~B}EpBaFbCoDbDsHhAaFZwDfAyCrCOvBeA~AsA`BmAjEwDhB_@dBw@|BgCdD_EbEe@x@qFbAoE~AuArBuArBmEhBiAlBwA~A_Dz@cC`BaCnBaEdDeCrAsBj@aEXwCh@oH^iKA}CV}ChBkFxMs_@lIiRvNc\\nNs[pCsOfAySr@sCnAoBtBsAhH{CxJkIhW}S|EmCfBs@jBW`KYjBa@dBw@pBgAbCu@jB?`CGL_D{@mDs@sDNuDLaDy@wEnCmGlAeDhAoCxAuA|BTjDOzBArB}@vBmAxAwA~@kCrAcCv@qChGwQp@oCl@kCp@oCv@wCn@eGb@aDxAkCx@eCgBe@yF}AeCu@mDaAaCq@kBc@TwDdAmIf@yCfBaDzAaBbDqDk@mEgBqCsA{BuAaByE_FmA_CZwCtBaCfBaAv@gChCsBtBu@dGqEhCwBhD_B_D\\_CvAoCnB}DpDsDtCqBnCqCdDsB~@mBQ{Bt@mDrE_DbCyB`@"},
    "stelvio": {"km": 43.9, "seconds": 3502, "legs": [1800, 1703],
           "shape": "_srzGanh~@v@oCcCwAmBw@qBV}A|AeAjDQfDc@xC}AfCsAtBcBhCoB|AsDxAl@yIkC?cBrAcD~@kRwA|CyCkAcCoBg@mAoBiDjA}BzAkBx@wBJcCUsBl@aB~ByAxBeCjAkAlB{AvAiB[}BeAqCFmBbBqBtAmBdA_CJaCf@mBNuBb@cB|@uBrDoA|BwBLwA~Bu@dCc@|CqBlAeBtA_BrBoBp@_BhBoBM_BfAyBKuBLcCLqBrAeBnAiBf@{BKsBKkB`@{Br@uAkBoDyJsB{EqAqB_BcCnBvArAbB}AuEkAgC{@iDsAsFiAwCkAmCqBwEpCfDyCeJG{Eo@sC@kD_@{CeBq@qBkAmAqBe@kEQyC}A}Ek@uCOwC`AnDQ{CjA~BW_DEuDIaD~@qC\\cDNsFLuDl@kDJwDIcEDwECyEc@oC]iEIuDt@aGeA}Ce@{D}@mEy@mCYeESwCyAkBgA_C_A{CyA}AmB_Fu@oCk@{CsBqCkAmBtCf@}@cCaAmCeB_ArBLtAxByA{DiA}BgA_CoBg@uA_BbByCoCMqBz@x@iCpBoAkD?cBbBgA|Bb@{Ch@uCfBsAhC}A{BPyBZiBfCkBtAaBtA]cDbAgCdBq@_DAqCz@sBL_Cs@qFg@sBeA{Br@oBzAoB}@uCb@yB`@oCf@oBBsBoB}FcB{Bd@iBf@}COqCOoBQaD{AkB_AsBaAoAwBeAsBuBe@cCHsCaDeBu@yBK}FkJqDoG{@mCYkE{@uTkAa[FiEZaGhAkG`BsEzE}FdBgAuFhA~C{ErBaCuBc@}BbAf@_DpD}BvBmAfAaDfAyBzEgEhAuChEy@jCMrEgBbB{@uAoEmBoESyChAaCrCsA|AqAt@mCiBq@gBd@kBJB_DhAmClAmCDaDrAoB`Cb@bBzATwCjBuApBM\\kFi@mEQaDvA_B~A{ABcDkAwB}B}@kB[mBqB}AuAw@aCv@`C|AtAvA`BlBd@jBd@`B|B`@pCiBzB{AzAmAxBvBnE\\vCaCnCsBN`@zDmBCeBw@uB_@aAbCQfDaCtFe@rChBXlBm@lB?e@|D}ApA{B`AqAjBIbDjArCtA`Ds@bEuCvAsCVaFv@oBXqBtGyBfAsAlE{ChCgBbA}A|AgAjCnBy@rCg@oArDeCxCxBByCbFuBvDyApF}@lKKzCnAn\\z@tTP`Dr@xC`ElHnDpG~A|AnCN`DnDxBVvBD|AzArAnCnC~AjB~@jB~@lBb@bCPtEVvBg@zBe@~CXpC`CdB`AxBY`Eu@pCi@dBr@rBc@pAgBrBr@|H|@~Br@nBItC_AnCe@sBtBi@pCo@nCrCmAnBeA`AyBlBeAhC]uCpCcArD_AfDbBiCbBcBpCYwAhBuA|BhBg@zBYpBc@_C`CkBvA|CKqAdBpBDdBdA`CbFpAbCcBmAn@nCvAnC{Bu@p@jDxAhBdAbEt@nCxA`ElBzBx@jC|@~B|AbB\\zCPdDp@pCt@|Db@~C|A~Ek@vDEvDTlDp@bFLnDS~DPxCAbGa@vCc@rGInDQhEiA~B@pEDtDn@tCuAgCVdDaAaC?~CdB`Fn@tE@`DtArCpAjBbD`A^zCAjDn@rCEdDtCpIwBwBhBpFjAlCbAbCxAfGz@hDjAfCfAdC}B}A`BzDvAtCzEpL|@vCzBChB}@pBAxBV~B_@|B{AzAqAxCOtBMxBJ~AgAnBL~AiBnBq@~AsB~AqAvBqAb@}Ct@eClAuBnBApAwBnA{BxAuBxBq@hCUhBi@lCA~BeAdBeApCcChBi@`BpA|Bf@jBOhAqCzBeA|AoAlAwCbBmAhDBxBM|Bg@nCkB`BiAnBr@lC|ApB\\oBdDgBl@nPfCbDSrB_AvCsCi@|IjFInB}AbBiCrAuB|AgCb@yCPgDv@sCtA_BfCm@lBv@dB~@n@hCiA\\"},
    "langhe": {"km": 56.8, "seconds": 3214, "legs": [1074, 2140],
           "shape": "yuyoGel`p@_Ce@yBDmBjCbB|@q@jFpAvBt@rC|C`DxBvAbEpBzBf@zApD^`DhBz@zAlClAfDfAzCbAnGr@vF^xCp@xCp@~Dv@|Dn@xChAnEt@pDh@dED|CcAbC}Cf@uCZyBzAsAjCs@`Dy@vEc@pDSnEN~C|@dDjBpBnCvB`B~A~[la@rAhBtChEjBzClBtErBxFtAtC`BpAzBj@rBb@dBjA|BhClFvGvDzEtE|FfFpGfBdCrBzCfBbCrA~BlAnCbCIfB{@rBSrIvA~Cl@dPtCbHrApBl@nB|@lDrBfCzAtBjArB~A`CdArFhDpBjAtB`AfCl@vFv@|Dn@xRbCdMnBtOnBxEl@tB\\lG~@fEl@xBX|OlB~Dn@lGdBvB|AfBrAjCnBfCnBbBnAlJbHlHrFrHvFzIxGbBdBrAfEV~FIpGz@hDlBlB`GvFlG`GnBlB|AxAxAfBjCjAhPbJxF~CzL|GhEdCrC~AjCrDnC|EvAlCvAzC~C|F|BXvC`AxAnBL`EpAdBnBzBDfDhBp@tA~A~@iCAgDg@uCpB?~ApCeBrA_AzBmBrAoBw@[kDcAqCiB_A]kDm@yCyBgByCI_FgHwA{CwAmCoC}EuAsBuDsC}EqC{L}GyF_DcNuHeDoB}AqAeCyBoBmBiF_FeHyGmBmB{@iDFmE?wDk@yEgBoDuKiIsHwFoF_EkLwIcBoAeCmBeBsAoBwAeBsAkFuBsGcAsNcBcDc@gEm@mG_AuB]_CWoPyByL_BqSuCqFy@wFw@gCm@uBaAqBkAiDwBqBkBuCgAmDoBgC{AgC}AuCsAqBm@cHsA}LyBgGiA}FaAmCe@wCa@_Ci@qBiB}E{FgFgG}EgGyEaGsDwE{CyDoHiJcEiFwAeBoCoDwCsDeDaEaC{Cu]mc@uE_G_EcFgDgEiFuGoMeP_B}BuA_CeA{BiBoE}CiIiC_HaDaIwAeE}@iDk@gDaAsH{D_[qAmKeB}N}@yFu@wC_AkCcBgDoBkCaC_CkVmT}FiFoHuGcD_DaCqCwGuI{QsUmHmIkKsLoHeImG{GuGeHwA}AaEmEmLmMeJcKcHyHsHeIoKoLaDkDsEyEmCwCmCuC_D_DeHaH}G{GgFaFiEkE}CaDiBoBeCwCsBgCqC{DiCuDqAqBwBmD}CcF_C}DkCmEeDoFcCyDuB_DkBmCsAeBaCsCeCqCqCwC}CyCcDiDkBsBkD}E_BeBiByAcB}@kEwDsCsC}C}CwBwBqDmDeDeDeDgDoCkCyC{CwCsCgCgCoDoDgBiByEoFqBiCyBgDoBgDiBmDuBwEcBcEiBuEyByFcCaGgCsFgAyBiCmEwFmIqDqDoEwDoD{BiEyBuEaBiD}@aK{BiJiBwKaC{MoCoFiAqB_@oE_AqIoByF}AwEyAiF}BuE_CiDuB}EgDsEyDiDgD{CeDaBqBwAiBiDiEqGsImHkKcD{EoDiGgCwEgHmNqEyImA_CaCmEwGkMsK_T}DcI{GsN}H{PiEeJkD_IwCoGwCmGgAmCaDeHaA{CsBiJqAuHaAoGcA_Fs@sCmA}D{AkDoAaCoAsBiAsBeCyDgCiDmCyCkCsCsCkC_EsDcDyBwFkEmk@mc@qQ_NqG}EaJeHaDcCiB_AmBq@iBYmBWwIeAmFs@gFaAmC{@eCeAaFiD}ByBoBaC{DwGiAkCeAkCy@aCeAkDaBuFcA_E_GnCkBj@wHtBgJjCiG~A_FbA}Dl@cH`AkCh@iBT{Dn@_Dd@cC^aC^kCd@uB\\cDh@cEh@{B\\mDf@_Dd@kCb@oBHcAgC_AaCoCd@{BnA]xDN`DmCQ{Bn@sAfCmA`CWjC"},
}



def demo_profile(tour_pending=False, welcomed=True, weather=True):
    units = None if LANG == "en" else "KM"
    now = int(time.time() * 1000)
    day = 86_400_000
    today = int(time.time() // 86400)

    def stop(name, lat, lon, **kw):
        return {"name": name, "lat": lat, "lon": lon, "kind": "STOP", **kw}

    rides = [
        {
            "id": "demo-como", "name": "Lake Como loop", "savedAt": now - 2 * day, "km": ROADS["como"]["km"], "seconds": ROADS["como"]["seconds"],
            "legSeconds": ROADS["como"]["legs"], "routeShape": ROADS["como"]["shape"],
            "source": "PLANNED", "favourite": True, "date": today + 1,
            "stops": [stop("Como", 45.8081, 9.0852, time=540), stop("Bellagio", 45.9866, 9.2573, purpose="LUNCH", pause=45),
                      stop("Lecco", 45.8566, 9.3977)],
            "version": {"rideId": "demo-como-id", "number": 1, "note": "", "updatedAt": now - 2 * day},
        },
        {
            "id": "demo-stelvio", "name": "Stelvio day", "savedAt": now - 9 * day, "km": ROADS["stelvio"]["km"], "seconds": ROADS["stelvio"]["seconds"],
            "legSeconds": ROADS["stelvio"]["legs"], "routeShape": ROADS["stelvio"]["shape"],
            "source": "PLANNED", "ridden": [now - 30 * day, now - 9 * day],
            "stops": [stop("Bormio", 46.4672, 10.3704), stop("Passo dello Stelvio", 46.5286, 10.4532),
                      stop("Bormio", 46.4672, 10.3704)],
        },
        {
            "id": "demo-langhe", "name": "Langhe weekend", "savedAt": now - 20 * day, "km": ROADS["langhe"]["km"], "seconds": ROADS["langhe"]["seconds"],
            "legSeconds": ROADS["langhe"]["legs"], "routeShape": ROADS["langhe"]["shape"],
            "source": "PLANNED", "ridden": [now - 40 * day],
            "stops": [stop("Alba", 44.7008, 8.0357), stop("Barolo", 44.6103, 7.9440), stop("Asti", 44.9009, 8.2064)],
        },
    ]
    return {
        "version": 1,
        "profile": {"id": "ui-audit", "name": "Marco", "bike": "Yamaha Tracer 9", "welcomed": welcomed,
                    "createdAt": now - 400 * day, "color": 2},
        "rides": rides,
        "places": [
            {"id": "p-home", "name": "Home", "lat": 45.4642, "lon": 9.1900, "icon": "home"},
            {"id": "p-work", "name": "Work", "lat": 45.4781, "lon": 9.2270, "icon": "work"},
            {"id": "p-bar", "name": "Bar Sport", "lat": 45.5000, "lon": 9.2000, "icon": "food"},
        ],
        "photoSpots": [{"id": "spot-1", "name": "Test spot", "lat": 45.825, "lon": 9.1, "enabled": True}],
        "bikes": [{"id": "bike-1", "name": "Yamaha Tracer 9", "type": "TOURING", "engine": "OVER_150", "tankLitres": 18.0,
                   "kmPerLitre": 18.0, "odometerKm": 12400, "tyres": "Michelin Road 6"}],
        "defaultBikeId": "bike-1",
        "settings": {"photoSpots": True, "tourPending": tour_pending, "weatherForecast": weather,
                     **({"units": units} if units else {})},
    }


# ---------------------------------------------------------------- analysis


def plan_fab(dev, nodes):
    """The main 'Plan a ride' action: found by its label, else by where it is (bottom right, wide).

    uiautomator shows this extended button without any text (an unlabeled Button, NAF), so the
    label alone does not find it.
    """
    hit = find(nodes, T("plan_title", "plan_locating"))
    if hit and (hit.clickable_self_or_parent()):
        return hit.clickable_self_or_parent(), True
    for n in nodes:
        if n.clickable and n.w >= 250 and n.h >= 100 and n.l > dev.w * 0.4 and dev.h * 0.6 < n.b < dev.h * 0.92 and n.r > dev.w * 0.9:
            return n, False
    return None, False


def floating_controls(dev, nodes):
    """Clickable things drawn over the map, split into planning, saved places, credits, bottom bar and the rest."""
    saved = {p["name"] for p in demo_profile()["places"]}
    places_rx = T("places_all")
    search_rx = T("explore_search_hint")
    fab, _ = plan_fab(dev, nodes)
    out = {"planning": [], "places": [], "credits": [], "navbar": [], "controls": []}
    for n in nodes:
        if not n.clickable or n.w <= 0 or n.h <= 0 or n.has_clickable_ancestor():
            continue
        labels = [x.strip() for x in n.labels()]
        text = ", ".join(labels) or n.cls.split(".")[-1]
        where = f"@({n.l},{n.t},{n.r},{n.b})"
        if n.t > dev.h * 0.88:
            out["navbar"].append(text)
        elif n is fab or any(search_rx.fullmatch(x) for x in labels):
            out["planning"].append((text if labels else "Plan a ride (no text in the accessibility tree)") + " " + where)
        elif any(x in saved or places_rx.fullmatch(x) for x in labels):
            out["places"].append(text)
        elif n.l <= 4 and n.r >= dev.w - 4 and n.h > dev.h * 0.5:
            continue  # the map itself
        elif "MapLibre" in labels or (not labels and n.w <= 140 and n.h <= 140):
            out["credits"].append(f"{text or 'attribution'} {where}")
        else:
            out["controls"].append(f"{text} {where}")
    return out


def analyse_settings_page(dev, nodes, line_px=None):
    """Text items of a settings page; one that wraps onto a second line is a row over one line.

    Compose exposes each Text with its own bounds: a one-line row title is about 24 dp tall
    (bodyLarge), a wrapped one twice that. Long plain text outside the app bar counts too.
    """
    items, flagged, loose = [], [], []
    one_line = 30  # dp: above this a text is more than one line (bodyLarge line is ~24 dp)
    for n in nodes:
        if not n.text or n.w <= 0 or n.t < dev.h * 0.12 or n.b > dev.h * 0.97:
            continue
        if "TextView" not in n.cls:
            continue
        h_dp = dev.dp(n.h)
        item = {"text": n.text, "h_dp": round(h_dp), "reasons": []}
        if h_dp > one_line:
            item["reasons"].append(f"{round(h_dp / 24)} lines ({round(h_dp)} dp)")
        items.append(item)
        if item["reasons"]:
            flagged.append(item)
    return items, flagged, loose


def weather_texts(dev, nodes):
    """Texts of the Weather card, top to bottom, from its title to 'Turn off weather'."""
    start = find(nodes, T("weather_title"))
    end = find(nodes, T("weather_turn_off"))
    if not start:
        return []
    top, bottom = start.t - 10, (end.b if end else dev.h)
    items = []
    for n in nodes:
        if n.t >= top and n.b <= bottom + 10 and (n.text or n.desc):
            items.append((n.t, n.l, n.text or n.desc, n.clickable))
    items.sort()
    seen, out = set(), []
    for t, l, s, c in items:
        if s not in seen:
            seen.add(s)
            out.append(s)
    return out


# ---------------------------------------------------------------- flows


def setup(dev, apk_dir, rep):
    dev.init_display()
    apks = sorted(glob.glob(os.path.join(apk_dir, "**", "*.apk"), recursive=True))
    pick = [a for a in apks if "x86_64" in a] or apks
    if not pick:
        raise SystemExit(f"no APK in {apk_dir}")
    dev.adb("install", "-r", pick[0], check=True, timeout=300)
    dev.sh("settings put global window_animation_scale 0")
    dev.sh("settings put global transition_animation_scale 0")
    dev.sh("settings put global animator_duration_scale 0")
    dev.sh("settings put secure show_ime_with_hard_keyboard 0")
    # A slow software-rendered emulator can make the launcher or an app "not respond": no dialog over the audit.
    dev.sh("settings put global hide_error_dialogs 1")
    dev.sh("settings put system accelerometer_rotation 0")
    # Stable English strings: the app follows the phone's language by default.
    out = dev.sh(f"cmd locale set-app-locales {PKG} --locales {LOCALES[LANG]}")
    dev.adb("emu", "geo", "fix", str(HOME_LON), str(HOME_LAT))
    ver = dev.sh(f"dumpsys package {PKG}")
    m = re.search(r"versionName=(\S+)", ver)
    rep.version = m.group(1) if m else "?"
    rep.apk = os.path.basename(pick[0])
    print("set-app-locales:", out.strip()[:100])


def flow_first_launch(dev, rep):
    name = "first_launch"
    dev.sh(f"am force-stop {PKG}")
    dev.sh(f"pm clear {PKG}")
    dev.grant()
    with record(dev, name):
        dev.launch()
        hit, nodes = dev.wait_for(T("welcome_title"), 45)
        dev.pause(1.5)
        dev.shot("first_launch_01_welcome")
        if not hit:
            rep.criterion("A1", "First launch shows a welcome, then offers the tour", "UNKNOWN", "welcome screen not found",
                          "first_launch_01_welcome.png")
            dev.dump("first_launch_nowelcome")
            return
        rep.note(name, "welcome texts: " + " / ".join(dict.fromkeys(n.label for n in nodes if n.label))[:300])
        # Name and bike are optional: the first ride must not need reading, so only Start is tapped.
        fields = [n for n in nodes if "EditText" in n.cls]
        if fields:
            dev.tap_node(fields[0], count=False)
            dev.type_text("Marco")
            dev.back()
            dev.pause(1.0)
        dev.shot("first_launch_02_name")
        dev.tap_label(T("welcome_start"), 10, count=False)
        dev.pause(2.0)
        hit, nodes = dev.wait_for(T("tour_offer_title"), 12)
        dev.shot("first_launch_03_after_start")
        if hit:
            dev.pause(1.5)
            rep.criterion("A1", "First launch shows a welcome, then offers the tour", "PASS",
                          "welcome, then 'Take a quick tour?' offer", "first_launch_01_welcome.png, first_launch_03_after_start.png")
        else:
            whats = find(nodes, T("whats_new_title"))
            rep.criterion("A1", "First launch shows a welcome, then offers the tour", "FAIL",
                          "tour offer did not appear after Start" + (" (What's new shown instead)" if whats else ""),
                          "first_launch_03_after_start.png")
            dev.dump("first_launch_after_start")
        dev.clear_overlays()
        dev.pause(1.0)


def flow_tour(dev, rep):
    name = "tour"
    dev.seed(demo_profile(tour_pending=True))
    with record(dev, name):
        dev.launch()
        hit, nodes = dev.wait_for(T("tour_offer_title", "whats_new_title"), 45)
        if hit and find(nodes, T("whats_new_title")):
            dev.clear_overlays(2)
            hit, nodes = dev.wait_for(T("tour_offer_title"), 10)
        dev.pause(1.5)
        dev.shot("tour_01_offer")
        if not hit:
            rep.note(name, "tour offer not shown with tourPending=true")
            return
        dev.tap_label(T("tour_offer_start"), 10, count=False)
        dev.pause(2.0)
        for step in (1, 2, 3):
            nodes = dev.dump(f"tour_step{step}")
            progress = [n.label for n in nodes if re.search(r"\d+ (of|di|von|de|sur) \d+", n.label)]
            dev.shot(f"tour_02_step{step}")
            rep.note(name, f"step {step}: " + (progress[0] if progress else "no progress label") + " | " +
                     " / ".join(n.label for n in nodes if n.label and len(n.label) > 12)[:160])
            dev.pause(2.2)
            if step < 3:
                try:
                    dev.tap_label(T("tour_next"), 8, count=False)
                except LookupError:
                    rep.note(name, f"no Next button at step {step}")
                    break
                dev.pause(1.2)
        try:
            dev.tap_label(T("tour_skip", "tour_done"), 6, count=False)
        except LookupError:
            dev.back()
        dev.pause(1.0)


def flow_main_map(dev, rep):
    name = "main_map"
    dev.seed(demo_profile())
    with record(dev, name, limit=60):
        dev.launch()
        dev.wait_for(T("nav_map"), 60)
        dev.clear_overlays()
        dev.open_map()
        dev.pause(6.0)  # tiles
        nodes = dev.dump("main_map")
        hit, _ = plan_fab(dev, nodes)
        dev.shot("main_map")
        dev.pause(2.0)
    c = floating_controls(dev, nodes)
    extra = c["controls"]
    n_extra = len(extra)
    status = "PASS" if n_extra <= 3 else "FAIL"
    if not hit:
        status = "UNKNOWN"
    rep.criterion("C1", "Main map: at most 3 floating controls besides the planning action", status,
                  (f"{n_extra} control(s): " + "; ".join(extra)) if extra else "0 controls",
                  "main_map.png, dumps/*_main_map.xml")
    rep.note(name, f"planning action(s): {c['planning']}; saved-place pills (#501, not counted): {c['places']}; "
             f"map credits (not counted): {c['credits']}; bottom bar: {c['navbar']}")


def flow_plan(dev, rep):
    name = "plan_ride"
    dev.seed(demo_profile())
    dev.adb("emu", "geo", "fix", str(HOME_LON), str(HOME_LAT))
    with record(dev, name):
        dev.launch()
        dev.wait_for(T("nav_map"), 60)
        dev.clear_overlays()
        dev.open_map()
        dev.pause(5.0)
        nodes = dev.dump("plan_map")
        fab, labelled = plan_fab(dev, nodes)
        dev.taps = 0
        steps = []
        if not fab:
            rep.criterion("B1", "Plan A to B and start navigation in at most 4 taps", "UNKNOWN", "'Plan a ride' not found", "")
            return
        dev.tap_node(fab)
        steps.append("Plan a ride")
        dev.pause(3.5)
        dev.shot("plan_01_started")
        nodes = dev.dump("plan_started")
        # With a position the start is set already; otherwise the first map tap is the start.
        map_taps = 0
        target = [(int(dev.w * 0.68), int(dev.h * 0.30)), (int(dev.w * 0.30), int(dev.h * 0.33)), (int(dev.w * 0.55), int(dev.h * 0.27))]
        done = None
        while map_taps < 3:
            done = find(nodes, T("plan_done"), enabled=True)
            if done:
                break
            dev.tap(*target[map_taps])
            steps.append(f"map point {map_taps + 1}")
            map_taps += 1
            dev.pause(2.5)
            nodes = dev.dump(f"plan_point{map_taps}")
            dev.shot(f"plan_02_point{map_taps}")
        done = find(nodes, T("plan_done"), enabled=True)
        if not done:
            rep.criterion("B1", "Plan A to B and start navigation in at most 4 taps", "UNKNOWN",
                          f"'Done' never enabled after {dev.taps} taps", "plan_01_started.png")
            return
        dev.tap_node(done)
        steps.append("Done")
        dev.pause(3.0)
        dev.shot("plan_03_after_done")
        taps_to_routing = dev.taps
        # The route is computed on the phone, from road data that may have to be downloaded first.
        go, nodes = None, []
        download_tapped = False
        end = time.time() + 300
        status_line = ""
        while time.time() < end:
            try:
                nodes = dev.dump()
            except RuntimeError:
                time.sleep(2)
                continue
            go = find(nodes, T("ride_go"), enabled=True)
            if go:
                break
            dl = find(nodes, T("route_download", "route_mobile_confirm"))
            if dl and not download_tapped:
                dev.shot("plan_04_needs_data")
                rep.note(name, "road data download requested: " + " / ".join(n.label for n in nodes if "road data" in n.label.lower())[:200])
                dev.tap_node(dl, count=False)
                download_tapped = True
                time.sleep(3)
                continue
            texts = [n.label for n in nodes if re.search(r"road data|Calculating|straight lines|No road|Downloading|Network|space", n.label, re.I)]
            if texts:
                status_line = texts[0]
            if find(nodes, re.compile(r"No road data|not covered|straight lines|Network error|not enough free space|No road found|Nessun dato|non copert|linee rette|Errore di rete|spazio|Nessuna strada", re.I), "search"):
                break
            time.sleep(4)
        dev.shot("plan_05_route")
        dev.dump("plan_route")
        if go:
            dev.shot("plan_06_go")
            dev.tap_node(go)
            steps.append("Go")
            total = dev.taps
            dev.pause(5.0)
            dev.shot("plan_07_navigation")
            dev.dump("plan_navigation")
            ok = total <= 4
            rep.criterion("B1", "Plan A to B and start navigation in at most 4 taps", "PASS" if ok else "FAIL",
                          f"{total} taps from the map to navigation ({' > '.join(steps)})"
                          + (" after a one-time road data download" if download_tapped else ""),
                          "plan_01_started.png, plan_06_go.png, plan_07_navigation.png")
        else:
            ok = taps_to_routing <= 3
            rep.criterion("B1", "Plan A to B and start navigation in at most 4 taps", "UNKNOWN",
                          f"route not computed on the emulator ({status_line or 'no Go button'}); routing was requested after "
                          f"{taps_to_routing} taps ({' > '.join(steps)}), so Go would be tap {taps_to_routing + 1}"
                          + (" (within 4)" if taps_to_routing + 1 <= 4 else " (over 4)"),
                          "plan_05_route.png")
        rep.note(name, "'no text to read' is not measurable from a dump: judge it on the screenshots plan_*.png")
        dev.pause(1.0)


def flow_ride_link(dev, rep):
    name = "ride_link"
    dev.seed(demo_profile())
    with record(dev, name, limit=90):
        dev.sh(f"am start -W -a android.intent.action.VIEW -d '{RIDE_LINK}' -p {PKG}")
        hit, nodes = dev.wait_for(T("ride_go", "ride_saved", "save"), 45)
        dev.clear_overlays()
        dev.pause(3.0)
        nodes = dev.dump("ride_link_peek")
        dev.shot("ride_sheet_01_peek")
        # The road data of the area downloads by itself, then the route is computed: wait for Go.
        got_go, nodes_go = dev.wait_for(T("ride_go"), 240, enabled=True, interval=3.0)
        dev.pause(1.5)
        dev.shot("ride_sheet_03_route_ready")
        rep.note(name, "Go on the link's ride sheet: " + ("ready" if got_go else "not within 240 s"))
        if got_go:
            dev.taps = 0
            dev.tap_node(got_go)
            dev.pause(5.0)
            dev.shot("ride_sheet_04_navigation")
            dev.dump("ride_link_navigation")
            rep.note(name, f"from the ride link, Go starts navigation in {dev.taps} tap")
            dev.sh(f"am force-stop {PKG}")
            dev.sh(f"am start -W -a android.intent.action.VIEW -d '{RIDE_LINK}' -p {PKG}")
            dev.pause(4.0)
        peek_labels = [n.label for n in nodes if n.label]
        dev.swipe(dev.w // 2, int(dev.h * 0.86), dev.w // 2, int(dev.h * 0.35), 500)
        dev.pause(2.0)
        nodes = dev.dump("ride_link_open")
        dev.shot("ride_sheet_02_open")
        know = find(nodes, T("know_row"))
        options = find(nodes, T("ride_options_row"))
        go = find(nodes, T("ride_go"))
        texts = [n.label for n in nodes if n.label]
        rep.criterion("R1", "Ride sheet groups the warnings in one 'Things to know' entry (not stacked cards)",
                      "PASS" if know else "UNKNOWN", "'Things to know' row present" if know else "row not found on the opened sheet",
                      "ride_sheet_02_open.png")
        rep.criterion("R2", "Route settings collapsed into one 'Options' row", "PASS" if options else "UNKNOWN",
                      "'Options' row present" if options else "row not found", "ride_sheet_02_open.png")
        rep.note(name, f"'Go' on the sheet: {'yes' if go else 'no (route not computed)'}; texts on the opened sheet: "
                 + " / ".join(dict.fromkeys(texts))[:400])
        rep.note(name, f"peek texts: {' / '.join(dict.fromkeys(peek_labels))[:200]}")
        dev.pause(1.0)


def nav_settings(dev):
    dev.tap_label(T("nav_you"), 15, count=False)
    dev.pause(1.2)
    dev.tap_label(T("settings_title"), 10, count=False)
    dev.pause(1.5)


def flow_settings(dev, rep):
    name = "settings"
    dev.seed(demo_profile())
    groups = [("Riding", "settings_group_riding"), ("Planning", "settings_group_planning"), ("Map and data", "settings_group_maps"),
              ("Ride statistics", "settings_group_stats"), ("Look and language", "settings_group_look"),
              ("People and privacy", "settings_group_people")]
    bad_total, results = [], []
    with record(dev, name):
        dev.launch()
        dev.wait_for(T("nav_you"), 60)
        dev.clear_overlays()
        dev.pause(1.5)
        nav_settings(dev)
        nodes = dev.dump("settings_top")
        dev.shot("settings_00_top")
        rows, flagged, loose = analyse_settings_page(dev, nodes)
        results.append(("Settings", rows, flagged, loose, "settings_00_top.png"))
        dev.pause(1.5)
        for title, key in groups:
            try:
                dev.tap_label(T(key), 10, count=False)
            except LookupError:
                results.append((title, [], [], [], ""))
                rep.note(name, f"group '{title}' not found")
                nav_back_to_settings(dev)
                continue
            dev.pause(1.5)
            all_rows, all_flagged, all_loose = [], [], []
            for part in range(4):
                nodes = dev.dump(f"settings_{key}_{part}")
                shot = dev.shot(f"settings_{title.lower().replace(' ', '_')}_{part + 1}")
                rows, flagged, loose = analyse_settings_page(dev, nodes)
                seen = {r["text"] for r in all_rows}
                all_rows += [r for r in rows if r["text"] not in seen]
                all_flagged += [r for r in flagged if r["text"] not in {x["text"] for x in all_flagged}]
                all_loose += [x for x in loose if x not in all_loose]
                if len(rows) == 0 or len(all_rows) == len(seen):
                    break
                dev.swipe(dev.w // 2, int(dev.h * 0.8), dev.w // 2, int(dev.h * 0.25))
                dev.pause(1.0)
                if part == 3:
                    break
            results.append((title, all_rows, all_flagged, all_loose, f"settings_{title.lower().replace(' ', '_')}_1.png"))
            dev.pause(0.8)
            nav_back_to_settings(dev)
        for title, rows, flagged, loose, shot in results:
            bad_total += [(title, r) for r in flagged]
    lines = ["| Page | Text items seen | Items over one line | Evidence |", "|---|---|---|---|"]
    for title, rows, flagged, loose, shot in results:
        lines.append(f"| {title} | {len(rows)} | {len(flagged)} | {shot} |")
    if bad_total:
        lines += ["", "Rows that show more than one line (a text taller than one line):", ""]
        for title, r in bad_total:
            lines.append(f"- {title}: `{r['text'][:120]}` ({', '.join(r['reasons'])})")
    loose_all = [(t, x) for t, _, _, loose, _ in results for x in loose]
    if loose_all:
        lines += ["", "Long plain text left on a page, outside any row:", ""]
        lines += [f"- {t}: `{x[:120]}`" for t, x in loose_all]
    rep.section("Settings rows (criterion D1)", lines)
    seen_rows = sum(len(r[1]) for r in results)
    status = "UNKNOWN" if seen_rows == 0 else ("PASS" if not bad_total else "FAIL")
    rep.criterion("D1", "No settings row shows more than one line of text", status,
                  f"{len(bad_total)} row(s) over one line out of {seen_rows}" + (
                      ": " + "; ".join(f"{t}: {r['text'][:50]}" for t, r in bad_total[:6]) if bad_total else ""),
                  "settings_*.png (see the Settings rows section)")


def nav_back_to_settings(dev):
    for _ in range(3):
        dev.back()
        dev.pause(1.2)
        try:
            nodes = dev.dump()
        except RuntimeError:
            continue
        if find(nodes, T("settings_group_riding")):
            return


def open_saved_ride(dev, title_rx):
    dev.to_top()
    dev.tap_label(T("nav_rides"), 15, count=False)
    dev.pause(1.5)
    dev.tap_label(title_rx, 15, mode="search", count=False)
    dev.pause(2.5)


def flow_weather(dev, rep):
    name = "weather"
    dev.seed(demo_profile())
    como = re.compile(r"Lake Como loop", re.I)
    with record(dev, name, limit=175):
        dev.launch()
        dev.wait_for(T("plan_title"), 60)
        dev.clear_overlays()
        dev.pause(1.5)
        open_saved_ride(dev, como)
        nodes = dev.dump("weather_ride_page")
        dev.shot("weather_00_ride_page")
        rep.note(name, "ride page texts: " + " / ".join(dict.fromkeys(n.label for n in nodes if n.label))[:300])
        dev.tap_label(T("sheet_title"), 10, count=False)
        dev.pause(2.0)
        # The sheet is on the ride's page; the weather card sits above "Things to know", collapsed.
        hit, nodes = dev.scroll_to(T("weather_title"), tries=10)
        if not hit:
            rep.criterion("E1", "Ride sheet has a Weather section (#548)", "FAIL", "no 'Weather' title found on the ride page",
                          "weather_00_ride_page.png")
            return
        # Up to 20 s for the forecast.
        end = time.time() + 20
        state = "loading"
        while time.time() < end:
            nodes = dev.dump()
            if find(nodes, T("weather_loading")):
                time.sleep(1.5)
                continue
            break
        dev.pause(1.0)
        # Bring the whole card into view.
        for _ in range(4):
            nodes = dev.dump()
            start, stop = find(nodes, T("weather_title")), find(nodes, T("weather_turn_off"))
            if start and stop and start.t > 200 and stop.b < dev.h - 220:
                break
            if start and start.t < 200:
                dev.swipe(dev.w // 2, int(dev.h * 0.4), dev.w // 2, int(dev.h * 0.6))
            else:
                dev.swipe(dev.w // 2, int(dev.h * 0.7), dev.w // 2, int(dev.h * 0.45))
            dev.pause(0.8)
        nodes = dev.dump("weather_card")
        dev.shot("weather_01_card")
        texts = weather_texts(dev, nodes)
        know = find(nodes, T("know_row"))
        rep.section("Weather section as seen on the emulator (#548)", ["Texts, top to bottom:", ""] + [f"- `{t}`" for t in texts]
                    + ["", f"'Things to know' collapsed below it: {'yes' if know else 'row not found'}"])
        if find(nodes, T("weather_unavailable")):
            state = "unavailable (offline or service error)"
        elif find(nodes, T("weather_loading")):
            state = "still loading after 20 s"
        elif find(nodes, T("weather_none")):
            state = "no forecast for these times"
        elif find(nodes, prefix("weather_sum_dry", "weather_sum_rain", "weather_sum_wind"), "search"):
            state = "forecast shown"
        else:
            state = "section shown, no forecast line"
        rep.criterion("E1", "Ride sheet has a Weather section (#548)", "PASS" if state == "forecast shown" else "UNKNOWN",
                      f"Weather card found; {state}", "weather_01_card.png")
        # A stop's detail sheet.
        w_start, w_stop = find(nodes, T("weather_title")), find(nodes, T("weather_turn_off"))
        cards = [n for n in nodes if w_start and w_stop and w_start.t < n.t < w_stop.t and n.label.startswith("~")]
        if cards:
            dev.tap_node(cards[0], count=False)
            dev.pause(2.0)
            nodes2 = dev.dump("weather_stop_detail")
            dev.shot("weather_02_stop_detail")
            rep.section("Weather stop detail", ["Texts:", ""] + [f"- `{n.label}`" for n in nodes2 if n.label and n.t > dev.h * 0.3])
            dev.back()
            dev.pause(1.5)
        else:
            rep.note(name, "no per-stop card to tap (no forecast loaded)")
        # Day arrows.
        nodes = dev.dump()
        nxt = find(nodes, T("weather_next_day"))
        if nxt:
            dev.tap_node(nxt, count=False)
            dev.pause(1.5)
            for _ in range(10):
                if not find(dev.dump(), T("weather_loading")):
                    break
                time.sleep(1.5)
            nodes3 = dev.dump("weather_next_day")
            dev.shot("weather_03_next_day")
            day = [n.label for n in nodes3 if re.match(r"(Ride day|Giorno)", n.label)]
            rep.note(name, "after next day: " + (day[0] if day else "?"))
            prev = find(nodes3, T("weather_prev_day"))
            if prev:
                dev.tap_node(prev, count=False)
                dev.pause(1.5)
        else:
            rep.note(name, "no day arrows found")
        # Weather off in Settings > Planning, ride sheet without the section, then on again.
        dev.to_top()
        nav_settings(dev)
        dev.tap_label(T("settings_group_planning"), 10, count=False)
        dev.pause(1.5)
        sw, nodes4 = dev.scroll_to(T("weather_switch"), tries=6)
        if not sw:
            rep.note(name, "'Weather along the ride' row not found in Settings > Planning")
            dev.shot("weather_05_settings_missing")
        else:
            dev.shot("weather_04_settings_row")
            toggle = [n for n in nodes4 if n.checkable and (n.desc == sw.label or any(l == sw.label for l in n.labels()))]
            target = (toggle[0] if toggle else sw)
            dev.tap_node(target, count=False)
            dev.pause(1.5)
            dev.shot("weather_05_settings_off")
            nav_back_to_settings(dev)
            dev.to_top()
            open_saved_ride(dev, como)
            dev.tap_label(T("sheet_title"), 10, count=False)
            dev.pause(2.0)
            dev.swipe(dev.w // 2, int(dev.h * 0.7), dev.w // 2, int(dev.h * 0.4))
            dev.pause(1.0)
            nodes5 = dev.dump("weather_off_ride_page")
            dev.shot("weather_06_ride_without_weather")
            gone = not find(nodes5, T("weather_title"))
            rep.criterion("E2", "Weather can be switched off and its section disappears", "PASS" if gone else "FAIL",
                          "section gone after the switch" if gone else "section still visible with the switch off",
                          "weather_06_ride_without_weather.png")
            # Back on.
            dev.to_top()
            nav_settings(dev)
            dev.tap_label(T("settings_group_planning"), 10, count=False)
            dev.pause(1.2)
            sw, nodes6 = dev.scroll_to(T("weather_switch"), tries=6)
            if sw:
                toggle = [n for n in nodes6 if n.checkable and (n.desc == sw.label or any(l == sw.label for l in n.labels()))]
                dev.tap_node(toggle[0] if toggle else sw, count=False)
                dev.pause(1.5)
                dev.shot("weather_07_settings_on_again")


def flow_showcase(dev, rep):
    name = "showcase"
    dev.seed(demo_profile())
    with record(dev, name, limit=120):
        dev.launch()
        dev.wait_for(T("nav_map"), 60)
        dev.clear_overlays()
        dev.open_map()
        dev.pause(4.0)
        dev.shot("showcase_01_explore")
        try:
            dev.tap_label(T("layers_title"), 10, count=False)
            dev.pause(2.0)
            dev.shot("showcase_02_layers")
            dev.pause(1.5)
            dev.back()
            dev.pause(1.5)
        except LookupError:
            rep.note(name, "layers button not found")
        try:
            dev.tap_label(T("nav_rides"), 10, count=False)
            dev.pause(2.0)
            dev.shot("showcase_03_rides")
            dev.tap_label(re.compile(r"Stelvio day", re.I), 10, mode="search", count=False)
            dev.pause(3.0)
            dev.shot("showcase_04_saved_ride")
            dev.swipe(dev.w // 2, int(dev.h * 0.8), dev.w // 2, int(dev.h * 0.3))
            dev.pause(1.5)
            dev.shot("showcase_05_saved_ride_scrolled")
            dev.back()
            dev.pause(1.5)
        except LookupError as e:
            rep.note(name, f"rides part skipped: {e}")
        try:
            dev.tap_label(T("nav_you"), 10, count=False)
            dev.pause(2.0)
            dev.shot("showcase_06_you")
            dev.pause(1.5)
        except LookupError:
            pass
        report = find(dev.dump(), T("report_outing_button"))
        rep.note(name, "ride report (PDF) entry: " + ("visible" if report else "not reachable from the seeded data (no recorded outing track)"))


# ---------------------------------------------------------------- main


FLOWS = [
    ("first_launch", flow_first_launch),
    ("tour", flow_tour),
    ("main_map", flow_main_map),
    ("plan_ride", flow_plan),
    ("ride_link", flow_ride_link),
    ("weather", flow_weather),
    ("settings", flow_settings),
    ("showcase", flow_showcase),
]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk-dir", default="android-apks")
    ap.add_argument("--out", default="ui-audit")
    ap.add_argument("--lang", default="en", choices=sorted(LOCALES), help="app language; anything but en also sets metric units")
    ap.add_argument("--only", default="", help="comma separated flow names")
    args = ap.parse_args()
    out = os.path.abspath(args.out)
    os.makedirs(out, exist_ok=True)
    global LANG
    LANG = args.lang
    load_strings()
    dev = Device(out)
    rep = Report()
    rep.version = rep.apk = "?"
    setup(dev, args.apk_dir, rep)
    only = {x for x in args.only.split(",") if x}
    for name, fn in FLOWS:
        if only and name not in only:
            continue
        print(f"=== flow {name}")
        try:
            fn(dev, rep)
        except Exception as e:  # a failed flow is a finding, the next one still runs
            rep.error(name, e)
            try:
                dev.shot(f"error_{name}")
                dev.dump(f"error_{name}")
            except Exception:
                pass
        finally:
            dev.sh(f"am force-stop {PKG}")
    files = sorted(os.path.relpath(p, out).replace(os.sep, "/") for p in glob.glob(os.path.join(out, "**", "*"), recursive=True)
                   if os.path.isfile(p) and not p.endswith(".xml"))
    header = [f"- Date: {datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%d %H:%M UTC')}",
              f"- App: {rep.version} ({rep.apk})",
              f"- Screen: {dev.w}x{dev.h}, {int(dev.density * 160)} dpi, app language {LANG}, units {'automatic' if LANG == 'en' else 'metric'}",
              "- PASS / FAIL / UNKNOWN: UNKNOWN means the audit could not measure it on the emulator (see Evidence and Notes)."]
    rep.write(os.path.join(out, "report.md"), header, files)
    print(open(os.path.join(out, "report.md"), encoding="utf-8").read())


if __name__ == "__main__":
    sys.exit(main())
