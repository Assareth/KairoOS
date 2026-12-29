/*
 * RetroDeckImportScreen.kt
 *
 * Kairo OS liquid-glass ROM importer adapting to portrait (360dp) and
 * landscape split (780x360) handheld layouts. Uses KairoGlass, LocalKairoAccent,
 * RetroDeckTheme.palette, and clear gamepad focus states.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.importer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelButton
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPlatformBadge
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSectionHeader
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTokens
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.kairoGlass
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.lib.library.GameSystem

private val PanelCorner = KairoGlass.Radius
private val ControlCorner = RetroDeckTokens.RadiusMedium

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RetroDeckImportScreen(
    settingsViewModel: SettingsViewModel,
    homeViewModel: HomeViewModel,
    onOpenHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val context = LocalContext.current
    val settingsState by settingsViewModel.uiState.collectAsState()
    val homeState by homeViewModel.getViewStates().collectAsState(HomeViewModel.UIState())
    val indexing by settingsViewModel.indexingInProgress.collectAsState(false)
    val scanning by settingsViewModel.directoryScanInProgress.collectAsState(false)

    val supportedSystems = remember { GameSystem.all().sortedBy { it.id.dbname } }
    val hasMainFolder = settingsState.currentDirectory.isNotBlank()
    val activeFolderCount = (if (hasMainFolder) 1 else 0) + settingsState.extraFolders.size

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isSplit = maxWidth >= 560.dp && maxWidth > maxHeight
        val outerHorizontal = if (isSplit) 16.dp else 14.dp
        val outerVertical = if (isSplit) 10.dp else 12.dp

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = outerHorizontal, vertical = outerVertical),
            verticalArrangement = Arrangement.spacedBy(if (isSplit) 10.dp else 14.dp),
        ) {
            AnimatedVisibility(visible = homeState.showRomsAccessLostCard) {
                AccessLostBanner(
                    isSplit = isSplit,
                    onRestore = { homeViewModel.chooseLostFolderAgain(context) },
                )
            }

            if (isSplit) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .weight(0.42f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ImportActionsSection(
                            hasMainFolder = hasMainFolder,
                            indexing = indexing,
                            scanning = scanning,
                            compact = true,
                            onChangeMainFolder = { settingsViewModel.changeLocalStorageFolder() },
                            onAddExtraFolder = { settingsViewModel.addStorageFolder() },
                            onScanNow = { LibraryIndexScheduler.scheduleLibrarySync(context) },
                            onCancelScan = { LibraryIndexScheduler.cancelLibrarySync(context) },
                        )
                    }

                    Box(
                        modifier =
                            Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(KairoGlass.Divider),
                    )

                    Column(
                        modifier =
                            Modifier
                                .weight(0.58f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ActiveFoldersSection(
                            hasMainFolder = hasMainFolder,
                            mainFolderName = settingsState.currentDirectoryName,
                            extraFolders = settingsState.extraFolders,
                            activeFolderCount = activeFolderCount,
                            onRemoveFolder = { uri -> settingsViewModel.removeStorageFolder(uri) },
                        )

                        HairlineDivider()

                        SupportedSystemsSection(
                            supportedSystems = supportedSystems,
                        )
                    }
                }
            } else {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ImportActionsSection(
                        hasMainFolder = hasMainFolder,
                        indexing = indexing,
                        scanning = scanning,
                        compact = false,
                        onChangeMainFolder = { settingsViewModel.changeLocalStorageFolder() },
                        onAddExtraFolder = { settingsViewModel.addStorageFolder() },
                        onScanNow = { LibraryIndexScheduler.scheduleLibrarySync(context) },
                        onCancelScan = { LibraryIndexScheduler.cancelLibrarySync(context) },
                    )

                    HairlineDivider()

                    ActiveFoldersSection(
                        hasMainFolder = hasMainFolder,
                        mainFolderName = settingsState.currentDirectoryName,
                        extraFolders = settingsState.extraFolders,
                        activeFolderCount = activeFolderCount,
                        onRemoveFolder = { uri -> settingsViewModel.removeStorageFolder(uri) },
                    )

                    HairlineDivider()

                    SupportedSystemsSection(
                        supportedSystems = supportedSystems,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccessLostBanner(
    isSplit: Boolean,
    onRestore: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(PanelCorner)

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .kairoGlass(active = false, radius = PanelCorner)
                .border(1.dp, palette.warning.copy(alpha = 0.65f), shape)
                .drawBehind {
                    drawRect(
                        color = palette.warning,
                        size = Size(3.dp.toPx(), size.height),
                    )
                }
                .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
    ) {
        if (isSplit) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = palette.warning,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Accesso alla cartella ROM revocato",
                        color = palette.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Ripristina il permesso senza perdere salvataggi o preferiti.",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RetroDeckBevelButton(
                    label = "Ripristina",
                    primary = true,
                    height = 36.dp,
                    onClick = onRestore,
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = palette.warning,
                        modifier = Modifier.padding(top = 1.dp).size(18.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Accesso alla cartella ROM revocato",
                            color = palette.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Seleziona nuovamente la cartella per ripristinare i giochi senza perdere salvataggi o preferiti.",
                            color = palette.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }
                RetroDeckBevelButton(
                    label = "Ripristina",
                    primary = true,
                    height = 38.dp,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRestore,
                )
            }
        }
    }
}

@Composable
private fun ImportActionsSection(
    hasMainFolder: Boolean,
    indexing: Boolean,
    scanning: Boolean,
    compact: Boolean,
    onChangeMainFolder: () -> Unit,
    onAddExtraFolder: () -> Unit,
    onScanNow: () -> Unit,
    onCancelScan: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val isActive = indexing || scanning
    val btnHeight = if (compact) 40.dp else 42.dp

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .kairoGlass(active = false, radius = PanelCorner)
                .padding(horizontal = 14.dp, vertical = if (compact) 12.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
    ) {
        RetroDeckSectionHeader(
            title = "Libreria ROM",
            trailing = if (isActive) "Scansione" else "Pronto",
        )
        SectionRule(accentColor = accent)

        if (!hasMainFolder) {
            Text(
                text = "Seleziona una cartella su memoria interna o SD. Il riconoscimento console, copertine e duplicati è automatico.",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.5.sp,
            )
        } else if (!compact) {
            Text(
                text = "Gestisci le sorgenti ROM o avvia una nuova scansione in background.",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.5.sp,
            )
        }

        AnimatedVisibility(visible = isActive) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .kairoGlass(active = true, radius = ControlCorner)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(KairoGlass.PillRadius)),
                    color = accent,
                    trackColor = accent.copy(alpha = 0.22f),
                )
                Text(
                    text = "Indicizzazione in background — puoi tornare alla Libreria.",
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        RetroDeckBevelButton(
            label = if (hasMainFolder) "Cambia cartella principale" else "Seleziona cartella ROM",
            icon = Icons.Filled.FolderOpen,
            primary = true,
            enabled = !indexing,
            height = btnHeight,
            modifier = Modifier.fillMaxWidth(),
            onClick = onChangeMainFolder,
        )

        if (hasMainFolder) {
            RetroDeckBevelButton(
                label = "Aggiungi cartella / SD",
                icon = Icons.Filled.CreateNewFolder,
                enabled = !indexing,
                height = btnHeight,
                modifier = Modifier.fillMaxWidth(),
                onClick = onAddExtraFolder,
            )
        }

        if (scanning) {
            RetroDeckBevelButton(
                label = "Ferma scansione",
                icon = Icons.Filled.Stop,
                height = btnHeight,
                modifier = Modifier.fillMaxWidth(),
                onClick = onCancelScan,
            )
        } else {
            RetroDeckBevelButton(
                label = "Scansiona ora",
                icon = Icons.Filled.Refresh,
                enabled = hasMainFolder && !indexing,
                height = btnHeight,
                modifier = Modifier.fillMaxWidth(),
                onClick = onScanNow,
            )
        }
    }
}

@Composable
private fun ActiveFoldersSection(
    hasMainFolder: Boolean,
    mainFolderName: String,
    extraFolders: List<SettingsViewModel.ExtraFolder>,
    activeFolderCount: Int,
    onRemoveFolder: (String) -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RetroDeckSectionHeader(
            title = "Cartelle attive",
            trailing = "$activeFolderCount",
        )
        SectionRule(accentColor = accent)

        if (!hasMainFolder) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .kairoGlass(active = false, radius = PanelCorner)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = palette.textMuted,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Nessuna cartella selezionata.",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                )
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .kairoGlass(active = false, radius = PanelCorner),
            ) {
                FolderLedgerRow(
                    label = "PRINCIPALE",
                    name = mainFolderName,
                    isPrimary = true,
                    onRemove = null,
                )
                extraFolders.forEach { folder ->
                    key(folder.uri) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(KairoGlass.Divider),
                        )
                        FolderLedgerRow(
                            label = "SECONDARIA",
                            name = folder.name,
                            isPrimary = false,
                            onRemove = { onRemoveFolder(folder.uri) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupportedSystemsSection(
    supportedSystems: List<GameSystem>,
) {
    val accent = LocalKairoAccent.current
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RetroDeckSectionHeader(
            title = "Console supportate",
            trailing = "${supportedSystems.size}",
        )
        SectionRule(accentColor = accent)

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .kairoGlass(active = false, radius = PanelCorner)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                supportedSystems.forEach { system ->
                    key(system.id.dbname) {
                        RetroDeckPlatformBadge(
                            text = context.getString(system.shortTitleResId),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderLedgerRow(
    label: String,
    name: String,
    isPrimary: Boolean,
    onRemove: (() -> Unit)?,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val leadColor = if (isPrimary) accent else KairoGlass.Divider

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .drawBehind {
                    if (isPrimary) {
                        drawRect(
                            color = leadColor,
                            size = Size(3.dp.toPx(), size.height),
                        )
                    }
                }
                .padding(
                    start = 12.dp,
                    end = if (onRemove != null) 4.dp else 12.dp,
                    top = 2.dp,
                    bottom = 2.dp,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (isPrimary) Icons.Filled.FolderOpen else Icons.Filled.SdCard,
            contentDescription = null,
            tint = if (isPrimary) accent else palette.textSecondary,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                color = palette.textMuted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.6.sp,
            )
            Text(
                text = name.ifBlank { "—" },
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onRemove != null) {
            val interactionSource = remember { MutableInteractionSource() }
            val focused by interactionSource.collectIsFocusedAsState()
            val btnShape = RoundedCornerShape(KairoGlass.PillRadius)

            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(btnShape)
                        .background(if (focused) accent.copy(alpha = 0.22f) else Color.Transparent)
                        .border(
                            width = if (focused) RetroDeckTokens.FocusBorderWidth else 1.dp,
                            color = if (focused) palette.focusRing else KairoGlass.Divider,
                            shape = btnShape,
                        )
                        .semantics { contentDescription = "Rimuovi cartella $name" }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                        ) {
                            RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.BACK)
                            onRemove()
                        },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = null,
                    tint = if (focused) palette.error else palette.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionRule(
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .width(28.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(KairoGlass.PillRadius))
                    .background(accentColor),
        )
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(KairoGlass.Divider),
        )
    }
}

@Composable
private fun HairlineDivider(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(KairoGlass.Divider),
    )
}
