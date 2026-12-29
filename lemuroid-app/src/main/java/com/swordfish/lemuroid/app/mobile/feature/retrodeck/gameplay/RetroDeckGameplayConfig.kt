/*
 * RetroDeckGameplayConfig.kt
 *
 * 3-tier persistent configuration (Global -> Console -> Per-Game) for RetroDeck OS
 * fullscreen gameplay, Nintendo DS Dynamic Dual Screen, controller shortcuts,
 * virtual controls, and Virtual Stylus.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import android.content.Context
import android.content.SharedPreferences
import android.view.KeyEvent
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Fullscreen display scaling modes available on both single-screen and dual-screen consoles. */
@Serializable
enum class RetroDeckScaleMode(
    val key: String,
    val label: String,
    val shortLabel: String,
    val aspectOverrideValue: Float,
) {
    ORIGINAL("original", "Original", "Original", -1f),
    FILL("fill", "Fill", "Fill", -2f),
    STRETCH("stretch", "Stretch", "Stretch", 0f),
    ;

    fun next(): RetroDeckScaleMode =
        when (this) {
            ORIGINAL -> FILL
            FILL -> STRETCH
            STRETCH -> ORIGINAL
        }

    companion object {
        fun fromKey(key: String?): RetroDeckScaleMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: ORIGINAL
    }
}

/** Four hot-swappable Nintendo DS / 3DS Dynamic Dual Screen layouts. */
@Serializable
enum class DsLayoutMode(
    val clickCount: Int,
    val title: String,
    val shortLabel: String,
    val subtitle: String,
) {
    FLOATING_RIGHT(1, "Floating Right", "Float R", "Principale fullscreen + touch in alto a destra"),
    FLOATING_LEFT(2, "Floating Left", "Float L", "Principale fullscreen + touch in alto a sinistra"),
    DUAL_SPLIT(3, "Dual Split", "Split", "Due schermi affiancati orizzontalmente"),
    SCREEN_SWAP(4, "Screen Swap", "Swap", "Touch fullscreen + schermo superiore flottante"),
    ;

    fun next(): DsLayoutMode =
        when (this) {
            FLOATING_RIGHT -> FLOATING_LEFT
            FLOATING_LEFT -> DUAL_SPLIT
            DUAL_SPLIT -> SCREEN_SWAP
            SCREEN_SWAP -> FLOATING_RIGHT
        }

    companion object {
        fun fromClicks(clicks: Int): DsLayoutMode =
            entries.firstOrNull { it.clickCount == clicks } ?: FLOATING_RIGHT
    }
}

/** Corner snap or free placement for the floating secondary screen. */
@Serializable
enum class MiniScreenAnchor(val label: String) {
    TOP_RIGHT("Alto DX"),
    TOP_LEFT("Alto SX"),
    BOTTOM_RIGHT("Basso DX"),
    BOTTOM_LEFT("Basso SX"),
    CUSTOM("Libero"),
}

/** Proportion options for the floating mini-screen. */
@Serializable
enum class MiniScreenAspectMode(val label: String, val ratio: Float) {
    NATIVE_4_3("4:3 (DS)", 4f / 3f),
    SQUARE_1_1("1:1", 1f),
    WIDE_16_10("16:10", 16f / 10f),
    STRETCH_16_9("16:9", 16f / 9f),
}

/** Saved named preset for the DS mini-screen layout & appearance. */
@Serializable
data class DsMiniScreenPreset(
    val name: String,
    val layoutMode: DsLayoutMode,
    val widthFraction: Float,
    val anchor: MiniScreenAnchor,
    val customCenterX: Float,
    val customCenterY: Float,
    val aspectMode: MiniScreenAspectMode,
    val borderOpacity: Float,
    val splitRatio: Float,
)

/** Configuration for the Nintendo DS / 3DS secondary floating screen and split ratio. */
@Serializable
data class DsMiniScreenConfig(
    /** Width of the floating secondary screen as a fraction of display width (0.15..0.50). */
    val widthFraction: Float = DEFAULT_WIDTH_FRACTION,
    /** Explicit corner anchor or CUSTOM after free drag. Null means follow active layout default. */
    val anchor: MiniScreenAnchor? = null,
    /** Free-drag center X in normalized display coordinates (0..1). */
    val customCenterX: Float = 0.83f,
    /** Free-drag center Y in normalized display coordinates (0..1). */
    val customCenterY: Float = 0.24f,
    /** Aspect ratio of the floating mini-screen. */
    val aspectMode: MiniScreenAspectMode = MiniScreenAspectMode.NATIVE_4_3,
    /** Opacity of the hairline border around the mini-screen (0.0..1.0). */
    val borderOpacity: Float = DEFAULT_BORDER_OPACITY,
    /** Horizontal split share for Dual Split mode (left screen fraction, 0.25..0.75). */
    val splitRatio: Float = DEFAULT_SPLIT_RATIO,
    /** User-saved named presets. */
    val presets: List<DsMiniScreenPreset> = emptyList(),
) {
    fun clamped(): DsMiniScreenConfig =
        copy(
            widthFraction = widthFraction.coerceIn(MIN_WIDTH_FRACTION, MAX_WIDTH_FRACTION),
            customCenterX = customCenterX.coerceIn(0.05f, 0.95f),
            customCenterY = customCenterY.coerceIn(0.05f, 0.95f),
            borderOpacity = borderOpacity.coerceIn(0f, 1f),
            splitRatio = splitRatio.coerceIn(MIN_SPLIT_RATIO, MAX_SPLIT_RATIO),
        )

    fun effectiveAnchor(layoutMode: DsLayoutMode): MiniScreenAnchor {
        if (anchor != null) return anchor
        return when (layoutMode) {
            DsLayoutMode.FLOATING_LEFT -> MiniScreenAnchor.TOP_LEFT
            DsLayoutMode.FLOATING_RIGHT -> MiniScreenAnchor.TOP_RIGHT
            DsLayoutMode.SCREEN_SWAP -> MiniScreenAnchor.TOP_RIGHT
            DsLayoutMode.DUAL_SPLIT -> MiniScreenAnchor.TOP_RIGHT
        }
    }

    companion object {
        const val MIN_WIDTH_FRACTION = 0.15f
        const val MAX_WIDTH_FRACTION = 0.50f
        const val DEFAULT_WIDTH_FRACTION = 0.29f
        const val DEFAULT_BORDER_OPACITY = 0.45f
        const val MIN_SPLIT_RATIO = 0.25f
        const val MAX_SPLIT_RATIO = 0.75f
        const val DEFAULT_SPLIT_RATIO = 0.50f

        val BUILT_IN_PRESETS: List<DsMiniScreenPreset> =
            listOf(
                DsMiniScreenPreset(
                    name = "Standard 29%",
                    layoutMode = DsLayoutMode.FLOATING_RIGHT,
                    widthFraction = 0.29f,
                    anchor = MiniScreenAnchor.TOP_RIGHT,
                    customCenterX = 0.83f,
                    customCenterY = 0.24f,
                    aspectMode = MiniScreenAspectMode.NATIVE_4_3,
                    borderOpacity = 0.45f,
                    splitRatio = 0.50f,
                ),
                DsMiniScreenPreset(
                    name = "Compatto 20%",
                    layoutMode = DsLayoutMode.FLOATING_RIGHT,
                    widthFraction = 0.20f,
                    anchor = MiniScreenAnchor.TOP_RIGHT,
                    customCenterX = 0.88f,
                    customCenterY = 0.18f,
                    aspectMode = MiniScreenAspectMode.NATIVE_4_3,
                    borderOpacity = 0.35f,
                    splitRatio = 0.50f,
                ),
                DsMiniScreenPreset(
                    name = "Touch Ampio 40%",
                    layoutMode = DsLayoutMode.FLOATING_RIGHT,
                    widthFraction = 0.40f,
                    anchor = MiniScreenAnchor.BOTTOM_RIGHT,
                    customCenterX = 0.78f,
                    customCenterY = 0.74f,
                    aspectMode = MiniScreenAspectMode.NATIVE_4_3,
                    borderOpacity = 0.55f,
                    splitRatio = 0.50f,
                ),
                DsMiniScreenPreset(
                    name = "Split 60/40",
                    layoutMode = DsLayoutMode.DUAL_SPLIT,
                    widthFraction = 0.29f,
                    anchor = MiniScreenAnchor.TOP_RIGHT,
                    customCenterX = 0.83f,
                    customCenterY = 0.24f,
                    aspectMode = MiniScreenAspectMode.NATIVE_4_3,
                    borderOpacity = 0.30f,
                    splitRatio = 0.60f,
                ),
            )
    }
}

/** Configuration for the multi-click layout switch shortcut and quick menu trigger. */
@Serializable
data class ShortcutTriggerConfig(
    /** Primary single button trigger (default L2 — unused by Nintendo DS games). */
    val triggerKeyCode: Int = DEFAULT_TRIGGER_KEYCODE,
    /** Optional alternative 2-button combo (e.g. SELECT + L1) when a single trigger is not desired. */
    val comboKeyCodes: List<Int> = emptyList(),
    /** Whether to use the combo instead of the single trigger button. */
    val useCombo: Boolean = false,
    /** Time window in ms to accumulate 1..4 rapid clicks. */
    val multiClickWindowMs: Long = DEFAULT_MULTI_CLICK_WINDOW_MS,
    /** Hold threshold in ms for Long Press (Quick Customization Menu). */
    val longPressMs: Long = DEFAULT_LONG_PRESS_MS,
    /** Show a small optional on-screen touch pill to switch DS layouts directly. */
    val showTouchLayoutButton: Boolean = true,
) {
    fun clamped(): ShortcutTriggerConfig =
        copy(
            multiClickWindowMs = multiClickWindowMs.coerceIn(MIN_MULTI_CLICK_MS, MAX_MULTI_CLICK_MS),
            longPressMs = longPressMs.coerceIn(MIN_LONG_PRESS_MS, MAX_LONG_PRESS_MS),
        )

    companion object {
        const val DEFAULT_TRIGGER_KEYCODE = KeyEvent.KEYCODE_BUTTON_L2
        const val DEFAULT_MULTI_CLICK_WINDOW_MS = 320L
        const val DEFAULT_LONG_PRESS_MS = 550L
        const val MIN_MULTI_CLICK_MS = 180L
        const val MAX_MULTI_CLICK_MS = 550L
        const val MIN_LONG_PRESS_MS = 350L
        const val MAX_LONG_PRESS_MS = 1000L
    }
}

/** Virtual Stylus settings for Nintendo DS and Nintendo 3DS. */
@Serializable
data class VirtualStylusConfig(
    val enabled: Boolean = false,
    val sensitivity: Float = DEFAULT_SENSITIVITY,
    val deadZone: Float = DEFAULT_DEAD_ZONE,
    val acceleration: Boolean = true,
    val tapKeyCode: Int = DEFAULT_TAP_KEYCODE,
    val autoHideMs: Long = DEFAULT_AUTO_HIDE_MS,
) {
    fun clamped(): VirtualStylusConfig =
        copy(
            sensitivity = sensitivity.coerceIn(MIN_SENSITIVITY, MAX_SENSITIVITY),
            deadZone = deadZone.coerceIn(MIN_DEAD_ZONE, MAX_DEAD_ZONE),
            autoHideMs = autoHideMs.coerceIn(0L, 15_000L),
        )

    companion object {
        const val DEFAULT_SENSITIVITY = 1.25f
        const val MIN_SENSITIVITY = 0.30f
        const val MAX_SENSITIVITY = 3.00f
        const val DEFAULT_DEAD_ZONE = 0.15f
        const val MIN_DEAD_ZONE = 0.04f
        const val MAX_DEAD_ZONE = 0.40f
        const val DEFAULT_TAP_KEYCODE = KeyEvent.KEYCODE_BUTTON_THUMBR
        const val DEFAULT_AUTO_HIDE_MS = 2500L
    }
}

/** Per-button customization in the translucent fullscreen touch overlay. */
@Serializable
data class VirtualButtonTransform(
    /** Normalized offset from default center X (-0.5..+0.5 of screen width). */
    val offsetX: Float = 0f,
    /** Normalized offset from default center Y (-0.5..+0.5 of screen height). */
    val offsetY: Float = 0f,
    /** Per-button scale multiplier (0.55..1.80). */
    val scale: Float = 1f,
    /** Optional per-button opacity override (null = inherit global opacity). */
    val opacity: Float? = null,
    /** Whether this button is hidden in normal touchscreen mode. */
    val hidden: Boolean = false,
    /** Keep this button visible even when a physical controller is connected. */
    val keepVisibleWithController: Boolean = false,
) {
    fun clamped(): VirtualButtonTransform =
        copy(
            offsetX = offsetX.coerceIn(-0.48f, 0.48f),
            offsetY = offsetY.coerceIn(-0.48f, 0.48f),
            scale = scale.coerceIn(MIN_SCALE, MAX_SCALE),
            opacity = opacity?.coerceIn(MIN_OPACITY, MAX_OPACITY),
        )

    companion object {
        const val MIN_SCALE = 0.55f
        const val MAX_SCALE = 1.80f
        const val MIN_OPACITY = 0.10f
        const val MAX_OPACITY = 0.95f
    }
}

/** Translucent virtual controls configuration (persisted per tier). */
@Serializable
data class VirtualControlsConfig(
    /** Default translucent overlay opacity (33% per spec). */
    val globalOpacity: Float = DEFAULT_GLOBAL_OPACITY,
    val globalScale: Float = 1f,
    val buttons: Map<String, VirtualButtonTransform> = emptyMap(),
    val keepMenuVisibleWithController: Boolean = false,
    val keepLayoutVisibleWithController: Boolean = false,
) {
    fun clamped(): VirtualControlsConfig =
        copy(
            globalOpacity = globalOpacity.coerceIn(VirtualButtonTransform.MIN_OPACITY, VirtualButtonTransform.MAX_OPACITY),
            globalScale = globalScale.coerceIn(0.65f, 1.50f),
            buttons = buttons.mapValues { it.value.clamped() },
        )

    fun transformOf(buttonId: String): VirtualButtonTransform = buttons[buttonId] ?: VirtualButtonTransform()

    fun effectiveOpacity(buttonId: String): Float =
        (buttons[buttonId]?.opacity ?: globalOpacity).coerceIn(
            VirtualButtonTransform.MIN_OPACITY,
            VirtualButtonTransform.MAX_OPACITY,
        )

    fun effectiveScale(buttonId: String): Float =
        (globalScale * (buttons[buttonId]?.scale ?: 1f)).coerceIn(0.50f, 2.0f)

    fun isHidden(buttonId: String): Boolean = buttons[buttonId]?.hidden == true

    fun isKeptWithController(buttonId: String): Boolean =
        when (buttonId) {
            BUTTON_ID_MENU -> keepMenuVisibleWithController || buttons[buttonId]?.keepVisibleWithController == true
            BUTTON_ID_LAYOUT -> keepLayoutVisibleWithController || buttons[buttonId]?.keepVisibleWithController == true
            else -> buttons[buttonId]?.keepVisibleWithController == true
        }

    fun updateButton(
        buttonId: String,
        transform: VirtualButtonTransform,
    ): VirtualControlsConfig = copy(buttons = buttons + (buttonId to transform.clamped()))

    fun resetButton(buttonId: String): VirtualControlsConfig = copy(buttons = buttons - buttonId)

    companion object {
        const val DEFAULT_GLOBAL_OPACITY = 0.33f
        const val BUTTON_ID_MENU = "sys_menu"
        const val BUTTON_ID_LAYOUT = "sys_layout"
    }
}

/** Physical controller hot-plug behavior settings. */
@Serializable
data class ControllerBehaviorConfig(
    val pauseOnDisconnect: Boolean = false,
    val showConnectionBanner: Boolean = true,
)

/** Three persistence tiers: Game > Console > Global. */
enum class PersistenceTier(val label: String) {
    GLOBAL("Globale"),
    CONSOLE("Console"),
    GAME("Singolo Gioco"),
}

/** In-game core performance overlay levels (Steam Deck style). */
@Serializable
enum class PerfOverlayMode(
    val label: String,
    val shortLabel: String,
) {
    OFF("Off", "Off"),
    MINIMAL("Minimal", "Min"),
    STANDARD("Standard", "Std"),
    ADVANCED("Advanced", "Adv"),
    ;

    fun next(): PerfOverlayMode =
        when (this) {
            OFF -> MINIMAL
            MINIMAL -> STANDARD
            STANDARD -> ADVANCED
            ADVANCED -> OFF
        }
}

/** Sparse override stored at one persistence tier (null fields inherit from lower tier). */
@Serializable
data class GameplayConfigOverride(
    val scaleMode: RetroDeckScaleMode? = null,
    val dsLayoutMode: DsLayoutMode? = null,
    val dsMiniScreen: DsMiniScreenConfig? = null,
    val shortcut: ShortcutTriggerConfig? = null,
    val virtualStylus: VirtualStylusConfig? = null,
    val virtualControls: VirtualControlsConfig? = null,
    val controllerBehavior: ControllerBehaviorConfig? = null,
    val perfOverlayMode: PerfOverlayMode? = null,
) {
    val isEmpty: Boolean
        get() =
            scaleMode == null &&
                dsLayoutMode == null &&
                dsMiniScreen == null &&
                shortcut == null &&
                virtualStylus == null &&
                virtualControls == null &&
                controllerBehavior == null &&
                perfOverlayMode == null
}

/** Fully resolved runtime gameplay configuration merged across Global -> Console -> Per-Game. */
@Serializable
data class RetroDeckGameplayConfig(
    val scaleMode: RetroDeckScaleMode = RetroDeckScaleMode.ORIGINAL,
    val dsLayoutMode: DsLayoutMode = DsLayoutMode.FLOATING_RIGHT,
    val dsMiniScreen: DsMiniScreenConfig = DsMiniScreenConfig(),
    val shortcut: ShortcutTriggerConfig = ShortcutTriggerConfig(),
    val virtualStylus: VirtualStylusConfig = VirtualStylusConfig(),
    val virtualControls: VirtualControlsConfig = VirtualControlsConfig(),
    val controllerBehavior: ControllerBehaviorConfig = ControllerBehaviorConfig(),
    val perfOverlayMode: PerfOverlayMode = PerfOverlayMode.OFF,
) {
    companion object {
        fun resolve(
            global: GameplayConfigOverride = GameplayConfigOverride(),
            console: GameplayConfigOverride = GameplayConfigOverride(),
            game: GameplayConfigOverride = GameplayConfigOverride(),
        ): RetroDeckGameplayConfig {
            val defaults = RetroDeckGameplayConfig()
            return RetroDeckGameplayConfig(
                scaleMode = game.scaleMode ?: console.scaleMode ?: global.scaleMode ?: defaults.scaleMode,
                dsLayoutMode = game.dsLayoutMode ?: console.dsLayoutMode ?: global.dsLayoutMode ?: defaults.dsLayoutMode,
                dsMiniScreen = (game.dsMiniScreen ?: console.dsMiniScreen ?: global.dsMiniScreen ?: defaults.dsMiniScreen).clamped(),
                shortcut = (game.shortcut ?: console.shortcut ?: global.shortcut ?: defaults.shortcut).clamped(),
                virtualStylus = (game.virtualStylus ?: console.virtualStylus ?: global.virtualStylus ?: defaults.virtualStylus).clamped(),
                virtualControls = (game.virtualControls ?: console.virtualControls ?: global.virtualControls ?: defaults.virtualControls).clamped(),
                controllerBehavior = game.controllerBehavior ?: console.controllerBehavior ?: global.controllerBehavior ?: defaults.controllerBehavior,
                perfOverlayMode = game.perfOverlayMode ?: console.perfOverlayMode ?: global.perfOverlayMode ?: defaults.perfOverlayMode,
            )
        }
    }
}

/** Minimal key-value storage interface so 3-tier persistence is 100% JVM unit-testable. */
interface KeyValueStorage {
    fun getString(key: String): String?

    fun putString(
        key: String,
        value: String,
    )

    fun putBoolean(
        key: String,
        value: Boolean,
    )

    fun remove(key: String)
}

class SharedPrefsKeyValueStorage(
    private val prefs: SharedPreferences,
) : KeyValueStorage {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(
        key: String,
        value: String,
    ) {
        prefs.edit().putString(key, value).apply()
    }

    override fun putBoolean(
        key: String,
        value: Boolean,
    ) {
        prefs.edit().putBoolean(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

/**
 * Multi-process safe 3-tier persistence store using Arcadune's Harmony SharedPreferences.
 * Resolution order: Per-Game > Per-Console > Global > Built-in Defaults.
 */
class RetroDeckGameplayPrefsStore(
    private val storage: KeyValueStorage,
) {
    constructor(context: Context) : this(
        SharedPrefsKeyValueStorage(SharedPreferencesHelper.getSharedPreferences(context.applicationContext)),
    )

    fun loadTier(
        tier: PersistenceTier,
        systemId: String,
        gameKey: String,
    ): GameplayConfigOverride {
        val raw = storage.getString(keyFor(tier, systemId, gameKey)) ?: return GameplayConfigOverride()
        return runCatching { json.decodeFromString<GameplayConfigOverride>(raw) }
            .getOrElse { GameplayConfigOverride() }
    }

    fun resolve(
        systemId: String,
        gameKey: String,
    ): RetroDeckGameplayConfig {
        val global = loadTier(PersistenceTier.GLOBAL, systemId, gameKey)
        val console = loadTier(PersistenceTier.CONSOLE, systemId, gameKey)
        val game = loadTier(PersistenceTier.GAME, systemId, gameKey)
        return RetroDeckGameplayConfig.resolve(global, console, game)
    }

    fun updateTier(
        tier: PersistenceTier,
        systemId: String,
        gameKey: String,
        transform: (GameplayConfigOverride) -> GameplayConfigOverride,
    ): RetroDeckGameplayConfig {
        val current = loadTier(tier, systemId, gameKey)
        val updated = transform(current)
        val prefKey = keyFor(tier, systemId, gameKey)
        if (updated.isEmpty) {
            storage.remove(prefKey)
        } else {
            storage.putString(prefKey, json.encodeToString(updated))
        }
        // Keep legacy Arcadune per-game screen size key in sync when saving video scale mode per game.
        if (tier == PersistenceTier.GAME && updated.scaleMode != null && gameKey.isNotBlank()) {
            storage.putBoolean(CoreVariablesManager.computeGameSettingsEnabledKey(systemId, gameKey), true)
            storage.putString(
                CoreVariablesManager.computeGameScreenSizeKey(systemId, gameKey),
                updated.scaleMode.key,
            )
        }
        return resolve(systemId, gameKey)
    }

    fun clearTier(
        tier: PersistenceTier,
        systemId: String,
        gameKey: String,
    ): RetroDeckGameplayConfig {
        storage.remove(keyFor(tier, systemId, gameKey))
        return resolve(systemId, gameKey)
    }

    companion object {
        private const val KEY_PREFIX = "retrodeck_gp_v1"

        private val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = false
                coerceInputValues = true
            }

        fun keyFor(
            tier: PersistenceTier,
            systemId: String,
            gameKey: String,
        ): String =
            when (tier) {
                PersistenceTier.GLOBAL -> "${KEY_PREFIX}_global"
                PersistenceTier.CONSOLE -> "${KEY_PREFIX}_console_${sanitize(systemId)}"
                PersistenceTier.GAME -> "${KEY_PREFIX}_game_${sanitize(systemId)}_${sanitize(gameKey)}"
            }

        private fun sanitize(input: String): String =
            input.lowercase().replace(Regex("[^a-z0-9_.-]"), "_").take(96)
    }
}
