package com.swordfish.lemuroid.app.mobile.feature.retrodeck

import kotlin.math.abs

internal enum class StickDirection { UP, DOWN, LEFT, RIGHT }

/** Separate engagement and release thresholds prevent drift and diagonal oscillation. */
internal class IndexStick {
    private var held: StickDirection? = null

    fun reset() {
        held = null
    }

    fun move(x: Float, y: Float): StickDirection? {
        val strength = when (held) {
            StickDirection.UP -> -y
            StickDirection.DOWN -> y
            StickDirection.LEFT -> -x
            StickDirection.RIGHT -> x
            null -> 0f
        }
        val magnitude = maxOf(abs(x), abs(y))
        held = when {
            strength >= 0.60f -> held
            magnitude < 0.60f -> held.takeIf { strength > 0.35f }
            abs(y) >= abs(x) -> if (y > 0f) StickDirection.DOWN else StickDirection.UP
            x > 0f -> StickDirection.RIGHT
            else -> StickDirection.LEFT
        }
        return held
    }
}
