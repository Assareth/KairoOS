/*
 * RetroDeckTouchOverlay.kt
 *
 * Lightweight, zero-jank translucent fullscreen virtual controls overlay,
 * DS mini-screen hairline border, Virtual Stylus precision cursor, and discreet
 * gameplay HUD banners. Uses Draw-phase graphicsLayer & drawWithCache to keep
 * recompositions at zero during active gameplay on Galaxy A33 5G (Exynos 1280).
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme

/**
 * Fullscreen translucent virtual controls + DS touch pass-through + mini-screen hairline border
 * + Virtual Stylus reticle rendered in a single lightweight Canvas layer.
 */
@Composable
fun RetroDeckGameplayCanvasOverlay(
    placedControls: List<PlacedVirtualControl>,
    router: RetroDeckMultiTouchRouter,
    composition: DualScreenComposition?,
    miniBorderOpacity: Float,
    stylusState: VirtualStylusState,
    editingActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val density = LocalDensity.current
    var redrawTick by remember { mutableIntStateOf(0) }

    val labelPaint =
        remember(density) {
            android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
            }
        }

    DisposableEffect(router) {
        onDispose { router.releaseAll() }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .then(
                    if (!editingActive) {
                        Modifier.pointerInput(router) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    var touched = false
                                    for (change in event.changes) {
                                        val id = change.id.value
                                        val pos = change.position
                                        when {
                                            change.pressed && !change.previousPressed -> {
                                                router.onPointerDown(id, pos.x, pos.y)
                                                touched = true
                                            }
                                            !change.pressed && change.previousPressed -> {
                                                router.onPointerUp(id)
                                                touched = true
                                            }
                                            change.pressed -> {
                                                router.onPointerMove(id, pos.x, pos.y)
                                                touched = true
                                            }
                                        }
                                    }
                                    if (touched) {
                                        redrawTick++
                                    }
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read tick so draw invalidates only on pointer press/release/move (zero idle redraws).
            @Suppress("UNUSED_VARIABLE")
            val tick = redrawTick

            // 1. Optional ultra-thin mini-screen hairline border (never bulky).
            val floating = composition?.floatingQuad
            if (floating != null && miniBorderOpacity > 0.01f) {
                val left = floating.dst.left * size.width
                val top = floating.dst.top * size.height
                val w = floating.dst.width * size.width
                val h = floating.dst.height * size.height
                val strokePx = 1.5.dp.toPx()
                drawRoundRect(
                    color = Color.Black.copy(alpha = (miniBorderOpacity * 0.65f).coerceIn(0f, 0.75f)),
                    topLeft = Offset(left - strokePx, top - strokePx),
                    size = Size(w + strokePx * 2f, h + strokePx * 2f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = strokePx * 1.4f),
                )
                drawRoundRect(
                    color = palette.accent.copy(alpha = miniBorderOpacity.coerceIn(0f, 1f)),
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    style = Stroke(width = strokePx),
                )
            }

            // 2. Translucent fullscreen virtual controls (single-pass vector draw, zero extra Compose nodes).
            if (!editingActive) {
                for (ctrl in placedControls) {
                    val isPressed = ctrl.spec.id in router.pressedControlIds
                    val steer = router.steerVectors[ctrl.spec.id]
                    drawVirtualControl(
                        ctrl = ctrl,
                        isPressed = isPressed,
                        steerX = steer?.first ?: 0f,
                        steerY = steer?.second ?: 0f,
                        accent = palette.accent,
                        labelPaint = labelPaint,
                    )
                }
            }

            // 3. Virtual Stylus precision reticle on DS/3DS touch screen.
            if (stylusState.isVisible && composition != null) {
                val (normX, normY) = composition.mapStylusNormalizedToDisplay(stylusState.u, stylusState.v)
                val cx = normX * size.width
                val cy = normY * size.height
                val outerR = if (stylusState.isTouching) 11.dp.toPx() else 14.dp.toPx()
                val ringColor = if (stylusState.isTouching) palette.accent else Color.White

                // Outer shadow ring for readability on both dark and bright games
                drawCircle(
                    color = Color.Black.copy(alpha = 0.55f),
                    radius = outerR + 1.5.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.dp.toPx()),
                )
                drawCircle(
                    color = ringColor.copy(alpha = 0.92f),
                    radius = outerR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.8.dp.toPx()),
                )
                if (stylusState.isTouching) {
                    drawCircle(
                        color = palette.accent.copy(alpha = 0.45f),
                        radius = outerR * 0.65f,
                        center = Offset(cx, cy),
                    )
                }
                // Crisp center nib
                drawCircle(
                    color = Color.White,
                    radius = 2.4.dp.toPx(),
                    center = Offset(cx, cy),
                )
            }
        }
    }
}

internal fun DrawScope.drawVirtualControl(
    ctrl: PlacedVirtualControl,
    isPressed: Boolean,
    steerX: Float,
    steerY: Float,
    accent: Color,
    labelPaint: android.graphics.Paint,
    selectedForEdit: Boolean = false,
) {
    val alpha = if (isPressed) (ctrl.opacity + 0.30f).coerceAtMost(0.92f) else ctrl.opacity
    val fillBase = if (isPressed) accent else Color(0xFF0E1622)
    val fillColor = fillBase.copy(alpha = (alpha * 0.68f).coerceIn(0.08f, 0.80f))
    val strokeColor =
        when {
            selectedForEdit -> Color(0xFF6AD4EE)
            isPressed -> Color.White.copy(alpha = (alpha + 0.25f).coerceAtMost(1f))
            else -> Color.White.copy(alpha = (alpha * 1.15f).coerceIn(0.18f, 0.85f))
        }
    val strokeW = if (selectedForEdit) 2.2.dp.toPx() else 1.4.dp.toPx()
    val cx = ctrl.centerX
    val cy = ctrl.centerY

    when (ctrl.spec.kind) {
        VirtualControlKind.DPAD -> {
            val r = minOf(ctrl.width, ctrl.height) * 0.5f
            val arm = r * 0.34f
            // Subtle outer guide ring
            drawCircle(
                color = Color(0xFF0A1018).copy(alpha = (alpha * 0.42f).coerceIn(0.06f, 0.55f)),
                radius = r,
                center = Offset(cx, cy),
            )
            // Horizontal bar
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(cx - r * 0.92f, cy - arm),
                size = Size(r * 1.84f, arm * 2f),
                cornerRadius = CornerRadius(arm * 0.45f, arm * 0.45f),
            )
            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(cx - r * 0.92f, cy - arm),
                size = Size(r * 1.84f, arm * 2f),
                cornerRadius = CornerRadius(arm * 0.45f, arm * 0.45f),
                style = Stroke(width = strokeW),
            )
            // Vertical bar
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(cx - arm, cy - r * 0.92f),
                size = Size(arm * 2f, r * 1.84f),
                cornerRadius = CornerRadius(arm * 0.45f, arm * 0.45f),
            )
            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(cx - arm, cy - r * 0.92f),
                size = Size(arm * 2f, r * 1.84f),
                cornerRadius = CornerRadius(arm * 0.45f, arm * 0.45f),
                style = Stroke(width = strokeW),
            )
            // Active direction highlight dot
            if (steerX != 0f || steerY != 0f) {
                drawCircle(
                    color = accent.copy(alpha = 0.85f),
                    radius = arm * 0.55f,
                    center = Offset(cx + steerX * r * 0.52f, cy + steerY * r * 0.52f),
                )
            }
        }

        VirtualControlKind.ANALOG_LEFT,
        VirtualControlKind.ANALOG_RIGHT,
        -> {
            val r = minOf(ctrl.width, ctrl.height) * 0.5f
            drawCircle(color = fillColor, radius = r, center = Offset(cx, cy))
            drawCircle(color = strokeColor, radius = r, center = Offset(cx, cy), style = Stroke(width = strokeW))
            val knobR = r * 0.46f
            val kx = cx + steerX * (r - knobR * 0.85f)
            val ky = cy + steerY * (r - knobR * 0.85f)
            drawCircle(
                color = (if (isPressed) accent else Color.White).copy(alpha = (alpha * 0.9f).coerceIn(0.20f, 0.88f)),
                radius = knobR,
                center = Offset(kx, ky),
            )
            drawCircle(
                color = strokeColor,
                radius = knobR,
                center = Offset(kx, ky),
                style = Stroke(width = strokeW),
            )
        }

        VirtualControlKind.FACE_BUTTON -> {
            val r = minOf(ctrl.width, ctrl.height) * 0.5f
            drawCircle(color = fillColor, radius = r, center = Offset(cx, cy))
            drawCircle(color = strokeColor, radius = r, center = Offset(cx, cy), style = Stroke(width = strokeW))
            labelPaint.color = android.graphics.Color.argb(((alpha * 1.45f).coerceIn(0.32f, 0.98f) * 255).toInt(), 255, 255, 255)
            labelPaint.textSize = r * 0.88f
            val textY = cy - (labelPaint.descent() + labelPaint.ascent()) * 0.5f
            drawContext.canvas.nativeCanvas.drawText(ctrl.spec.label, cx, textY, labelPaint)
        }

        VirtualControlKind.SHOULDER_BUTTON,
        VirtualControlKind.UTILITY_PILL,
        VirtualControlKind.SYSTEM_MENU,
        VirtualControlKind.SYSTEM_LAYOUT,
        -> {
            val cr = ctrl.height * 0.45f
            val pillFill =
                if (ctrl.spec.kind == VirtualControlKind.SYSTEM_LAYOUT || ctrl.spec.kind == VirtualControlKind.SYSTEM_MENU) {
                    Color(0xFF102033).copy(alpha = (alpha * 0.92f).coerceIn(0.22f, 0.82f))
                } else {
                    fillColor
                }
            drawRoundRect(
                color = pillFill,
                topLeft = Offset(ctrl.left, ctrl.top),
                size = Size(ctrl.width, ctrl.height),
                cornerRadius = CornerRadius(cr, cr),
            )
            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(ctrl.left, ctrl.top),
                size = Size(ctrl.width, ctrl.height),
                cornerRadius = CornerRadius(cr, cr),
                style = Stroke(width = strokeW),
            )
            labelPaint.color = android.graphics.Color.argb(((alpha * 1.55f).coerceIn(0.36f, 0.98f) * 255).toInt(), 240, 248, 255)
            labelPaint.textSize = ctrl.height * 0.44f
            val textY = cy - (labelPaint.descent() + labelPaint.ascent()) * 0.5f
            drawContext.canvas.nativeCanvas.drawText(ctrl.spec.label, cx, textY, labelPaint)
        }
    }
}

/** Discreet non-blocking HUD notification pill (controller hot-plug / DS layout switched). */
@Composable
fun GameplayHudBannerPill(
    banner: GameplayHudBanner?,
    modifier: Modifier = Modifier,
) {
    if (banner == null) return
    val palette = RetroDeckTheme.palette
    val accent = if (banner.isWarning) palette.warning else palette.accent
    val shape = RoundedCornerShape(KairoGlass.PillRadius)

    Row(
        modifier =
            modifier
                .clip(shape)
                .background(palette.bgTop.copy(alpha = 0.90f))
                .border(KairoGlass.BorderWidth, accent.copy(alpha = 0.72f), shape)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (banner.isWarning) Icons.Filled.WarningAmber else Icons.Filled.Gamepad,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = banner.title,
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (!banner.subtitle.isNullOrBlank()) {
            Text(
                text = "• ${banner.subtitle}",
                color = palette.textSecondary,
                fontSize = 11.sp,
            )
        }
    }
}

/** Discreet resume banner when user enabled "Pause on Controller Disconnect". */
@Composable
fun ControllerDisconnectedPauseOverlay(
    onResumeWithTouch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(KairoGlass.Radius)
    val fillBrush =
        Brush.verticalGradient(
            colors = listOf(palette.panelElevated.copy(alpha = 0.94f), palette.bgTop.copy(alpha = 0.96f)),
        )
    val edgeBrush =
        Brush.verticalGradient(
            colors = listOf(KairoGlass.EdgeActive.copy(alpha = 0.75f), KairoGlass.EdgeBottom),
        )

    Box(
        modifier = modifier.fillMaxSize().background(palette.bgTop.copy(alpha = 0.62f)),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .clip(shape)
                    .background(fillBrush, shape)
                    .border(KairoGlass.ActiveBorderWidth, edgeBrush, shape)
                    .clickable(onClick = onResumeWithTouch)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(24.dp),
            )
            androidx.compose.foundation.layout.Column {
                Text(
                    text = "Controller scollegato — Partita in pausa",
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Ricollega il controller oppure tocca qui per continuare con il touch",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                )
            }
        }
    }
}
