package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroDeckPerfOverlayTest {
    private class FakeKeyValueStorage : KeyValueStorage {
        private val map = mutableMapOf<String, String>()
        private val bools = mutableMapOf<String, Boolean>()

        override fun getString(key: String): String? = map[key]

        override fun putString(
            key: String,
            value: String,
        ) {
            map[key] = value
        }

        override fun putBoolean(
            key: String,
            value: Boolean,
        ) {
            bools[key] = value
        }

        override fun remove(key: String) {
            map.remove(key)
        }
    }

    @Test
    fun perfOverlayModeCyclesThroughAllFourLevels() {
        assertEquals(PerfOverlayMode.MINIMAL, PerfOverlayMode.OFF.next())
        assertEquals(PerfOverlayMode.STANDARD, PerfOverlayMode.MINIMAL.next())
        assertEquals(PerfOverlayMode.ADVANCED, PerfOverlayMode.STANDARD.next())
        assertEquals(PerfOverlayMode.OFF, PerfOverlayMode.ADVANCED.next())
    }

    @Test
    fun threeTierPersistenceResolvesPerfOverlayModeAndDefaultsToOff() {
        val storage = FakeKeyValueStorage()
        val store = RetroDeckGameplayPrefsStore(storage)

        assertEquals(PerfOverlayMode.OFF, store.resolve("3ds", "mk7.3ds").perfOverlayMode)

        store.updateTier(PersistenceTier.GLOBAL, "3ds", "mk7.3ds") {
            it.copy(perfOverlayMode = PerfOverlayMode.MINIMAL)
        }
        assertEquals(PerfOverlayMode.MINIMAL, store.resolve("3ds", "mk7.3ds").perfOverlayMode)
        assertEquals(PerfOverlayMode.MINIMAL, store.resolve("gba", "emerald.gba").perfOverlayMode)

        store.updateTier(PersistenceTier.CONSOLE, "3ds", "mk7.3ds") {
            it.copy(perfOverlayMode = PerfOverlayMode.STANDARD)
        }
        assertEquals(PerfOverlayMode.STANDARD, store.resolve("3ds", "mk7.3ds").perfOverlayMode)
        assertEquals(PerfOverlayMode.MINIMAL, store.resolve("gba", "emerald.gba").perfOverlayMode)

        store.updateTier(PersistenceTier.GAME, "3ds", "mk7.3ds") {
            it.copy(perfOverlayMode = PerfOverlayMode.ADVANCED)
        }
        assertEquals(PerfOverlayMode.ADVANCED, store.resolve("3ds", "mk7.3ds").perfOverlayMode)
        assertEquals(PerfOverlayMode.STANDARD, store.resolve("3ds", "alpha.3ds").perfOverlayMode)
    }

    @Test
    fun legacyJsonWithoutPerfOverlayFieldDecodesToOff() {
        val storage = FakeKeyValueStorage()
        val globalKey = RetroDeckGameplayPrefsStore.keyFor(PersistenceTier.GLOBAL, "3ds", "mk7.3ds")
        storage.putString(globalKey, """{"scaleMode":"FILL"}""")
        val store = RetroDeckGameplayPrefsStore(storage)

        val resolved = store.resolve("3ds", "mk7.3ds")
        assertEquals(RetroDeckScaleMode.FILL, resolved.scaleMode)
        assertEquals(PerfOverlayMode.OFF, resolved.perfOverlayMode)
    }

    @Test
    fun fromRawArraysParsesAllCoreMetricsAndVideoDivergence() {
        val raw =
            floatArrayOf(
                59.8f,  // coreFps
                29.9f,  // videoFps (30 FPS native game on 60 Hz step loop)
                59.83f, // contentFps
                99.9f,  // emulationSpeedPct
                16.7f,  // frameTimeMs (step interval)
                22.4f,  // frameTimeMaxMs
                8.3f,   // coreWorkMs
                12.1f,  // coreWorkMaxMs
                52.0f,  // onePercentLowFps
                90.0f,  // screenRefreshRate
                1f,     // frameSpeed
                2f,     // audioDropouts
                0f,     // usingVSync
                1f,     // soundPaced
                32f,    // historyCount
                7f,     // sampleSeq
            )

        val parsed = CorePerfMetrics.fromRawArrays(raw)
        assertTrue(parsed.valid)
        assertEquals(59.8f, parsed.coreFps, 0.01f)
        assertEquals(29.9f, parsed.videoFps, 0.01f)
        assertEquals(99.9f, parsed.emulationSpeedPct, 0.01f)
        assertEquals(16.7f, parsed.frameTimeMs, 0.01f)
        assertEquals(22.4f, parsed.frameTimeMaxMs, 0.01f)
        assertEquals(8.3f, parsed.coreWorkMs, 0.01f)
        assertEquals(12.1f, parsed.coreWorkMaxMs, 0.01f)
        assertEquals(52.0f, parsed.onePercentLowFps, 0.01f)
        assertEquals(90.0f, parsed.screenRefreshRate, 0.01f)
        assertEquals(1, parsed.frameSpeed)
        assertEquals(2, parsed.audioDropouts)
        assertFalse(parsed.usingVSync)
        assertTrue(parsed.soundPaced)
        assertEquals(32, parsed.historyCount)
        assertEquals(7, parsed.sampleSeq)
        assertTrue(parsed.showSeparateVideoFps)
        assertEquals(PerfStatusLevel.GOOD, parsed.status)

        val sameRate = parsed.copy(videoFps = 59.5f)
        assertFalse(sameRate.showSeparateVideoFps)
    }

    @Test
    fun statusClassificationAccountsForFastForwardAndInvalidValues() {
        assertEquals(PerfStatusLevel.IDLE, CorePerfMetrics.statusForSpeed(0f, valid = false))
        assertEquals(PerfStatusLevel.GOOD, CorePerfMetrics.statusForSpeed(95f, valid = true, frameSpeed = 1))
        assertEquals(PerfStatusLevel.WARN, CorePerfMetrics.statusForSpeed(80f, valid = true, frameSpeed = 1))
        assertEquals(PerfStatusLevel.CRITICAL, CorePerfMetrics.statusForSpeed(55f, valid = true, frameSpeed = 1))
        // At 2x fast-forward, target is 200%
        assertEquals(PerfStatusLevel.GOOD, CorePerfMetrics.statusForSpeed(190f, valid = true, frameSpeed = 2))
        assertEquals(PerfStatusLevel.WARN, CorePerfMetrics.statusForSpeed(155f, valid = true, frameSpeed = 2))
        assertEquals(PerfStatusLevel.CRITICAL, CorePerfMetrics.statusForSpeed(110f, valid = true, frameSpeed = 2))

        assertEquals("--.-", CorePerfMetrics.formatOneDecimal(Float.NaN))
        assertEquals("--%", CorePerfMetrics.formatPercent(Float.POSITIVE_INFINITY))
        assertEquals("16.7", CorePerfMetrics.formatOneDecimal(16.66f))
        assertEquals("99%", CorePerfMetrics.formatPercent(99.4f))
    }
}
