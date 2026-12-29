package com.swordfish.lemuroid.app.mobile.feature.game

import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuActivity
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay.GameDisplayModeController
import com.swordfish.lemuroid.app.shared.game.BaseGameActivity
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel

class GameActivity : BaseGameActivity() {
    // The console skin shows at once while the game loads, instead of a spinner on an empty screen.
    override val showsScreenWhileLoading: Boolean = true

    private lateinit var displayModeController: GameDisplayModeController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        displayModeController = GameDisplayModeController(this)
        displayModeController.applyWindowPreferences()
        // Android holds finger moves back until the next frame is drawn, then hands them over in a
        // batch: a thumb sliding across the d-pad or onto the next button reached the game up to a
        // frame late. Games want every move as it happens.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.decorView.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_POINTER)
        }
    }

    fun attachGameSurfaceView(surfaceView: SurfaceView) {
        if (::displayModeController.isInitialized) {
            displayModeController.attachSurfaceView(surfaceView)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::displayModeController.isInitialized) {
            displayModeController.onResume()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::displayModeController.isInitialized) {
            displayModeController.onResume()
        }
    }

    override fun onPause() {
        if (::displayModeController.isInitialized) {
            displayModeController.onPause()
        }
        super.onPause()
    }

    override fun onDestroy() {
        if (::displayModeController.isInitialized) {
            displayModeController.release()
        }
        super.onDestroy()
    }

    @Composable
    override fun GameScreen(viewModel: BaseGameScreenViewModel) {
        MobileGameScreen(viewModel)
    }

    override fun getDialogClass() = GameMenuActivity::class.java
}
