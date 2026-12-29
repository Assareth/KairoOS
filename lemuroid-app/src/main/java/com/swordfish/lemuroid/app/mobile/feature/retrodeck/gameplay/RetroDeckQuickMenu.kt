/*
 * RetroDeckQuickMenu.kt
 *
 * Lightweight, controller-first in-game Quick Menu styled in RetroDeck OS's
 * Nintendo DS / PSP modern translucent glass aesthetic. Zero heavy dashboard
 * cards, full D-pad/A/B/L1/R1 controller navigation, and strict RetroAchievements
 * Hardcore compliance.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewQuilt
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.shared.achievements.RetroAchievementsSessionHolder
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class QuickMenuTab(val label: String) {
    PLAY("Partita"),
    DISPLAY("Video & DS"),
    CONTROLLER("Controller & Stylus"),
}

@Composable
fun RetroDeckQuickMenu(
    viewModel: BaseGameScreenViewModel,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onResume)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = RetroDeckTheme.palette
    val gameplay = viewModel.retroDeckGameplay
    val config by gameplay.config.collectAsState()
    val controllerEvent by gameplay.controllerState.collectAsState()
    val activeTier by gameplay.activePersistenceTier.collectAsState()
    val audioEnabled by viewModel.audioEnabled.collectAsState()
    val achState by RetroAchievementsSessionHolder.state.collectAsState()
    val capturedKey by gameplay.capturedKeyEvent.collectAsState()

    val hardcoreActive = achState.hardcoreActive || achState.hardcoreTransitionInProgress
    val statesSupported = viewModel.isStatesSupported()

    var activeTab by remember { mutableStateOf(QuickMenuTab.PLAY) }
    var captureTarget by remember { mutableStateOf<String?>(null) } // "shortcut" | "stylus"

    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember(audioManager) { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeFraction by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat())
    }
    var selectedSlot by remember { mutableIntStateOf(0) }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    DisposableEffect(Unit) {
        onDispose { gameplay.setKeyCaptureActive(false) }
    }

    LaunchedEffect(capturedKey, captureTarget) {
        val (code, label) = capturedKey ?: return@LaunchedEffect
        val target = captureTarget ?: return@LaunchedEffect
        when (target) {
            "shortcut" -> {
                gameplay.updateShortcutConfig({ it.copy(triggerKeyCode = code, useCombo = false) })
                gameplay.showHudBanner("Shortcut rimappato", "Pulsante: $label")
            }
            "stylus" -> {
                gameplay.updateVirtualStylusConfig({ it.copy(tapKeyCode = code) })
                gameplay.showHudBanner("Tocco Stylus rimappato", "Pulsante: $label")
            }
        }
        captureTarget = null
        gameplay.setKeyCaptureActive(false)
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.bgTop.copy(alpha = 0.72f))
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_ESCAPE -> {
                            if (captureTarget != null) {
                                captureTarget = null
                                gameplay.setKeyCaptureActive(false)
                            } else {
                                onResume()
                            }
                            true
                        }
                        KeyEvent.KEYCODE_BUTTON_L1 -> {
                            val entries = QuickMenuTab.entries
                            activeTab = entries[(activeTab.ordinal - 1 + entries.size) % entries.size]
                            true
                        }
                        KeyEvent.KEYCODE_BUTTON_R1 -> {
                            val entries = QuickMenuTab.entries
                            activeTab = entries[(activeTab.ordinal + 1) % entries.size]
                            true
                        }
                        else -> false
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        val panelShape = RoundedCornerShape(KairoGlass.Radius)
        val panelFill =
            Brush.verticalGradient(
                colors = listOf(palette.panelElevated.copy(alpha = 0.94f), palette.bgTop.copy(alpha = 0.96f)),
            )
        val panelEdge =
            Brush.verticalGradient(
                colors = listOf(KairoGlass.EdgeActive.copy(alpha = 0.72f), KairoGlass.EdgeBottom),
            )
        Column(
            modifier =
                Modifier
                    .safeDrawingPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .widthIn(max = 660.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.92f)
                    .clip(panelShape)
                    .background(panelFill, panelShape)
                    .border(KairoGlass.ActiveBorderWidth, panelEdge, panelShape)
                    .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top bar: Game title, Hardcore badge if active, and Resume button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = viewModel.gameInfo.displayName(),
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val ctrlLabel =
                        controllerEvent.primaryController?.let { "${it.displayName} (${it.transport.label})" }
                            ?: "Modalità Touchscreen"
                    Text(
                        text = "${viewModel.systemInfo.id.dbname.uppercase()} • $ctrlLabel" + if (hardcoreActive) " • RA HARDCORE" else "",
                        color = if (hardcoreActive) palette.gold else palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                QuickMenuActionPill(
                    label = "Riprendi",
                    icon = Icons.Filled.PlayArrow,
                    highlighted = true,
                    accent = palette.accent,
                    modifier = Modifier.focusRequester(focusRequester),
                    onClick = onResume,
                )
            }

            // Tab rail (L1 / R1 navigable) + Persistence Tier badge
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickMenuTab.entries.forEach { tab ->
                    EditorChip(
                        label = tab.label,
                        selected = activeTab == tab,
                        accent = palette.accent,
                        onClick = { activeTab = tab },
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(text = "Salva su:", color = palette.textMuted, fontSize = 10.sp)
                PersistenceTier.entries.forEach { tier ->
                    EditorChip(
                        label = tier.label,
                        selected = activeTier == tier,
                        accent = palette.success,
                        onClick = { gameplay.setPersistenceTier(tier) },
                    )
                }
            }

            // Tab content (scrollable, clean handheld rail)
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (activeTab) {
                    QuickMenuTab.PLAY -> {
                        // Save & Load State row (with Hardcore guard!)
                        if (statesSupported) {
                            QuickSectionHeader("Stati di Salvataggio (Slot ${selectedSlot + 1})")
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                (0..3).forEach { slot ->
                                    EditorChip(
                                        label = "Slot ${slot + 1}",
                                        selected = selectedSlot == slot,
                                        accent = palette.accent,
                                        onClick = { selectedSlot = slot },
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                QuickMenuRowButton(
                                    title = "Salva stato (Slot ${selectedSlot + 1})",
                                    subtitle = "Salvataggio istantaneo",
                                    icon = Icons.Filled.Save,
                                    accent = palette.accent,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onResume()
                                        scope.launch { viewModel.saveSlot(selectedSlot) }
                                    },
                                )
                                QuickMenuRowButton(
                                    title = if (hardcoreActive) "Carica bloccato" else "Carica stato (Slot ${selectedSlot + 1})",
                                    subtitle = if (hardcoreActive) "Disabilitato in RA Hardcore" else "Ripristina stato salvato",
                                    icon = Icons.Filled.PlayArrow,
                                    accent = if (hardcoreActive) palette.gold else palette.success,
                                    enabled = !hardcoreActive,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (!hardcoreActive) {
                                            onResume()
                                            scope.launch { viewModel.loadSlot(selectedSlot) }
                                        }
                                    },
                                )
                            }
                        }

                        // Volume & Audio mute
                        QuickSectionHeader("Audio & Volume")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            QuickMenuActionPill(
                                label = if (audioEnabled) "Audio ON" else "Muto",
                                icon = if (audioEnabled) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                                highlighted = audioEnabled,
                                accent = palette.accent,
                                onClick = { viewModel.setAudioEnabled(!audioEnabled) },
                            )
                            Slider(
                                value = volumeFraction,
                                onValueChange = { v ->
                                    volumeFraction = v
                                    val targetVol = (v * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                },
                                valueRange = 0f..1f,
                                modifier = Modifier.weight(1f),
                                colors =
                                    SliderDefaults.colors(
                                        thumbColor = palette.accent,
                                        activeTrackColor = palette.accent,
                                        inactiveTrackColor = KairoGlass.Divider,
                                    ),
                            )
                            Text(
                                text = "${(volumeFraction * 100f).roundToInt()}%",
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        // Quick access to Editors, Emulator Settings, and Exit
                        QuickSectionHeader("Strumenti & Sistema")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QuickMenuRowButton(
                                title = "Editor controlli",
                                subtitle = "Sposta, scala, opacità",
                                icon = Icons.Filled.TouchApp,
                                accent = palette.accent,
                                modifier = Modifier.weight(1f),
                                onClick = { gameplay.setOverlayMode(GameplayOverlayMode.TOUCH_CONTROLS_EDITOR) },
                            )
                            QuickMenuRowButton(
                                title = "Impostazioni emulatore",
                                subtitle = "Core, Shader, Trofei, Cheat",
                                icon = Icons.Filled.Settings,
                                accent = palette.accent,
                                modifier = Modifier.weight(1f),
                                onClick = { viewModel.openFullEmulatorMenu() },
                            )
                        }
                        QuickMenuRowButton(
                            title = "Esci dal gioco",
                            subtitle = "Salva SRAM e torna a RetroDeck OS",
                            icon = Icons.Filled.ExitToApp,
                            accent = palette.error,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                onResume()
                                viewModel.askToExit()
                            },
                        )
                    }

                    QuickMenuTab.DISPLAY -> {
                        QuickSectionHeader("Modalità Video Fullscreen")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RetroDeckScaleMode.entries.forEach { mode ->
                                EditorChip(
                                    label = mode.label,
                                    selected = config.scaleMode == mode,
                                    accent = palette.accent,
                                    modifier = Modifier.weight(1f),
                                    onClick = { gameplay.setScaleMode(mode, activeTier) },
                                )
                            }
                        }

                        QuickSectionHeader("Contatore FPS (Core · stile Steam Deck)")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PerfOverlayMode.entries.forEach { mode ->
                                EditorChip(
                                    label = mode.label,
                                    selected = config.perfOverlayMode == mode,
                                    accent = palette.accent,
                                    modifier = Modifier.weight(1f),
                                    onClick = { gameplay.setPerfOverlayMode(mode, activeTier) },
                                )
                            }
                        }
                        Text(
                            text = "Misura FPS del core, velocità e frame time (escluso SurfaceFlinger)",
                            color = palette.textMuted,
                            fontSize = 10.sp,
                        )

                        if (gameplay.isDualScreen) {
                            QuickSectionHeader("Dynamic Dual Screen — Nintendo DS / 3DS")
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DsLayoutMode.entries.forEach { mode ->
                                    EditorChip(
                                        label = "${mode.clickCount}. ${mode.title}",
                                        selected = config.dsLayoutMode == mode,
                                        accent = palette.accent,
                                        onClick = { gameplay.setDsLayoutMode(mode, activeTier) },
                                    )
                                }
                            }
                            CompactSliderBlock(
                                label = "Dimensione mini-schermo: ${(config.dsMiniScreen.widthFraction * 100f).roundToInt()}%",
                                value = config.dsMiniScreen.widthFraction,
                                range = DsMiniScreenConfig.MIN_WIDTH_FRACTION..DsMiniScreenConfig.MAX_WIDTH_FRACTION,
                                accent = palette.accent,
                                onChange = { v ->
                                    gameplay.updateMiniScreenConfig({ it.copy(widthFraction = v) }, activeTier, persistImmediately = false)
                                },
                                onFinished = { gameplay.persistCurrentMiniScreenConfig(activeTier) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            QuickMenuRowButton(
                                title = "Apri Editor Mini-Schermo",
                                subtitle = "Trascina, ancora agli angoli, proporzioni, bordo e preset",
                                icon = Icons.Filled.ViewQuilt,
                                accent = palette.accent,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { gameplay.setOverlayMode(GameplayOverlayMode.MINI_SCREEN_EDITOR) },
                            )
                        }
                    }

                    QuickMenuTab.CONTROLLER -> {
                        QuickSectionHeader("Controller Detection Engine")
                        val primary = controllerEvent.primaryController
                        Text(
                            text =
                                if (primary != null) {
                                    "Rilevato: ${primary.displayName} (${primary.transport.label}) • VID 0x${primary.vendorId.toString(16)} PID 0x${primary.productId.toString(16)}"
                                } else {
                                    "Nessun controller collegato — Modalità Touchscreen fullscreen attiva"
                                },
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                        )

                        QuickToggleRow(
                            title = "Pausa automatica su disconnessione controller",
                            checked = config.controllerBehavior.pauseOnDisconnect,
                            accent = palette.accent,
                            onCheckedChange = { checked ->
                                gameplay.updateControllerBehavior({ it.copy(pauseOnDisconnect = checked) })
                            },
                        )

                        QuickToggleRow(
                            title = "Mostra pulsante touch Layout su schermo (DS/3DS)",
                            checked = config.shortcut.showTouchLayoutButton,
                            accent = palette.accent,
                            onCheckedChange = { checked ->
                                gameplay.updateShortcutConfig({ it.copy(showTouchLayoutButton = checked) }, activeTier)
                            },
                        )

                        if (gameplay.isDualScreen) {
                            QuickSectionHeader("Shortcut Cambio Rapido Layout (1/2/3/4 click + Long Press)")
                            Text(
                                text =
                                    if (captureTarget == "shortcut") {
                                        "Premi un pulsante sul controller (es. L2/R2/L3/M) per rimappare..."
                                    } else {
                                        "Trigger attuale: ${RetroDeckShortcutEngine.formatTriggerSummary(config.shortcut)} • Finestra: ${config.shortcut.multiClickWindowMs} ms"
                                    },
                                color = if (captureTarget == "shortcut") palette.accent else palette.textSecondary,
                                fontSize = 11.sp,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                EditorChip(
                                    label = if (captureTarget == "shortcut") "In ascolto..." else "Cattura pulsante",
                                    selected = captureTarget == "shortcut",
                                    accent = palette.accent,
                                    onClick = {
                                        captureTarget = "shortcut"
                                        gameplay.setKeyCaptureActive(true)
                                    },
                                )
                                RetroDeckShortcutEngine.RECOMMENDED_TRIGGERS.take(4).forEach { (code, _) ->
                                    EditorChip(
                                        label = RetroDeckShortcutEngine.keyLabel(code),
                                        selected = !config.shortcut.useCombo && config.shortcut.triggerKeyCode == code,
                                        accent = palette.accent,
                                        onClick = {
                                            gameplay.updateShortcutConfig({ it.copy(triggerKeyCode = code, useCombo = false) }, activeTier)
                                        },
                                    )
                                }
                                RetroDeckShortcutEngine.RECOMMENDED_COMBOS.take(3).forEach { (combo, label) ->
                                    EditorChip(
                                        label = label,
                                        selected = config.shortcut.useCombo && config.shortcut.comboKeyCodes == combo,
                                        accent = palette.success,
                                        onClick = {
                                            gameplay.updateShortcutConfig({ it.copy(comboKeyCodes = combo, useCombo = true) }, activeTier)
                                        },
                                    )
                                }
                            }
                            CompactSliderBlock(
                                label = "Finestra multi-click: ${config.shortcut.multiClickWindowMs} ms",
                                value = config.shortcut.multiClickWindowMs.toFloat(),
                                range = ShortcutTriggerConfig.MIN_MULTI_CLICK_MS.toFloat()..ShortcutTriggerConfig.MAX_MULTI_CLICK_MS.toFloat(),
                                accent = palette.accent,
                                onChange = { v ->
                                    gameplay.updateShortcutConfig({ it.copy(multiClickWindowMs = v.roundToInt().toLong()) }, activeTier)
                                },
                                onFinished = {},
                            )

                            QuickSectionHeader("Virtual Stylus (Analogico Destro)")
                            QuickToggleRow(
                                title = "Attiva Virtual Stylus (DS / 3DS)",
                                checked = config.virtualStylus.enabled,
                                accent = palette.accent,
                                onCheckedChange = { checked ->
                                    gameplay.updateVirtualStylusConfig({ it.copy(enabled = checked) }, activeTier)
                                },
                            )
                            if (config.virtualStylus.enabled) {
                                CompactSliderBlock(
                                    label = "Sensibilità: ${"%.2f".format(config.virtualStylus.sensitivity)}x",
                                    value = config.virtualStylus.sensitivity,
                                    range = VirtualStylusConfig.MIN_SENSITIVITY..VirtualStylusConfig.MAX_SENSITIVITY,
                                    accent = palette.accent,
                                    onChange = { v ->
                                        gameplay.updateVirtualStylusConfig({ it.copy(sensitivity = v) }, activeTier)
                                    },
                                    onFinished = {},
                                )
                                CompactSliderBlock(
                                    label = "Dead Zone: ${(config.virtualStylus.deadZone * 100f).roundToInt()}%",
                                    value = config.virtualStylus.deadZone,
                                    range = VirtualStylusConfig.MIN_DEAD_ZONE..VirtualStylusConfig.MAX_DEAD_ZONE,
                                    accent = palette.accent,
                                    onChange = { v ->
                                        gameplay.updateVirtualStylusConfig({ it.copy(deadZone = v) }, activeTier)
                                    },
                                    onFinished = {},
                                )
                                QuickToggleRow(
                                    title = "Accelerazione cursore",
                                    checked = config.virtualStylus.acceleration,
                                    accent = palette.accent,
                                    onCheckedChange = { checked ->
                                        gameplay.updateVirtualStylusConfig({ it.copy(acceleration = checked) }, activeTier)
                                    },
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Tocco: ${RetroDeckShortcutEngine.keyLabel(config.virtualStylus.tapKeyCode)}",
                                        color = palette.textSecondary,
                                        fontSize = 11.sp,
                                    )
                                    EditorChip(
                                        label = if (captureTarget == "stylus") "Premi tasto..." else "Rimappa tocco",
                                        selected = captureTarget == "stylus",
                                        accent = palette.accent,
                                        onClick = {
                                            captureTarget = "stylus"
                                            gameplay.setKeyCaptureActive(true)
                                        },
                                    )
                                    listOf(
                                        KeyEvent.KEYCODE_BUTTON_THUMBR,
                                        KeyEvent.KEYCODE_BUTTON_R2,
                                        KeyEvent.KEYCODE_BUTTON_THUMBL,
                                    ).forEach { code ->
                                        EditorChip(
                                            label = RetroDeckShortcutEngine.keyLabel(code),
                                            selected = config.virtualStylus.tapKeyCode == code,
                                            accent = palette.accent,
                                            onClick = {
                                                gameplay.updateVirtualStylusConfig({ it.copy(tapKeyCode = code) }, activeTier)
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        QuickMenuRowButton(
                            title = "Mappatura completa pulsanti controller",
                            subtitle = "Apri impostazioni avanzate e profilo core",
                            icon = Icons.Filled.Gamepad,
                            accent = palette.accent,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { viewModel.openFullEmulatorMenu() },
                        )
                    }
                }
            }

            // Bottom controller hint strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "L1/R1 Sezioni • D-Pad Naviga • A Conferma • B Riprendi",
                    color = palette.textMuted,
                    fontSize = 10.sp,
                )
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Chiudi",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp).clickable(onClick = onResume),
                )
            }
        }
    }
}

@Composable
private fun QuickSectionHeader(text: String) {
    val palette = RetroDeckTheme.palette
    Text(
        text = text.uppercase(),
        color = palette.accent.copy(alpha = 0.88f),
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.7.sp,
    )
}

@Composable
private fun QuickToggleRow(
    title: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val rowShape = RoundedCornerShape(12.dp)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(rowShape)
                .background(KairoGlass.Surface)
                .border(KairoGlass.BorderWidth, KairoGlass.Edge, rowShape)
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            color = palette.textPrimary,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accent,
                    uncheckedTrackColor = KairoGlass.SurfaceElevated,
                    uncheckedBorderColor = KairoGlass.Edge,
                ),
        )
    }
}

@Composable
private fun QuickMenuActionPill(
    label: String,
    icon: ImageVector,
    highlighted: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val shape = RoundedCornerShape(KairoGlass.PillRadius)
    val fillBrush =
        if (highlighted) {
            Brush.verticalGradient(
                colors = listOf(lerp(palette.accentDeep, accent, 0.52f), palette.accentDeep),
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(KairoGlass.SurfaceElevated, KairoGlass.Surface),
            )
        }
    Row(
        modifier =
            modifier
                .focusable(interactionSource = interactions)
                .clip(shape)
                .background(fillBrush, shape)
                .border(
                    width = if (focused) 2.dp else KairoGlass.BorderWidth,
                    color = if (focused) palette.focusRing else if (highlighted) KairoGlass.EdgeActive else KairoGlass.Edge,
                    shape = shape,
                )
                .clickable(interactionSource = interactions, indication = null, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.textPrimary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun QuickMenuRowButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = RetroDeckTheme.palette
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier =
            modifier
                .focusable(enabled = enabled, interactionSource = interactions)
                .clip(shape)
                .background(if (focused) accent.copy(alpha = 0.24f) else KairoGlass.Surface)
                .border(
                    width = if (focused) 1.8.dp else KairoGlass.BorderWidth,
                    color = if (focused) palette.focusRing else accent.copy(alpha = if (enabled) 0.42f else 0.18f),
                    shape = shape,
                )
                .clickable(enabled = enabled, interactionSource = interactions, indication = null, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) accent else palette.textMuted,
            modifier = Modifier.size(19.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) palette.textPrimary else palette.textMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
