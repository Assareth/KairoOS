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

/** The three refined RetroDeck OS 2006→2026 handheld firmware themes. */
enum class RetroDeckThemeId(
    val title: String,
    val year: String,
    val subtitle: String,
    val isLight: Boolean,
) {
    ICE_BLUE_2004(
        title = "Aero Rail",
        year = "2006",
        subtitle = "Ice blue, bianco perla, argento chiaro e onda satinata ispirata a PSP e DS",
        isLight = true,
    ),
    ATOMIC_PURPLE_1999(
        title = "Pearl Deck",
        year = "2005",
        subtitle = "Bianco perla luminoso, cornice argento e mensola giochi nitida stile DS Lite",
        isLight = true,
    ),
    CLASSIC_POCKET_1989(
        title = "Glacier Slate",
        year = "2006",
        subtitle = "Variante fredda in acciaio blu ardesia con accenti turchesi per gioco serale",
        isLight = false,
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
        bgTop = Color(0xFFE8F3FC),
        bgBottom = Color(0xFFCBE0F2),
        bgStripe = Color(0x3869ACE0),
        shellSurface = Color(0xB8DDEBF8),
        panel = Color(0xC2F4F9FE),
        panelElevated = Color(0xDCEFF6FC),
        bevelHighlight = Color(0xCCFFFFFF),
        bevelShadow = Color(0x6B80A0C0),
        border = Color(0x7588A8C8),
        statusBarBg = Color(0xC8ECF5FD),
        navStripBg = Color(0xBFE1EEFA),
        navActiveBg = Color(0xFF1F78BF),
        accent = Color(0xFF1F78BF),
        accentDeep = Color(0xFF134E82),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0x221F78BF),
        focusRing = Color(0xFF0E7CC2),
        focusGlow = Color(0x4226A6D6),
        textPrimary = Color(0xFF122438),
        textSecondary = Color(0xFF3D5875),
        textMuted = Color(0xFF5E7996),
        badgeBg = Color(0x221F78BF),
        badgeText = Color(0xFF14548B),
        gold = Color(0xFFB57D00),
        success = Color(0xFF1C7C52),
        warning = Color(0xFFB7791F),
        error = Color(0xFFC0392B),
    )

val AtomicPurple1999Palette =
    RetroDeckPalette(
        id = RetroDeckThemeId.ATOMIC_PURPLE_1999,
        bgTop = Color(0xFFF4F8FC),
        bgBottom = Color(0xFFDFECF7),
        bgStripe = Color(0x40C9DDF0),
        shellSurface = Color(0xC4E5EFF8),
        panel = Color(0xE0FFFFFF),
        panelElevated = Color(0xF5FFFFFF),
        bevelHighlight = Color(0xFFFFFFFF),
        bevelShadow = Color(0x75A8BED4),
        border = Color(0xFFB9CDE0),
        statusBarBg = Color(0xE2F4F8FC),
        navStripBg = Color(0xE6E8F1FA),
        navActiveBg = Color(0xFF2876C4),
        accent = Color(0xFF2876C4),
        accentDeep = Color(0xFF1B528C),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0x1F2876C4),
        focusRing = Color(0xFF1973CC),
        focusGlow = Color(0x382891EB),
        textPrimary = Color(0xFF182A3E),
        textSecondary = Color(0xFF4C637C),
        textMuted = Color(0xFF6F869E),
        badgeBg = Color(0x1F2876C4),
        badgeText = Color(0xFF1B528C),
        gold = Color(0xFFB88400),
        success = Color(0xFF1F8256),
        warning = Color(0xFFB7791F),
        error = Color(0xFFC0392B),
    )

val ClassicPocket1989Palette =
    RetroDeckPalette(
        id = RetroDeckThemeId.CLASSIC_POCKET_1989,
        bgTop = Color(0xFF1E2A38),
        bgBottom = Color(0xFF16202C),
        bgStripe = Color(0x2256A0CE),
        shellSurface = Color(0x8A0D141C),
        panel = Color(0xC4243243),
        panelElevated = Color(0xDE2B3C50),
        bevelHighlight = Color(0x38A8D4F0),
        bevelShadow = Color(0x800B1118),
        border = Color(0x4784A8C8),
        statusBarBg = Color(0xD416202C),
        navStripBg = Color(0xC81B2735),
        navActiveBg = Color(0xFF4EAED6),
        accent = Color(0xFF4EAED6),
        accentDeep = Color(0xFF2B779B),
        onAccent = Color(0xFF0B1926),
        accentSoft = Color(0x2E4EAED6),
        focusRing = Color(0xFF6AD0E8),
        focusGlow = Color(0x3D5CD0E8),
        textPrimary = Color(0xFFEBF3FA),
        textSecondary = Color(0xFFB0C4D8),
        textMuted = Color(0xFF7D95AD),
        badgeBg = Color(0x2E4EAED6),
        badgeText = Color(0xFF9EE0F2),
        gold = Color(0xFFE0B450),
        success = Color(0xFF55C794),
        warning = Color(0xFFF2B866),
        error = Color(0xFFFF7A85),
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
