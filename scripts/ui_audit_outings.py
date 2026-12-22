"""Synthetic recorded outings for the UI audit demo profile (standard library only).

An outing is built on a real road (the shape of a seeded ride) with a speed profile that slows into
bends, and its curves are found with the same rule the app uses to judge them
(LeanPlausibility.trackLean), so the app shows them as they are instead of dropping them. The
result is the JSON of an OutingTrack, as the profile file stores it. Nothing here is real data: no
person rode these outings.
"""
import math
import random

G = 9.81
MIN_CURVE_MAX = 10.0
CHART_MARGIN_S = 2
CHART_HZ = 5


# ---------------------------------------------------------------- the app's compact text (TrackCodec)

def _put(sb, value):
    v = ~(value << 1) if value < 0 else value << 1
    while v >= 0x20:
        sb.append(chr((0x20 | (v & 0x1F)) + 63))
        v >>= 5
    sb.append(chr(v + 63))


def encode_ints(values):
    sb, last = [], 0
    for v in values:
        _put(sb, v - last)
        last = v
    return "".join(sb)


def decode_latlon(text):
    vals, shift, result = [], 0, 0
    for c in text:
        b = ord(c) - 63
        if b < 0:
            break
        result |= (b & 0x1F) << shift
        shift += 5
        if b < 0x20:
            vals.append(~(result >> 1) if result & 1 else result >> 1)
            shift = result = 0
    out, la, lo = [], 0, 0
    for i in range(len(vals) // 2):
        la += vals[2 * i]
        lo += vals[2 * i + 1]
        out.append((la / 1e5, lo / 1e5))
    return out


def encode_points(points):
    """points: dicts with lat, lon, t, kmh, alt (TrackCodec.encodePoints)."""
    sb, last = [], [0] * 5
    for p in points:
        now = [round(p["lat"] * 1e5), round(p["lon"] * 1e5), p["t"], p["kmh"] + 1, p["alt"] + 1001]
        for i in range(5):
            _put(sb, now[i] - last[i])
        last = now
    return "".join(sb)


# ---------------------------------------------------------------- geometry

def metres(a, b):
    return math.hypot((a[0] - b[0]) * 111_320, (a[1] - b[1]) * 111_320 * math.cos(math.radians(a[0])))


def resample(shape, step):
    """The road every [step] metres, straight between the points of [shape]."""
    out = [shape[0]]
    carry = 0.0
    for a, b in zip(shape, shape[1:]):
        seg = metres(a, b)
        if seg == 0:
            continue
        pos = step - carry
        while pos <= seg:
            f = pos / seg
            out.append((a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f))
            pos += step
        carry = seg - (pos - step)
    out.append(shape[-1])
    return out


def _heading(a, b):
    return math.atan2((b[1] - a[1]) * math.cos(math.radians(a[0])), b[0] - a[0])


# ---------------------------------------------------------------- the app's GPS-course lean (a port)

def _interp(times, values, t):
    if t <= times[0]:
        return values[0]
    if t >= times[-1]:
        return values[-1]
    k = 0
    while times[k + 1] < t:
        k += 1
    span = times[k + 1] - times[k]
    if span <= 0:
        return values[k + 1]
    return values[k] + (values[k + 1] - values[k]) * (t - times[k]) / span


def _pieces(track, lo, hi):
    times, heads, speeds = [], [], []
    for i in range(lo + 1, hi + 1):
        a, b = track[i - 1], track[i]
        m = metres((a["lat"], a["lon"]), (b["lat"], b["lon"]))
        if m < 1.0 or b["t"] < a["t"]:
            continue
        h = math.atan2((b["lon"] - a["lon"]) * math.cos(math.radians(a["lat"])), b["lat"] - a["lat"])
        if heads:
            while h - heads[-1] > math.pi:
                h -= 2 * math.pi
            while h - heads[-1] < -math.pi:
                h += 2 * math.pi
        times.append((a["t"] + b["t"]) / 2.0)
        heads.append(h)
        speeds.append((a["kmh"] + b["kmh"]) / 7.2 if True else 0.0)
    return times, heads, speeds


def lean_at(track, t, window=3.0):
    """Signed lean (degrees, positive to the right) the GPS course allows at time [t]."""
    half = window / 2
    lo = max(max((i for i, p in enumerate(track) if p["t"] <= t - half), default=0) - 1, 0)
    hi = next((i for i, p in enumerate(track) if p["t"] >= t + half), len(track) - 1) + 1
    hi = min(hi, len(track) - 1)
    times, heads, speeds = _pieces(track, lo, hi)
    if len(heads) < 2:
        return 0.0
    w = (_interp(times, heads, t + half) - _interp(times, heads, t - half)) / window
    v = _interp(times, speeds, t)
    return math.degrees(math.atan(v * w / G))


def physics_lean(track, start, dur, right):
    """LeanPlausibility.trackLean: the 90th percentile of the lean on the curve's side, every 0.5 s."""
    end = start + dur
    values, t = [], float(start)
    while t <= end + 1e-9:
        values.append(lean_at(track, t))
        t += 0.5
    side = 1.0 if right else -1.0
    s = sorted(v * side for v in values)
    idx = min(max(math.ceil(0.9 * len(s)) - 1, 0), len(s) - 1)
    return int(round(side * s[idx]))


# ---------------------------------------------------------------- one outing

def build_outing(shape, ride_id, day_ms, started_ms, scale, seed, quality_ok=True):
    """The JSON of an OutingTrack on [shape]; [scale] makes the rider bolder (1.0 = cautious)."""
    rnd = random.Random(seed)
    road = resample(shape, 30.0)
    n = len(road)
    # Turning per 30 m, smoothed, gives the radius; the speed a bend allows follows from it.
    heads = [_heading(road[i], road[i + 1]) for i in range(n - 1)]
    turn = []
    for i in range(len(heads)):
        d = heads[i] - heads[i - 1] if i else 0.0
        while d > math.pi:
            d -= 2 * math.pi
        while d < -math.pi:
            d += 2 * math.pi
        turn.append(d)
    sm = [sum(abs(turn[j]) for j in range(max(0, i - 1), min(len(turn), i + 2))) / 3 for i in range(len(turn))]
    a_lat = 3.3 * scale * scale
    vmax = 20.0 * min(scale, 1.1)
    speed = []
    for i in range(n):
        s_i = sm[min(i, len(sm) - 1)]
        r = 30.0 / max(s_i, 1e-3)
        wobble = 1 + 0.18 * math.sin(i * 0.37 + rnd.random())
        speed.append(max(4.5, min(vmax, math.sqrt(a_lat * wobble * r))))
    # No harder than 2.5 m/s^2 up or 3.5 down between two points.
    for i in range(1, n):
        speed[i] = min(speed[i], math.sqrt(speed[i - 1] ** 2 + 2 * 2.5 * 30))
    for i in range(n - 2, -1, -1):
        speed[i] = min(speed[i], math.sqrt(speed[i + 1] ** 2 + 2 * 3.5 * 30))
    pts, t, alt = [], 0.0, 1500.0
    total_m = 0.0
    climb = 0
    for i in range(n):
        if i:
            v = (speed[i] + speed[i - 1]) / 2
            m = metres(road[i - 1], road[i])
            t += m / v
            total_m += m
        # A pass: up to ~2200 m in the middle, down again.
        new_alt = 1450 + 760 * math.sin(math.pi * i / (n - 1)) ** 1.3
        if i and new_alt > alt:
            climb += int(new_alt - alt)
        alt = new_alt
        pts.append({"lat": round(road[i][0], 5), "lon": round(road[i][1], 5), "t": int(round(t)),
                    "kmh": int(round(speed[i] * 3.6)), "alt": int(round(alt))})
    # Strictly increasing seconds.
    for i in range(1, n):
        if pts[i]["t"] <= pts[i - 1]["t"]:
            pts[i]["t"] = pts[i - 1]["t"] + 1
    total_s = pts[-1]["t"]
    # Curves: stretches where the GPS course allows more than 12 degrees to one side.
    curves, i, tt = [], 0, 3.0
    runs = []
    cur = None
    while tt < total_s - 3:
        L = lean_at(pts, tt)
        if abs(L) >= 12.0:
            if cur is None or (L > 0) != (cur["sign"] > 0):
                if cur is not None:
                    runs.append(cur)
                cur = {"sign": 1 if L > 0 else -1, "start": tt, "end": tt}
            else:
                cur["end"] = tt
        elif cur is not None:
            runs.append(cur)
            cur = None
        tt += 0.5
    if cur is not None:
        runs.append(cur)
    last_end = -99.0
    for run in runs:
        dur = run["end"] - run["start"] + 0.5
        if dur < 1.5 or run["start"] - last_end < 4.0:
            continue
        right = run["sign"] > 0
        p = physics_lean(pts, run["start"], dur, right)
        if abs(p) < 15 or abs(p) > 42 or (p > 0) != right:
            continue
        sign = 1 if right else -1
        peak = abs(p) + 2 + (rnd.random() < 0.3)
        mid = run["start"] + dur / 2
        k = min(range(n), key=lambda j: abs(pts[j]["t"] - mid))
        at = (pts[k]["lat"], pts[k]["lon"])
        entry = pts[max(0, min(range(n), key=lambda j: abs(pts[j]["t"] - (run["start"] - 1))))]["kmh"]
        seg_speeds = [pts[j]["kmh"] for j in range(n) if run["start"] <= pts[j]["t"] <= run["end"]] or [entry]
        apex = min(seg_speeds)
        exit_ = pts[min(range(n), key=lambda j: abs(pts[j]["t"] - (run["end"] + 1)))]["kmh"]
        steps = int((dur + 2 * CHART_MARGIN_S) * CHART_HZ) + 1
        lean_series, kmh_series = [], []
        for s in range(steps):
            ts = -CHART_MARGIN_S + s / CHART_HZ
            if 0 <= ts <= dur:
                lean_series.append(sign * int(round(peak * math.sin(math.pi * ts / dur) ** 0.8)))
            else:
                lean_series.append(0)
            f = min(1.0, max(0.0, ts / dur)) if dur else 0.0
            kmh_series.append(int(round(entry + (apex - entry) * min(1.0, f * 2) if f < 0.5 else apex + (exit_ - apex) * (f - 0.5) * 2)))
        apex_i = min(range(steps), key=lambda s: kmh_series[s])
        curves.append({
            "t": int(round(run["start"])), "durS": round(dur, 1), "lat": at[0], "lon": at[1], "right": right,
            "maxLean": sign * int(peak), "meanLean": sign * int(round(peak * 0.68)), "physicsLean": p,
            "entryKmh": entry, "apexKmh": apex, "exitKmh": exit_,
            "brake": round(1.6 + rnd.random() * 2.2, 1), "brakeAt": -round(0.8 + rnd.random() * 1.6, 1),
            "trailBraking": rnd.random() < max(0.05, 0.45 - 0.3 * (scale - 0.9)),
            "reopenS": round(0.8 + rnd.random() * 1.4, 1),
            "corrections": rnd.choice([0, 0, 1, 1, 2]) if scale < 1.0 else rnd.choice([0, 0, 0, 1, 1]),
            "leanSeries": encode_ints(lean_series), "kmhSeries": encode_ints(kmh_series),
            "lateral": round(G * math.tan(math.radians(abs(p))), 1),
            "marks": {"entry": CHART_MARGIN_S * CHART_HZ, "apex": apex_i, "exit": min(steps - 1, int((CHART_MARGIN_S + dur) * CHART_HZ))},
            "gpsGapS": 0.0, "limitKmh": None,
        })
        last_end = run["end"]
    # About 40 curves spread along the road, in the order ridden: a pass has far more than a page needs.
    curves = sorted(curves, key=lambda c: c['t'])[::max(1, len(curves) // 40)][:40]
    # The lean at each track point and the seconds in each 10-degree band.
    spans = [(c["t"] - CHART_MARGIN_S, c["t"] + c["durS"] + CHART_MARGIN_S, abs(c["maxLean"])) for c in curves]
    lean_pts, buckets = [], [0] * 5
    for i, q in enumerate(pts):
        L = lean_at(pts, float(q["t"]))
        cap = max([c for a, b, c in spans if a <= q["t"] <= b], default=int(MIN_CURVE_MAX))
        v = int(max(-cap, min(cap, round(L))))
        lean_pts.append(v)
        if i:
            buckets[min(4, abs(v) // 10)] += q["t"] - pts[i - 1]["t"]
    max_kmh = max(q["kmh"] for q in pts)
    lean = {"status": "OK", "curves": curves, "bucketsS": buckets, "leanAt": encode_ints(lean_pts), "leanGaps": ""}
    out = {
        "rideId": ride_id, "day": day_ms, "startedAt": started_ms, "points": encode_points(pts),
        "summary": {"km": round(total_m / 1000, 1), "movingS": total_s, "totalS": total_s, "maxKmh": float(max_kmh),
                    "climbM": climb, "stops": 0},
        "lean": lean,
        "quality": {"accM": 5, "acc90M": 9, "badFixes": 0, "jumps": 0, "gaps": 0, "gapS": 0, "fixesCut": False,
                    "sensorPct": 100, "sensorHz": 20, "mountDeg": 2, "mountMovedDeg": 1, "forward": True},
    }
    return out


def share_curves(outings, count=5):
    """Makes the same curves recur: the [count] boldest curves of the newest outing are copied into the older ones at the
    same spot and on the same side (so the app finds them within 40 m), a little bolder or tamer each time. Without this
    the curves found by each outing differ with its speed and no curve has a history ("This curve on every outing")."""
    ref = outings[-1]
    top = sorted(ref["lean"]["curves"], key=lambda c: -abs(c["maxLean"]))[:count]
    for k, o in enumerate(outings[:-1]):
        curves = o["lean"]["curves"]
        for rc in top:
            c = dict(rc)
            sign = 1 if rc["maxLean"] > 0 else -1
            delta = (k - 3) % 5 - 2  # -2..2 degrees, different for each outing
            c["maxLean"] = sign * max(10, abs(rc["maxLean"]) + delta)
            c["apexKmh"] = max(10, rc["apexKmh"] - 2 * delta)
            c["brake"] = round(max(0.5, rc["brake"] + 0.2 * delta), 1)
            curves[:] = [x for x in curves if not (x["right"] == c["right"] and abs(x["t"] - c["t"]) < 8)]
            curves.append(c)
        curves.sort(key=lambda x: x["t"])

