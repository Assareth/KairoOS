/*
 * GameDisplayModeController.kt
 *
 * Locks the game window and game SurfaceView to a single stable display refresh mode
 * at the active physical resolution to prevent Android SurfaceFlinger's ContentDetection
 * heuristic from oscillating between 60 Hz and 90 Hz mid-gameplay (~86 switches/min
 * measured on Galaxy A33 5G SM-A336B).
 *
 * Selection strategy (zero device-specific hardcoding, zero startup probe delay):
 * 1. Prefer an exact integer multiple >= 2x of targetFps (e.g. 120 Hz for 60 FPS ->
 *    exact 16.67 ms cadence with zero judder and lower input latency).
 * 2. Otherwise prefer the highest same-resolution refresh mode >= targetFps - 1.5 Hz
 *    (e.g. 90 Hz on 60/90 Hz panels like Galaxy A33 5G where the 60 Hz mode actually
 *    scans out on an 11.15 ms / 90 Hz clock while Choreographer falsely reports 16.67 ms;
 *    60 Hz on pure 60 Hz panels).
 * 3. On API 35+, disables frameRateBoostOnTouch and frameRatePowerSavingsBalanced on
 *    the game window so virtual touch controls and power heuristics never change modes.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.Display
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import timber.log.Timber
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.round

data class DisplayModeCandidate(
    val modeId: Int,
    val width: Int,
    val height: Int,
    val refreshRate: Float,
)

object GameDisplayModePolicy {
    const val DEFAULT_TARGET_FPS = 60.0f
    private const val EXACT_TOLERANCE_HZ = 1.5f

    /**
     * Selects a single stable display mode at the active physical resolution for [targetFps].
     * Prefers an exact integer multiple >= 2x (e.g. 120 Hz for 60 FPS), otherwise the
     * highest same-resolution mode >= targetFps - 1.5 Hz, else the highest available mode.
     */
    fun selectPreferredMode(
        modes: List<DisplayModeCandidate>,
        activeWidth: Int,
        activeHeight: Int,
        targetFps: Float = DEFAULT_TARGET_FPS,
    ): DisplayModeCandidate? {
        if (modes.isEmpty()) return null
        val sameRes =
            modes.filter {
                it.width == activeWidth && it.height == activeHeight
            }.ifEmpty { modes }

        val integerMultiple =
            sameRes
                .filter { mode ->
                    if (mode.refreshRate <= targetFps + EXACT_TOLERANCE_HZ) return@filter false
                    val k = round(mode.refreshRate / targetFps)
                    k >= 2f && abs(mode.refreshRate - k * targetFps) <= EXACT_TOLERANCE_HZ * k
                }.minByOrNull { it.refreshRate }
        if (integerMultiple != null) return integerMultiple

        val higherOrEqual =
            sameRes
                .filter { it.refreshRate >= targetFps - EXACT_TOLERANCE_HZ }
                .maxByOrNull { it.refreshRate }
        return higherOrEqual ?: sameRes.maxByOrNull { it.refreshRate }
    }
}

class GameDisplayModeController(
    private val activity: Activity,
    private val targetFps: Float = GameDisplayModePolicy.DEFAULT_TARGET_FPS,
) {
    private var activeMode: DisplayModeCandidate? = null
    private var surfaceViewRef: WeakReference<SurfaceView>? = null
    private var lastAppliedSurfaceRef: WeakReference<Surface>? = null

    private val surfaceCallback =
        object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                applySurfaceFrameRate(holder.surface)
            }

            override fun surfaceChanged(
                holder: SurfaceHolder,
                format: Int,
                width: Int,
                height: Int,
            ) {
                applySurfaceFrameRate(holder.surface)
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                lastAppliedSurfaceRef = null
            }
        }

    fun applyWindowPreferences() {
        val display = resolveDisplay() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val current = display.mode
            val availableModes =
                display.supportedModes.map {
                    DisplayModeCandidate(
                        modeId = it.modeId,
                        width = it.physicalWidth,
                        height = it.physicalHeight,
                        refreshRate = it.refreshRate,
                    )
                }
            val selected =
                activeMode
                    ?: GameDisplayModePolicy.selectPreferredMode(
                        modes = availableModes,
                        activeWidth = current.physicalWidth,
                        activeHeight = current.physicalHeight,
                        targetFps = targetFps,
                    )
            if (selected != null) {
                applyWindowMode(selected)
            }
        } else {
            val attrs = activity.window.attributes
            attrs.preferredRefreshRate = targetFps
            activity.window.attributes = attrs
        }
    }

    fun attachSurfaceView(surfaceView: SurfaceView) {
        val previous = surfaceViewRef?.get()
        if (previous === surfaceView) {
            applySurfaceFrameRate(surfaceView.holder.surface)
            return
        }
        previous?.holder?.removeCallback(surfaceCallback)
        surfaceViewRef = WeakReference(surfaceView)
        lastAppliedSurfaceRef = null
        surfaceView.holder.addCallback(surfaceCallback)
        val surface = surfaceView.holder.surface
        if (surface != null && surface.isValid) {
            applySurfaceFrameRate(surface)
        }
    }

    fun onResume() {
        applyWindowPreferences()
        surfaceViewRef?.get()?.holder?.surface?.takeIf { it.isValid }?.let {
            applySurfaceFrameRate(it)
        }
    }

    fun onPause() {
        // Nothing ongoing to stop; window mode remains scoped to GameActivity.
    }

    fun release() {
        surfaceViewRef?.get()?.holder?.removeCallback(surfaceCallback)
        surfaceViewRef = null
        lastAppliedSurfaceRef = null
    }

    private fun applyWindowMode(mode: DisplayModeCandidate) {
        activeMode = mode
        val attrs = activity.window.attributes
        var changed = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && attrs.preferredDisplayModeId != mode.modeId) {
            attrs.preferredDisplayModeId = mode.modeId
            changed = true
        }
        if (abs(attrs.preferredRefreshRate - mode.refreshRate) > 0.1f) {
            attrs.preferredRefreshRate = mode.refreshRate
            changed = true
        }
        if (Build.VERSION.SDK_INT >= 35) {
            if (attrs.frameRateBoostOnTouchEnabled) {
                attrs.setFrameRateBoostOnTouchEnabled(false)
                changed = true
            }
            if (attrs.isFrameRatePowerSavingsBalanced) {
                attrs.setFrameRatePowerSavingsBalanced(false)
                changed = true
            }
        }

        if (changed) {
            activity.window.attributes = attrs
            Timber.i(
                "GameDisplayModeController: locked window modeId=%d %dx%d @ %.2f Hz (target=%.2f Hz)",
                mode.modeId,
                mode.width,
                mode.height,
                mode.refreshRate,
                targetFps,
            )
        }

        surfaceViewRef?.get()?.holder?.surface?.takeIf { it.isValid }?.let {
            lastAppliedSurfaceRef = null
            applySurfaceFrameRate(it)
        }
    }

    private fun applySurfaceFrameRate(surface: Surface?) {
        if (surface == null || !surface.isValid) return
        val rate = activeMode?.refreshRate ?: targetFps
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        if (lastAppliedSurfaceRef?.get() === surface) return

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                surface.setFrameRate(
                    rate,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                    Surface.CHANGE_FRAME_RATE_ALWAYS,
                )
            } else {
                surface.setFrameRate(
                    rate,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                )
            }
            lastAppliedSurfaceRef = WeakReference(surface)
            Timber.i("GameDisplayModeController: Surface.setFrameRate(%.2f Hz, FIXED_SOURCE)", rate)
        }.onFailure { err ->
            Timber.w(err, "GameDisplayModeController: failed to set surface frame rate")
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveDisplay(): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            activity.windowManager.defaultDisplay
        }
}

tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
