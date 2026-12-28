/*
 * RetroDeckShell.kt
 *
 * Root handheld console shell hosting the 5 RetroDeck OS sections:
 * Home, Importa, Trofei, Browser, Impostazioni.
 * Also handles controller bumper navigation (L1/R1), shortcut buttons (A/B/X/Y/START),
 * boot splash animation, and dynamic button hints.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck

import android.content.res.Configuration
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.navigation.NavHostController
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.library.LibraryPageKeys
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.browser.RetroDeckBrowserScreen
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.home.RetroDeckHomeScreen
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.home.RetroDeckHomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.importer.RetroDeckImportScreen
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.settings.RetroDeckSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.system.rememberRetroDeckSystemStatus
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.trophies.RetroDeckTrophiesScreen
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBackground
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBootSplash
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckGlyphStyle
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckHintBar
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckNavStrip
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPreferences
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTab
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTopSystemBar
import com.swordfish.lemuroid.app.mobile.feature.settings.achievements.RetroAchievementsSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToRoute
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game

/** Global dispatcher for RetroDeck OS controller shortcuts (B/X/Y/START/A). */
object RetroDeckControllerKeys {
    @Volatile
    private var handler: ((KeyEvent) -> Boolean)? = null

    fun attach(listener: (KeyEvent) -> Boolean) {
        handler = listener
    }

    fun detach(listener: (KeyEvent) -> Boolean) {
        if (handler === listener) handler = null
    }

    fun handle(event: KeyEvent): Boolean = handler?.invoke(event) ?: false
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
    onGameContextMenu: (Game) -> Unit,
    onOpenAbout: () -> Unit,
    onApplyImmersiveMode: (Boolean) -> Unit,
    notices: @Composable () -> Unit,
) {
    var activeTab by rememberSaveable { mutableStateOf(RetroDeckTab.HOME) }
    var showSplash by rememberSaveable { mutableStateOf(RetroDeckPreferences.bootAnimationEnabled.value) }
    val showHints by RetroDeckPreferences.showHintBar
    val glyphStyle by RetroDeckPreferences.glyphStyle
    val systemStatus = rememberRetroDeckSystemStatus()
    val selectedGame by homeLibraryViewModel.selectedGame.collectAsState()
    val isCompact = LocalConfiguration.current.screenWidthDp < 560 &&
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT

    val isNintendoLayout =
        when (glyphStyle) {
            RetroDeckGlyphStyle.NINTENDO -> true
            RetroDeckGlyphStyle.XBOX -> false
            RetroDeckGlyphStyle.AUTO -> systemStatus.isNintendoLayoutHint
        }

    // Back button returns to Home from any other tab
    BackHandler(enabled = activeTab != RetroDeckTab.HOME) {
        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.BACK)
        activeTab = RetroDeckTab.HOME
    }

    // Wire L1/R1/L2/R2 shoulder bumpers to switch main tabs
    DisposableEffect(Unit) {
        val bumperListener: (Int) -> Unit = { direction ->
            val tabs = RetroDeckTab.entries
            val nextIdx = (tabs.indexOf(activeTab) + direction + tabs.size) % tabs.size
            RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TAB)
            activeTab = tabs[nextIdx]
        }
        LibraryPageKeys.attach(bumperListener)
        onDispose { LibraryPageKeys.detach(bumperListener) }
    }

    // Wire X/Y/START/B controller shortcuts when shell is visible
    DisposableEffect(activeTab, selectedGame, showSplash) {
        val keyListener: (KeyEvent) -> Boolean = { event ->
            if (showSplash && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                showSplash = false
                true
            } else if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_BUTTON_Y -> {
                        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TAB)
                        activeTab = RetroDeckTab.TROPHIES
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_B -> {
                        if (activeTab != RetroDeckTab.HOME) {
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
                        val game = selectedGame
                        if (activeTab == RetroDeckTab.HOME && game != null) {
                            RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                            onGameContextMenu(game)
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            } else {
                false
            }
        }
        RetroDeckControllerKeys.attach(keyListener)
        onDispose { RetroDeckControllerKeys.detach(keyListener) }
    }

    val notificationText = if (operationInProgress) "Importazione in corso..." else null

    Box(modifier = Modifier.fillMaxSize()) {
        RetroDeckBackground {
            Column(modifier = Modifier.fillMaxSize()) {
                RetroDeckTopSystemBar(
                    status = systemStatus,
                    operationInProgress = operationInProgress,
                    notificationText = notificationText,
                )

                RetroDeckNavStrip(
                    activeTab = activeTab,
                    compact = isCompact,
                    onSelectTab = { activeTab = it },
                )

                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = {
                            fadeIn(tween(150)) togetherWith fadeOut(tween(110))
                        },
                        label = "retrodeckTabTransition",
                    ) { tab ->
                        when (tab) {
                            RetroDeckTab.HOME ->
                                RetroDeckHomeScreen(
                                    viewModel = homeLibraryViewModel,
                                    onGamePlay = onGamePlay,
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
                            RetroDeckTab.TROPHIES ->
                                RetroDeckTrophiesScreen(
                                    viewModel = achievementsViewModel,
                                    retrogradeDb = retrogradeDb,
                                    onOpenRaSettings = {
                                        navController.navigateToRoute(MainRoute.SETTINGS_RETRO_ACHIEVEMENTS)
                                    },
                                    onPlayGame = onGamePlay,
                                )
                            RetroDeckTab.BROWSER ->
                                RetroDeckBrowserScreen(
                                    onReturnHome = { activeTab = RetroDeckTab.HOME },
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

                if (showHints) {
                    RetroDeckHintBar(
                        activeTab = activeTab,
                        isNintendoLayout = isNintendoLayout,
                        hasSelectedGame = selectedGame != null,
                        onConfirmHint = {
                            selectedGame?.let { if (activeTab == RetroDeckTab.HOME) onGamePlay(it) }
                        },
                        onInfoHint = {
                            selectedGame?.let { if (activeTab == RetroDeckTab.HOME) onGameContextMenu(it) }
                        },
                        onTrophiesHint = { activeTab = RetroDeckTab.TROPHIES },
                        onMenuHint = {
                            selectedGame?.let { if (activeTab == RetroDeckTab.HOME) onGameContextMenu(it) }
                        },
                    )
                }
            }
        }

        if (showSplash) {
            RetroDeckBootSplash(
                visible = true,
                onFinished = { showSplash = false },
            )
        }
    }
}
