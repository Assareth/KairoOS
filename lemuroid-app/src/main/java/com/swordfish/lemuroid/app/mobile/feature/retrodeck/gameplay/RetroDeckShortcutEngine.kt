/*
 * RetroDeckShortcutEngine.kt
 *
 * Deterministic multi-click (1/2/3/4 clicks) + Long-Press controller shortcut state machine.
 * Ignores key repeat, prevents accidental multi-triggers, avoids game-button conflicts,
 * and supports both single remappable buttons and 2-button combos (fallback for controllers
 * whose special hardware keys are intercepted by Android OS, e.g. GameSir X5 Lite).
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import android.view.KeyEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Actions emitted by the multi-click layout shortcut engine. */
sealed interface ShortcutAction {
    data class SwitchDsLayout(val layout: DsLayoutMode, val clicks: Int) : ShortcutAction

    data object OpenQuickCustomizationMenu : ShortcutAction
}

/**
 * Pure, deterministic state machine for recognizing:
 * - 1 click  -> Layout 1 (Floating Right)
 * - 2 clicks -> Layout 2 (Floating Left)
 * - 3 clicks -> Layout 3 (Dual Split)
 * - 4 clicks -> Layout 4 (Screen Swap) — fires immediately on 4th release!
 * - Long press -> Quick Customization Menu — fires immediately at threshold!
 */
class RetroDeckShortcutEngine(
    private val scope: CoroutineScope,
    private val onAction: (ShortcutAction) -> Unit,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
) {
    @Volatile
    private var config: ShortcutTriggerConfig = ShortcutTriggerConfig()

    private val pressedPhysicalKeys = mutableSetOf<Int>()
    private var triggerDown = false
    private var longPressFired = false
    private var clickCount = 0
    private var lastReleaseMs = 0L

    private var longPressJob: Job? = null
    private var multiClickCommitJob: Job? = null

    fun updateConfig(newConfig: ShortcutTriggerConfig) {
        config = newConfig.clamped()
    }

    fun getConfig(): ShortcutTriggerConfig = config

    /** Clears all transient press/timer state (e.g. on pause, menu open, or controller disconnect). */
    fun reset() {
        pressedPhysicalKeys.clear()
        triggerDown = false
        longPressFired = false
        clickCount = 0
        longPressJob?.cancel()
        longPressJob = null
        multiClickCommitJob?.cancel()
        multiClickCommitJob = null
    }

    /**
     * Processes a physical controller key event.
     * Returns true if the event was consumed by the shortcut engine (must NOT reach the game core).
     */
    fun onKeyEvent(
        keyCode: Int,
        action: Int,
        repeatCount: Int,
    ): Boolean {
        // Always ignore OS key repeat events on the shortcut trigger so holding never generates fake clicks.
        val cfg = config
        if (cfg.useCombo && cfg.comboKeyCodes.size >= 2) {
            return handleComboEvent(cfg, keyCode, action, repeatCount)
        }
        return handleSingleButtonEvent(cfg, keyCode, action, repeatCount)
    }

    private fun handleSingleButtonEvent(
        cfg: ShortcutTriggerConfig,
        keyCode: Int,
        action: Int,
        repeatCount: Int,
    ): Boolean {
        if (keyCode != cfg.triggerKeyCode) return false
        if (repeatCount > 0) return true

        when (action) {
            KeyEvent.ACTION_DOWN -> {
                if (triggerDown) return true
                onTriggerPressed(cfg)
            }
            KeyEvent.ACTION_UP -> {
                if (!triggerDown) return true
                onTriggerReleased(cfg)
            }
        }
        return true
    }

    private fun handleComboEvent(
        cfg: ShortcutTriggerConfig,
        keyCode: Int,
        action: Int,
        repeatCount: Int,
    ): Boolean {
        val comboSet = cfg.comboKeyCodes.toSet()
        if (keyCode !in comboSet) return false
        if (repeatCount > 0) return triggerDown

        when (action) {
            KeyEvent.ACTION_DOWN -> {
                pressedPhysicalKeys.add(keyCode)
                if (!triggerDown && pressedPhysicalKeys.containsAll(comboSet)) {
                    onTriggerPressed(cfg)
                    return true
                }
                return false
            }
            KeyEvent.ACTION_UP -> {
                pressedPhysicalKeys.remove(keyCode)
                if (triggerDown) {
                    onTriggerReleased(cfg)
                    return true
                }
                return false
            }
        }
        return false
    }

    private fun onTriggerPressed(cfg: ShortcutTriggerConfig) {
        triggerDown = true
        longPressFired = false
        // Cancel any pending multi-click commit while another click is being entered.
        multiClickCommitJob?.cancel()
        multiClickCommitJob = null

        // Only allow long-press on the first press of a sequence (clickCount == 0).
        longPressJob?.cancel()
        if (clickCount == 0) {
            val threshold = cfg.longPressMs
            longPressJob =
                scope.launch {
                    delayFn(threshold)
                    if (triggerDown && !longPressFired) {
                        longPressFired = true
                        clickCount = 0
                        onAction(ShortcutAction.OpenQuickCustomizationMenu)
                    }
                }
        }
    }

    private fun onTriggerReleased(cfg: ShortcutTriggerConfig) {
        triggerDown = false
        longPressJob?.cancel()
        longPressJob = null

        if (longPressFired) {
            longPressFired = false
            return
        }

        val now = clockMs()
        if (clickCount > 0 && (now - lastReleaseMs) > cfg.multiClickWindowMs) {
            // Stale sequence safety reset
            clickCount = 0
        }

        clickCount = (clickCount + 1).coerceAtMost(MAX_CLICKS)
        lastReleaseMs = now

        if (clickCount >= MAX_CLICKS) {
            // 4th click commits immediately with zero extra latency!
            commitPendingClicks()
        } else {
            val windowMs = cfg.multiClickWindowMs
            multiClickCommitJob?.cancel()
            multiClickCommitJob =
                scope.launch {
                    delayFn(windowMs)
                    commitPendingClicks()
                }
        }
    }

    private fun commitPendingClicks() {
        multiClickCommitJob?.cancel()
        multiClickCommitJob = null
        val count = clickCount
        clickCount = 0
        if (count in 1..MAX_CLICKS) {
            onAction(ShortcutAction.SwitchDsLayout(DsLayoutMode.fromClicks(count), count))
        }
    }

    /** Helper for deterministic unit testing without wall-clock sleeps. */
    internal fun pendingClickCount(): Int = clickCount

    companion object {
        const val MAX_CLICKS = 4

        /** Candidate single-button triggers safely available across Android HID/XInput controllers. */
        val RECOMMENDED_TRIGGERS: List<Pair<Int, String>> =
            listOf(
                KeyEvent.KEYCODE_BUTTON_L2 to "L2 / LT (Consigliato per DS)",
                KeyEvent.KEYCODE_BUTTON_R2 to "R2 / RT",
                KeyEvent.KEYCODE_BUTTON_THUMBL to "L3 (Click Stick SX)",
                KeyEvent.KEYCODE_BUTTON_THUMBR to "R3 (Click Stick DX)",
                KeyEvent.KEYCODE_BUTTON_C to "C / Extra",
                KeyEvent.KEYCODE_BUTTON_Z to "Z / Extra",
                KeyEvent.KEYCODE_BUTTON_SELECT to "Select / View",
            )

        /** Safe fallback 2-button combos when special controller keys are OS-intercepted. */
        val RECOMMENDED_COMBOS: List<Pair<List<Int>, String>> =
            listOf(
                listOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_R1) to "Select + R1",
                listOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_L1) to "Select + L1",
                listOf(KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1) to "L1 + R1",
                listOf(KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_R1) to "L3 + R1",
            )

        fun keyLabel(keyCode: Int): String =
            when (keyCode) {
                KeyEvent.KEYCODE_BUTTON_L1 -> "L1"
                KeyEvent.KEYCODE_BUTTON_R1 -> "R1"
                KeyEvent.KEYCODE_BUTTON_L2 -> "L2"
                KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
                KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
                KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
                KeyEvent.KEYCODE_BUTTON_SELECT -> "Select"
                KeyEvent.KEYCODE_BUTTON_START -> "Start"
                KeyEvent.KEYCODE_BUTTON_A -> "A"
                KeyEvent.KEYCODE_BUTTON_B -> "B"
                KeyEvent.KEYCODE_BUTTON_X -> "X"
                KeyEvent.KEYCODE_BUTTON_Y -> "Y"
                KeyEvent.KEYCODE_BUTTON_C -> "C"
                KeyEvent.KEYCODE_BUTTON_Z -> "Z"
                KeyEvent.KEYCODE_BUTTON_MODE -> "Home/Mode"
                else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_BUTTON_").removePrefix("KEYCODE_")
            }

        fun formatTriggerSummary(cfg: ShortcutTriggerConfig): String =
            if (cfg.useCombo && cfg.comboKeyCodes.size >= 2) {
                cfg.comboKeyCodes.joinToString(" + ") { keyLabel(it) }
            } else {
                keyLabel(cfg.triggerKeyCode)
            }
    }
}
