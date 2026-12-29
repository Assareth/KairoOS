package com.swordfish.lemuroid.app.mobile.feature.main

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.InputDevice
import android.view.MotionEvent
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fredporciuncula.flow.preferences.FlowSharedPreferences
import com.swordfish.lemuroid.app.mobile.feature.covermanager.CoverManagerScreen
import com.swordfish.lemuroid.app.mobile.feature.covermanager.CoverManagerViewModel
import com.swordfish.lemuroid.app.mobile.feature.home.HomeNotices
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.library.LibraryScreen
import com.swordfish.lemuroid.app.mobile.feature.library.LibraryViewModel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.IndexStick
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.StickDirection
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.home.KairoLaunch
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.home.RetroDeckHomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.achievements.RetroAchievementsSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.achievements.RetroAchievementsSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.advanced.AdvancedSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.advanced.AdvancedSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.ALL_CONSOLES_ROUTE_ID
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.InputDevicesConsoleScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.InputDevicesSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.InputDevicesSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.inputDevicesConsoleRoute
import com.swordfish.lemuroid.app.mobile.feature.settings.saves.SavesSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.saves.SavesSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SaveSyncSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SaveSyncSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.shortcuts.ShortcutsGenerator
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ArcaduneMotion
import com.swordfish.lemuroid.app.shared.GameInteractor
import com.swordfish.lemuroid.app.shared.game.BaseGameActivity
import com.swordfish.lemuroid.app.shared.game.GameLauncher
import com.swordfish.lemuroid.app.shared.game.PlayTimeTracker
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.main.BusyActivity
import com.swordfish.lemuroid.app.shared.main.GameLaunchTaskHandler
import com.swordfish.lemuroid.app.shared.settings.SettingsInteractor
import com.swordfish.lemuroid.common.coroutines.safeLaunch
import com.swordfish.lemuroid.ext.feature.review.ReviewManager
import com.swordfish.lemuroid.lib.android.RetrogradeComponentActivity
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.injection.PerActivity
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.saves.SavesManager
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import dagger.Provides
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

class MainActivity : RetrogradeComponentActivity(), BusyActivity {
    @Inject
    lateinit var gameLaunchTaskHandler: GameLaunchTaskHandler

    @Inject
    lateinit var saveSyncManager: SaveSyncManager

    @Inject
    lateinit var retrogradeDb: RetrogradeDatabase

    @Inject
    lateinit var gameInteractor: GameInteractor

    @Inject
    lateinit var biosManager: BiosManager

    @Inject
    lateinit var coresSelection: CoresSelection

    @Inject
    lateinit var coreUpdater: CoreUpdater

    @Inject
    lateinit var settingsInteractor: SettingsInteractor

    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    @Inject
    lateinit var directoriesManager: DirectoriesManager

    @Inject
    lateinit var savesManager: SavesManager

    private val reviewManager = ReviewManager()

    /** Starts a game immediately without runtime microphone permission prompts. */
    private fun startGame(
        game: Game,
        start: (Game) -> Unit,
    ) {
        start(game)
    }

    private val mainViewModel: MainViewModel by viewModels {
        MainViewModel.Factory(applicationContext, saveSyncManager)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPreferences.load(applicationContext)
        com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects.init(applicationContext)
        applyImmersiveMode(
            com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPreferences.immersiveLauncher.value,
        )

        lifecycleScope.safeLaunch {
            reviewManager.initialize(applicationContext)
        }

        // Work out every controller's layout in the background soon after the library is up, so
        // Settings > Controllers shows its cards at once instead of building them when opened.
        lifecycleScope.safeLaunch {
            kotlinx.coroutines.delay(2_500L)
            com.swordfish.lemuroid.app.mobile.feature.settings.skins.prewarmControllerGallery(
                applicationContext,
                includeArt = false,
            )
        }

        setContent {
            val navController = rememberNavController()
            MainScreen(navController)
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveMode(
            com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckPreferences.immersiveLauncher.value,
        )
        lifecycleScope.safeLaunch {
            PlayTimeTracker.flushPendingToDatabase(applicationContext, retrogradeDb)
        }
    }

    private fun applyImmersiveMode(enabled: Boolean) {
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (enabled) {
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    @Composable
    private fun MainScreen(navController: NavHostController) {
        AppTheme {
            val navBackStackEntry = navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry.value?.destination
            val currentRoute =
                currentDestination?.route
                    ?.let { MainRoute.findByRoute(it) }
                    ?: MainRoute.HOME

            val infoDialogDisplayed =
                remember {
                    mutableStateOf(false)
                }

            LaunchedEffect(currentRoute) {
                mainViewModel.changeRoute(currentRoute)
            }

            val selectedGameState =
                remember {
                    mutableStateOf<Game?>(null)
                }

            val onGameLongClick = { game: Game ->
                selectedGameState.value = game
            }

            val retroDeckHomeViewModel: RetroDeckHomeViewModel =
                viewModel(factory = RetroDeckHomeViewModel.Factory(applicationContext, retrogradeDb, savesManager))
            val prepareLaunch = { game: Game, mode: KairoLaunch ->
                if (currentRoute != MainRoute.HOME) {
                    navController.popBackStack(MainRoute.HOME.route, inclusive = false)
                }
                retroDeckHomeViewModel.prepareDetails(game, mode)
            }
            val onGameClick = { game: Game ->
                retroDeckHomeViewModel.playFromSheet(game.id) { selected, mode ->
                    startGame(selected) {
                        when (mode) {
                            KairoLaunch.NORMAL -> gameInteractor.onGamePlay(it)
                            KairoLaunch.RESUME -> gameInteractor.onGameQuickResume(it)
                            KairoLaunch.RESTART -> gameInteractor.onGameRestart(it)
                        }
                    }
                }
            }

            val onHelpPressed = {
                infoDialogDisplayed.value = true
            }

            val mainUIState =
                mainViewModel.state
                    .collectAsState(MainViewModel.UiState())
                    .value

            val legacyFlowPreferences =
                remember {
                    FlowSharedPreferences(
                        SharedPreferencesHelper.getLegacySharedPreferences(applicationContext),
                    )
                }

            // Each Settings / utility route hosts its own MainTopBar inside its composable sheet,
            // so headers and content glide together without top-bar jumps or padding mutations.
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                NavHost(
                    modifier = Modifier.fillMaxSize(),
                    navController = navController,
                    startDestination = MainRoute.HOME.route,
                    enterTransition = { ArcaduneMotion.pushEnter },
                    exitTransition = { ArcaduneMotion.pushExit },
                    popEnterTransition = { ArcaduneMotion.popEnter },
                    popExitTransition = { ArcaduneMotion.popExit },
                ) {
                    composable(MainRoute.HOME) {
                        val homeViewModel: HomeViewModel =
                            viewModel(factory = HomeViewModel.Factory(applicationContext, retrogradeDb, coresSelection))
                        val homeSettingsViewModel: SettingsViewModel =
                            viewModel(
                                factory =
                                    SettingsViewModel.Factory(
                                        applicationContext,
                                        settingsInteractor,
                                        saveSyncManager,
                                        legacyFlowPreferences,
                                        biosManager,
                                        directoriesManager,
                                        savesManager,
                                        retrogradeDb,
                                    ),
                            )
                        val homeRaViewModel: RetroAchievementsSettingsViewModel =
                            viewModel(
                                factory = RetroAchievementsSettingsViewModel.Factory(applicationContext),
                            )
                        com.swordfish.lemuroid.app.mobile.feature.retrodeck.RetroDeckShell(
                            homeLibraryViewModel = retroDeckHomeViewModel,
                            homeNoticesViewModel = homeViewModel,
                            settingsViewModel = homeSettingsViewModel,
                            achievementsViewModel = homeRaViewModel,
                            retrogradeDb = retrogradeDb,
                            navController = navController,
                            operationInProgress = mainUIState.operationInProgress,
                            onGamePlay = onGameClick,
                            onFavoriteToggle = { game, favorite -> gameInteractor.onFavoriteToggle(game, favorite) },
                            stickNavigation = { restoreRow -> LauncherStickNavigation(restoreRow) },
                            onGameContextMenu = onGameLongClick,
                            onOpenAbout = onHelpPressed,
                            onApplyImmersiveMode = { applyImmersiveMode(it) },
                            notices = {
                                HomeNotices(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                    viewModel = homeViewModel,
                                )
                            },
                        )
                    }
                    composable(
                        route = MainRoute.COVER_MANAGER,
                        navController = navController,
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                    ) {
                        CoverManagerScreen(
                            modifier = Modifier.fillMaxSize(),
                            viewModel = viewModel(factory = CoverManagerViewModel.Factory(application, retrogradeDb)),
                            onGameClick = onGameLongClick,
                        )
                    }
                    composable(
                        route = MainRoute.SETTINGS,
                        navController = navController,
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                    ) {
                        SettingsScreen(
                            modifier = Modifier.fillMaxSize(),
                            viewModel =
                                viewModel(
                                    factory =
                                        SettingsViewModel.Factory(
                                            applicationContext,
                                            settingsInteractor,
                                            saveSyncManager,
                                            legacyFlowPreferences,
                                            biosManager,
                                            directoriesManager,
                                            savesManager,
                                            retrogradeDb,
                                        ),
                                ),
                            navController = navController,
                        )
                    }
                    composable(
                        route = MainRoute.SETTINGS_ADVANCED,
                        navController = navController,
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                    ) {
                        AdvancedSettingsScreen(
                            modifier = Modifier.fillMaxSize(),
                            viewModel =
                                viewModel(
                                    factory =
                                        AdvancedSettingsViewModel.Factory(
                                            applicationContext,
                                            settingsInteractor,
                                        ),
                                ),
                            navController = navController,
                        )
                    }
                    composable(
                        route = MainRoute.SETTINGS_SKINS,
                        navController = navController,
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                    ) {
                        com.swordfish.lemuroid.app.mobile.feature.settings.skins.SkinGalleryScreen(
                            modifier = Modifier.fillMaxSize(),
                            navController = navController,
                        )
                    }
                    composable(MainRoute.SETTINGS_SKIN_LAYOUT) { entry ->
                        com.swordfish.lemuroid.app.mobile.feature.settings.skins.SkinLayoutEditorScreen(
                            modifier = Modifier.fillMaxSize(),
                            controller = entry.arguments?.getString("controller") ?: "",
                            initialLandscape = entry.arguments?.getBoolean("landscape") ?: false,
                            onDone = {
                                if (navController.previousBackStackEntry != null) {
                                    navController.popBackStack()
                                }
                            },
                        )
                    }
                    composable(
                        route = MainRoute.SETTINGS_BIOS,
                        navController = navController,
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                    ) {
                        BiosScreen(
                            modifier = Modifier.fillMaxSize(),
                            viewModel =
                                viewModel(
                                    factory = BiosSettingsViewModel.Factory(biosManager),
                                ),
                        )
                    }
                    composable(
                        route = MainRoute.SETTINGS_CORES_SELECTION,
                        navController = navController,
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                    ) {
                        CoresSelectionScreen(
                            modifier = Modifier.fillMaxSize(),
                            viewModel =
                                viewModel(
                                    factory =
                                        CoresSelectionViewModel.Factory(
                                            applicationContext,
                                            coresSelection,
                                            coreUpdater,
                                            directoriesManager,
                                        ),
                                ),
                        )
                    }
                    composable(
                        route = MainRoute.SETTINGS_INPUT_DEVICES,
                        navController = navController,
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                    ) {
                        InputDevicesSettingsScreen(
                            modifier = Modifier.fillMaxSize(),
                            viewModel =
                                viewModel(
                                    factory =
                                        InputDevicesSettingsViewModel.Factory(
                                            applicationContext,
                                            inputDeviceManager,
                                        ),
                                ),
                            onConsoleSelected = { systemId ->
                                navController.navigate(inputDevicesConsoleRoute(systemId)) { launchSingleTop = true }
                            },
                        )
                    }
                    composable(
                        route = MainRoute.SETTINGS_INPUT_DEVICES_CONSOLE,
                        navController = navController,
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                    ) { entry ->
                        val systemId = entry.arguments?.getString("system")?.takeIf { it != ALL_CONSOLES_ROUTE_ID }
                        InputDevicesConsoleScreen(
                            modifier = Modifier.fillMaxSize(),
                            systemId = systemId,
                            viewModel =
                                viewModel(
                                    factory =
                                        InputDevicesSettingsViewModel.Factory(
                                            applicationContext,
                                            inputDeviceManager,
                                            systemId,
                                        ),
                                ),
                        )
                    }
                    composable(
                        route = MainRoute.SETTINGS_SAVE_SYNC,
                        navController = navController,
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                    ) {
                        SaveSyncSettingsScreen(
                            modifier = Modifier.fillMaxSize(),
                            viewModel =
                                viewModel(
                                    factory =
                                        SaveSyncSettingsViewModel.Factory(
                                            application,
                                            saveSyncManager,
                                        ),
                                ),
                        )
                    }
                    composable(
                        route = MainRoute.SETTINGS_SAVES,
                        navController = navController,
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                    ) {
                        SavesSettingsScreen(
                            modifier = Modifier.fillMaxSize(),
                            viewModel =
                                viewModel(
                                    factory =
                                        SavesSettingsViewModel.Factory(
                                            applicationContext,
                                            directoriesManager,
                                            savesManager,
                                            retrogradeDb,
                                        ),
                                ),
                        )
                    }
                    composable(
                        route = MainRoute.SETTINGS_RETRO_ACHIEVEMENTS,
                        navController = navController,
                        onHelpPressed = onHelpPressed,
                        mainUIState = mainUIState,
                    ) {
                        RetroAchievementsSettingsScreen(
                            modifier = Modifier.fillMaxSize(),
                            viewModel =
                                viewModel(
                                    factory = RetroAchievementsSettingsViewModel.Factory(applicationContext),
                                ),
                        )
                    }
                }
            }

            val liveSelectedGame =
                selectedGameState.value?.let { current ->
                    remember(current.id) { retrogradeDb.gameDao().selectByIdFlow(current.id) }
                        .collectAsState(initial = current)
                        .value ?: current
                }

            MainGameContextActions(
                selectedGameState = selectedGameState,
                liveGame = liveSelectedGame,
                shortcutSupported = gameInteractor.supportShortcuts(),
                onGamePlay = { prepareLaunch(it, KairoLaunch.NORMAL) },
                onGameQuickResume = { prepareLaunch(it, KairoLaunch.RESUME) },
                onGameRestart = { prepareLaunch(it, KairoLaunch.RESTART) },
                onFavoriteToggle = { game: Game, isFavorite: Boolean ->
                    gameInteractor.onFavoriteToggle(game, isFavorite)
                },
                onCreateShortcut = { gameInteractor.onCreateShortcut(it) },
                onSetCustomName = { game, name -> gameInteractor.onSetCustomName(game, name) },
                onClearCustomName = { game -> gameInteractor.onClearCustomName(game) },
                onSetCustomCoverUri = { game, uri -> gameInteractor.onSetCustomCoverUri(game, uri) },
                onClearCustomCoverUri = { game -> gameInteractor.onClearCustomCoverUri(game) },
            )

            if (infoDialogDisplayed.value) {
                AboutDialog(onDismiss = { infoDialogDisplayed.value = false })
            }
        }
    }

    override fun activity(): Activity = this

    // Installed only while the launcher route is visible. GameActivity owns its
    // own analog input and must never receive synthesized navigation events.
    private val stick = IndexStick()
    private var stickDevice = -1
    private var stickNavigationActive = false
    private val stickDirection = mutableStateOf<StickDirection?>(null)

    private fun releaseStick() {
        stick.reset()
        stickDirection.value = null
        stickDevice = -1
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) releaseStick()
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (!stickNavigationActive || !hasWindowFocus() || currentFocus?.onCheckIsTextEditor() == true ||
            !event.isFromSource(InputDevice.SOURCE_JOYSTICK) ||
            event.actionMasked != MotionEvent.ACTION_MOVE
        ) return super.onGenericMotionEvent(event)

        if (stickDevice != event.deviceId) releaseStick()
        stickDevice = event.deviceId
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        stickDirection.value = if (hatX != 0f || hatY != 0f) {
            stick.move(hatX, hatY)
        } else {
            stick.move(event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y))
        }
        return true
    }

    @Composable
    private fun LauncherStickNavigation(restoreRow: Boolean) {
        val focus = LocalFocusManager.current
        val input = LocalInputModeManager.current
        DisposableEffect(restoreRow) {
            stickNavigationActive = true
            onDispose {
                stickNavigationActive = false
                releaseStick()
            }
        }
        val held = stickDirection.value
        LaunchedEffect(held) {
            val direction = when (held) {
                StickDirection.LEFT -> FocusDirection.Left
                StickDirection.RIGHT -> FocusDirection.Right
                StickDirection.UP -> FocusDirection.Up
                StickDirection.DOWN -> FocusDirection.Down
                null -> return@LaunchedEffect
            }
            // The first deflection after touch restores the selected row.
            if (input.inputMode == InputMode.Touch) {
                input.requestInputMode(InputMode.Keyboard)
                if (!restoreRow) focus.moveFocus(direction)
            } else {
                focus.moveFocus(direction)
            }
            delay(350)
            while (hasWindowFocus() && currentFocus?.onCheckIsTextEditor() != true &&
                InputDevice.getDevice(stickDevice) != null && stickDirection.value == held
            ) {
                focus.moveFocus(direction)
                delay(110)
            }
            if (stickDirection.value == held) releaseStick()
        }
    }

    // A gamepad's shoulder buttons turn the main tabs (LibraryPageKeys);
    // B/X/Y/START shortcuts are handled by RetroDeckControllerKeys before Compose consumes them.
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        com.swordfish.lemuroid.app.mobile.feature.retrodeck.RetroDeckControllerKeys.handle(event) ||
            com.swordfish.lemuroid.app.mobile.feature.library.LibraryPageKeys.handle(event) ||
            super.dispatchKeyEvent(event)

    override fun isBusy(): Boolean = mainViewModel.state.value.operationInProgress ?: false

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        when (requestCode) {
            BaseGameActivity.REQUEST_PLAY_GAME -> {
                lifecycleScope.safeLaunch {
                    gameLaunchTaskHandler.handleGameFinish(
                        true,
                        this@MainActivity,
                        resultCode,
                        data,
                    )
                }
            }
        }
    }

    @dagger.Module
    abstract class Module {
        @dagger.Module
        companion object {
            @Provides
            @PerActivity
            @JvmStatic
            fun settingsInteractor(
                activity: MainActivity,
                directoriesManager: DirectoriesManager,
            ) = SettingsInteractor(activity, directoriesManager)

            @Provides
            @PerActivity
            @JvmStatic
            fun gameInteractor(
                activity: MainActivity,
                retrogradeDb: RetrogradeDatabase,
                shortcutsGenerator: ShortcutsGenerator,
                gameLauncher: GameLauncher,
                customCoverManager: CustomCoverManager,
            ) = GameInteractor(activity, retrogradeDb, false, shortcutsGenerator, gameLauncher, customCoverManager)
        }
    }
}

/** Set once the microphone question has been asked, so a refusal is never asked about again. */
