/*
 * RetroDeckTrophiesScreen.kt
 *
 * Sala dei Trofei powered strictly by the real RetroAchievements backend:
 * - RetroAchievementsPreferences (encrypted Android Keystore session token)
 * - RetroAchievementsAuthClient (real login / verify & refresh)
 * - RetroAchievementsOfflineQueue (real pending unlock/leaderboard sync queue)
 * - RetroAchievementsConsoleMap (real platform compatibility check on library games)
 *
 * Kairo OS liquid-glass layout adapting to portrait (360dp) and landscape
 * split (780x360) handheld screens. No fabricated achievements, rankings, or
 * progress percentages.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.trophies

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelButton
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPlatformBadge
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSectionHeader
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTokens
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.kairoGlass
import com.swordfish.lemuroid.app.mobile.feature.settings.achievements.RetroAchievementsSettingsViewModel
import com.swordfish.lemuroid.lib.achievements.RetroAchievementsConsoleMap
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.flow.flowOf

private val PanelCorner = KairoGlass.Radius
private val ControlCorner = RetroDeckTokens.RadiusMedium
private const val COMPATIBLE_GAMES_LIMIT = 16

@Composable
fun RetroDeckTrophiesScreen(
    viewModel: RetroAchievementsSettingsViewModel,
    retrogradeDb: RetrogradeDatabase,
    onOpenRaSettings: () -> Unit,
    onPlayGame: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val uiState by viewModel.uiState.collectAsState()
    val compatibleSystemIds =
        remember {
            GameSystem.all()
                .filter { RetroAchievementsConsoleMap.isSupported(it.id) }
                .map { it.id.dbname }
        }
    val gameDao = remember(retrogradeDb) { retrogradeDb.gameDao() }
    val compatibleGames by
        remember(gameDao, compatibleSystemIds) {
            if (compatibleSystemIds.isEmpty()) {
                flowOf(emptyList())
            } else {
                gameDao.selectFirstBySystems(compatibleSystemIds, COMPATIBLE_GAMES_LIMIT)
            }
        }.collectAsState(initial = emptyList())
    val compatibleGamesCount by
        remember(gameDao, compatibleSystemIds) {
            if (compatibleSystemIds.isEmpty()) {
                flowOf(0)
            } else {
                gameDao.countBySystems(compatibleSystemIds)
            }
        }.collectAsState(initial = 0)

    LaunchedEffect(Unit) {
        viewModel.refreshAccountIfNeeded()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isSplit = maxWidth >= 560.dp && maxWidth > maxHeight
        val outerHorizontal = if (isSplit) 16.dp else 14.dp
        val outerVertical = if (isSplit) 10.dp else 12.dp

        if (isSplit) {
            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = outerHorizontal, vertical = outerVertical),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(
                    modifier =
                        Modifier
                            .weight(0.46f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AccountSection(
                        uiState = uiState,
                        compact = true,
                        onUsernameChanged = viewModel::onUsernameChanged,
                        onPasswordChanged = viewModel::onPasswordChanged,
                        onSignIn = { viewModel.signIn() },
                        onRefresh = { viewModel.refreshAccount(silent = false) },
                        onSyncQueue = { viewModel.syncPendingOfflineQueue() },
                        onOpenRaSettings = onOpenRaSettings,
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
                            .weight(0.54f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CompatibleGamesSection(
                        compatibleGames = compatibleGames,
                        totalCompatibleCount = compatibleGamesCount,
                        onPlayGame = onPlayGame,
                    )

                    HairlineDivider()

                    ApiCapabilityNotice()
                }
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = outerHorizontal, vertical = outerVertical),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AccountSection(
                    uiState = uiState,
                    compact = false,
                    onUsernameChanged = viewModel::onUsernameChanged,
                    onPasswordChanged = viewModel::onPasswordChanged,
                    onSignIn = { viewModel.signIn() },
                    onRefresh = { viewModel.refreshAccount(silent = false) },
                    onSyncQueue = { viewModel.syncPendingOfflineQueue() },
                    onOpenRaSettings = onOpenRaSettings,
                )

                HairlineDivider()

                CompatibleGamesSection(
                    compatibleGames = compatibleGames,
                    totalCompatibleCount = compatibleGamesCount,
                    onPlayGame = onPlayGame,
                )

                HairlineDivider()

                ApiCapabilityNotice()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountSection(
    uiState: RetroAchievementsSettingsViewModel.UiState,
    compact: Boolean,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onSignIn: () -> Unit,
    onRefresh: () -> Unit,
    onSyncQueue: () -> Unit,
    onOpenRaSettings: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val account = uiState.settings.account
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    if (account == null) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .kairoGlass(active = false, radius = PanelCorner)
                    .padding(horizontal = 14.dp, vertical = if (compact) 12.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
        ) {
            RetroDeckSectionHeader(
                title = "RetroAchievements",
                trailing = "Non connesso",
            )
            SectionRule(accentColor = accent)

            Text(
                text = "Accedi per sincronizzare punteggio reale, notifiche in-game e coda offline. Token cifrato con Android Keystore.",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.5.sp,
            )

            RetroDeckInputField(
                label = "Nome utente",
                placeholder = "utente",
                value = uiState.usernameInput,
                onValueChange = onUsernameChanged,
                enabled = !uiState.isSigningIn,
                isPassword = false,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next,
                    ),
                keyboardActions =
                    KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
            )
            RetroDeckInputField(
                label = "Password",
                placeholder = "••••••••",
                value = uiState.passwordInput,
                onValueChange = onPasswordChanged,
                enabled = !uiState.isSigningIn,
                isPassword = true,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                keyboardActions =
                    KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            if (!uiState.isSigningIn) onSignIn()
                        },
                    ),
            )

            uiState.errorMessage?.let { error ->
                InlineErrorRule(text = error)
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
                    height = if (compact) 38.dp else 40.dp,
                    onClick = onSignIn,
                )
                RetroDeckBevelButton(
                    label = "Impostazioni Trofei",
                    icon = Icons.Filled.Settings,
                    height = if (compact) 38.dp else 40.dp,
                    onClick = onOpenRaSettings,
                )
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val avatarSize = if (compact) 46.dp else 52.dp
                Box(
                    modifier =
                        Modifier
                            .size(avatarSize)
                            .clip(RoundedCornerShape(ControlCorner))
                            .background(palette.panelElevated)
                            .border(1.5.dp, palette.gold, RoundedCornerShape(ControlCorner)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = palette.gold,
                        modifier = Modifier.size(22.dp),
                    )
                    AsyncImage(
                        model = account.avatarUrl,
                        contentDescription = account.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = account.displayName,
                        color = palette.textPrimary,
                        fontSize = if (compact) 14.5.sp else 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "@${account.username}",
                        color = palette.textMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(6.dp)
                                    .background(
                                        color = if (uiState.settings.enabled) palette.success else palette.textMuted,
                                        shape = RoundedCornerShape(1.dp),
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
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                RetroDeckBevelButton(
                    label = "Opzioni",
                    icon = Icons.Filled.Settings,
                    height = if (compact) 34.dp else 36.dp,
                    onClick = onOpenRaSettings,
                )
            }

            // Glass 2x2 hairline-ruled telemetry grid (readable at 360dp portrait and split landscape)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .kairoGlass(active = false, radius = PanelCorner),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawRect(
                                    color = KairoGlass.Divider,
                                    topLeft = Offset(x = size.width / 2f, y = 0f),
                                    size = Size(width = 1.dp.toPx(), height = size.height),
                                )
                            },
                ) {
                    StatCell(
                        label = "TOTALE",
                        value = "${account.totalPoints} pt",
                        valueColor = palette.gold,
                        modifier = Modifier.weight(1f),
                    )
                    StatCell(
                        label = "HARDCORE",
                        value = "${account.score} pt",
                        valueColor = accent,
                        modifier = Modifier.weight(1f),
                    )
                }
                HairlineDivider()
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawRect(
                                    color = KairoGlass.Divider,
                                    topLeft = Offset(x = size.width / 2f, y = 0f),
                                    size = Size(width = 1.dp.toPx(), height = size.height),
                                )
                            },
                ) {
                    StatCell(
                        label = "SOFTCORE",
                        value = "${account.softcoreScore} pt",
                        valueColor = palette.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    StatCell(
                        label = "IN CODA",
                        value = "${uiState.pendingOfflineCount}",
                        valueColor = if (uiState.pendingOfflineCount > 0) palette.warning else palette.success,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            uiState.errorMessage?.let { error ->
                InlineErrorRule(text = error)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckBevelButton(
                    label = if (uiState.isRefreshing) "Aggiornamento..." else "Aggiorna profilo",
                    icon = Icons.Filled.Refresh,
                    primary = true,
                    enabled = !uiState.isRefreshing,
                    height = if (compact) 38.dp else 40.dp,
                    onClick = onRefresh,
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
                    height = if (compact) 38.dp else 40.dp,
                    onClick = onSyncQueue,
                )
            }
        }
    }
}

@Composable
private fun CompatibleGamesSection(
    compatibleGames: List<Game>,
    totalCompatibleCount: Int,
    onPlayGame: (Game) -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RetroDeckSectionHeader(
            title = "Giochi compatibili",
            trailing = "$totalCompatibleCount",
        )
        SectionRule(accentColor = accent)

        if (compatibleGames.isEmpty() && totalCompatibleCount == 0) {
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
                    imageVector = Icons.Filled.SportsEsports,
                    contentDescription = null,
                    tint = palette.textMuted,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Nessun gioco compatibile trovato. Importa le tue ROM dalla scheda Importa.",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                compatibleGames.forEach { game ->
                    key(game.id) {
                        val sysShort =
                            remember(game.systemId) {
                                runCatching { context.getString(GameSystem.findById(game.systemId).shortTitleResId) }
                                    .getOrDefault(game.systemId)
                            }
                        CompatibleGameRow(
                            title = game.displayName(),
                            systemLabel = sysShort,
                            onClick = { onPlayGame(game) },
                        )
                    }
                }
                val remainingCount = totalCompatibleCount - compatibleGames.size
                if (compatibleGames.isNotEmpty() && remainingCount > 0) {
                    Text(
                        text = "...e altri $remainingCount titoli compatibili nella Home.",
                        color = palette.textMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
    }
}

@Composable
private fun CompatibleGameRow(
    title: String,
    systemLabel: String,
    onClick: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(ControlCorner)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .kairoGlass(active = focused, radius = ControlCorner)
                .then(
                    if (focused) {
                        Modifier.border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, shape)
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
                .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.SportsEsports,
            contentDescription = null,
            tint = if (focused) palette.focusRing else accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = title,
            color = palette.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        RetroDeckPlatformBadge(systemLabel)
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = "Dettagli di $title",
            tint = if (focused) palette.focusRing else accent,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun ApiCapabilityNotice() {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .kairoGlass(active = false, radius = PanelCorner)
                .drawBehind {
                    drawRect(
                        color = accent,
                        size = Size(3.dp.toPx(), size.height),
                    )
                }
                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        RetroDeckSectionHeader(
            title = "Stato trofei per gioco",
            trailing = "rcheevos 12.5",
        )
        Text(
            text = "La lista completa degli achievement ottenuti e da sbloccare viene recuperata in tempo reale tramite rcheevos durante la sessione di gioco (menu pausa > Achievements). Fuori dal gameplay vengono mostrati solo il punteggio reale dell'account, la coda offline e i giochi compatibili nella libreria.",
            color = palette.textSecondary,
            fontSize = 11.sp,
            lineHeight = 15.5.sp,
        )
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    Column(
        modifier =
            modifier
                .heightIn(min = 52.dp)
                .drawBehind {
                    drawRect(
                        color = valueColor,
                        size = Size(2.dp.toPx(), size.height),
                    )
                }
                .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            color = palette.textMuted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.6.sp,
            maxLines = 1,
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RetroDeckInputField(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    isPassword: Boolean,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
) {
    val palette = RetroDeckTheme.palette
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(ControlCorner)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label.uppercase(),
            color = if (focused) palette.focusRing else palette.textMuted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.6.sp,
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            textStyle =
                TextStyle(
                    color = if (enabled) palette.textPrimary else palette.textMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
            cursorBrush = SolidColor(palette.focusRing),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            decorationBox = { innerTextField ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .kairoGlass(active = focused, radius = ControlCorner)
                            .then(
                                if (focused) {
                                    Modifier.border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, shape)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = palette.textMuted,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

@Composable
private fun InlineErrorRule(text: String) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(ControlCorner)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .kairoGlass(active = false, radius = ControlCorner)
                .border(1.dp, palette.error.copy(alpha = 0.65f), shape)
                .drawBehind {
                    drawRect(
                        color = palette.error,
                        size = Size(3.dp.toPx(), size.height),
                    )
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            color = palette.error,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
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
