/*
 * RetroDeckTrophiesScreen.kt
 *
 * Sala dei Trofei powered strictly by Arcadune's real RetroAchievements backend:
 * - RetroAchievementsPreferences (encrypted Android Keystore session token)
 * - RetroAchievementsAuthClient (real login / verify & refresh)
 * - RetroAchievementsOfflineQueue (real pending unlock/leaderboard sync queue)
 * - RetroAchievementsConsoleMap (real platform compatibility check on library games)
 *
 * No fabricated achievements, rankings, or progress percentages.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.trophies

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelButton
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelPanel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPlatformBadge
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSectionHeader
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTokens
import com.swordfish.lemuroid.app.mobile.feature.settings.achievements.RetroAchievementsSettingsViewModel
import com.swordfish.lemuroid.lib.achievements.RetroAchievementsConsoleMap
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RetroDeckTrophiesScreen(
    viewModel: RetroAchievementsSettingsViewModel,
    retrogradeDb: RetrogradeDatabase,
    onOpenRaSettings: () -> Unit,
    onPlayGame: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val allGames by remember { retrogradeDb.gameDao().selectAllFlow() }.collectAsState(initial = emptyList())

    LaunchedEffect(Unit) {
        viewModel.refreshAccountIfNeeded()
    }

    val compatibleGames =
        remember(allGames) {
            allGames.filter { game ->
                runCatching { RetroAchievementsConsoleMap.isSupported(GameSystem.findById(game.systemId).id) }
                    .getOrDefault(false)
            }
        }

    val account = uiState.settings.account

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (account == null) {
            // Sign-in card
            RetroDeckBevelPanel(elevated = true) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    RetroDeckSectionHeader(
                        title = "Sala dei Trofei — RetroAchievements",
                        trailing = "Non connesso",
                    )
                    Text(
                        text = "Accedi con il tuo account RetroAchievements per sincronizzare punteggio reale, notifiche di sblocco in-game e coda offline. Il token viene salvato cifrato con Android Keystore.",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )

                    RetroDeckInputField(
                        label = "Nome utente",
                        value = uiState.usernameInput,
                        onValueChange = viewModel::onUsernameChanged,
                        isPassword = false,
                    )
                    RetroDeckInputField(
                        label = "Password",
                        value = uiState.passwordInput,
                        onValueChange = viewModel::onPasswordChanged,
                        isPassword = true,
                    )

                    uiState.errorMessage?.let { error ->
                        Text(
                            text = error,
                            color = palette.error,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RetroDeckBevelButton(
                            label = if (uiState.isSigningIn) "Accesso..." else "Accedi",
                            icon = Icons.Filled.EmojiEvents,
                            primary = true,
                            enabled = !uiState.isSigningIn,
                            onClick = { viewModel.signIn() },
                        )
                        RetroDeckBevelButton(
                            label = "Impostazioni Trofei",
                            icon = Icons.Filled.Settings,
                            onClick = onOpenRaSettings,
                        )
                    }
                }
            }
        } else {
            // Profile card with real account stats
            RetroDeckBevelPanel(elevated = true) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.shellSurface)
                                    .border(1.5.dp, palette.gold, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EmojiEvents,
                                contentDescription = null,
                                tint = palette.gold,
                                modifier = Modifier.size(28.dp),
                            )
                            AsyncImage(
                                model = account.avatarUrl,
                                contentDescription = account.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = account.displayName,
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "@${account.username}",
                                color = palette.textMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(8.dp)
                                            .background(
                                                if (uiState.settings.enabled) palette.success else palette.textMuted,
                                                CircleShape,
                                            ),
                                )
                                Text(
                                    text =
                                        if (uiState.settings.enabled) {
                                            "Sincronizzazione attiva"
                                        } else {
                                            "Disattivato nelle impostazioni"
                                        },
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        RetroDeckBevelButton(
                            label = "Opzioni",
                            icon = Icons.Filled.Settings,
                            onClick = onOpenRaSettings,
                        )
                    }

                    // Real stats row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatTile("TOTALE", "${account.totalPoints} pt", palette.gold, Modifier.weight(1f))
                        StatTile("HARDCORE", "${account.score} pt", palette.accent, Modifier.weight(1f))
                        StatTile("SOFTCORE", "${account.softcoreScore} pt", palette.textPrimary, Modifier.weight(1f))
                        StatTile(
                            "IN CODA",
                            "${uiState.pendingOfflineCount}",
                            if (uiState.pendingOfflineCount > 0) palette.warning else palette.success,
                            Modifier.weight(1f),
                        )
                    }

                    uiState.errorMessage?.let { error ->
                        Text(
                            text = error,
                            color = palette.error,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    // Sync controls
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RetroDeckBevelButton(
                            label = if (uiState.isRefreshing) "Aggiornamento..." else "Aggiorna profilo",
                            icon = Icons.Filled.Refresh,
                            primary = true,
                            enabled = !uiState.isRefreshing,
                            onClick = { viewModel.refreshAccount(silent = false) },
                        )
                        RetroDeckBevelButton(
                            label =
                                if (uiState.isSyncingOffline) {
                                    "Invio coda..."
                                } else {
                                    "Sincronizza coda (${uiState.pendingOfflineCount})"
                                },
                            icon = if (uiState.pendingOfflineCount > 0) Icons.Filled.CloudSync else Icons.Filled.CloudDone,
                            enabled = !uiState.isSyncingOffline && uiState.pendingOfflineCount > 0,
                            onClick = { viewModel.syncPendingOfflineQueue() },
                        )
                    }
                }
            }
        }

        // Honest API capability notice
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RetroDeckSectionHeader(title = "Stato trofei per gioco", trailing = "API rcheevos 12.5")
                Text(
                    text = "Arcadune recupera la lista completa degli achievement ottenuti e da sbloccare in tempo reale tramite rcheevos durante la sessione di gioco (menu pausa > Achievements). Per evitare dati inventati, fuori dal gameplay vengono mostrati solo il punteggio reale dell'account, la coda offline e i giochi compatibili nella tua libreria.",
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
            }
        }

        // Real RA-compatible games in library
        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(
                    title = "Giochi compatibili nella libreria",
                    trailing = "${compatibleGames.size} titoli",
                )
                if (compatibleGames.isEmpty()) {
                    Text(
                        text = "Nessun gioco compatibile trovato. Importa le tue ROM dalla scheda Importa.",
                        color = palette.textMuted,
                        fontSize = 12.sp,
                    )
                } else {
                    compatibleGames.take(16).forEach { game ->
                        val sysShort =
                            remember(game.systemId) {
                                runCatching { context.getString(GameSystem.findById(game.systemId).shortTitleResId) }
                                    .getOrDefault(game.systemId)
                            }
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                                    .background(palette.shellSurface)
                                    .border(1.dp, palette.border, RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                                    .clickable { onPlayGame(game) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SportsEsports,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = game.displayName(),
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            RetroDeckPlatformBadge(sysShort)
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Avvia",
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (compatibleGames.size > 16) {
                        Text(
                            text = "...e altri ${compatibleGames.size - 16} titoli compatibili nella Home.",
                            color = palette.textMuted,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)
    Column(
        modifier =
            modifier
                .background(palette.shellSurface, shape)
                .border(1.dp, palette.border, shape)
                .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            color = palette.textMuted,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

@Composable
private fun RetroDeckInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    isPassword: Boolean,
) {
    val palette = RetroDeckTheme.palette
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .background(palette.panelElevated, RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                    .border(1.dp, palette.border, RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                    .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                textStyle =
                    TextStyle(
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
