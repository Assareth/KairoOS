package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class G09EditorsAndNoBlurTest {
    private class InMemoryStorage : KeyValueStorage {
        private val strings = mutableMapOf<String, String>()
        private val bools = mutableMapOf<String, Boolean>()

        override fun getString(key: String): String? = strings[key]

        override fun putString(
            key: String,
            value: String,
        ) {
            strings[key] = value
        }

        override fun putBoolean(
            key: String,
            value: Boolean,
        ) {
            bools[key] = value
        }

        override fun remove(key: String) {
            strings.remove(key)
            bools.remove(key)
        }
    }

    @Test
    fun updatingGlobalOpacityAndScalePreservesExistingPerButtonCustomizations() {
        val store = RetroDeckGameplayPrefsStore(InMemoryStorage())
        val customBtn = VirtualButtonTransform(offsetX = 0.12f, offsetY = -0.08f, scale = 1.25f)
        store.updateTier(PersistenceTier.GLOBAL, "gba", "") {
            it.copy(virtualControls = VirtualControlsConfig(buttons = mapOf("btn_a" to customBtn)))
        }

        val updated =
            store.updateTier(PersistenceTier.GLOBAL, "gba", "") { cur ->
                val base = cur.virtualControls ?: VirtualControlsConfig()
                cur.copy(virtualControls = base.copy(globalOpacity = 0.55f, globalScale = 1.15f))
            }

        assertEquals(0.55f, updated.virtualControls.globalOpacity, 0.001f)
        assertEquals(1.15f, updated.virtualControls.globalScale, 0.001f)
        assertEquals(customBtn, updated.virtualControls.buttons["btn_a"])
    }

    @Test
    fun touchAndMiniScreenEditorsUseStablePointerInputKeysAndNoBlurOnGameMenu() {
        val touchEditor =
            resolveRepoFile(
                "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/gameplay/RetroDeckTouchEditor.kt",
            ).readText()
        assertTrue(touchEditor.contains(".pointerInput(Unit)"))
        assertTrue(touchEditor.contains("rememberUpdatedState(placed)"))
        assertFalse(touchEditor.contains(".pointerInput(placed, surfaceSize)"))

        val miniEditor =
            resolveRepoFile(
                "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/gameplay/RetroDeckMiniScreenEditor.kt",
            ).readText()
        assertTrue(miniEditor.contains(".pointerInput(Unit)"))
        assertTrue(miniEditor.contains("rememberUpdatedState(composition)"))
        assertTrue(miniEditor.contains("remember { PathEffect.dashPathEffect"))
        assertFalse(miniEditor.contains(".pointerInput(config.dsLayoutMode, surfaceSize)"))

        val gameMenu =
            resolveRepoFile(
                "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/gamemenu/GameMenuActivity.kt",
            ).readText()
        assertFalse(gameMenu.contains("FLAG_BLUR_BEHIND"))
        assertFalse(gameMenu.contains("blurBehindRadius"))

        val mainActivity =
            resolveRepoFile(
                "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/main/MainActivity.kt",
            ).readText()
        assertFalse(mainActivity.contains("prewarmControllerGallery"))
        assertFalse(mainActivity.contains("SkinGalleryScreen"))
        assertTrue(mainActivity.contains("KairoTouchControlsSettingsScreen"))
    }

    private fun resolveRepoFile(relativePath: String): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, relativePath)
            if (candidate.exists()) return candidate
            dir = dir.parentFile
        }
        throw AssertionError("Could not locate $relativePath from ${File(".").absolutePath}")
    }
}
