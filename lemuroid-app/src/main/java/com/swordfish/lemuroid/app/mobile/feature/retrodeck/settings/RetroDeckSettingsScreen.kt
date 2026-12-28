/*
 * RetroDeckSettingsScreen.kt
 *
 * Categorized RetroDeck OS console settings covering all 9 requested sections:
 * 1. Sistema (Android launcher prep, immersive mode, Android settings shortcut)
 * 2. Aspetto (Ice Blue 2004, Atomic Purple 1999, Classic Pocket 1989, boot animation, glyph style)
 * 3. Audio (UI SFX toggle, preview chime)
 * 4. Controller (Connected gamepads live status, mappings, skins, layout editor)
 * 5. Archiviazione (ROM folders/microSD, Saves & backups, Cover Manager, Rescan)
 * 6. Emulazione (Cores, BIOS, Display filter, Screen size, Rewind, Autosave)
 * 7. Prestazioni (Honest exposure of existing Arcadune HD mode / Advanced settings)
 * 8. RetroAchievements
 * 9. Informazioni sul dispositivo (Real device specs, display Hz, RAM, GPLv3 fork credits)
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.settings

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
    val sfxEnabled by RetroDeckPreferences.uiSfxEnabled
    val bootAnim by RetroDeckPreferences.bootAnimationEnabled
    val immersive by RetroDeckPreferences.immersiveLauncher
    val showHints by RetroDeckPreferences.showHintBar
    val glyphStyle by RetroDeckPreferences.glyphStyle

    val controllers = remember { connectedControllers(context) }
    val deviceInfo = remember { readDeviceSummary(context) }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Aspetto (3 console themes)
        RetroDeckBevelPanel(elevated = true) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RetroDeckSectionHeader(title = "Aspetto", trailing = "${currentTheme.title} — ${currentTheme.year}")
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
                SettingsSwitchRow(
                    title = "Animazione di avvio RetroDeck",
                    subtitle = "Mostra il logo animato all'apertura dell'app",
                    checked = bootAnim,
                    onCheckedChange = { RetroDeckPreferences.setBootAnimationEnabled(context, it) },
                )
                SettingsSwitchRow(
                    title = "Barra indicazioni pulsanti",
                    subtitle = "Mostra i suggerimenti dinamici A/B/X/Y in basso",
                    checked = showHints,
                    onCheckedChange = { RetroDeckPreferences.setShowHintBar(context, it) },
                )
                SettingsLinkRow(
                    icon = Icons.Filled.SportsEsports,
                    title = "Stile simboli controller",
                    subtitle = glyphStyle.label,
                    onClick = {
                        val values = RetroDeckGlyphStyle.entries
                        val next = values[(values.indexOf(glyphStyle) + 1) % values.size]
                        RetroDeckPreferences.setGlyphStyle(context, next)
                    },
                )
            }
        }

        // 2. Sistema & Android Launcher
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(title = "Sistema e Launcher Android")
                SettingsSwitchRow(
                    title = "Modalità immersiva",
                    subtitle = "Nasconde le barre di sistema durante la navigazione console",
                    checked = immersive,
                    onCheckedChange = {
                        RetroDeckPreferences.setImmersiveLauncher(context, it)
                        onApplyImmersiveMode(it)
                    },
                )
                SettingsLinkRow(
                    icon = Icons.Filled.Settings,
                    title = "Imposta come Home / Launcher",
                    subtitle = "Apri le impostazioni Android per scegliere o ripristinare il launcher predefinito (non viene attivato automaticamente)",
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

        // 3. Audio
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(title = "Audio")
                SettingsSwitchRow(
                    title = "Effetti sonori interfaccia",
                    subtitle = "Suoni originali stile console per navigazione e conferma",
                    checked = sfxEnabled,
                    onCheckedChange = { RetroDeckPreferences.setUiSfxEnabled(context, it) },
                )
                RetroDeckBevelButton(
                    label = "Prova suono di avvio",
                    icon = Icons.Filled.VolumeUp,
                    enabled = sfxEnabled,
                    onClick = { RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.BOOT) },
                    height = 34.dp,
                )
            }
        }

        // 4. Controller
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(
                    title = "Controller",
                    trailing = if (controllers.isEmpty()) "Nessuno connesso" else "${controllers.size} attivi",
                )
                if (controllers.isNotEmpty()) {
                    Text(
                        text = "Rilevato: ${controllers.joinToString { it.name }}",
                        color = palette.success,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                SettingsLinkRow(
                    icon = Icons.Filled.SportsEsports,
                    title = "Mappatura controller per console",
                    subtitle = "GameSir G8/X2, Razer Kishi, Backbone, BSP D8 e HID generici",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES) },
                )
                SettingsLinkRow(
                    icon = Icons.Filled.Palette,
                    title = "Skin e layout comandi touch",
                    subtitle = "Personalizza i controller virtuali per ogni console",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_SKINS) },
                )
            }
        }

        // 5. Archiviazione
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(title = "Archiviazione")
                SettingsLinkRow(
                    icon = Icons.Filled.FolderOpen,
                    title = "Cartelle ROM e microSD",
                    subtitle = state.currentDirectoryName.ifBlank { "Nessuna cartella selezionata" },
                    onClick = onOpenImport,
                )
                SettingsLinkRow(
                    icon = Icons.Filled.Save,
                    title = "Salvataggi e backup",
                    subtitle = state.savesSummary,
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_SAVES) },
                )
                SettingsLinkRow(
                    icon = Icons.Filled.Image,
                    title = "Gestore copertine",
                    subtitle = "Scarica e aggiorna le copertine mancanti",
                    onClick = { navController.navigateToRoute(MainRoute.COVER_MANAGER) },
                )
                RetroDeckBevelButton(
                    label = "Riscansiona libreria ora",
                    onClick = { LibraryIndexScheduler.scheduleLibrarySync(context) },
                    height = 34.dp,
                )
            }
        }

        // 6. Emulazione
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(title = "Emulazione")
                SettingsLinkRow(
                    icon = Icons.Filled.DeveloperBoard,
                    title = "Core Libretro",
                    subtitle = "Scegli e scarica i core alternativi per ogni sistema",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_CORES_SELECTION) },
                )
                SettingsLinkRow(
                    icon = Icons.Filled.Memory,
                    title = "File BIOS",
                    subtitle = "Verifica i BIOS trovati per PSX, Saturn, Dreamcast, ecc.",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_BIOS) },
                )
                SettingsLinkRow(
                    icon = Icons.Filled.Tune,
                    title = "Tutte le impostazioni emulatore Arcadune",
                    subtitle = "Autosave, Rewind, Display Filter, Screen Size, Conferma uscita",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS) },
                )
            }
        }

        // 7. Prestazioni (honest — only real existing Arcadune controls)
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(title = "Prestazioni", trailing = "Solo controlli reali")
                Text(
                    text = "Nessuna ottimizzazione simulata: questa sezione espone le reali opzioni avanzate già implementate in Arcadune (HD Mode, filtri, cache e impostazioni avanzate). Le ottimizzazioni native sono pianificate per fasi successive.",
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                )
                SettingsLinkRow(
                    icon = Icons.Filled.Speed,
                    title = "Impostazioni avanzate Arcadune",
                    subtitle = "Cache, filtri, comportamento low-latency e debug",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_ADVANCED) },
                )
            }
        }

        // 8. RetroAchievements
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(title = "RetroAchievements")
                SettingsLinkRow(
                    icon = Icons.Filled.EmojiEvents,
                    title = "Sala dei Trofei",
                    subtitle = state.achievementsState.account?.displayName ?: "Non connesso",
                    onClick = onOpenTrophies,
                )
                SettingsLinkRow(
                    icon = Icons.Filled.Settings,
                    title = "Configurazione notifiche e audio trofei",
                    subtitle = "Banner sblocco, suono chime, indicatori progresso e sfida",
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_RETRO_ACHIEVEMENTS) },
                )
            }
        }

        // 9. Informazioni sul dispositivo
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RetroDeckSectionHeader(title = "Informazioni sul dispositivo")
                DeviceRow("Sistema", "RetroDeck OS (fork Arcadune ${BuildConfig.VERSION_NAME})")
                DeviceRow("Modello", deviceInfo.model)
                DeviceRow("Android", deviceInfo.androidVersion)
                DeviceRow("Architettura", deviceInfo.abi)
                DeviceRow("Schermo", deviceInfo.display)
                DeviceRow("Memoria RAM", deviceInfo.ram)
                Spacer(modifier = Modifier.height(4.dp))
                SettingsLinkRow(
                    icon = Icons.Filled.Info,
                    title = "Licenze, crediti e core open source",
                    subtitle = "GPLv3 — Arcadune, Lemuroid, LibretroDroid, rcheevos",
                    onClick = onOpenAbout,
                )
            }
        }
    }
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
    val shape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)
    Column(
        modifier =
            modifier
                .clip(shape)
                .background(Brush.verticalGradient(listOf(preview.bgTop, preview.bgBottom)), shape)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) activePalette.focusRing else preview.border,
                    shape = shape,
                )
                .clickable(onClick = onClick)
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(16.dp)
                        .background(preview.accent, CircleShape)
                        .border(1.dp, preview.bevelHighlight, CircleShape),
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
                text = themeId.year,
                color = preview.textMuted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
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
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                .background(palette.shellSurface)
                .border(1.dp, palette.border, RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                .clickable {
                    RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TICK)
                    onCheckedChange(!checked)
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(text = title, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            Text(text = subtitle, color = palette.textSecondary, fontSize = 11.sp, lineHeight = 14.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = {
                RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TICK)
                onCheckedChange(it)
            },
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = palette.onAccent,
                    checkedTrackColor = palette.accent,
                    uncheckedThumbColor = palette.textSecondary,
                    uncheckedTrackColor = palette.panelElevated,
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
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                .background(palette.shellSurface)
                .border(1.dp, palette.border, RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                .clickable {
                    RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                    onClick()
                }
                .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(32.dp)
                    .background(palette.accentSoft, RoundedCornerShape(8.dp))
                    .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = palette.accentDeep, modifier = Modifier.size(17.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textMuted,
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
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, color = palette.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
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
