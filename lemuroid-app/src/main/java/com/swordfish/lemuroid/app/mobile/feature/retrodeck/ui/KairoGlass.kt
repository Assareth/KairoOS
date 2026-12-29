/*
 * KairoGlass.kt
 *
 * Kairo OS liquid-glass surface language:
 * - Translucent deep ocean-blue/teal fills with thin specular glass edges
 * - Selective glacial-cyan active glow via LocalKairoAccent (zero GPU blur shaders)
 * - Lightweight flat fallback when RetroDeckPreferences.lightModeEnabled is true
 * - Implemented as a single Modifier.Node (DrawModifierNode + CompositionLocalConsumerModifierNode)
 *   with cached Brush/Path/Stroke instances for zero per-frame allocations on Galaxy A33 5G.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object KairoGlass {
    val Accent: Color = Color(0xFF56CFF5)
    val Ink: Color = Color(0xFFF5FAFF)
    val Secondary: Color = Color(0xFFBCD4E4)
    val Muted: Color = Color(0xFF88A9BE)

    /** Deep ocean-blue translucent glass fills matching the Kairo OS reference. */
    val Surface: Color = Color(0x70091E30)
    val SurfaceElevated: Color = Color(0x940F2F47)
    val SurfaceActive: Color = Color(0x7A17628A)

    /** Thin specular edges and hairline dividers. */
    val Edge: Color = Color(0x40C6EBFF)
    val EdgeBottom: Color = Color(0x1889C8E8)
    val EdgeActive: Color = Color(0xD4A6ECFF)
    val HighlightTop: Color = Color(0x30D8F3FF)
    val Divider: Color = Color(0x2CD6EEFF)
    val DockHairline: Color = Color(0x52A8E0FF)

    /** Deep ocean atmosphere anchors (for optional backdrops & splash). */
    val BackdropDeep: Color = Color(0xFF061522)
    val BackdropMid: Color = Color(0xFF0B273A)
    val BackdropGlow: Color = Color(0xFF154B6B)

    val Radius: Dp = RetroDeckTokens.RadiusLarge
    val PillRadius: Dp = RetroDeckTokens.RadiusPill
    val BorderWidth: Dp = RetroDeckTokens.BorderWidth
    val ActiveBorderWidth: Dp = 1.25.dp
    val FocusLift = 2.dp
    val Caption = 11.5.sp
    val Action = 12.sp
    val Body = 14.sp
    val Heading = 16.sp
    val Title = 19.sp
}

/** Dynamic accent provider supplied by the Kairo OS shell (e.g., sampled from selected artwork). */
val LocalKairoAccent = compositionLocalOf { KairoGlass.Accent }

/**
 * Applies the Kairo OS subtle glass surface: translucent deep-ocean gradient fill,
 * thin vertical specular edge highlight, and selective outer glow when [active].
 *
 * Uses a single Modifier.Node with cached brushes/paths and zero GPU blur shaders
 * for smooth 60/90 Hz rendering on Galaxy A33 5G, falling back to flat fills in
 * lightweight graphics mode.
 */
fun Modifier.kairoGlass(
    active: Boolean = false,
    radius: Dp = KairoGlass.Radius,
): Modifier = this then KairoGlassElement(active = active, radius = radius)

private data class KairoGlassElement(
    val active: Boolean,
    val radius: Dp,
) : ModifierNodeElement<KairoGlassNode>() {
    override fun create(): KairoGlassNode = KairoGlassNode(active = active, radius = radius)

    override fun update(node: KairoGlassNode) {
        node.active = active
        node.radius = radius
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "kairoGlass"
        properties["active"] = active
        properties["radius"] = radius
    }
}

private class KairoGlassNode(
    var active: Boolean,
    var radius: Dp,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var cachedSize: Size = Size.Unspecified
    private var cachedRadiusPx: Float = -1f
    private var cachedActive: Boolean = false
    private var cachedAccent: Color = Color.Unspecified
    private var cachedPaletteId: RetroDeckThemeId? = null
    private var cachedLightMode: Boolean = false

    private val clipPath = Path()
    private var fillBrush: Brush? = null
    private var edgeBrush: Brush? = null
    private var glintBrush: Brush? = null
    private var glintInsetX: Float = 0f

    private fun ensureCache(
        size: Size,
        cornerPx: Float,
        accent: Color,
        palette: RetroDeckPalette,
        lightMode: Boolean,
    ) {
        val sizeChanged = cachedSize != size || cachedRadiusPx != cornerPx
        val styleChanged =
            cachedActive != active ||
                cachedAccent != accent ||
                cachedPaletteId != palette.id ||
                cachedLightMode != lightMode

        if (sizeChanged) {
            cachedSize = size
            cachedRadiusPx = cornerPx
            clipPath.rewind()
            clipPath.addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                ),
            )
        }

        if (sizeChanged || styleChanged) {
            cachedActive = active
            cachedAccent = accent
            cachedPaletteId = palette.id
            cachedLightMode = lightMode

            if (lightMode) {
                fillBrush = null
                edgeBrush = null
                glintBrush = null
            } else {
                val isAmoled = palette.id == RetroDeckThemeId.CLASSIC_POCKET_1989
                val baseTop =
                    when {
                        active -> lerp(Color(0x9911354F), accent, 0.42f)
                        isAmoled -> Color(0xB309141E)
                        else -> KairoGlass.SurfaceElevated
                    }
                val baseBottom =
                    when {
                        active -> lerp(Color(0x8A0A2438), accent, 0.16f)
                        isAmoled -> Color(0x99040A10)
                        else -> KairoGlass.Surface
                    }
                fillBrush = Brush.verticalGradient(colors = listOf(baseTop, baseBottom), endY = size.height)

                val edgeTop =
                    if (active) {
                        lerp(Color.White, accent, 0.35f).copy(alpha = 0.90f)
                    } else {
                        KairoGlass.Edge
                    }
                val edgeBottom =
                    if (active) {
                        accent.copy(alpha = 0.58f)
                    } else {
                        KairoGlass.EdgeBottom
                    }
                edgeBrush = Brush.verticalGradient(colors = listOf(edgeTop, edgeBottom), endY = size.height)

                glintInsetX = minOf(cornerPx * 0.55f, size.width * 0.22f)
                glintBrush =
                    if (size.width > glintInsetX * 2f + 4f) {
                        Brush.horizontalGradient(
                            colors =
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (active) 0.48f else 0.20f),
                                    Color.Transparent,
                                ),
                            startX = glintInsetX,
                            endX = size.width - glintInsetX,
                        )
                    } else {
                        null
                    }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val accent = currentValueOf(LocalKairoAccent)
        val palette = currentValueOf(LocalRetroDeckPalette)
        val lightMode = RetroDeckPreferences.lightModeEnabled.value
        val cornerPx = minOf(radius.toPx(), size.minDimension / 2f)
        val cr = CornerRadius(cornerPx, cornerPx)

        ensureCache(size, cornerPx, accent, palette, lightMode)

        if (lightMode) {
            val flatFill = if (active) lerp(palette.panelElevated, accent, 0.24f) else palette.panel
            val flatBorder = if (active) accent else palette.border
            drawRoundRect(color = flatFill, cornerRadius = cr)
            clipPath(clipPath) {
                this@draw.drawContent()
            }
            val borderPx = (if (active) KairoGlass.ActiveBorderWidth else KairoGlass.BorderWidth).toPx()
            val half = borderPx / 2f
            drawRoundRect(
                color = flatBorder,
                topLeft = Offset(half, half),
                size = Size((size.width - borderPx).coerceAtLeast(0f), (size.height - borderPx).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((cornerPx - half).coerceAtLeast(0f), (cornerPx - half).coerceAtLeast(0f)),
                style = Stroke(width = borderPx),
            )
            return
        }

        if (active) {
            val outerExpand = KairoGlass.FocusLift.toPx()
            drawRoundRect(
                color = accent.copy(alpha = 0.14f),
                topLeft = Offset(-outerExpand, -outerExpand),
                size = Size(size.width + outerExpand * 2f, size.height + outerExpand * 2f),
                cornerRadius = CornerRadius(cornerPx + outerExpand, cornerPx + outerExpand),
                style = Stroke(width = 4.dp.toPx()),
            )
            val innerExpand = 0.6.dp.toPx()
            drawRoundRect(
                color = accent.copy(alpha = 0.30f),
                topLeft = Offset(-innerExpand, -innerExpand),
                size = Size(size.width + innerExpand * 2f, size.height + innerExpand * 2f),
                cornerRadius = cr,
                style = Stroke(width = 1.8.dp.toPx()),
            )
        }

        fillBrush?.let { drawRoundRect(brush = it, cornerRadius = cr) }

        clipPath(clipPath) {
            this@draw.drawContent()
            glintBrush?.let { brush ->
                val rimY = 1.2.dp.toPx()
                drawLine(
                    brush = brush,
                    start = Offset(glintInsetX, rimY),
                    end = Offset(size.width - glintInsetX, rimY),
                    strokeWidth = 1.dp.toPx(),
                )
            }
        }

        edgeBrush?.let { brush ->
            val borderPx = (if (active) KairoGlass.ActiveBorderWidth else KairoGlass.BorderWidth).toPx()
            val half = borderPx / 2f
            drawRoundRect(
                brush = brush,
                topLeft = Offset(half, half),
                size = Size((size.width - borderPx).coerceAtLeast(0f), (size.height - borderPx).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((cornerPx - half).coerceAtLeast(0f), (cornerPx - half).coerceAtLeast(0f)),
                style = Stroke(width = borderPx),
            )
        }
    }
}
