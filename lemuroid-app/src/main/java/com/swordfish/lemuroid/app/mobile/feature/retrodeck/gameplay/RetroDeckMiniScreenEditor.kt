/*
 * RetroDeckMiniScreenEditor.kt
 *
 * Dedicated Nintendo DS / 3DS Dynamic Dual Screen & Mini-Screen Editor.
 * Clearly separated from normal gameplay so dragging the secondary screen in Edit Mode
 * repositions/resizes it, while during gameplay dragging is 100% DS stylus input.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import kotlin.math.roundToInt

@Composable
fun RetroDeckMiniScreenEditor(
    config: RetroDeckGameplayConfig,
    composition: DualScreenComposition,
    activeTier: PersistenceTier,
    onSelectTier: (PersistenceTier) -> Unit,
    onSelectLayout: (DsLayoutMode) -> Unit,
    onUpdateMiniLive: ((DsMiniScreenConfig) -> DsMiniScreenConfig) -> Unit,
    onPersistMini: () -> Unit,
    onApplyPreset: (DsMiniScreenPreset) -> Unit,
    onSavePreset: (String) -> Unit,
    onResetMini: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = {
        onPersistMini()
        onDone()
    })

    val palette = RetroDeckTheme.palette
    var surfaceSize by remember { mutableStateOf(IntSize(1, 1)) }
    val mini = config.dsMiniScreen
    val floating = composition.floatingQuad
    val isDualSplit = config.dsLayoutMode == DsLayoutMode.DUAL_SPLIT
    val allPresets = remember(mini.presets) { DsMiniScreenConfig.BUILT_IN_PRESETS + mini.presets }
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }
    val currentConfig by rememberUpdatedState(config)
    val currentComposition by rememberUpdatedState(composition)
    val currentSurfaceSize by rememberUpdatedState(surfaceSize)
    val currentOnUpdateMiniLive by rememberUpdatedState(onUpdateMiniLive)

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .onSizeChanged { surfaceSize = it }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val sizeNow = currentSurfaceSize
                        if (sizeNow.width <= 0 || sizeNow.height <= 0) return@detectTransformGestures
                        if (currentConfig.dsLayoutMode == DsLayoutMode.DUAL_SPLIT) {
                            val deltaRatio = pan.x / sizeNow.width.toFloat()
                            if (deltaRatio != 0f) {
                                currentOnUpdateMiniLive { cur ->
                                    cur.copy(splitRatio = (cur.splitRatio + deltaRatio).coerceIn(DsMiniScreenConfig.MIN_SPLIT_RATIO, DsMiniScreenConfig.MAX_SPLIT_RATIO))
                                }
                            }
                        } else {
                            val activeRect = currentComposition.floatingQuad?.dst ?: return@detectTransformGestures
                            val nextCx = (activeRect.centerX + pan.x / sizeNow.width.toFloat()).coerceIn(0.08f, 0.92f)
                            val nextCy = (activeRect.centerY + pan.y / sizeNow.height.toFloat()).coerceIn(0.08f, 0.92f)
                            val displayAspect = sizeNow.width.toFloat() / sizeNow.height.toFloat().coerceAtLeast(1f)
                            currentOnUpdateMiniLive { cur ->
                                val nextWidth =
                                    (cur.widthFraction * zoom).coerceIn(
                                        DsMiniScreenConfig.MIN_WIDTH_FRACTION,
                                        DsMiniScreenConfig.MAX_WIDTH_FRACTION,
                                    )
                                val snap =
                                    if (zoom == 1f) {
                                        RetroDeckDualScreenEngine.detectCornerSnap(
                                            centerX = nextCx,
                                            centerY = nextCy,
                                            displayAspect = displayAspect,
                                            widthFraction = nextWidth,
                                            aspectRatio = cur.aspectMode.ratio,
                                        )
                                    } else {
                                        null
                                    }
                                cur.copy(
                                    widthFraction = nextWidth,
                                    anchor = snap ?: MiniScreenAnchor.CUSTOM,
                                    customCenterX = nextCx,
                                    customCenterY = nextCy,
                                )
                            }
                        }
                    }
                },
    ) {
        // Edit-mode visual guides (dashed secondary highlight + corner snap guides)
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (floating != null) {
                val l = floating.dst.left * size.width
                val t = floating.dst.top * size.height
                val w = floating.dst.width * size.width
                val h = floating.dst.height * size.height
                drawRoundRect(
                    color = palette.accent.copy(alpha = 0.14f),
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
                drawRoundRect(
                    color = palette.accent,
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    style = Stroke(width = 2.5.dp.toPx(), pathEffect = dash),
                )
                // Corner drag handles
                val handleR = 6.dp.toPx()
                listOf(
                    Offset(l, t),
                    Offset(l + w, t),
                    Offset(l, t + h),
                    Offset(l + w, t + h),
                ).forEach { pt ->
                    drawCircle(color = palette.accent, radius = handleR, center = pt)
                    drawCircle(color = Color.White, radius = handleR * 0.45f, center = pt)
                }
            } else if (isDualSplit) {
                val splitX = mini.splitRatio * size.width
                drawLine(
                    color = palette.accent,
                    start = Offset(splitX, 0f),
                    end = Offset(splitX, size.height),
                    strokeWidth = 2.5.dp.toPx(),
                    pathEffect = dash,
                )
            }
        }

        // Top edit-mode badge (unmistakably distinguishes Edit Mode from gameplay stylus mode)
        val pillShape = RoundedCornerShape(KairoGlass.PillRadius)
        val panelShape = RoundedCornerShape(KairoGlass.Radius)
        val panelFill =
            Brush.verticalGradient(
                colors = listOf(palette.panelElevated.copy(alpha = 0.92f), palette.bgTop.copy(alpha = 0.95f)),
            )
        val panelEdge =
            Brush.verticalGradient(
                colors = listOf(KairoGlass.Edge, KairoGlass.EdgeBottom),
            )
        Row(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 8.dp)
                    .clip(pillShape)
                    .background(palette.bgTop.copy(alpha = 0.90f))
                    .border(KairoGlass.ActiveBorderWidth, palette.accent.copy(alpha = 0.78f), pillShape)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (isDualSplit) "EDITOR DUAL SPLIT" else "EDITOR MINI-SCHERMO",
                color = palette.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = if (isDualSplit) "Trascina orizzontalmente per bilanciare" else "Trascina per spostare • Pizzica per ridimensionare",
                color = palette.textSecondary,
                fontSize = 11.sp,
            )
        }

        // Compact floating bottom glass panel (Kairo OS deep-cyan glass rail, zero blur)
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .clip(panelShape)
                    .background(panelFill, panelShape)
                    .border(KairoGlass.BorderWidth, panelEdge, panelShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Row 1: Layout switcher + Persistence Tier
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsLayoutMode.entries.forEach { mode ->
                    EditorChip(
                        label = "${mode.clickCount}. ${mode.shortLabel}",
                        selected = config.dsLayoutMode == mode,
                        accent = palette.accent,
                        onClick = { onSelectLayout(mode) },
                    )
                }
                Spacer(Modifier.width(6.dp))
                PersistenceTier.entries.forEach { tier ->
                    EditorChip(
                        label = tier.label,
                        selected = activeTier == tier,
                        accent = palette.success,
                        onClick = { onSelectTier(tier) },
                    )
                }
            }

            // Row 2: Size / Split Slider + Border Opacity Slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isDualSplit) {
                    val leftPct = (mini.splitRatio * 100f).roundToInt()
                    CompactSliderBlock(
                        label = "Split $leftPct / ${100 - leftPct}",
                        value = mini.splitRatio,
                        range = DsMiniScreenConfig.MIN_SPLIT_RATIO..DsMiniScreenConfig.MAX_SPLIT_RATIO,
                        accent = palette.accent,
                        onChange = { v -> onUpdateMiniLive { it.copy(splitRatio = v) } },
                        onFinished = onPersistMini,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    val widthPct = (mini.widthFraction * 100f).roundToInt()
                    CompactSliderBlock(
                        label = "Larghezza $widthPct%",
                        value = mini.widthFraction,
                        range = DsMiniScreenConfig.MIN_WIDTH_FRACTION..DsMiniScreenConfig.MAX_WIDTH_FRACTION,
                        accent = palette.accent,
                        onChange = { v -> onUpdateMiniLive { it.copy(widthFraction = v) } },
                        onFinished = onPersistMini,
                        modifier = Modifier.weight(1f),
                    )
                    val borderPct = (mini.borderOpacity * 100f).roundToInt()
                    CompactSliderBlock(
                        label = "Bordo $borderPct%",
                        value = mini.borderOpacity,
                        range = 0f..1f,
                        accent = palette.accent,
                        onChange = { v -> onUpdateMiniLive { it.copy(borderOpacity = v) } },
                        onFinished = onPersistMini,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Row 3: Corner Anchor + Aspect Ratio (for floating layouts)
            if (!isDualSplit) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        MiniScreenAnchor.TOP_LEFT,
                        MiniScreenAnchor.TOP_RIGHT,
                        MiniScreenAnchor.BOTTOM_LEFT,
                        MiniScreenAnchor.BOTTOM_RIGHT,
                    ).forEach { corner ->
                        EditorChip(
                            label = corner.label,
                            selected = mini.effectiveAnchor(config.dsLayoutMode) == corner,
                            accent = palette.accent,
                            onClick = {
                                onUpdateMiniLive { it.copy(anchor = corner) }
                                onPersistMini()
                            },
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    MiniScreenAspectMode.entries.forEach { aspect ->
                        EditorChip(
                            label = aspect.label,
                            selected = mini.aspectMode == aspect,
                            accent = palette.gold,
                            onClick = {
                                onUpdateMiniLive { it.copy(aspectMode = aspect) }
                                onPersistMini()
                            },
                        )
                    }
                }
            }

            // Row 4: Presets + Save Preset + Reset + Done
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                allPresets.forEach { preset ->
                    EditorChip(
                        label = preset.name,
                        selected = false,
                        accent = palette.textSecondary,
                        onClick = { onApplyPreset(preset) },
                    )
                }
                EditorChip(
                    label = "+ Salva Preset",
                    selected = false,
                    accent = palette.success,
                    onClick = {
                        val nextName = "Custom ${mini.presets.size + 1}"
                        onSavePreset(nextName)
                    },
                )
                EditorChip(
                    label = "Ripristina",
                    selected = false,
                    accent = palette.warning,
                    onClick = onResetMini,
                )
                EditorChip(
                    label = "Fine",
                    selected = true,
                    accent = palette.accent,
                    onClick = {
                        onPersistMini()
                        onDone()
                    },
                )
            }
        }
    }
}

@Composable
internal fun CompactSliderBlock(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    Column(modifier = modifier) {
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = range,
            modifier = Modifier.height(26.dp),
            colors =
                SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = KairoGlass.Divider,
                ),
        )
    }
}

@Composable
internal fun EditorChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(KairoGlass.PillRadius)
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(if (selected) accent.copy(alpha = 0.28f) else KairoGlass.SurfaceElevated.copy(alpha = 0.72f))
                .border(KairoGlass.BorderWidth, if (selected) accent else KairoGlass.Edge, shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 11.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) palette.textPrimary else palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}
