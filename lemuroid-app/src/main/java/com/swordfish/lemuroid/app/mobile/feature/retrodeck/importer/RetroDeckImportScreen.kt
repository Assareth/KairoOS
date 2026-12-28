/*
 * RetroDeckImportScreen.kt
 *
 * Smart ROM importer screen integrating Arcadune's existing SAF folder picker,
 * microSD multi-folder support, automatic platform detection, duplicate handling,
 * and non-blocking LibraryIndexScheduler background indexing.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.importer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelButton
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelPanel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPlatformBadge
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSectionHeader
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTokens
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.lib.library.GameSystem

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

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Access lost alert
        AnimatedVisibility(visible = homeState.showRomsAccessLostCard) {
            RetroDeckBevelPanel(elevated = true) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = palette.warning,
                        modifier = Modifier.size(28.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Accesso alla cartella ROM revocato",
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = "Seleziona nuovamente la cartella per ripristinare l'accesso ai tuoi giochi senza perdere salvataggi o preferiti.",
                            color = palette.textSecondary,
                            fontSize = 11.5.sp,
                        )
                    }
                    RetroDeckBevelButton(
                        label = "Ripristina",
                        primary = true,
                        onClick = { homeViewModel.chooseLostFolderAgain(context) },
                    )
                }
            }
        }

        // Primary actions panel
        RetroDeckBevelPanel(elevated = true) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RetroDeckSectionHeader(
                    title = "Importazione intelligente",
                    trailing = if (indexing || scanning) "Scansione attiva..." else "Pronto",
                )
                Text(
                    text = "Seleziona una cartella su memoria interna o microSD tramite il file picker Android. Il motore di indicizzazione di Arcadune identifica automaticamente la console, associa il core corretto, recupera le copertine e gestisce i duplicati.",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )

                AnimatedVisibility(visible = indexing || scanning) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                            color = palette.accent,
                            trackColor = palette.accentSoft,
                        )
                        Text(
                            text = "Indicizzazione in background in corso — puoi continuare a navigare nella Home.",
                            color = palette.accentDeep,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RetroDeckBevelButton(
                        label = if (hasMainFolder) "Cambia cartella principale" else "Seleziona cartella ROM",
                        icon = Icons.Filled.FolderOpen,
                        primary = true,
                        enabled = !indexing,
                        onClick = { settingsViewModel.changeLocalStorageFolder() },
                    )
                    if (hasMainFolder) {
                        RetroDeckBevelButton(
                            label = "Aggiungi cartella / microSD",
                            icon = Icons.Filled.CreateNewFolder,
                            enabled = !indexing,
                            onClick = { settingsViewModel.addStorageFolder() },
                        )
                    }
                    if (scanning) {
                        RetroDeckBevelButton(
                            label = "Ferma scansione",
                            icon = Icons.Filled.Stop,
                            onClick = { LibraryIndexScheduler.cancelLibrarySync(context) },
                        )
                    } else {
                        RetroDeckBevelButton(
                            label = "Scansiona ora",
                            icon = Icons.Filled.Refresh,
                            enabled = hasMainFolder && !indexing,
                            onClick = { LibraryIndexScheduler.scheduleLibrarySync(context) },
                        )
                    }
                    RetroDeckBevelButton(
                        label = "Vai alla Home",
                        onClick = onOpenHome,
                    )
                }
            }
        }

        // Configured folders
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(
                    title = "Cartelle configurate",
                    trailing = "${(if (hasMainFolder) 1 else 0) + settingsState.extraFolders.size} attive",
                )
                if (!hasMainFolder) {
                    Text(
                        text = "Nessuna cartella selezionata. Tocca \"Seleziona cartella ROM\" per iniziare.",
                        color = palette.textMuted,
                        fontSize = 12.sp,
                    )
                } else {
                    FolderRow(
                        label = "Principale",
                        name = settingsState.currentDirectoryName,
                        onRemove = null,
                    )
                    settingsState.extraFolders.forEach { folder ->
                        FolderRow(
                            label = "Aggiuntiva / microSD",
                            name = folder.name,
                            onRemove = { settingsViewModel.removeStorageFolder(folder.uri) },
                        )
                    }
                }
            }
        }

        // Auto-detected platforms (read directly from GameSystem.all())
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(
                    title = "Sistemi riconosciuti automaticamente",
                    trailing = "${supportedSystems.size} piattaforme",
                )
                Text(
                    text = "Non è necessario scegliere manualmente la console: inserisci i file in qualsiasi sottocartella o usa i nomi standard qui sotto.",
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                )
                Spacer(modifier = Modifier.height(2.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    supportedSystems.forEach { system ->
                        RetroDeckPlatformBadge(
                            text = "${context.getString(system.shortTitleResId)} (${system.id.dbname})",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderRow(
    label: String,
    name: String,
    onRemove: (() -> Unit)?,
) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(palette.shellSurface, shape)
                .border(1.dp, palette.border, shape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (onRemove == null) Icons.Filled.FolderOpen else Icons.Filled.SdCard,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label.uppercase(),
                color = palette.textMuted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = name.ifBlank { "—" },
                color = palette.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Rimuovi cartella",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
