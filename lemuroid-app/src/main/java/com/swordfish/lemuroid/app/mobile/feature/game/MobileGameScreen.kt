/*
 * MobileGameScreen.kt
 *
 * RetroDeck OS Fullscreen Gameplay Screen:
 * - Zero decorative console bezels, zero plastic frames, zero wasted space.
 * - Edge-to-edge GPU surface for both single-screen consoles (GBA, PSP, PS1, SNES, etc.)
 *   and Dynamic Dual Screen handhelds (Nintendo DS / 3DS) in a single OpenGL pass.
 * - Seamless controller hot-plug (auto-hide / auto-restore translucent virtual controls)
 *   without restarting the emulator or losing game state.
 * - Full Nintendo DS Dynamic Dual Screen (4 layouts), Mini-Screen Editor, Virtual Stylus,
 *   Translucent Multi-Touch Controls + Editor, and Controller-Navigable Quick Menu.
 */

package com.swordfish.lemuroid.app.mobile.feature.game

import android.graphics.RectF
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.ControllerDisconnectedPauseOverlay
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.CorePerfMetrics
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.DsLayoutMode
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.GameplayHudBannerPill
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.GameplayOverlayMode
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.MiniScreenAnchor
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.NormRect
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.PerfOverlayMode
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.RetroDeckDualScreenEngine
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.RetroDeckGameplayCanvasOverlay
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.RetroDeckMiniScreenEditor
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.RetroDeckMultiTouchRouter
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.RetroDeckPerfOverlay
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.RetroDeckQuickMenu
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.RetroDeckTouchEditor
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.RetroDeckTouchLayoutCatalog
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.TouchRouterEvent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.findActivity
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalRetroDeckPalette
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPreferences
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.paletteFor
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.app.shared.game.viewmodel.GameViewModelRetroGameView
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import gg.padkit.inputevents.InputEvent
import kotlinx.coroutines.delay

@Composable
fun MobileGameScreen(viewModel: BaseGameScreenViewModel) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val cutout = WindowInsets.displayCutout

    RetroDeckPreferences.ensureLoaded(context)
    val themeId by RetroDeckPreferences.currentTheme
    val palette = remember(themeId) { paletteFor(themeId) }

    val gameplay = viewModel.retroDeckGameplay
    val config by gameplay.config.collectAsState()
    val controllerEvent by gameplay.controllerState.collectAsState()
    val overlayMode by gameplay.overlayMode.collectAsState()
    val pausedOnDisconnect by gameplay.pausedOnDisconnect.collectAsState()
    val hudBanner by gameplay.hudBanner.collectAsState()
    val stylusState by gameplay.stylusState.collectAsState()
    val activeTier by gameplay.activePersistenceTier.collectAsState()
    val editingLegacy by remember(viewModel) { viewModel.isEditControlShown() }.collectAsState(false)

    // Bridge legacy "Edit Touch Controls" result from GameMenuActivity into RetroDeck's unified editor
    LaunchedEffect(editingLegacy) {
        if (editingLegacy) {
            viewModel.showEditControls(false)
            gameplay.setOverlayMode(GameplayOverlayMode.TOUCH_CONTROLS_EDITOR)
        }
    }

    val gameState by remember(viewModel) { viewModel.getGameState() }
        .collectAsState(GameViewModelRetroGameView.GameState.Uninitialized)
    val gameLoaded =
        gameState is GameViewModelRetroGameView.GameState.Loaded ||
            gameState is GameViewModelRetroGameView.GameState.Ready

    // Lightweight Steam Deck-style core performance metrics (2 Hz polling only when visible).
    val perfMode = config.perfOverlayMode
    val perfValuesBuffer = remember { FloatArray(CorePerfMetrics.VALUES_SIZE) }
    val perfHistoryBuffer = remember { FloatArray(CorePerfMetrics.HISTORY_SIZE) }
    var perfMetrics by remember { mutableStateOf(CorePerfMetrics()) }

    LaunchedEffect(perfMode, overlayMode, gameLoaded) {
        val active = perfMode != PerfOverlayMode.OFF && overlayMode == GameplayOverlayMode.NONE && gameLoaded
        if (!active) {
            perfMetrics = CorePerfMetrics()
            LibretroDroid.setPerfMetricsEnabled(false)
            return@LaunchedEffect
        }
        LibretroDroid.setPerfMetricsEnabled(true)
        try {
            while (true) {
                val historyTarget = if (perfMode == PerfOverlayMode.ADVANCED) perfHistoryBuffer else null
                if (LibretroDroid.getPerfMetrics(perfValuesBuffer, historyTarget)) {
                    perfMetrics = CorePerfMetrics.fromRawArrays(perfValuesBuffer)
                }
                delay(500L)
            }
        } finally {
            LibretroDroid.setPerfMetricsEnabled(false)
        }
    }

    // Frame-paced Virtual Stylus ticker — runs ONLY when Virtual Stylus is enabled on DS/3DS,
    // and sleeps when stick is idle to keep CPU & Compose overhead at 0%.
    LaunchedEffect(gameplay.isDualScreen, config.virtualStylus.enabled, overlayMode) {
        if (!gameplay.isDualScreen || !config.virtualStylus.enabled || overlayMode != GameplayOverlayMode.NONE) {
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            if (gameplay.virtualStylus.needsFrameTick()) {
                val now = withFrameNanos { it }
                val dt = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1_000_000_000f)
                lastNanos = now
                gameplay.stepVirtualStylus(dt)
            } else {
                lastNanos = 0L
                delay(32L)
            }
        }
    }

    CompositionLocalProvider(LocalRetroDeckPalette provides palette) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black),
        ) {
            val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val isLandscape = widthPx > heightPx

            LaunchedEffect(isLandscape) {
                viewModel.onOrientationChanged(isLandscape)
                viewModel.onScreenOrientationChanged(
                    if (isLandscape) {
                        TouchControllerSettingsManager.Orientation.LANDSCAPE
                    } else {
                        TouchControllerSettingsManager.Orientation.PORTRAIT
                    },
                )
            }

            // Compute normalized safe bounds (camera cutout) for floating mini-screen & Dual Split
            val safeBounds =
                remember(widthPx, heightPx, cutout, density, layoutDirection) {
                    val left = cutout.getLeft(density, layoutDirection).toFloat() / widthPx
                    val top = cutout.getTop(density).toFloat() / heightPx
                    val right = 1f - (cutout.getRight(density, layoutDirection).toFloat() / widthPx)
                    val bottom = 1f - (cutout.getBottom(density).toFloat() / heightPx)
                    NormRect(
                        left = left.coerceIn(0f, 0.25f),
                        top = top.coerceIn(0f, 0.25f),
                        right = right.coerceIn(0.75f, 1f),
                        bottom = bottom.coerceIn(0.75f, 1f),
                    )
                }

            // Dynamic Dual Screen GPU composition (single-pass multi-quad for DS/3DS)
            val dualComposition =
                remember(
                    gameplay.dualScreenSystem,
                    widthPx,
                    heightPx,
                    config.dsLayoutMode,
                    config.scaleMode,
                    config.dsMiniScreen,
                    safeBounds,
                ) {
                    gameplay.dualScreenSystem?.let { dsSys ->
                        RetroDeckDualScreenEngine.computeComposition(
                            system = dsSys,
                            displayWidthPx = widthPx,
                            displayHeightPx = heightPx,
                            layoutMode = config.dsLayoutMode,
                            scaleMode = config.scaleMode,
                            miniConfig = config.dsMiniScreen,
                            safeBounds = safeBounds,
                        )
                    }
                }

            val fullViewport = remember { RectF(0f, 0f, 1f, 1f) }
            val targetRegions = dualComposition?.screenRegions ?: remember { FloatArray(0) }

            // Push GPU viewport & screenRegions synchronously (zero core restart, zero state loss)
            SideEffect {
                gameplay.updateActiveComposition(dualComposition)
                val gameView = viewModel.retroGameView.retroGameView
                if (gameView != null) {
                    if (gameView.viewport != fullViewport) {
                        gameView.viewport = fullViewport
                    }
                    if (!gameView.screenRegions.contentEquals(targetRegions)) {
                        gameView.screenRegions = targetRegions
                    }
                    gameView.immersiveBackgroundVisible = false
                }
            }

            LaunchedEffect(targetRegions, config.scaleMode) {
                val gameView = viewModel.retroGameView.retroGameViewFlow()
                if (gameView.viewport != fullViewport) {
                    gameView.viewport = fullViewport
                }
                if (!gameView.screenRegions.contentEquals(targetRegions)) {
                    gameView.screenRegions = targetRegions
                }
                gameView.immersiveBackgroundVisible = false
                viewModel.retroGameView.applyScaleModeOverride(config.scaleMode.key)
            }

            // 1. Edge-to-edge native OpenGL ES 3 game surface (never recreated on layout/controller switch)
            if (gameLoaded) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = {
                        viewModel.createRetroView(context, lifecycle).apply {
                            viewport = fullViewport
                            screenRegions = targetRegions
                            (context.findActivity() as? GameActivity)?.attachGameSurfaceView(this)
                        }
                    },
                    update = { view ->
                        // On dual-screen consoles our multi-touch router owns DS touch projection with
                        // strict button isolation; disable direct GLRetroView onTouchEvent to prevent duplicates.
                        view.setOnTouchListener(
                            if (gameplay.isDualScreen) {
                                View.OnTouchListener { _, _ -> true }
                            } else {
                                null
                            },
                        )
                    },
                )
            }

            // 2. Console-aware fullscreen translucent virtual controls + DS touch isolation router
            val controlSpecs =
                remember(gameplay.systemId, isLandscape, gameplay.isDualScreen) {
                    RetroDeckTouchLayoutCatalog.controlsForSystem(
                        systemId = gameplay.systemId,
                        isLandscape = isLandscape,
                        isDualScreen = gameplay.isDualScreen,
                    )
                }

            val placedControls =
                remember(
                    controlSpecs,
                    config.virtualControls,
                    widthPx,
                    heightPx,
                    controllerEvent.hasPhysicalController,
                    config.shortcut.showTouchLayoutButton,
                ) {
                    RetroDeckTouchLayoutCatalog.placeControls(
                        specs = controlSpecs,
                        config = config.virtualControls,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        controllerConnected = controllerEvent.hasPhysicalController,
                        showTouchLayoutButton = config.shortcut.showTouchLayoutButton,
                        includeHiddenForEditor = false,
                    )
                }

            val touchRouter =
                remember(viewModel) {
                    RetroDeckMultiTouchRouter(
                        onEvents = { routerEvents ->
                            val virtualEvents = mutableListOf<InputEvent>()
                            for (ev in routerEvents) {
                                when (ev) {
                                    is TouchRouterEvent.Key ->
                                        virtualEvents += InputEvent.Button(ev.keyCode, ev.pressed)
                                    is TouchRouterEvent.Motion ->
                                        virtualEvents +=
                                            InputEvent.ContinuousDirection(
                                                ev.source,
                                                androidx.compose.ui.geometry.Offset(ev.x, -ev.y),
                                            )
                                    is TouchRouterEvent.DsPointer ->
                                        LibretroDroid.onTouchEvent(ev.glX, ev.glY)
                                    TouchRouterEvent.DsPointerUp ->
                                        LibretroDroid.onTouchEvent(-10f, -10f)
                                    TouchRouterEvent.OpenQuickMenu ->
                                        viewModel.openQuickMenu()
                                    TouchRouterEvent.CycleDsLayout ->
                                        gameplay.cycleDsLayoutMode()
                                }
                            }
                            if (virtualEvents.isNotEmpty()) {
                                viewModel.handleVirtualInputEvent(virtualEvents)
                            }
                        },
                        onPhysicalDsTouchChanged = { active ->
                            gameplay.setPhysicalTouchActive(active)
                        },
                    )
                }

            SideEffect {
                touchRouter.placedControls = placedControls
                touchRouter.surfaceWidthPx = widthPx
                touchRouter.surfaceHeightPx = heightPx
                touchRouter.dualScreenComposition = dualComposition
            }

            RetroDeckGameplayCanvasOverlay(
                placedControls = placedControls,
                router = touchRouter,
                composition = dualComposition,
                miniBorderOpacity = config.dsMiniScreen.borderOpacity,
                stylusState = stylusState,
                editingActive = overlayMode != GameplayOverlayMode.NONE || pausedOnDisconnect,
            )

            // 3. Dedicated Editors & Lightweight In-Game Quick Menu (mutually exclusive overlays)
            when (overlayMode) {
                GameplayOverlayMode.NONE -> Unit

                GameplayOverlayMode.QUICK_MENU -> {
                    RetroDeckQuickMenu(
                        viewModel = viewModel,
                        onResume = { gameplay.setOverlayMode(GameplayOverlayMode.NONE) },
                    )
                }

                GameplayOverlayMode.MINI_SCREEN_EDITOR -> {
                    if (dualComposition != null) {
                        RetroDeckMiniScreenEditor(
                            config = config,
                            composition = dualComposition,
                            activeTier = activeTier,
                            onSelectTier = gameplay::setPersistenceTier,
                            onSelectLayout = { mode -> gameplay.setDsLayoutMode(mode, activeTier, showFeedback = false) },
                            onUpdateMiniLive = { fn -> gameplay.updateMiniScreenConfig(fn, activeTier, persistImmediately = false) },
                            onPersistMini = { gameplay.persistCurrentMiniScreenConfig(activeTier) },
                            onApplyPreset = { preset -> gameplay.applyMiniScreenPreset(preset, activeTier) },
                            onSavePreset = { name -> gameplay.saveMiniScreenPreset(name) },
                            onResetMini = { gameplay.resetMiniScreenPosition(activeTier) },
                            onDone = { gameplay.setOverlayMode(GameplayOverlayMode.NONE) },
                        )
                    }
                }

                GameplayOverlayMode.TOUCH_CONTROLS_EDITOR -> {
                    RetroDeckTouchEditor(
                        specs = controlSpecs,
                        config = config.virtualControls,
                        activeTier = activeTier,
                        onSelectTier = gameplay::setPersistenceTier,
                        onUpdateLive = { fn -> gameplay.updateVirtualControlsConfig(fn, activeTier, persistImmediately = false) },
                        onPersist = { gameplay.persistCurrentVirtualControlsConfig(activeTier) },
                        onResetAll = { gameplay.resetVirtualControls(activeTier) },
                        onDone = { gameplay.setOverlayMode(GameplayOverlayMode.NONE) },
                    )
                }
            }

            // 4. Optional Pause-on-Controller-Disconnect prompt
            if (pausedOnDisconnect && overlayMode == GameplayOverlayMode.NONE) {
                ControllerDisconnectedPauseOverlay(
                    onResumeWithTouch = { gameplay.resumeFromDisconnectPause() },
                )
            }

            // 5. Discreet HUD notification pill (positioned cleanly below MENU/LAYOUT pills)
            GameplayHudBannerPill(
                banner = hudBanner,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .safeDrawingPadding()
                        .padding(top = 56.dp),
            )

            // 5b. Steam Deck-style core FPS overlay (auto-flips corner when DS mini-screen is Top-Left)
            val isLoading by viewModel.loadingState.collectAsState(false)
            if (!isLoading && gameLoaded && overlayMode == GameplayOverlayMode.NONE && perfMode != PerfOverlayMode.OFF) {
                val miniAtTopLeft =
                    gameplay.isDualScreen &&
                        config.dsLayoutMode != DsLayoutMode.DUAL_SPLIT &&
                        config.dsMiniScreen.effectiveAnchor(config.dsLayoutMode) == MiniScreenAnchor.TOP_LEFT
                RetroDeckPerfOverlay(
                    mode = perfMode,
                    metrics = perfMetrics,
                    frameTimeHistory = perfHistoryBuffer,
                    modifier =
                        Modifier
                            .align(if (miniAtTopLeft) Alignment.TopEnd else Alignment.TopStart)
                            .safeDrawingPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            // 6. RetroAchievements non-interactive HUD overlay preserved 100% intact
            if (!isLoading && overlayMode == GameplayOverlayMode.NONE) {
                RetroAchievementsOverlay()
            }
        }
    }
}
