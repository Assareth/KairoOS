package com.swordfish.lemuroid.app.mobile.feature.retrodeck

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.library.LibraryPageKeys
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToRoute
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.home.RetroDeckHomeScreen
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.home.RetroDeckHomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.importer.RetroDeckImportScreen
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.settings.RetroDeckSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.system.rememberRetroDeckSystemStatus
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.trophies.RetroDeckTrophiesScreen
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.browser.RetroDeckBrowserScreen
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.home.KairoAtmosphere
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoDock
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBootSplash
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckConsoleHintBarHeight
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckConsoleTopBarHeight
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckFloatingConsoleBar
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckGlyphStyle
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckMotion
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPreferences
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTab
import com.swordfish.lemuroid.app.mobile.feature.settings.achievements.RetroAchievementsSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game

/** Keep key-up paired to the handler that consumed key-down, even during transitions. */
object RetroDeckControllerKeys {
    @Volatile
    private var handler: ((KeyEvent) -> Boolean)? = null
    private val handledKeys = mutableSetOf<Int>()

    fun attach(listener: (KeyEvent) -> Boolean) {
        handler = listener
    }

    fun detach(listener: (KeyEvent) -> Boolean) {
        if (handler === listener) {
            handler = null
            synchronized(handledKeys) {
                handledKeys.clear()
            }
        }
    }

    fun handle(event: KeyEvent): Boolean {
        val listener = handler ?: return false
        return handleKey(event.action, event.keyCode, event.repeatCount) { listener(event) }
    }

    internal fun handleKey(
        action: Int,
        keyCode: Int,
        repeatCount: Int,
        dispatch: () -> Boolean,
    ): Boolean =
        when (action) {
            KeyEvent.ACTION_DOWN -> {
                if (repeatCount > 0) {
                    synchronized(handledKeys) { keyCode in handledKeys }
                } else {
                    val consumed = dispatch()
                    synchronized(handledKeys) {
                        if (consumed) handledKeys.add(keyCode) else handledKeys.remove(keyCode)
                    }
                    consumed
                }
            }
            KeyEvent.ACTION_UP -> synchronized(handledKeys) { handledKeys.remove(keyCode) }
            else -> false
        }

    internal fun clearHandledKeys() {
        synchronized(handledKeys) {
            handledKeys.clear()
        }
    }
}

@Composable
fun RetroDeckShell(
    homeLibraryViewModel: RetroDeckHomeViewModel,
    homeNoticesViewModel: HomeViewModel,
    settingsViewModel: SettingsViewModel,
    achievementsViewModel: RetroAchievementsSettingsViewModel,
    retrogradeDb: RetrogradeDatabase,
    navController: NavHostController,
    operationInProgress: Boolean,
    onGamePlay: (Game) -> Unit,
    onFavoriteToggle: (Game, Boolean) -> Unit,
    stickNavigation: @Composable (Boolean) -> Unit,
    onGameContextMenu: (Game) -> Unit,
    onOpenAbout: () -> Unit,
    onApplyImmersiveMode: (Boolean) -> Unit,
    notices: @Composable () -> Unit,
) {
    val lightMode by RetroDeckPreferences.lightModeEnabled
    var activeTab by rememberSaveable { mutableStateOf(RetroDeckTab.HOME) }
    var showSplash by rememberSaveable {
        mutableStateOf(
            RetroDeckPreferences.bootAnimationEnabled.value &&
                !RetroDeckPreferences.lightModeEnabled.value,
        )
    }
    var dockPage by rememberSaveable { mutableStateOf<DockPage?>(null) }
    val details by homeLibraryViewModel.detailsGame.collectAsState()
    val panelOpen = details != null
    LaunchedEffect(panelOpen) {
        if (panelOpen) {
            activeTab = RetroDeckTab.HOME
            dockPage = null
        }
    }
    val systemStatus = rememberRetroDeckSystemStatus()
    val selectedGame by homeLibraryViewModel.selectedGame.collectAsState()
    val searchExpanded by homeLibraryViewModel.searchOpen.collectAsState()
    val searchOpen = activeTab == RetroDeckTab.HOME && searchExpanded
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val view = LocalView.current
    val splashActive = showSplash && !lightMode
    val dockVisible = !imeVisible && dockPage == null
    if (!splashActive && !imeVisible && (!searchOpen || panelOpen)) {
        stickNavigation(activeTab == RetroDeckTab.HOME && dockPage == null && !panelOpen)
    }

    val currentTabState by rememberUpdatedState(activeTab)
    val currentSelectedGame by rememberUpdatedState(selectedGame)
    val currentSplashActive by rememberUpdatedState(splashActive)
    val currentSearchOpen by rememberUpdatedState(searchOpen)
    val currentImeVisible by rememberUpdatedState(imeVisible)
    val currentOnGameContextMenu by rememberUpdatedState(onGameContextMenu)
    val currentView by rememberUpdatedState(view)

    fun back() {
        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.BACK)
        when {
            panelOpen -> homeLibraryViewModel.closeDetails()
            dockPage != null -> dockPage = null
            else -> activeTab = RetroDeckTab.HOME
        }
    }
    val currentBack by rememberUpdatedState(::back)
    BackHandler(enabled = !imeVisible && (panelOpen || dockPage != null || activeTab != RetroDeckTab.HOME)) { back() }

    // L1/R1/L2/R2 switch between console sections whenever splash, search, IME, and dock pages are inactive
    val libraryKeysEnabled = !splashActive && !searchOpen && !imeVisible && dockPage == null
    DisposableEffect(libraryKeysEnabled) {
        if (!libraryKeysEnabled) {
            onDispose {}
        } else {
            val bumperListener: (Int) -> Unit = { direction ->
                if (currentView.findFocus()?.onCheckIsTextEditor() != true) {
                    homeLibraryViewModel.closeDetails()
                    val tabs = RetroDeckTab.entries
                    val nextIdx = (tabs.indexOf(currentTabState) + direction + tabs.size) % tabs.size
                    RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TAB)
                    activeTab = tabs[nextIdx]
                }
            }
            LibraryPageKeys.attach(bumperListener)
            onDispose { LibraryPageKeys.detach(bumperListener) }
        }
    }

    // Controller shortcuts (B/X/Y/START/splash) — attached once so handledKeys survive tab changes
    DisposableEffect(Unit) {
        val keyListener: (KeyEvent) -> Boolean = { event ->
            val keyCode = event.keyCode
            val isSystemVolumeKey =
                keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
                    keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
                    keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
            val textEntryActive =
                currentImeVisible || currentView.findFocus()?.onCheckIsTextEditor() == true
            when {
                currentSplashActive -> {
                    if (isSystemVolumeKey) {
                        false
                    } else {
                        showSplash = false
                        true
                    }
                }
                homeLibraryViewModel.detailsGame.value != null -> {
                    when (keyCode) {
                        KeyEvent.KEYCODE_BUTTON_B -> {
                            currentBack()
                            true
                        }
                        KeyEvent.KEYCODE_BUTTON_Y -> {
                            homeLibraryViewModel.closeDetails()
                            RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TAB)
                            activeTab = RetroDeckTab.TROPHIES
                            true
                        }
                        KeyEvent.KEYCODE_BUTTON_X,
                        KeyEvent.KEYCODE_BUTTON_START,
                        -> true
                        else -> false
                    }
                }
                dockPage != null -> {
                    if (keyCode == KeyEvent.KEYCODE_BUTTON_B) {
                        currentBack()
                        true
                    } else false
                }
                currentSearchOpen && keyCode == KeyEvent.KEYCODE_BUTTON_B -> {
                    homeLibraryViewModel.searchOpen.value = false
                    homeLibraryViewModel.updateSearchQuery("")
                    true
                }
                textEntryActive || currentSearchOpen -> false
                else ->
                    when (keyCode) {
                        KeyEvent.KEYCODE_BUTTON_Y -> {
                            RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TAB)
                            activeTab =
                                if (currentTabState == RetroDeckTab.TROPHIES) {
                                    RetroDeckTab.HOME
                                } else {
                                    RetroDeckTab.TROPHIES
                                }
                            true
                        }
                        KeyEvent.KEYCODE_BUTTON_B -> {
                            if (currentTabState != RetroDeckTab.HOME) {
                                RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.BACK)
                                activeTab = RetroDeckTab.HOME
                                true
                            } else {
                                false
                            }
                        }
                        KeyEvent.KEYCODE_BUTTON_X,
                        KeyEvent.KEYCODE_BUTTON_START,
                        -> {
                            val game = currentSelectedGame
                            if (currentTabState == RetroDeckTab.HOME && game != null) {
                                RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                                if (keyCode == KeyEvent.KEYCODE_BUTTON_X) {
                                    homeLibraryViewModel.openDetails(game)
                                } else {
                                    currentOnGameContextMenu(game)
                                }
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
            }
        }
        RetroDeckControllerKeys.attach(keyListener)
        onDispose { RetroDeckControllerKeys.detach(keyListener) }
    }

    val notificationText = if (operationInProgress) "Scansione ROM..." else null
    val body = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(top = RetroDeckConsoleTopBarHeight, bottom = if (dockVisible) RetroDeckConsoleHintBarHeight else 0.dp)
    if (splashActive) {
        RetroDeckBootSplash(visible = true, onFinished = { showSplash = false })
        return
    }
    KairoAtmosphere(selectedGame, lightMode) {
        val page = dockPage
        if (page != null) {
            Box(body) {
                KairoDockScreen(
                    page = page,
                    onConfigure = { navController.navigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES) },
                    onTouchLayout = { navController.navigateToRoute(MainRoute.SETTINGS_SKINS) },
                    onBack = { dockPage = null },
                )
            }
        } else {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    if (lightMode) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(tween(RetroDeckMotion.SectionMs)) togetherWith
                            fadeOut(tween(RetroDeckMotion.FocusMs))
                    }
                },
                label = "kairoSection",
                modifier = body,
            ) { tab ->
                when (tab) {
                    RetroDeckTab.HOME ->
                        RetroDeckHomeScreen(
                            viewModel = homeLibraryViewModel,
                            onGamePlay = { if (!splashActive && activeTab == RetroDeckTab.HOME) onGamePlay(it) },
                            onFavoriteToggle = onFavoriteToggle,
                            onGameContextMenu = onGameContextMenu,
                            onOpenImport = { activeTab = RetroDeckTab.IMPORT },
                            onOpenTrophies = { activeTab = RetroDeckTab.TROPHIES },
                            notices = notices,
                        )

                    RetroDeckTab.IMPORT ->
                            RetroDeckImportScreen(
                                settingsViewModel = settingsViewModel,
                                homeViewModel = homeNoticesViewModel,
                                onOpenHome = { activeTab = RetroDeckTab.HOME },
                            )

                    RetroDeckTab.BROWSER ->
                        RetroDeckBrowserScreen(onReturnHome = { activeTab = RetroDeckTab.HOME })

                    RetroDeckTab.TROPHIES ->
                            RetroDeckTrophiesScreen(
                                viewModel = achievementsViewModel,
                                retrogradeDb = retrogradeDb,
                                onOpenRaSettings = {
                                    navController.navigateToRoute(MainRoute.SETTINGS_RETRO_ACHIEVEMENTS)
                                },
                                onPlayGame = { homeLibraryViewModel.openDetails(it) },
                            )

                    RetroDeckTab.SETTINGS ->
                            RetroDeckSettingsScreen(
                                settingsViewModel = settingsViewModel,
                                navController = navController,
                                onOpenAbout = onOpenAbout,
                                onOpenImport = { activeTab = RetroDeckTab.IMPORT },
                                onOpenTrophies = { activeTab = RetroDeckTab.TROPHIES },
                                onApplyImmersiveMode = onApplyImmersiveMode,
                            )
                }
            }
        }

        RetroDeckFloatingConsoleBar(
            activeTab = activeTab,
            status = systemStatus,
            operationInProgress = operationInProgress,
            notificationText = notificationText,
            onSelectTab = {
                homeLibraryViewModel.closeDetails()
                dockPage = null
                activeTab = it
            },
            onSearch = {
                homeLibraryViewModel.closeDetails()
                dockPage = null
                activeTab = RetroDeckTab.HOME
                homeLibraryViewModel.searchOpen.value = true
            },
            enabled = true,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        if (dockVisible) {
            fun openDock(page: DockPage) {
                homeLibraryViewModel.closeDetails()
                dockPage = page
            }
            val hints = if (RetroDeckPreferences.showHintBar.value && systemStatus.controllerCount > 0) {
                val nintendo = when (RetroDeckPreferences.glyphStyle.value) {
                    RetroDeckGlyphStyle.NINTENDO -> true
                    RetroDeckGlyphStyle.XBOX -> false
                    RetroDeckGlyphStyle.AUTO -> systemStatus.isNintendoLayoutHint
                }
                val confirm = if (nintendo) "A →" else "A ↓"
                when {
                    panelOpen -> "$confirm Conferma   ·   B Chiudi"
                    searchOpen -> "B Indietro"
                    activeTab == RetroDeckTab.HOME -> "$confirm Scheda   ·   START Opzioni   ·   L/R Sezioni"
                    else -> "$confirm Conferma   ·   B Home   ·   L/R Sezioni"
                }
            } else null
            KairoDock(
                hints = hints,
                onApps = { openDock(DockPage.APPS) },
                onController = { openDock(DockPage.CONTROLLER) },
                onGallery = { openDock(DockPage.GALLERY) },
                enabled = true,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

    }
}
