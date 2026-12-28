/*
 * RetroDeckHomeScreen.kt
 *
 * Universal RetroDeck OS Home screen:
 * - All imported games together regardless of platform (no forced console selector)
 * - Continue Playing horizontal strip
 * - Search bar + Favorites toggle + Sort selector (Last Played / Name / Import Date / Most Played)
 * - Virtualized LazyVerticalGrid with cover art, platform badge, playtime, last played, save indicator
 * - Selected game preview strip (landscape & portrait responsive)
 * - Full controller focus support (D-pad / analog stick + A launch, X info, START menu)
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.home

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.collectAsLazyPagingItems
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelButton
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelPanel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPlatformBadge
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSectionHeader
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTokens
import com.swordfish.lemuroid.app.shared.game.PlayTimeTracker
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.dao.GameSortOrder
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RetroDeckHomeScreen(
    viewModel: RetroDeckHomeViewModel,
    onGamePlay: (Game) -> Unit,
    onGameContextMenu: (Game) -> Unit,
    onOpenImport: () -> Unit,
    onOpenTrophies: () -> Unit,
    notices: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val sortOrder by viewModel.sortOrder.collectAsState()
    val favoritesOnly by viewModel.favoritesOnly.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val continuePlaying by viewModel.continuePlaying.collectAsState()
    val totalGamesCount by viewModel.totalGamesCount.collectAsState()
    val favoritesCount by viewModel.favoritesCount.collectAsState()
    val selectedGame by viewModel.selectedGame.collectAsState()
    val saveAvailability by viewModel.saveAvailability.collectAsState()

    val isSearching = searchQuery.isNotBlank()
    val pagedItems =
        if (isSearching) {
            viewModel.searchResults.collectAsLazyPagingItems()
        } else {
            viewModel.universalGames.collectAsLazyPagingItems()
        }

    // Keep a sensible default selected game for preview & instant A launch
    LaunchedEffect(pagedItems.itemCount, continuePlaying) {
        if (selectedGame == null) {
            val first =
                continuePlaying.firstOrNull()
                    ?: if (pagedItems.itemCount > 0) pagedItems.peek(0) else null
            if (first != null) viewModel.selectGame(first)
        }
    }

    val columns = if (isLandscape) 4 else 2

    Row(modifier = modifier.fillMaxSize()) {
        // Main library column
        Column(
            modifier =
                Modifier
                    .weight(if (isLandscape && selectedGame != null && totalGamesCount > 0) 1.65f else 1f)
                    .fillMaxHeight(),
        ) {
            // Controls bar: Search + Favorites + Sort
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Search field
                val searchShape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(36.dp)
                            .background(palette.panelElevated, searchShape)
                            .border(1.dp, palette.border, searchShape)
                            .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Cerca",
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Cerca giochi...",
                                color = palette.textMuted,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.updateSearchQuery(it) },
                            singleLine = true,
                            textStyle =
                                TextStyle(
                                    color = palette.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Pulisci",
                            tint = palette.textSecondary,
                            modifier =
                                Modifier
                                    .size(16.dp)
                                    .clickable { viewModel.updateSearchQuery("") },
                        )
                    }
                }

                // Favorites filter chip
                FilterChipButton(
                    label = if (favoritesCount > 0) "Preferiti ($favoritesCount)" else "Preferiti",
                    icon = Icons.Filled.Favorite,
                    active = favoritesOnly,
                    onClick = { viewModel.setFavoritesOnly(!favoritesOnly) },
                )

                // Sort cycle chip
                FilterChipButton(
                    label = sortLabel(sortOrder),
                    icon = Icons.Filled.Sort,
                    active = false,
                    onClick = { viewModel.cycleSortOrder() },
                )
            }

            // Library content
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // System notices (ROM access lost, updates, etc.)
                item(span = { GridItemSpan(maxLineSpan) }, key = "notices") {
                    notices()
                }

                // Continue Playing strip
                if (!isSearching && !favoritesOnly && continuePlaying.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "continue_header") {
                        RetroDeckSectionHeader(
                            title = "Continua a giocare",
                            trailing = "${continuePlaying.size} recenti",
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                        )
                    }
                    item(span = { GridItemSpan(maxLineSpan) }, key = "continue_row") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp),
                        ) {
                            items(continuePlaying, key = { "cp_${it.id}" }) { game ->
                                ContinuePlayingCard(
                                    game = game,
                                    isSelected = selectedGame?.id == game.id,
                                    hasSave = saveAvailability[game.id] == true,
                                    onSelect = { viewModel.selectGame(game) },
                                    onPlay = {
                                        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                                        onGamePlay(game)
                                    },
                                    onLongClick = { onGameContextMenu(game) },
                                )
                            }
                        }
                    }
                }

                // Universal Library header
                item(span = { GridItemSpan(maxLineSpan) }, key = "library_header") {
                    val title =
                        when {
                            isSearching -> "Risultati ricerca"
                            favoritesOnly -> "I tuoi preferiti"
                            else -> "Libreria universale"
                        }
                    RetroDeckSectionHeader(
                        title = title,
                        trailing =
                            when {
                                isSearching -> "${pagedItems.itemCount} trovati"
                                totalGamesCount > 0 -> "$totalGamesCount titoli"
                                else -> null
                            },
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                    )
                }

                // Empty library state
                if (totalGamesCount == 0 && !isSearching) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "empty_library") {
                        EmptyLibraryCard(onOpenImport = onOpenImport)
                    }
                } else {
                    items(
                        count = pagedItems.itemCount,
                        key = { index -> pagedItems.peek(index)?.id ?: "idx_$index" },
                    ) { index ->
                        val game = pagedItems[index]
                        if (game != null) {
                            LaunchedEffect(game.id) { viewModel.checkSaveForGame(game) }
                            UniversalGameCard(
                                game = game,
                                isSelected = selectedGame?.id == game.id,
                                hasSave = saveAvailability[game.id] == true,
                                raSupported = viewModel.supportsAchievements(game),
                                onSelect = { viewModel.selectGame(game) },
                                onPlay = {
                                    RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                                    onGamePlay(game)
                                },
                                onLongClick = { onGameContextMenu(game) },
                            )
                        }
                    }
                }
            }

            // Compact bottom preview bar in portrait when a game is selected
            AnimatedVisibility(visible = !isLandscape && selectedGame != null && totalGamesCount > 0) {
                selectedGame?.let { game ->
                    CompactSelectedGameBar(
                        game = game,
                        hasSave = saveAvailability[game.id] == true,
                        onPlay = { onGamePlay(game) },
                        onMenu = { onGameContextMenu(game) },
                    )
                }
            }
        }

        // Landscape right-side detail panel (console handheld style)
        if (isLandscape && selectedGame != null && totalGamesCount > 0) {
            selectedGame?.let { game ->
                LandscapeGameInspector(
                    game = game,
                    hasSave = saveAvailability[game.id] == true,
                    raSupported = viewModel.supportsAchievements(game),
                    onPlay = { onGamePlay(game) },
                    onMenu = { onGameContextMenu(game) },
                    onOpenTrophies = onOpenTrophies,
                    modifier =
                        Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                            .padding(top = 8.dp, end = 12.dp, bottom = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun FilterChipButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    Row(
        modifier =
            Modifier
                .height(36.dp)
                .clip(shape)
                .background(if (active) palette.accent else palette.panelElevated)
                .border(
                    width = if (focused) RetroDeckTokens.FocusBorderWidth else 1.dp,
                    color =
                        when {
                            focused -> palette.focusRing
                            active -> palette.accentDeep
                            else -> palette.border
                        },
                    shape = shape,
                )
                .clickable(
                    interactionSource = interactions,
                    indication = null,
                    onClick = {
                        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TICK)
                        onClick()
                    },
                )
                .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) palette.onAccent else palette.accent,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            color = if (active) palette.onAccent else palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinuePlayingCard(
    game: Game,
    isSelected: Boolean,
    hasSave: Boolean,
    onSelect: () -> Unit,
    onPlay: () -> Unit,
    onLongClick: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val context = LocalContext.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val systemLabel = remember(game.systemId) { shortSystemLabel(context, game.systemId) }
    val shape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)

    Row(
        modifier =
            Modifier
                .width(214.dp)
                .height(74.dp)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(palette.panelElevated, palette.panel)))
                .border(
                    width = if (focused || isSelected) 2.dp else 1.dp,
                    color = if (focused || isSelected) palette.focusRing else palette.border,
                    shape = shape,
                )
                .onFocusChanged {
                    if (it.isFocused) {
                        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TICK)
                        onSelect()
                    }
                }
                .combinedClickable(
                    interactionSource = interactions,
                    indication = null,
                    onClick = {
                        onSelect()
                        onPlay()
                    },
                    onLongClick = onLongClick,
                )
                .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GameCoverThumb(
            game = game,
            modifier =
                Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(1.dp, palette.border, RoundedCornerShape(6.dp)),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = game.displayName(),
                color = palette.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 13.sp,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                RetroDeckPlatformBadge(systemLabel)
                if (hasSave) {
                    Icon(
                        imageVector = Icons.Filled.Save,
                        contentDescription = "Salvataggio disponibile",
                        tint = palette.success,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UniversalGameCard(
    game: Game,
    isSelected: Boolean,
    hasSave: Boolean,
    raSupported: Boolean,
    onSelect: () -> Unit,
    onPlay: () -> Unit,
    onLongClick: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val context = LocalContext.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val systemLabel = remember(game.systemId) { shortSystemLabel(context, game.systemId) }
    val playTime = remember(game.playTimeMs) { formatCompactPlayTime(game.playTimeMs) }
    val shape = RoundedCornerShape(RetroDeckTokens.RadiusMedium)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Brush.verticalGradient(listOf(palette.panelElevated, palette.panel)))
                .border(
                    width = if (focused || isSelected) RetroDeckTokens.FocusBorderWidth else 1.dp,
                    color = if (focused || isSelected) palette.focusRing else palette.border,
                    shape = shape,
                )
                .onFocusChanged {
                    if (it.isFocused) {
                        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TICK)
                        onSelect()
                    }
                }
                .combinedClickable(
                    interactionSource = interactions,
                    indication = null,
                    onClick = {
                        if (isSelected) onPlay() else onSelect()
                    },
                    onLongClick = onLongClick,
                )
                .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.05f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.shellSurface)
                    .border(0.75.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
        ) {
            GameCoverThumb(game = game, modifier = Modifier.fillMaxSize())

            // Platform badge top-left
            RetroDeckPlatformBadge(
                text = systemLabel,
                modifier = Modifier.align(Alignment.TopStart).padding(5.dp),
            )

            // Status icons top-right
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (game.isFavorite) {
                    SmallOverlayIcon(Icons.Filled.Favorite, palette.error)
                }
                if (hasSave) {
                    SmallOverlayIcon(Icons.Filled.Save, palette.success)
                }
            }
        }

        Text(
            text = game.displayName(),
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = playTime,
                color = palette.textMuted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
            if (raSupported) {
                Icon(
                    imageVector = Icons.Filled.EmojiEvents,
                    contentDescription = "RetroAchievements supportato",
                    tint = palette.gold,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@Composable
private fun SmallOverlayIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
) {
    val palette = RetroDeckTheme.palette
    Box(
        modifier =
            Modifier
                .size(18.dp)
                .background(palette.panelElevated.copy(alpha = 0.9f), CircleShape)
                .border(0.75.dp, palette.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(11.dp))
    }
}

@Composable
private fun LandscapeGameInspector(
    game: Game,
    hasSave: Boolean,
    raSupported: Boolean,
    onPlay: () -> Unit,
    onMenu: () -> Unit,
    onOpenTrophies: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val context = LocalContext.current
    val systemFull =
        remember(game.systemId) {
            runCatching { context.getString(GameSystem.findById(game.systemId).titleResId) }.getOrDefault(game.systemId)
        }
    val playTimeLabel = remember(game) { PlayTimeTracker.formatForGame(context, game) }
    val lastPlayed = remember(game.lastPlayedAt) { formatLastPlayed(game.lastPlayedAt) }

    RetroDeckBevelPanel(
        modifier = modifier,
        cornerRadius = RetroDeckTokens.RadiusLarge,
        elevated = true,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GameCoverThumb(
                    game = game,
                    modifier =
                        Modifier
                            .size(86.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.5.dp, palette.border, RoundedCornerShape(10.dp)),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    RetroDeckPlatformBadge(systemFull)
                    Text(
                        text = game.displayName(),
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 18.sp,
                    )
                    if (!game.developer.isNullOrBlank()) {
                        Text(
                            text = game.developer!!,
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Essential metadata grid
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                        .background(palette.shellSurface)
                        .border(1.dp, palette.border, RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                        .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                InfoRow(Icons.Filled.Schedule, "Tempo di gioco", playTimeLabel)
                InfoRow(Icons.Filled.SportsEsports, "Ultima partita", lastPlayed)
                InfoRow(
                    Icons.Filled.Save,
                    "Salvataggio",
                    if (hasSave) "Disponibile (.srm)" else "Nessuno",
                    valueColor = if (hasSave) palette.success else palette.textMuted,
                )
                InfoRow(
                    Icons.Filled.EmojiEvents,
                    "Trofei",
                    if (raSupported) "RetroAchievements attivo in-game" else "Non supportati",
                    valueColor = if (raSupported) palette.gold else palette.textMuted,
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckBevelButton(
                    label = "Avvia",
                    icon = Icons.Filled.PlayArrow,
                    primary = true,
                    onClick = onPlay,
                    modifier = Modifier.weight(1.3f),
                )
                RetroDeckBevelButton(
                    label = "Menu",
                    icon = Icons.Filled.MoreVert,
                    primary = false,
                    onClick = onMenu,
                    modifier = Modifier.weight(0.9f),
                )
            }
            if (raSupported) {
                RetroDeckBevelButton(
                    label = "Sala Trofei",
                    icon = Icons.Filled.EmojiEvents,
                    primary = false,
                    onClick = onOpenTrophies,
                    modifier = Modifier.fillMaxWidth(),
                    height = 34.dp,
                )
            }
        }
    }
}

@Composable
private fun CompactSelectedGameBar(
    game: Game,
    hasSave: Boolean,
    onPlay: () -> Unit,
    onMenu: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val context = LocalContext.current
    val systemLabel = remember(game.systemId) { shortSystemLabel(context, game.systemId) }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(palette.panelElevated)
                .border(1.dp, palette.border)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GameCoverThumb(
            game = game,
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(1.dp, palette.border, RoundedCornerShape(6.dp)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = game.displayName(),
                color = palette.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RetroDeckPlatformBadge(systemLabel)
                Text(
                    text = formatCompactPlayTime(game.playTimeMs),
                    color = palette.textMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                )
                if (hasSave) {
                    Text(
                        text = "• SALVATO",
                        color = palette.success,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        RetroDeckBevelButton(label = "Menu", onClick = onMenu, height = 34.dp)
        RetroDeckBevelButton(
            label = "Avvia",
            icon = Icons.Filled.PlayArrow,
            primary = true,
            onClick = onPlay,
            height = 34.dp,
        )
    }
}

@Composable
private fun InfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    valueColor: Color? = null,
) {
    val palette = RetroDeckTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(13.dp))
            Text(text = label, color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            text = value,
            color = valueColor ?: palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyLibraryCard(onOpenImport: () -> Unit) {
    val palette = RetroDeckTheme.palette
    RetroDeckBevelPanel(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        elevated = true,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.SportsEsports,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(42.dp),
            )
            Text(
                text = "Nessun gioco nella libreria",
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = "Importa le tue ROM o seleziona una cartella su memoria interna o microSD. RetroDeck riconoscerà automaticamente piattaforma e core.",
                color = palette.textSecondary,
                fontSize = 12.5.sp,
                textAlign = TextAlign.Center,
            )
            RetroDeckBevelButton(
                label = "Vai a Importa",
                icon = Icons.Filled.Download,
                primary = true,
                onClick = onOpenImport,
            )
        }
    }
}

@Composable
private fun GameCoverThumb(
    game: Game,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val context = LocalContext.current
    val coverUrl = game.displayCoverUrl()
    val request =
        remember(context, coverUrl) {
            ImageRequest.Builder(context)
                .data(coverUrl)
                .size(320, 320)
                .crossfade(120)
                .build()
        }
    Box(
        modifier = modifier.background(palette.shellSurface),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.SportsEsports,
            contentDescription = null,
            tint = palette.textMuted.copy(alpha = 0.38f),
            modifier = Modifier.size(28.dp),
        )
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = request,
                contentDescription = game.displayName(),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun shortSystemLabel(
    context: android.content.Context,
    systemId: String,
): String =
    runCatching { context.getString(GameSystem.findById(systemId).shortTitleResId) }
        .getOrDefault(systemId.uppercase())

private fun formatCompactPlayTime(playTimeMs: Long): String {
    if (playTimeMs <= 0L) return "0m"
    val totalMinutes = playTimeMs / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes.coerceAtLeast(1L)}m"
}

private fun formatLastPlayed(timestamp: Long?): String {
    if (timestamp == null || timestamp <= 0L) return "Mai giocato"
    return runCatching {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(timestamp))
    }.getOrDefault("Recente")
}

private fun sortLabel(order: GameSortOrder): String =
    when (order) {
        GameSortOrder.RECENTLY_PLAYED -> "Ultima partita"
        GameSortOrder.NAME -> "Nome"
        GameSortOrder.IMPORT_DATE -> "Importazione"
        GameSortOrder.MOST_PLAYED -> "Più giocati"
        GameSortOrder.FAVORITES_FIRST -> "Preferiti"
    }
