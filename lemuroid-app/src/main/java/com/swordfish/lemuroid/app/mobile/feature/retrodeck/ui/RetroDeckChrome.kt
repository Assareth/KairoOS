/*
 * RetroDeckChrome.kt
 *
 * Kairo OS system chrome:
 * - Translucent glass top bar (56dp incl. vertical margin, excluding system/cutout insets)
 * - Kairo line gamepad logo + KAIRO OS wordmark, unified 5-tab glass pill bar, search button,
 *   and real event-driven status cluster (controller, Wi-Fi, battery, clock)
 * - Bottom KairoDock (64dp): horizontal hairline + 3 centered glass pills (App, Controller, Gallery)
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.system.RetroDeckSystemStatus

enum class RetroDeckTab(
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
) {
    HOME("Home", "Home", Icons.Outlined.Home),
    IMPORT("Importa", "Importa", Icons.Outlined.FileDownload),
    TROPHIES("Trofei", "Trofei", Icons.Outlined.EmojiEvents),
    BROWSER("Browser", "Browser", Icons.Outlined.Explore),
    SETTINGS("Impostazioni", "Opzioni", Icons.Outlined.Settings),
}

/** Target top bar height including vertical margin, excluding system bars and display cutout insets. */
val RetroDeckConsoleTopBarHeight = RetroDeckTokens.TopBarHeight

/** Target bottom dock height including vertical margin, excluding system bars and display cutout insets. */
val RetroDeckConsoleHintBarHeight = RetroDeckTokens.HintBarHeight

@Composable
fun RetroDeckFloatingConsoleBar(
    activeTab: RetroDeckTab,
    status: RetroDeckSystemStatus,
    operationInProgress: Boolean,
    notificationText: String? = null,
    onSelectTab: (RetroDeckTab) -> Unit,
    onSearch: () -> Unit = {},
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val headerInsets =
        WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

    val topScrimBrush =
        remember(lightMode, palette.id) {
            if (lightMode) {
                Brush.verticalGradient(
                    colors = listOf(palette.statusBarBg, palette.statusBarBg),
                )
            } else {
                val topColor =
                    if (palette.id == RetroDeckThemeId.CLASSIC_POCKET_1989) {
                        Color(0x99000000)
                    } else {
                        Color(0x7304121E)
                    }
                Brush.verticalGradient(colors = listOf(topColor, Color.Transparent))
            }
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(topScrimBrush),
    ) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(headerInsets)
                    .height(RetroDeckConsoleTopBarHeight)
                    .padding(vertical = 7.dp),
        ) {
            val isUltraCompact = maxWidth < 380.dp
            val isCompact = maxWidth < 640.dp
            val showWordmark = maxWidth >= 660.dp
            val showSubtitle = maxWidth >= 880.dp
            val useFullTabLabels = maxWidth >= 860.dp
            val showStatusCluster = maxWidth >= 430.dp
            val showWifiAndPad = maxWidth >= 500.dp
            val showBatteryPercent = maxWidth >= 400.dp
            val showNotificationChip = maxWidth >= 960.dp && !notificationText.isNullOrBlank()
            val tabIconOnly = isCompact
            val pillHeight = 40.dp

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .padding(horizontal = if (isCompact) 8.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Left: Kairo line gamepad logo + KAIRO OS wordmark (+ compact notification indicator)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 10.dp),
                ) {
                    if (showWordmark) {
                        KairoWordmark(
                            showSubtitle = showSubtitle,
                            compact = !showSubtitle,
                            logoSize = if (showSubtitle) 26.dp else 22.dp,
                        )
                    } else {
                        RetroDeckLogo(size = if (isUltraCompact) 22.dp else 25.dp)
                    }

                    if (showNotificationChip) {
                        Row(
                            modifier =
                                Modifier
                                    .kairoGlass(active = false, radius = KairoGlass.PillRadius)
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                            )
                            Text(
                                text = notificationText.orEmpty(),
                                color = palette.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else if (!notificationText.isNullOrBlank()) {
                        Box(
                            modifier =
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                                    .semantics { contentDescription = notificationText.orEmpty() },
                        )
                    }
                }

                // Center: unified 5-tab Kairo glass pill bar separated by subtle hairlines
                Row(
                    modifier =
                        Modifier
                            .height(pillHeight)
                            .kairoGlass(active = false, radius = KairoGlass.PillRadius)
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tabs = RetroDeckTab.entries
                    tabs.forEachIndexed { index, tab ->
                        KairoHeaderTab(
                            tab = tab,
                            enabled = enabled,
                            selected = activeTab == tab,
                            iconOnly = tabIconOnly,
                            useFullLabel = useFullTabLabels,
                            compactWidth = if (isUltraCompact) 33.dp else 40.dp,
                            onClick = {
                                if (activeTab != tab) RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TAB)
                                onSelectTab(tab)
                            },
                        )
                        if (index < tabs.lastIndex) {
                            val neighborActive = activeTab == tab || activeTab == tabs[index + 1]
                            Box(
                                modifier =
                                    Modifier
                                        .width(1.dp)
                                        .height(16.dp)
                                        .background(
                                            if (neighborActive) {
                                                Color.Transparent
                                            } else {
                                                KairoGlass.Divider
                                            },
                                        ),
                            )
                        }
                    }
                }

                // Right: hairline divider, search action, hairline divider, real system status
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 10.dp),
                ) {
                    if (!isCompact) {
                        Box(
                            modifier =
                                Modifier
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(KairoGlass.Divider),
                        )
                    }

                    KairoSearchIconButton(
                        enabled = enabled,
                        onClick = {
                            RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                            onSearch()
                        },
                        size = if (isUltraCompact) 30.dp else 34.dp,
                    )

                    if (showStatusCluster) {
                        if (!isCompact) {
                            Box(
                                modifier =
                                    Modifier
                                        .width(1.dp)
                                        .height(18.dp)
                                        .background(KairoGlass.Divider),
                            )
                        }

                        if (showWifiAndPad) {
                            val padConnected = status.controllerCount > 0
                            val padDescription =
                                when {
                                    status.controllerCount > 1 -> "${status.controllerCount} controller connessi"
                                    padConnected ->
                                        status.connectedControllerName?.let { "Controller connesso: $it" }
                                            ?: "Controller connesso"
                                    else -> "Nessun controller connesso"
                                }
                            Icon(
                                imageVector = Icons.Outlined.SportsEsports,
                                contentDescription = padDescription,
                                tint = if (padConnected) accent else palette.textMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Icon(
                                imageVector =
                                    if (status.wifiConnected) {
                                        Icons.Outlined.Wifi
                                    } else {
                                        Icons.Outlined.WifiOff
                                    },
                                contentDescription =
                                    if (status.wifiConnected) "Wi-Fi connesso" else "Wi-Fi offline",
                                tint = if (status.wifiConnected) palette.textPrimary else palette.textMuted,
                                modifier = Modifier.size(15.dp),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            if (showBatteryPercent) {
                                Text(
                                    text = "${status.batteryPercent}%",
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                )
                            }
                            val batteryIcon =
                                when {
                                    status.isCharging -> Icons.Outlined.BatteryChargingFull
                                    status.batteryPercent >= 90 -> Icons.Outlined.BatteryFull
                                    else -> Icons.Outlined.BatteryStd
                                }
                            val batteryTint =
                                when {
                                    status.isCharging -> palette.success
                                    status.batteryPercent <= 15 -> palette.error
                                    else -> palette.textPrimary
                                }
                            Icon(
                                imageVector = batteryIcon,
                                contentDescription = "Batteria ${status.batteryPercent}%",
                                tint = batteryTint,
                                modifier = Modifier.size(16.dp),
                            )
                        }

                        Text(
                            text = status.clockText,
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                        )
                    } else if (showBatteryPercent) {
                        Text(
                            text = status.clockText,
                            color = palette.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (operationInProgress) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = accent,
                trackColor = Color.Transparent,
            )
        }
    }
}

@Composable
private fun KairoHeaderTab(
    tab: RetroDeckTab,
    enabled: Boolean,
    selected: Boolean,
    iconOnly: Boolean,
    useFullLabel: Boolean,
    compactWidth: Dp,
    onClick: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val scaleState =
        animateFloatAsState(
            targetValue = if (focused && !lightMode) 1.03f else 1f,
            animationSpec = tween(RetroDeckMotion.FocusMs),
            label = "kairoTabScale",
        )

    val pillShape = RoundedCornerShape(KairoGlass.PillRadius)
    val labelText = if (useFullLabel) tab.label else tab.shortLabel
    val contentColor =
        when {
            selected -> Color.White
            focused -> palette.textPrimary
            else -> palette.textSecondary
        }

    val tabModifier =
        Modifier
            .fillMaxHeight()
            .then(if (iconOnly) Modifier.width(compactWidth) else Modifier)
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .then(
                if (selected && !lightMode) {
                    Modifier.drawBehind {
                        val cr = CornerRadius(size.height / 2f, size.height / 2f)
                        drawRoundRect(
                            color = accent.copy(alpha = 0.24f),
                            topLeft = Offset(-1.5.dp.toPx(), -1.5.dp.toPx()),
                            size = Size(size.width + 3.dp.toPx(), size.height + 3.dp.toPx()),
                            cornerRadius = cr,
                            style = Stroke(width = 3.dp.toPx()),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clip(pillShape)
            .then(
                when {
                    selected && lightMode ->
                        Modifier
                            .background(lerp(palette.panelElevated, accent, 0.28f), pillShape)
                            .border(1.dp, accent, pillShape)
                    selected ->
                        Modifier
                            .background(
                                Brush.verticalGradient(
                                    colors =
                                        listOf(
                                            lerp(Color(0xB818567D), accent, 0.45f),
                                            lerp(Color(0x9E0E3854), accent, 0.20f),
                                        ),
                                ),
                                pillShape,
                            )
                            .border(
                                width = 1.dp,
                                brush =
                                    Brush.verticalGradient(
                                        colors =
                                            listOf(
                                                Color.White.copy(alpha = 0.85f),
                                                accent.copy(alpha = 0.65f),
                                            ),
                                    ),
                                shape = pillShape,
                            )
                    focused ->
                        Modifier
                            .background(accent.copy(alpha = 0.14f), pillShape)
                            .border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, pillShape)
                    else -> Modifier
                },
            )
            .then(
                if (selected && focused) {
                    Modifier.border(RetroDeckTokens.FocusBorderWidth, Color.White, pillShape)
                } else {
                    Modifier
                },
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )

    Box(
        modifier = tabModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (iconOnly) {
            Icon(
                imageVector = tab.icon,
                contentDescription = tab.label,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Row(
                modifier = Modifier.padding(horizontal = if (useFullLabel) 13.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = labelText,
                    color = contentColor,
                    fontSize = KairoGlass.Caption,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    letterSpacing = 0.15.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun KairoSearchIconButton(
    enabled: Boolean,
    onClick: () -> Unit,
    size: Dp,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val scaleState =
        animateFloatAsState(
            targetValue = if (focused && !lightMode) RetroDeckMotion.FocusScale else 1f,
            animationSpec = tween(RetroDeckMotion.FocusMs),
            label = "kairoSearchScale",
        )

    Box(
        modifier =
            Modifier
                .size(size)
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .then(
                    if (focused) {
                        Modifier
                            .background(accent.copy(alpha = 0.22f), CircleShape)
                            .border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, CircleShape)
                    } else {
                        Modifier
                    },
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = "Cerca",
            tint = if (focused) Color.White else palette.textPrimary,
            modifier = Modifier.size(19.dp),
        )
    }
}

/**
 * Centered bottom Kairo OS dock separated from content by a luminous horizontal hairline.
 * Hosts strictly 3 glass pill actions: App, Controller, Gallery.
 */
@Composable
fun KairoDock(
    onApps: () -> Unit,
    onController: () -> Unit,
    onGallery: () -> Unit,
    hints: String? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val footerInsets =
        WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)

    Column(modifier = modifier.fillMaxWidth()) {
        // Horizontal separator hairline above the dock.
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(1.dp)
                    .background(
                        if (lightMode) {
                            Brush.horizontalGradient(
                                colors = listOf(KairoGlass.DockHairline, KairoGlass.DockHairline),
                            )
                        } else {
                            Brush.horizontalGradient(
                                colors =
                                    listOf(
                                        Color.Transparent,
                                        KairoGlass.DockHairline,
                                        Color.White.copy(alpha = 0.55f),
                                        KairoGlass.DockHairline,
                                        Color.Transparent,
                                    ),
                            )
                        },
                    ),
        )

        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(footerInsets)
                    .height(RetroDeckConsoleHintBarHeight),
            contentAlignment = Alignment.Center,
        ) {
            val isCompact = maxWidth < 460.dp
            val spacing = if (isCompact) 8.dp else 18.dp
            val minPillWidth = if (isCompact) 76.dp else 132.dp
            val maxPillWidth = if (isCompact) 118.dp else 164.dp

            if (hints != null) {
                Text(
                    text = hints,
                    color = KairoGlass.Secondary,
                    modifier = Modifier.align(Alignment.TopCenter),
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = if (hints == null) 0.dp else 12.dp)
                        .padding(horizontal = if (isCompact) 8.dp else 20.dp),
                horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KairoDockButton(
                    icon = Icons.Outlined.GridView,
                    enabled = enabled,
                    label = "App",
                    isCompact = isCompact,
                    minWidth = minPillWidth,
                    maxWidth = maxPillWidth,
                    onClick = onApps,
                )
                KairoDockButton(
                    icon = Icons.Outlined.SportsEsports,
                    enabled = enabled,
                    label = "Controller",
                    isCompact = isCompact,
                    minWidth = if (isCompact) 96.dp else minPillWidth,
                    maxWidth = maxPillWidth,
                    onClick = onController,
                )
                KairoDockButton(
                    icon = Icons.Outlined.PhotoLibrary,
                    enabled = enabled,
                    label = "Gallery",
                    isCompact = isCompact,
                    minWidth = minPillWidth,
                    maxWidth = maxPillWidth,
                    onClick = onGallery,
                )
            }
        }
    }
}

@Composable
private fun KairoDockButton(
    icon: ImageVector,
    enabled: Boolean,
    label: String,
    isCompact: Boolean,
    minWidth: Dp,
    maxWidth: Dp,
    onClick: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val scaleState =
        animateFloatAsState(
            targetValue = if (focused && !lightMode) RetroDeckMotion.FocusScale else 1f,
            animationSpec = tween(RetroDeckMotion.FocusMs),
            label = "kairoDockScale",
        )

    val pillShape = RoundedCornerShape(KairoGlass.PillRadius)

    Row(
        modifier =
            Modifier
                .widthIn(min = minWidth, max = maxWidth)
                .height(if (isCompact) 38.dp else 42.dp)
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }
                .kairoGlass(active = focused, radius = KairoGlass.PillRadius)
                .then(
                    if (focused) {
                        Modifier.border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, pillShape)
                    } else {
                        Modifier
                    },
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                ) {
                    RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                    onClick()
                }
                .padding(horizontal = if (isCompact) 10.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (focused) Color.White else palette.textPrimary,
            modifier = Modifier.size(if (isCompact) 16.dp else 18.dp),
        )
        Box(modifier = Modifier.width(if (isCompact) 5.dp else 8.dp))
        Text(
            text = label,
            color = if (focused) Color.White else palette.textPrimary,
            fontSize = if (isCompact) 11.5.sp else 12.5.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
            letterSpacing = 0.2.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
