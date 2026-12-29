/*
 * RetroDeckHomeScreen.kt
 *
 * KAIRO OS Home screen:
 * - Default horizontal LazyRow carousel ("Giochi Recenti") using real recent sessions
 *   (seamlessly falling back to the universal library when no session exists yet)
 * - Full library Grid/List views with platform, sort, favorites filters and live search
 * - Animated 37% right-side frosted details panel (landscape) or modal sheet (portrait)
 * - Shell owns the atmosphere background, insets/top+bottom chrome padding, and B/Back handling
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckMotion
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPreferences
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects.Sfx
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.kairoGlass
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.dao.GameSortOrder
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.flow.first

private enum class HomeViewMode { GRID, LIST }

@Composable
fun RetroDeckHomeScreen(
    viewModel: RetroDeckHomeViewModel,
    onGamePlay: (Game) -> Unit,
    onGameContextMenu: (Game) -> Unit,
    onOpenImport: () -> Unit,
    onOpenTrophies: () -> Unit,
    notices: @Composable () -> Unit,
    onFavoriteToggle: (Game, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val accent = LocalKairoAccent.current
    val total by viewModel.totalGamesCount.collectAsState()
    val previous by viewModel.selectedGame.collectAsState()
    val details by viewModel.detailsGame.collectAsState()
    val launchMode by viewModel.launchMode.collectAsState()
    val saves by viewModel.saveAvailability.collectAsState()
    val recents by viewModel.recentGames.collectAsState()
    val favorites by viewModel.favoritesOnly.collectAsState()
    val platform by viewModel.platform.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val searching by viewModel.searchOpen.collectAsState()
    val paging = viewModel.games.collectAsLazyPagingItems()
    val loaded = paging.itemSnapshotList.items
    val loadedIds = remember(paging.itemSnapshotList) { loaded.map { it.id } }
    val recentIds = remember(recents) { recents.map { it.id } }
    val filtered = favorites || platform != null || query.isNotBlank()

    var viewModeName by rememberSaveable { mutableStateOf(HomeViewMode.GRID.name) }
    val viewMode = if (viewModeName == HomeViewMode.LIST.name) HomeViewMode.LIST else HomeViewMode.GRID
    var showAllLibrary by rememberSaveable { mutableStateOf(false) }

    val useRecentsCarousel =
        viewMode == HomeViewMode.GRID && !showAllLibrary && !filtered && !searching && recents.isNotEmpty()
    val usePagingCarousel =
        viewMode == HomeViewMode.GRID && !showAllLibrary && !filtered && !searching && recents.isEmpty()
    val inCarouselMode = useRecentsCarousel || usePagingCarousel
    val showLibraryTools = showAllLibrary || viewMode == HomeViewMode.LIST || filtered || searching

    val activeIds = if (useRecentsCarousel) recentIds else loadedIds
    val activeAnchorId = previous?.id ?: viewModel.preferredId
    val activeIndex =
        remember(activeIds, activeAnchorId) {
            indexSelection(activeIds, activeAnchorId)?.let { activeIds.indexOf(it) } ?: -1
        }
    val activeGame =
        if (useRecentsCarousel) recents.getOrNull(activeIndex) else loaded.getOrNull(activeIndex)

    val carouselState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val libraryGridState = rememberLazyGridState()
    val entryRequester = remember { FocusRequester() }
    val inputMode = LocalInputModeManager.current.inputMode
    val orientation = LocalConfiguration.current.orientation
    val haptic = LocalHapticFeedback.current
    val panelOpen = details != null

    // Keep the last open game around for exit animation without flashing empty content
    var renderedPanelGame by remember { mutableStateOf<Game?>(details) }
    LaunchedEffect(details) {
        if (details != null) renderedPanelGame = details
    }

    // Track focus restoration across entry, search close, and panel close (including externally opened details)
    var wasPanelOpen by remember { mutableStateOf(false) }
    var lastOpenedGameId by remember { mutableStateOf<Int?>(null) }
    var restoreFocus by remember(inputMode, orientation) {
        mutableStateOf(inputMode == InputMode.Keyboard && details == null)
    }

    LaunchedEffect(details?.id) {
        val current = details
        if (current != null) {
            wasPanelOpen = true
            lastOpenedGameId = current.id
            viewModel.selectGame(current)
        } else if (wasPanelOpen) {
            wasPanelOpen = false
            restoreFocus = true
        }
    }

    fun selectOnly(item: Game) {
        if (previous?.id != item.id) RetroDeckSoundEffects.play(Sfx.TICK)
        viewModel.selectGame(item)
    }

    fun openDetailsFor(item: Game) {
        viewModel.selectGame(item)
        RetroDeckSoundEffects.play(Sfx.CONFIRM)
        viewModel.openDetails(item)
    }

    fun optionsFor(item: Game) {
        viewModel.selectGame(item)
        RetroDeckSoundEffects.play(Sfx.TICK)
        onGameContextMenu(item)
    }

    fun closeSearch() {
        viewModel.searchOpen.value = false
        viewModel.updateSearchQuery("")
        restoreFocus = inputMode == InputMode.Keyboard
    }

    fun resetFilters() {
        viewModel.platform.value = null
        viewModel.setFavoritesOnly(false)
        closeSearch()
    }

    // B/Back when details != null is strictly handled by the shell
    BackHandler(enabled = !panelOpen && (searching || filtered)) {
        if (searching) closeSearch() else resetFilters()
    }

    // Keep cross-tab selection anchor synced without overwriting preferredId on empty snapshots
    LaunchedEffect(activeGame?.id) {
        if (activeGame != null && activeGame != previous && !panelOpen) {
            viewModel.selectGame(activeGame)
        }
    }

    // Ensure the selected card is scrolled into view when returning or changing selection externally
    LaunchedEffect(activeIndex, useRecentsCarousel, viewMode) {
        if (activeIndex < 0 || restoreFocus) return@LaunchedEffect
        val key = activeGame?.id ?: return@LaunchedEffect
        when {
            inCarouselMode -> {
                if (carouselState.layoutInfo.visibleItemsInfo.none { it.key == key }) {
                    carouselState.scrollToItem(activeIndex)
                }
            }
            viewMode == HomeViewMode.LIST -> {
                if (libraryListState.layoutInfo.visibleItemsInfo.none { it.key == key }) {
                    libraryListState.scrollToItem(activeIndex)
                }
            }
            else -> {
                if (libraryGridState.layoutInfo.visibleItemsInfo.none { it.key == key }) {
                    libraryGridState.scrollToItem(activeIndex)
                }
            }
        }
    }

    // Restore focus cleanly after entry, search close, or panel close (including from Trophies)
    LaunchedEffect(restoreFocus, panelOpen, searching, activeIds, viewMode, showAllLibrary) {
        if (!restoreFocus || panelOpen || searching) return@LaunchedEffect
        if (activeIds.isEmpty()) return@LaunchedEffect
        val targetId = lastOpenedGameId?.takeIf { it in activeIds } ?: activeGame?.id ?: return@LaunchedEffect
        val targetIndex = activeIds.indexOf(targetId)
        if (targetIndex < 0) return@LaunchedEffect
        if (targetId != previous?.id) {
            val targetGame =
                if (useRecentsCarousel) recents.getOrNull(targetIndex) else loaded.getOrNull(targetIndex)
            if (targetGame != null) viewModel.selectGame(targetGame)
        }
        when {
            inCarouselMode -> {
                carouselState.scrollToItem(targetIndex)
                snapshotFlow { carouselState.layoutInfo.visibleItemsInfo.any { it.key == targetId } }
                    .first { it }
            }
            viewMode == HomeViewMode.LIST -> {
                libraryListState.scrollToItem(targetIndex)
                snapshotFlow { libraryListState.layoutInfo.visibleItemsInfo.any { it.key == targetId } }
                    .first { it }
            }
            else -> {
                libraryGridState.scrollToItem(targetIndex)
                snapshotFlow { libraryGridState.layoutInfo.visibleItemsInfo.any { it.key == targetId } }
                    .first { it }
            }
        }
        withFrameNanos { }
        runCatching { entryRequester.requestFocus() }
        restoreFocus = false
        lastOpenedGameId = null
    }

    // Shell owns background, insets, top bar padding, and bottom hint padding
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wide = splitIndex(maxWidth.value.toInt(), maxHeight.value.toInt())
        val short = maxHeight < 250.dp
        val portraitPanelHeight = maxHeight * 0.86f
        val panelWidth = (maxWidth * 0.37f).coerceIn(260.dp, 420.dp)
        // Only lock background focus when a portrait modal sheet is covering the screen.
        val modalLock = panelOpen && !wide

        fun handleCoverClick(item: Game) {
            // KAIRO contract: A / tap always opens the game sheet; only the Play button launches.
            openDetailsFor(item)
        }

        val headingTitle =
            when {
                searching -> "Ricerca"
                filtered -> "Libreria filtrata"
                useRecentsCarousel -> "Giochi Recenti"
                showAllLibrary || viewMode == HomeViewMode.LIST -> "Libreria"
                else -> "Tutti i Giochi"
            }

        val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Column(modifier = contentModifier) {
                if (total == 0 && !filtered) {
                    notices()
                }

                KairoHomeHeader(
                    title = headingTitle,
                    totalCount = total,
                    hasRecents = recents.isNotEmpty(),
                    showAllLibrary = showAllLibrary,
                    showFilters = showLibraryTools,
                    filtered = filtered,
                    searching = searching,
                    viewMode = viewMode,
                    focusable = !modalLock,
                    lightMode = lightMode,
                    accent = accent,
                    onToggleScope = {
                        RetroDeckSoundEffects.play(Sfx.TAB)
                        showAllLibrary = !showAllLibrary
                        if (!showAllLibrary && viewMode == HomeViewMode.LIST) {
                            viewModeName = HomeViewMode.GRID.name
                        }
                    },
                    onSelectViewMode = { next ->
                        RetroDeckSoundEffects.play(Sfx.TICK)
                        viewModeName = next.name
                        if (next == HomeViewMode.LIST) showAllLibrary = true
                    },
                )

                if (searching) {
                    KairoSearchBar(
                        query = query,
                        focusable = !modalLock,
                        accent = accent,
                        onQueryChange = viewModel::updateSearchQuery,
                        onClose = ::closeSearch,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                } else if (showLibraryTools) {
                    KairoFilterStrip(
                        viewModel = viewModel,
                        focusable = !modalLock,
                        lightMode = lightMode,
                        accent = accent,
                        onOpenSearch = { viewModel.searchOpen.value = true },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }

                val hasItems = if (useRecentsCarousel) recents.isNotEmpty() else paging.itemCount > 0
                if (hasItems) {
                    when {
                        inCarouselMode -> {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                val cardHeight = (maxHeight - 54.dp).coerceIn(136.dp, 250.dp)
                                KairoCarousel(
                                    listState = carouselState,
                                    entryRequester = entryRequester,
                                    selectedGameId = activeGame?.id,
                                    selectedIndex = activeIndex,
                                    saves = saves,
                                    cardHeight = cardHeight,
                                    focusable = !modalLock,
                                    recents = if (useRecentsCarousel) recents else null,
                                    paging = if (usePagingCarousel) paging else null,
                                    onFocus = ::selectOnly,
                                    onOpenDetails = ::handleCoverClick,
                                    onOptions = { item ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        optionsFor(item)
                                    },
                                )
                            }
                        }
                        viewMode == HomeViewMode.LIST -> {
                            KairoLibraryList(
                                listState = libraryListState,
                                paging = paging,
                                entryRequester = entryRequester,
                                selectedGameId = activeGame?.id,
                                saves = saves,
                                focusable = !modalLock,
                                onFocus = ::selectOnly,
                                onOpenDetails = ::handleCoverClick,
                                onOptions = { item ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    optionsFor(item)
                                },
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                        }
                        else -> {
                            KairoLibraryGrid(
                                gridState = libraryGridState,
                                paging = paging,
                                entryRequester = entryRequester,
                                selectedGameId = activeGame?.id,
                                saves = saves,
                                focusable = !modalLock,
                                compactColumns = wide && (panelOpen || activeGame != null),
                                onFocus = ::selectOnly,
                                onOpenDetails = ::handleCoverClick,
                                onOptions = { item ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    optionsFor(item)
                                },
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                        }
                    }
                } else {
                    KairoEmptyState(
                        refresh = paging.loadState.refresh,
                        filtered = filtered,
                        focusable = !modalLock,
                        accent = accent,
                        lightMode = lightMode,
                        onRetry = paging::retry,
                        onResetFilters = ::resetFilters,
                        onOpenImport = onOpenImport,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
            }
        }

        if (wide) {
            val sidePanelGame = details ?: activeGame
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                mainContent(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                AnimatedVisibility(
                    visible = sidePanelGame != null,
                    enter =
                        if (lightMode) {
                            EnterTransition.None
                        } else {
                            expandHorizontally(
                                animationSpec = tween(RetroDeckMotion.PanelMs),
                                expandFrom = Alignment.Start,
                            ) + fadeIn(tween(RetroDeckMotion.PanelMs))
                        },
                    exit =
                        if (lightMode) {
                            ExitTransition.None
                        } else {
                            shrinkHorizontally(
                                animationSpec = tween(RetroDeckMotion.FocusMs),
                                shrinkTowards = Alignment.Start,
                            ) + fadeOut(tween(RetroDeckMotion.FocusMs))
                        },
                ) {
                    val panelGame = sidePanelGame ?: renderedPanelGame
                    if (panelGame != null) {
                        KairoGamePanel(
                            game = panelGame,
                            launchMode = if (panelOpen) launchMode else KairoLaunch.NORMAL,
                            hasSave = saves[panelGame.id] == true,
                            supportsAchievements = viewModel.supportsAchievements(panelGame),
                            isPortraitModal = false,
                            panelActive = panelOpen,
                            onClose = {
                                RetroDeckSoundEffects.play(Sfx.BACK)
                                viewModel.closeDetails()
                            },
                            onPlay = { game ->
                                if (viewModel.detailsGame.value?.id != game.id) {
                                    openDetailsFor(game)
                                } else {
                                    RetroDeckSoundEffects.play(Sfx.CONFIRM)
                                    onGamePlay(game)
                                }
                            },
                            onDetails = { game ->
                                RetroDeckSoundEffects.play(Sfx.TICK)
                                onGameContextMenu(game)
                            },
                            onFavoriteToggle = { game, favorite ->
                                RetroDeckSoundEffects.play(Sfx.TICK)
                                onFavoriteToggle(game, favorite)
                            },
                            modifier =
                                Modifier
                                    .fillMaxHeight()
                                    .width(panelWidth)
                                    .padding(
                                        top = if (short) 4.dp else 10.dp,
                                        bottom = if (short) 4.dp else 10.dp,
                                        end = 14.dp,
                                    ),
                        )
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                mainContent(Modifier.fillMaxSize())

                AnimatedVisibility(
                    visible = panelOpen && renderedPanelGame != null,
                    enter =
                        if (lightMode) {
                            EnterTransition.None
                        } else {
                            fadeIn(tween(RetroDeckMotion.PanelMs))
                        },
                    exit =
                        if (lightMode) {
                            ExitTransition.None
                        } else {
                            fadeOut(tween(RetroDeckMotion.FocusMs))
                        },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.56f))
                                .focusProperties { canFocus = false }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        RetroDeckSoundEffects.play(Sfx.BACK)
                                        viewModel.closeDetails()
                                    },
                                ),
                    )
                }

                AnimatedVisibility(
                    visible = panelOpen && renderedPanelGame != null,
                    enter =
                        if (lightMode) {
                            EnterTransition.None
                        } else {
                            slideInVertically(tween(RetroDeckMotion.PanelMs)) { it / 2 } +
                                fadeIn(tween(RetroDeckMotion.PanelMs))
                        },
                    exit =
                        if (lightMode) {
                            ExitTransition.None
                        } else {
                            slideOutVertically(tween(RetroDeckMotion.FocusMs)) { it / 2 } +
                                fadeOut(tween(RetroDeckMotion.FocusMs))
                        },
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    val panelGame = details ?: renderedPanelGame
                    if (panelGame != null) {
                        KairoGamePanel(
                            game = panelGame,
                            launchMode = launchMode,
                            hasSave = saves[panelGame.id] == true,
                            supportsAchievements = viewModel.supportsAchievements(panelGame),
                            isPortraitModal = true,
                            onClose = {
                                RetroDeckSoundEffects.play(Sfx.BACK)
                                viewModel.closeDetails()
                            },
                            onPlay = { game ->
                                if (viewModel.detailsGame.value?.id == game.id) {
                                    RetroDeckSoundEffects.play(Sfx.CONFIRM)
                                    onGamePlay(game)
                                }
                            },
                            onDetails = { game ->
                                RetroDeckSoundEffects.play(Sfx.TICK)
                                onGameContextMenu(game)
                            },
                            onFavoriteToggle = { game, favorite ->
                                RetroDeckSoundEffects.play(Sfx.TICK)
                                onFavoriteToggle(game, favorite)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(max = portraitPanelHeight),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun systemName(id: String, short: Boolean = false): String {
    val context = LocalContext.current
    val system = remember(id) { runCatching { GameSystem.findById(id) }.getOrNull() }
    return system?.let { context.getString(if (short) it.shortTitleResId else it.titleResId) } ?: id.uppercase()
}

@Composable
private fun KairoHomeHeader(
    title: String,
    totalCount: Int,
    hasRecents: Boolean,
    showAllLibrary: Boolean,
    showFilters: Boolean,
    filtered: Boolean,
    searching: Boolean,
    viewMode: HomeViewMode,
    focusable: Boolean,
    lightMode: Boolean,
    accent: Color,
    onToggleScope: () -> Unit,
    onSelectViewMode: (HomeViewMode) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            Box(
                modifier =
                    Modifier
                        .width(3.dp)
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(accent),
            )
            Icon(
                imageVector = Icons.Filled.SportsEsports,
                contentDescription = null,
                tint = KairoGlass.Ink,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = title,
                color = KairoGlass.Ink,
                fontSize = KairoGlass.Heading,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (hasRecents && !filtered && !searching) {
                KairoGlassPillButton(
                    label = if (showAllLibrary) "Recenti" else "Libreria ($totalCount)",
                    icon = null,
                    active = showAllLibrary || showFilters,
                    focusable = focusable,
                    lightMode = lightMode,
                    accent = accent,
                    onClick = onToggleScope,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Right-aligned frosted Grid / List segmented pill matching reference
        Row(
            modifier =
                Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .kairoGlass(active = false, radius = 999.dp)
                    .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            KairoViewToggleSegment(
                icon = Icons.Filled.GridView,
                contentDescription = "Vista griglia o carosello",
                selected = viewMode == HomeViewMode.GRID,
                focusable = focusable,
                lightMode = lightMode,
                accent = accent,
                onClick = { onSelectViewMode(HomeViewMode.GRID) },
            )
            KairoViewToggleSegment(
                icon = Icons.AutoMirrored.Filled.ViewList,
                contentDescription = "Vista lista",
                selected = viewMode == HomeViewMode.LIST,
                focusable = focusable,
                lightMode = lightMode,
                accent = accent,
                onClick = { onSelectViewMode(HomeViewMode.LIST) },
            )
        }
    }
}

@Composable
private fun KairoViewToggleSegment(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    focusable: Boolean,
    lightMode: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier =
            Modifier
                .size(width = 36.dp, height = 28.dp)
                .focusProperties { canFocus = focusable }
                .onFocusChanged { focused = it.isFocused }
                .kairoLuminousRim(
                    highlighted = focused,
                    softSelected = false,
                    accent = accent,
                    radius = 999.dp,
                    lightMode = lightMode,
                )
                .clip(shape)
                .background(
                    when {
                        selected -> Color.White.copy(alpha = 0.22f)
                        focused -> Color.White.copy(alpha = 0.14f)
                        else -> Color.Transparent
                    },
                )
                .clickable(onClick = onClick)
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) KairoGlass.Ink else KairoGlass.Secondary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun KairoSearchBar(
    query: String,
    focusable: Boolean,
    accent: Color,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val fieldRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (focusable) {
            withFrameNanos { }
            runCatching { fieldRequester.requestFocus() }
        }
    }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(999.dp))
                .kairoGlass(active = true, radius = 999.dp)
                .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier =
                Modifier
                    .weight(1f)
                    .focusRequester(fieldRequester)
                    .focusProperties { canFocus = focusable },
            textStyle = TextStyle(color = KairoGlass.Ink, fontSize = KairoGlass.Body),
            singleLine = true,
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            decorationBox = { input ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            text = "Cerca nella libreria...",
                            color = KairoGlass.Secondary,
                            fontSize = 14.sp,
                        )
                    }
                    input()
                }
            },
        )
        Box(
            modifier =
                Modifier
                    .size(28.dp)
                    .focusProperties { canFocus = focusable }
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable(onClick = onClose)
                    .semantics { contentDescription = "Chiudi ricerca" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = null,
                tint = KairoGlass.Ink,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun KairoFilterStrip(
    viewModel: RetroDeckHomeViewModel,
    focusable: Boolean,
    lightMode: Boolean,
    accent: Color,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val systems by viewModel.systems.collectAsState()
    val platform by viewModel.platform.collectAsState()
    val favorites by viewModel.favoritesOnly.collectAsState()
    val order by viewModel.sortOrder.collectAsState()

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KairoGlassPillButton(
            label = platform?.let { systemName(it, short = true) } ?: "Tutte",
            icon = Icons.Filled.SportsEsports,
            active = platform != null,
            focusable = focusable,
            lightMode = lightMode,
            accent = accent,
            onClick = {
                val next =
                    if (platform == null) {
                        0
                    } else {
                        systems.indexOfFirst { it.systemId == platform }.let { if (it < 0) -1 else it + 1 }
                    }
                viewModel.platform.value = systems.getOrNull(next)?.systemId
            },
        )
        KairoGlassPillButton(
            label = sortOrderLabel(order),
            icon = Icons.AutoMirrored.Filled.Sort,
            active = false,
            focusable = focusable,
            lightMode = lightMode,
            accent = accent,
            onClick = viewModel::cycleSortOrder,
        )
        KairoGlassPillButton(
            label = "Preferiti",
            icon = Icons.Filled.Favorite,
            active = favorites,
            focusable = focusable,
            lightMode = lightMode,
            accent = accent,
            onClick = { viewModel.setFavoritesOnly(!favorites) },
        )
        Spacer(modifier = Modifier.weight(1f))
        KairoGlassPillButton(
            label = "Cerca",
            icon = Icons.Filled.Search,
            active = false,
            iconOnly = true,
            focusable = focusable,
            lightMode = lightMode,
            accent = accent,
            onClick = onOpenSearch,
        )
    }
}

@Composable
private fun KairoGlassPillButton(
    label: String,
    icon: ImageVector?,
    active: Boolean,
    focusable: Boolean,
    lightMode: Boolean,
    accent: Color,
    onClick: () -> Unit,
    iconOnly: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier =
            Modifier
                .height(32.dp)
                .widthIn(min = 32.dp)
                .focusProperties { canFocus = focusable }
                .onFocusChanged { focused = it.isFocused }
                .kairoLuminousRim(
                    highlighted = focused,
                    softSelected = false,
                    accent = accent,
                    radius = 999.dp,
                    lightMode = lightMode,
                )
                .clip(shape)
                .kairoGlass(active = active || focused, radius = 999.dp)
                .then(
                    if (active) {
                        Modifier.background(accent.copy(alpha = 0.24f), shape)
                    } else {
                        Modifier
                    },
                )
                .clickable(onClick = onClick)
                .semantics { if (iconOnly) contentDescription = label }
                .padding(horizontal = if (iconOnly) 8.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) accent else KairoGlass.Ink,
                modifier = Modifier.size(14.dp),
            )
            if (!iconOnly) Spacer(modifier = Modifier.width(5.dp))
        }
        if (!iconOnly) {
            Text(
                text = label,
                color = if (active) KairoGlass.Ink else KairoGlass.Ink.copy(alpha = 0.9f),
                fontSize = 11.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun KairoEmptyState(
    refresh: LoadState,
    filtered: Boolean,
    focusable: Boolean,
    accent: Color,
    lightMode: Boolean,
    onRetry: () -> Unit,
    onResetFilters: () -> Unit,
    onOpenImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            refresh is LoadState.Error -> {
                Text(
                    text = "Errore nel caricamento della libreria",
                    color = KairoGlass.Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(12.dp))
                KairoGlassPillButton(
                    label = "Riprova",
                    icon = Icons.Filled.Refresh,
                    active = true,
                    focusable = focusable,
                    lightMode = lightMode,
                    accent = accent,
                    onClick = onRetry,
                )
            }
            refresh is LoadState.Loading -> {
                Text(
                    text = "Caricamento…",
                    color = KairoGlass.Secondary,
                    fontSize = 15.sp,
                )
            }
            filtered -> {
                Text(
                    text = "Nessun gioco trovato",
                    color = KairoGlass.Ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(12.dp))
                KairoGlassPillButton(
                    label = "Azzera filtri",
                    icon = Icons.Filled.Close,
                    active = true,
                    focusable = focusable,
                    lightMode = lightMode,
                    accent = accent,
                    onClick = onResetFilters,
                )
            }
            else -> {
                Text(
                    text = "Libreria vuota",
                    color = KairoGlass.Ink,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Importa le tue ROM per iniziare",
                    color = KairoGlass.Secondary,
                    fontSize = 13.sp,
                )
                Spacer(modifier = Modifier.height(14.dp))
                KairoGlassPillButton(
                    label = "Importa giochi",
                    icon = Icons.Filled.CreateNewFolder,
                    active = true,
                    focusable = focusable,
                    lightMode = lightMode,
                    accent = accent,
                    onClick = onOpenImport,
                )
            }
        }
    }
}

private fun sortOrderLabel(order: GameSortOrder): String = when (order) {
    GameSortOrder.RECENTLY_PLAYED -> "Recenti"
    GameSortOrder.NAME -> "A–Z"
    GameSortOrder.IMPORT_DATE -> "Nuovi"
    GameSortOrder.MOST_PLAYED -> "Più giocati"
    GameSortOrder.FAVORITES_FIRST -> "Preferiti"
}
