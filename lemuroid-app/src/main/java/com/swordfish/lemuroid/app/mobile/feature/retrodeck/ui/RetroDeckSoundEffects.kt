/*
 * RetroDeckSoundEffects.kt
 *
 * Lightweight, zero-asset synthesized Y2K console UI sound effects.
 * Plays asynchronously off the main thread and respects user preference.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object RetroDeckSoundEffects {
    private const val SAMPLE_RATE = 22050
    private val executor = Executors.newSingleThreadExecutor()

    enum class Sfx {
        TICK,
        CONFIRM,
        BACK,
        TAB,
        BOOT,
    }

    private val cache = mutableMapOf<Sfx, ShortArray>()

    fun play(sfx: Sfx) {
        if (!RetroDeckPreferences.uiSfxEnabled.value) return
        executor.execute {
            runCatching {
                val samples = synchronized(cache) { cache.getOrPut(sfx) { synthesize(sfx) } }
                val track =
                    AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build(),
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build(),
                        )
                        .setBufferSizeInBytes(samples.size * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                track.write(samples, 0, samples.size)
                track.setNotificationMarkerPosition(samples.size)
                track.setPlaybackPositionUpdateListener(
                    object : AudioTrack.OnPlaybackPositionUpdateListener {
                        override fun onMarkerReached(audioTrack: AudioTrack?) {
                            audioTrack?.release()
                        }

                        override fun onPeriodicNotification(audioTrack: AudioTrack?) = Unit
                    },
                )
                track.play()
            }
        }
    }

    private fun synthesize(sfx: Sfx): ShortArray =
        when (sfx) {
            Sfx.TICK -> tone(freqStart = 920.0, freqEnd = 780.0, durationMs = 26, volume = 0.14)
            Sfx.CONFIRM ->
                concat(
                    tone(freqStart = 660.0, freqEnd = 660.0, durationMs = 45, volume = 0.18),
                    tone(freqStart = 990.0, freqEnd = 1040.0, durationMs = 75, volume = 0.16),
                )
            Sfx.BACK -> tone(freqStart = 520.0, freqEnd = 330.0, durationMs = 68, volume = 0.15)
            Sfx.TAB -> tone(freqStart = 540.0, freqEnd = 820.0, durationMs = 42, volume = 0.12)
            Sfx.BOOT ->
                concat(
                    tone(freqStart = 523.25, freqEnd = 523.25, durationMs = 95, volume = 0.18),
                    tone(freqStart = 659.25, freqEnd = 659.25, durationMs = 95, volume = 0.18),
                    tone(freqStart = 783.99, freqEnd = 1046.50, durationMs = 260, volume = 0.20),
                )
        }

    private fun tone(
        freqStart: Double,
        freqEnd: Double,
        durationMs: Int,
        volume: Double,
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = freqStart + (freqEnd - freqStart) * t
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val attack = (i / (SAMPLE_RATE * 0.004)).coerceAtMost(1.0)
            val decay = exp(-3.8 * t)
            val sample = (sin(phase) + 0.18 * sin(phase * 2.0)) * attack * decay * volume
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun concat(vararg chunks: ShortArray): ShortArray {
        val total = chunks.sumOf { it.size }
        val result = ShortArray(total)
        var offset = 0
        for (chunk in chunks) {
            chunk.copyInto(result, offset)
            offset += chunk.size
        }
        return result
    }
}
