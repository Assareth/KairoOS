/*
 * RetroDeckPerfOverlay.kt
 *
 * Lightweight, Steam Deck-inspired in-game core performance overlay.
 * Displays actual Libretro core metrics (core FPS, new video FPS when distinct,
 * emulation speed %, step-to-step frame time, pure core work time, 1% low,
 * audio dropouts, and pacing mode) — strictly distinct from SurfaceFlinger.
 *
 * Designed for minimal overhead on Galaxy A33 5G:
 * - Zero GPU blur shaders
 * - Zero per-frame listeners (polled at 2 Hz only while visible)
 * - Fixed-width tabular monospace numerals (no layout jitter)
 * - Allocation-free Canvas sparkline in Advanced mode
 * - Non-interactive (passes all touches through to game & controls)
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import java.util.Locale
import kotlin.math.roundToInt

enum class PerfStatusLevel {
    IDLE,
    GOOD,
    WARN,
    CRITICAL,
}

data class CorePerfMetrics(
    val coreFps: Float = 0f,
    val videoFps: Float = 0f,
    val contentFps: Float = 60f,
    val emulationSpeedPct: Float = 0f,
    val frameTimeMs: Float = 0f,
    val frameTimeMaxMs: Float = 0f,
    val coreWorkMs: Float = 0f,
    val coreWorkMaxMs: Float = 0f,
    val onePercentLowFps: Float = 0f,
    val screenRefreshRate: Float = 60f,
    val frameSpeed: Int = 1,
    val audioDropouts: Int = 0,
    val usingVSync: Boolean = false,
    val soundPaced: Boolean = false,
    val historyCount: Int = 0,
    val sampleSeq: Int = 0,
    val valid: Boolean = false,
) {
    val status: PerfStatusLevel
        get() = statusForSpeed(emulationSpeedPct = emulationSpeedPct, valid = valid, frameSpeed = frameSpeed)

    val showSeparateVideoFps: Boolean
        get() = shouldShowSeparateVideoFps(coreFps = coreFps, videoFps = videoFps, valid = valid)

    val targetFrameTimeMs: Float
        get() = if (contentFps > 1f) 1000f / contentFps else 16.67f

    companion object {
        const val VALUES_SIZE = 16
        const val HISTORY_SIZE = 48

        fun fromRawArrays(values: FloatArray): CorePerfMetrics {
            require(values.size >= VALUES_SIZE) { "values array must have length >= $VALUES_SIZE" }
            return CorePerfMetrics(
                coreFps = values[0].coerceAtLeast(0f),
                videoFps = values[1].coerceAtLeast(0f),
                contentFps = values[2].coerceAtLeast(0f),
                emulationSpeedPct = values[3].coerceAtLeast(0f),
                frameTimeMs = values[4].coerceAtLeast(0f),
                frameTimeMaxMs = values[5].coerceAtLeast(0f),
                coreWorkMs = values[6].coerceAtLeast(0f),
                coreWorkMaxMs = values[7].coerceAtLeast(0f),
                onePercentLowFps = values[8].coerceAtLeast(0f),
                screenRefreshRate = values[9].coerceAtLeast(0f),
                frameSpeed = values[10].roundToInt().coerceAtLeast(1),
                audioDropouts = values[11].roundToInt().coerceAtLeast(0),
                usingVSync = values[12] >= 0.5f,
                soundPaced = values[13] >= 0.5f,
                historyCount = values[14].roundToInt().coerceIn(0, HISTORY_SIZE),
                sampleSeq = values[15].roundToInt().coerceAtLeast(0),
                valid = true,
            )
        }

        fun statusForSpeed(
            emulationSpeedPct: Float,
            valid: Boolean,
            frameSpeed: Int = 1,
        ): PerfStatusLevel {
            if (!valid || emulationSpeedPct <= 0f) return PerfStatusLevel.IDLE
            val targetPct = 100f * frameSpeed.coerceAtLeast(1)
            val ratio = emulationSpeedPct / targetPct
            return when {
                ratio >= 0.92f -> PerfStatusLevel.GOOD
                ratio >= 0.72f -> PerfStatusLevel.WARN
                else -> PerfStatusLevel.CRITICAL
            }
        }

        /**
         * Returns true when new video frames arrive noticeably slower than core steps
         * (e.g., native 30 FPS game running on a 60 Hz core step loop).
         */
        fun shouldShowSeparateVideoFps(
            coreFps: Float,
            videoFps: Float,
            valid: Boolean,
        ): Boolean {
            if (!valid || coreFps < 10f || videoFps <= 0.1f) return false
            return videoFps < coreFps * 0.85f
        }

        fun formatOneDecimal(value: Float): String =
            if (value.isFinite()) String.format(Locale.US, "%.1f", value) else "--.-"

        fun formatPercent(value: Float): String =
            if (value.isFinite()) "${value.roundToInt()}%" else "--%"
    }
}

private val OverlayBg = Color(0xC2061522)
private val StatusGood = Color(0xFF4ADE80)
private val StatusWarn = Color(0xFFFBBF24)
private val StatusCrit = Color(0xFFF87171)
private val StatusIdle = KairoGlass.Muted
private val TargetLineColor = Color(0x88FFFFFF)
private val DashedEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)

private val TabularStyle =
    TextStyle(
        fontFamily = FontFamily.Monospace,
        fontFeatureSettings = "tnum",
        fontWeight = FontWeight.Bold,
    )

private fun statusColor(level: PerfStatusLevel): Color =
    when (level) {
        PerfStatusLevel.GOOD -> StatusGood
        PerfStatusLevel.WARN -> StatusWarn
        PerfStatusLevel.CRITICAL -> StatusCrit
        PerfStatusLevel.IDLE -> StatusIdle
    }

@Composable
fun RetroDeckPerfOverlay(
    mode: PerfOverlayMode,
    metrics: CorePerfMetrics,
    frameTimeHistory: FloatArray,
    modifier: Modifier = Modifier,
) {
    if (mode == PerfOverlayMode.OFF) return

    val dotColor = statusColor(metrics.status)

    when (mode) {
        PerfOverlayMode.OFF -> Unit

        PerfOverlayMode.MINIMAL -> {
            val shape = RoundedCornerShape(8.dp)
            Row(
                modifier =
                    modifier
                        .clip(shape)
                        .background(OverlayBg, shape)
                        .border(KairoGlass.BorderWidth, KairoGlass.Edge, shape)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .background(dotColor, CircleShape),
                )
                Text(
                    text = if (metrics.valid) CorePerfMetrics.formatOneDecimal(metrics.coreFps) else "--.-",
                    style = TabularStyle,
                    fontSize = 12.sp,
                    color = dotColor,
                )
                Text(
                    text = "FPS",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KairoGlass.Secondary,
                )
            }
        }

        PerfOverlayMode.STANDARD -> {
            val shape = RoundedCornerShape(9.dp)
            Row(
                modifier =
                    modifier
                        .clip(shape)
                        .background(OverlayBg, shape)
                        .border(KairoGlass.BorderWidth, KairoGlass.Edge, shape)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .background(dotColor, CircleShape),
                )
                Text(
                    text = "CORE",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = KairoGlass.Accent,
                    letterSpacing = 0.5.sp,
                )
                MetricInline(
                    value = if (metrics.valid) CorePerfMetrics.formatOneDecimal(metrics.coreFps) else "--.-",
                    unit = "FPS",
                    valueColor = dotColor,
                )
                if (metrics.showSeparateVideoFps) {
                    MetricInline(
                        value = CorePerfMetrics.formatOneDecimal(metrics.videoFps),
                        unit = "VID",
                        valueColor = KairoGlass.Ink,
                    )
                }
                MetricInline(
                    value = if (metrics.valid) CorePerfMetrics.formatPercent(metrics.emulationSpeedPct) else "--%",
                    unit = if (metrics.frameSpeed > 1) "${metrics.frameSpeed}×" else "SPD",
                    valueColor = dotColor,
                )
                MetricInline(
                    value = if (metrics.valid) CorePerfMetrics.formatOneDecimal(metrics.frameTimeMs) else "--.-",
                    unit = "ms",
                    valueColor = KairoGlass.Ink,
                )
            }
        }

        PerfOverlayMode.ADVANCED -> {
            val shape = RoundedCornerShape(10.dp)
            Column(
                modifier =
                    modifier
                        .width(204.dp)
                        .clip(shape)
                        .background(OverlayBg, shape)
                        .border(KairoGlass.BorderWidth, KairoGlass.Edge, shape)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Header: explicitly distinguish Core metrics from SurfaceFlinger
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(6.dp)
                                    .background(dotColor, CircleShape),
                        )
                        Text(
                            text = "CORE ≠ SF",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = KairoGlass.Accent,
                            letterSpacing = 0.5.sp,
                        )
                    }
                    val paceTag =
                        buildString {
                            if (metrics.frameSpeed > 1) {
                                append("FF ${metrics.frameSpeed}× · ")
                            }
                            append(
                                when {
                                    metrics.soundPaced -> "AUDIO"
                                    metrics.usingVSync -> "VSYNC"
                                    else -> "CLOCK"
                                },
                            )
                        }
                    Text(
                        text = paceTag,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = KairoGlass.Secondary,
                    )
                }

                // Core FPS & Speed rows
                MetricRow(
                    label = "CORE FPS",
                    value =
                        if (metrics.valid) {
                            "${CorePerfMetrics.formatOneDecimal(metrics.coreFps)}/${CorePerfMetrics.formatOneDecimal(metrics.contentFps)}"
                        } else {
                            "--.-"
                        },
                    valueColor = dotColor,
                )
                if (metrics.showSeparateVideoFps) {
                    MetricRow(
                        label = "NEW VID",
                        value = "${CorePerfMetrics.formatOneDecimal(metrics.videoFps)} FPS",
                        valueColor = KairoGlass.Ink,
                    )
                }
                MetricRow(
                    label = "SPEED",
                    value = if (metrics.valid) CorePerfMetrics.formatPercent(metrics.emulationSpeedPct) else "--%",
                    valueColor = dotColor,
                )
                MetricRow(
                    label = "STEP FT",
                    value =
                        if (metrics.valid) {
                            "${CorePerfMetrics.formatOneDecimal(metrics.frameTimeMs)} / ${CorePerfMetrics.formatOneDecimal(metrics.frameTimeMaxMs)}ms"
                        } else {
                            "--.-"
                        },
                    valueColor = KairoGlass.Ink,
                )
                MetricRow(
                    label = "CORE WRK",
                    value =
                        if (metrics.valid) {
                            "${CorePerfMetrics.formatOneDecimal(metrics.coreWorkMs)} / ${CorePerfMetrics.formatOneDecimal(metrics.coreWorkMaxMs)}ms"
                        } else {
                            "--.-"
                        },
                    valueColor = KairoGlass.Secondary,
                )
                MetricRow(
                    label = "1% LOW",
                    value = if (metrics.valid) "${CorePerfMetrics.formatOneDecimal(metrics.onePercentLowFps)} FPS" else "--.-",
                    valueColor =
                        if (metrics.valid && metrics.onePercentLowFps < metrics.contentFps * 0.7f) {
                            StatusWarn
                        } else {
                            KairoGlass.Ink
                        },
                )

                // Steam Deck-style frame time sparkline (step-to-step core intervals)
                FrameTimeSparkline(
                    history = frameTimeHistory,
                    historyCount = metrics.historyCount,
                    targetMs = metrics.targetFrameTimeMs,
                    sampleSeq = metrics.sampleSeq,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .padding(top = 2.dp),
                )

                // Footer: dropouts + display rate context
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "DROP ${metrics.audioDropouts}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (metrics.audioDropouts > 0) StatusWarn else KairoGlass.Muted,
                    )
                    Text(
                        text = "DISP ${metrics.screenRefreshRate.roundToInt()}Hz",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        color = KairoGlass.Muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricInline(
    value: String,
    unit: String,
    valueColor: Color,
) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = TabularStyle,
            fontSize = 11.5.sp,
            color = valueColor,
        )
        Text(
            text = unit,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.5.sp,
            color = KairoGlass.Secondary,
            modifier = Modifier.padding(bottom = 1.dp),
        )
    }
}

@Composable
private fun MetricRow(
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            color = KairoGlass.Muted,
        )
        Text(
            text = value,
            style = TabularStyle,
            fontSize = 10.sp,
            color = valueColor,
        )
    }
}

@Composable
private fun FrameTimeSparkline(
    history: FloatArray,
    historyCount: Int,
    targetMs: Float,
    sampleSeq: Int,
    modifier: Modifier = Modifier,
) {
    // Reading sampleSeq ensures the sparkline redraws when the reused float buffer updates.
    val seq = sampleSeq
    val graphBg = Color(0x55000000)
    Canvas(
        modifier =
            modifier
                .clip(RoundedCornerShape(4.dp))
                .background(graphBg),
    ) {
        @Suppress("UNUSED_EXPRESSION")
        seq

        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val maxMs = (targetMs * 2.5f).coerceAtLeast(33.3f)
        val targetY = (h - (targetMs / maxMs).coerceIn(0f, 1f) * h)
        drawLine(
            color = TargetLineColor,
            start = Offset(0f, targetY),
            end = Offset(w, targetY),
            strokeWidth = 1f,
            pathEffect = DashedEffect,
        )

        val count = historyCount.coerceIn(0, history.size)
        if (count == 0) return@Canvas

        val slots = CorePerfMetrics.HISTORY_SIZE
        val barWidth = w / slots.toFloat()
        val drawWidth = (barWidth - 0.8f).coerceAtLeast(1f)
        val startSlot = slots - count

        for (i in 0 until count) {
            val ms = history[i].coerceAtLeast(0f)
            val norm = (ms / maxMs).coerceIn(0.05f, 1f)
            val barH = norm * h
            val color =
                when {
                    ms <= targetMs * 1.15f -> StatusGood
                    ms <= targetMs * 1.65f -> StatusWarn
                    else -> StatusCrit
                }
            drawRect(
                color = color,
                topLeft = Offset((startSlot + i) * barWidth, h - barH),
                size = Size(drawWidth, barH),
            )
        }
    }
}
