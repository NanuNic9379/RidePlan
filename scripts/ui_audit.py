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
LOCALES = {"en": "en-US", "it": "it-IT", "de": "de-DE", "fr": "fr-FR", "es": "es-ES"}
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
    "passi": {"km": 32.4, "seconds": 2532, "legs": [729, 931, 872],
           "shape": "o}b{GqdngAuBDu@C_B_@Wz@HpA`@`DNlAX~BTdBPzA\\nCJ`APvAHlAFpB@fABbC@lA@~A@pADtD@~@@|BEnASjAi@jAm@|@YbA?hAx@bIPlBLrAXlA`@r@^fALbA@lC?bAAxDApAi@b@s@cEUaAe@i@{@[s@O}@Je@h@[fBa@jFG~@MtBMbASdA]dAYrAU`BIjA@pAR`Bh@rBTx@`@zAXzAH`AH~@RbCVpAr@rBd@tATt@f@d@j@\\l@\\n@`@l@j@d@l@`@j@x@fA~@lCH`AI~CNxAp@bAp@v@t@rArAvEJhAK~CIzAK~@@pAc@p@GmALsA?eAKaA_@yAMmA]bAJpBB~AU|E]rDG~@@xAGhAKrAH`Bp@dIP~@l@xBRfAZbFo@M[_Ao@sA{@gB{CmGa@y@PpBVjATpDNbBlAfKb@lIPrA\\hAVv@oAkA{@iD[uAYyAp@bKjArI^x@bBAl@R`@v@j@\\l@HSdAm@Vo@Gi@_@k@c@`@nBh@p@p@@p@Nd@r@z@[ItAe@l@eAIy@II`Af@h@r@Tp@Hr@Dl@FBbAy@Vk@b@g@\\s@Iw@e@k@Mi@^Vv@Rz@MpAb@tAV|@F~@G~@M|@ElAZz@FhAIhA?nAWt@[u@[gA[gAOiAU~@R|A@pAMfAOfA]hBEbAVfA`@j@r@Jy@z@q@b@o@N_@eAMgASeAGkAc@w@g@o@G_Am@BF~@f@p@PhA?nAYtAK|@LzA@nAI~@q@b@e@i@m@a@k@f@@lA@xAIpAJdAt@`@l@Jh@`AhAhBr@dA`ApAb@`AB`A[t@OfAG~@LjA`@~@\\bARbAZx@p@l@Vx@Ty@^oDb@u@n@PXt@h@l@l@j@FlAE`AV`Ap@G\\oA@eAOqAb@|@XdAD~AOlAw@j@e@b@]`A]n@l@Qr@e@|@Mt@Ih@Sp@[\\o@XuB?qAAmAz@}Aj@oAn@_@r@Vl@b@lAjBbBlDz@dBh@x@n@Xn@Er@Yp@?f@^b@p@\\t@ZjAb@l@r@p@^n@VvCVnBVxAXbA\\t@dA`B^v@Vx@VlALrADbCJjAn@jCJlAMlAIpAHrAhAlHXpAvBrGTz@v@xHPpAf@xAf@nAvA`G@tAWjBWrAWnA_@x@QhAY|@o@h@oAfB[t@Zt@n@O|@Wl@Kp@?t@Zt@^`Af@hAl@v@`@f@V|@Nn@Y`@m@MhA_@~@S`A]x@k@t@[x@]tAcAjE_@tAs@xC_@p@k@R{@Dq@N_@n@CtASbAGjAJbAHdAQlAj@o@\\cATcAD_Al@y@v@Yt@^`@n@j@Pt@Wx@c@r@Op@]r@}@b@i@n@@d@d@d@d@x@GdAoA~@gAb@e@b@g@`@m@JoAT{@Zy@M}AJaAl@o@VoAK{DEgAL}@h@s@r@Yx@sA|@g@fAEl@Jj@vA\\zA`@xCNzAJzADlA?|A`@v@~@RbAIxAHp@IrAw@n@Kv@v@r@p@v@f@`Al@rA|@n@Nz@g@t@[tAdBj@ZhIJpA@^tAN|@v@~@^v@e@vA]r@g@vA_@nAGfCs@|AK`A\\jAV`Al@|DY~AE`Ad@j@bBd@dBd@l@`@hA`AhD~@vDr@pA`@lBb@r@Vn@l@n@|@j@`@rA\\rAjAjHlI`CpCf@h@\\z@CvAHpAlCfFVnAbBzAdA|@`@lBR|@h@x@f@r@vAdCt@z@n@j@\\nAAxCHpAd@t@bB\\z@Lr@`@b@|@n@Nj@c@^y@CkAe@u@OkBImAe@sB{@{Ay@y@a@k@Ww@GaAXiAHkAT}@^w@d@aAZ_A`@cFh@wAH_AeB_EO_ATw@d@cA`@y@f@i@LmADeAFqADaAHaAt@{@v@c@v@g@t@uA\\u@^o@j@WnAiB^_AP_Ax@u@s@w@f@a@r@Mj@UzABOiA}BYGwAEcA]u@CaAl@g@t@i@j@Un@`BE~@VcAJyALgAL_AOaAYw@e@o@g@]o@Qq@aBYaA@gAXs@Zs@b@g@r@a@EeAeA{Cg@yA[w@{AaC_@y@UcAe@{BOy@UuAYwBKmAEiDAsBEaAQkAEiA@gAIiC?aATx@`@fCZdAr@fAbC~CvD~EhAxAXu@U{@OcCImAe@oDj@Of@dA`@j@l@l@hAjA~A|Bd@vARpAT`Av@j@t@Bz@Av@JjBnDu@_EoAmDi@o@e@o@[_Aq@gEm@gFW_Ak@aAy@oAsAeDO}@NaAfBsCh@g@xAg@rBm@l@In@JrBxA|@v@z@j@~@BdASpBa@tAFr@NdAZ`CpBh@\\~Ah@v@t@|AfCVpAO~@c@iAe@fAHbAFjANbAXfAhAjA`@r@f@|@r@d@t@f@h@v@TlAf@v@vAa@z@{@b@_ATmA|@H~B|Ch@^z@WD`AaA@cBy@m@Jd@b@x@Vl@r@t@dA`@j@RnAmA\\m@XC~@j@p@jAd@j@Tt@TlAf@f@e@V_DXqDf@w@~BWt@Fx@p@dBF`AUhA[p@NaAp@eAv@g@r@g@r@f@`@p@o@bBU~@CbA@v@Bx@b@j@^p@b@t@N~@JrD~Bh@ZdCbBz@NrA?pBRl@Xj@ZzAy@l@VFlAv@n@f@k@T{@b@g@d@d@ThAb@jAt@DxAdAhAd@j@f@t@Dl@D}@^wBCw@Es@Ex@h@zAl@f@^`BRr@BkAl@cAf@{@a@d@fAdAL|@?x@Ia@n@{@Bo@Zk@^BhAn@c@z@a@vBQ|@]p@CvAqAj@O|@?hANr@[t@St@s@h@i@^u@JfAcAt@}@~Ao@lCi@d@}@Ac@t@M`AgA|Ac@f@t@Kl@a@z@o@v@k@n@Kv@}@l@wAtAw@`CYpAE^v@c@dAq@jAeAjB_@r@}AjCg@~@o@hAoAzByBhE}A~C_@v@c@x@iAhAaAl@g@v@G\\"},
    "giau": {"km": 29.3, "seconds": 1958, "legs": [1012, 946],
           "shape": "wf`{GwgaiA_B`BVnGiAxBqB|AoBpB}AfD_ApDqBjCkDlBoDn@sB`@qBlAqBXaBnBlBp@d@|CrAvBv@xCf@|C`C[fDRhDp@rCzAhB^vCcClBcBhErChElAlBhAvBr@bBvAx@jClBnAnAvBlD[jLRhDc@jBa@fBv@tBjBjD?fBpAbEn@rB\\|CsAxBWvAdJ|B`E|ArJF|CpCfAgDScAwCuDmCyAuAvC|EbAzBNjD|@hCsBK{AsFsCf@x@dCwBBgBp@{@vCt@hCfE~DdBzBlB^bB_ATjDOxENxCz@`DhGnFl@rCh@dEzAbDvDpFlB|D\\zDbCpDf@nC?nGQhGLhDbA|BdB~@zBbD`AnC|@`IPzFpBEtCeAa@jD_BrArCDdC_@dCb@@zCgAnCv@jG|ApAPtD|AnAbCa@jChBpBlAhAjC|AxC|F|IlAxBr@rCr@hF~@xD~Bk@xBb@tA~ApBa@RbDdBoApCbApB|@hIMdFi@nC}@nGpBdAaCvBP|BxA`ChBbAzBxCvBy@bCjBj@zBfCqBCnAzBfDhFrBPv@lDbAvD|@hCfCpBdBz@}Dd@tAhDdAlDtBpD_FfAcFp@qEa@nAbC_BhAeAvBgAxBxB[xBJlB@~EnFxA~Af@nCfApD`BnCjBt@xBs@`Cj@jDiFlEsCpDqBpBn@HnPtC_AdB~@kB`GoAzCKdE{@jC}BTuBbFcBbCnBvCCzCt@~FwCpAi@lCHxCoB`EoBvDmApCsAxH`ChBf@tDfAxBdC^_BdBsAbBoBjAeHfFhESc@`DyBtBVrEnA{BrFW`COxB]iBjB`CBtBS|CRpEJeChA_Dp@hKzChCPyA~ArEJ{A|CpB@nDBfCzAiB\\tA|BjBGfA_CxAmCjB_At@eCRgEn@cElAkJd@uEb@`EFfD\\tC[jEt@rC`AdEaBlAc@zESzCbA{BbAbDrCPlHs@bB}AvAtDdBfBdBhAkAkC{@uC`@uCz@jCf@wCtB[dC~@vBn@dCGfBi@nBwAi@|DwAfBRvClBDfBr@hBm@zEoArBmAdD{@dCq@|C}AlBDpBWvBR|BRlBZtAeBvB^|Bt@pBPfBo@jLsFxCaBvB_AhCm@|AyAr@jCzBRtBu@`@cH`AjEfCfEbAhEb@iDb@yCiAyB^cEyAoCrBb@hA|FOmGb@iJ\\vCVdFr@xC~@|CdAzHjAnCHpEQxC~@tCJrF\\hDfBlDd@~A"},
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
        "photoSpots": [{"id": "spot-1", "name": "Test spot", "lat": 45.82608, "lon": 9.10039, "enabled": True}],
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
    if LANG == "it":
        # Times and sunset in Italian local time.
        dev.sh("cmd alarm set-timezone Europe/Rome")
        dev.sh("service call alarm 3 s16 Europe/Rome")
        dev.sh("settings put global time_zone Europe/Rome")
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


def flow_photo_spot(dev, rep):
    """A photo spot opens the place sheet (#589): its name, distance and the online switch."""
    name = "photo_spot"
    dev.seed(demo_profile())
    # The phone is at the demo photo spot, so "Show my position" centres the map on its pin.
    # The demo spot sits on the Faro Voltiano in Brunate (OSM way 111415210: tourism=attraction, ele,
    # wikidata Q28375375 whose P18 is a Commons photo), so the sheet has OSM details and a photo.
    dev.adb("emu", "geo", "fix", "9.10039", "45.82608")
    with record(dev, name, limit=60):
        dev.launch()
        dev.wait_for(T("nav_map"), 60)
        dev.clear_overlays()
        dev.open_map()
        dev.pause(4.0)
        locate = find(dev.dump("photo_spot_map"), T("explore_locate"))
        if locate:
            dev.tap_node(locate, count=False)
        dev.pause(5.0)  # fly to the spot, tiles
        dev.shot("photo_spot_01_map")
        sheet = None
        # The pin stands on the centre of the map, its picture above it: try a few heights.
        for dy in (70, 110, 40, 150):
            dev.tap(dev.w // 2, dev.h // 2 - dy, count=False)
            dev.pause(2.5)
            nodes = dev.dump("photo_spot_tap")
            sheet = find(nodes, T("place_online_switch"))
            if sheet:
                break
        dev.shot("photo_spot_02_sheet")
        # OpenStreetMap, Wikidata and Commons answer one after the other (Overpass is often slow):
        # wait up to 75 s for the photo, or for the calm "not available" line.
        photo = unavailable = None
        end = time.time() + 75
        while sheet and time.time() < end:
            nodes = dev.dump("photo_spot_wait")
            photo = find(nodes, T("place_photo_open"), "search")
            unavailable = find(nodes, T("place_no_more"), "search")
            if photo or unavailable:
                break
            time.sleep(3)
        dev.pause(1.0)
        dev.shot("photo_spot_03_sheet_loaded")
        dev.dump("photo_spot_sheet")
    rep.criterion("P1", "Tapping a photo spot opens the place sheet", "PASS" if sheet else "FAIL",
                  "place sheet with the online switch shown" if sheet else "no place sheet after tapping the pin",
                  "photo_spot_02_sheet.png, photo_spot_03_sheet_loaded.png")
    rep.criterion("P2", "The place sheet shows OpenStreetMap details and a photo with author and licence",
                  "PASS" if photo else ("UNKNOWN" if unavailable else "FAIL"),
                  "photo preview shown" if photo else ("details not available (Overpass or network down)" if unavailable
                                                       else "still loading after 45 s"),
                  "photo_spot_03_sheet_loaded.png")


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


# ---------------------------------------------------------------- Instagram captures (Italian, metric units)

IG_HOME_LON, IG_HOME_LAT = 11.8742, 46.5508  # Corvara in Badia, the "position" of the phone


def ig_profile():
    """Demo profile for the posts: Dolomites rides, saved places, a garage and weekly recorded outings."""
    import ui_audit_outings as gen
    now = int(time.time() * 1000)
    day = 86_400_000
    today = int(time.time() // 86400)
    prof = demo_profile()

    def stop(name, lat, lon, **kw):
        return {"name": name, "lat": lat, "lon": lon, "kind": "STOP", **kw}

    passi = ROADS["passi"]
    giau = ROADS["giau"]
    shape = gen.decode_latlon(passi["shape"])
    outings, ridden, with_bike, bike_ids, surfaces, notes = [], [], {}, {}, {}, {}
    notes_text = ["Asciutto, poco traffico", "Nuvoloso, strada pulita", "Sole pieno", "Dopo la pioggia, fondo umido",
                  "Partito presto, passi liberi", "Aria fresca in quota", "Giornata perfetta", "Ultima uscita prima della neve"]
    for k, back in enumerate([54, 47, 40, 33, 26, 19, 12, 5]):
        d_ms = (today - back) * day
        ridden.append(d_ms)
        with_bike[str(d_ms)] = "Yamaha Tracer 9"
        bike_ids[str(d_ms)] = "bike-1"
        surfaces[str(d_ms)] = "DAMP" if k == 3 else "DRY"
        notes[str(d_ms)] = notes_text[k]
        outings.append(gen.build_outing(shape, "ig-passi", d_ms, d_ms + 9 * 3_600_000, 0.9 + 0.03 * k, 100 + k))
    gen.share_curves(outings)
    prof["rides"] = [
        {
            "id": "ig-passi", "name": "Giro dei passi", "savedAt": now - 60 * day, "km": passi["km"], "seconds": passi["seconds"],
            "legSeconds": passi["legs"], "routeShape": passi["shape"], "source": "PLANNED", "favourite": True,
            "date": today + 1, "ridden": ridden, "riddenWith": with_bike, "riddenBikeIds": bike_ids,
            "riddenSurface": surfaces, "riddenNotes": notes, "bikeId": "bike-1",
            "stops": [stop("Corvara", 46.5508, 11.8742, time=950), stop("Passo Gardena", 46.5503, 11.8095, pause=10),
                      stop("Passo Sella", 46.5093, 11.7712), stop("Canazei", 46.4772, 11.7699)],
            "version": {"rideId": "ig-passi-id", "number": 1, "note": "", "updatedAt": now - 60 * day},
        },
        {
            "id": "ig-giau", "name": "Passo Giau", "savedAt": now - 20 * day, "km": giau["km"], "seconds": giau["seconds"],
            "legSeconds": giau["legs"], "routeShape": giau["shape"], "source": "PLANNED", "bikeId": "bike-1",
            "stops": [stop("Cortina d'Ampezzo", 46.5369, 12.1357), stop("Passo Giau", 46.4833, 12.0554),
                      stop("Selva di Cadore", 46.4375, 12.0288)],
            "version": {"rideId": "ig-giau-id", "number": 1, "note": "", "updatedAt": now - 20 * day},
        },
    ] + [r for r in prof["rides"] if r["id"] != "demo-stelvio"]
    for r in prof["rides"]:
        if r["id"] == "demo-como":
            r["name"] = "Lago di Como"
        if r["id"] == "demo-langhe":
            r["name"] = "Langhe in weekend"
    prof["places"] = [
        {"id": "p-casa", "name": "Casa", "lat": 46.5508, "lon": 11.8742, "icon": "home"},
        {"id": "p-gardena", "name": "Passo Gardena", "lat": 46.5503, "lon": 11.8095, "icon": "viewpoint"},
        {"id": "p-pordoi", "name": "Passo Pordoi", "lat": 46.4887, "lon": 11.8148, "icon": "viewpoint"},
        {"id": "p-baita", "name": "Baita Cuz", "lat": 46.5601, "lon": 11.8650, "icon": "food"},
    ]
    prof["bikes"] = [{
        "id": "bike-1", "name": "Yamaha Tracer 9", "type": "TOURING", "engine": "OVER_150", "tankLitres": 18.0,
        "kmPerLitre": 18.0, "odometerKm": 12400, "tyres": "Michelin Road 6",
        "maintenanceLog": [{"id": "m-tyres", "task": "TIRES", "odometerKm": 11900, "completedAt": now - 130 * day}],
    }]
    prof["tracks"] = outings
    prof["profile"]["bike"] = "Yamaha Tracer 9"
    prof["settings"].update({"leanStats": True, "ridingTrends": True, "sunsetWarnings": True, "weatherForecast": True,
                             "tourPending": False})
    return prof


def seed_group(dev):
    """nostr.json with a group on "Giro dei passi": the group menu then offers Nearby and Follow from home (they need a group and relays)."""
    social = {"enabled": True, "groups": [{"savedId": "ig-passi", "key": "QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVowMTIzNDU",
                                           "nickname": "Marco", "organizer": True, "joinedAt": int(time.time() * 1000)}]}
    local = os.path.join(dev.out, "nostr.json")
    with open(local, "w", encoding="utf-8") as fh:
        json.dump(social, fh)
    dev.adb("push", local, "/data/local/tmp/rideplan-nostr.json", check=True)
    dev.sh(f"run-as {PKG} cp /data/local/tmp/rideplan-nostr.json files/nostr.json")
    os.remove(local)


def ig_start(dev, tab="map", profile=None, group=False):
    dev.seed(profile or ig_profile())
    if group:
        seed_group(dev)
    dev.adb("emu", "geo", "fix", str(IG_HOME_LON), str(IG_HOME_LAT))
    dev.launch()
    dev.wait_for(T("nav_map"), 60)
    dev.clear_overlays()
    dev.pause(2.0)
    if tab == "map":
        dev.open_map()
        dev.pause(5.0)


def snap(dev, name, wait=1.5):
    dev.pause(wait)
    dev.shot(name)
    try:
        dev.dump(name)
    except RuntimeError:
        pass


def attempt(dev, rep, flow, what, fn):
    """One slide: its failure is a note and a screenshot of where it stopped, and the next slide still runs."""
    try:
        fn()
        return True
    except Exception as e:
        rep.note(flow, f"{what}: {type(e).__name__}: {e}")
        try:
            dev.shot(f"igerr_{what}")
            dev.dump(f"igerr_{what}")
        except Exception:
            pass
        return False


def tap_text(dev, rx, timeout=12, mode="search", count=False):
    return dev.tap_label(rx if hasattr(rx, "search") else re.compile(rx, re.I), timeout, mode=mode, count=count)


def ig_ride(dev, name):
    open_saved_ride(dev, re.compile(name, re.I))


def flow_ig_places(dev, rep):
    f = "ig03"
    ig_start(dev)
    attempt(dev, rep, f, "ig03_1_explore", lambda: snap(dev, "ig03_1_explore", 3.0))

    def add_place():
        dev.to_top()
        tap_text(dev, T("nav_you"), mode="full")
        dev.pause(1.5)
        tap_text(dev, T("places_title"), mode="full")
        dev.pause(1.5)
        snap(dev, "ig03_0_places_page")
        tap_text(dev, T("places_add"), mode="full")
        dev.pause(1.5)
        nodes = dev.dump()
        fields = [n for n in nodes if "EditText" in n.cls]
        if fields:
            dev.tap_node(fields[0], count=False)
            dev.type_text("Passo Sella")
            dev.pause(8.0)
        snap(dev, "ig03_2_add_place")
        dev.back()
        dev.back()
    attempt(dev, rep, f, "ig03_2_add_place", add_place)

    def quick_trip():
        dev.to_top()
        dev.open_map()
        dev.pause(3.0)
        tap_text(dev, re.compile(r"Passo Gardena", re.I), mode="full")
        dev.wait_for(T("ride_go"), 240, enabled=True, interval=3.0)
        snap(dev, "ig03_3_quick_trip", 3.0)
    attempt(dev, rep, f, "ig03_3_quick_trip", quick_trip)


def flow_ig_shortcut(dev, rep):
    f = "ig04"
    ig_start(dev, tab="rides")

    def menu():
        ig_ride(dev, "Passo Giau")
        snap(dev, "ig04_0_page")
        tap_text(dev, T("menu_more"), mode="full")
        dev.pause(1.2)
        snap(dev, "ig04_1_menu")
        tap_text(dev, T("menu_add_home_screen"), mode="full")
        snap(dev, "ig04_2_pin_dialog", 3.5)
    attempt(dev, rep, f, "ig04_1_menu", menu)


def ig_navigate(dev, ride, route_timeout=240):
    """Opens a saved ride on the map, waits for its route and presses Go; ends in navigation."""
    ig_ride(dev, ride)
    tap_text(dev, T("detail_open_map"), mode="full")
    dev.wait_for(T("ride_go"), route_timeout, enabled=True, interval=3.0)
    dev.pause(1.5)
    dev.tap_label(T("ride_go"), 10, count=False, enabled=True)
    dev.pause(3.0)
    try:
        dev.tap_label(T("nav_not_now"), 8, count=False)
    except LookupError:
        pass
    dev.pause(2.0)


def flow_ig_navigation(dev, rep):
    f = "ig05"
    ig_start(dev, tab="rides", group=True)
    if not attempt(dev, rep, f, "ig_nav_start", lambda: ig_navigate(dev, "Giro dei passi")):
        return
    snap(dev, "ig05_0_navigation", 2.0)

    def group():
        tap_text(dev, T("ride_display_menu"), mode="full")  # the Ride Display menu holds the group entry
        dev.pause(1.5)
        snap(dev, "ig05_0b_ride_menu", 0.5)
        tap_text(dev, T("live_menu_label"), mode="search")
        dev.pause(2.0)
        snap(dev, "ig05_1_group_menu")
        tap_text(dev, T("live_options"), mode="full")
        dev.pause(2.0)
        snap(dev, "ig05_1b_group_options", 1.0)
        for k in range(1, 4):
            dev.swipe(dev.w // 2, int(dev.h * 0.80), dev.w // 2, int(dev.h * 0.40))
            snap(dev, f"ig05_2_group_options_scroll{k}", 1.2)
    attempt(dev, rep, f, "ig05_group_menu", group)

    def nearby():
        hit, nodes = dev.scroll_to(T("nearby_switch"), mode="search", tries=5)
        if not hit:
            raise LookupError("nearby row not found")
        snap(dev, "ig07_1_nearby_row", 1.0)
    attempt(dev, rep, f, "ig07_nearby", nearby)

    def follow():
        hit, nodes = dev.scroll_to(T("follow_switch"), mode="search", tries=5)
        if not hit:
            raise LookupError("follow switch not found")
        dev.tap_node(hit, count=False)  # turns "Follow from home" on: the share button appears under it
        dev.pause(1.5)
        hit, nodes = dev.scroll_to(T("follow_share"), mode="search", tries=5)
        if not hit:
            raise LookupError("follow share button not found")
        snap(dev, "ig08_1_follow_row", 1.0)
        dev.tap_node(hit, count=False)
        dev.pause(1.5)
        snap(dev, "ig08_2_follow_dialog", 1.5)
        dev.back()
    attempt(dev, rep, f, "ig08_follow", follow)
    dev.back()  # the options sheet
    dev.pause(1.2)
    dev.back()  # the group menu
    dev.pause(1.5)

    def end_dialog():
        tap_text(dev, T("ride_display_menu"), mode="full")
        dev.pause(1.2)
        tap_text(dev, T("nav_exit"), mode="full")
        snap(dev, "ig13_1_end_dialog", 1.5)
        dev.back()
    attempt(dev, rep, f, "ig13_1_end_dialog", end_dialog)

    def pip():
        dev.key(3)  # HOME: navigation goes to a floating window
        snap(dev, "ig14_1_pip", 4.0)
    attempt(dev, rep, f, "ig14_1_pip", pip)


def settings_sheet(dev, group_key, row_rx, shot, toggle=False):
    dev.to_top()
    nav_settings(dev)
    dev.tap_label(T(group_key), 10, count=False)
    dev.pause(1.5)
    hit, nodes = dev.scroll_to(row_rx, mode="search", tries=8)
    if not hit:
        raise LookupError(f"row not found: {row_rx.pattern[:60]}")
    if toggle:
        def is_on():
            nodes = dev.dump()
            row = find(nodes, row_rx, "search")
            return bool(row and any(n.checked and abs(n.center[1] - row.center[1]) < 120 for n in nodes))
        if not is_on():
            dev.tap_node(hit, count=False)
            dev.pause(1.0)
            if not is_on():
                dev.tap_node(hit, count=False)
                dev.pause(1.0)
    snap(dev, shot, 1.5)


def flow_ig_settings(dev, rep):
    f = "ig_settings"
    ig_start(dev, tab="rides")
    attempt(dev, rep, f, "ig14_2_pip_setting",
            lambda: settings_sheet(dev, "settings_group_riding", re.compile(T("pip_title").pattern + r"|Finestra piccola", re.I), "ig14_2_pip_setting", toggle=True))
    attempt(dev, rep, f, "ig09_2_sunset_setting",
            lambda: settings_sheet(dev, "settings_group_planning", T("sunset_switch"), "ig09_2_sunset_setting"))


def flow_settings_search(dev, rep):
    """The search of Settings (#559): the field, results for a word, and a word that finds nothing."""
    f = "settings_search"
    ig_start(dev, tab="rides")

    def run():
        dev.to_top()
        nav_settings(dev)
        snap(dev, "search_0_settings")
        dev.tap_label(T("settings_search_hint"), 10, count=False)
        dev.pause(0.8)
        dev.type_text("batteria")
        snap(dev, "search_1_results", 1.5)
        for _ in range(8):
            dev.key(67)
        dev.type_text("zzzz")
        snap(dev, "search_2_empty", 1.5)
    attempt(dev, rep, f, "search", run)


def flow_ig_sheet(dev, rep):
    f = "ig09"
    ig_start(dev, tab="rides")

    def sheet():
        ig_ride(dev, "Giro dei passi")
        tap_text(dev, T("sheet_title"), mode="full")
        dev.pause(2.5)
        hit, nodes = dev.scroll_to(T("know_row"), tries=6)
        snap(dev, "ig09_0_sheet")
        if hit:
            dev.tap_node(hit, count=False)
            dev.pause(1.2)
            dev.swipe(dev.w // 2, int(dev.h * 0.7), dev.w // 2, int(dev.h * 0.5))
        snap(dev, "ig09_1_sheet_sunset", 1.5)
    attempt(dev, rep, f, "ig09_1_sheet_sunset", sheet)

    def fuel():
        dev.back()  # the ride detail
        dev.pause(1.0)
        dev.to_top()
        ig_ride(dev, "Giro dei passi")
        tap_text(dev, T("detail_open_map"), mode="full")
        dev.wait_for(T("ride_go"), 240, enabled=True, interval=3.0)
        dev.pause(1.5)
        tap_text(dev, T("ride_options_row"), mode="search")
        dev.pause(2.0)
        snap(dev, "ig12_0_options", 1.0)
        tap_text(dev, T("ride_fuel_tolls"), mode="search")
        dev.pause(4.0)
        snap(dev, "ig12_1_fuel", 1.0)
        dev.swipe(dev.w // 2, int(dev.h * 0.80), dev.w // 2, int(dev.h * 0.40))
        snap(dev, "ig12_2_fuel_scrolled", 1.0)
    attempt(dev, rep, f, "ig12_fuel", fuel)


OUTING_ROW = re.compile(r"\b20\d\d \u00b7 ")


def open_outing(dev):
    """You > Diario delle uscite > the newest outing: lands on its outing page."""
    dev.to_top()
    tap_text(dev, T("nav_you"), mode="full")
    dev.pause(1.5)
    hit, nodes = dev.scroll_to(T("log_title"), mode="search", tries=6)
    if not hit:
        raise LookupError("log row not found")
    dev.tap_node(hit, count=False)
    dev.pause(2.0)
    snap(dev, "ig10_0_history_list", 0.5)
    tap_text(dev, re.compile("Giro dei passi", re.I), mode="search")
    dev.pause(3.0)


def open_first_curve(dev, shot_lean=None, shot_list=None, index=0):
    """Outing page > Curve e piega > all curves > the first curve; lands on its detail."""
    tap_text(dev, T("lean_title"), mode="search")
    dev.pause(2.0)
    if shot_lean:
        snap(dev, shot_lean, 1.0)
    hit, nodes = dev.scroll_to(T("lean_all_curves"), mode="search", tries=8)
    if hit:
        dev.tap_node(hit, count=False)
        dev.pause(2.0)
    if shot_list:
        snap(dev, shot_list, 1.0)
    row = find_all(dev.dump(), re.compile(r"\u00b0"), "search")
    if not row:
        raise LookupError("no curve row")
    dev.tap_node(row[min(index, len(row) - 1)], count=False)
    dev.pause(2.5)


def flow_ig_outings(dev, rep):
    f = "ig10"
    ig_start(dev, tab="rides")

    def list_and_outing():
        open_outing(dev)
        snap(dev, "ig10_1_outing_map", 2.0)
        dev.swipe(dev.w // 2, int(dev.h * 0.75), dev.w // 2, int(dev.h * 0.35))
        snap(dev, "ig10_1b_outing_scrolled", 1.0)
        hit, nodes = dev.scroll_to(T("outing_replay_title"), mode="search", tries=4)
        if not hit:
            raise LookupError("replay row not found")
        dev.tap_node(hit, count=False)
        dev.pause(2.5)
        snap(dev, "ig10_2_replay", 1.0)
        hit = find(dev.dump(), T("outing_replay_play"))
        if hit:
            dev.tap_node(hit, count=False)
            dev.pause(5.0)
            snap(dev, "ig10_2b_replay_playing", 0.5)
        for k in range(1, 5):
            dev.swipe(dev.w // 2, int(dev.h * 0.75), dev.w // 2, int(dev.h * 0.35))
            snap(dev, f"ig13_2_outing_scroll{k}", 1.0)
    attempt(dev, rep, f, "ig10_outing", list_and_outing)

    def compare():
        hit, nodes = dev.scroll_to(T("compare_title"), mode="search", tries=8)
        if not hit:
            raise LookupError("compare row not found")
        dev.tap_node(hit, count=False)
        dev.pause(2.0)
        snap(dev, "ig11_0_compare_pick")
        chip = find(dev.dump(), re.compile(r"^\d{1,2} \w{3} 20\d\d$"), "search")
        if not chip:
            raise LookupError("no date chip")
        dev.tap_node(chip, count=False)
        dev.pause(3.0)
        snap(dev, "ig11_1_compare", 1.5)
        dev.swipe(dev.w // 2, int(dev.h * 0.75), dev.w // 2, int(dev.h * 0.35))
        snap(dev, "ig11_1b_compare_scrolled", 1.0)
    attempt(dev, rep, f, "ig11_compare", compare)

    def curve():
        dev.back()
        dev.pause(1.5)
        open_first_curve(dev, shot_lean="ig11_2_lean")
        snap(dev, "ig11_2_curve")
        for k in range(1, 4):
            dev.swipe(dev.w // 2, int(dev.h * 0.75), dev.w // 2, int(dev.h * 0.3))
            snap(dev, f"ig11_2_curve_scroll{k}", 1.0)
    attempt(dev, rep, f, "ig11_curve", curve)


def flow_ig_history(dev, rep):
    """ig21: a ride's "Done N times" sheet opens an outing and the comparison of the ride's outings."""
    f = "ig21"
    ig_start(dev, tab="rides")
    done = re.compile(r"(Fatto|Done|Erledigt|Hecho|Fait)\D{0,3}8\b|8 (volte|times|Mal|veces|fois)", re.I)

    def sheet():
        ig_ride(dev, "Giro dei passi")
        hit, nodes = dev.scroll_to(done, mode="search", tries=8)
        if not hit:
            raise LookupError("done row not found")
        dev.tap_node(hit, count=False)
        dev.pause(2.0)
        snap(dev, "ig21_1_history_sheet")
    if not attempt(dev, rep, f, "ig21_sheet", sheet):
        return

    def outing():
        row = find(dev.dump(), re.compile(r"\d{1,2} \w+.*Yamaha Tracer 9"), "search")
        if not row:
            raise LookupError("no outing row")
        dev.tap_node(row, count=False)
        dev.pause(2.5)
        snap(dev, "ig21_2_outing", 2.0)
    attempt(dev, rep, f, "ig21_outing", outing)

    def compare():
        dev.back()
        dev.pause(2.0)
        hit = find(dev.dump(), done, "search")
        if hit:
            dev.tap_node(hit, count=False)
            dev.pause(2.0)
        snap(dev, "ig21_3_sheet_again")
        dev.tap_label(T("compare_page_title"), 12, count=False)
        dev.pause(2.5)
        snap(dev, "ig21_4_compare", 2.0)
    attempt(dev, rep, f, "ig21_compare", compare)


def flow_ig_group(dev, rep):
    """ig15: the group menu with its riders list. The debug build fakes Anna, Luca and Marco (DebugFriends) when
    started with rideplan.fakeFriends, the only way to see riders without a real group."""
    f = "ig15"
    dev.seed(ig_profile())
    dev.adb("emu", "geo", "fix", str(IG_HOME_LON), str(IG_HOME_LAT))
    dev.sh(f"am start -S -n {PKG}/.MainActivity --ez rideplan.fakeFriends true")
    dev.wait_for(T("nav_map"), 60)
    dev.clear_overlays()
    dev.pause(2.0)
    dev.tap_label(T("nav_rides"), 15, count=False)
    dev.pause(1.5)
    if not attempt(dev, rep, f, "ig15_nav_start", lambda: ig_navigate(dev, "Giro dei passi")):
        return

    def group():
        dev.pause(20.0)  # the fake riders spread along the road
        snap(dev, "ig15_0_navigation", 1.0)
        tap_text(dev, T("live_menu_label"), mode="search")
        dev.pause(2.5)
        snap(dev, "ig15_1_group_menu")
        dev.swipe(dev.w // 2, int(dev.h * 0.85), dev.w // 2, int(dev.h * 0.40))
        snap(dev, "ig15_2_group_riders", 1.2)
    attempt(dev, rep, f, "ig15_group", group)


def flow_ig_about(dev, rep):
    f = "ig18"
    ig_start(dev, tab="rides")

    def about():
        dev.to_top()
        nav_settings(dev)
        dev.tap_label(T("info_title"), 10, count=False, mode="search")
        dev.pause(2.0)
        snap(dev, "ig18_1_about")
        dev.swipe(dev.w // 2, int(dev.h * 0.80), dev.w // 2, int(dev.h * 0.35))
        snap(dev, "ig19_1_about_report_row", 1.2)
        hit, nodes = dev.scroll_to(T("info_licences"), mode="search", tries=4)
        if not hit:
            raise LookupError("licences row not found")
        dev.tap_node(hit, count=False)
        dev.pause(2.0)
        snap(dev, "ig18_2_licences")
        dev.swipe(dev.w // 2, int(dev.h * 0.80), dev.w // 2, int(dev.h * 0.30))
        snap(dev, "ig18_3_licences_scrolled", 1.0)
    attempt(dev, rep, f, "ig18_about", about)


def flow_ig_lean(dev, rep):
    f = "ig20"
    ig_start(dev, tab="rides")

    def lean():
        open_outing(dev)
        snap(dev, "ig20_1_outing_lean_road", 2.0)
        open_first_curve(dev, shot_lean="ig20_2_lean_section", shot_list="ig20_3_curves_list")
        snap(dev, "ig20_4_curve_detail")
        dev.swipe(dev.w // 2, int(dev.h * 0.75), dev.w // 2, int(dev.h * 0.3))
        snap(dev, "ig20_5_curve_detail_scrolled", 1.0)
    attempt(dev, rep, f, "ig20_lean", lean)


def flow_ig_trends(dev, rep):
    f = "ig06"
    ig_start(dev, tab="rides")

    def trends():
        dev.to_top()
        tap_text(dev, T("nav_you"), mode="full")
        dev.pause(1.5)
        snap(dev, "ig06_0_you")
        tiles = find(dev.dump(), T("stat_outings"))
        if not tiles:
            raise LookupError("stat tiles not found")
        dev.tap_node(tiles, count=False)
        dev.pause(2.0)
        snap(dev, "ig06_0_stats")
        surface_chip = T("how_all_surfaces", "surface_dry", "surface_damp", "surface_wet", "surface_mixed", "surface_unknown")

        def filter_sheet(name):
            """Open the Bike/Surface sheet from a chip, shoot it and close it again."""
            chip = find(dev.dump(), surface_chip)
            if not chip:
                return
            dev.tap_node(chip, count=False)
            dev.pause(1.2)
            snap(dev, name, 1.0)
            dev.back()
            dev.pause(1.0)

        # Month by month (#593): stacked bars, then the shared filter sheet.
        hit, nodes = dev.scroll_to(T("history_title"), mode="search", tries=8)
        if not hit:
            raise LookupError("month by month row not found")
        dev.tap_node(hit, count=False)
        dev.pause(2.0)
        snap(dev, "ig06_1_months")
        filter_sheet("ig06_1_months_filter")
        dev.swipe(dev.w // 2, int(dev.h * 0.78), dev.w // 2, int(dev.h * 0.3))
        snap(dev, "ig06_1_months_scroll", 1.0)
        dev.back()
        dev.pause(1.5)
        # One "How you ride" row: Technique tab first, then the Lean tab.
        hit, nodes = dev.scroll_to(T("how_title"), mode="search", tries=8)
        if not hit:
            raise LookupError("how you ride row not found")
        dev.tap_node(hit, count=False)
        dev.pause(2.5)
        snap(dev, "ig06_2_how_technique")
        for k in range(1, 4):
            dev.swipe(dev.w // 2, int(dev.h * 0.78), dev.w // 2, int(dev.h * 0.3))
            snap(dev, f"ig06_2_how_technique_scroll{k}", 1.0)
        for _ in range(4):
            dev.swipe(dev.w // 2, int(dev.h * 0.3), dev.w // 2, int(dev.h * 0.85))
        filter_sheet("ig06_2_how_filter")
        tab = find(dev.dump(), T("how_tab_lean"))
        if not tab:
            raise LookupError("lean tab not found")
        dev.tap_node(tab, count=False)
        dev.pause(1.5)
        snap(dev, "ig06_3_how_lean_weeks")
        for k in range(1, 4):
            dev.swipe(dev.w // 2, int(dev.h * 0.78), dev.w // 2, int(dev.h * 0.3))
            snap(dev, f"ig06_3_how_lean_scroll{k}", 1.0)
    attempt(dev, rep, f, "ig06_trends", trends)


def walk_route(points, metres):
    """The point [metres] along a lat/lon polyline."""
    import math
    left = metres
    for (la1, lo1), (la2, lo2) in zip(points, points[1:]):
        dy = (la2 - la1) * 111_320.0
        dx = (lo2 - lo1) * 111_320.0 * math.cos(math.radians(la1))
        d = math.hypot(dx, dy)
        if left <= d:
            k = left / d if d else 0.0
            return la1 + (la2 - la1) * k, lo1 + (lo2 - lo1) * k
        left -= d
    return points[-1]


def flow_ig_crash(dev, rep):
    """The crash alarm: its settings page, then the countdown with "I'm OK". The emulator has no debug trigger, so the
    detector gets what a crash looks like: a fast ride (geo fixes along the route, steady accelerometer), a hard hit,
    then a still phone lying on its side with the bike stopped."""
    import ui_audit_outings as gen
    f = "crash"
    prof = ig_profile()
    prof["settings"]["emergency"] = {"enabled": True, "mode": "SMS_AND_CALL", "countdownS": 60,
                                     "contacts": [{"name": "Anna", "phone": "+393331234567"}, {"name": "Luca", "phone": "+393339876543"}],
                                     "medicalNote": "Gruppo 0+, nessuna allergia"}
    dev.sh("settings put system accelerometer_rotation 0")  # the sensor values below would turn the screen
    dev.sh("settings put system user_rotation 0")
    ig_start(dev, tab="rides", profile=prof)

    def settings():
        dev.to_top()
        nav_settings(dev)
        dev.tap_label(T("settings_group_riding"), 10, count=False)
        dev.pause(1.5)
        hit, nodes = dev.scroll_to(T("emergency_title"), mode="search", tries=8)
        if not hit:
            raise LookupError("crash alert row not found")
        snap(dev, "crash_0_settings_row", 1.0)
        dev.tap_node(hit, count=False)
        dev.pause(2.0)
        snap(dev, "crash_1_settings")
        dev.swipe(dev.w // 2, int(dev.h * 0.80), dev.w // 2, int(dev.h * 0.30))
        snap(dev, "crash_1b_settings_scrolled", 1.0)
    attempt(dev, rep, f, "crash_settings", settings)

    def countdown():
        dev.sh(f"am force-stop {PKG}")
        dev.launch()
        dev.wait_for(T("nav_map"), 60)
        dev.clear_overlays()
        dev.pause(2.0)
        dev.tap_label(T("nav_rides"), 15, count=False)
        dev.pause(1.5)
        ig_navigate(dev, "Giro dei passi")
        pts = gen.decode_latlon(ROADS["passi"]["shape"])
        dev.adb("emu", "sensor", "set", "gyroscope", "0:0:0")
        dev.adb("emu", "sensor", "set", "acceleration", "0:9.81:0")
        along = 200.0
        t_end = time.time() + 30
        while time.time() < t_end:  # riding at about 25 m/s: the detector learns where "up" is
            la, lo = walk_route(pts, along)
            dev.adb("emu", "geo", "fix", f"{lo:.6f}", f"{la:.6f}")
            along += 25.0
            time.sleep(0.8)
        dev.adb("emu", "sensor", "set", "acceleration", "0:35:0")  # the hit
        la, lo = walk_route(pts, along)
        dev.adb("emu", "geo", "fix", f"{lo:.6f}", f"{la:.6f}")
        time.sleep(1.5)
        dev.adb("emu", "sensor", "set", "acceleration", "9.81:0:0")  # lying on its side
        for _ in range(3):  # the bike stopped
            dev.adb("emu", "geo", "fix", f"{lo:.6f}", f"{la:.6f}")
            time.sleep(1.0)
        for _ in range(30):
            if find(dev.dump(), T("emergency_ok")):
                break
            time.sleep(1.5)
        else:
            raise LookupError("the countdown did not appear")
        snap(dev, "crash_2_countdown", 1.5)
        tap_text(dev, T("emergency_ok"), mode="search")
        snap(dev, "crash_3_after_ok", 1.5)
    attempt(dev, rep, f, "crash_countdown", countdown)
    dev.adb("emu", "sensor", "set", "acceleration", "0:9.81:0")


def flow_ig_charts(dev, rep):
    """The trend chart "Andamento nelle uscite" and the "Questa curva in ogni uscita" chart of a curve, over the 8 outings."""
    f = "ig_charts"
    ig_start(dev, tab="rides")

    def trend():
        open_outing(dev)
        tap_text(dev, T("lean_title"), mode="search")
        dev.pause(2.0)
        hit, nodes = dev.scroll_to(T("trends_open"), mode="search", tries=10)
        if not hit:
            raise LookupError("trends row not found")
        snap(dev, "trend_0_row", 1.0)
        dev.tap_node(hit, count=False)
        dev.pause(2.5)
        snap(dev, "trend_1_chart", 1.5)
        for k in range(1, 3):
            dev.swipe(dev.w // 2, int(dev.h * 0.78), dev.w // 2, int(dev.h * 0.3))
            snap(dev, f"trend_2_scroll{k}", 1.0)
    attempt(dev, rep, f, "trend_chart", trend)

    def curve_history():
        dev.to_top()
        open_outing(dev)
        open_first_curve(dev)
        # Only a curve found again in other outings has a history: step through the curves with "Next curve".
        hit = None
        for _ in range(40):
            hit, nodes = dev.scroll_to(T("curve_history_title"), mode="search", tries=2)
            if not hit:
                # The history is in the curve's details: open them.
                det, _n = dev.scroll_to(T("curve_show_details"), mode="search", tries=6)
                if det:
                    dev.tap_node(det, count=False)
                    dev.pause(1.0)
                    hit, nodes = dev.scroll_to(T("curve_history_title"), mode="search", tries=6)
            if hit:
                break
            for _k in range(4):
                dev.swipe(dev.w // 2, int(dev.h * 0.3), dev.w // 2, int(dev.h * 0.85))
            nxt = find(dev.dump(), T("curve_next"))
            if not nxt:
                break
            dev.tap_node(nxt, count=False)
            dev.pause(1.5)
        if not hit:
            raise LookupError("curve history chart not found")
        snap(dev, "curve_history_chart", 1.5)
        dev.swipe(dev.w // 2, int(dev.h * 0.75), dev.w // 2, int(dev.h * 0.45))
        snap(dev, "curve_history_chart_below", 1.0)
    attempt(dev, rep, f, "curve_history", curve_history)


def flow_ig_offline(dev, rep):
    """Offline maps: the downloaded map data page (the road data of the ride just opened, with its size), then
    navigation running with the network switched off (airplane mode)."""
    import ui_audit_outings as gen
    f = "offline"
    ig_start(dev, tab="rides")

    def data_page():
        ig_ride(dev, "Giro dei passi")
        tap_text(dev, T("detail_open_map"), mode="full")
        dev.wait_for(T("ride_go"), 240, enabled=True, interval=3.0)  # the road data of the area is downloaded to calculate the route
        dev.pause(2.0)
        snap(dev, "offline_0_route_ready", 1.0)
        for _ in range(4):  # the route screen, the ride page, then the tabs
            if find(dev.dump(), T("nav_you")):
                break
            dev.back()
            dev.pause(1.5)
        nav_settings(dev)
        dev.tap_label(T("settings_group_maps"), 10, count=False)
        dev.pause(1.5)
        hit, nodes = dev.scroll_to(T("mapdata_title"), mode="search", tries=8)
        if not hit:
            raise LookupError("map data row not found")
        dev.tap_node(hit, count=False)
        dev.pause(2.5)
        snap(dev, "offline_1_mapdata", 1.5)
        dev.swipe(dev.w // 2, int(dev.h * 0.80), dev.w // 2, int(dev.h * 0.35))
        snap(dev, "offline_1b_mapdata_scrolled", 1.0)
    attempt(dev, rep, f, "offline_mapdata", data_page)

    def offline_nav():
        dev.to_top()
        dev.tap_label(T("nav_rides"), 15, count=False)
        dev.pause(1.5)
        ig_navigate(dev, "Giro dei passi")
        snap(dev, "offline_2_online_navigation", 1.0)
        dev.sh("cmd connectivity airplane-mode enable")
        dev.sh("svc wifi disable")
        dev.sh("svc data disable")
        pts = gen.decode_latlon(ROADS["passi"]["shape"])
        along = 100.0
        for _ in range(12):  # keeps riding along the route with no network
            la, lo = walk_route(pts, along)
            dev.adb("emu", "geo", "fix", f"{lo:.6f}", f"{la:.6f}")
            along += 20.0
            time.sleep(1.0)
        snap(dev, "offline_3_navigation_no_network", 1.5)
        for _ in range(12):
            la, lo = walk_route(pts, along)
            dev.adb("emu", "geo", "fix", f"{lo:.6f}", f"{la:.6f}")
            along += 20.0
            time.sleep(1.0)
        snap(dev, "offline_4_navigation_no_network_later", 1.0)
        dev.sh("cmd connectivity airplane-mode disable")
        dev.sh("svc wifi enable")
        dev.sh("svc data enable")
    attempt(dev, rep, f, "offline_nav", offline_nav)


def maintenance_profile():
    """Demo profile for the service logbook: a chain bike with liquid cooling and three entries."""
    prof = demo_profile()
    now = int(time.time() * 1000)
    day = 86_400_000

    def item(job, *actions):
        return {"job": job, "actions": list(actions)}

    prof["bikes"] = [{
        "id": "bike-1", "name": "Yamaha Tracer 9", "type": "TOURING", "engine": "OVER_150", "tankLitres": 18.0,
        "kmPerLitre": 18.0, "odometerKm": 18420, "finalDrive": "CHAIN", "cooling": "LIQUID", "tyres": "Michelin Road 6",
        "maintenanceLog": [
            {"id": "m-service", "odometerKm": 18200, "completedAt": now - 12 * day, "preset": "SERVICE", "doneBy": "SHOP",
             "shopName": "Moto Rossi, Trento", "cost": 285.0, "note": "Olio 10W-40, 3,4 l.",
             "items": [item("OIL", "CHANGED"), item("OIL_FILTER", "CHANGED"), item("AIR_FILTER", "CHANGED"),
                       item("BRAKE_PADS", "CHECKED_PL"), item("BATTERY", "CHECKED_F"), item("SPARK_PLUGS", "CHECKED_PL"),
                       item("COOLANT", "TOPPED_UP")]},
            {"id": "m-chain", "odometerKm": 17950, "completedAt": now - 25 * day, "doneBy": "SELF",
             "items": [item("CHAIN", "GREASED", "TENSIONED")]},
            {"id": "m-tyres", "odometerKm": 15100, "completedAt": now - 90 * day, "preset": "TYRES", "doneBy": "SHOP",
             "shopName": "Gommista", "cost": 340.0, "items": [item("TYRES", "FRONT", "REAR")]},
        ],
    }]
    return prof


def flow_maintenance(dev, rep):
    """The service logbook of a bike: the list, the two-step form with the service preset, saving, the entry."""
    f = "maintenance"
    dev.seed(maintenance_profile())
    dev.launch()
    dev.wait_for(T("nav_you"), 60)
    dev.clear_overlays()
    dev.pause(2.0)

    def open_logbook():
        dev.to_top()
        tap_text(dev, T("nav_you"), mode="full")
        dev.pause(1.5)
        tap_text(dev, T("garage_title"), mode="search")
        dev.pause(1.5)
        tap_text(dev, re.compile("Yamaha Tracer 9", re.I), mode="search")
        dev.pause(1.5)
        snap(dev, "maint_0_bike")
        hit, _ = dev.scroll_to(T("maintenance_log"), mode="search", tries=10)
        if not hit:
            raise LookupError("logbook row not found")
        dev.tap_node(hit, count=False)
        snap(dev, "maint_1_logbook", 2.0)
    attempt(dev, rep, f, "open_logbook", open_logbook)

    def form():
        # The extended button has no text of its own in the dump: it is at the bottom right.
        dev.tap(int(dev.w * 0.72), int(dev.h * 0.925), count=False)
        snap(dev, "maint_2_step1", 2.0)
        tap_text(dev, T("maint_preset_service"), mode="full")
        snap(dev, "maint_3_step1_service", 1.5)
        dev.swipe(dev.w // 2, int(dev.h * 0.72), dev.w // 2, int(dev.h * 0.30))
        snap(dev, "maint_3_step1_service_more", 1.0)
        tap_text(dev, prefix("logbook_next_many"), mode="search")
        snap(dev, "maint_4_step2", 2.0)
        dev.swipe(dev.w // 2, int(dev.h * 0.72), dev.w // 2, int(dev.h * 0.30))
        snap(dev, "maint_4_step2_more", 1.0)
    attempt(dev, rep, f, "form", form)

    def save_and_detail():
        tap_text(dev, T("save"), mode="full")
        snap(dev, "maint_5_saved", 2.0)
        tap_text(dev, T("maint_preset_service"), mode="search")
        snap(dev, "maint_6_detail", 2.0)
    attempt(dev, rep, f, "save_and_detail", save_and_detail)


def flow_ride_updated(dev, rep):
    """A followed ride that got a newer version: the "Updated" badge in the list until "Got it" (#87)."""
    f = "ride_updated"
    prof = demo_profile()
    now = int(time.time() * 1000)
    como = prof["rides"][0]
    como["version"] = {"rideId": "demo-como-id", "number": 2, "note": "", "updatedAt": now - 3_600_000}
    como["update"] = {"from": 1, "to": 2, "note": "Landslide on the lake road, new lunch stop",
                      "at": now - 3_600_000, "added": ["Bellagio"], "replanned": 1}
    dev.seed(prof)
    dev.launch()
    dev.wait_for(T("nav_you"), 60)
    dev.clear_overlays()
    dev.pause(2.0)

    def list_with_badge():
        dev.to_top()
        dev.tap_label(T("nav_rides"), 15, count=False)
        snap(dev, "updated_0_list_badge", 2.0)
        if not find(dev.dump(), T("tag_updated")):
            raise LookupError("Updated badge not found in the list")
    attempt(dev, rep, f, "list_with_badge", list_with_badge)

    def got_it():
        dev.tap_label(re.compile("Lake Como", re.I), 15, mode="search", count=False)
        snap(dev, "updated_1_detail", 2.5)
        hit, _ = dev.scroll_to(T("update_ok"), mode="search", tries=8)
        if not hit:
            raise LookupError("Got it not found")
        dev.tap_node(hit, count=False)
        dev.pause(1.0)
        dev.back()
        snap(dev, "updated_2_list_cleared", 2.0)
        if find(dev.dump(), T("tag_updated")):
            raise LookupError("Updated badge still shown after Got it")
    attempt(dev, rep, f, "got_it", got_it)
def flow_odometer(dev, rep):
    """Rides feed the odometer (#573): the bike's switch under the odometer, and the detection's "Odometer only" option."""
    f = "odometer"
    dev.seed(maintenance_profile())
    dev.launch()
    dev.wait_for(T("nav_you"), 60)
    dev.clear_overlays()
    dev.pause(2.0)

    def bike_switch():
        dev.to_top()
        tap_text(dev, T("nav_you"), mode="full")
        dev.pause(1.5)
        tap_text(dev, T("garage_title"), mode="search")
        dev.pause(1.5)
        tap_text(dev, re.compile("Yamaha Tracer 9", re.I), mode="search")
        dev.pause(1.5)
        hit, _ = dev.scroll_to(T("bike_odometer_from_rides"), mode="search", tries=10, top=700)
        if not hit:
            raise LookupError("odometer switch not found")
        snap(dev, "odometer_1_bike", 1.0)
    attempt(dev, rep, f, "bike_switch", bike_switch)

    def detection_option():
        dev.seed(demo_profile())
        dev.launch()
        dev.wait_for(T("nav_you"), 60)
        dev.clear_overlays()
        dev.pause(2.0)
        nav_settings(dev)
        dev.tap_label(T("settings_group_riding"), 10, count=False)
        dev.pause(1.5)
        # The title is also the switch's description: tap the row's text side, which opens its sheet.
        hit, _ = dev.wait_for(T("auto_ride_title"), 10, "search")
        if not hit:
            raise LookupError("detection row not found")
        dev.tap(int(dev.w * 0.15), (hit.t + hit.b) // 2, count=False)
        dev.pause(1.5)
        snap(dev, "odometer_2_detection_sheet", 1.0)
        hit, _ = dev.scroll_to(T("auto_ride_odometer_only"), mode="search", tries=6, top=500)
        if not hit:
            raise LookupError("odometer only option not found")
        snap(dev, "odometer_3_odometer_only", 1.0)
    attempt(dev, rep, f, "detection_option", detection_option)
def flow_nostr(dev, rep):
    """Unpublishing a ride from Nostr (#97): the Nostr sheet of a published ride, the confirmation, Cancel.
    nostr.json is seeded with a dummy signer key: nothing is signed or sent, the removal is never confirmed."""
    f = "nostr"
    dev.seed(ig_profile())
    pub = "11" * 32
    now_s = int(time.time())
    social = {
        "enabled": True,
        "signer": {"pubkey": pub, "packageName": "com.example.signer"},
        "published": [{"savedId": "ig-passi", "pubkey": pub, "d": "ig-passi-id", "createdAt": now_s - 3 * 86400, "versionNumber": 1,
                       "relays": ["wss://relay.damus.io", "wss://nos.lol"], "eventId": "ab" * 32}],
    }
    local = os.path.join(dev.out, "nostr.json")
    with open(local, "w", encoding="utf-8") as fh:
        json.dump(social, fh)
    dev.adb("push", local, "/data/local/tmp/rideplan-nostr.json", check=True)
    dev.sh(f"run-as {PKG} cp /data/local/tmp/rideplan-nostr.json files/nostr.json")
    os.remove(local)
    dev.launch()
    dev.wait_for(T("nav_map"), 60)
    dev.clear_overlays()
    dev.pause(2.0)

    def sheet():
        open_saved_ride(dev, re.compile("Giro dei passi", re.I))
        hit, _ = dev.scroll_to(re.compile(r"^Nostr$"), tries=10)
        if not hit:
            raise LookupError("Nostr row not found on the ride page")
        dev.tap_node(hit, count=False)
        dev.pause(2.0)
        hit, _ = dev.scroll_to(T("nostr_unpublish"), tries=6)
        if not hit:
            raise LookupError("Remove from Nostr button not found")
        snap(dev, "nostr_1_sheet", 1.0)
    if not attempt(dev, rep, f, "nostr_1_sheet", sheet):
        return

    def confirm():
        tap_text(dev, T("nostr_unpublish"), mode="search")
        snap(dev, "nostr_2_confirm", 1.5)
    attempt(dev, rep, f, "nostr_2_confirm", confirm)

    def cancel():
        tap_text(dev, T("route_cancel"), mode="search")
        snap(dev, "nostr_3_after_cancel", 1.5)
    attempt(dev, rep, f, "nostr_3_after_cancel", cancel)


def flow_nostr_key(dev, rep):
    """The key on this phone (#95): the "Your key" section of the Nostr settings with both options,
    the confirmation to create it, the npub after creating it, and the confirmation to delete it.
    The key is made for real in the emulator's Keystore; nothing is signed or sent."""
    f = "nostr_key"
    dev.seed(ig_profile())
    local = os.path.join(dev.out, "nostr.json")
    with open(local, "w", encoding="utf-8") as fh:
        json.dump({"enabled": True}, fh)
    dev.adb("push", local, "/data/local/tmp/rideplan-nostr.json", check=True)
    dev.sh(f"run-as {PKG} cp /data/local/tmp/rideplan-nostr.json files/nostr.json")
    os.remove(local)
    dev.launch()
    dev.wait_for(T("nav_map"), 60)
    dev.clear_overlays()
    dev.pause(2.0)

    def options():
        nav_settings(dev)
        tap_text(dev, T("settings_group_people"), mode="search")
        dev.pause(1.0)
        hit, _ = dev.scroll_to(T("nostr_title"), tries=8)
        if not hit:
            raise LookupError("Nostr row not found in settings")
        dev.tap_node(hit, count=False)
        dev.pause(1.5)
        hit, _ = dev.scroll_to(T("nostr_local_create"), tries=8)
        if not hit:
            raise LookupError("Create a key on this phone not found")
        snap(dev, "nostr_key_1_options", 1.0)
    if not attempt(dev, rep, f, "nostr_key_1_options", options):
        return

    def confirm_create():
        tap_text(dev, T("nostr_local_create"), mode="search")
        snap(dev, "nostr_key_2_confirm_create", 1.5)
    attempt(dev, rep, f, "nostr_key_2_confirm_create", confirm_create)

    def created():
        tap_text(dev, T("nostr_local_create_confirm"), mode="search")
        dev.pause(2.0)
        hit, _ = dev.scroll_to(T("nostr_local_delete"), tries=6)
        if not hit:
            raise LookupError("Key row with Delete key not found after creating")
        snap(dev, "nostr_key_3_created", 1.0)
    attempt(dev, rep, f, "nostr_key_3_created", created)

    def confirm_delete():
        tap_text(dev, T("nostr_local_delete"), mode="search")
        snap(dev, "nostr_key_4_confirm_delete", 1.5)
    attempt(dev, rep, f, "nostr_key_4_confirm_delete", confirm_delete)

    def cancel():
        tap_text(dev, T("route_cancel"), mode="search")
        snap(dev, "nostr_key_5_after_cancel", 1.0)
    attempt(dev, rep, f, "nostr_key_5_after_cancel", cancel)


def flow_key_backup(dev, rep):
    """Backing up and restoring the Nostr key with a password (#96): the entries under the key, the password step,
    the code, Advanced, the restore steps (damaged text, wrong password, confirmation) and the result.
    The key is made for real in the emulator's Keystore; nothing is sent. The restore uses the NIP-49 spec vector
    (password "nostr"), so it replaces the key just made with the spec key."""
    f = "key_backup"
    vector = "ncryptsec1qgg9947rlpvqu76pj5ecreduf9jxhselq2nae2kghhvd5g7dgjtcxfqtd67p9m0w57lspw8gsq6yphnm8623nsl8xn9j4jdzz84zm3frztj3z7s35vpzmqf6ksu8r89qk5z2zxfmu5gv8th8wclt0h4p"
    dev.seed(ig_profile())
    local = os.path.join(dev.out, "nostr.json")
    with open(local, "w", encoding="utf-8") as fh:
        json.dump({"enabled": True}, fh)
    dev.adb("push", local, "/data/local/tmp/rideplan-nostr.json", check=True)
    dev.sh(f"run-as {PKG} cp /data/local/tmp/rideplan-nostr.json files/nostr.json")
    os.remove(local)
    dev.launch()
    dev.wait_for(T("nav_map"), 60)
    dev.clear_overlays()
    dev.pause(2.0)

    def tap_scrolled(rx, what):
        hit, _ = dev.scroll_to(rx, mode="search", tries=8)
        if not hit:
            raise LookupError(what)
        dev.tap_node(hit, count=False)
        dev.pause(1.5)

    def entries():
        nav_settings(dev)
        tap_text(dev, T("settings_group_people"), mode="search")
        dev.pause(1.0)
        hit, _ = dev.scroll_to(T("nostr_title"), tries=8)
        if not hit:
            raise LookupError("Nostr row not found in settings")
        dev.tap_node(hit, count=False)
        dev.pause(1.5)
        tap_scrolled(T("nostr_local_create"), "Create a key on this phone not found")
        tap_text(dev, T("nostr_local_create_confirm"), mode="search")
        dev.pause(2.0)
        hit, _ = dev.scroll_to(T("key_backup_save"), tries=8)
        if not hit:
            raise LookupError("Save your identity row not found")
        snap(dev, "key_backup_1_entries", 1.0)
    if not attempt(dev, rep, f, "key_backup_1_entries", entries):
        return

    def password():
        tap_scrolled(T("key_backup_save"), "Save your identity row not found")
        dev.tap_label(T("key_password"), 10, count=False)
        dev.type_text("blu-moto-strada-26")
        dev.tap_label(T("key_password_repeat"), 10, count=False)
        dev.type_text("blu-moto-strada-26")
        snap(dev, "key_backup_2_password", 1.0)
    attempt(dev, rep, f, "key_backup_2_password", password)

    def code():
        tap_scrolled(T("key_save_create"), "Create the code button not found")
        hit, _ = dev.wait_for(T("key_code_title"), 120)
        if not hit:
            raise LookupError("code page did not open")
        snap(dev, "key_backup_3_code", 1.0)
        dev.back()
        dev.pause(1.5)
    attempt(dev, rep, f, "key_backup_3_code", code)

    def advanced():
        tap_scrolled(T("key_backup_advanced_text"), "Advanced row not found")
        snap(dev, "key_backup_4_advanced", 1.0)
        dev.back()
        dev.pause(1.5)
    attempt(dev, rep, f, "key_backup_4_advanced", advanced)

    def damaged():
        tap_scrolled(T("key_backup_restore"), "Restore row not found")
        snap(dev, "key_backup_5_restore", 1.0)
        dev.tap_label(T("key_restore_code"), 10, count=False)
        dev.type_text(vector[:-12])
        snap(dev, "key_backup_6_damaged", 1.0)
    attempt(dev, rep, f, "key_backup_6_damaged", damaged)

    def wrong():
        dev.type_text(vector[-12:])
        dev.pause(1.0)
        tap_scrolled(T("key_restore_continue"), "Continue button not found")
        dev.tap_label(T("key_password"), 10, count=False)
        dev.type_text("wrong-password")
        snap(dev, "key_backup_7_password", 1.0)
        tap_scrolled(T("key_restore_open"), "Open the code button not found")
        hit, _ = dev.wait_for(T("key_restore_wrong"), 120)
        if not hit:
            raise LookupError("wrong password message not shown")
        snap(dev, "key_backup_8_wrong", 1.0)
    attempt(dev, rep, f, "key_backup_8_wrong", wrong)

    def confirm():
        dev.tap_label(T("key_restore_wrong"), 10, count=False)
        dev.type_text("nostr")
        # Once the field has text the button reads "Open the code" again, not "Try again".
        tap_scrolled(T("key_restore_open"), "Open the code button not found")
        # Not key_confirm_go: it has the same text as the screen title.
        hit, _ = dev.wait_for(T("key_confirm_check"), 120)
        if not hit:
            raise LookupError("confirmation step not shown")
        dev.pause(6.0)  # the relays are not reachable here: the "no name found" text
        snap(dev, "key_backup_9_confirm", 1.0)
    attempt(dev, rep, f, "key_backup_9_confirm", confirm)

    def done():
        tap_scrolled(T("key_confirm_check"), "Confirmation box not found")
        tap_scrolled(T("key_confirm_go"), "Restore button not found")
        hit, _ = dev.wait_for(prefix("key_restored"), 20, mode="search")
        if not hit:
            raise LookupError("restored notice not shown")
        snap(dev, "key_backup_10_done", 1.0)
    attempt(dev, rep, f, "key_backup_10_done", done)


def flow_nostr_profile(dev, rep):
    """The Nostr profile (#193): the "Your profile" section in the Nostr settings with a link switched on
    (privacy note), and a followed ride whose author's profile is already cached (nothing is sent)."""
    f = "nostr_profile"
    dev.seed(ig_profile())
    pub = "11" * 32
    author = "22" * 32
    social = {
        "enabled": True,
        "signer": {"pubkey": pub, "packageName": "com.example.signer"},
        "profile": {"nickname": "Nico", "bike": "Tuono 660", "instagram": "nico_rides", "shareInstagram": True},
        "followed": [{"savedId": "ig-passi", "kind": 30455, "pubkey": author, "d": "ig-passi-id", "lastVersion": 1,
                      "checkedAt": int(time.time() * 1000)}],
        "authors": [{"pubkey": author, "nickname": "Marta", "bike": "Africa Twin 1100",
                     "links": [{"kind": "instagram", "value": "marta.rides", "url": "https://www.instagram.com/marta.rides"}],
                     "fetchedAt": int(time.time() * 1000)}],
    }
    local = os.path.join(dev.out, "nostr.json")
    with open(local, "w", encoding="utf-8") as fh:
        json.dump(social, fh)
    dev.adb("push", local, "/data/local/tmp/rideplan-nostr.json", check=True)
    dev.sh(f"run-as {PKG} cp /data/local/tmp/rideplan-nostr.json files/nostr.json")
    os.remove(local)
    dev.launch()
    dev.wait_for(T("nav_map"), 60)
    dev.clear_overlays()
    dev.pause(2.0)

    def settings():
        nav_settings(dev)
        tap_text(dev, T("settings_group_people"), mode="search")
        dev.pause(1.0)
        hit, _ = dev.scroll_to(T("nostr_title"), tries=8)
        if not hit:
            raise LookupError("Nostr row not found in settings")
        dev.tap_node(hit, count=False)
        dev.pause(1.5)
        hit, _ = dev.scroll_to(T("nostr_profile_title"), tries=8)
        if not hit:
            raise LookupError("Your profile section not found")
        snap(dev, "nostr_profile_1_settings", 1.0)
        dev.scroll_to(T("nostr_profile_publish"), tries=8)
        snap(dev, "nostr_profile_2_publish", 1.0)
    attempt(dev, rep, f, "nostr_profile_1_settings", settings)

    def author_line():
        dev.launch()
        dev.wait_for(T("nav_map"), 60)
        dev.clear_overlays()
        open_saved_ride(dev, re.compile("Giro dei passi", re.I))
        hit, _ = dev.scroll_to(re.compile(r"^Nostr$"), tries=10)
        if not hit:
            raise LookupError("Nostr row not found on the ride page")
        dev.tap_node(hit, count=False)
        dev.pause(2.5)
        snap(dev, "nostr_profile_3_author", 1.0)
    attempt(dev, rep, f, "nostr_profile_3_author", author_line)


# ---------------------------------------------------------------- main


def flow_rides_sort(dev, rep):
    """The ride list sort sheet with "Done" / "Not done yet" (#576) and the recognise-rides switch (#577)."""
    f = "rides_sort"
    ig_start(dev, tab="rides")

    def sort_sheet():
        dev.to_top()
        dev.tap_label(T("nav_rides"), 15, count=False)
        dev.pause(1.5)
        dev.tap_label(T("rides_sort"), 15, mode="search", count=False)
        snap(dev, "rides_sort_1_sheet", 1.5)
        # The radio of "Done" is the lowest node with that text (the list behind has a chip of the same name).
        hits = find_all(dev.dump(), T("sort_done"))
        if hits:
            dev.tap_node(max(hits, key=lambda n: n.t), count=False)
            dev.pause(1.0)
            snap(dev, "rides_sort_2_done_selected", 1.0)
        dev.back()
        snap(dev, "rides_sort_3_list_done_first", 1.5)

    def recognise_switch():
        dev.to_top()
        nav_settings(dev)
        dev.tap_label(T("settings_group_riding"), 10, count=False)
        dev.pause(1.5)
        hit, _ = dev.scroll_to(T("auto_ride_title"), mode="search", tries=8)
        if not hit:
            raise LookupError("automatic ride detection row not found")
        dev.tap_node(hit, count=False)
        dev.pause(1.5)
        hit, _ = dev.scroll_to(T("auto_ride_recognise"), mode="search", tries=4, top=200, bottom=dev.h - 100)
        snap(dev, "rides_sort_4_recognise_switch", 1.0)
        if not hit:
            raise LookupError("recognise switch not found")

    attempt(dev, rep, f, "rides_sort_sheet", sort_sheet)
    attempt(dev, rep, f, "rides_sort_recognise_switch", recognise_switch)


def flow_rides_select(dev, rep):
    """Long press on a ride starts the selection (#614): count in the top bar, a second ride, the delete question."""
    f = "rides_select"
    ig_start(dev, tab="rides")

    def select():
        dev.to_top()
        dev.tap_label(T("nav_rides"), 15, count=False)
        dev.pause(1.5)
        # Rows are the nodes with the "km" line; long press the first two by their position.
        rows = [n for n in find_all(dev.dump(), re.compile(r"\d.*(km|mi)\b", re.I), mode="search") if n.t > 300]
        if len(rows) < 2:
            raise LookupError("not enough ride rows to select")
        rows.sort(key=lambda n: n.t)
        x, y = rows[0].center
        dev.swipe(x, y, x, y, 900)
        snap(dev, "rides_select_1_first", 1.0)
        x, y = rows[1].center
        dev.tap(x, y, count=False)
        snap(dev, "rides_select_2_two", 1.0)
        dev.tap_label(T("rides_delete_selected"), 15, mode="search", count=False)
        snap(dev, "rides_select_3_confirm", 1.0)
        dev.tap_label(T("route_cancel"), 10, count=False)
        dev.back()
        snap(dev, "rides_select_4_back", 1.0)

    attempt(dev, rep, f, "rides_select", select)


def flow_rides_length(dev, rep):
    """The length filter of the Rides list (#597): the chip and its menu, "Custom…", the active filter with its footer."""
    f = "rides_length"
    prof = ig_profile()
    base = next(r for r in prof["rides"] if r["id"] == "demo-langhe")
    # The list shows its tools from nine rides on: pad the demo list with rides of other lengths.
    for i, (name, km) in enumerate([("Evening loop", 22), ("Coffee run", 38), ("Lake shore", 65), ("Hill road", 85), ("Long weekend", 140)]):
        extra = {k: v for k, v in base.items() if k not in ("ridden", "version")}
        extra.update({"id": f"len-{i}", "name": name, "km": km})
        prof["rides"].append(extra)
    dev.seed(prof)
    dev.launch()
    dev.wait_for(T("nav_map"), 60)
    dev.clear_overlays()
    dev.pause(2.0)
    dev.tap_label(T("nav_rides"), 15, count=False)
    dev.pause(1.5)

    def menu():
        snap(dev, "rides_length_1_chip", 1.0)
        dev.tap_label(T("rides_length_all"), 15, count=False)
        snap(dev, "rides_length_2_menu", 1.0)

    def custom():
        dev.tap_label(T("rides_length_custom"), 15, mode="search", count=False)
        dev.wait_for(T("rides_custom_title"), 10)
        dev.pause(1.0)
        # Full match: "Da"/"A" in search mode would hit "Da fare" above the sheet and close it.
        dev.tap_label(T("rides_custom_from"), 10, count=False)
        # No back() here: the emulator shows no on-screen keyboard, so back would close the sheet.
        dev.type_text("30")
        dev.tap_label(T("rides_custom_to"), 10, count=False)
        dev.type_text("80")
        snap(dev, "rides_length_3_custom", 1.0)

    def active():
        show = re.compile(r"(Show|Mostra|Mostrar|Afficher) \d|\d+ Tou\w* anzeigen", re.I)
        dev.tap_label(show, 10, mode="search", count=False)
        snap(dev, "rides_length_4_active", 1.5)
        hidden = re.compile(r"hidden by the filter|nascost\w+ dal filtro|ausgeblendet|ocult\w+ por el filtro|masqu\w+ par le filtre", re.I)
        hit, _ = dev.scroll_to(hidden, mode="search", tries=6)
        snap(dev, "rides_length_5_footer", 1.0)
        if not hit:
            raise LookupError("hidden-by-filter footer not found")

    def sort_sheet():
        dev.tap_label(T("rides_sort"), 15, mode="search", count=False)
        snap(dev, "rides_length_6_sort_sheet", 1.5)
        dev.back()

    attempt(dev, rep, f, "rides_length_menu", menu)
    attempt(dev, rep, f, "rides_length_custom", custom)
    attempt(dev, rep, f, "rides_length_active", active)
    attempt(dev, rep, f, "rides_length_sort_sheet", sort_sheet)


def flow_rides_length_few(dev, rep):
    """Few rides in two length bands (#597): the length chip shows alone, with no search or sort icons."""
    f = "rides_length_few"
    prof = ig_profile()
    base = next(r for r in prof["rides"] if r["id"] == "demo-langhe")
    prof["rides"] = []
    for i, (name, km) in enumerate([("Evening loop", 22), ("Long weekend", 140), ("Coffee run", 38)]):
        extra = {k: v for k, v in base.items() if k not in ("ridden", "version")}
        extra.update({"id": f"few-{i}", "name": name, "km": km})
        prof["rides"].append(extra)
    dev.seed(prof)
    dev.launch()
    dev.wait_for(T("nav_map"), 60)
    dev.clear_overlays()
    dev.pause(2.0)
    dev.tap_label(T("nav_rides"), 15, count=False)
    dev.pause(1.5)

    def chip():
        snap(dev, "rides_length_few_1_chip", 1.0)
        dev.tap_label(T("rides_length_all"), 15, count=False)
        snap(dev, "rides_length_few_2_menu", 1.0)

    attempt(dev, rep, f, "rides_length_few_chip", chip)


FLOWS = [
    ("first_launch", flow_first_launch),
    ("tour", flow_tour),
    ("main_map", flow_main_map),
    ("plan_ride", flow_plan),
    ("photo_spot", flow_photo_spot),
    ("ride_link", flow_ride_link),
    ("weather", flow_weather),
    ("settings", flow_settings),
    ("showcase", flow_showcase),
    # Instagram captures: Italian, metric units, Dolomites demo data (run with --lang it --only ig)
    ("ig03", flow_ig_places),
    ("ig04", flow_ig_shortcut),
    ("ig05", flow_ig_navigation),
    ("ig_settings", flow_ig_settings),
    ("settings_search", flow_settings_search),
    ("rides_sort", flow_rides_sort),
    ("rides_select", flow_rides_select),
    ("rides_length", flow_rides_length),
    ("rides_length_few", flow_rides_length_few),
    ("maintenance", flow_maintenance),
    ("odometer", flow_odometer),
    ("ride_updated", flow_ride_updated),
    ("nostr", flow_nostr),
    ("nostr_profile", flow_nostr_profile),
    ("nostr_key", flow_nostr_key),
    ("key_backup", flow_key_backup),
    ("ig09", flow_ig_sheet),
    ("ig10", flow_ig_outings),
    ("ig21", flow_ig_history),
    ("ig06", flow_ig_trends),
    ("ig15", flow_ig_group),
    ("ig18", flow_ig_about),
    ("ig20", flow_ig_lean),
    ("crash", flow_ig_crash),
    ("ig_charts", flow_ig_charts),
    ("offline", flow_ig_offline),
]
IG_FLOWS = {"ig03", "ig04", "ig05", "ig_settings", "ig09", "ig10", "ig21", "ig06", "ig15", "ig18", "ig20", "crash", "ig_charts", "offline"}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk-dir", default="android-apks")
    ap.add_argument("--out", default="ui-audit")
    ap.add_argument("--lang", default="en", choices=sorted(LOCALES), help="app language; anything but en also sets metric units")
    ap.add_argument("--only", default="", help="comma separated flow names")
    ap.add_argument("--font-scale", default="", help="system font scale to capture at (e.g. 1.3, 2.0); empty = leave the default")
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
    if args.font_scale:
        dev.sh(f"settings put system font_scale {args.font_scale}")
    only = {x for x in args.only.split(",") if x}
    for name, fn in FLOWS:
        if only and name not in only and not ("ig" in only and name in IG_FLOWS):
            continue
        if not only and name in IG_FLOWS:
            continue  # the Instagram captures are asked for with --only ig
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
              f"- Screen: {dev.w}x{dev.h}, {int(dev.density * 160)} dpi, app language {LANG}, units {'automatic' if LANG == 'en' else 'metric'}, font scale {args.font_scale or '1.0'}",
              "- PASS / FAIL / UNKNOWN: UNKNOWN means the audit could not measure it on the emulator (see Evidence and Notes)."]
    rep.write(os.path.join(out, "report.md"), header, files)
    print(open(os.path.join(out, "report.md"), encoding="utf-8").read())


if __name__ == "__main__":
    sys.exit(main())
