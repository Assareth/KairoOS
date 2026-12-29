/*
 * RetroDeckDualScreenEngine.kt
 *
 * Pure GPU-quad layout & coordinate projection engine for Nintendo DS (and 3DS)
 * Dynamic Dual Screen layouts. Computes exact source UVs and destination rects
 * from the core's single stacked framebuffer so layout changes require zero
 * core restarts, zero framebuffer copies, and zero state loss.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Immutable normalized rectangle in [0..1] display or texture coordinates. */
data class NormRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val isEmpty: Boolean get() = width <= 0.0001f || height <= 0.0001f

    fun contains(
        x: Float,
        y: Float,
    ): Boolean = !isEmpty && x >= left && x <= right && y >= top && y <= bottom

    fun clampInside(bounds: NormRect): NormRect {
        val w = min(width, bounds.width)
        val h = min(height, bounds.height)
        val l = left.coerceIn(bounds.left, (bounds.right - w).coerceAtLeast(bounds.left))
        val t = top.coerceIn(bounds.top, (bounds.bottom - h).coerceAtLeast(bounds.top))
        return NormRect(l, t, l + w, t + h)
    }

    companion object {
        val FULL = NormRect(0f, 0f, 1f, 1f)
        val ZERO = NormRect(0f, 0f, 0f, 0f)
    }
}

/** One textured screen quad rendered in a single OpenGL pass via GLRetroView.screenRegions. */
data class ScreenQuad(
    val src: NormRect,
    val dst: NormRect,
    val isTouchScreen: Boolean,
    val isFloating: Boolean,
    val label: String,
)

/** Hardware framebuffer geometry for dual-screen handhelds. */
enum class DualScreenSystem(
    val topSrc: NormRect,
    val bottomSrc: NormRect,
    val topNativeAspect: Float,
    val bottomNativeAspect: Float,
) {
    /**
     * Nintendo DS (melonDS "top-bottom" / DeSmuME "top/bottom"):
     * 256x192 top + 16px gap + 256x192 bottom = 256x400 stacked texture.
     */
    NDS(
        topSrc = NormRect(0f, 0f, 1f, 192f / 400f),
        bottomSrc = NormRect(0f, 208f / 400f, 1f, 1f),
        topNativeAspect = 256f / 192f,
        bottomNativeAspect = 256f / 192f,
    ),

    /**
     * Nintendo 3DS (Citra "Default Top-Bottom Screen"):
     * 400x240 top + 320x240 centered bottom inside 400x480 stacked texture.
     */
    N3DS(
        topSrc = NormRect(0f, 0f, 1f, 0.5f),
        bottomSrc = NormRect(40f / 400f, 0.5f, 360f / 400f, 1f),
        topNativeAspect = 400f / 240f,
        bottomNativeAspect = 320f / 240f,
    ),
    ;

    companion object {
        fun fromSystemId(systemId: String): DualScreenSystem? =
            when (systemId.lowercase()) {
                "nds" -> NDS
                "3ds" -> N3DS
                else -> null
            }
    }
}

/** Complete GPU composition + hit-testing description for a dual-screen frame. */
data class DualScreenComposition(
    val layoutMode: DsLayoutMode,
    val quads: List<ScreenQuad>,
    val screenRegions: FloatArray,
    val primaryQuad: ScreenQuad,
    val secondaryQuad: ScreenQuad,
    val touchQuad: ScreenQuad,
    val floatingQuad: ScreenQuad?,
) {
    /**
     * Maps a normalized display coordinate (normX, normY in [0..1]) into LibretroDroid's
     * [-1..1] pointer space, ONLY when it hits the interactive touch screen and is NOT
     * occluded by a higher-Z floating non-touch screen (e.g., Screen Swap top screen).
     * Returns null if the point is outside the touch screen or occluded.
     */
    fun mapDisplayPointToPointer(
        normX: Float,
        normY: Float,
    ): Pair<Float, Float>? {
        // Check in reverse Z-order (floating quad drawn on top wins occlusion).
        for (i in quads.lastIndex downTo 0) {
            val quad = quads[i]
            if (quad.dst.contains(normX, normY)) {
                return if (quad.isTouchScreen) {
                    val glX = (normX * 2f - 1f).coerceIn(-1f, 1f)
                    val glY = (normY * 2f - 1f).coerceIn(-1f, 1f)
                    glX to glY
                } else {
                    null
                }
            }
        }
        return null
    }

    /**
     * Maps a Virtual Stylus coordinate (u, v in [0..1] inside the touch screen) directly
     * into LibretroDroid's [-1..1] pointer space. Because LibretroDroid's VideoLayout
     * inverse-projects against screenRegions in reverse Z-order, if the point falls under
     * an occluding floating quad in Screen Swap we return the exact display position or
     * direct source UV projection.
     */
    fun mapStylusNormalizedToDisplay(
        u: Float,
        v: Float,
    ): Pair<Float, Float> {
        val clampedU = u.coerceIn(0f, 1f)
        val clampedV = v.coerceIn(0f, 1f)
        val dst = touchQuad.dst
        return (dst.left + clampedU * dst.width) to (dst.top + clampedV * dst.height)
    }

    /**
     * Exact normalized [0..1] framebuffer UV for a Virtual Stylus point (u, v in [0..1]
     * inside the touch screen). Works identically regardless of layout, scale mode, crop,
     * floating size, or occlusion.
     */
    fun mapStylusNormalizedToCoreUv(
        u: Float,
        v: Float,
    ): Pair<Float, Float> {
        val clampedU = u.coerceIn(0f, 1f)
        val clampedV = v.coerceIn(0f, 1f)
        val src = touchQuad.src
        return (src.left + clampedU * src.width) to (src.top + clampedV * src.height)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DualScreenComposition) return false
        return layoutMode == other.layoutMode &&
            quads == other.quads &&
            screenRegions.contentEquals(other.screenRegions)
    }

    override fun hashCode(): Int {
        var result = layoutMode.hashCode()
        result = 31 * result + quads.hashCode()
        result = 31 * result + screenRegions.contentHashCode()
        return result
    }
}

object RetroDeckDualScreenEngine {
    private const val EDGE_MARGIN_NORM_X = 0.014f
    private const val EDGE_MARGIN_NORM_Y = 0.022f
    private const val SPLIT_GAP_NORM = 0.008f
    private const val CORNER_SNAP_THRESHOLD = 0.09f

    /**
     * Computes the exact dual-screen GPU quad composition for the current display size,
     * safe insets (camera cutout), layout mode, scaling mode, and mini-screen settings.
     */
    fun computeComposition(
        system: DualScreenSystem,
        displayWidthPx: Float,
        displayHeightPx: Float,
        layoutMode: DsLayoutMode,
        scaleMode: RetroDeckScaleMode,
        miniConfig: DsMiniScreenConfig,
        safeBounds: NormRect = NormRect.FULL,
    ): DualScreenComposition {
        val safeW = max(1f, displayWidthPx)
        val safeH = max(1f, displayHeightPx)
        val displayAspect = safeW / safeH
        val cfg = miniConfig.clamped()

        val quads: List<ScreenQuad> =
            when (layoutMode) {
                DsLayoutMode.FLOATING_RIGHT ->
                    buildFloatingLayout(
                        primarySrc = system.topSrc,
                        primaryNativeAspect = system.topNativeAspect,
                        primaryIsTouch = false,
                        secondarySrc = system.bottomSrc,
                        secondaryIsTouch = true,
                        displayAspect = displayAspect,
                        scaleMode = scaleMode,
                        cfg = cfg,
                        defaultAnchor = MiniScreenAnchor.TOP_RIGHT,
                        safeBounds = safeBounds,
                    )

                DsLayoutMode.FLOATING_LEFT ->
                    buildFloatingLayout(
                        primarySrc = system.topSrc,
                        primaryNativeAspect = system.topNativeAspect,
                        primaryIsTouch = false,
                        secondarySrc = system.bottomSrc,
                        secondaryIsTouch = true,
                        displayAspect = displayAspect,
                        scaleMode = scaleMode,
                        cfg = cfg,
                        defaultAnchor = MiniScreenAnchor.TOP_LEFT,
                        safeBounds = safeBounds,
                    )

                DsLayoutMode.DUAL_SPLIT ->
                    buildDualSplitLayout(
                        system = system,
                        displayAspect = displayAspect,
                        scaleMode = scaleMode,
                        splitRatio = cfg.splitRatio,
                        safeBounds = safeBounds,
                    )

                DsLayoutMode.SCREEN_SWAP ->
                    buildFloatingLayout(
                        primarySrc = system.bottomSrc,
                        primaryNativeAspect = system.bottomNativeAspect,
                        primaryIsTouch = true,
                        secondarySrc = system.topSrc,
                        secondaryIsTouch = false,
                        displayAspect = displayAspect,
                        scaleMode = scaleMode,
                        cfg = cfg,
                        defaultAnchor = MiniScreenAnchor.TOP_RIGHT,
                        safeBounds = safeBounds,
                    )
            }

        val regions = encodeScreenRegions(quads)
        val primary = quads[0]
        val secondary = quads[1]
        val touchQuad = quads.first { it.isTouchScreen }
        val floatingQuad = quads.firstOrNull { it.isFloating }

        return DualScreenComposition(
            layoutMode = layoutMode,
            quads = quads,
            screenRegions = regions,
            primaryQuad = primary,
            secondaryQuad = secondary,
            touchQuad = touchQuad,
            floatingQuad = floatingQuad,
        )
    }

    private fun buildFloatingLayout(
        primarySrc: NormRect,
        primaryNativeAspect: Float,
        primaryIsTouch: Boolean,
        secondarySrc: NormRect,
        secondaryIsTouch: Boolean,
        displayAspect: Float,
        scaleMode: RetroDeckScaleMode,
        cfg: DsMiniScreenConfig,
        defaultAnchor: MiniScreenAnchor,
        safeBounds: NormRect,
    ): List<ScreenQuad> {
        val (resolvedPrimarySrc, resolvedPrimaryDst) =
            fitOrCropQuad(
                src = primarySrc,
                nativeAspect = primaryNativeAspect,
                targetBounds = NormRect.FULL,
                displayAspect = displayAspect,
                scaleMode = scaleMode,
            )

        val secondaryDst =
            computeFloatingRect(
                displayAspect = displayAspect,
                widthFraction = cfg.widthFraction,
                aspectRatio = cfg.aspectMode.ratio,
                anchor = cfg.anchor ?: defaultAnchor,
                customCenterX = cfg.customCenterX,
                customCenterY = cfg.customCenterY,
                safeBounds = safeBounds,
            )

        val primaryQuad =
            ScreenQuad(
                src = resolvedPrimarySrc,
                dst = resolvedPrimaryDst,
                isTouchScreen = primaryIsTouch,
                isFloating = false,
                label = if (primaryIsTouch) "Touch" else "Top",
            )

        val secondaryQuad =
            ScreenQuad(
                src = secondarySrc,
                dst = secondaryDst,
                isTouchScreen = secondaryIsTouch,
                isFloating = true,
                label = if (secondaryIsTouch) "Touch" else "Top",
            )

        return listOf(primaryQuad, secondaryQuad)
    }

    private fun buildDualSplitLayout(
        system: DualScreenSystem,
        displayAspect: Float,
        scaleMode: RetroDeckScaleMode,
        splitRatio: Float,
        safeBounds: NormRect,
    ): List<ScreenQuad> {
        val usableWidth = (safeBounds.width - SPLIT_GAP_NORM).coerceAtLeast(0.2f)
        val leftW = usableWidth * splitRatio
        val rightW = usableWidth * (1f - splitRatio)

        val leftSlot =
            NormRect(
                left = safeBounds.left,
                top = safeBounds.top,
                right = safeBounds.left + leftW,
                bottom = safeBounds.bottom,
            )
        val rightSlot =
            NormRect(
                left = safeBounds.left + leftW + SPLIT_GAP_NORM,
                top = safeBounds.top,
                right = safeBounds.left + leftW + SPLIT_GAP_NORM + rightW,
                bottom = safeBounds.bottom,
            )

        val (topSrc, topDst) =
            fitOrCropQuad(
                src = system.topSrc,
                nativeAspect = system.topNativeAspect,
                targetBounds = leftSlot,
                displayAspect = displayAspect,
                scaleMode = scaleMode,
            )
        val (botSrc, botDst) =
            fitOrCropQuad(
                src = system.bottomSrc,
                nativeAspect = system.bottomNativeAspect,
                targetBounds = rightSlot,
                displayAspect = displayAspect,
                scaleMode = scaleMode,
            )

        return listOf(
            ScreenQuad(
                src = topSrc,
                dst = topDst,
                isTouchScreen = false,
                isFloating = false,
                label = "Top",
            ),
            ScreenQuad(
                src = botSrc,
                dst = botDst,
                isTouchScreen = true,
                isFloating = false,
                label = "Touch",
            ),
        )
    }

    /**
     * Applies Original (fit preserving aspect), Fill (crop-to-fill preserving aspect),
     * or Stretch (fill target ignoring aspect) to a screen quad.
     */
    fun fitOrCropQuad(
        src: NormRect,
        nativeAspect: Float,
        targetBounds: NormRect,
        displayAspect: Float,
        scaleMode: RetroDeckScaleMode,
    ): Pair<NormRect, NormRect> {
        val slotAspect = (targetBounds.width * displayAspect) / max(0.0001f, targetBounds.height)

        return when (scaleMode) {
            RetroDeckScaleMode.STRETCH -> src to targetBounds

            RetroDeckScaleMode.ORIGINAL -> {
                val dst =
                    if (nativeAspect > slotAspect) {
                        val h = targetBounds.height * (slotAspect / nativeAspect)
                        val padY = (targetBounds.height - h) * 0.5f
                        NormRect(targetBounds.left, targetBounds.top + padY, targetBounds.right, targetBounds.bottom - padY)
                    } else {
                        val w = targetBounds.width * (nativeAspect / slotAspect)
                        val padX = (targetBounds.width - w) * 0.5f
                        NormRect(targetBounds.left + padX, targetBounds.top, targetBounds.right - padX, targetBounds.bottom)
                    }
                src to dst
            }

            RetroDeckScaleMode.FILL -> {
                // Symmetric UV crop preserving exact native aspect ratio while filling 100% of targetBounds.
                val croppedSrc =
                    if (slotAspect > nativeAspect) {
                        // Target is wider than content -> crop top & bottom of source UV.
                        val visibleFraction = (nativeAspect / slotAspect).coerceIn(0.25f, 1f)
                        val cropY = src.height * (1f - visibleFraction) * 0.5f
                        NormRect(src.left, src.top + cropY, src.right, src.bottom - cropY)
                    } else {
                        // Target is taller than content -> crop left & right of source UV.
                        val visibleFraction = (slotAspect / nativeAspect).coerceIn(0.25f, 1f)
                        val cropX = src.width * (1f - visibleFraction) * 0.5f
                        NormRect(src.left + cropX, src.top, src.right - cropX, src.bottom)
                    }
                croppedSrc to targetBounds
            }
        }
    }

    /** Computes the normalized display rect of the floating secondary window. */
    fun computeFloatingRect(
        displayAspect: Float,
        widthFraction: Float,
        aspectRatio: Float,
        anchor: MiniScreenAnchor,
        customCenterX: Float,
        customCenterY: Float,
        safeBounds: NormRect = NormRect.FULL,
    ): NormRect {
        val marginX = EDGE_MARGIN_NORM_X
        val marginY = EDGE_MARGIN_NORM_Y
        val inner =
            NormRect(
                left = (safeBounds.left + marginX).coerceAtMost(0.45f),
                top = (safeBounds.top + marginY).coerceAtMost(0.45f),
                right = (safeBounds.right - marginX).coerceAtLeast(0.55f),
                bottom = (safeBounds.bottom - marginY).coerceAtLeast(0.55f),
            )

        val w = widthFraction.coerceIn(DsMiniScreenConfig.MIN_WIDTH_FRACTION, DsMiniScreenConfig.MAX_WIDTH_FRACTION)
        // heightNorm = (w * displayWidth / aspectRatio) / displayHeight = w * displayAspect / aspectRatio
        var h = (w * displayAspect) / max(0.2f, aspectRatio)
        var finalW = w
        if (h > inner.height * 0.82f) {
            val shrink = (inner.height * 0.82f) / h
            h *= shrink
            finalW *= shrink
        }
        if (finalW > inner.width) {
            val shrink = inner.width / finalW
            finalW *= shrink
            h *= shrink
        }

        val raw =
            when (anchor) {
                MiniScreenAnchor.TOP_RIGHT ->
                    NormRect(inner.right - finalW, inner.top, inner.right, inner.top + h)
                MiniScreenAnchor.TOP_LEFT ->
                    NormRect(inner.left, inner.top, inner.left + finalW, inner.top + h)
                MiniScreenAnchor.BOTTOM_RIGHT ->
                    NormRect(inner.right - finalW, inner.bottom - h, inner.right, inner.bottom)
                MiniScreenAnchor.BOTTOM_LEFT ->
                    NormRect(inner.left, inner.bottom - h, inner.left + finalW, inner.bottom)
                MiniScreenAnchor.CUSTOM -> {
                    val halfW = finalW * 0.5f
                    val halfH = h * 0.5f
                    NormRect(
                        customCenterX - halfW,
                        customCenterY - halfH,
                        customCenterX + halfW,
                        customCenterY + halfH,
                    )
                }
            }
        return raw.clampInside(inner)
    }

    /**
     * Checks if a dragged floating window center is close enough to one of the four corners
     * to magnetically snap to that corner anchor.
     */
    fun detectCornerSnap(
        centerX: Float,
        centerY: Float,
        displayAspect: Float,
        widthFraction: Float,
        aspectRatio: Float,
        safeBounds: NormRect = NormRect.FULL,
    ): MiniScreenAnchor? {
        val corners =
            listOf(
                MiniScreenAnchor.TOP_LEFT,
                MiniScreenAnchor.TOP_RIGHT,
                MiniScreenAnchor.BOTTOM_LEFT,
                MiniScreenAnchor.BOTTOM_RIGHT,
            )
        var bestAnchor: MiniScreenAnchor? = null
        var bestDist = CORNER_SNAP_THRESHOLD
        for (corner in corners) {
            val rect =
                computeFloatingRect(
                    displayAspect = displayAspect,
                    widthFraction = widthFraction,
                    aspectRatio = aspectRatio,
                    anchor = corner,
                    customCenterX = centerX,
                    customCenterY = centerY,
                    safeBounds = safeBounds,
                )
            val dist = hypot(centerX - rect.centerX, centerY - rect.centerY)
            if (dist < bestDist) {
                bestDist = dist
                bestAnchor = corner
            }
        }
        return bestAnchor
    }

    /** Packs quads into GLRetroView.screenRegions format (8 floats per quad). */
    fun encodeScreenRegions(quads: List<ScreenQuad>): FloatArray {
        val out = FloatArray(quads.size * 8)
        quads.forEachIndexed { idx, quad ->
            val base = idx * 8
            out[base] = quad.src.left
            out[base + 1] = quad.src.top
            out[base + 2] = quad.src.width
            out[base + 3] = quad.src.height
            out[base + 4] = quad.dst.left
            out[base + 5] = quad.dst.top
            out[base + 6] = quad.dst.width
            out[base + 7] = quad.dst.height
        }
        return out
    }

    fun isNearZero(value: Float): Boolean = abs(value) < 0.0005f
}
