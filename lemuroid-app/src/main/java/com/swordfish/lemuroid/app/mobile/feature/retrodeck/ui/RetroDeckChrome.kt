/*
 * RetroDeckChrome.kt
 *
 * Persistent handheld console shell:
 * - Top system status bar (RetroDeck logo, real clock, battery %, Wi-Fi, controller status, notifications)
 * - 5-section console navigation strip (Home, Importa, Trofei, Browser, Impostazioni)
 * - Bottom dynamic controller hint bar (A/B/X/Y/L1/R1/START)
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.system.RetroDeckSystemStatus

/** The 5 main top-level sections of RetroDeck OS. */
enum class RetroDeckTab(
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
) {
    HOME("Home", "Home", Icons.Filled.Home),
    IMPORT("Importa", "Importa", Icons.Filled.Download),
    TROPHIES("Trofei", "Trofei", Icons.Filled.EmojiEvents),
    BROWSER("Browser", "Web", Icons.Filled.Language),
    SETTINGS("Impostazioni", "Opzioni", Icons.Filled.Settings),
}

@Composable
fun RetroDeckTopSystemBar(
    status: RetroDeckSystemStatus,
    operationInProgress: Boolean,
    notificationText: String? = null,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val horizontalSafe =
        WindowInsets.displayCutout
            .union(WindowInsets.navigationBars)
            .only(WindowInsetsSides.Horizontal)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(palette.statusBarBg),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .windowInsetsPadding(horizontalSafe)
                    .height(RetroDeckTokens.TopBarHeight)
                    .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left: RetroDeck emblem + optional live system notice
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f, fill = false),
            ) {
                RetroDeckLogo(size = 24.dp)
                Text(
                    text = "RetroDeck",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                )
                Box(
                    modifier =
                        Modifier
                            .background(palette.accent, RoundedCornerShape(3.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "OS",
                        color = palette.onAccent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                if (!notificationText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(palette.accentSoft)
                                .border(0.75.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = notificationText,
                            color = palette.textPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Right: Controller, Wi-Fi, Battery %, Real Clock
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Controller status pill
                val padConnected = status.controllerCount > 0
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (padConnected) palette.accent.copy(alpha = 0.16f) else Color.Transparent)
                            .border(
                                width = if (padConnected) 1.dp else 0.dp,
                                color = if (padConnected) palette.accent.copy(alpha = 0.55f) else Color.Transparent,
                                shape = RoundedCornerShape(4.dp),
                            )
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SportsEsports,
                        contentDescription = if (padConnected) "Controller connesso" else "Nessun controller",
                        tint = if (padConnected) palette.accent else palette.textMuted.copy(alpha = 0.55f),
                        modifier = Modifier.size(16.dp),
                    )
                    if (padConnected) {
                        Text(
                            text = status.connectedControllerName?.take(10) ?: "PAD",
                            color = palette.textPrimary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                // Wi-Fi icon
                Icon(
                    imageVector = if (status.wifiConnected) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                    contentDescription = if (status.wifiConnected) "Wi-Fi connesso" else "Wi-Fi offline",
                    tint = if (status.wifiConnected) palette.textPrimary else palette.textMuted,
                    modifier = Modifier.size(15.dp),
                )

                // Battery icon + percentage
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val batteryIcon =
                        when {
                            status.isCharging -> Icons.Filled.BatteryChargingFull
                            status.batteryPercent >= 90 -> Icons.Filled.BatteryFull
                            else -> Icons.Filled.BatteryStd
                        }
                    Icon(
                        imageVector = batteryIcon,
                        contentDescription = "Batteria",
                        tint =
                            when {
                                status.isCharging -> palette.success
                                status.batteryPercent <= 15 -> palette.error
                                else -> palette.textPrimary
                            },
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${status.batteryPercent}%",
                        color = palette.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }

                // Real clock
                Text(
                    text = status.clockText,
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        // Crisp bevel divider line
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.bevelShadow.copy(alpha = 0.55f)),
        )

        AnimatedVisibility(visible = operationInProgress) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.5.dp),
                color = palette.accent,
                trackColor = palette.accentSoft,
            )
        }
    }
}

@Composable
fun RetroDeckNavStrip(
    activeTab: RetroDeckTab,
    compact: Boolean = false,
    onSelectTab: (RetroDeckTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val horizontalSafe =
        WindowInsets.displayCutout
            .union(WindowInsets.navigationBars)
            .only(WindowInsetsSides.Horizontal)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(palette.navStripBg),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(horizontalSafe)
                    .height(RetroDeckTokens.NavBarHeight)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!compact) {
                RetroDeckShoulderBadge("L1")
            }
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RetroDeckTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val interactions = remember { MutableInteractionSource() }
                    val focused by interactions.collectIsFocusedAsState()
                    val shape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(shape)
                                .background(
                                    if (selected) {
                                        palette.panelElevated
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .border(
                                    width = if (focused) RetroDeckTokens.FocusBorderWidth else if (selected) 1.dp else 0.dp,
                                    color =
                                        when {
                                            focused -> palette.focusRing
                                            selected -> palette.border
                                            else -> Color.Transparent
                                        },
                                    shape = shape,
                                )
                                .clickable(
                                    interactionSource = interactions,
                                    indication = null,
                                    onClick = {
                                        if (!selected) {
                                            RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TAB)
                                        }
                                        onSelectTab(tab)
                                    },
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) palette.accent else palette.textMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            if (!compact || selected) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (compact) tab.shortLabel else tab.label,
                                    color = if (selected) palette.textPrimary else palette.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (selected) {
                            Box(
                                modifier =
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(horizontal = 12.dp)
                                        .fillMaxWidth()
                                        .height(2.dp)
                                        .background(palette.accent, RoundedCornerShape(99.dp)),
                            )
                        }
                    }
                }
            }
            if (!compact) {
                RetroDeckShoulderBadge("R1")
            }
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.bevelShadow.copy(alpha = 0.45f)),
        )
    }
}

@Composable
private fun RetroDeckShoulderBadge(text: String) {
    val palette = RetroDeckTheme.palette
    Box(
        modifier =
            Modifier
                .background(palette.panelElevated, RoundedCornerShape(5.dp))
                .border(1.dp, palette.border, RoundedCornerShape(5.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = palette.textSecondary,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
fun RetroDeckHintBar(
    activeTab: RetroDeckTab,
    isNintendoLayout: Boolean,
    hasSelectedGame: Boolean,
    onConfirmHint: (() -> Unit)? = null,
    onInfoHint: (() -> Unit)? = null,
    onTrophiesHint: (() -> Unit)? = null,
    onMenuHint: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val horizontalSafe =
        WindowInsets.displayCutout
            .union(WindowInsets.navigationBars)
            .only(WindowInsetsSides.Horizontal)
    val bottomSafe = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(palette.statusBarBg),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.bevelHighlight.copy(alpha = if (palette.id.isLight) 0.8f else 0.25f)),
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(horizontalSafe)
                    .windowInsetsPadding(bottomSafe)
                    .height(RetroDeckTokens.HintBarHeight)
                    .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val confirmLabel = if (activeTab == RetroDeckTab.HOME && hasSelectedGame) "Avvia" else "Conferma"
            RetroDeckButtonGlyph("A", confirmLabel, isAccent = true, onClick = onConfirmHint)
            if (activeTab != RetroDeckTab.HOME) {
                RetroDeckButtonGlyph("B", "Home")
            }
            if (activeTab == RetroDeckTab.HOME && hasSelectedGame) {
                RetroDeckButtonGlyph("X", "Info", onClick = onInfoHint)
                RetroDeckButtonGlyph("START", "Menu", onClick = onMenuHint)
            }
            RetroDeckButtonGlyph("Y", "Trofei", onClick = onTrophiesHint)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = if (isNintendoLayout) "PAD: NINTENDO" else "PAD: STANDARD",
                color = palette.textMuted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}
