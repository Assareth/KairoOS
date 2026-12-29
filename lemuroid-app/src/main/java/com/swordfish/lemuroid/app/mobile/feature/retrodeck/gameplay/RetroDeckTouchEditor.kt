/*
 * RetroDeckTouchEditor.kt
 *
 * Full individual editor for RetroDeck OS fullscreen translucent virtual controls.
 * Supports free dragging, per-button resizing, per-button & global opacity,
 * individual hide/show, "Keep visible with physical controller", single/all reset,
 * and 3-tier persistence (Global / Console / Per-Game).
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import kotlin.math.roundToInt

@Composable
fun RetroDeckTouchEditor(
    specs: List<VirtualControlSpec>,
    config: VirtualControlsConfig,
    activeTier: PersistenceTier,
    onSelectTier: (PersistenceTier) -> Unit,
    onUpdateLive: ((VirtualControlsConfig) -> VirtualControlsConfig) -> Unit,
    onPersist: () -> Unit,
    onResetAll: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = {
        onPersist()
        onDone()
    })

    val palette = RetroDeckTheme.palette
    val density = LocalDensity.current
    var surfaceSize by remember { mutableStateOf(IntSize(1, 1)) }
    var selectedId by remember { mutableStateOf<String?>(null) }

    val placed =
        remember(specs, config, surfaceSize) {
            RetroDeckTouchLayoutCatalog.placeControls(
                specs = specs,
                config = config,
                widthPx = surfaceSize.width.toFloat(),
                heightPx = surfaceSize.height.toFloat(),
                controllerConnected = false,
                showTouchLayoutButton = true,
                includeHiddenForEditor = true,
            )
        }

    val labelPaint =
        remember(density) {
            android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
            }
        }

    val currentPlaced by rememberUpdatedState(placed)
    val currentSurfaceSize by rememberUpdatedState(surfaceSize)
    val currentOnUpdateLive by rememberUpdatedState(onUpdateLive)
    val currentOnPersist by rememberUpdatedState(onPersist)

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.bgTop.copy(alpha = 0.42f))
                .onSizeChanged { surfaceSize = it }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val hit =
                            currentPlaced
                                .filter { it.contains(offset.x, offset.y, 1.25f) }
                                .minByOrNull { it.normalizedDistance(offset.x, offset.y) }
                        selectedId = hit?.spec?.id
                    }
                }
                .pointerInput(Unit) {
                    var draggingId: String? = null
                    var moved = false
                    detectDragGestures(
                        onDragStart = { start ->
                            val hit =
                                currentPlaced
                                    .filter { it.contains(start.x, start.y, 1.25f) }
                                    .minByOrNull { it.normalizedDistance(start.x, start.y) }
                            draggingId = hit?.spec?.id
                            moved = false
                            if (draggingId != null) {
                                selectedId = draggingId
                            }
                        },
                        onDragEnd = {
                            if (draggingId != null && moved) {
                                currentOnPersist()
                            }
                            draggingId = null
                            moved = false
                        },
                        onDragCancel = {
                            if (draggingId != null && moved) {
                                currentOnPersist()
                            }
                            draggingId = null
                            moved = false
                        },
                        onDrag = { change, dragAmount ->
                            val id = draggingId ?: return@detectDragGestures
                            change.consume()
                            val sizeNow = currentSurfaceSize
                            if (sizeNow.width <= 0 || sizeNow.height <= 0) return@detectDragGestures
                            val dx = dragAmount.x / sizeNow.width.toFloat()
                            val dy = dragAmount.y / sizeNow.height.toFloat()
                            if (dx != 0f || dy != 0f) {
                                moved = true
                            }
                            currentOnUpdateLive { cur ->
                                val tr = cur.transformOf(id)
                                cur.updateButton(
                                    id,
                                    tr.copy(
                                        offsetX = tr.offsetX + dx,
                                        offsetY = tr.offsetY + dy,
                                    ),
                                )
                            }
                        },
                    )
                },
    ) {
        // Draw all controls (including faded hidden controls so they can be tapped and restored)
        Canvas(modifier = Modifier.fillMaxSize()) {
            for (ctrl in placed) {
                drawVirtualControl(
                    ctrl = ctrl,
                    isPressed = false,
                    steerX = 0f,
                    steerY = 0f,
                    accent = palette.accent,
                    labelPaint = labelPaint,
                    selectedForEdit = ctrl.spec.id == selectedId,
                )
            }
        }

        // Top header badge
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
                text = "EDITOR CONTROLLI VIRTUALI",
                color = palette.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text =
                    if (selectedId != null) {
                        val name = specs.firstOrNull { it.id == selectedId }?.label ?: selectedId!!
                        "Selezionato: $name • Trascina per spostare"
                    } else {
                        "Tocca o trascina un pulsante per personalizzarlo"
                    },
                color = palette.textSecondary,
                fontSize = 11.sp,
            )
        }

        // Bottom inspector bar
        val selectedSpec = specs.firstOrNull { it.id == selectedId }
        val selectedTransform = selectedId?.let { config.transformOf(it) }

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
            if (selectedSpec != null && selectedTransform != null) {
                val id = selectedSpec.id
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompactSliderBlock(
                        label = "Scala ${selectedSpec.label}: ${(selectedTransform.scale * 100f).roundToInt()}%",
                        value = selectedTransform.scale,
                        range = VirtualButtonTransform.MIN_SCALE..VirtualButtonTransform.MAX_SCALE,
                        accent = palette.accent,
                        onChange = { v ->
                            onUpdateLive { cur ->
                                cur.updateButton(id, cur.transformOf(id).copy(scale = v))
                            }
                        },
                        onFinished = onPersist,
                        modifier = Modifier.weight(1f),
                    )
                    val effOp = selectedTransform.opacity ?: config.globalOpacity
                    CompactSliderBlock(
                        label = "Opacità ${selectedSpec.label}: ${(effOp * 100f).roundToInt()}%",
                        value = effOp,
                        range = VirtualButtonTransform.MIN_OPACITY..VirtualButtonTransform.MAX_OPACITY,
                        accent = palette.accent,
                        onChange = { v ->
                            onUpdateLive { cur ->
                                cur.updateButton(id, cur.transformOf(id).copy(opacity = v))
                            }
                        },
                        onFinished = onPersist,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditorChip(
                        label = if (selectedTransform.hidden) "Mostra pulsante" else "Nascondi pulsante",
                        selected = selectedTransform.hidden,
                        accent = palette.warning,
                        onClick = {
                            onUpdateLive { cur ->
                                val t = cur.transformOf(id)
                                cur.updateButton(id, t.copy(hidden = !t.hidden))
                            }
                            onPersist()
                        },
                    )
                    EditorChip(
                        label =
                            if (selectedTransform.keepVisibleWithController) {
                                "Visibile con controller: ON"
                            } else {
                                "Visibile con controller: OFF"
                            },
                        selected = selectedTransform.keepVisibleWithController,
                        accent = palette.success,
                        onClick = {
                            onUpdateLive { cur ->
                                val t = cur.transformOf(id)
                                cur.updateButton(id, t.copy(keepVisibleWithController = !t.keepVisibleWithController))
                            }
                            onPersist()
                        },
                    )
                    EditorChip(
                        label = "Ripristina ${selectedSpec.label}",
                        selected = false,
                        accent = palette.gold,
                        onClick = {
                            onUpdateLive { cur -> cur.resetButton(id) }
                            onPersist()
                        },
                    )
                    EditorChip(
                        label = "Deseleziona",
                        selected = false,
                        accent = palette.textSecondary,
                        onClick = { selectedId = null },
                    )
                }
            } else {
                // Global opacity & scale sliders when no individual button is selected
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompactSliderBlock(
                        label = "Opacità globale: ${(config.globalOpacity * 100f).roundToInt()}%",
                        value = config.globalOpacity,
                        range = VirtualButtonTransform.MIN_OPACITY..VirtualButtonTransform.MAX_OPACITY,
                        accent = palette.accent,
                        onChange = { v -> onUpdateLive { cur -> cur.copy(globalOpacity = v) } },
                        onFinished = onPersist,
                        modifier = Modifier.weight(1f),
                    )
                    CompactSliderBlock(
                        label = "Dimensione globale: ${(config.globalScale * 100f).roundToInt()}%",
                        value = config.globalScale,
                        range = 0.65f..1.50f,
                        accent = palette.accent,
                        onChange = { v -> onUpdateLive { cur -> cur.copy(globalScale = v) } },
                        onFinished = onPersist,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Tier selector + global actions
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PersistenceTier.entries.forEach { tier ->
                    EditorChip(
                        label = tier.label,
                        selected = activeTier == tier,
                        accent = palette.success,
                        onClick = { onSelectTier(tier) },
                    )
                }
                Spacer(Modifier.width(4.dp))
                EditorChip(
                    label = "Ripristina tutto",
                    selected = false,
                    accent = palette.warning,
                    onClick = {
                        selectedId = null
                        onResetAll()
                    },
                )
                EditorChip(
                    label = "Fine",
                    selected = true,
                    accent = palette.accent,
                    onClick = {
                        onPersist()
                        onDone()
                    },
                )
            }
        }
    }
}
