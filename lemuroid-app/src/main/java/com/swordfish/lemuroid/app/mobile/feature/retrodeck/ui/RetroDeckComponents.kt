/*
 * RetroDeckComponents.kt
 *
 * Kairo OS UI primitives:
 * - Transparent-by-default background container (optional deep ocean backdrop)
 * - Subtle liquid-glass panels, pill buttons, badges, keycap glyphs, and section headers
 * - Original Kairo line gamepad logo & wordmark
 * - Deep ocean boot splash honoring RetroDeckPreferences.lightModeEnabled
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Root container for Kairo OS screens.
 * Transparent by default so a parent-supplied atmosphere backdrop shines through cleanly;
 * pass [drawBackdrop] = true when used standalone without an external backdrop.
 */
@Composable
fun RetroDeckBackground(
    modifier: Modifier = Modifier,
    drawBackdrop: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val lightMode by RetroDeckPreferences.lightModeEnabled

    val backgroundModifier =
        when {
            !drawBackdrop -> Modifier
            lightMode || palette.id == RetroDeckThemeId.CLASSIC_POCKET_1989 ->
                Modifier.background(palette.bgTop)
            else ->
                Modifier.background(
                    Brush.verticalGradient(colors = listOf(palette.bgTop, palette.bgBottom)),
                )
        }

    Box(modifier = modifier.fillMaxSize().then(backgroundModifier)) {
        content()
    }
}

/** Translucent Kairo OS glass panel with thin edge highlight and selective focus glow. */
@Composable
fun RetroDeckBevelPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = RetroDeckTokens.RadiusMedium,
    elevated: Boolean = false,
    focused: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(cornerRadius)

    val extraTint =
        if (elevated && !focused && !lightMode) {
            Modifier.background(Color.White.copy(alpha = 0.04f), shape)
        } else {
            Modifier
        }

    Column(
        modifier =
            modifier
                .kairoGlass(active = focused, radius = cornerRadius)
                .then(extraTint)
                .then(
                    if (focused && lightMode) {
                        Modifier.border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, shape)
                    } else {
                        Modifier
                    },
                ),
        content = content,
    )
}

/** Tactile Kairo OS pill button: luminous cyan glass when primary, subtle dark glass otherwise. */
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
    val accent = LocalKairoAccent.current
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    val scaleState =
        animateFloatAsState(
            targetValue =
                when {
                    lightMode || !enabled -> 1f
                    pressed -> 0.97f
                    focused -> RetroDeckMotion.FocusScale
                    else -> 1f
                },
            animationSpec = tween(RetroDeckMotion.FocusMs),
            label = "kairoButtonScale",
        )

    val shape = RoundedCornerShape(KairoGlass.PillRadius)
    val fgColor =
        when {
            !enabled -> palette.textMuted
            primary -> Color.White
            focused -> Color.White
            else -> palette.textPrimary
        }

    val surfaceModifier =
        when {
            !enabled ->
                Modifier
                    .clip(shape)
                    .background(palette.shellSurface.copy(alpha = 0.45f), shape)
                    .border(RetroDeckTokens.BorderWidth, palette.border.copy(alpha = 0.5f), shape)
            primary && lightMode ->
                Modifier
                    .clip(shape)
                    .background(if (pressed) palette.accentDeep else accent, shape)
                    .border(
                        width = if (focused) RetroDeckTokens.FocusBorderWidth else RetroDeckTokens.BorderWidth,
                        color = if (focused) palette.focusRing else palette.accentDeep,
                        shape = shape,
                    )
            primary ->
                Modifier
                    .kairoGlass(active = true, radius = KairoGlass.PillRadius)
                    .then(
                        if (focused) {
                            Modifier.border(RetroDeckTokens.FocusBorderWidth, Color.White, shape)
                        } else {
                            Modifier
                        },
                    )
            else ->
                Modifier
                    .kairoGlass(active = focused, radius = KairoGlass.PillRadius)
                    .then(
                        if (focused) {
                            Modifier.border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, shape)
                        } else {
                            Modifier
                        },
                    )
        }

    val alpha = if (!enabled) 0.62f else if (pressed && !lightMode) 0.92f else 1f

    Row(
        modifier =
            modifier
                .height(height)
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                    this.alpha = alpha
                }
                .then(surfaceModifier)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                ) {
                    RetroDeckSoundEffects.play(sfx)
                    onClick()
                }
                .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = fgColor,
            fontSize = 12.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            letterSpacing = 0.2.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Original Kairo OS line gamepad emblem matching the Android launcher & splash vectors 1:1.
 * Drawn in a normalized 108x108 coordinate space: rounded ergonomic controller silhouette,
 * subtle cyan inner sheen, crisp + D-pad, and two diagonal action dots.
 */
@Composable
fun RetroDeckLogo(
    size: Dp = 24.dp,
    modifier: Modifier = Modifier,
    forceDarkSurface: Boolean = false,
) {
    val palette = if (forceDarkSurface) ClassicPocket1989Palette else RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val ink = if (forceDarkSurface) Color.White else palette.textPrimary

    Canvas(modifier = modifier.size(size)) {
        val sx = this.size.width / 108f
        val sy = this.size.height / 108f
        val s = minOf(sx, sy)
        val dx = (this.size.width - 108f * s) / 2f
        val dy = (this.size.height - 108f * s) / 2f
        val bodyStroke = 5.4f * s
        val dpadStroke = 4.6f * s

        scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
            val ox = dx / s
            val oy = dy / s

            // Slightly enlarge around center (54,54) so small header icons feel full and crisp.
            scale(scaleX = 1.62f, scaleY = 1.62f, pivot = Offset(54f + ox, 55.5f + oy)) {
                val body =
                    Path().apply {
                        moveTo(42f + ox, 41f + oy)
                        lineTo(66f + ox, 41f + oy)
                        cubicTo(74f + ox, 41f + oy, 80f + ox, 47f + oy, 81f + ox, 56f + oy)
                        cubicTo(82f + ox, 63f + oy, 79f + ox, 69f + oy, 74f + ox, 70f + oy)
                        cubicTo(69f + ox, 71f + oy, 65f + ox, 67f + oy, 62f + ox, 62f + oy)
                        cubicTo(60f + ox, 59.5f + oy, 48f + ox, 59.5f + oy, 46f + ox, 62f + oy)
                        cubicTo(43f + ox, 67f + oy, 39f + ox, 71f + oy, 34f + ox, 70f + oy)
                        cubicTo(29f + ox, 69f + oy, 26f + ox, 63f + oy, 27f + ox, 56f + oy)
                        cubicTo(28f + ox, 47f + oy, 34f + ox, 41f + oy, 42f + ox, 41f + oy)
                        close()
                    }

                if (!lightMode) {
                    // Soft cyan inner glass glow inside the gamepad body.
                    drawPath(
                        path = body,
                        brush =
                            Brush.verticalGradient(
                                colors = listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.08f)),
                                startY = 41f + oy,
                                endY = 70f + oy,
                            ),
                    )
                    // Subtle outer halo stroke.
                    drawPath(
                        path = body,
                        color = accent.copy(alpha = 0.32f),
                        style = Stroke(width = (bodyStroke / s) * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                // Crisp primary white line silhouette.
                drawPath(
                    path = body,
                    color = ink,
                    style = Stroke(width = 3.1f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )

                // Left + D-pad.
                val padCx = 40.5f + ox
                val padCy = 52.0f + oy
                val arm = 3.8f
                val dpadW = (dpadStroke / s) * 0.56f
                drawLine(
                    color = ink,
                    start = Offset(padCx - arm, padCy),
                    end = Offset(padCx + arm, padCy),
                    strokeWidth = dpadW.coerceIn(2.2f, 3.0f),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = ink,
                    start = Offset(padCx, padCy - arm),
                    end = Offset(padCx, padCy + arm),
                    strokeWidth = dpadW.coerceIn(2.2f, 3.0f),
                    cap = StrokeCap.Round,
                )

                // Right action dots (2 clean minimal circles).
                drawCircle(
                    color = ink,
                    radius = 2.0f,
                    center = Offset(69.5f + ox, 50.0f + oy),
                )
                drawCircle(
                    color = ink,
                    radius = 2.0f,
                    center = Offset(64.8f + ox, 54.4f + oy),
                )
            }
        }
    }
}

/** Original Kairo OS header/splash lockup: line gamepad logo + KAIRO OS wordmark. */
@Composable
fun KairoWordmark(
    modifier: Modifier = Modifier,
    showSubtitle: Boolean = true,
    compact: Boolean = false,
    logoSize: Dp = 26.dp,
) {
    val palette = RetroDeckTheme.palette
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp),
    ) {
        RetroDeckLogo(size = logoSize)
        Column(verticalArrangement = Arrangement.Center) {
            Text(
                text =
                    buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            ),
                        ) {
                            append("KAIRO")
                        }
                        withStyle(
                            SpanStyle(
                                fontWeight = FontWeight.Light,
                                color = palette.textSecondary,
                            ),
                        ) {
                            append(" OS")
                        }
                    },
                fontSize = if (compact) 14.5.sp else 17.sp,
                letterSpacing = if (compact) 1.6.sp else 2.2.sp,
                maxLines = 1,
            )
            if (showSubtitle) {
                Text(
                    text = "GAMING HANDHELD",
                    color = palette.textMuted,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.9.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Translucent rounded Kairo glass platform tag. */
@Composable
fun RetroDeckPlatformBadge(
    text: String,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(KairoGlass.PillRadius)
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(palette.badgeBg, shape)
                .border(RetroDeckTokens.BorderWidth, palette.border, shape)
                .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            color = palette.badgeText,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
        )
    }
}

/** Translucent rounded controller keycap hint with clear focus ring when interactive. */
@Composable
fun RetroDeckButtonGlyph(
    button: String,
    label: String,
    isAccent: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    forceDarkSurface: Boolean = false,
    badgeColor: Color? = null,
    badgeTextColor: Color? = null,
    focusable: Boolean = true,
) {
    val palette = if (forceDarkSurface) ClassicPocket1989Palette else RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val isWide = button.length > 1
    val keyShape = RoundedCornerShape(6.dp)
    val rowShape = RoundedCornerShape(KairoGlass.PillRadius)

    val keyBg =
        badgeColor
            ?: if (isAccent) lerp(palette.accentDeep, accent, 0.55f) else palette.panelElevated
    val keyFg =
        badgeTextColor
            ?: if (isAccent) Color.White else palette.textPrimary
    val keyBorder =
        when {
            focusable && focused -> palette.focusRing
            badgeColor != null -> badgeColor
            isAccent -> accent.copy(alpha = 0.85f)
            else -> palette.border
        }

    val rowModifier =
        if (onClick != null) {
            modifier
                .clip(rowShape)
                .then(
                    if (focusable && focused) {
                        Modifier.border(1.5.dp, palette.focusRing, rowShape)
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (focusable) {
                        Modifier
                    } else {
                        Modifier.focusProperties { canFocus = false }
                    },
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 5.dp, vertical = 2.dp)
        } else {
            modifier
        }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .then(if (isWide) Modifier.height(18.dp) else Modifier.size(18.dp))
                    .clip(keyShape)
                    .background(keyBg, keyShape)
                    .border(RetroDeckTokens.BorderWidth, keyBorder, keyShape)
                    .padding(horizontal = if (isWide) 5.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = button,
                color = keyFg,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
            maxLines = 1,
        )
    }
}

/** Clean Kairo OS section header with glowing vertical cyan accent pill. */
@Composable
fun RetroDeckSectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    Row(
        modifier = modifier.fillMaxWidth(),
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
                        .height(15.dp)
                        .clip(RoundedCornerShape(KairoGlass.PillRadius))
                        .background(accent),
            )
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!trailing.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailing,
                color = palette.textMuted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Kairo OS deep ocean boot splash displaying the line gamepad emblem and wordmark. */
@Composable
fun RetroDeckBootSplash(
    visible: Boolean,
    onFinished: () -> Unit,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val lightMode by RetroDeckPreferences.lightModeEnabled
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(visible, lightMode) {
        if (!visible) return@LaunchedEffect
        if (lightMode) {
            onFinished()
            return@LaunchedEffect
        }
        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.BOOT)
        alpha.animateTo(1f, tween(RetroDeckMotion.ArtMs))
        delay(420L)
        onFinished()
    }

    if (lightMode) return

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(tween(RetroDeckMotion.SectionMs)),
    ) {
        val bgBrush =
            if (palette.id == RetroDeckThemeId.CLASSIC_POCKET_1989) {
                Brush.verticalGradient(colors = listOf(Color.Black, Color.Black))
            } else {
                Brush.verticalGradient(
                    colors = listOf(palette.bgTop, KairoGlass.BackdropMid, palette.bgBottom),
                )
            }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(bgBrush)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onFinished,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer { this.alpha = alpha.value },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(132.dp)) {
                        drawCircle(
                            brush =
                                Brush.radialGradient(
                                    colors =
                                        listOf(
                                            accent.copy(alpha = 0.24f),
                                            accent.copy(alpha = 0.05f),
                                            Color.Transparent,
                                        ),
                                ),
                        )
                    }
                    RetroDeckLogo(size = 72.dp)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text =
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = palette.textPrimary)) {
                                append("KAIRO")
                            }
                            withStyle(SpanStyle(fontWeight = FontWeight.Light, color = palette.textSecondary)) {
                                append(" OS")
                            }
                        },
                    fontSize = 28.sp,
                    letterSpacing = 4.2.sp,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier =
                        Modifier
                            .width(96.dp)
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors =
                                        listOf(
                                            Color.Transparent,
                                            accent.copy(alpha = 0.85f),
                                            Color.Transparent,
                                        ),
                                ),
                            ),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "GAMING HANDHELD",
                    color = palette.textMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 3.2.sp,
                    maxLines = 1,
                )
            }
        }
    }
}
