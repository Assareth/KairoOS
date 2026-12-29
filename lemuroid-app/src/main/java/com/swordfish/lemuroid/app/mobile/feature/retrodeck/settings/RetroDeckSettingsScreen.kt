/*
 * RetroDeckSettingsScreen.kt
 *
 * Categorized Kairo OS settings covering all 9 sections:
 * 1. Aspetto (3 themes, 'Grafica leggera', boot animation, contextual hints, glyph style)
 * 2. Sistema e Launcher Android
 * 3. Audio
 * 4. Controller
 * 5. Archiviazione
 * 6. Emulazione
 * 7. Prestazioni (real emulator controls only)
 * 8. RetroAchievements
 * 9. Informazioni sul dispositivo
 *
 * Layout: Kairo OS liquid-glass panels, hairline dividers, responsive 2-column landscape / 1-column portrait.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.settings

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.hardware.input.InputManager
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToRoute
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.system.connectedControllers
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelButton
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelPanel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckGlyphStyle
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPreferences
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSectionHeader
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckThemeId
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTokens
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.paletteFor
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler

@Composable
fun RetroDeckSettingsScreen(
    settingsViewModel: SettingsViewModel,
    navController: NavController,
    onOpenAbout: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenTrophies: () -> Unit,
    onApplyImmersiveMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val context = LocalContext.current
    val state by settingsViewModel.uiState.collectAsState()
    val currentTheme by RetroDeckPreferences.currentTheme
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val sfxEnabled by RetroDeckPreferences.uiSfxEnabled
    val bootAnim by RetroDeckPreferences.bootAnimationEnabled
    val immersive by RetroDeckPreferences.immersiveLauncher
    val showHints by RetroDeckPreferences.showHintBar
    val glyphStyle by RetroDeckPreferences.glyphStyle

    val configuration = LocalConfiguration.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var controllers by remember(context) { mutableStateOf(connectedControllers(context)) }
    DisposableEffect(context, lifecycle) {
        val inputManager = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
        var registered = false
        val listener =
            object : InputManager.InputDeviceListener {
                override fun onInputDeviceAdded(deviceId: Int) = refresh()

                override fun onInputDeviceRemoved(deviceId: Int) = refresh()

                override fun onInputDeviceChanged(deviceId: Int) = refresh()

                private fun refresh() {
                    controllers = connectedControllers(context)
                }
            }
        fun register() {
            if (registered) return
            registered = true
            controllers = connectedControllers(context)
            inputManager?.registerInputDeviceListener(listener, null)
        }
        fun unregister() {
            if (!registered) return
            registered = false
            runCatching { inputManager?.unregisterInputDeviceListener(listener) }
        }
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> register()
                    Lifecycle.Event.ON_STOP -> unregister()
                    else -> Unit
                }
            }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            register()
        }
        onDispose {
            lifecycle.removeObserver(observer)
            unregister()
        }
    }
    val deviceInfo = remember(context, configuration) { readDeviceSummary(context) }

    val appearanceSection: @Composable () -> Unit = {
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius, elevated = false) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    RetroDeckSectionHeader(
                        title = "Aspetto",
                        trailing = "${currentTheme.title} · ${currentTheme.year}",
                    )
                }
                HairlineDivider()
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                ) {
                    val stackSwatches = maxWidth < 320.dp
                    if (stackSwatches) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            RetroDeckThemeId.entries.forEach { themeId ->
                                ThemeSwatchCard(
                                    themeId = themeId,
                                    selected = themeId == currentTheme,
                                    onClick = {
                                        RetroDeckPreferences.setTheme(context, themeId)
                                        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RetroDeckThemeId.entries.forEach { themeId ->
                                ThemeSwatchCard(
                                    themeId = themeId,
                                    selected = themeId == currentTheme,
                                    onClick = {
                                        RetroDeckPreferences.setTheme(context, themeId)
                                        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                HairlineDivider()
                SettingsSwitchRow(
                    title = "Grafica leggera",
                    subtitle = "Salta animazioni e sfondo della libreria (non cambia il tema chiaro)",
                    checked = lightMode,
                    onCheckedChange = { RetroDeckPreferences.setLightModeEnabled(context, it) },
                )
                HairlineDivider()
                SettingsSwitchRow(
                    title = "Animazione di avvio Kairo OS",
                    subtitle = "Mostra il logo all'apertura dell'app (disattivata con Grafica leggera)",
                    checked = bootAnim,
                    onCheckedChange = { RetroDeckPreferences.setBootAnimationEnabled(context, it) },
                )
                HairlineDivider()
                SettingsSwitchRow(
                    title = "Indicazioni pulsanti contestuali",
                    subtitle = "Mostra i suggerimenti dinamici dei tasti quando usi un controller",
                    checked = showHints,
                    onCheckedChange = { RetroDeckPreferences.setShowHintBar(context, it) },
                )
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.SportsEsports,
                    title = "Stile simboli controller",
                    subtitle = "${glyphStyle.label} · usato per le indicazioni contestuali",
                    onClick = {
                        val values = RetroDeckGlyphStyle.entries
                        val next = values[(values.indexOf(glyphStyle) + 1) % values.size]
                        RetroDeckPreferences.setGlyphStyle(context, next)
                    },
                )
            }
        }
    }

    val systemSection: @Composable () -> Unit = {
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    RetroDeckSectionHeader(title = "Sistema e Launcher Android")
                }
                HairlineDivider()
                SettingsSwitchRow(
                    title = "Modalità immersiva",
                    subtitle = "Nasconde le barre di sistema durante la navigazione console",
                    checked = immersive,
                    onCheckedChange = {
                        RetroDeckPreferences.setImmersiveLauncher(context, it)
                        onApplyImmersiveMode(it)
                    },
                )
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.Settings,
                    title = "Imposta come Home / Launcher",
                    subtitle = "Apri le impostazioni Android per scegliere o ripristinare il launcher predefinito",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }.onFailure {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }
                    },
                )
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.Tune,
                    title = "Impostazioni Android",
                    subtitle = "Wi-Fi, Bluetooth, Display e sistema",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                )
            }
        }
    }

    val audioSection: @Composable () -> Unit = {
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    RetroDeckSectionHeader(title = "Audio")
                }
                HairlineDivider()
                SettingsSwitchRow(
                    title = "Effetti sonori interfaccia",
                    subtitle = "Suoni originali stile console per navigazione e conferma",
                    checked = sfxEnabled,
                    onCheckedChange = { RetroDeckPreferences.setUiSfxEnabled(context, it) },
                )
                HairlineDivider()
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    RetroDeckBevelButton(
                        label = "Prova suono di avvio",
                        icon = Icons.Filled.VolumeUp,
                        enabled = sfxEnabled,
                        onClick = { RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.BOOT) },
                        height = 34.dp,
                    )
                }
            }
        }
    }

    val controllerSection: @Composable () -> Unit = {
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    RetroDeckSectionHeader(
                        title = "Controller",
                        trailing = if (controllers.isEmpty()) "0 ATTIVI" else "${controllers.size} ATTIVI",
                    )
                }
                if (controllers.isNotEmpty()) {
                    HairlineDivider()
                    Text(
                        text = "Rilevato: ${controllers.joinToString { it.name }}",
                        color = palette.success,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.SportsEsports,
                    title = "Mappatura controller per console",
                    subtitle = "GameSir G8/X2, Razer Kishi, Backbone, BSP D8 e HID generici",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES) },
                )
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.Palette,
                    title = "Comandi touch e preset KAIRO",
                    subtitle = "Opacità, scala, visibilità e preset DS/3DS attivi in gioco",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_SKINS) },
                )
            }
        }
    }

    val storageSection: @Composable () -> Unit = {
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    RetroDeckSectionHeader(title = "Archiviazione")
                }
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.FolderOpen,
                    title = "Cartelle ROM e microSD",
                    subtitle = state.currentDirectoryName.ifBlank { "Nessuna cartella selezionata" },
                    onClick = onOpenImport,
                )
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.Save,
                    title = "Salvataggi e backup",
                    subtitle = state.savesSummary,
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_SAVES) },
                )
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.Image,
                    title = "Gestore copertine",
                    subtitle = "Scarica e aggiorna le copertine mancanti",
                    onClick = { navController.navigateToRoute(MainRoute.COVER_MANAGER) },
                )
                HairlineDivider()
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    RetroDeckBevelButton(
                        label = "Riscansiona libreria ora",
                        primary = true,
                        onClick = { LibraryIndexScheduler.scheduleLibrarySync(context) },
                        height = 34.dp,
                    )
                }
            }
        }
    }

    val emulationSection: @Composable () -> Unit = {
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    RetroDeckSectionHeader(title = "Emulazione")
                }
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.DeveloperBoard,
                    title = "Core Libretro",
                    subtitle = "Scegli e scarica i core alternativi per ogni sistema",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_CORES_SELECTION) },
                )
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.Memory,
                    title = "File BIOS",
                    subtitle = "Verifica i BIOS trovati per PSX, Saturn, Dreamcast, ecc.",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_BIOS) },
                )
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.Tune,
                    title = "Tutte le impostazioni emulatore",
                    subtitle = "Autosave, Rewind, Display Filter, Screen Size, Conferma uscita",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS) },
                )
            }
        }
    }

    val performanceSection: @Composable () -> Unit = {
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    RetroDeckSectionHeader(title = "Prestazioni", trailing = "CONTROLLI REALI")
                }
                HairlineDivider()
                Text(
                    text = "Nessuna ottimizzazione simulata: espone le reali opzioni avanzate del core (HD Mode, filtri, cache e debug).",
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                )
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.Speed,
                    title = "Impostazioni avanzate",
                    subtitle = "Cache, filtri, comportamento low-latency e debug",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_ADVANCED) },
                )
            }
        }
    }

    val achievementsSection: @Composable () -> Unit = {
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    RetroDeckSectionHeader(title = "RetroAchievements")
                }
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.EmojiEvents,
                    title = "Sala dei Trofei",
                    subtitle = state.achievementsState.account?.displayName ?: "Non connesso",
                    onClick = onOpenTrophies,
                )
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.Settings,
                    title = "Configurazione notifiche e audio trofei",
                    subtitle = "Banner sblocco, suono chime, indicatori progresso e sfida",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_RETRO_ACHIEVEMENTS) },
                )
            }
        }
    }

    val deviceInfoSection: @Composable () -> Unit = {
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    RetroDeckSectionHeader(title = "Informazioni sul dispositivo")
                }
                HairlineDivider()
                DeviceRow("Sistema", "Kairo OS (${BuildConfig.VERSION_NAME})")
                HairlineDivider()
                DeviceRow("Modello", deviceInfo.model)
                HairlineDivider()
                DeviceRow("Android", deviceInfo.androidVersion)
                HairlineDivider()
                DeviceRow("Architettura", deviceInfo.abi)
                HairlineDivider()
                DeviceRow("Schermo", deviceInfo.display)
                HairlineDivider()
                DeviceRow("Memoria RAM", deviceInfo.ram)
                HairlineDivider()
                SettingsLinkRow(
                    icon = Icons.Filled.Info,
                    title = "Licenze, crediti e core open source",
                    subtitle = "GPLv3 — Arcadune, Lemuroid, LibretroDroid, rcheevos",
                    onClick = onOpenAbout,
                )
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val twoColumns = maxWidth >= 600.dp

        if (twoColumns) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "row_top", contentType = "settings_pair") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(modifier = Modifier.weight(1f)) { appearanceSection() }
                        Box(modifier = Modifier.weight(1f)) { controllerSection() }
                    }
                }
                item(key = "row_sys_storage", contentType = "settings_pair") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(modifier = Modifier.weight(1f)) { systemSection() }
                        Box(modifier = Modifier.weight(1f)) { storageSection() }
                    }
                }
                item(key = "row_audio_emu", contentType = "settings_pair") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(modifier = Modifier.weight(1f)) { audioSection() }
                        Box(modifier = Modifier.weight(1f)) { emulationSection() }
                    }
                }
                item(key = "row_perf_ra", contentType = "settings_pair") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(modifier = Modifier.weight(1f)) { performanceSection() }
                        Box(modifier = Modifier.weight(1f)) { achievementsSection() }
                    }
                }
                item(key = "row_device", contentType = "settings_single") {
                    deviceInfoSection()
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "appearance", contentType = "settings_section") { appearanceSection() }
                item(key = "system", contentType = "settings_section") { systemSection() }
                item(key = "audio", contentType = "settings_section") { audioSection() }
                item(key = "controller", contentType = "settings_section") { controllerSection() }
                item(key = "storage", contentType = "settings_section") { storageSection() }
                item(key = "emulation", contentType = "settings_section") { emulationSection() }
                item(key = "performance", contentType = "settings_section") { performanceSection() }
                item(key = "achievements", contentType = "settings_section") { achievementsSection() }
                item(key = "device", contentType = "settings_section") { deviceInfoSection() }
            }
        }
    }
}

@Composable
private fun HairlineDivider() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(RetroDeckTokens.BorderWidth)
                .background(KairoGlass.Divider),
    )
}

@Composable
private fun ThemeSwatchCard(
    themeId: RetroDeckThemeId,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val preview = remember(themeId) { paletteFor(themeId) }
    val activePalette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(RetroDeckTokens.RadiusMedium)
    val borderColor =
        when {
            focused -> activePalette.focusRing
            selected -> accent
            else -> preview.border
        }
    val borderWidth = if (focused || selected) RetroDeckTokens.FocusBorderWidth else RetroDeckTokens.BorderWidth
    val themeKindLabel =
        when {
            themeId == RetroDeckThemeId.CLASSIC_POCKET_1989 -> "AMOLED"
            themeId.isLight -> "CHIARO"
            else -> "VETRO"
        }

    Column(
        modifier =
            modifier
                .clip(shape)
                .background(preview.bgTop)
                .border(width = borderWidth, color = borderColor, shape = shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
    ) {
        // Flat accent index bar along top edge of swatch (no gradient)
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(preview.accent),
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(15.dp)
                            .background(
                                color = if (selected) preview.accent else preview.panelElevated,
                                shape = RoundedCornerShape(RetroDeckTokens.RadiusSmall),
                            )
                            .border(
                                width = RetroDeckTokens.BorderWidth,
                                color = if (selected) preview.accentDeep else preview.border,
                                shape = RoundedCornerShape(RetroDeckTokens.RadiusSmall),
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = preview.onAccent,
                            modifier = Modifier.size(10.dp),
                        )
                    }
                }
                Text(
                    text = themeKindLabel,
                    color = preview.textMuted,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                )
            }
            Text(
                text = themeId.title,
                color = preview.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = themeId.year,
                color = preview.textSecondary,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val focusShape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(if (focused) accent.copy(alpha = 0.14f) else Color.Transparent)
                .then(
                    if (focused) {
                        Modifier.border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, focusShape)
                    } else {
                        Modifier
                    },
                )
                .toggleable(
                    value = checked,
                    role = Role.Switch,
                    interactionSource = interactionSource,
                    indication = null,
                    onValueChange = {
                        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TICK)
                        onCheckedChange(it)
                    },
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.1.sp,
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accent.copy(alpha = 0.85f),
                    checkedBorderColor = accent,
                    uncheckedThumbColor = palette.textSecondary,
                    uncheckedTrackColor = KairoGlass.Surface,
                    uncheckedBorderColor = KairoGlass.Edge,
                ),
        )
    }
}

@Composable
private fun SettingsLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val focusShape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(if (focused) accent.copy(alpha = 0.14f) else Color.Transparent)
                .then(
                    if (focused) {
                        Modifier.border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, focusShape)
                    } else {
                        Modifier
                    },
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                ) {
                    RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                    onClick()
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (focused) palette.focusRing else accent,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.1.sp,
            )
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = if (focused) palette.focusRing else palette.textMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun DeviceRow(
    label: String,
    value: String,
) {
    val palette = RetroDeckTheme.palette
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label.uppercase(),
            color = palette.textMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            color = palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private data class DeviceSummary(
    val model: String,
    val androidVersion: String,
    val abi: String,
    val display: String,
    val ram: String,
)

private fun readDeviceSummary(context: Context): DeviceSummary {
    val dm = context.resources.displayMetrics
    val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    @Suppress("DEPRECATION")
    val refreshRate =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display?.refreshRate ?: 60f
            } else {
                wm?.defaultDisplay?.refreshRate ?: 60f
            }
        }.getOrDefault(60f)

    val memInfo = ActivityManager.MemoryInfo()
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    am?.getMemoryInfo(memInfo)
    val totalGb = String.format("%.1f GB", memInfo.totalMem / (1024.0 * 1024.0 * 1024.0))

    return DeviceSummary(
        model = "${Build.MANUFACTURER} ${Build.MODEL}",
        androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
        display = "${dm.widthPixels}×${dm.heightPixels} @ ${refreshRate.toInt()} Hz",
        ram = totalGb,
    )
}
