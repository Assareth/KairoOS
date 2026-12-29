package com.swordfish.libretrodroid

import org.junit.Assert.assertEquals
import org.junit.Test

class GLRetroViewAdpfAndEventsTest {
    @Test
    fun adpfTargetDurationAdaptsToPalHandheldNtscAndFastForward() {
        // 50 Hz PAL -> 20 ms
        assertEquals(20_000_000L, GLRetroView.computeAdpfTargetDurationNanos(50.0, 1))
        // 59.7275 Hz GB/GBA -> ~16.743 ms
        assertEquals(16_742_706L, GLRetroView.computeAdpfTargetDurationNanos(59.7275, 1))
        // 60 Hz NTSC -> 16.667 ms
        assertEquals(16_666_667L, GLRetroView.computeAdpfTargetDurationNanos(60.0, 1))
        // 2x fast-forward @ 60 Hz -> 8.333 ms
        assertEquals(8_333_333L, GLRetroView.computeAdpfTargetDurationNanos(60.0, 2))
        // Invalid / zero fallback -> 60 Hz
        assertEquals(16_666_667L, GLRetroView.computeAdpfTargetDurationNanos(0.0, 1))
        assertEquals(16_666_667L, GLRetroView.computeAdpfTargetDurationNanos(Double.NaN, 1))
        // Clamped extremes
        assertEquals(1_000_000L, GLRetroView.computeAdpfTargetDurationNanos(2000.0, 1))
        assertEquals(100_000_000L, GLRetroView.computeAdpfTargetDurationNanos(5.0, 1))
    }
}
