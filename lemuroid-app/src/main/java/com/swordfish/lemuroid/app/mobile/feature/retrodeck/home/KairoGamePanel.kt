/*
 * KairoGamePanel.kt
 *
 * KAIRO OS frosted glass game detail panel:
 * - Side sheet (33-40% width) in landscape; rounded modal card in portrait
 * - Compact proportional hero artwork + real metadata only (no fake descriptions/genres)
 * - Launch-mode notice and Gioca / Dettagli / Preferiti actions fixed outside scroll
 * - Auto-focused primary "Gioca" button with circular trapped D-pad/Tab focus
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.home

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPreferences
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.kairoGlass
import com.swordfish.lemuroid.app.shared.game.PlayTimeTracker
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.flow.first
import java.text.DateFormat
import java.util.Date

private val PanelIceRim = Color(0xFFF2FAFF)

internal fun isDisallowedPanelButtonKey(keyCode: Int): Boolean =
    keyCode == KeyEvent.KEYCODE_BUTTON_B ||
        keyCode == KeyEvent.KEYCODE_BUTTON_X ||
        keyCode == KeyEvent.KEYCODE_BUTTON_Y ||
        keyCode == KeyEvent.KEYCODE_BUTTON_START ||
        keyCode == KeyEvent.KEYCODE_BUTTON_SELECT ||
        keyCode == KeyEvent.KEYCODE_BUTTON_L1 ||
        keyCode == KeyEvent.KEYCODE_BUTTON_R1 ||
        keyCode == KeyEvent.KEYCODE_BUTTON_L2 ||
        keyCode == KeyEvent.KEYCODE_BUTTON_R2

@Composable
internal fun KairoGamePanel(
    game: Game,
    launchMode: KairoLaunch,
    hasSave: Boolean,
    supportsAchievements: Boolean,
    isPortraitModal: Boolean,
    panelActive: Boolean = true,
    onClose: () -> Unit,
    onPlay: (Game) -> Unit,
    onDetails: (Game) -> Unit,
    onFavoriteToggle: (Game, Boolean) -> Unit,
    onActivatePanel: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val accent = LocalKairoAccent.current
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val radius = KairoGlass.Radius
    val shape = RoundedCornerShape(radius)

    val playRequester = remember { FocusRequester() }
    val detailsRequester = remember { FocusRequester() }
    val favoriteRequester = remember { FocusRequester() }
    val closeRequester = remember { FocusRequester() }
    var playPlaced by remember { mutableStateOf(false) }

    // Request focus on Gioca only when the panel is explicitly active (never while browsing carousel preview).
    LaunchedEffect(game.id, panelActive) {
        if (!panelActive) return@LaunchedEffect
        snapshotFlow { playPlaced }.first { it }
        withFrameNanos { }
        runCatching { playRequester.requestFocus() }
    }

    val title = remember(game.customName, game.title) { game.displayName() }
    val coverUrl = remember(game.customCoverUri, game.customName, game.coverFrontUrl, game.systemId) {
        game.displayCoverUrl()
    }
    val systemFull = systemName(game.systemId, short = false)
    val lastPlayedText =
        remember(game.lastPlayedAt) {
            game.lastPlayedAt?.let {
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it))
            } ?: "Mai avviato"
        }
    val playTimeText =
        remember(game.playTimeMs) {
            if (game.playTimeMs > 0L) PlayTimeTracker.formatDurationShort(game.playTimeMs) else null
        }

    val currentOnPlay by rememberUpdatedState(onPlay)

    BoxWithConstraints(
        modifier =
            modifier
                .focusGroup()
                .clip(shape)
                .kairoGlass(active = panelActive, radius = radius)
                .pointerInput(game.id) {
                    detectTapGestures(
                        onDoubleTap = { currentOnPlay(game) },
                    )
                },
    ) {
        val compactHeight = !isPortraitModal && maxHeight < 280.dp
        val heroHeight =
            when {
                isPortraitModal -> 164.dp
                compactHeight -> (maxHeight * (if (launchMode != KairoLaunch.NORMAL) 0.36f else 0.40f)).coerceIn(74.dp, 108.dp)
                else -> (maxHeight * 0.43f).coerceIn(108.dp, 160.dp)
            }
        val horizontalPad = if (compactHeight) 10.dp else 14.dp
        val buttonHeight = if (compactHeight) 34.dp else 38.dp

        Column(
            modifier =
                if (isPortraitModal) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier.fillMaxSize()
                },
        ) {
            // 1. Compact hero artwork banner with title and close button
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(heroHeight)
                        .background(Color.Black.copy(alpha = 0.28f)),
            ) {
                KairoPanelHeroArt(
                    url = coverUrl,
                    title = title,
                    accent = accent,
                    lightMode = lightMode,
                    compact = compactHeight,
                )

                // Gradient scrims keep the title readable over bright box art
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors =
                                        listOf(
                                            Color.Black.copy(alpha = 0.72f),
                                            Color.Black.copy(alpha = 0.24f),
                                            Color.Transparent,
                                        ),
                                ),
                            ),
                )
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors =
                                        listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.16f),
                                            KairoGlass.Surface.copy(alpha = 0.90f),
                                        ),
                                ),
                            ),
                )

                if (panelActive) {
                    KairoPanelCloseButton(
                        onClick = onClose,
                        accent = accent,
                        lightMode = lightMode,
                        compact = compactHeight,
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(if (compactHeight) 6.dp else 9.dp)
                                .focusRequester(closeRequester)
                                .focusProperties {
                                    canFocus = panelActive
                                    left = favoriteRequester
                                    right = playRequester
                                    up = closeRequester
                                    down = playRequester
                                    next = playRequester
                                    previous = favoriteRequester
                                },
                    )
                }

                Text(
                    text = title,
                    color = KairoGlass.Ink,
                    fontSize =
                        when {
                            isPortraitModal -> 20.sp
                            compactHeight -> 14.5.sp
                            else -> KairoGlass.Title
                        },
                    lineHeight =
                        when {
                            isPortraitModal -> 23.sp
                            compactHeight -> 16.5.sp
                            else -> 21.sp
                        },
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(
                                start = horizontalPad,
                                end = if (compactHeight) 40.dp else 48.dp,
                                bottom = if (compactHeight) 6.dp else 9.dp,
                            ),
                )
            }

            // 2. Scrollable real metadata area (actions & launchMode warning stay fixed below)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = !isPortraitModal)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            horizontal = horizontalPad,
                            vertical = if (compactHeight) 5.dp else 9.dp,
                        ),
                verticalArrangement = Arrangement.spacedBy(if (compactHeight) 4.dp else 7.dp),
            ) {
                // Platform keeps full natural width before optional developer truncates
                val dev = game.developer?.trim()?.takeIf { it.isNotEmpty() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SportsEsports,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(if (compactHeight) 12.dp else 14.dp),
                    )
                    Text(
                        text = systemFull,
                        color = KairoGlass.Ink.copy(alpha = 0.94f),
                        fontSize = if (compactHeight) 11.sp else 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (dev != null) {
                        Box(
                            modifier =
                                Modifier
                                    .width(1.dp)
                                    .height(10.dp)
                                    .background(KairoGlass.Secondary.copy(alpha = 0.45f)),
                        )
                        Text(
                            text = dev,
                            color = KairoGlass.Secondary,
                            fontSize = if (compactHeight) 10.5.sp else 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }

                // Compact real date / playtime / launch count on one crisp line
                Text(
                    text =
                        buildString {
                            append(lastPlayedText)
                            if (playTimeText != null) {
                                append(" · ")
                                append(playTimeText)
                            }
                            if (game.playCount > 0) {
                                append(" · ")
                                append(if (game.playCount == 1) "1 avvio" else "${game.playCount} avvii")
                            }
                        },
                    color = KairoGlass.Secondary,
                    fontSize = if (compactHeight) 10.5.sp else 11.5.sp,
                    lineHeight = if (compactHeight) 13.sp else 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (hasSave || supportsAchievements) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compactHeight) 6.dp else 8.dp),
                    ) {
                        if (hasSave) {
                            KairoMetaPill(
                                icon = Icons.Filled.Save,
                                label = "Salvataggio",
                                tint = RetroDeckTheme.palette.success,
                                compact = compactHeight,
                            )
                        }
                        if (supportsAchievements) {
                            KairoMetaPill(
                                icon = Icons.Filled.EmojiEvents,
                                label = "Trofei",
                                tint = RetroDeckTheme.palette.gold,
                                compact = compactHeight,
                            )
                        }
                    }
                }
            }

            // 3. Fixed launch-mode notice (always visible when active, never scrolls away)
            if (launchMode != KairoLaunch.NORMAL) {
                KairoLaunchModeNotice(
                    launchMode = launchMode,
                    accent = accent,
                    compact = compactHeight,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(
                                start = horizontalPad,
                                end = horizontalPad,
                                bottom = if (compactHeight) 4.dp else 6.dp,
                            ),
                )
            }

            // 4. Fixed action row (always visible & legible outside metadata scroll)
            BoxWithConstraints(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = horizontalPad,
                            end = horizontalPad,
                            top = if (compactHeight) 2.dp else 4.dp,
                            bottom = if (compactHeight) 7.dp else 10.dp,
                        ),
            ) {
                val showSecondaryIcons = maxWidth >= 218.dp
                val gap = if (compactHeight) 5.dp else 7.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    KairoPanelActionButton(
                        icon = Icons.Filled.PlayArrow,
                        showIcon = true,
                        label = "Gioca",
                        primary = true,
                        active = false,
                        accent = accent,
                        lightMode = lightMode,
                        compact = compactHeight,
                        buttonHeight = buttonHeight,
                        onClick = { onPlay(game) },
                        modifier =
                            Modifier
                                .weight(0.94f)
                                .onPlaced { playPlaced = true }
                                .focusRequester(playRequester)
                                .focusProperties {
                                    canFocus = panelActive
                                    left = closeRequester
                                    right = detailsRequester
                                    up = closeRequester
                                    down = playRequester
                                    next = detailsRequester
                                    previous = closeRequester
                                },
                    )
                    KairoPanelActionButton(
                        icon = Icons.Outlined.Info,
                        showIcon = showSecondaryIcons,
                        label = "Dettagli",
                        primary = false,
                        active = false,
                        accent = accent,
                        lightMode = lightMode,
                        compact = compactHeight,
                        buttonHeight = buttonHeight,
                        onClick = { onDetails(game) },
                        modifier =
                            Modifier
                                .weight(1.03f)
                                .focusRequester(detailsRequester)
                                .focusProperties {
                                    canFocus = panelActive
                                    left = playRequester
                                    right = favoriteRequester
                                    up = closeRequester
                                    down = detailsRequester
                                    next = favoriteRequester
                                    previous = playRequester
                                },
                    )
                    KairoPanelActionButton(
                        icon = if (game.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        showIcon = showSecondaryIcons,
                        label = "Preferiti",
                        primary = false,
                        active = game.isFavorite,
                        accent = accent,
                        lightMode = lightMode,
                        compact = compactHeight,
                        buttonHeight = buttonHeight,
                        accessibilityLabel =
                            if (game.isFavorite) "Rimuovi dai preferiti" else "Aggiungi ai preferiti",
                        onClick = { onFavoriteToggle(game, !game.isFavorite) },
                        modifier =
                            Modifier
                                .weight(1.05f)
                                .focusRequester(favoriteRequester)
                                .focusProperties {
                                    canFocus = panelActive
                                    left = detailsRequester
                                    right = closeRequester
                                    up = closeRequester
                                    down = favoriteRequester
                                    next = closeRequester
                                    previous = detailsRequester
                                },
                    )
                }
            }
        }
    }
}

@Composable
private fun KairoPanelHeroArt(
    url: String?,
    title: String,
    accent: Color,
    lightMode: Boolean,
    compact: Boolean,
) {
    val context = LocalContext.current
    var failed by remember(url) { mutableStateOf(url.isNullOrBlank()) }

    if (failed) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors =
                                listOf(
                                    accent.copy(alpha = 0.28f),
                                    Color.Black.copy(alpha = 0.55f),
                                ),
                        ),
                    ),
        )
        return
    }

    val request =
        remember(context, url) {
            ImageRequest.Builder(context)
                .data(url)
                .size(640, 640)
                .crossfade(false)
                .build()
        }

    if (!lightMode) {
        val ambientRequest =
            remember(context, url) {
                ImageRequest.Builder(context)
                    .data(url)
                    .size(128, 128)
                    .crossfade(false)
                    .build()
            }
        AsyncImage(
            model = ambientRequest,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alpha = 0.48f,
        )
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(
                    start = if (compact) 18.dp else 24.dp,
                    end = if (compact) 34.dp else 40.dp,
                    top = if (compact) 6.dp else 10.dp,
                    bottom = if (compact) 6.dp else 10.dp,
                ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        AsyncImage(
            model = request,
            contentDescription = title,
            modifier = Modifier.fillMaxHeight().clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Fit,
            onError = { failed = true },
        )
    }
}

@Composable
private fun KairoPanelCloseButton(
    onClick: () -> Unit,
    accent: Color,
    lightMode: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val btnSize = if (compact) 26.dp else 30.dp
    Box(
        modifier =
            modifier
                .size(btnSize)
                .onFocusChanged { focused = it.isFocused }
                .kairoLuminousRim(
                    highlighted = focused,
                    softSelected = false,
                    accent = accent,
                    radius = btnSize / 2f,
                    lightMode = lightMode,
                )
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = if (focused) 0.68f else 0.48f))
                .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onClick)
                .semantics { contentDescription = "Chiudi pannello" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(if (compact) 14.dp else 16.dp),
        )
    }
}

@Composable
private fun KairoMetaPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    compact: Boolean,
) {
    Row(
        modifier =
            Modifier
                .background(tint.copy(alpha = 0.18f), RoundedCornerShape(999.dp))
                .border(0.75.dp, tint.copy(alpha = 0.46f), RoundedCornerShape(999.dp))
                .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = if (compact) 1.5.dp else 2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(if (compact) 10.dp else 11.5.dp),
        )
        Text(
            text = label,
            color = KairoGlass.Ink.copy(alpha = 0.94f),
            fontSize = if (compact) 9.5.sp else 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun KairoLaunchModeNotice(
    launchMode: KairoLaunch,
    accent: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val isRestart = launchMode == KairoLaunch.RESTART
    val tint = if (isRestart) RetroDeckTheme.palette.warning else accent
    val icon = if (isRestart) Icons.Filled.Refresh else Icons.Filled.PlayArrow
    val text =
        if (isRestart) {
            "Gioca riavvia dall’inizio"
        } else {
            "Gioca avvia la ripresa rapida"
        }
    Row(
        modifier =
            modifier
                .background(tint.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                .border(0.75.dp, tint.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                .padding(horizontal = if (compact) 7.dp else 9.dp, vertical = if (compact) 2.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(if (compact) 11.dp else 13.dp),
        )
        Text(
            text = text,
            color = KairoGlass.Ink,
            fontSize = if (compact) 10.sp else 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun KairoPanelActionButton(
    icon: ImageVector,
    showIcon: Boolean,
    label: String,
    primary: Boolean,
    active: Boolean,
    accent: Color,
    lightMode: Boolean,
    compact: Boolean,
    buttonHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accessibilityLabel: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val pillRadius = 999.dp
    val shape = RoundedCornerShape(pillRadius)
    val backgroundBrush =
        when {
            primary ->
                Brush.horizontalGradient(
                    colors = listOf(accent.copy(alpha = 0.95f), KairoGlass.Accent.copy(alpha = 0.85f)),
                )
            active ->
                Brush.horizontalGradient(
                    colors = listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.18f)),
                )
            else ->
                Brush.horizontalGradient(
                    colors =
                        listOf(
                            Color.White.copy(alpha = if (focused) 0.24f else 0.14f),
                            Color.White.copy(alpha = if (focused) 0.15f else 0.09f),
                        ),
                )
        }
    val contentTint =
        when {
            primary -> if (accent.luminance() > 0.45f) Color(0xFF04141E) else Color.White
            active -> PanelIceRim
            else -> KairoGlass.Ink
        }

    Row(
        modifier =
            modifier
                .height(buttonHeight)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { keyEvent ->
                    isDisallowedPanelButtonKey(keyEvent.nativeKeyEvent.keyCode)
                }
                .kairoLuminousRim(
                    highlighted = focused,
                    softSelected = false,
                    accent = accent,
                    radius = pillRadius,
                    lightMode = lightMode,
                )
                .clip(shape)
                .background(backgroundBrush)
                .border(
                    width = if (focused) 1.dp else 0.75.dp,
                    color =
                        when {
                            focused -> PanelIceRim
                            primary -> PanelIceRim.copy(alpha = 0.55f)
                            active -> accent.copy(alpha = 0.65f)
                            else -> Color.White.copy(alpha = 0.28f)
                        },
                    shape = shape,
                )
                .clickable(onClick = onClick)
                .semantics {
                    if (accessibilityLabel != null) contentDescription = accessibilityLabel
                }
                .padding(horizontal = if (compact) 5.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (showIcon) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(if (compact) 13.dp else 15.dp),
            )
            Spacer(modifier = Modifier.width(if (compact) 3.dp else 4.dp))
        }
        Text(
            text = label,
            color = contentTint,
            fontSize = if (compact) 11.sp else KairoGlass.Action,
            fontWeight = if (primary) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
