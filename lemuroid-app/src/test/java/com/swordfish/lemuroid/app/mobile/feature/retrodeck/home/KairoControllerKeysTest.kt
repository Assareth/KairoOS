package com.swordfish.lemuroid.app.mobile.feature.retrodeck.home

import android.view.KeyEvent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.RetroDeckControllerKeys
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KairoControllerKeysTest {
    @After
    fun tearDown() {
        RetroDeckControllerKeys.clearHandledKeys()
    }

    @Test
    fun panelButtonRejectsNonConfirmGamepadKeys() {
        assertTrue(isDisallowedPanelButtonKey(KeyEvent.KEYCODE_BUTTON_B))
        assertTrue(isDisallowedPanelButtonKey(KeyEvent.KEYCODE_BUTTON_X))
        assertTrue(isDisallowedPanelButtonKey(KeyEvent.KEYCODE_BUTTON_Y))
        assertTrue(isDisallowedPanelButtonKey(KeyEvent.KEYCODE_BUTTON_START))
        assertTrue(isDisallowedPanelButtonKey(KeyEvent.KEYCODE_BUTTON_SELECT))
        assertTrue(isDisallowedPanelButtonKey(KeyEvent.KEYCODE_BUTTON_L1))
        assertTrue(isDisallowedPanelButtonKey(KeyEvent.KEYCODE_BUTTON_R1))

        assertFalse(isDisallowedPanelButtonKey(KeyEvent.KEYCODE_BUTTON_A))
        assertFalse(isDisallowedPanelButtonKey(KeyEvent.KEYCODE_DPAD_CENTER))
        assertFalse(isDisallowedPanelButtonKey(KeyEvent.KEYCODE_ENTER))
        assertFalse(isDisallowedPanelButtonKey(KeyEvent.KEYCODE_NUMPAD_ENTER))
    }

    @Test
    fun controllerKeysPairsDownAndUpAndSuppressesRepeat() {
        var bCount = 0
        var xCount = 0
        val dispatch: (Int) -> Boolean = { keyCode ->
            when (keyCode) {
                KeyEvent.KEYCODE_BUTTON_B -> {
                    bCount++
                    true
                }
                KeyEvent.KEYCODE_BUTTON_X -> {
                    xCount++
                    true
                }
                else -> false
            }
        }

        assertTrue(RetroDeckControllerKeys.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_B, 0) { dispatch(KeyEvent.KEYCODE_BUTTON_B) })
        assertTrue(RetroDeckControllerKeys.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_B, 1) { dispatch(KeyEvent.KEYCODE_BUTTON_B) })
        assertTrue(RetroDeckControllerKeys.handleKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_B, 0) { dispatch(KeyEvent.KEYCODE_BUTTON_B) })
        assertFalse(RetroDeckControllerKeys.handleKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_B, 0) { dispatch(KeyEvent.KEYCODE_BUTTON_B) })
        assertEquals(1, bCount)

        assertTrue(RetroDeckControllerKeys.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_X, 0) { dispatch(KeyEvent.KEYCODE_BUTTON_X) })
        assertTrue(RetroDeckControllerKeys.handleKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_X, 0) { dispatch(KeyEvent.KEYCODE_BUTTON_X) })
        assertEquals(1, xCount)

        assertFalse(RetroDeckControllerKeys.handleKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A, 0) { dispatch(KeyEvent.KEYCODE_BUTTON_A) })
        assertFalse(RetroDeckControllerKeys.handleKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_A, 0) { dispatch(KeyEvent.KEYCODE_BUTTON_A) })
    }
}
