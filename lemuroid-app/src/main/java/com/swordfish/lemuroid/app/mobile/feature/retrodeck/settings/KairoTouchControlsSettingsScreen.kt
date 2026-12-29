/*
 * KairoTouchControlsSettingsScreen.kt
 *
 * Native KAIRO OS settings screen for the active 3-tier touch controls & presets store
 * (RetroDeckGameplayPrefsStore), replacing the legacy Arcadune SkinGalleryScreen in Settings.
 * Preserves existing per-button customizations created in RetroDeckTouchEditor.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.DsMiniScreenConfig
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.DsMiniScreenPreset
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.PersistenceTier
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.RetroDeckGameplayPrefsStore
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.RetroDeckScaleMode
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.VirtualButtonTransform
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.VirtualControlsConfig
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelButton
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelPanel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSectionHeader
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import kotlin.math.roundToInt

private val OPACITY_PRESETS = listOf(0.20f to "Discreto 20%", 0.33f to "Standard 33%", 0.55f to "Chiaro 55%", 0.75f to "Forte 75%")
private val SCALE_PRESETS = listOf(0.85f to "Compatto 85%", 1.00f to "Standard 100%", 1.20f to "Grande 120%")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KairoTouchControlsSettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val store = remember(context) { RetroDeckGameplayPrefsStore(context) }
    val systems = remember { GameSystem.all() }

    var selectedTier by remember { mutableStateOf(PersistenceTier.GLOBAL) }
    var selectedSystemId by remember { mutableStateOf(systems.firstOrNull()?.id?.dbname ?: SystemID.GBA.dbname) }

    var resolved by remember(selectedTier, selectedSystemId) {
        mutableStateOf(store.resolve(selectedSystemId, ""))
    }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    fun updateVirtualControls(transform: (VirtualControlsConfig) -> VirtualControlsConfig) {
        resolved =
            store.updateTier(selectedTier, selectedSystemId, "") { cur ->
                val base = cur.virtualControls ?: resolved.virtualControls
                cur.copy(virtualControls = transform(base).clamped())
            }
        statusMessage = "Salvato (${selectedTier.label})"
    }

    fun updateScaleMode(mode: RetroDeckScaleMode) {
        resolved =
            store.updateTier(selectedTier, selectedSystemId, "") { cur ->
                cur.copy(scaleMode = mode)
            }
        statusMessage = "Scala salvata: ${mode.label}"
    }

    fun applyMiniPreset(preset: DsMiniScreenPreset) {
        resolved =
            store.updateTier(selectedTier, selectedSystemId, "") { cur ->
                val baseMini = cur.dsMiniScreen ?: resolved.dsMiniScreen
                cur.copy(
                    dsLayoutMode = preset.layoutMode,
                    dsMiniScreen =
                        baseMini.copy(
                            widthFraction = preset.widthFraction,
                            anchor = preset.anchor,
                            customCenterX = preset.customCenterX,
                            customCenterY = preset.customCenterY,
                            aspectMode = preset.aspectMode,
                            borderOpacity = preset.borderOpacity,
                            splitRatio = preset.splitRatio,
                        ).clamped(),
                )
            }
        statusMessage = "Preset DS/3DS applicato: ${preset.name}"
    }

    val isDualScreenScope =
        selectedTier == PersistenceTier.GLOBAL ||
            selectedSystemId == SystemID.NDS.dbname ||
            selectedSystemId == SystemID.NINTENDO_3DS.dbname
    val customButtonCount = resolved.virtualControls.buttons.size

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.bgTop)
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Comandi touch e preset KAIRO",
            color = palette.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Modifica direttamente i preset attivi in gioco (Globale o per Console). " +
                "Per riposizionare i singoli pulsanti usa Quick Menu → Editor controlli in partita.",
            color = palette.textSecondary,
            fontSize = 12.sp,
        )

        // Scope selector
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(
                    title = "Ambito configurazione",
                    trailing = if (customButtonCount > 0) "$customButtonCount pulsanti personalizzati" else null,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (tier in listOf(PersistenceTier.GLOBAL, PersistenceTier.CONSOLE)) {
                        KairoOptionChip(
                            label = tier.label,
                            selected = selectedTier == tier,
                            accent = accent,
                            onClick = {
                                selectedTier = tier
                                statusMessage = null
                            },
                        )
                    }
                }
                if (selectedTier == PersistenceTier.CONSOLE) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (sys in systems) {
                            val id = sys.id.dbname
                            KairoOptionChip(
                                label = stringResource(sys.shortTitleResId),
                                selected = selectedSystemId == id,
                                accent = accent,
                                onClick = {
                                    selectedSystemId = id
                                    statusMessage = null
                                },
                            )
                        }
                    }
                }
            }
        }

        // Video scale mode
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(title = "Scala schermo", trailing = resolved.scaleMode.label)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (mode in RetroDeckScaleMode.entries) {
                        KairoOptionChip(
                            label = mode.label,
                            selected = resolved.scaleMode == mode,
                            accent = accent,
                            onClick = { updateScaleMode(mode) },
                        )
                    }
                }
            }
        }

        // Virtual controls opacity & scale presets (preserves per-button transforms)
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val opacityPct = (resolved.virtualControls.globalOpacity * 100f).roundToInt()
                RetroDeckSectionHeader(title = "Opacità comandi touch", trailing = "$opacityPct%")
                Slider(
                    value = resolved.virtualControls.globalOpacity,
                    onValueChange = { v -> updateVirtualControls { it.copy(globalOpacity = v) } },
                    valueRange = VirtualButtonTransform.MIN_OPACITY..VirtualButtonTransform.MAX_OPACITY,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((value, label) in OPACITY_PRESETS) {
                        KairoOptionChip(
                            label = label,
                            selected = kotlin.math.abs(resolved.virtualControls.globalOpacity - value) < 0.02f,
                            accent = accent,
                            onClick = { updateVirtualControls { it.copy(globalOpacity = value) } },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                val scalePct = (resolved.virtualControls.globalScale * 100f).roundToInt()
                RetroDeckSectionHeader(title = "Scala comandi touch", trailing = "$scalePct%")
                Slider(
                    value = resolved.virtualControls.globalScale,
                    onValueChange = { v -> updateVirtualControls { it.copy(globalScale = v) } },
                    valueRange = 0.65f..1.50f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((value, label) in SCALE_PRESETS) {
                        KairoOptionChip(
                            label = label,
                            selected = kotlin.math.abs(resolved.virtualControls.globalScale - value) < 0.02f,
                            accent = accent,
                            onClick = { updateVirtualControls { it.copy(globalScale = value) } },
                        )
                    }
                }
            }
        }

        // Physical controller visibility switches
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(title = "Visibilità con controller fisico")
                KairoSwitchRow(
                    title = "Mantieni pulsante Menu visibile",
                    checked = resolved.virtualControls.keepMenuVisibleWithController,
                    accent = accent,
                    onCheckedChange = { checked ->
                        updateVirtualControls { it.copy(keepMenuVisibleWithController = checked) }
                    },
                )
                KairoSwitchRow(
                    title = "Mantieni pulsante Layout DS/3DS visibile",
                    checked = resolved.virtualControls.keepLayoutVisibleWithController,
                    accent = accent,
                    onCheckedChange = { checked ->
                        updateVirtualControls { it.copy(keepLayoutVisibleWithController = checked) }
                    },
                )
            }
        }

        // Dual screen mini-screen presets (NDS / 3DS / Global)
        if (isDualScreenScope) {
            RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RetroDeckSectionHeader(
                        title = "Preset Mini-Schermo NDS / 3DS",
                        trailing = resolved.dsLayoutMode.shortLabel,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val allPresets = DsMiniScreenConfig.BUILT_IN_PRESETS + resolved.dsMiniScreen.presets
                        for (preset in allPresets) {
                            KairoOptionChip(
                                label = preset.name,
                                selected =
                                    resolved.dsLayoutMode == preset.layoutMode &&
                                        kotlin.math.abs(resolved.dsMiniScreen.widthFraction - preset.widthFraction) < 0.01f,
                                accent = accent,
                                onClick = { applyMiniPreset(preset) },
                            )
                        }
                    }
                }
            }
        }

        statusMessage?.let { msg ->
            Text(
                text = msg,
                color = palette.success,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        RetroDeckBevelButton(
            label = "Ripristina ambito ${selectedTier.label}",
            onClick = {
                resolved = store.clearTier(selectedTier, selectedSystemId, "")
                statusMessage = "Ambito ${selectedTier.label} ripristinato"
            },
            height = 38.dp,
        )
    }
}

@Composable
private fun KairoOptionChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(KairoGlass.PillRadius)
    Box(
        modifier =
            Modifier
                .clip(shape)
                .background(if (selected) accent.copy(alpha = 0.22f) else palette.panelElevated.copy(alpha = 0.72f))
                .border(1.dp, if (selected) accent else palette.textSecondary.copy(alpha = 0.28f), shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            color = if (selected) palette.textPrimary else palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun KairoSwitchRow(
    title: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = RetroDeckTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            color = palette.textPrimary,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent),
        )
    }
}
