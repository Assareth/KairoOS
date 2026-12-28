/*
 * RetroDeckTheme.kt
 *
 * RetroDeck OS Design System — centralized tokens, palettes, and theme manager.
 * Built as a fork of Arcadune (GPLv3).
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

/** The three official RetroDeck OS console themes. */
enum class RetroDeckThemeId(
    val title: String,
    val year: String,
    val subtitle: String,
    val isLight: Boolean,
) {
    ICE_BLUE_2004(
        title = "Ice Blue",
        year = "2004",
        subtitle = "Azzurro ghiaccio, argento e bianco perla ispirati alle portatili Y2K",
        isLight = true,
    ),
    ATOMIC_PURPLE_1999(
        title = "Atomic Purple",
        year = "1999",
        subtitle = "Scocca viola traslucida, riflessi lavanda e nostalgia di fine millennio",
        isLight = false,
    ),
    CLASSIC_POCKET_1989(
        title = "Classic Pocket",
        year = "1989",
        subtitle = "Display LCD verde oliva, cornice grigia calda e contrasto classico",
        isLight = true,
    ),
}

/** Button glyph style for dynamic controller hints. */
enum class RetroDeckGlyphStyle(val label: String) {
    AUTO("Automatico"),
    NINTENDO("Nintendo (A/B destra-sotto)"),
    XBOX("Xbox / HID (A sotto, B destra)"),
}

@Immutable
data class RetroDeckPalette(
    val id: RetroDeckThemeId,
    val bgTop: Color,
    val bgBottom: Color,
    val bgStripe: Color,
    val shellSurface: Color,
    val panel: Color,
    val panelElevated: Color,
    val bevelHighlight: Color,
    val bevelShadow: Color,
    val border: Color,
    val statusBarBg: Color,
    val navStripBg: Color,
    val navActiveBg: Color,
    val accent: Color,
    val accentDeep: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val focusRing: Color,
    val focusGlow: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val badgeBg: Color,
    val badgeText: Color,
    val gold: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
)

val IceBlue2004Palette =
    RetroDeckPalette(
        id = RetroDeckThemeId.ICE_BLUE_2004,
        bgTop = Color(0xFFE6F1FA),
        bgBottom = Color(0xFFC5D8EC),
        bgStripe = Color(0x14336699),
        shellSurface = Color(0xFFF3F7FB),
        panel = Color(0xF5F7FAFE),
        panelElevated = Color(0xFFFFFFFF),
        bevelHighlight = Color(0xFFFFFFFF),
        bevelShadow = Color(0xFF9EB3C8),
        border = Color(0xFFB3C7DC),
        statusBarBg = Color(0xF0DCE8F5),
        navStripBg = Color(0xEED5E3F2),
        navActiveBg = Color(0xFF2874C5),
        accent = Color(0xFF2671C2),
        accentDeep = Color(0xFF184E8A),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFDAE9F8),
        focusRing = Color(0xFF0E68D0),
        focusGlow = Color(0x401A7EF0),
        textPrimary = Color(0xFF15263A),
        textSecondary = Color(0xFF3E556E),
        textMuted = Color(0xFF677E97),
        badgeBg = Color(0xFFE0ECF8),
        badgeText = Color(0xFF1A4E85),
        gold = Color(0xFFC98A00),
        success = Color(0xFF1E8449),
        warning = Color(0xFFB7791F),
        error = Color(0xFFC0392B),
    )

val AtomicPurple1999Palette =
    RetroDeckPalette(
        id = RetroDeckThemeId.ATOMIC_PURPLE_1999,
        bgTop = Color(0xFF241B3E),
        bgBottom = Color(0xFF140E26),
        bgStripe = Color(0x18B69DFF),
        shellSurface = Color(0xFF2A2047),
        panel = Color(0xDC322654),
        panelElevated = Color(0xF03E3066),
        bevelHighlight = Color(0x66C7B3FF),
        bevelShadow = Color(0xFF120B24),
        border = Color(0xFF5A488C),
        statusBarBg = Color(0xEE1D1434),
        navStripBg = Color(0xE823193D),
        navActiveBg = Color(0xFF9C78F5),
        accent = Color(0xFFB394FF),
        accentDeep = Color(0xFF6C4BC4),
        onAccent = Color(0xFF180D33),
        accentSoft = Color(0xFF42326E),
        focusRing = Color(0xFFD6C2FF),
        focusGlow = Color(0x45B394FF),
        textPrimary = Color(0xFFF3EEFF),
        textSecondary = Color(0xFFC8BBE8),
        textMuted = Color(0xFF9485BA),
        badgeBg = Color(0xFF443470),
        badgeText = Color(0xFFE1D5FF),
        gold = Color(0xFFF0C05A),
        success = Color(0xFF65D6A0),
        warning = Color(0xFFF2B866),
        error = Color(0xFFFF7A85),
    )

val ClassicPocket1989Palette =
    RetroDeckPalette(
        id = RetroDeckThemeId.CLASSIC_POCKET_1989,
        bgTop = Color(0xFFD2D0C5),
        bgBottom = Color(0xFFB9B7AA),
        bgStripe = Color(0x12304020),
        shellSurface = Color(0xFFCFD2C0),
        panel = Color(0xFFBBC7A0),
        panelElevated = Color(0xFFCBD6B2),
        bevelHighlight = Color(0xFFE4E6D9),
        bevelShadow = Color(0xFF6E7758),
        border = Color(0xFF7D8569),
        statusBarBg = Color(0xFF8B9A6D),
        navStripBg = Color(0xFFA7B48B),
        navActiveBg = Color(0xFF334424),
        accent = Color(0xFF2F4520),
        accentDeep = Color(0xFF1C2C12),
        onAccent = Color(0xFFE6EED4),
        accentSoft = Color(0xFFA5B588),
        focusRing = Color(0xFF1F3014),
        focusGlow = Color(0x382F4520),
        textPrimary = Color(0xFF1E2B15),
        textSecondary = Color(0xFF37472B),
        textMuted = Color(0xFF536345),
        badgeBg = Color(0xFF9AA87D),
        badgeText = Color(0xFF1B2812),
        gold = Color(0xFF6A5810),
        success = Color(0xFF2B5924),
        warning = Color(0xFF725112),
        error = Color(0xFF7A2622),
    )

fun paletteFor(id: RetroDeckThemeId): RetroDeckPalette =
    when (id) {
        RetroDeckThemeId.ICE_BLUE_2004 -> IceBlue2004Palette
        RetroDeckThemeId.ATOMIC_PURPLE_1999 -> AtomicPurple1999Palette
        RetroDeckThemeId.CLASSIC_POCKET_1989 -> ClassicPocket1989Palette
    }

fun materialColorSchemeFor(palette: RetroDeckPalette): ColorScheme =
    if (palette.id.isLight) {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accentDeep,
            onSecondary = palette.onAccent,
            secondaryContainer = palette.badgeBg,
            onSecondaryContainer = palette.badgeText,
            background = palette.bgTop,
            onBackground = palette.textPrimary,
            surface = palette.panel,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.panelElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            outlineVariant = palette.bevelShadow.copy(alpha = 0.45f),
            error = palette.error,
        )
    } else {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accentDeep,
            onSecondary = palette.textPrimary,
            secondaryContainer = palette.badgeBg,
            onSecondaryContainer = palette.badgeText,
            background = palette.bgTop,
            onBackground = palette.textPrimary,
            surface = palette.panel,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.panelElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            outlineVariant = palette.bevelShadow.copy(alpha = 0.6f),
            error = palette.error,
        )
    }

object RetroDeckTokens {
    val RadiusSmall = 8.dp
    val RadiusMedium = 12.dp
    val RadiusLarge = 16.dp
    val RadiusPill = 999.dp
    val BorderWidth = 1.dp
    val FocusBorderWidth = 2.5.dp
    val SpaceXS = 4.dp
    val SpaceSM = 8.dp
    val SpaceMD = 12.dp
    val SpaceLG = 16.dp
    val SpaceXL = 20.dp
    val TopBarHeight = 46.dp
    val NavBarHeight = 44.dp
    val HintBarHeight = 34.dp
}

val LocalRetroDeckPalette = staticCompositionLocalOf { IceBlue2004Palette }

object RetroDeckTheme {
    val palette: RetroDeckPalette
        @Composable
        get() = LocalRetroDeckPalette.current
}

/** Persistent preferences for RetroDeck OS frontend customization. */
object RetroDeckPreferences {
    private const val KEY_THEME = "retrodeck_theme_id"
    private const val KEY_UI_SFX = "retrodeck_ui_sfx_enabled"
    private const val KEY_BOOT_ANIM = "retrodeck_boot_animation_enabled"
    private const val KEY_GLYPH_STYLE = "retrodeck_glyph_style"
    private const val KEY_IMMERSIVE_LAUNCHER = "retrodeck_immersive_launcher"
    private const val KEY_HINT_BAR = "retrodeck_show_hint_bar"

    val currentTheme = mutableStateOf(RetroDeckThemeId.ICE_BLUE_2004)
    val uiSfxEnabled = mutableStateOf(true)
    val bootAnimationEnabled = mutableStateOf(true)
    val glyphStyle = mutableStateOf(RetroDeckGlyphStyle.AUTO)
    val immersiveLauncher = mutableStateOf(true)
    val showHintBar = mutableStateOf(true)

    @Volatile
    private var loaded = false

    fun load(context: Context) {
        val prefs = SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
        val themeName = prefs.getString(KEY_THEME, null)
        currentTheme.value =
            RetroDeckThemeId.entries.firstOrNull { it.name == themeName }
                ?: RetroDeckThemeId.ICE_BLUE_2004
        uiSfxEnabled.value = prefs.getBoolean(KEY_UI_SFX, true)
        bootAnimationEnabled.value = prefs.getBoolean(KEY_BOOT_ANIM, true)
        val glyphName = prefs.getString(KEY_GLYPH_STYLE, null)
        glyphStyle.value =
            RetroDeckGlyphStyle.entries.firstOrNull { it.name == glyphName }
                ?: RetroDeckGlyphStyle.AUTO
        immersiveLauncher.value = prefs.getBoolean(KEY_IMMERSIVE_LAUNCHER, true)
        showHintBar.value = prefs.getBoolean(KEY_HINT_BAR, true)
        loaded = true
    }

    fun ensureLoaded(context: Context) {
        if (!loaded) load(context)
    }

    fun setTheme(
        context: Context,
        theme: RetroDeckThemeId,
    ) {
        currentTheme.value = theme
        SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
            .edit().putString(KEY_THEME, theme.name).apply()
    }

    fun setUiSfxEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        uiSfxEnabled.value = enabled
        SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
            .edit().putBoolean(KEY_UI_SFX, enabled).apply()
    }

    fun setBootAnimationEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        bootAnimationEnabled.value = enabled
        SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
            .edit().putBoolean(KEY_BOOT_ANIM, enabled).apply()
    }

    fun setGlyphStyle(
        context: Context,
        style: RetroDeckGlyphStyle,
    ) {
        glyphStyle.value = style
        SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
            .edit().putString(KEY_GLYPH_STYLE, style.name).apply()
    }

    fun setImmersiveLauncher(
        context: Context,
        enabled: Boolean,
    ) {
        immersiveLauncher.value = enabled
        SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
            .edit().putBoolean(KEY_IMMERSIVE_LAUNCHER, enabled).apply()
    }

    fun setShowHintBar(
        context: Context,
        enabled: Boolean,
    ) {
        showHintBar.value = enabled
        SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
            .edit().putBoolean(KEY_HINT_BAR, enabled).apply()
    }
}
