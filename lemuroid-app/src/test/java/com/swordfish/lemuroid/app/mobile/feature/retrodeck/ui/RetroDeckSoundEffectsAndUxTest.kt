package com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RetroDeckSoundEffectsAndUxTest {
    @Test
    fun wavEncodingProducesValidPcm16MonoHeaderForAllSfx() {
        for (sfx in RetroDeckSoundEffects.Sfx.entries) {
            val samples = RetroDeckSoundEffects.synthesize(sfx)
            assertTrue("SFX $sfx should have samples", samples.isNotEmpty())
            val wav = RetroDeckSoundEffects.encodeWavPcm16Mono(samples, RetroDeckSoundEffects.SAMPLE_RATE)
            assertEquals(44 + samples.size * 2, wav.size)
            assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
            assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
            assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
            assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
            val bb = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(36 + samples.size * 2, bb.getInt(4))
            assertEquals(1.toShort(), bb.getShort(20)) // PCM
            assertEquals(1.toShort(), bb.getShort(22)) // mono
            assertEquals(RetroDeckSoundEffects.SAMPLE_RATE, bb.getInt(24))
            assertEquals(16.toShort(), bb.getShort(34))
            assertEquals(samples.size * 2, bb.getInt(40))
        }
    }

    @Test
    fun burstPlayWithoutInitIsSafeAndNeverThrows() {
        repeat(100) {
            RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TICK)
        }
    }

    @Test
    fun soundEffectsUsesBoundedSoundPoolInsteadOfPerClickAudioTrack() {
        val src =
            resolveRepoFile(
                "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/ui/RetroDeckSoundEffects.kt",
            ).readText()
        assertTrue(src.contains("SoundPool.Builder()"))
        assertTrue(src.contains(".setMaxStreams(MAX_STREAMS)"))
        assertEquals(4, RetroDeckSoundEffects.MAX_STREAMS)
        assertFalse(src.contains("AudioTrack.Builder()"))
    }

    @Test
    fun kairoPanelHasNoDoubleTapLaunchAndListenersAreLifecycleScoped() {
        val panel =
            resolveRepoFile(
                "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/home/KairoGamePanel.kt",
            ).readText()
        assertFalse(panel.contains("onDoubleTap"))
        assertFalse(panel.contains("onActivatePanel"))

        val home =
            resolveRepoFile(
                "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/home/RetroDeckHomeScreen.kt",
            ).readText()
        assertFalse(home.contains("onActivatePanel"))
        assertTrue(home.contains("if (viewModel.detailsGame.value?.id != game.id)"))

        for (relPath in listOf(
            "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/system/RetroDeckSystemStatus.kt",
            "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/settings/RetroDeckSettingsScreen.kt",
            "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/dock/KairoAppsPage.kt",
            "lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/dock/KairoControllerPage.kt",
        )) {
            val content = resolveRepoFile(relPath).readText()
            assertTrue("$relPath must observe ON_START", content.contains("Lifecycle.Event.ON_START"))
            assertTrue("$relPath must observe ON_STOP", content.contains("Lifecycle.Event.ON_STOP"))
        }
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
