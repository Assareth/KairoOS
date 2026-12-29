/*
 * RetroDeckSoundEffects.kt
 *
 * Lightweight, zero-asset synthesized Y2K console UI sound effects backed by a bounded SoundPool.
 * Eliminates per-click AudioTrack allocations and Looper-less position listener leaks.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object RetroDeckSoundEffects {
    internal const val SAMPLE_RATE = 22050
    internal const val MAX_STREAMS = 4
    private const val SFX_DIR_NAME = "kairo-sfx"

    private val executor = Executors.newSingleThreadExecutor()
    private val initialized = AtomicBoolean(false)
    private val lock = Any()

    @Volatile
    private var soundPool: SoundPool? = null
    private val sampleIds = ConcurrentHashMap<Sfx, Int>()
    private val loadedSampleIds = ConcurrentHashMap<Int, Boolean>()

    enum class Sfx {
        TICK,
        CONFIRM,
        BACK,
        TAB,
        BOOT,
    }

    /** Initializes SoundPool and prepares synthesized WAV assets off the main thread. Safe to call repeatedly. */
    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        executor.execute {
            runCatching {
                val pool =
                    SoundPool.Builder()
                        .setMaxStreams(MAX_STREAMS)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build(),
                        )
                        .build()
                pool.setOnLoadCompleteListener { loadedPool, sampleId, status ->
                    if (status == 0) {
                        synchronized(lock) {
                            if (soundPool === loadedPool) {
                                loadedSampleIds[sampleId] = true
                            }
                        }
                    }
                }
                val dir = File(appContext.cacheDir, SFX_DIR_NAME).apply { mkdirs() }
                synchronized(lock) {
                    if (!initialized.get()) {
                        pool.release()
                        return@execute
                    }
                    soundPool = pool
                }
                Sfx.entries.forEach { sfx ->
                    val wavFile = File(dir, "${sfx.name.lowercase()}.wav")
                    if (!wavFile.exists() || wavFile.length() <= WAV_HEADER_SIZE) {
                        val wavBytes = encodeWavPcm16Mono(synthesize(sfx), SAMPLE_RATE)
                        val tmpFile = File(dir, "${sfx.name.lowercase()}.wav.tmp")
                        tmpFile.writeBytes(wavBytes)
                        if (!tmpFile.renameTo(wavFile)) {
                            wavFile.writeBytes(wavBytes)
                            tmpFile.delete()
                        }
                    }
                    val stillActive =
                        synchronized(lock) {
                            initialized.get() && soundPool === pool
                        }
                    if (!stillActive) return@execute
                    val sampleId = pool.load(wavFile.absolutePath, 1)
                    if (sampleId != 0) {
                        synchronized(lock) {
                            if (initialized.get() && soundPool === pool) {
                                sampleIds[sfx] = sampleId
                            }
                        }
                    }
                }
            }.onFailure {
                initialized.set(false)
            }
        }
    }

    fun play(sfx: Sfx) {
        if (!RetroDeckPreferences.uiSfxEnabled.value) return
        val pool = soundPool ?: return
        val sampleId = sampleIds[sfx] ?: return
        if (loadedSampleIds[sampleId] != true) return
        runCatching {
            pool.play(sampleId, 1f, 1f, 1, 0, 1f)
        }
    }

    fun release() {
        val poolToRelease: SoundPool?
        synchronized(lock) {
            initialized.set(false)
            poolToRelease = soundPool
            soundPool = null
            sampleIds.clear()
            loadedSampleIds.clear()
        }
        runCatching { poolToRelease?.release() }
    }

    internal fun synthesize(sfx: Sfx): ShortArray =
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

    internal fun encodeWavPcm16Mono(
        samples: ShortArray,
        sampleRate: Int,
    ): ByteArray {
        val dataBytes = samples.size * 2
        val totalSize = WAV_HEADER_SIZE + dataBytes
        val out = ByteArrayOutputStream(totalSize)
        val header =
            ByteBuffer.allocate(WAV_HEADER_SIZE)
                .order(ByteOrder.LITTLE_ENDIAN)
                .apply {
                    put("RIFF".toByteArray(Charsets.US_ASCII))
                    putInt(36 + dataBytes)
                    put("WAVE".toByteArray(Charsets.US_ASCII))
                    put("fmt ".toByteArray(Charsets.US_ASCII))
                    putInt(16) // PCM chunk size
                    putShort(1) // PCM format
                    putShort(1) // mono
                    putInt(sampleRate)
                    putInt(sampleRate * 2) // byte rate
                    putShort(2) // block align
                    putShort(16) // bits per sample
                    put("data".toByteArray(Charsets.US_ASCII))
                    putInt(dataBytes)
                }
        out.write(header.array())
        val pcm = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { pcm.putShort(it) }
        out.write(pcm.array())
        return out.toByteArray()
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

    private const val WAV_HEADER_SIZE = 44
}
