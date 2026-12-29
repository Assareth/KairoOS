/*
 * RetroDeckGameplayController.kt
 *
 * Unified gameplay orchestrator attached to BaseGameScreenViewModel:
 * - 3-tier persistent configuration (Global -> Console -> Per-Game)
 * - Controller Detection Engine (hot-plug connect/disconnect + safe stuck-input clearing)
 * - Multi-click (1/2/3/4 clicks) & Long-Press layout shortcut state machine
 * - Virtual Stylus (right stick + tap/hold/drag + exact UV projection)
 * - In-game Quick Menu, Mini-Screen Editor, and Virtual Controls Editor visibility states
 * - Discreet non-blocking HUD notifications
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPreferences
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.libretrodroid.LibretroDroid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Lightweight transient HUD notification pill displayed during gameplay. */
data class GameplayHudBanner(
    val id: Long,
    val title: String,
    val subtitle: String? = null,
    val isWarning: Boolean = false,
)

/** Active overlay mode during gameplay (mutually exclusive for clean input focus). */
enum class GameplayOverlayMode {
    NONE,
    QUICK_MENU,
    MINI_SCREEN_EDITOR,
    TOUCH_CONTROLS_EDITOR,
}

class RetroDeckGameplayController(
    private val appContext: Context,
    val system: GameSystem,
    val game: Game,
    private val scope: CoroutineScope,
    private val onApplyScaleMode: (RetroDeckScaleMode) -> Unit,
    private val onClearAllPhysicalInputs: () -> Unit,
    private val onSetEmulationHeld: (Boolean) -> Unit,
) : DefaultLifecycleObserver {
    val dualScreenSystem: DualScreenSystem? = DualScreenSystem.fromSystemId(system.id.dbname)
    val isDualScreen: Boolean get() = dualScreenSystem != null
    val systemId: String get() = system.id.dbname
    val gameKey: String get() = game.fileName

    private val prefsStore = RetroDeckGameplayPrefsStore(appContext)

    private val _config = MutableStateFlow(prefsStore.resolve(systemId, gameKey))
    val config: StateFlow<RetroDeckGameplayConfig> = _config.asStateFlow()

    private val _activePersistenceTier = MutableStateFlow(PersistenceTier.GAME)
    val activePersistenceTier: StateFlow<PersistenceTier> = _activePersistenceTier.asStateFlow()

    private val _controllerState =
        MutableStateFlow(
            ControllerConnectionEvent(controllers = RetroDeckControllerEngine.scanConnectedControllers()),
        )
    val controllerState: StateFlow<ControllerConnectionEvent> = _controllerState.asStateFlow()

    private val _overlayMode = MutableStateFlow(GameplayOverlayMode.NONE)
    val overlayMode: StateFlow<GameplayOverlayMode> = _overlayMode.asStateFlow()

    private val _pausedOnDisconnect = MutableStateFlow(false)
    val pausedOnDisconnect: StateFlow<Boolean> = _pausedOnDisconnect.asStateFlow()

    private val _hudBanner = MutableStateFlow<GameplayHudBanner?>(null)
    val hudBanner: StateFlow<GameplayHudBanner?> = _hudBanner.asStateFlow()

    private val _stylusState = MutableStateFlow(VirtualStylusState())
    val stylusState: StateFlow<VirtualStylusState> = _stylusState.asStateFlow()

    private val _capturedKeyEvent = MutableStateFlow<Pair<Int, String>?>(null)
    val capturedKeyEvent: StateFlow<Pair<Int, String>?> = _capturedKeyEvent.asStateFlow()

    @Volatile
    private var keyCaptureActive = false

    @Volatile
    private var latestComposition: DualScreenComposition? = null

    private var hudBannerSeq = 0L
    private var hudBannerJob: Job? = null
    private var lastSentStylusTouching = false

    val virtualStylus = RetroDeckVirtualStylus()

    val shortcutEngine =
        RetroDeckShortcutEngine(
            scope = scope,
            onAction = ::handleShortcutAction,
        )

    init {
        val initial = _config.value
        shortcutEngine.updateConfig(initial.shortcut)
        virtualStylus.updateConfig(initial.virtualStylus)
    }

    override fun onCreate(owner: LifecycleOwner) {
        super.onCreate(owner)
        RetroDeckPreferences.ensureLoaded(appContext)
        onApplyScaleMode(_config.value.scaleMode)

        owner.launchOnState(Lifecycle.State.STARTED) {
            RetroDeckControllerEngine.observeControllers(appContext).collect { event ->
                val previous = _controllerState.value
                _controllerState.value = event

                if (event.newlyConnected != null) {
                    val c = event.newlyConnected
                    // Apply glyph style when AUTO
                    if (RetroDeckPreferences.glyphStyle.value == com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckGlyphStyle.AUTO) {
                        // Kept non-destructive: profile hints are exposed via controllerState
                    }
                    if (_pausedOnDisconnect.value) {
                        _pausedOnDisconnect.value = false
                        if (_overlayMode.value == GameplayOverlayMode.NONE) {
                            onSetEmulationHeld(false)
                        }
                    }
                    if (_config.value.controllerBehavior.showConnectionBanner) {
                        showHudBanner(
                            title = "${c.displayName} connesso",
                            subtitle = "${c.transport.label} • Controlli touch nascosti",
                        )
                    }
                } else if (event.newlyDisconnected != null) {
                    // Always flush every held physical input & stylus press so nothing sticks!
                    onClearAllPhysicalInputs()
                    shortcutEngine.reset()
                    releaseVirtualStylusTouch()
                    virtualStylus.resetInput()
                    _stylusState.value = virtualStylus.snapshot()

                    val c = event.newlyDisconnected
                    val noPadLeft = !event.hasPhysicalController && previous.hasPhysicalController
                    if (noPadLeft && _config.value.controllerBehavior.pauseOnDisconnect && _overlayMode.value == GameplayOverlayMode.NONE) {
                        _pausedOnDisconnect.value = true
                        onSetEmulationHeld(true)
                        showHudBanner(
                            title = "${c.displayName} scollegato",
                            subtitle = "Partita in pausa • Controlli touch attivi",
                            isWarning = true,
                        )
                    } else if (_config.value.controllerBehavior.showConnectionBanner) {
                        showHudBanner(
                            title = "${c.displayName} scollegato",
                            subtitle = if (noPadLeft) "Controlli touch attivati" else "Controller attivo su altra porta",
                            isWarning = true,
                        )
                    }
                }
            }
        }
    }

    override fun onPause(owner: LifecycleOwner) {
        shortcutEngine.reset()
        releaseVirtualStylusTouch()
        virtualStylus.resetInput()
        super.onPause(owner)
    }

    fun updateActiveComposition(composition: DualScreenComposition?) {
        latestComposition = composition
    }

    fun setPersistenceTier(tier: PersistenceTier) {
        _activePersistenceTier.value = tier
    }

    fun setOverlayMode(mode: GameplayOverlayMode) {
        val previous = _overlayMode.value
        if (previous == mode) return
        _overlayMode.value = mode
        val shouldHold = mode != GameplayOverlayMode.NONE || _pausedOnDisconnect.value
        onSetEmulationHeld(shouldHold)
        if (mode != GameplayOverlayMode.NONE) {
            shortcutEngine.reset()
            releaseVirtualStylusTouch()
            virtualStylus.resetInput()
            onClearAllPhysicalInputs()
        }
    }

    fun resumeFromDisconnectPause() {
        _pausedOnDisconnect.value = false
        if (_overlayMode.value == GameplayOverlayMode.NONE) {
            onSetEmulationHeld(false)
        }
    }

    fun setKeyCaptureActive(active: Boolean) {
        keyCaptureActive = active
        if (active) {
            _capturedKeyEvent.value = null
        }
    }

    fun setScaleMode(
        mode: RetroDeckScaleMode,
        tier: PersistenceTier = _activePersistenceTier.value,
    ) {
        val resolved =
            prefsStore.updateTier(tier, systemId, gameKey) {
                it.copy(scaleMode = mode)
            }
        applyResolvedConfig(resolved)
        onApplyScaleMode(resolved.scaleMode)
        showHudBanner(
            title = "Video: ${mode.label}",
            subtitle = "Salvato su ${tier.label}",
        )
    }

    fun setPerfOverlayMode(
        mode: PerfOverlayMode,
        tier: PersistenceTier = _activePersistenceTier.value,
    ) {
        val resolved =
            prefsStore.updateTier(tier, systemId, gameKey) {
                it.copy(perfOverlayMode = mode)
            }
        applyResolvedConfig(resolved)
        showHudBanner(
            title = "FPS Core: ${mode.label}",
            subtitle = "Salvato su ${tier.label}",
        )
    }

    fun setDsLayoutMode(
        mode: DsLayoutMode,
        tier: PersistenceTier = _activePersistenceTier.value,
        showFeedback: Boolean = true,
    ) {
        if (!isDualScreen) return
        // When explicitly switching to Floating Right or Left, clear stale custom corner anchor so
        // the new layout places the mini-screen on its canonical side immediately.
        val resolved =
            prefsStore.updateTier(tier, systemId, gameKey) { current ->
                val updatedMini =
                    when (mode) {
                        DsLayoutMode.FLOATING_RIGHT ->
                            (current.dsMiniScreen ?: _config.value.dsMiniScreen).copy(anchor = MiniScreenAnchor.TOP_RIGHT)
                        DsLayoutMode.FLOATING_LEFT ->
                            (current.dsMiniScreen ?: _config.value.dsMiniScreen).copy(anchor = MiniScreenAnchor.TOP_LEFT)
                        else -> current.dsMiniScreen
                    }
                current.copy(dsLayoutMode = mode, dsMiniScreen = updatedMini)
            }
        applyResolvedConfig(resolved)
        if (showFeedback) {
            showHudBanner(
                title = "Layout ${mode.clickCount} • ${mode.title}",
                subtitle = mode.subtitle,
            )
        }
    }

    fun cycleDsLayoutMode() {
        setDsLayoutMode(_config.value.dsLayoutMode.next())
    }

    fun updateMiniScreenConfig(
        transform: (DsMiniScreenConfig) -> DsMiniScreenConfig,
        tier: PersistenceTier = _activePersistenceTier.value,
        persistImmediately: Boolean = true,
    ) {
        val nextMini = transform(_config.value.dsMiniScreen).clamped()
        if (persistImmediately) {
            val resolved =
                prefsStore.updateTier(tier, systemId, gameKey) {
                    it.copy(dsMiniScreen = nextMini)
                }
            applyResolvedConfig(resolved)
        } else {
            // Fast in-memory update during continuous drag/pinch (zero disk I/O per frame!)
            _config.value = _config.value.copy(dsMiniScreen = nextMini)
        }
    }

    fun persistCurrentMiniScreenConfig(tier: PersistenceTier = _activePersistenceTier.value) {
        val currentMini = _config.value.dsMiniScreen.clamped()
        val resolved =
            prefsStore.updateTier(tier, systemId, gameKey) {
                it.copy(dsMiniScreen = currentMini)
            }
        applyResolvedConfig(resolved)
    }

    fun applyMiniScreenPreset(
        preset: DsMiniScreenPreset,
        tier: PersistenceTier = _activePersistenceTier.value,
    ) {
        val resolved =
            prefsStore.updateTier(tier, systemId, gameKey) { current ->
                val existingPresets = (current.dsMiniScreen ?: _config.value.dsMiniScreen).presets
                current.copy(
                    dsLayoutMode = preset.layoutMode,
                    dsMiniScreen =
                        DsMiniScreenConfig(
                            widthFraction = preset.widthFraction,
                            anchor = preset.anchor,
                            customCenterX = preset.customCenterX,
                            customCenterY = preset.customCenterY,
                            aspectMode = preset.aspectMode,
                            borderOpacity = preset.borderOpacity,
                            splitRatio = preset.splitRatio,
                            presets = existingPresets,
                        ).clamped(),
                )
            }
        applyResolvedConfig(resolved)
        showHudBanner("Preset applicato", preset.name)
    }

    fun saveMiniScreenPreset(
        name: String,
        tier: PersistenceTier = PersistenceTier.CONSOLE,
    ) {
        val cleanName = name.trim().ifBlank { "Preset ${_config.value.dsMiniScreen.presets.size + 1}" }
        val current = _config.value
        val mini = current.dsMiniScreen
        val preset =
            DsMiniScreenPreset(
                name = cleanName,
                layoutMode = current.dsLayoutMode,
                widthFraction = mini.widthFraction,
                anchor = mini.effectiveAnchor(current.dsLayoutMode),
                customCenterX = mini.customCenterX,
                customCenterY = mini.customCenterY,
                aspectMode = mini.aspectMode,
                borderOpacity = mini.borderOpacity,
                splitRatio = mini.splitRatio,
            )
        val updatedPresets = mini.presets.filterNot { it.name.equals(cleanName, ignoreCase = true) } + preset
        updateMiniScreenConfig({ it.copy(presets = updatedPresets) }, tier = tier, persistImmediately = true)
        showHudBanner("Preset salvato", cleanName)
    }

    fun resetMiniScreenPosition(tier: PersistenceTier = _activePersistenceTier.value) {
        updateMiniScreenConfig(
            transform = { old ->
                DsMiniScreenConfig(presets = old.presets)
            },
            tier = tier,
            persistImmediately = true,
        )
        showHudBanner("Mini-schermo ripristinato", "Posizione e dimensione predefinite")
    }

    fun updateShortcutConfig(
        transform: (ShortcutTriggerConfig) -> ShortcutTriggerConfig,
        tier: PersistenceTier = _activePersistenceTier.value,
    ) {
        val next = transform(_config.value.shortcut).clamped()
        val resolved =
            prefsStore.updateTier(tier, systemId, gameKey) {
                it.copy(shortcut = next)
            }
        applyResolvedConfig(resolved)
    }

    fun updateVirtualStylusConfig(
        transform: (VirtualStylusConfig) -> VirtualStylusConfig,
        tier: PersistenceTier = _activePersistenceTier.value,
    ) {
        val next = transform(_config.value.virtualStylus).clamped()
        val resolved =
            prefsStore.updateTier(tier, systemId, gameKey) {
                it.copy(virtualStylus = next)
            }
        applyResolvedConfig(resolved)
        if (!next.enabled) {
            releaseVirtualStylusTouch()
            _stylusState.value = virtualStylus.snapshot()
        }
    }

    fun updateVirtualControlsConfig(
        transform: (VirtualControlsConfig) -> VirtualControlsConfig,
        tier: PersistenceTier = _activePersistenceTier.value,
        persistImmediately: Boolean = true,
    ) {
        val next = transform(_config.value.virtualControls).clamped()
        if (persistImmediately) {
            val resolved =
                prefsStore.updateTier(tier, systemId, gameKey) {
                    it.copy(virtualControls = next)
                }
            applyResolvedConfig(resolved)
        } else {
            _config.value = _config.value.copy(virtualControls = next)
        }
    }

    fun persistCurrentVirtualControlsConfig(tier: PersistenceTier = _activePersistenceTier.value) {
        val currentControls = _config.value.virtualControls.clamped()
        val resolved =
            prefsStore.updateTier(tier, systemId, gameKey) {
                it.copy(virtualControls = currentControls)
            }
        applyResolvedConfig(resolved)
    }

    fun resetVirtualControls(tier: PersistenceTier = _activePersistenceTier.value) {
        val resolved =
            prefsStore.updateTier(tier, systemId, gameKey) {
                it.copy(virtualControls = VirtualControlsConfig())
            }
        applyResolvedConfig(resolved)
        showHudBanner("Controlli ripristinati", "Posizioni e opacità predefinite")
    }

    fun updateControllerBehavior(
        transform: (ControllerBehaviorConfig) -> ControllerBehaviorConfig,
        tier: PersistenceTier = PersistenceTier.GLOBAL,
    ) {
        val next = transform(_config.value.controllerBehavior)
        val resolved =
            prefsStore.updateTier(tier, systemId, gameKey) {
                it.copy(controllerBehavior = next)
            }
        applyResolvedConfig(resolved)
    }

    /**
     * Intercepts physical controller key events BEFORE they reach the Libretro core.
     * Handles:
     * 1. Live Key Capture mode (for testing GameSir X5 Lite buttons / remapping)
     * 2. Multi-click & Long-Press DS Layout shortcut trigger
     * 3. Virtual Stylus tap/hold/drag button (when Virtual Stylus is enabled on DS/3DS)
     *
     * Returns true if consumed (must NOT be forwarded to the emulator core).
     */
    fun interceptControllerKeyEvent(
        keyCode: Int,
        action: Int,
        repeatCount: Int,
    ): Boolean {
        if (keyCaptureActive && action == KeyEvent.ACTION_DOWN && repeatCount == 0) {
            _capturedKeyEvent.value = keyCode to RetroDeckShortcutEngine.keyLabel(keyCode)
            return true
        }

        // While Quick Menu or Editors are open, do not pass keys to game shortcuts or core.
        if (_overlayMode.value != GameplayOverlayMode.NONE) {
            return false
        }

        if (_pausedOnDisconnect.value) {
            return true
        }

        // Dual-screen multi-click + long-press shortcut
        if (isDualScreen) {
            if (shortcutEngine.onKeyEvent(keyCode, action, repeatCount)) {
                return true
            }
        }

        // Virtual Stylus tap/hold/drag button on DS / 3DS
        val stylusCfg = _config.value.virtualStylus
        if (isDualScreen && stylusCfg.enabled && keyCode == stylusCfg.tapKeyCode) {
            if (repeatCount > 0) return true
            val pressed = action == KeyEvent.ACTION_DOWN
            if (virtualStylus.onTapButton(pressed)) {
                val snap = virtualStylus.step(0f)
                _stylusState.value = snap
                emitVirtualStylusPointer(snap)
            }
            return true
        }

        return false
    }

    /**
     * Intercepts right analog stick motion when Virtual Stylus is enabled on DS/3DS.
     * Returns true if the right stick axes were consumed by Virtual Stylus.
     */
    fun interceptRightStickMotion(
        rightX: Float,
        rightY: Float,
    ): Boolean {
        if (!isDualScreen || _overlayMode.value != GameplayOverlayMode.NONE) return false
        if (!_config.value.virtualStylus.enabled) return false
        virtualStylus.onRightStick(rightX, rightY)
        return true
    }

    /** Called by the frame ticker ONLY while Virtual Stylus needs updates. */
    fun stepVirtualStylus(deltaSeconds: Float) {
        val snap = virtualStylus.step(deltaSeconds)
        if (snap != _stylusState.value) {
            _stylusState.value = snap
        }
        emitVirtualStylusPointer(snap)
    }

    fun setPhysicalTouchActive(active: Boolean) {
        virtualStylus.setPhysicalTouchActive(active)
        if (active && lastSentStylusTouching) {
            lastSentStylusTouching = false
        }
    }

    private fun emitVirtualStylusPointer(state: VirtualStylusState) {
        if (state.physicalTouchActive) return
        val comp = latestComposition ?: return
        if (state.isTouching) {
            val (coreU, coreV) = comp.mapStylusNormalizedToCoreUv(state.u, state.v)
            LibretroDroid.onMotionEvent(0, LibretroDroid.MOTION_SOURCE_POINTER, coreU, coreV)
            lastSentStylusTouching = true
        } else if (lastSentStylusTouching) {
            LibretroDroid.onMotionEvent(0, LibretroDroid.MOTION_SOURCE_POINTER, -1f, -1f)
            lastSentStylusTouching = false
        }
    }

    private fun releaseVirtualStylusTouch() {
        if (lastSentStylusTouching) {
            LibretroDroid.onMotionEvent(0, LibretroDroid.MOTION_SOURCE_POINTER, -1f, -1f)
            lastSentStylusTouching = false
        }
    }

    private fun handleShortcutAction(action: ShortcutAction) {
        when (action) {
            is ShortcutAction.SwitchDsLayout -> {
                setDsLayoutMode(action.layout, showFeedback = true)
            }
            is ShortcutAction.OpenQuickCustomizationMenu -> {
                setOverlayMode(GameplayOverlayMode.MINI_SCREEN_EDITOR)
            }
        }
    }

    private fun applyResolvedConfig(resolved: RetroDeckGameplayConfig) {
        _config.value = resolved
        shortcutEngine.updateConfig(resolved.shortcut)
        virtualStylus.updateConfig(resolved.virtualStylus)
    }

    fun showHudBanner(
        title: String,
        subtitle: String? = null,
        isWarning: Boolean = false,
        durationMs: Long = 1600L,
    ) {
        hudBannerJob?.cancel()
        val id = ++hudBannerSeq
        _hudBanner.value = GameplayHudBanner(id = id, title = title, subtitle = subtitle, isWarning = isWarning)
        hudBannerJob =
            scope.launch {
                delay(durationMs)
                if (_hudBanner.value?.id == id) {
                    _hudBanner.value = null
                }
            }
    }
}
