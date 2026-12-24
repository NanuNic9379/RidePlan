#!/usr/bin/env python3
"""End-to-end test of the RidePlan launcher widget on an emulator (#916). Standard library, plus Pillow if present.

It drives the installed app with adb only, against the real launcher: it puts a widget on the home screen, writes
demo profiles and widget set-ups into the app's private files (needs `adb root`, so a google_apis emulator image),
resizes the widget by its launcher handles, taps its buttons, and takes one screenshot per case (cropped to the widget).
At the end it prints a short table: case, size, the texts the widget shows. A button case also says PASS or FAIL.

    python scripts/widget_e2e.py -s emulator-5580 -o widget-e2e-out
    scripts/widget-e2e.sh -s emulator-5580 --only 'action|scenario'

The app must be installed already (any build: debug, or the minified release, which is where #916 shows). Cases:
  size/<preset>/<size>   every WidgetPreset at 2x1, 2x2, 4x1, 4x2, 4x3, 4x4 (the owner's bike, so fuel left is "-")
  scenario/<kind>        the Fuel preset at 4x2 for: no bike, no tank, electric, no consumption, fuel known, reserve,
                         inside and after the 2-minute Undo window
  option/<name>          theme light/dark, hidden figures, fuel buttons off, place names hidden
  action/<name>          taps "Filled up", "Undo" and "Station" on the real widget and checks what changed
Use --sizes 4x2,2x2 to cut the size sweep, --only REGEX to run some cases, --slow to also wait out the Undo window.
"""
import argparse
import json
import os
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

PKG = "io.github.nanunic9379.rideplan"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CONFIG_KT = os.path.join(ROOT, "shared/src/commonMain/kotlin/io/github/nanunic9379/rideplan/widget/WidgetConfig.kt")
os.environ["MSYS_NO_PATHCONV"] = "1"  # Git Bash must not rewrite /data/... arguments
SERIAL = ""
OUT = "widget-e2e-out"

# Launcher grid of the 1080x2400 Pixel emulator: a widget of N columns is N*COL-PAD wide, of N rows N*ROW-PAD tall.
COL, ROW, PAD = 247, 315, 42
SIZES = {"2x1": (2, 1), "2x2": (2, 2), "4x1": (4, 1), "4x2": (4, 2), "4x3": (4, 3), "4x4": (4, 4)}


# ---------------------------------------------------------------- adb
def adb(*args, check=True, text=True, timeout=120):
    r = subprocess.run(["adb", "-s", SERIAL, *args], capture_output=True, text=text, timeout=timeout)
    if check and r.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)}: {r.stderr.strip() or r.stdout.strip()}")
    return r.stdout


def sh(cmd, **kw):
    return adb("shell", cmd, **kw)


def tap(x, y):
    sh(f"input tap {int(x)} {int(y)}")


def hold(x, y, ms=1000):
    sh(f"input swipe {int(x)} {int(y)} {int(x)} {int(y)} {ms}")


def drag(x1, y1, x2, y2, hold_s=1.3):
    """Press, wait, move in three steps along the line, release: what the launcher needs to start a drag."""
    sx = (x2 > x1) - (x2 < x1)
    sy = (y2 > y1) - (y2 < y1)
    mx, my = (x1 + x2) // 2, (y1 + y2) // 2
    sh(f"input motionevent DOWN {x1} {y1}; sleep {hold_s}; input motionevent MOVE {x1 + sx * 30} {y1 + sy * 30}; sleep 0.3; "
       f"input motionevent MOVE {mx} {my}; sleep 0.3; input motionevent MOVE {x2} {y2}; sleep 0.8; input motionevent UP {x2} {y2}")
    time.sleep(1.2)


def home():
    sh("input keyevent KEYCODE_HOME")
    time.sleep(1.2)


# ---------------------------------------------------------------- ui dump
class Node:
    def __init__(self, el):
        a = el.attrib
        self.text, self.desc, self.pkg, self.cls, self.rid = a.get("text", ""), a.get("content-desc", ""), a.get("package", ""), a.get("class", ""), a.get("resource-id", "")
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", a.get("bounds", "[0,0][0,0]"))
        self.x1, self.y1, self.x2, self.y2 = map(int, m.groups())
        self.el = el

    @property
    def center(self):
        return (self.x1 + self.x2) // 2, (self.y1 + self.y2) // 2


def dump():
    for _ in range(4):
        raw = adb("exec-out", "uiautomator", "dump", "/dev/tty", check=False)
        end = raw.find("</hierarchy>")
        if end > 0:
            root = ET.fromstring(raw[raw.find("<?xml"):end + len("</hierarchy>")])
            return [Node(e) for e in root.iter("node")], root
        time.sleep(1)
    return [], None


def find(nodes, text=None, desc=None, rid=None, pkg=None):
    for n in nodes:
        if text is not None and n.text != text:
            continue
        if desc is not None and n.desc != desc:
            continue
        if rid is not None and not n.rid.endswith(rid):
            continue
        if pkg is not None and n.pkg != pkg:
            continue
        return n
    return None


def widget_host(nodes):
    for n in nodes:
        if n.cls.endswith("AppWidgetHostView") and n.desc == "RidePlan":
            return n
    return None


def widget_texts(nodes, host):
    if host is None:
        return []
    return [n.text for n in nodes if n.pkg == PKG and n.text and host.x1 <= n.x1 and n.x2 <= host.x2 and host.y1 <= n.y1 and n.y2 <= host.y2]


def top_activity():
    out = sh("dumpsys activity activities | grep topResumedActivity", check=False)
    m = re.search(r"u0 (\S+)", out)
    return m.group(1) if m else ""


# ---------------------------------------------------------------- app data (needs adb root)
def now_ms():
    return int(sh("date +%s").strip()) * 1000


def push_private(local, name, kind="files"):
    adb("push", local, "/data/local/tmp/_e2e")
    uid = sh(f"stat -c %u /data/data/{PKG}").strip()
    dest = f"/data/data/{PKG}/{kind}/{name}"
    sh(f"mkdir -p /data/data/{PKG}/{kind}; cp /data/local/tmp/_e2e {dest}; chown {uid}:{uid} {dest}; chmod 660 {dest}; restorecon {dest}; rm -f {dest}.bak {dest}.new")


def write_profile(data):
    with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf8") as f:
        json.dump(data, f)
    push_private(f.name, "profile.json")
    os.unlink(f.name)


def read_prefs():
    raw = adb("exec-out", "cat", f"/data/data/{PKG}/shared_prefs/home_widgets.xml", check=False)
    try:
        return ET.fromstring(raw[raw.find("<map"):])
    except ET.ParseError:
        return ET.Element("map")


def write_prefs(root):
    with tempfile.NamedTemporaryFile("w", suffix=".xml", delete=False, encoding="utf8") as f:
        f.write(ET.tostring(root, encoding="unicode"))
    push_private(f.name, "home_widgets.xml", kind="shared_prefs")
    os.unlink(f.name)


def set_pref(root, name, value, kind="string"):
    for e in list(root):
        if e.get("name") == name:
            root.remove(e)
    if value is None:
        return
    e = ET.SubElement(root, kind, {"name": name})
    if kind == "string":
        e.text = value
    else:
        e.set("value", value)


# Slots and presets are read from the app's own source, so a new preset is picked up without touching this script.
def parse_presets():
    src = open(CONFIG_KT, encoding="utf8").read()
    slots = {m.group(1): m.group(2) for m in re.finditer(r"^\s+([A-Z_0-9]+)\(\"([a-z_0-9]+)\", WidgetSlotGroup", src, re.M)}
    max_slots = int(re.search(r"const val WIDGET_MAX_SLOTS = (\d+)", src).group(1))
    presets = {}
    for m in re.finditer(r"^\s+([A-Z_]+)\(\"([a-z_]+)\", (listOf\(([^)]*)\)|List\(WIDGET_MAX_SLOTS\) \{ WidgetSlot\.([A-Z_]+) \}), WidgetTap\.([A-Z_]+)\)", src, re.M):
        if m.group(4) is not None:
            ids = [slots[s.strip().split(".")[1]] for s in m.group(4).split(",") if s.strip()]
        else:
            ids = [slots[m.group(5)]] * max_slots
        presets[m.group(2)] = (ids, {"START_RIDE": "start", "NEXT_RIDE": "next_ride", "GARAGE": "garage", "OPEN_APP": "app"}[m.group(6)])
    return presets


def make_config(preset, presets, theme="wallpaper", hide=False, fuel_buttons=None, hide_place_names=False):
    slots, tap_id = presets[preset]
    return json.dumps({"version": 2, "preset": preset, "slots": slots, "tap": tap_id, "hideSensitive": hide, "theme": theme,
                       "hidePlaceNames": hide_place_names, "fuelButtons": (preset == "fuel") if fuel_buttons is None else fuel_buttons})


# ---------------------------------------------------------------- demo profiles
def bike(**kw):
    b = {"id": "b1", "name": "Moto Guzzi V7", "tankLitres": 21.0, "kmPerLitre": 20.0, "odometerKm": 18069}
    b.update(kw)
    return {k: v for k, v in b.items() if v is not None}


def profile(kind, now):
    day = 86_400_000
    today = now // day
    data = {"profile": {"id": "p1", "name": "Demo", "createdAt": now - 400 * day, "welcomed": True}, "settings": {"widgetSummary": True},
            "defaultBikeId": "b1", "bikes": [bike()],
            "places": [{"id": f"pl{i}", "name": n, "lat": la, "lon": lo} for i, (n, la, lo) in enumerate([("Home", 45.85, 9.39), ("Lecco", 45.856, 9.397), ("Dolomites", 46.54, 12.13)])],
            "rides": [
                {"id": "r1", "name": "Lake loop", "savedAt": now - 5 * day, "km": 120.0, "source": "demo", "ridden": [now - day, now - 3 * day], "stops": [{"name": "A", "lat": 45.85, "lon": 9.39}]},
                {"id": "r2", "name": "Dolomites weekend", "savedAt": now - 2 * day, "km": 380.0, "source": "demo", "date": int(today + 2), "stops": [{"name": "A", "lat": 45.856, "lon": 9.397}, {"name": "B", "lat": 46.54, "lon": 12.13}]},
            ]}
    odo = 18069
    known = dict(odometerFromRides=True, lastRefuelKm=odo - 100, lastRefuelAt=now - 2 * day, litresAfterRefuel=21.0)
    if kind == "owner":      # the report: tank and odometer known, no odometer from rides, so no estimate
        pass
    elif kind == "nobike":
        data["bikes"], data["defaultBikeId"] = [], None
    elif kind == "notank":
        data["bikes"] = [bike(tankLitres=None, kmPerLitre=None)]
    elif kind == "electric":
        data["bikes"] = [bike(name="E-scooter", engine="ELECTRIC", tankLitres=None, kmPerLitre=None, electricRangeKm=150.0)]
    elif kind == "noconsumption":
        data["bikes"] = [bike(kmPerLitre=None, **known)]
    elif kind == "known":
        data["bikes"] = [bike(**known)]
    elif kind == "reserve":
        data["bikes"] = [bike(**{**known, "lastRefuelKm": odo - 360})]
    elif kind in ("undo-open", "undo-expired"):
        age = 30_000 if kind == "undo-open" else 5 * 60_000
        now = now_ms()  # the Undo window is 2 minutes: age it from this render, not from the start of the run
        data["bikes"] = [bike(**{**known, "lastRefuelAt": now - age, "lastRefuelKm": odo - 100, "previousRefuel": {"km": odo - 400, "at": now - 5 * day, "litres": 21.0}})]
    else:
        raise ValueError(kind)
    return data


# ---------------------------------------------------------------- widget on the launcher
def widget_ids():
    out = sh("dumpsys appwidget", check=False)
    ids = []
    for m in re.finditer(r"\[\d+\] id=(\d+)\n\s+host=.*\n\s+provider=.*RidePlanWidgetReceiver", out):
        ids.append(int(m.group(1)))
    return ids


def place_widget(presets):
    home()
    hold(540, 1250, 1000)
    time.sleep(1.2)
    nodes, _ = dump()
    n = find(nodes, text="Widgets")
    if not n:
        raise RuntimeError("the launcher has no Widgets entry on a long press")
    tap(*n.center)
    time.sleep(2)
    for _ in range(8):
        nodes, _ = dump()
        n = find(nodes, text="RidePlan", rid="app_title")
        if n:
            break
        sh("input swipe 540 1800 540 600 300")
        time.sleep(1)
    else:
        raise RuntimeError("RidePlan is not in the widget list")
    tap(*n.center)
    time.sleep(2)
    nodes, _ = dump()
    prev = find(nodes, rid="widget_preview")
    if not prev:
        raise RuntimeError("no widget preview to drag")
    drag(*prev.center, 250, 675)
    for _ in range(10):
        if "WidgetConfigActivity" in top_activity():
            break
        time.sleep(1)
    else:
        raise RuntimeError("the set-up of the widget did not open")
    time.sleep(1.5)
    nodes, _ = dump()
    tap(*find(nodes, text="Fuel").center)
    for _ in range(6):
        time.sleep(1.2)
        nodes, _ = dump()
        if "WidgetConfigActivity" not in top_activity():
            break
        buttons = [n for n in nodes if n.text in ("Next", "Done", "Add widget", "Save", "Finish") and n.y1 > 2000]
        if buttons:
            tap(*buttons[-1].center)
    time.sleep(2)


def host_bounds():
    nodes, _ = dump()
    return widget_host(nodes)


def set_size(cols, rows):
    """Resizes the widget with the launcher's own handles until it covers cols x rows cells; returns the host and the cells reached."""
    host, got = None, None
    for _ in range(7):
        host = host_bounds()
        if host is None:
            return None, None
        cur_c, cur_r = round((host.x2 - host.x1 + PAD) / COL), round((host.y2 - host.y1 + PAD) / ROW)
        got = (cur_c, cur_r)
        if got == (cols, rows):
            break
        hold(*host.center, 900)
        time.sleep(0.8)
        mid_y, mid_x = (host.y1 + host.y2) // 2, (host.x1 + host.x2) // 2
        if cur_c != cols:
            delta = (cols - cur_c) * COL
            if delta < 0 or host.x2 + 4 + delta <= 1030:
                drag(host.x2 + 4, mid_y, host.x2 + 4 + delta, mid_y, 0.5)
            else:  # no room on the right: grow to the left
                drag(host.x1 - 4, mid_y, host.x1 - 4 - delta, mid_y, 0.5)
        else:
            drag(mid_x, host.y2 + 4, mid_x, host.y2 + 4 + (rows - cur_r) * ROW, 0.5)
        sh("input keyevent KEYCODE_BACK")
        time.sleep(1.2)
    return host, got


# ---------------------------------------------------------------- scenarios and capture
def render(wid, profile_data=None, config=None):
    """Stops the app, writes the data it reads, lets the app compute the summary, then draws the widget."""
    sh(f"am force-stop {PKG}")
    prefs = read_prefs()
    if config is not None:
        set_pref(prefs, f"config_{wid}", config)
    if profile_data is not None:
        write_profile(profile_data)
        set_pref(prefs, "summary", None)  # forces a new summary
        set_pref(prefs, "summary_allowed", "true", "boolean")
    write_prefs(prefs)
    if profile_data is not None:
        sh(f"am start -n {PKG}/.MainActivity")
        time.sleep(9)  # the app saves the summary a few seconds after it opens the profile
        home()
    sh(f"am broadcast -a android.appwidget.action.APPWIDGET_UPDATE --eia appWidgetIds {wid} -n {PKG}/.widget.RidePlanWidgetReceiver")
    time.sleep(3.5)


RESULTS = []


def screenshot(name, host):
    path = os.path.join(OUT, re.sub(r"[^A-Za-z0-9_.-]+", "_", name) + ".png")
    png = adb("exec-out", "screencap", "-p", text=False)
    try:
        import io
        from PIL import Image
        img = Image.open(io.BytesIO(png))
        if host is not None:
            img = img.crop((max(host.x1 - 12, 0), max(host.y1 - 12, 0), min(host.x2 + 12, img.width), min(host.y2 + 12, img.height)))
        img.save(path)
    except Exception:
        with open(path, "wb") as f:
            f.write(png)
    return path


def capture(name, size="", verdict=None, note=""):
    for _ in range(4):  # the launcher may still be drawing the widget
        nodes, _ = dump()
        host = widget_host(nodes)
        texts = widget_texts(nodes, host)
        if texts:
            break
        time.sleep(3)
    shot = screenshot(name, host)
    RESULTS.append({"case": name, "size": size, "texts": texts, "verdict": verdict, "note": note, "shot": os.path.basename(shot)})
    return texts


def want(name):
    return ARGS.only is None or re.search(ARGS.only, name)


def value_after(texts, label):
    return texts[texts.index(label) + 1] if label in texts and texts.index(label) + 1 < len(texts) else None


def glance_errors():
    out = sh("logcat -d -s GlanceAppWidget:E AndroidRuntime:E", check=False)
    lines = [ln for ln in out.splitlines() if "Exception" in ln or "execution failed" in ln]
    return lines[0].split(": ", 1)[-1][:110] if lines else ""


def press(wid, label):
    """Taps a button of the widget by its text; returns False when it is not there."""
    nodes, _ = dump()
    host = widget_host(nodes)
    n = next((n for n in nodes if n.text == label and host and host.x1 <= n.x1 and n.x2 <= host.x2 and host.y1 <= n.y1 and n.y2 <= host.y2), None)
    sh("logcat -c")
    if n is None:
        return False
    tap(*n.center)
    time.sleep(5)
    return True


# ---------------------------------------------------------------- main
def main():
    global SERIAL, OUT, ARGS
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("-s", "--serial", required=True, help="adb serial, e.g. emulator-5580 (never touch another agent's emulator)")
    ap.add_argument("-o", "--out", default="widget-e2e-out")
    ap.add_argument("--sizes", default=",".join(SIZES), help="comma list of: " + ",".join(SIZES))
    ap.add_argument("--only", help="regex on the case names")
    ap.add_argument("--slow", action="store_true", help="also wait 2 minutes for the Undo button to go")
    ARGS = ap.parse_args()
    SERIAL, OUT = ARGS.serial, ARGS.out
    os.makedirs(OUT, exist_ok=True)
    presets = parse_presets()
    sizes = [s for s in ARGS.sizes.split(",") if s in SIZES]

    adb("root", check=False)
    adb("wait-for-device")
    time.sleep(2)
    if f"package:{PKG}" not in sh(f"pm list packages {PKG}"):
        sys.exit(f"{PKG} is not installed on {SERIAL}")
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", check=False)
    now = now_ms()
    ids = widget_ids()
    if not ids:
        render(0, profile("owner", now))  # the profile must exist before the set-up opens
        place_widget(presets)
        ids = widget_ids()
    if not ids:
        sys.exit("no RidePlan widget on the home screen: placing it failed")
    wid = ids[0]
    print(f"widget id {wid}; presets {','.join(presets)}")

    # 1. every preset at every size, with the owner's bike
    if any(want(f"size/{p}/{s}") for p in presets for s in sizes):
        render(wid, profile("owner", now), make_config("fuel", presets))
        # A resize through the launcher handles is the slow step, a new set-up is not: one resize per size, then every preset.
        for s in sizes:
            if not any(want(f"size/{p}/{s}") for p in presets):
                continue
            host, got = set_size(*SIZES[s])
            for preset in presets:
                if not want(f"size/{preset}/{s}"):
                    continue
                render(wid, None, make_config(preset, presets))
                capture(f"size/{preset}/{s}", s, note="" if got == SIZES[s] else (f"launcher gave {got[0]}x{got[1]}" if got else "no widget"))
    set_size(*SIZES["4x2"])

    # 2. fuel situations
    for kind in ("owner", "nobike", "notank", "electric", "noconsumption", "known", "reserve", "undo-open", "undo-expired"):
        if want(f"scenario/{kind}"):
            render(wid, profile(kind, now), make_config("fuel", presets))
            capture(f"scenario/{kind}", "4x2")

    # 3. set-up options of the widget
    options = {"theme-light": dict(theme="light"), "theme-dark": dict(theme="dark"), "hidden-figures": dict(hide=True), "buttons-off": dict(fuel_buttons=False)}
    for name, opts in options.items():
        if want(f"option/{name}"):
            render(wid, profile("known", now), make_config("fuel", presets, **opts))
            capture(f"option/{name}", "4x2")
    if want("option/place-names-hidden"):
        render(wid, profile("known", now), make_config("places", presets, hide_place_names=True))
        capture("option/place-names-hidden", "4x2")

    # 4. the buttons, on the real widget
    if want("action/filled-up"):
        render(wid, profile("known", now), make_config("fuel", presets))
        before = capture("action/filled-up/before", "4x2")
        ok = press(wid, "Filled up")
        texts = capture("action/filled-up/after", "4x2")
        err = glance_errors()
        good = ok and ("Filled up today" in texts or value_after(texts, "Last refuel") == "Today") and "Undo" in texts and not err
        RESULTS[-1].update(verdict="PASS" if good else "FAIL", note=err or ("" if ok else "button not found"))
        if want("action/undo"):
            ok = press(wid, "Undo")
            texts = capture("action/undo/after", "4x2")
            err = glance_errors()
            good = ok and "Filled up" in texts and value_after(texts, "Last refuel") == value_after(before, "Last refuel") and not err
            RESULTS[-1].update(verdict="PASS" if good else "FAIL", note=err or ("" if ok else "Undo not found"))
    if want("action/undo-expired"):
        render(wid, profile("undo-expired", now), make_config("fuel", presets))
        texts = capture("action/undo-expired", "4x2")
        RESULTS[-1].update(verdict="PASS" if "Undo" not in texts and "Filled up" in texts else "FAIL")
    if want("action/station"):
        render(wid, profile("reserve", now), make_config("fuel", presets))
        capture("action/station/before", "4x2")
        ok = press(wid, "Station")
        top = top_activity()
        shot = screenshot("action_station_after", None)
        RESULTS.append({"case": "action/station/after", "size": "4x2", "texts": [top], "verdict": "PASS" if ok and PKG in top else "FAIL", "note": "" if ok else "button not found", "shot": os.path.basename(shot)})
        home()
    if ARGS.slow and want("action/undo-window"):
        render(wid, profile("known", now), make_config("fuel", presets))
        press(wid, "Filled up")
        time.sleep(135)
        texts = capture("action/undo-window-over", "4x2")
        RESULTS[-1].update(verdict="PASS" if "Undo" not in texts and "Filled up" in texts else "FAIL", note="WorkManager redraw after the Undo window")

    # report
    with open(os.path.join(OUT, "summary.json"), "w", encoding="utf8") as f:
        json.dump(RESULTS, f, indent=1)
    print(f"\n{len(RESULTS)} cases, screenshots in {OUT}/")
    for r in RESULTS:
        t = " | ".join(r["texts"])
        t = t if len(t) <= 150 else t[:147] + "..."
        print(f"{r['verdict'] or '    ':4} {r['case']:<30} {r['size']:<4} {t}{('  <- ' + r['note']) if r['note'] else ''}")
    fails = [r for r in RESULTS if r["verdict"] == "FAIL"]
    print(f"\n{'FAILED: ' + ', '.join(r['case'] for r in fails) if fails else 'all checked cases passed'}")
    sys.exit(1 if fails else 0)


if __name__ == "__main__":
    main()
