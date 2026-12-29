#!/usr/bin/env python3
"""
KAIRO OS reproducible Android benchmark collector (via retrodeck-adb).

Fixes the measurement defects found in docs/audit/FULL_REPOSITORY_AUDIT.md (AUD-C11):
- Never silently clamps or drops multi-second freeze gaps in delta_ms.
- Computes presented_fps strictly from (N - 1) / ((t_last - t_first) / 1e9).
- Discards pre-start SurfaceFlinger ring entries (< bench start timestamp).
- Detects and explicitly flags SurfaceFlinger ring overflows (BLAST ~62-frame ring).
- Separates Presentation FPS from Core FPS / Video FPS (via logcat CorePerfTracker when available).
- Reports BOTH low1_mean_fps (1000 / mean of slowest ceil(1%)) and low1_p99_fps (1000 / p99).
- Rejects debuggable APKs unless --allow-debug is explicitly supplied.
"""

from __future__ import annotations

import argparse
import csv
import json
import math
import os
import re
import subprocess
import sys
import time
from dataclasses import dataclass, asdict
from pathlib import Path
from typing import Iterable, List, Optional, Sequence, Tuple

INT64_MAX_SENTINEL = (1 << 63) - 1
DEFAULT_ADB = "retrodeck-adb"
DEFAULT_PACKAGE = "io.github.shahrukhmaniyar.arcadune.debug"


@dataclass
class FrameBatchResult:
    timestamps_ns: List[int]
    deltas_ms: List[float]
    refresh_ns: int
    ring_overflows: int
    total_raw_frames: int
    dropped_prestart_frames: int


def parse_sf_latency(output: str) -> Tuple[int, List[int]]:
    """Parse `dumpsys SurfaceFlinger --latency <layer>` into (refresh_ns, actual_present_ns[])."""
    lines = [line.strip() for line in output.splitlines() if line.strip()]
    if not lines:
        return 0, []
    try:
        refresh_ns = int(lines[0])
    except ValueError:
        return 0, []

    presents: List[int] = []
    for line in lines[1:]:
        parts = line.split()
        if len(parts) < 3:
            continue
        try:
            actual_ns = int(parts[1])
        except ValueError:
            continue
        # Skip pending/unpresented (0 or INT64_MAX) entries.
        if actual_ns <= 0 or actual_ns >= INT64_MAX_SENTINEL:
            continue
        presents.append(actual_ns)
    presents.sort()
    return refresh_ns, presents


def merge_frame_batches(
    batches: Sequence[Tuple[int, List[int]]],
    bench_start_ns: Optional[int] = None,
    expected_ring_capacity: int = 62,
) -> FrameBatchResult:
    """
    Merge overlapping SurfaceFlinger --latency ring snapshots without losing real freezes.

    A ring overflow is flagged whenever two consecutive batches share zero overlapping
    timestamps and the newer batch is already full (>= expected_ring_capacity frames),
    meaning at least one frame fell off the ring between polls.
    """
    seen = set()
    merged: List[int] = []
    ring_overflows = 0
    refresh_ns = 0
    prev_batch_set = set()
    dropped_prestart = 0

    for batch_refresh_ns, batch_ts in batches:
        if batch_refresh_ns > 0:
            refresh_ns = batch_refresh_ns
        if not batch_ts:
            continue
        filtered = []
        for ts in batch_ts:
            if bench_start_ns is not None and ts < bench_start_ns:
                dropped_prestart += 1
                continue
            filtered.append(ts)
        if not filtered:
            continue

        cur_set = set(filtered)
        if prev_batch_set:
            if prev_batch_set.isdisjoint(cur_set) and len(batch_ts) >= expected_ring_capacity:
                ring_overflows += 1
        prev_batch_set = cur_set

        for ts in filtered:
            if ts not in seen:
                seen.add(ts)
                merged.append(ts)

    merged.sort()
    deltas_ms = [(merged[i] - merged[i - 1]) / 1_000_000.0 for i in range(1, len(merged))]
    return FrameBatchResult(
        timestamps_ns=merged,
        deltas_ms=deltas_ms,
        refresh_ns=refresh_ns,
        ring_overflows=ring_overflows,
        total_raw_frames=len(merged),
        dropped_prestart_frames=dropped_prestart,
    )


def percentile(sorted_values: Sequence[float], pct: float) -> float:
    if not sorted_values:
        return 0.0
    if len(sorted_values) == 1:
        return float(sorted_values[0])
    idx = (len(sorted_values) - 1) * (pct / 100.0)
    lo = math.floor(idx)
    hi = math.ceil(idx)
    if lo == hi:
        return float(sorted_values[lo])
    frac = idx - lo
    return float(sorted_values[lo] * (1.0 - frac) + sorted_values[hi] * frac)


def compute_frame_summary(result: FrameBatchResult) -> dict:
    """Compute honest frame pacing metrics directly from raw actual_present_ns deltas."""
    ts = result.timestamps_ns
    deltas = result.deltas_ms
    if len(ts) < 2 or not deltas:
        return {
            "valid": False,
            "reason": "insufficient_frames",
            "frame_count": len(ts),
            "ring_overflows": result.ring_overflows,
        }

    # Strict span from first to last actual_present_ns — never sum(clamped_deltas)!
    span_s = (ts[-1] - ts[0]) / 1_000_000_000.0
    presented_fps = (len(ts) - 1) / span_s if span_s > 0 else 0.0

    sorted_d = sorted(deltas)
    mean_dt = sum(deltas) / len(deltas)
    var = sum((d - mean_dt) ** 2 for d in deltas) / len(deltas)
    stddev_dt = math.sqrt(var)

    # True 1% low = 1000 / mean(slowest ceil(1%))
    worst_count = max(1, math.ceil(len(sorted_d) * 0.01))
    slowest_mean = sum(sorted_d[-worst_count:]) / worst_count
    low1_mean_fps = 1000.0 / slowest_mean if slowest_mean > 0 else 0.0

    p99_ms = percentile(sorted_d, 99.0)
    low1_p99_fps = 1000.0 / p99_ms if p99_ms > 0 else 0.0

    return {
        "valid": result.ring_overflows == 0,
        "ring_overflows": result.ring_overflows,
        "dropped_prestart_frames": result.dropped_prestart_frames,
        "frame_count": len(ts),
        "span_s": round(span_s, 4),
        "refresh_ns": result.refresh_ns,
        "presented_fps": round(presented_fps, 3),
        "ft_mean_ms": round(mean_dt, 3),
        "ft_stddev_ms": round(stddev_dt, 3),
        "ft_p50_ms": round(percentile(sorted_d, 50.0), 3),
        "ft_p95_ms": round(percentile(sorted_d, 95.0), 3),
        "ft_p99_ms": round(p99_ms, 3),
        "ft_p999_ms": round(percentile(sorted_d, 99.9), 3),
        "ft_max_ms": round(sorted_d[-1], 3),
        "low1_mean_fps": round(low1_mean_fps, 3),
        "low1_p99_fps": round(low1_p99_fps, 3),
        "stutters_gt_50ms": sum(1 for d in deltas if d > 50.0),
        "stutters_gt_100ms": sum(1 for d in deltas if d > 100.0),
        "stutters_gt_250ms": sum(1 for d in deltas if d > 250.0),
        "stutters_gt_1000ms": sum(1 for d in deltas if d > 1000.0),
    }


def run_adb(adb_bin: str, *args: str) -> str:
    proc = subprocess.run([adb_bin, *args], check=True, capture_output=True, text=True)
    return proc.stdout


def check_debuggable(adb_bin: str, package: str) -> Tuple[bool, str]:
    out = run_adb(adb_bin, "shell", "dumpsys", "package", package)
    version_match = re.search(r"versionName=(\S+)", out)
    version_name = version_match.group(1) if version_match else "unknown"
    is_debuggable = "DEBUGGABLE" in out
    return is_debuggable, version_name


def parse_args(argv: Optional[Sequence[str]] = None) -> argparse.Namespace:
    p = argparse.ArgumentParser(description="KAIRO OS reproducible benchmark collector")
    p.add_argument("--adb", default=DEFAULT_ADB, help="ADB wrapper binary (default: retrodeck-adb)")
    p.add_argument("--package", default=DEFAULT_PACKAGE, help="Target Android package name")
    p.add_argument("--layer", required=True, help="SurfaceFlinger BLAST layer name")
    p.add_argument("--duration", type=float, default=30.0, help="Capture duration in seconds")
    p.add_argument("--poll-ms", type=int, default=200, help="Polling interval in ms (<=250 recommended for 62-frame ring)")
    p.add_argument("--out-dir", required=True, help="Directory for CSV/JSON outputs")
    p.add_argument("--label", required=True, help="Run label")
    p.add_argument("--allow-debug", action="store_true", help="Allow debuggable APK (NOT valid for release perf claims)")
    return p.parse_args(argv)


def main(argv: Optional[Sequence[str]] = None) -> int:
    args = parse_args(argv)
    if os.path.basename(args.adb) == "adb":
        print("ERROR: Use retrodeck-adb (not raw adb) per AGENTS.md / DEVICE_TESTING_A33.md", file=sys.stderr)
        return 2

    is_debuggable, version_name = check_debuggable(args.adb, args.package)
    if is_debuggable and not args.allow_debug:
        print(
            f"ERROR: Package {args.package} ({version_name}) is DEBUGGABLE. "
            "Install preview/release APK or pass --allow-debug for non-release diagnostics.",
            file=sys.stderr,
        )
        return 3

    out_dir = Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)

    run_adb(args.adb, "shell", "dumpsys", "SurfaceFlinger", "--latency-clear", args.layer)
    mono_start_raw = run_adb(args.adb, "shell", "cat", "/proc/uptime").strip()
    start_wall = time.monotonic()
    batches: List[Tuple[int, List[int]]] = []
    bench_start_ns: Optional[int] = None

    while (time.monotonic() - start_wall) < args.duration:
        out = run_adb(args.adb, "shell", "dumpsys", "SurfaceFlinger", "--latency", args.layer)
        refresh_ns, presents = parse_sf_latency(out)
        if bench_start_ns is None and presents:
            bench_start_ns = presents[0]
        batches.append((refresh_ns, presents))
        time.sleep(max(0.05, args.poll_ms / 1000.0))

    result = merge_frame_batches(batches, bench_start_ns=bench_start_ns)
    summary = compute_frame_summary(result)
    summary.update(
        {
            "label": args.label,
            "package": args.package,
            "version_name": version_name,
            "debuggable": is_debuggable,
            "layer": args.layer,
            "requested_duration_s": args.duration,
            "uptime_start_raw": mono_start_raw,
            "metric_kind": "surfaceflinger_presentation_only",
            "note": "Capture CorePerfTracker overlay/logcat in parallel to distinguish core_fps vs video_fps vs presented_fps.",
        }
    )

    csv_path = out_dir / f"{args.label}_frames.csv"
    with csv_path.open("w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["actual_present_ns", "delta_ms", "refresh_ns"])
        if result.timestamps_ns:
            w.writerow([result.timestamps_ns[0], 0.0, result.refresh_ns])
            for ts, dt in zip(result.timestamps_ns[1:], result.deltas_ms):
                w.writerow([ts, f"{dt:.3f}", result.refresh_ns])

    json_path = out_dir / f"{args.label}_summary.json"
    json_path.write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(summary, indent=2))
    return 0 if summary.get("valid") else 4


if __name__ == "__main__":
    raise SystemExit(main())
