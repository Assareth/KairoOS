/*
 * RetroDeckSystemStatus.kt
 *
 * Zero-polling Android system status observer:
 * - Real wall-clock time (ACTION_TIME_TICK)
 * - Battery percentage & charging state (ACTION_BATTERY_CHANGED)
 * - Wi-Fi connectivity (ConnectivityManager.NetworkCallback)
 * - Connected physical game controller detection (InputManager.InputDeviceListener)
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.input.InputManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

@Immutable
data class RetroDeckSystemStatus(
    val clockText: String = "",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val wifiConnected: Boolean = false,
    val connectedControllerName: String? = null,
    val controllerCount: Int = 0,
    val isNintendoLayoutHint: Boolean = false,
)

@Composable
fun rememberRetroDeckSystemStatus(): RetroDeckSystemStatus {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    fun snapshot(): RetroDeckSystemStatus {
        val (pct, charging) = readBattery(context)
        val pads = connectedControllers(context)
        val first = pads.firstOrNull()?.name
        return RetroDeckSystemStatus(
            clockText = formatClockNow(),
            batteryPercent = pct,
            isCharging = charging,
            wifiConnected = isWifiConnected(context),
            connectedControllerName = first,
            controllerCount = pads.size,
            isNintendoLayoutHint = detectNintendoLayout(first),
        )
    }

    var status by remember { mutableStateOf(snapshot()) }

    DisposableEffect(context, lifecycle) {
        val mainHandler = Handler(Looper.getMainLooper())
        val active = AtomicBoolean(false)
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val inputManager = context.getSystemService(Context.INPUT_SERVICE) as? InputManager

        val timeAndBatteryReceiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    ctx: Context?,
                    intent: Intent?,
                ) {
                    if (!active.get()) return
                    when (intent?.action) {
                        Intent.ACTION_TIME_TICK,
                        Intent.ACTION_TIME_CHANGED,
                        Intent.ACTION_TIMEZONE_CHANGED,
                        -> status = status.copy(clockText = formatClockNow())
                        Intent.ACTION_BATTERY_CHANGED -> {
                            val (pct, charging) = readBatteryFromIntent(intent)
                            status = status.copy(batteryPercent = pct, isCharging = charging)
                        }
                    }
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_BATTERY_CHANGED)
            }
        val postWifiUpdate: (Boolean?) -> Unit = { explicitWifi ->
            mainHandler.post {
                if (active.get()) {
                    val connected = explicitWifi ?: isWifiConnected(context)
                    status = status.copy(wifiConnected = connected)
                }
            }
        }
        val networkCallback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    postWifiUpdate(null)
                }

                override fun onLost(network: Network) {
                    postWifiUpdate(null)
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    postWifiUpdate(networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
                }
            }
        val networkRequest =
            NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
        val deviceListener =
            object : InputManager.InputDeviceListener {
                override fun onInputDeviceAdded(deviceId: Int) = refreshControllers()

                override fun onInputDeviceRemoved(deviceId: Int) = refreshControllers()

                override fun onInputDeviceChanged(deviceId: Int) = refreshControllers()

                private fun refreshControllers() {
                    if (!active.get()) return
                    val pads = connectedControllers(context)
                    val first = pads.firstOrNull()?.name
                    status =
                        status.copy(
                            connectedControllerName = first,
                            controllerCount = pads.size,
                            isNintendoLayoutHint = detectNintendoLayout(first),
                        )
                }
            }

        fun register() {
            if (!active.compareAndSet(false, true)) return
            status = snapshot()
            context.registerReceiver(timeAndBatteryReceiver, filter)
            runCatching { connectivityManager?.registerNetworkCallback(networkRequest, networkCallback) }
            inputManager?.registerInputDeviceListener(deviceListener, mainHandler)
        }

        fun unregister() {
            if (!active.compareAndSet(true, false)) return
            runCatching { context.unregisterReceiver(timeAndBatteryReceiver) }
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
            runCatching { inputManager?.unregisterInputDeviceListener(deviceListener) }
            mainHandler.removeCallbacksAndMessages(null)
        }

        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> register()
                    Lifecycle.Event.ON_STOP -> unregister()
                    else -> Unit
                }
            }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            register()
        }

        onDispose {
            lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return status
}

fun connectedControllers(context: Context): List<InputDevice> {
    val result = mutableListOf<InputDevice>()
    for (id in InputDevice.getDeviceIds()) {
        val device = InputDevice.getDevice(id) ?: continue
        val sources = device.sources
        val isGamepad =
            (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (isGamepad && !device.isVirtual) {
            result.add(device)
        }
    }
    return result
}

private fun detectNintendoLayout(name: String?): Boolean {
    if (name.isNullOrBlank()) return false
    val lower = name.lowercase(Locale.ROOT)
    return lower.contains("nintendo") ||
        lower.contains("switch") ||
        lower.contains("joy-con") ||
        lower.contains("pro controller") ||
        lower.contains("8bitdo")
}

private fun formatClockNow(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

private fun readBattery(context: Context): Pair<Int, Boolean> {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    return readBatteryFromIntent(intent)
}

private fun readBatteryFromIntent(intent: Intent?): Pair<Int, Boolean> {
    if (intent == null) return 100 to false
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging =
        status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    return pct to charging
}

private fun isWifiConnected(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val active = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(active) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
}
