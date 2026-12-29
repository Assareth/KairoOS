/*
 * KairoDockComponents.kt
 *
 * Shared glass primitives for Kairo dock screens (Apps, Controller, Gallery).
 * Relies strictly on KairoGlass, LocalKairoAccent, Modifier.kairoGlass, and RetroDeckTheme.palette.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.dock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.kairoGlass

internal fun Modifier.kairoFocusRing(
    focused: Boolean,
    pressed: Boolean = false,
    accent: Color,
    radius: Dp = KairoGlass.Radius,
): Modifier =
    when {
        focused ->
            border(
                width = 2.dp,
                color = accent,
                shape = RoundedCornerShape(radius),
            )
        pressed ->
            border(
                width = 1.dp,
                color = accent.copy(alpha = 0.65f),
                shape = RoundedCornerShape(radius),
            )
        else -> this
    }

@Composable
internal fun KairoDockHeader(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    onBack: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val accent = LocalKairoAccent.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 12.dp else 20.dp, vertical = if (compact) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
    ) {
        KairoGlassIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Indietro",
            onClick = {
                RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.BACK)
                onBack()
            },
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(if (compact) 20.dp else 22.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                color = KairoGlass.Ink,
                fontSize = if (compact) 16.sp else 19.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = KairoGlass.Secondary,
                    fontSize = if (compact) 11.sp else 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = trailing,
        )
    }
}

@Composable
internal fun KairoGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = KairoGlass.Radius,
    activeHint: Boolean = false,
) {
    val accent = LocalKairoAccent.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(radius)

    Box(
        modifier =
            modifier
                .size(40.dp)
                .kairoGlass(active = focused || pressed || activeHint, radius = radius)
                .kairoFocusRing(focused = focused, pressed = pressed, accent = accent, radius = radius)
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (focused || activeHint) accent else KairoGlass.Ink,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
internal fun KairoGlassActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    compact: Boolean = false,
    radius: Dp = KairoGlass.Radius,
) {
    val accent = LocalKairoAccent.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(radius)

    Row(
        modifier =
            modifier
                .height(if (compact) 38.dp else 42.dp)
                .kairoGlass(active = focused || pressed || highlighted, radius = radius)
                .kairoFocusRing(focused = focused, pressed = pressed, accent = accent, radius = radius)
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                ) {
                    RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                    onClick()
                }
                .padding(horizontal = if (compact) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (focused || highlighted) accent else KairoGlass.Ink,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = KairoGlass.Ink,
            fontSize = if (compact) 12.5.sp else 13.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun KairoDockNoticeBanner(
    message: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .kairoGlass(active = false, radius = KairoGlass.Radius)
                .border(
                    width = 1.dp,
                    color = accentColor.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(KairoGlass.Radius),
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(7.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor),
        )
        Text(
            text = message,
            color = KairoGlass.Ink,
            fontSize = 12.5.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun KairoDockEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val accent = LocalKairoAccent.current
    Box(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .kairoGlass(active = false, radius = KairoGlass.Radius)
                    .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent.copy(alpha = 0.9f),
                modifier = Modifier.size(34.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                color = KairoGlass.Ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                color = KairoGlass.Secondary,
                fontSize = 12.5.sp,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
            )
            if (action != null) {
                Spacer(modifier = Modifier.height(16.dp))
                action()
            }
        }
    }
}

@Composable
internal fun KairoDockMetaBadge(
    text: String,
    color: Color = KairoGlass.Secondary,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier =
            modifier
                .border(1.dp, color.copy(alpha = 0.45f), shape)
                .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
