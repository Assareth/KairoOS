/*
 * RetroDeckTheme.kt
 *
 * Kairo OS Design System — deep ocean-blue/teal glass tokens, Glacier Slate AMOLED,
 * motion timings, and persistent frontend preferences (enum IDs preserved).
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

/** The three official Kairo OS themes (enum IDs preserved for persisted preferences). */
enum class RetroDeckThemeId(
    val title: String,
    val year: String,
    val subtitle: String,
    val isLight: Boolean,
) {
    ICE_BLUE_2004(
        title = "Kairo Ocean",
        year = "2026",
        subtitle = "Blu oceano profondo, vetro sottile e accenti ciano glaciale",
        isLight = false,
    ),
    ATOMIC_PURPLE_1999(
        title = "Abyssal Indigo",
        year = "2026",
        subtitle = "Indaco notturno traslucido con riflessi azzurro-ghiaccio",
        isLight = false,
    ),
    CLASSIC_POCKET_1989(
        title = "Glacier Slate",
        year = "AMOLED",
        subtitle = "Base nero puro AMOLED con superfici in vetro e accenti ciano",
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

/** Default Kairo OS theme: rich deep ocean blue/teal surfaces, white ink, glacial cyan glass. */
val IceBlue2004Palette =
    RetroDeckPalette(
        id = RetroDeckThemeId.ICE_BLUE_2004,
        bgTop = Color(0xFF061522),
        bgBottom = Color(0xFF0C2B3F),
        bgStripe = Color(0xFF10354D),
        shellSurface = Color(0xCC071A2A),
        panel = Color(0xA60B2336),
        panelElevated = Color(0xC411354F),
        bevelHighlight = Color(0x47C6EBFF),
        bevelShadow = Color(0x66020A12),
        border = Color(0x3DB2E2FF),
        statusBarBg = Color(0x88071B2C),
        navStripBg = Color(0x00000000),
        navActiveBg = Color(0xFF56CFF5),
        accent = Color(0xFF56CFF5),
        accentDeep = Color(0xFF1E7BA6),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0x3D56CFF5),
        focusRing = Color(0xFFC4F2FF),
        focusGlow = Color(0x4D56CFF5),
        textPrimary = Color(0xFFF5FAFF),
        textSecondary = Color(0xFFBCD4E4),
        textMuted = Color(0xFF88A9BE),
        badgeBg = Color(0x52123A54),
        badgeText = Color(0xFFD6F2FF),
        gold = Color(0xFFF0C45A),
        success = Color(0xFF4FE0A0),
        warning = Color(0xFFF4B65E),
        error = Color(0xFFFF7A85),
    )

/** Alternate deep midnight-indigo glass theme with cool sky-blue highlights. */
val AtomicPurple1999Palette =
    RetroDeckPalette(
        id = RetroDeckThemeId.ATOMIC_PURPLE_1999,
        bgTop = Color(0xFF070F20),
        bgBottom = Color(0xFF132240),
        bgStripe = Color(0xFF1A2D52),
        shellSurface = Color(0xCC091326),
        panel = Color(0xA60D1A33),
        panelElevated = Color(0xC416294C),
        bevelHighlight = Color(0x45C5D8FF),
        bevelShadow = Color(0x6603060F),
        border = Color(0x3DAEC9FF),
        statusBarBg = Color(0x88091326),
        navStripBg = Color(0x00000000),
        navActiveBg = Color(0xFF7CB4FF),
        accent = Color(0xFF7CB4FF),
        accentDeep = Color(0xFF2F5FA8),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0x3D7CB4FF),
        focusRing = Color(0xFFD4E6FF),
        focusGlow = Color(0x4D7CB4FF),
        textPrimary = Color(0xFFF5F8FF),
        textSecondary = Color(0xFFBECAE0),
        textMuted = Color(0xFF8899BA),
        badgeBg = Color(0x521A2F57),
        badgeText = Color(0xFFD8E6FF),
        gold = Color(0xFFF0C45A),
        success = Color(0xFF4FE0A0),
        warning = Color(0xFFF4B65E),
        error = Color(0xFFFF7A85),
    )

/** Dark AMOLED theme: pure black base, deep ocean-slate glass panels, glacial cyan accent. */
val ClassicPocket1989Palette =
    RetroDeckPalette(
        id = RetroDeckThemeId.CLASSIC_POCKET_1989,
        bgTop = Color(0xFF000000),
        bgBottom = Color(0xFF000000),
        bgStripe = Color(0xFF08121B),
        shellSurface = Color(0xCC050B11),
        panel = Color(0xB807111A),
        panelElevated = Color(0xCC0E1E2B),
        bevelHighlight = Color(0x3FAEDFFF),
        bevelShadow = Color(0x80000000),
        border = Color(0x339CD4F2),
        statusBarBg = Color(0x99000000),
        navStripBg = Color(0x00000000),
        navActiveBg = Color(0xFF4FD8F5),
        accent = Color(0xFF4FD8F5),
        accentDeep = Color(0xFF1D89A8),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0x384FD8F5),
        focusRing = Color(0xFFE0F8FF),
        focusGlow = Color(0x454FD8F5),
        textPrimary = Color(0xFFF4FAFF),
        textSecondary = Color(0xFFAEC7D9),
        textMuted = Color(0xFF7794AA),
        badgeBg = Color(0x660B2331),
        badgeText = Color(0xFFBEEFFF),
        gold = Color(0xFFEEC155),
        success = Color(0xFF4FE0A0),
        warning = Color(0xFFF4B65E),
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
            outlineVariant = palette.bevelShadow,
            error = palette.error,
        )
    } else {
        darkColorScheme(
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
            outlineVariant = palette.bevelHighlight,
            error = palette.error,
        )
    }

/** Centralized motion timings and focus scale for Kairo OS transitions. */
object RetroDeckMotion {
    const val FocusMs = 150
    const val ArtMs = 420
    const val SectionMs = 240
    const val PanelMs = 260
    const val FocusScale = 1.06f
}

object RetroDeckTokens {
    val RadiusSmall = 8.dp
    val RadiusMedium = 14.dp
    val RadiusLarge = 20.dp
    val RadiusPill = 999.dp
    val ChamferSmall = 10.dp
    val ChamferMedium = 14.dp
    val BorderWidth = 1.dp
    val FocusBorderWidth = 1.5.dp
    val SpaceXS = 4.dp
    val SpaceSM = 8.dp
    val SpaceMD = 12.dp
    val SpaceLG = 16.dp
    val SpaceXL = 20.dp
    val TopBarHeight = 56.dp
    val NavBarHeight = 44.dp
    val HintBarHeight = 64.dp
}

val LocalRetroDeckPalette = staticCompositionLocalOf { IceBlue2004Palette }

object RetroDeckTheme {
    val palette: RetroDeckPalette
        @Composable
        get() = LocalRetroDeckPalette.current
}

/** Persistent preferences for Kairo OS frontend customization. */
object RetroDeckPreferences {
    private const val KEY_THEME = "retrodeck_theme_id"
    private const val KEY_UI_SFX = "retrodeck_ui_sfx_enabled"
    private const val KEY_BOOT_ANIM = "retrodeck_boot_animation_enabled"
    private const val KEY_GLYPH_STYLE = "retrodeck_glyph_style"
    private const val KEY_IMMERSIVE_LAUNCHER = "retrodeck_immersive_launcher"
    private const val KEY_HINT_BAR = "retrodeck_show_hint_bar"
    private const val KEY_LIGHT_MODE = "retrodeck_light_mode_enabled"

    val currentTheme = mutableStateOf(RetroDeckThemeId.ICE_BLUE_2004)
    val uiSfxEnabled = mutableStateOf(true)
    val bootAnimationEnabled = mutableStateOf(true)
    val glyphStyle = mutableStateOf(RetroDeckGlyphStyle.AUTO)
    val immersiveLauncher = mutableStateOf(true)
    val showHintBar = mutableStateOf(true)

    /** Lightweight graphics mode ("Grafica leggera"): skips animations & home backdrop. Distinct from light theme. */
    val lightModeEnabled = mutableStateOf(false)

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
        lightModeEnabled.value = prefs.getBoolean(KEY_LIGHT_MODE, false)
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

    fun setLightModeEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        lightModeEnabled.value = enabled
        SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
            .edit().putBoolean(KEY_LIGHT_MODE, enabled).apply()
    }
}
