package com.swordfish.lemuroid.app.mobile.feature.retrodeck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IndexStickTest {
    @Test
    fun driftAndValuesBelowEngagementDoNotMove() {
        val stick = IndexStick()
        assertNull(stick.move(0.2f, -0.3f))
        assertNull(stick.move(0.59f, 0f))
        assertNull(stick.move(0f, -0.59f))
    }

    @Test
    fun dominantAxisEngagesAtThresholdAndTiesFavorVertical() {
        assertEquals(StickDirection.RIGHT, IndexStick().move(0.60f, 0.4f))
        assertEquals(StickDirection.LEFT, IndexStick().move(-0.7f, 0.6f))
        assertEquals(StickDirection.DOWN, IndexStick().move(0.6f, 0.6f))
        assertEquals(StickDirection.UP, IndexStick().move(0.6f, -0.6f))
    }

    @Test
    fun heldDirectionSurvivesDiagonalJitterAndIntermediateValues() {
        val stick = IndexStick()
        assertEquals(StickDirection.RIGHT, stick.move(0.65f, 0.2f))
        assertEquals(StickDirection.RIGHT, stick.move(0.61f, 0.9f))
        assertEquals(StickDirection.RIGHT, stick.move(0.4f, 0.2f))
    }

    @Test
    fun centerReleasesAtBoundaryAndAllowsAnotherDirection() {
        val stick = IndexStick()
        assertEquals(StickDirection.RIGHT, stick.move(0.7f, 0f))
        assertNull(stick.move(0.35f, -0.35f))
        assertEquals(StickDirection.UP, stick.move(0f, -0.6f))
    }

    @Test
    fun reversalChangesDirection() {
        val stick = IndexStick()
        assertEquals(StickDirection.RIGHT, stick.move(0.7f, 0f))
        assertEquals(StickDirection.LEFT, stick.move(-0.7f, 0f))
    }

    @Test
    fun resetClearsHeldDirection() {
        val stick = IndexStick()
        assertEquals(StickDirection.DOWN, stick.move(0f, 0.7f))
        stick.reset()
        assertNull(stick.move(0f, 0.4f))
    }
}
