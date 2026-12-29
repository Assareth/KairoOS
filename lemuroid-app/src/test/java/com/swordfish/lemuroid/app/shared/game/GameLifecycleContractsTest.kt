package com.swordfish.lemuroid.app.shared.game

import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel.BackAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GameLifecycleContractsTest {
    @Test
    fun tvModeNeverRoutesBackToInvisibleKairoQuickMenu() {
        assertEquals(
            BackAction.ASK_EXIT,
            BaseGameScreenViewModel.resolveBackAction(
                useRetroDeckOverlays = false,
                overlayOpen = false,
                touchMenuHidden = false,
            ),
        )
        assertEquals(
            BackAction.ASK_EXIT,
            BaseGameScreenViewModel.resolveBackAction(
                useRetroDeckOverlays = false,
                overlayOpen = true,
                touchMenuHidden = false,
            ),
        )
        assertEquals(
            BackAction.OPEN_FULL_MENU,
            BaseGameScreenViewModel.resolveBackAction(
                useRetroDeckOverlays = false,
                overlayOpen = false,
                touchMenuHidden = true,
            ),
        )
    }

    @Test
    fun mobileModeDismissesOverlayOrOpensQuickMenu() {
        assertEquals(
            BackAction.DISMISS_OVERLAY,
            BaseGameScreenViewModel.resolveBackAction(
                useRetroDeckOverlays = true,
                overlayOpen = true,
                touchMenuHidden = false,
            ),
        )
        assertEquals(
            BackAction.OPEN_QUICK_MENU,
            BaseGameScreenViewModel.resolveBackAction(
                useRetroDeckOverlays = true,
                overlayOpen = false,
                touchMenuHidden = false,
            ),
        )
        assertEquals(
            BackAction.OPEN_QUICK_MENU,
            BaseGameScreenViewModel.resolveBackAction(
                useRetroDeckOverlays = true,
                overlayOpen = false,
                touchMenuHidden = true,
            ),
        )
    }

    @Test
    fun manifestIncludesGrammaticalGenderOnGameActivities() {
        val manifest = resolveRepoFile("lemuroid-app/src/main/AndroidManifest.xml").readText()
        for (activity in listOf(
            "com.swordfish.lemuroid.app.shared.game.ExternalGameLauncherActivity",
            "com.swordfish.lemuroid.app.mobile.feature.game.GameActivity",
            ".app.tv.game.TVGameActivity",
        )) {
            val blockStart = manifest.indexOf("android:name=\"$activity\"")
            assertTrue("Missing manifest entry for $activity", blockStart >= 0)
            val blockEnd = manifest.indexOf(">", blockStart)
            val header = manifest.substring(blockStart, blockEnd)
            assertTrue(
                "Activity $activity must handle grammaticalGender in configChanges",
                header.contains("grammaticalGender"),
            )
        }
    }

    @Test
    fun tvActivityDisablesRetroDeckOverlaysAndBackgroundSaveUsesEmulationThread() {
        val tvActivity =
            resolveRepoFile(
                "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/tv/game/TVGameActivity.kt",
            ).readText()
        assertTrue(tvActivity.contains("override val useRetroDeckOverlays: Boolean = false"))

        val vm =
            resolveRepoFile(
                "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/shared/game/BaseGameScreenViewModel.kt",
            ).readText()
        assertTrue(vm.contains("useEmulationThread = true"))
        assertTrue(vm.contains("boundedTimeoutMs = BACKGROUND_SAVE_GL_TIMEOUT_MS"))

        val baseActivity =
            resolveRepoFile(
                "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/shared/game/BaseGameActivity.kt",
            ).readText()
        assertTrue(baseActivity.contains("baseGameScreenViewModel.prepareForRecreation()"))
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
