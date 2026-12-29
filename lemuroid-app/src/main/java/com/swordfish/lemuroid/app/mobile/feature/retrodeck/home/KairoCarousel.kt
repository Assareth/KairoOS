/*
 * KairoCarousel.kt
 *
 * KAIRO OS horizontal cover carousel, library grid, library list, and shared
 * proportional cover renderer with luminous ice-white focus rim.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.paging.compose.LazyPagingItems
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckMotion
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPreferences
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.kairoGlass
import com.swordfish.lemuroid.app.shared.game.PlayTimeTracker
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.text.DateFormat
import java.util.Date

private const val MAX_PAGE_DOTS = 7
private val CarouselCardRadiusFocused = 20.dp
private val CarouselCardRadiusIdle = 16.dp
private val GridCardRadius = 16.dp
private val IceWhiteRim = Color(0xFFF2FAFF)

/**
 * Horizontal cover carousel matching the KAIRO OS reference:
 * - Focused/selected card is visibly wider with rounded proportional artwork and luminous rim.
 * - Unfocused cards stay sleek portrait covers beside it.
 * - Subtle page dots sit beneath the row.
 */
@Composable
internal fun KairoCarousel(
    listState: LazyListState,
    entryRequester: FocusRequester,
    selectedGameId: Int?,
    selectedIndex: Int,
    saves: Map<Int, Boolean>,
    cardHeight: Dp,
    focusable: Boolean,
    recents: List<Game>? = null,
    paging: LazyPagingItems<Game>? = null,
    onFocus: (Game) -> Unit,
    onOpenDetails: (Game) -> Unit,
    onOptions: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val itemCount = recents?.size ?: paging?.itemCount ?: 0
    val safeHeight = cardHeight.coerceIn(132.dp, 260.dp)
    val idleHeight = (safeHeight * 0.86f).coerceIn(112.dp, 224.dp)
    val focusedWidth = (safeHeight * 1.02f).coerceIn(140.dp, 268.dp)
    val idleWidth = (idleHeight * 0.62f).coerceIn(74.dp, 138.dp)

    val activeDotIndex by remember(itemCount, selectedIndex, listState) {
        derivedStateOf {
            if (itemCount <= 1) {
                0
            } else {
                val anchor =
                    if (selectedIndex in 0 until itemCount) {
                        selectedIndex
                    } else {
                        listState.firstVisibleItemIndex.coerceIn(0, itemCount - 1)
                    }
                val dots = itemCount.coerceAtMost(MAX_PAGE_DOTS)
                ((anchor.toFloat() / (itemCount - 1).coerceAtLeast(1)) * (dots - 1)).toInt()
                    .coerceIn(0, dots - 1)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (recents != null) {
                itemsIndexed(
                    items = recents,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> "kairo_carousel_card" },
                ) { _, item ->
                    val isSelected = item.id == selectedGameId
                    KairoCarouselCard(
                        game = item,
                        selected = isSelected,
                        hasSave = saves[item.id] == true,
                        focusedHeight = safeHeight,
                        idleHeight = idleHeight,
                        focusedWidth = focusedWidth,
                        idleWidth = idleWidth,
                        focusable = focusable,
                        lightMode = lightMode,
                        modifier = if (isSelected) Modifier.focusRequester(entryRequester) else Modifier,
                        onFocus = { onFocus(item) },
                        onClick = { onOpenDetails(item) },
                        onLongClick = { onOptions(item) },
                    )
                }
            } else if (paging != null) {
                items(
                    count = paging.itemCount,
                    key = { paging.peek(it)?.id ?: "pending:$it" },
                    contentType = { "kairo_carousel_card" },
                ) { position ->
                    val item = paging[position] ?: return@items
                    val isSelected = item.id == selectedGameId
                    KairoCarouselCard(
                        game = item,
                        selected = isSelected,
                        hasSave = saves[item.id] == true,
                        focusedHeight = safeHeight,
                        idleHeight = idleHeight,
                        focusedWidth = focusedWidth,
                        idleWidth = idleWidth,
                        focusable = focusable,
                        lightMode = lightMode,
                        modifier = if (isSelected) Modifier.focusRequester(entryRequester) else Modifier,
                        onFocus = { onFocus(item) },
                        onClick = { onOpenDetails(item) },
                        onLongClick = { onOptions(item) },
                    )
                }
            }
        }

        if (itemCount > 1) {
            Spacer(modifier = Modifier.height(6.dp))
            KairoPageDots(
                dotCount = itemCount.coerceAtMost(MAX_PAGE_DOTS),
                activeDot = activeDotIndex,
                lightMode = lightMode,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KairoCarouselCard(
    game: Game,
    selected: Boolean,
    hasSave: Boolean,
    focusedHeight: Dp,
    idleHeight: Dp,
    focusedWidth: Dp,
    idleWidth: Dp,
    focusable: Boolean,
    lightMode: Boolean,
    modifier: Modifier = Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val accent = LocalKairoAccent.current
    var hasFocus by remember { mutableStateOf(false) }
    val highlighted = selected || hasFocus
    val animDuration = if (lightMode) 0 else RetroDeckMotion.FocusMs

    val width by animateDpAsState(
        targetValue = if (selected) focusedWidth else idleWidth,
        animationSpec = tween(animDuration),
        label = "kairoCardWidth",
    )
    val height by animateDpAsState(
        targetValue = if (selected) focusedHeight else idleHeight,
        animationSpec = tween(animDuration),
        label = "kairoCardHeight",
    )
    val scaleState =
        animateFloatAsState(
            targetValue = if (hasFocus && !lightMode) RetroDeckMotion.FocusScale else if (hasFocus) 1.02f else 1f,
            animationSpec = tween(animDuration),
            label = "kairoCardScale",
        )
    val radius = if (selected) CarouselCardRadiusFocused else CarouselCardRadiusIdle
    val shape = RoundedCornerShape(radius)
    val coverUrl = remember(game.customCoverUri, game.customName, game.coverFrontUrl, game.systemId) {
        game.displayCoverUrl()
    }
    val title = remember(game.customName, game.title) { game.displayName() }
    val systemShort = systemName(game.systemId, short = true)

    Box(
        modifier =
            modifier
                .zIndex(if (hasFocus) 2f else if (selected) 1f else 0f)
                .width(width)
                .height(height)
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }
                .focusProperties { canFocus = focusable }
                .onFocusChanged { state ->
                    val gained = state.isFocused && !hasFocus
                    hasFocus = state.isFocused
                    if (gained) onFocus()
                }
                .semantics { this.selected = selected }
                .kairoLuminousRim(
                    highlighted = hasFocus,
                    softSelected = selected && !hasFocus,
                    accent = accent,
                    radius = radius,
                    lightMode = lightMode,
                )
                .clip(shape)
                .background(KairoGlass.Surface.copy(alpha = 0.72f))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
    ) {
        KairoCoverArtwork(
            url = coverUrl,
            title = title,
            systemLabel = systemShort,
            fitWithAmbient = selected,
            lightMode = lightMode,
            decodeSizePx = if (selected) 640 else 380,
        )

        // Subtle dark legibility gradient at bottom for badges on the active card
        if (selected) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f)),
                            ),
                        ),
            )
            // Compact real platform badge (bottom-left)
            Row(
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 10.dp, end = 48.dp)
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SportsEsports,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    text = systemShort.uppercase(),
                    color = Color.White.copy(alpha = 0.95f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Decorative translucent play cue matching the reference (card click always opens details)
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 10.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.42f))
                        .border(1.dp, Color.White.copy(alpha = 0.68f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Real save/favorite micro-indicators (top corners)
        if (hasSave) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(RetroDeckTheme.palette.success)
                        .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape),
            )
        }
        if (game.isFavorite) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.42f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = "Preferito",
                    tint = if (highlighted) accent else Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

/** Full library virtualized grid view with proportional covers and luminous focus rim. */
@Composable
internal fun KairoLibraryGrid(
    gridState: LazyGridState,
    paging: LazyPagingItems<Game>,
    entryRequester: FocusRequester,
    selectedGameId: Int?,
    saves: Map<Int, Boolean>,
    focusable: Boolean,
    compactColumns: Boolean,
    onFocus: (Game) -> Unit,
    onOpenDetails: (Game) -> Unit,
    onOptions: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val minCellSize = if (compactColumns) 118.dp else 136.dp

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = minCellSize),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(
            count = paging.itemCount,
            key = { paging.peek(it)?.id ?: "pending:$it" },
            contentType = { "kairo_grid_card" },
        ) { position ->
            val item = paging[position] ?: return@items
            val isSelected = item.id == selectedGameId
            KairoGridCard(
                game = item,
                selected = isSelected,
                hasSave = saves[item.id] == true,
                focusable = focusable,
                lightMode = lightMode,
                modifier = if (isSelected) Modifier.focusRequester(entryRequester) else Modifier,
                onFocus = { onFocus(item) },
                onClick = { onOpenDetails(item) },
                onLongClick = { onOptions(item) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KairoGridCard(
    game: Game,
    selected: Boolean,
    hasSave: Boolean,
    focusable: Boolean,
    lightMode: Boolean,
    modifier: Modifier = Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val accent = LocalKairoAccent.current
    var hasFocus by remember { mutableStateOf(false) }
    val scaleState =
        animateFloatAsState(
            targetValue = if (hasFocus && !lightMode) RetroDeckMotion.FocusScale else if (hasFocus) 1.02f else 1f,
            animationSpec = tween(if (lightMode) 0 else RetroDeckMotion.FocusMs),
            label = "kairoGridScale",
        )
    val shape = RoundedCornerShape(GridCardRadius)
    val coverUrl = remember(game.customCoverUri, game.customName, game.coverFrontUrl, game.systemId) {
        game.displayCoverUrl()
    }
    val title = remember(game.customName, game.title) { game.displayName() }
    val systemShort = systemName(game.systemId, short = true)

    Column(
        modifier =
            modifier
                .zIndex(if (hasFocus) 2f else if (selected) 1f else 0f)
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }
                .focusProperties { canFocus = focusable }
                .onFocusChanged { state ->
                    val gained = state.isFocused && !hasFocus
                    hasFocus = state.isFocused
                    if (gained) onFocus()
                }
                .semantics { this.selected = selected }
                .kairoLuminousRim(
                    highlighted = hasFocus,
                    softSelected = selected && !hasFocus,
                    accent = accent,
                    radius = GridCardRadius,
                    lightMode = lightMode,
                )
                .clip(shape)
                .kairoGlass(active = selected || hasFocus, radius = GridCardRadius)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.92f)
                    .background(Color.Black.copy(alpha = 0.22f)),
        ) {
            KairoCoverArtwork(
                url = coverUrl,
                title = title,
                systemLabel = systemShort,
                fitWithAmbient = true,
                lightMode = lightMode,
                decodeSizePx = 360,
            )
            if (hasSave) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(7.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(RetroDeckTheme.palette.success)
                            .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                )
            }
            if (game.isFavorite) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "Preferito",
                        tint = accent,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp),
        ) {
            Text(
                text = title,
                color = KairoGlass.Ink,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = if (selected || hasFocus) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = systemShort.uppercase(),
                color = KairoGlass.Secondary,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Full library virtualized list view styled with frosted KAIRO glass rows. */
@Composable
internal fun KairoLibraryList(
    listState: LazyListState,
    paging: LazyPagingItems<Game>,
    entryRequester: FocusRequester,
    selectedGameId: Int?,
    saves: Map<Int, Boolean>,
    focusable: Boolean,
    onFocus: (Game) -> Unit,
    onOpenDetails: (Game) -> Unit,
    onOptions: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lightMode by RetroDeckPreferences.lightModeEnabled
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(
            count = paging.itemCount,
            key = { paging.peek(it)?.id ?: "pending:$it" },
            contentType = { "kairo_list_row" },
        ) { position ->
            val item = paging[position] ?: return@items
            val isSelected = item.id == selectedGameId
            KairoListRow(
                game = item,
                selected = isSelected,
                hasSave = saves[item.id] == true,
                focusable = focusable,
                lightMode = lightMode,
                modifier = if (isSelected) Modifier.focusRequester(entryRequester) else Modifier,
                onFocus = { onFocus(item) },
                onClick = { onOpenDetails(item) },
                onLongClick = { onOptions(item) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KairoListRow(
    game: Game,
    selected: Boolean,
    hasSave: Boolean,
    focusable: Boolean,
    lightMode: Boolean,
    modifier: Modifier = Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val accent = LocalKairoAccent.current
    var hasFocus by remember { mutableStateOf(false) }
    val rowRadius = 14.dp
    val shiftState =
        animateFloatAsState(
            targetValue = if (hasFocus && !lightMode) 4f else 0f,
            animationSpec = tween(if (lightMode) 0 else RetroDeckMotion.FocusMs),
            label = "kairoRowShift",
        )
    val coverUrl = remember(game.customCoverUri, game.customName, game.coverFrontUrl, game.systemId) {
        game.displayCoverUrl()
    }
    val title = remember(game.customName, game.title) { game.displayName() }
    val systemFull = systemName(game.systemId, short = false)
    val sessionText = remember(game.lastPlayedAt, game.playTimeMs) {
        val played = game.lastPlayedAt?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }
        when {
            played != null && game.playTimeMs > 0 ->
                "${PlayTimeTracker.formatDurationShort(game.playTimeMs)} · $played"
            played != null -> played
            else -> null
        }
    }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(68.dp)
                .graphicsLayer { translationX = shiftState.value.dp.toPx() }
                .focusProperties { canFocus = focusable }
                .onFocusChanged { state ->
                    val gained = state.isFocused && !hasFocus
                    hasFocus = state.isFocused
                    if (gained) onFocus()
                }
                .semantics { this.selected = selected }
                .kairoLuminousRim(
                    highlighted = hasFocus,
                    softSelected = selected && !hasFocus,
                    accent = accent,
                    radius = rowRadius,
                    lightMode = lightMode,
                )
                .clip(RoundedCornerShape(rowRadius))
                .kairoGlass(active = selected || hasFocus, radius = rowRadius)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(0.9f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color.Black.copy(alpha = 0.25f)),
        ) {
            KairoCoverArtwork(
                url = coverUrl,
                title = title,
                systemLabel = systemName(game.systemId, short = true),
                fitWithAmbient = false,
                lightMode = lightMode,
                decodeSizePx = 160,
                compactFallback = true,
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = KairoGlass.Ink,
                fontSize = 14.5.sp,
                fontWeight = if (selected || hasFocus) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = systemFull,
                    color = KairoGlass.Secondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (sessionText != null) {
                    Text(
                        text = "·",
                        color = KairoGlass.Secondary.copy(alpha = 0.5f),
                        fontSize = 11.sp,
                    )
                    Text(
                        text = sessionText,
                        color = KairoGlass.Secondary.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (hasSave) {
                Icon(
                    imageVector = Icons.Filled.Save,
                    contentDescription = "Salvataggio presente",
                    tint = RetroDeckTheme.palette.success,
                    modifier = Modifier.size(16.dp),
                )
            }
            if (game.isFavorite) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = "Preferito",
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** Shared proportional cover image renderer with optional ambient fill and graceful fallback. */
@Composable
internal fun BoxScope.KairoCoverArtwork(
    url: String?,
    title: String,
    systemLabel: String,
    fitWithAmbient: Boolean,
    lightMode: Boolean,
    decodeSizePx: Int,
    compactFallback: Boolean = false,
) {
    val context = LocalContext.current
    val accent = LocalKairoAccent.current
    var failed by remember(url) { mutableStateOf(url.isNullOrBlank()) }

    if (failed) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    accent.copy(alpha = 0.24f),
                                    Color.Black.copy(alpha = 0.56f),
                                ),
                        ),
                    )
                    .padding(if (compactFallback) 4.dp else 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (compactFallback) systemLabel.uppercase() else title,
                    color = KairoGlass.Ink,
                    fontSize = if (compactFallback) 9.sp else 12.sp,
                    lineHeight = if (compactFallback) 11.sp else 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = if (compactFallback) 1 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!compactFallback) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = systemLabel.uppercase(),
                        color = KairoGlass.Secondary,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                    )
                }
            }
        }
        return
    }

    val request =
        remember(context, url, decodeSizePx) {
            ImageRequest.Builder(context)
                .data(url)
                .size(decodeSizePx, decodeSizePx)
                .crossfade(false)
                .build()
        }

    if (fitWithAmbient) {
        if (!lightMode) {
            val ambientRequest =
                remember(context, url) {
                    ImageRequest.Builder(context)
                        .data(url)
                        .size(96, 96)
                        .crossfade(false)
                        .build()
                }
            AsyncImage(
                model = ambientRequest,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alpha = 0.36f,
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.20f)),
            )
        }
        AsyncImage(
            model = request,
            contentDescription = title,
            modifier = Modifier.fillMaxSize().padding(if (lightMode) 4.dp else 6.dp),
            contentScale = ContentScale.Fit,
            onError = { failed = true },
        )
    } else {
        AsyncImage(
            model = request,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            onError = { failed = true },
        )
    }
}

/** Subtle pill pagination dots directly beneath the horizontal carousel. */
@Composable
private fun KairoPageDots(
    dotCount: Int,
    activeDot: Int,
    lightMode: Boolean,
) {
    val accent = LocalKairoAccent.current
    val animMs = if (lightMode) 0 else RetroDeckMotion.FocusMs
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(dotCount) { index ->
            val isActive = index == activeDot
            val dotWidth by animateDpAsState(
                targetValue = if (isActive) 18.dp else 7.dp,
                animationSpec = tween(animMs),
                label = "kairoDotWidth",
            )
            val dotColor by animateColorAsState(
                targetValue =
                    if (isActive) {
                        accent.copy(alpha = 0.95f)
                    } else {
                        KairoGlass.Ink.copy(alpha = 0.28f)
                    },
                animationSpec = tween(animMs),
                label = "kairoDotColor",
            )
            Box(
                modifier =
                    Modifier
                        .width(dotWidth)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(dotColor),
            )
        }
    }
}

/**
 * Dynamic luminous cyan-white rim for focused/selected game cards.
 * Outer halo is drawn behind the card while the sharp rim is drawn on top of
 * content edges so artwork never occludes it. Zero BlurMaskFilter for 60/90Hz smoothness.
 */
internal fun Modifier.kairoLuminousRim(
    highlighted: Boolean,
    softSelected: Boolean,
    accent: Color,
    radius: Dp,
    lightMode: Boolean,
): Modifier {
    if (!highlighted && !softSelected) return this
    val cyanWhite = lerp(KairoGlass.Accent, IceWhiteRim, 0.42f)
    val rimColor = lerp(cyanWhite, accent, 0.22f)
    return this.drawWithCache {
        val r = radius.toPx()
        val rimStrokePx = (if (highlighted) 2.2.dp else 1.5.dp).toPx()
        val half = rimStrokePx / 2f
        val rimStyle = Stroke(width = rimStrokePx)
        val rimTopLeft = Offset(half, half)
        val rimSize = Size((size.width - rimStrokePx).coerceAtLeast(0f), (size.height - rimStrokePx).coerceAtLeast(0f))
        val rimCorner = CornerRadius((r - half).coerceAtLeast(0f), (r - half).coerceAtLeast(0f))
        val rimBrush =
            if (highlighted) {
                Brush.linearGradient(colors = listOf(IceWhiteRim, rimColor, IceWhiteRim))
            } else {
                Brush.linearGradient(
                    colors =
                        listOf(
                            IceWhiteRim.copy(alpha = 0.90f),
                            rimColor.copy(alpha = 0.85f),
                            IceWhiteRim.copy(alpha = 0.90f),
                        ),
                )
            }

        val outerInset = -1.5.dp.toPx()
        val outerStroke = Stroke(width = 6.dp.toPx())
        val outerTopLeft = Offset(outerInset, outerInset)
        val outerSize = Size(size.width - outerInset * 2f, size.height - outerInset * 2f)
        val outerCorner = CornerRadius(r + 1.5.dp.toPx(), r + 1.5.dp.toPx())

        val midInset = -0.5.dp.toPx()
        val midStroke = Stroke(width = 3.2.dp.toPx())
        val midTopLeft = Offset(midInset, midInset)
        val midSize = Size(size.width - midInset * 2f, size.height - midInset * 2f)
        val midCorner = CornerRadius(r + 0.5.dp.toPx(), r + 0.5.dp.toPx())

        val glowInset = -0.8.dp.toPx()
        val glowStroke = Stroke(width = 3.5.dp.toPx())
        val glowTopLeft = Offset(glowInset, glowInset)
        val glowSize = Size(size.width - glowInset * 2f, size.height - glowInset * 2f)
        val glowCorner = CornerRadius(r + 0.8.dp.toPx(), r + 0.8.dp.toPx())

        onDrawWithContent {
            if (!lightMode) {
                if (highlighted) {
                    drawRoundRect(
                        color = rimColor.copy(alpha = 0.28f),
                        topLeft = outerTopLeft,
                        size = outerSize,
                        cornerRadius = outerCorner,
                        style = outerStroke,
                    )
                    drawRoundRect(
                        color = IceWhiteRim.copy(alpha = 0.46f),
                        topLeft = midTopLeft,
                        size = midSize,
                        cornerRadius = midCorner,
                        style = midStroke,
                    )
                } else {
                    drawRoundRect(
                        color = rimColor.copy(alpha = 0.30f),
                        topLeft = glowTopLeft,
                        size = glowSize,
                        cornerRadius = glowCorner,
                        style = glowStroke,
                    )
                }
            }
            drawContent()
            drawRoundRect(
                brush = rimBrush,
                topLeft = rimTopLeft,
                size = rimSize,
                cornerRadius = rimCorner,
                style = rimStyle,
            )
        }
    }
}
