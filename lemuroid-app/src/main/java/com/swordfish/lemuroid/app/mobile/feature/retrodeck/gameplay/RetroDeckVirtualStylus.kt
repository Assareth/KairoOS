/*
 * RetroDeckVirtualStylus.kt
 *
 * Pure, frame-rate independent Virtual Stylus engine for Nintendo DS & Nintendo 3DS.
 * Moves a precision cursor via the controller's right analog stick (with configurable
 * sensitivity, dead zone, and optional acceleration curve), supports tap/hold/drag via a
 * configurable button, auto-hides on inactivity, and coexists seamlessly with physical touch.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import kotlin.math.hypot
import kotlin.math.pow

/** Immutable snapshot of the Virtual Stylus cursor for rendering and touch emission. */
data class VirtualStylusState(
    /** Normalized cursor X inside the active DS/3DS touch screen (0..1). */
    val u: Float = 0.5f,
    /** Normalized cursor Y inside the active DS/3DS touch screen (0..1). */
    val v: Float = 0.5f,
    /** True while the stylus tap/drag button is held down. */
    val isTouching: Boolean = false,
    /** True when the cursor reticle should be rendered on screen. */
    val isVisible: Boolean = false,
    /** True while a physical finger is actively touching the DS touch screen (yields priority). */
    val physicalTouchActive: Boolean = false,
)

class RetroDeckVirtualStylus(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private var config: VirtualStylusConfig = VirtualStylusConfig()
    private var u: Float = 0.5f
    private var v: Float = 0.5f
    private var stickX: Float = 0f
    private var stickY: Float = 0f
    private var buttonPressed: Boolean = false
    private var physicalTouchActive: Boolean = false
    private var lastActivityMs: Long = 0L
    private var hasBeenUsed: Boolean = false

    fun updateConfig(newConfig: VirtualStylusConfig) {
        val clamped = newConfig.clamped()
        val wasEnabled = config.enabled
        config = clamped
        if (!clamped.enabled) {
            buttonPressed = false
            stickX = 0f
            stickY = 0f
        } else if (!wasEnabled) {
            hasBeenUsed = true
            lastActivityMs = clockMs()
        }
    }

    fun getConfig(): VirtualStylusConfig = config

    /** Updates raw right-stick axes in [-1..1]. Returns true if stick is actively deflected past dead zone. */
    fun onRightStick(
        rawX: Float,
        rawY: Float,
    ): Boolean {
        if (!config.enabled) return false
        stickX = rawX.coerceIn(-1f, 1f)
        stickY = rawY.coerceIn(-1f, 1f)
        val mag = hypot(stickX, stickY)
        if (mag > config.deadZone) {
            hasBeenUsed = true
            lastActivityMs = clockMs()
            return true
        }
        return false
    }

    /** Handles the configured Virtual Stylus tap/drag button. Returns true if state changed. */
    fun onTapButton(pressed: Boolean): Boolean {
        if (!config.enabled) return false
        if (buttonPressed == pressed) return false
        buttonPressed = pressed
        hasBeenUsed = true
        lastActivityMs = clockMs()
        return true
    }

    /** Physical touchscreen takes instant precedence while finger is down. */
    fun setPhysicalTouchActive(active: Boolean) {
        physicalTouchActive = active
    }

    /** Clears pressed state & stick input (e.g. controller disconnected or menu opened). */
    fun resetInput() {
        stickX = 0f
        stickY = 0f
        buttonPressed = false
    }

    /** True when the frame ticker should run (stick deflected, button pressed, or waiting to auto-hide). */
    fun needsFrameTick(): Boolean {
        if (!config.enabled) return false
        val mag = hypot(stickX, stickY)
        if (mag > config.deadZone || buttonPressed) return true
        if (hasBeenUsed && config.autoHideMs > 0L) {
            return (clockMs() - lastActivityMs) <= config.autoHideMs + 100L
        }
        return false
    }

    /**
     * Advances cursor position by [deltaSeconds] (clamped to avoid jumps after pauses) and returns
     * the updated [VirtualStylusState].
     */
    fun step(deltaSeconds: Float): VirtualStylusState {
        if (!config.enabled) {
            return VirtualStylusState(u = u, v = v, isTouching = false, isVisible = false, physicalTouchActive = physicalTouchActive)
        }

        val dt = deltaSeconds.coerceIn(0f, 0.08f)
        val mag = hypot(stickX, stickY)
        val dz = config.deadZone

        if (mag > dz && dt > 0f) {
            // Smooth radial dead-zone rescaling so movement starts cleanly from 0 at the dead-zone edge.
            val normalizedMag = ((mag - dz) / (1f - dz)).coerceIn(0f, 1f)
            val shapedMag =
                if (config.acceleration) {
                    // Blend linear micro-precision (35%) with quadratic acceleration (65%) for fast cross-screen sweeps.
                    0.35f * normalizedMag + 0.65f * normalizedMag.pow(2.15f)
                } else {
                    normalizedMag
                }
            val dirX = stickX / mag
            val dirY = stickY / mag
            val speed = BASE_SPEED_PER_SEC * config.sensitivity * shapedMag
            u = (u + dirX * speed * dt).coerceIn(0f, 1f)
            v = (v + dirY * speed * dt).coerceIn(0f, 1f)
            hasBeenUsed = true
            lastActivityMs = clockMs()
        }

        val now = clockMs()
        val visible =
            config.enabled &&
                hasBeenUsed &&
                !physicalTouchActive &&
                (buttonPressed || config.autoHideMs == 0L || (now - lastActivityMs) < config.autoHideMs)

        return VirtualStylusState(
            u = u,
            v = v,
            isTouching = config.enabled && buttonPressed && !physicalTouchActive,
            isVisible = visible,
            physicalTouchActive = physicalTouchActive,
        )
    }

    fun snapshot(): VirtualStylusState = step(0f)

    companion object {
        /** Full touch screen traversals per second at 1.0x sensitivity & full stick deflection. */
        private const val BASE_SPEED_PER_SEC = 1.15f
    }
}
