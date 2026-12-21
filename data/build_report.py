"""Build report of one area (#659): time of each step, peak memory and disk, packs and size.
Standard library only. Used by routing-areas.yml; the numbers size the areas (#661).

  python build_report.py sample DIR [SECONDS]        -> every SECONDS (15) one line of memory and disk, until killed
  python build_report.py mark   DIR STEP             -> a step starts now
  python build_report.py note   DIR KEY VALUE        -> one number or word of the build (sources_bytes...)
  python build_report.py summary DIR AREA [OUT_DIR]  -> Markdown for the job summary; writes DIR/report.json
  python build_report.py table  DIR...               -> Markdown table of several report.json (the run summary)

DIR holds samples.tsv, marks.tsv and notes.json. OUT_DIR is the folder of the packs (cells.json).
"""
import json
import os
import shutil
import sys
import time

GB = 1024 ** 3


def meminfo():
    """(memory used, swap used) in bytes, from /proc/meminfo (0, 0 where there is none)."""
    vals = {}
    try:
        with open("/proc/meminfo") as f:
            for line in f:
                k, v = line.split(":", 1)
                vals[k] = int(v.split()[0]) * 1024
    except OSError:
        return 0, 0
    return vals.get("MemTotal", 0) - vals.get("MemAvailable", 0), vals.get("SwapTotal", 0) - vals.get("SwapFree", 0)


def sample(d, seconds=15):
    os.makedirs(d, exist_ok=True)
    while True:
        mem, swap = meminfo()
        disk = shutil.disk_usage(".")
        with open(os.path.join(d, "samples.tsv"), "a") as f:
            f.write(f"{int(time.time())}\t{mem}\t{swap}\t{disk.used}\t{disk.free}\n")
        time.sleep(float(seconds))


def mark(d, step):
    os.makedirs(d, exist_ok=True)
    with open(os.path.join(d, "marks.tsv"), "a") as f:
        f.write(f"{int(time.time())}\t{step}\n")


def note(d, key, value):
    os.makedirs(d, exist_ok=True)
    path = os.path.join(d, "notes.json")
    notes = read_json(path) or {}
    try:
        notes[key] = int(value)
    except ValueError:
        notes[key] = value
    with open(path, "w") as f:
        json.dump(notes, f, indent=1)


def read_json(path):
    try:
        with open(path) as f:
            return json.load(f)
    except (OSError, ValueError):
        return None


def rows(path):
    try:
        with open(path) as f:
            return [line.rstrip("\n").split("\t") for line in f if line.strip()]
    except OSError:
        return []


def report(d, area, out_dir=None, now=None):
    """The numbers of the build, from what the steps left in `d`."""
    now = int(now if now is not None else time.time())
    marks = [(int(t), s) for t, s in rows(os.path.join(d, "marks.tsv"))]
    samples = [[int(v) for v in r] for r in rows(os.path.join(d, "samples.tsv")) if len(r) == 5]
    steps = []
    for i, (t, s) in enumerate(marks):
        end = marks[i + 1][0] if i + 1 < len(marks) else now
        inside = [x for x in samples if t <= x[0] <= end]
        steps.append({
            "step": s,
            "minutes": round((end - t) / 60, 1),
            "peak_memory_gb": round(max((x[1] for x in inside), default=0) / GB, 2),
            "peak_swap_gb": round(max((x[2] for x in inside), default=0) / GB, 2),
        })
    out = {
        "area": area,
        "minutes": round((now - marks[0][0]) / 60, 1) if marks else 0,
        "last_step": marks[-1][1] if marks else "",
        "peak_memory_gb": round(max((x[1] for x in samples), default=0) / GB, 2),
        "peak_swap_gb": round(max((x[2] for x in samples), default=0) / GB, 2),
        "peak_disk_gb": round(max((x[3] for x in samples), default=0) / GB, 1),
        "least_free_disk_gb": round(min((x[4] for x in samples), default=0) / GB, 1),
        "steps": steps,
    }
    out.update(read_json(os.path.join(d, "notes.json")) or {})
    manifest = read_json(os.path.join(out_dir, "cells.json")) if out_dir else None
    if manifest:
        out["packs"] = len(manifest.get("packs", []))
        out["release_bytes"] = sum(os.path.getsize(os.path.join(out_dir, n)) for n in os.listdir(out_dir)
                                   if os.path.isfile(os.path.join(out_dir, n)))
        out["assets"] = len(os.listdir(out_dir))
    return out


def mb(v):
    return f"{v / 1e6:,.0f} MB" if isinstance(v, int) else "-"


def markdown(r):
    lines = [f"### Build report: {r['area']}", "",
             f"Total **{r['minutes']} min** (last step: {r['last_step'] or '-'}), peak memory "
             f"{r['peak_memory_gb']} GB + swap {r['peak_swap_gb']} GB, disk used up to {r['peak_disk_gb']} GB "
             f"(least free {r['least_free_disk_gb']} GB).", "",
             f"Sources {mb(r.get('sources_bytes'))}, cut {mb(r.get('clipped_bytes'))}, roads {mb(r.get('roads_bytes'))}, "
             f"tiles {mb(r.get('tiles_bytes'))}; {r.get('packs', '-')} packs, {r.get('assets', '-')} files, "
             f"release {mb(r.get('release_bytes'))}.", "",
             "| Step | Minutes | Peak memory GB | Peak swap GB |", "|---|---:|---:|---:|"]
    lines += [f"| {s['step']} | {s['minutes']} | {s['peak_memory_gb']} | {s['peak_swap_gb']} |" for s in r["steps"]]
    return "\n".join(lines) + "\n"


def table(reports):
    lines = ["### Build reports", "",
             "| Area | Minutes | Memory GB | Swap GB | Disk GB | Sources | Packs | Release | Last step |",
             "|---|---:|---:|---:|---:|---:|---:|---:|---|"]
    for r in sorted(reports, key=lambda r: r["area"]):
        lines.append(f"| {r['area']} | {r['minutes']} | {r['peak_memory_gb']} | {r['peak_swap_gb']} | {r['peak_disk_gb']} "
                     f"| {mb(r.get('sources_bytes'))} | {r.get('packs', '-')} | {mb(r.get('release_bytes'))} | {r['last_step']} |")
    return "\n".join(lines) + "\n"


def main(argv):
    cmd, args = argv[0], argv[1:]
    if cmd == "sample":
        sample(*args)
    elif cmd == "mark":
        mark(*args)
    elif cmd == "note":
        note(*args)
    elif cmd == "summary":
        r = report(args[0], args[1], args[2] if len(args) > 2 else None)
        with open(os.path.join(args[0], "report.json"), "w") as f:
            json.dump(r, f, indent=1)
        sys.stdout.write(markdown(r))
    elif cmd == "table":
        found = []
        for d in args:
            for root, _, files in os.walk(d):
                if "report.json" in files:
                    r = read_json(os.path.join(root, "report.json"))
                    if r:
                        found.append(r)
        sys.stdout.write(table(found) if found else "No build report.\n")
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
