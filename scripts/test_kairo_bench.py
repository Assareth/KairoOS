#!/usr/bin/env python3
"""Unit tests for scripts/kairo-bench.py verifying AUD-C11 fixes."""

import importlib.util
import sys
import unittest
from pathlib import Path

SCRIPT_PATH = Path(__file__).with_name("kairo-bench.py")
spec = importlib.util.spec_from_file_location("kairo_bench", SCRIPT_PATH)
assert spec and spec.loader
kairo_bench = importlib.util.module_from_spec(spec)
sys.modules["kairo_bench"] = kairo_bench
spec.loader.exec_module(kairo_bench)


class KairoBenchTests(unittest.TestCase):
    def test_freeze_gap_is_never_clamped_and_fps_uses_full_span(self):
        # 10 frames at 11.15ms, then an 11.04s freeze, then 10 frames at 11.15ms
        ns_step = 11_150_000
        start = 1_000_000_000
        batch1 = [start + i * ns_step for i in range(10)]
        after_freeze = batch1[-1] + 11_039_600_000
        batch2 = batch1 + [after_freeze + i * ns_step for i in range(10)]

        res = kairo_bench.merge_frame_batches(
            [(11_111_111, batch1), (11_111_111, batch2)],
            bench_start_ns=start,
        )
        summary = kairo_bench.compute_frame_summary(res)

        self.assertTrue(summary["valid"])
        self.assertEqual(0, summary["ring_overflows"])
        self.assertEqual(20, summary["frame_count"])
        self.assertAlmostEqual(11039.6, summary["ft_max_ms"], places=1)
        self.assertEqual(1, summary["stutters_gt_1000ms"])
        # True FPS across ~11.24s span for 19 intervals is ~1.69 FPS, NOT ~89 FPS!
        self.assertLess(summary["presented_fps"], 2.0)
        self.assertLess(summary["low1_mean_fps"], 0.1)

    def test_ring_overflow_marks_run_invalid(self):
        ns_step = 16_666_667
        batch1 = [1_000_000_000 + i * ns_step for i in range(62)]
        # Non-overlapping full ring of 62 frames -> at least 1 dropped frame
        batch2 = [batch1[-1] + 10 * ns_step + i * ns_step for i in range(62)]

        res = kairo_bench.merge_frame_batches(
            [(16_666_667, batch1), (16_666_667, batch2)],
            bench_start_ns=1_000_000_000,
        )
        summary = kairo_bench.compute_frame_summary(res)

        self.assertEqual(1, summary["ring_overflows"])
        self.assertFalse(summary["valid"])

    def test_prestart_frames_are_excluded(self):
        ns_step = 16_666_667
        batch = [500_000_000, 600_000_000, 1_000_000_000, 1_000_000_000 + ns_step]
        res = kairo_bench.merge_frame_batches(
            [(16_666_667, batch)],
            bench_start_ns=1_000_000_000,
        )
        self.assertEqual(2, res.dropped_prestart_frames)
        self.assertEqual(2, res.total_raw_frames)


if __name__ == "__main__":
    unittest.main()
