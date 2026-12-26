#!/usr/bin/env python3
"""Splits `dumpsys gfxinfo <pkg> framestats` output into per-phase frame times.

    python3 tools/wear_framestats.py build/wear-measure/*.gfxinfo.txt

For each file, prints the frame count and the median and 90th percentile, in ms, of:
input+animation (Compose recomposition runs in the frame's animation callback), measure+layout,
draw recording, render-thread work up to the buffer swap, GPU (swap to completion) and the whole
frame (intended vsync to completion). Only frames with flags 0 (normal, complete) are counted.
"""
import sys


def phases(path):
    rows, header, inside = [], None, False
    for line in open(path, encoding="utf-8", errors="replace"):
        line = line.strip()
        if line == "---PROFILEDATA---":
            inside, header = not inside, None
            continue
        if not inside or not line:
            continue
        cells = line.rstrip(",").split(",")
        if header is None:
            header = {name: i for i, name in enumerate(cells)}
            continue
        if cells[header["Flags"]] != "0":
            continue
        v = lambda name: int(cells[header[name]])
        gpu = v("GpuCompleted") - v("SwapBuffers") if "GpuCompleted" in header and v("GpuCompleted") > 0 else None
        rows.append({
            "anim": (v("PerformTraversalsStart") - v("HandleInputStart")) / 1e6,
            "layout": (v("DrawStart") - v("PerformTraversalsStart")) / 1e6,
            "record": (v("SyncQueued") - v("DrawStart")) / 1e6,
            "render": (v("SwapBuffers") - v("SyncStart")) / 1e6,
            "gpu": gpu / 1e6 if gpu is not None else None,
            "total": (v("FrameCompleted") - v("IntendedVsync")) / 1e6,
        })
    return rows


def pct(values, p):
    values = sorted(x for x in values if x is not None)
    if not values:
        return float("nan")
    return values[min(len(values) - 1, int(len(values) * p))]


for path in sys.argv[1:]:
    rows = phases(path)
    parts = [f"{k} {pct([r[k] for r in rows], .5):.1f}/{pct([r[k] for r in rows], .9):.1f}"
             for k in ("anim", "layout", "record", "render", "gpu", "total")]
    print(f"{path}: frames={len(rows)} p50/p90 ms: " + "  ".join(parts))
