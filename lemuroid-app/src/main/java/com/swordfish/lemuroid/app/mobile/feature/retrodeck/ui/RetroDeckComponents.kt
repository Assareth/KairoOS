/*
 * RetroDeckComponents.kt
 *
 * Original Y2K handheld console UI primitives:
 * tactile beveled panels, specular buttons, hardware focus rings,
 * custom RetroDeck geometric emblem, platform badges, and boot splash.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Refined 2006→2026 console atmosphere: luminous gradient + static dual silk wave (zero loop overhead). */
@Composable
fun RetroDeckBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(palette.bgTop, palette.bgBottom, palette.bgTop),
                    ),
                )
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    // Primary translucent silk wave (PSP 2006 inspired, static)
                    val wave1 =
                        Path().apply {
                            moveTo(0f, h * 0.60f)
                            cubicTo(w * 0.25f, h * 0.44f, w * 0.50f, h * 0.75f, w, h * 0.50f)
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                    drawPath(path = wave1, color = palette.bgStripe)

                    // Secondary soft pearl highlight wave
                    val wave2 =
                        Path().apply {
                            moveTo(0f, h * 0.72f)
                            cubicTo(w * 0.28f, h * 0.84f, w * 0.58f, h * 0.56f, w, h * 0.70f)
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                    drawPath(
                        path = wave2,
                        color = palette.bevelHighlight.copy(alpha = if (palette.id.isLight) 0.44f else 0.08f),
                    )
                },
    ) {
        content()
    }
}

/** Tactile 3D beveled console panel (top-left highlight, bottom-right shadow). */
@Composable
fun RetroDeckBevelPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = RetroDeckTokens.RadiusMedium,
    elevated: Boolean = false,
    focused: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(cornerRadius)
    val bgTop = if (elevated) palette.panelElevated else palette.panel
    val bgBottom = if (elevated) palette.panel else palette.shellSurface

    Column(
        modifier =
            modifier
                .clip(shape)
                .background(Brush.verticalGradient(listOf(bgTop, bgBottom)), shape)
                .border(
                    width = if (focused) RetroDeckTokens.FocusBorderWidth else RetroDeckTokens.BorderWidth,
                    color = if (focused) palette.focusRing else palette.border,
                    shape = shape,
                )
                .drawBehind {
                    val stroke = 1.5.dp.toPx()
                    val r = cornerRadius.toPx()
                    // Inner top-left specular bevel
                    drawLine(
                        color = palette.bevelHighlight.copy(alpha = if (palette.id.isLight) 0.85f else 0.35f),
                        start = Offset(r * 0.6f, stroke),
                        end = Offset(size.width - r * 0.6f, stroke),
                        strokeWidth = stroke,
                    )
                    // Inner bottom shadow bevel
                    drawLine(
                        color = palette.bevelShadow.copy(alpha = if (palette.id.isLight) 0.45f else 0.6f),
                        start = Offset(r * 0.6f, size.height - stroke),
                        end = Offset(size.width - r * 0.6f, size.height - stroke),
                        strokeWidth = stroke,
                    )
                },
        content = content,
    )
}

/** Tactile 3D beveled button with physical press offset, focus ring, and optional click SFX. */
@Composable
fun RetroDeckBevelButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
    sfx: RetroDeckSoundEffects.Sfx = RetroDeckSoundEffects.Sfx.CONFIRM,
    height: Dp = 40.dp,
) {
    val palette = RetroDeckTheme.palette
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val focused by interactions.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 900f),
        label = "rdBtnScale",
    )
    val shape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)
    val topColor =
        when {
            primary && pressed -> palette.accentDeep
            primary -> palette.accent
            pressed -> palette.accentSoft
            else -> palette.panelElevated
        }
    val bottomColor =
        when {
            primary -> palette.accentDeep
            pressed -> palette.panel
            else -> palette.shellSurface
        }
    val fg =
        when {
            primary -> palette.onAccent
            else -> palette.textPrimary
        }

    Row(
        modifier =
            modifier
                .height(height)
                .alpha(if (enabled) 1f else 0.45f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(Brush.verticalGradient(listOf(topColor, bottomColor)), shape)
                .border(
                    width = if (focused) RetroDeckTokens.FocusBorderWidth else 1.25.dp,
                    color =
                        when {
                            focused -> palette.focusRing
                            primary -> palette.accentDeep
                            else -> palette.border
                        },
                    shape = shape,
                )
                .drawBehind {
                    if (!pressed) {
                        drawLine(
                            color = Color.White.copy(alpha = if (primary) 0.42f else 0.65f),
                            start = Offset(6.dp.toPx(), 1.5.dp.toPx()),
                            end = Offset(size.width - 6.dp.toPx(), 1.5.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx(),
                        )
                    }
                }
                .clickable(
                    interactionSource = interactions,
                    indication = null,
                    enabled = enabled,
                    onClick = {
                        RetroDeckSoundEffects.play(sfx)
                        onClick()
                    },
                )
                .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            letterSpacing = 0.2.sp,
        )
    }
}

/** Original geometric RetroDeck dual-deck emblem drawn with Canvas (no third-party assets). */
@Composable
fun RetroDeckLogo(
    size: Dp = 24.dp,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.08f
        // Outer chamfered cartridge/deck silhouette
        val deckPath =
            Path().apply {
                moveTo(pad + w * 0.14f, pad)
                lineTo(w - pad, pad)
                lineTo(w - pad, h - pad - w * 0.14f)
                lineTo(w - pad - w * 0.14f, h - pad)
                lineTo(pad, h - pad)
                lineTo(pad, pad + w * 0.14f)
                close()
            }
        drawPath(
            path = deckPath,
            brush = Brush.verticalGradient(listOf(palette.accent, palette.accentDeep)),
        )
        drawPath(
            path = deckPath,
            color = palette.bevelHighlight.copy(alpha = 0.7f),
            style = Stroke(width = w * 0.055f),
        )
        // Upper mini-screen window
        drawRoundRect(
            color = palette.panelElevated,
            topLeft = Offset(w * 0.23f, h * 0.22f),
            size = Size(w * 0.54f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
        )
        // Inner retro pixel bar inside screen
        drawRect(
            color = palette.accent,
            topLeft = Offset(w * 0.30f, h * 0.32f),
            size = Size(w * 0.40f, h * 0.08f),
        )
        // Lower D-pad dot & action pips
        drawCircle(
            color = palette.onAccent,
            radius = w * 0.075f,
            center = Offset(w * 0.33f, h * 0.70f),
        )
        drawCircle(
            color = palette.onAccent.copy(alpha = 0.9f),
            radius = w * 0.052f,
            center = Offset(w * 0.62f, h * 0.66f),
        )
        drawCircle(
            color = palette.onAccent.copy(alpha = 0.75f),
            radius = w * 0.052f,
            center = Offset(w * 0.72f, h * 0.73f),
        )
    }
}

/** Small crisp platform badge (e.g. GBA, SNES, NDS, PSX). */
@Composable
fun RetroDeckPlatformBadge(
    text: String,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier =
            modifier
                .background(palette.badgeBg, shape)
                .border(0.75.dp, palette.accent.copy(alpha = 0.45f), shape)
                .padding(horizontal = 5.dp, vertical = 1.5.dp),
    ) {
        Text(
            text = text.uppercase(),
            color = palette.badgeText,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp,
            maxLines = 1,
        )
    }
}

/** Dynamic hardware button glyph pill for controller hint bar. */
@Composable
fun RetroDeckButtonGlyph(
    button: String,
    label: String,
    isAccent: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val isWide = button.length > 1
    val rowModifier =
        if (onClick != null) {
            modifier.clickable(onClick = onClick)
        } else {
            modifier
        }
    Row(
        modifier = rowModifier.padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .then(
                        if (isWide) {
                            Modifier.height(18.dp).padding(horizontal = 0.dp)
                        } else {
                            Modifier.size(18.dp)
                        },
                    )
                    .background(
                        color = if (isAccent) palette.accent else palette.panelElevated,
                        shape = if (isWide) RoundedCornerShape(5.dp) else CircleShape,
                    )
                    .border(
                        width = 1.dp,
                        color = if (isAccent) palette.accentDeep else palette.border,
                        shape = if (isWide) RoundedCornerShape(5.dp) else CircleShape,
                    )
                    .padding(horizontal = if (isWide) 5.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = button,
                color = if (isAccent) palette.onAccent else palette.textPrimary,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** Section header with retro geometric accent bar. */
@Composable
fun RetroDeckSectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .width(4.dp)
                        .height(14.dp)
                        .background(
                            Brush.verticalGradient(listOf(palette.accent, palette.accentDeep)),
                            RoundedCornerShape(2.dp),
                        ),
            )
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp,
            )
        }
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                color = palette.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Brief, silky-smooth original RetroDeck OS boot splash (~1.1s), skippable on tap. */
@Composable
fun RetroDeckBootSplash(
    visible: Boolean,
    onFinished: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val scale = remember { Animatable(0.78f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.BOOT)
            alpha.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
            scale.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 360f))
            delay(560L)
            onFinished()
        }
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(tween(240)),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom)))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onFinished,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                    Modifier.graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                        this.alpha = alpha.value
                    },
            ) {
                RetroDeckLogo(size = 76.dp)
                Spacer(modifier = Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "RetroDeck",
                        color = palette.textPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.2.sp,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier =
                            Modifier
                                .offset(y = (-1).dp)
                                .background(palette.accent, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "OS",
                            color = palette.onAccent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "PORTABLE SYSTEM  •  ${palette.id.year}",
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp,
                )
            }
        }
    }
}
