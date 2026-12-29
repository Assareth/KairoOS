package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameDisplayModePolicyTest {
    @Test
    fun selects90HzOnGalaxyA33ToAvoidBroken60HzAndModeFlapping() {
        val a33Modes =
            listOf(
                DisplayModeCandidate(modeId = 1, width = 1080, height = 2400, refreshRate = 90.0f),
                DisplayModeCandidate(modeId = 2, width = 1080, height = 2400, refreshRate = 60.0f),
            )
        val selected = GameDisplayModePolicy.selectPreferredMode(a33Modes, 1080, 2400, 60.0f)
        assertEquals(1, selected?.modeId)
        assertEquals(90.0f, selected?.refreshRate ?: 0f, 0.01f)
    }

    @Test
    fun prefers120HzExactIntegerMultipleOver90HzOr144Hz() {
        val modes =
            listOf(
                DisplayModeCandidate(modeId = 1, width = 1080, height = 2400, refreshRate = 60.0f),
                DisplayModeCandidate(modeId = 2, width = 1080, height = 2400, refreshRate = 90.0f),
                DisplayModeCandidate(modeId = 3, width = 1080, height = 2400, refreshRate = 120.0f),
                DisplayModeCandidate(modeId = 4, width = 1080, height = 2400, refreshRate = 144.0f),
            )
        val selected = GameDisplayModePolicy.selectPreferredMode(modes, 1080, 2400, 60.0f)
        assertEquals(3, selected?.modeId)
    }

    @Test
    fun filtersByActivePhysicalResolution() {
        val modes =
            listOf(
                DisplayModeCandidate(modeId = 1, width = 1440, height = 3200, refreshRate = 120.0f),
                DisplayModeCandidate(modeId = 2, width = 1080, height = 2400, refreshRate = 60.0f),
            )
        val selected = GameDisplayModePolicy.selectPreferredMode(modes, 1080, 2400, 60.0f)
        assertEquals(2, selected?.modeId)
    }

    @Test
    fun returnsHighestAvailableWhenAllModesBelowTarget() {
        val modes =
            listOf(
                DisplayModeCandidate(modeId = 1, width = 1080, height = 2400, refreshRate = 48.0f),
                DisplayModeCandidate(modeId = 2, width = 1080, height = 2400, refreshRate = 50.0f),
            )
        val selected = GameDisplayModePolicy.selectPreferredMode(modes, 1080, 2400, 60.0f)
        assertEquals(2, selected?.modeId)
    }

    @Test
    fun returnsNullOnEmptyModes() {
        assertNull(GameDisplayModePolicy.selectPreferredMode(emptyList(), 1080, 2400, 60.0f))
    }
}
