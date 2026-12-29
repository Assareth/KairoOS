/*
 * RetroDeckControllerEngine.kt
 *
 * Native Android Controller Detection Engine for RetroDeck OS.
 * Identifies USB-C telescopic controllers (GameSir X5 Lite, G8, X2/X2s, Razer Kishi,
 * Backbone One), Bluetooth controllers, Xbox/PlayStation pads, and generic USB HID devices
 * using native Android InputManager & InputDevice capability APIs.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckGlyphStyle
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

enum class ControllerFamily(val label: String) {
    GAMESIR_X5_LITE("GameSir X5 Lite"),
    GAMESIR_G8("GameSir G8"),
    GAMESIR_X2("GameSir X2 / X2s"),
    GAMESIR_OTHER("GameSir"),
    RAZER_KISHI("Razer Kishi"),
    BACKBONE_ONE("Backbone One"),
    XBOX("Xbox Controller"),
    PLAYSTATION("PlayStation DualSense / DualShock"),
    NINTENDO_PRO("Nintendo / Switch"),
    GENERIC_BLUETOOTH("Bluetooth Gamepad"),
    GENERIC_USB_HID("USB HID Controller"),
}

enum class ControllerTransport(val label: String) {
    USB_C("USB-C"),
    BLUETOOTH("Bluetooth"),
    UNKNOWN("HID"),
}

/** Pure descriptor of a detected physical controller and its hardware capabilities. */
data class DetectedControllerProfile(
    val deviceId: Int,
    val descriptor: String,
    val rawName: String,
    val displayName: String,
    val family: ControllerFamily,
    val transport: ControllerTransport,
    val vendorId: Int,
    val productId: Int,
    val recommendedGlyphStyle: RetroDeckGlyphStyle,
    val hasRightAnalogStick: Boolean,
    val hasAnalogTriggers: Boolean,
    val hasL3R3: Boolean,
    val hasRumble: Boolean,
    val recommendedShortcutKeyCode: Int,
)

/** High-level connection state observed during gameplay. */
data class ControllerConnectionEvent(
    val controllers: List<DetectedControllerProfile>,
    val newlyConnected: DetectedControllerProfile? = null,
    val newlyDisconnected: DetectedControllerProfile? = null,
) {
    val hasPhysicalController: Boolean get() = controllers.isNotEmpty()
    val primaryController: DetectedControllerProfile? get() = controllers.firstOrNull()
}

object RetroDeckControllerEngine {
    // Well-known USB/Bluetooth Vendor IDs
    const val VID_GAMESIR = 0x3537
    const val VID_GAMESIR_ALT = 0x11C0
    const val VID_MICROSOFT = 0x045E
    const val VID_SONY = 0x054C
    const val VID_RAZER = 0x1532
    const val VID_BACKBONE = 0x358A
    const val VID_NINTENDO = 0x057E
    const val VID_8BITDO = 0x2DC8

    private val BLACKLISTED_NAMES =
        setOf(
            "virtual-search",
            "uinput-fpc",
            "sec_touchscreen",
            "gpio-keys",
        )

    /** Pure profile matcher — 100% unit-testable on JVM without Android InputDevice mocks. */
    fun classifyProfile(
        deviceId: Int,
        descriptor: String,
        rawName: String,
        vendorId: Int,
        productId: Int,
        hasRightAnalogStick: Boolean,
        hasAnalogTriggers: Boolean,
        hasL3R3: Boolean,
        hasRumble: Boolean,
        isBluetoothHint: Boolean = false,
    ): DetectedControllerProfile {
        val lower = rawName.lowercase()

        val family =
            when {
                lower.contains("x5") && (lower.contains("gamesir") || lower.contains("lite") || vendorId == VID_GAMESIR) ->
                    ControllerFamily.GAMESIR_X5_LITE
                lower.contains("gamesir") && lower.contains("g8") ->
                    ControllerFamily.GAMESIR_G8
                lower.contains("gamesir") && (lower.contains("x2") || lower.contains("x2s")) ->
                    ControllerFamily.GAMESIR_X2
                lower.contains("gamesir") || vendorId == VID_GAMESIR || vendorId == VID_GAMESIR_ALT ->
                    ControllerFamily.GAMESIR_OTHER
                lower.contains("kishi") || vendorId == VID_RAZER ->
                    ControllerFamily.RAZER_KISHI
                lower.contains("backbone") || vendorId == VID_BACKBONE ->
                    ControllerFamily.BACKBONE_ONE
                vendorId == VID_SONY || lower.contains("dualsense") || lower.contains("dualshock") ||
                    (lower.contains("wireless controller") && vendorId == VID_SONY) ->
                    ControllerFamily.PLAYSTATION
                vendorId == VID_NINTENDO || lower.contains("pro controller") || lower.contains("joy-con") ->
                    ControllerFamily.NINTENDO_PRO
                vendorId == VID_MICROSOFT || lower.contains("xbox") || lower.contains("x-box") ->
                    ControllerFamily.XBOX
                isBluetoothHint || lower.contains("bluetooth") || lower.contains("wireless") || vendorId == VID_8BITDO ->
                    ControllerFamily.GENERIC_BLUETOOTH
                else ->
                    ControllerFamily.GENERIC_USB_HID
            }

        val transport =
            when {
                family == ControllerFamily.GAMESIR_X5_LITE ||
                    family == ControllerFamily.GAMESIR_G8 ||
                    family == ControllerFamily.GAMESIR_X2 ||
                    family == ControllerFamily.RAZER_KISHI ||
                    family == ControllerFamily.BACKBONE_ONE ->
                    if (isBluetoothHint || lower.contains("bt") || lower.contains("bluetooth")) {
                        ControllerTransport.BLUETOOTH
                    } else {
                        ControllerTransport.USB_C
                    }
                isBluetoothHint || lower.contains("bluetooth") || lower.contains("wireless") ->
                    ControllerTransport.BLUETOOTH
                vendorId > 0 ->
                    ControllerTransport.USB_C
                else ->
                    ControllerTransport.UNKNOWN
            }

        val displayName =
            when (family) {
                ControllerFamily.GAMESIR_X5_LITE -> "GameSir X5 Lite"
                ControllerFamily.GAMESIR_G8 -> "GameSir G8"
                ControllerFamily.GAMESIR_X2 -> if (lower.contains("x2s")) "GameSir X2s" else "GameSir X2"
                ControllerFamily.GAMESIR_OTHER -> rawName.ifBlank { "GameSir Controller" }
                ControllerFamily.RAZER_KISHI -> "Razer Kishi"
                ControllerFamily.BACKBONE_ONE -> "Backbone One"
                ControllerFamily.XBOX -> rawName.ifBlank { "Xbox Controller" }
                ControllerFamily.PLAYSTATION ->
                    when {
                        lower.contains("dualsense") -> "PlayStation DualSense"
                        lower.contains("dualshock") -> "PlayStation DualShock 4"
                        else -> "PlayStation Controller"
                    }
                ControllerFamily.NINTENDO_PRO -> rawName.ifBlank { "Nintendo Controller" }
                ControllerFamily.GENERIC_BLUETOOTH -> rawName.ifBlank { "Bluetooth Controller" }
                ControllerFamily.GENERIC_USB_HID -> rawName.ifBlank { "USB HID Controller" }
            }

        val glyphStyle =
            when (family) {
                ControllerFamily.NINTENDO_PRO -> RetroDeckGlyphStyle.NINTENDO
                else -> RetroDeckGlyphStyle.XBOX
            }

        val recommendedShortcut =
            when {
                hasAnalogTriggers -> KeyEvent.KEYCODE_BUTTON_L2
                hasL3R3 -> KeyEvent.KEYCODE_BUTTON_THUMBL
                else -> KeyEvent.KEYCODE_BUTTON_L2
            }

        return DetectedControllerProfile(
            deviceId = deviceId,
            descriptor = descriptor,
            rawName = rawName,
            displayName = displayName,
            family = family,
            transport = transport,
            vendorId = vendorId,
            productId = productId,
            recommendedGlyphStyle = glyphStyle,
            hasRightAnalogStick = hasRightAnalogStick,
            hasAnalogTriggers = hasAnalogTriggers,
            hasL3R3 = hasL3R3,
            hasRumble = hasRumble,
            recommendedShortcutKeyCode = recommendedShortcut,
        )
    }

    /** Checks whether a live Android InputDevice qualifies as a playable physical game controller. */
    fun isPlayableController(device: InputDevice): Boolean {
        if (device.isVirtual) return false
        if (device.name in BLACKLISTED_NAMES) return false
        val sources = device.sources
        val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        val isJoystick = (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (!isGamepad && !isJoystick) return false

        val hasFaceButtons =
            device.hasKeys(
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_B,
            ).all { it }
        return hasFaceButtons && device.controllerNumber > 0
    }

    fun inspectDevice(device: InputDevice): DetectedControllerProfile {
        val axes = device.motionRanges.map { it.axis }.toSet()
        val hasRightStick =
            (MotionEvent.AXIS_Z in axes && MotionEvent.AXIS_RZ in axes) ||
                (MotionEvent.AXIS_RX in axes && MotionEvent.AXIS_RY in axes)
        val hasTriggers =
            MotionEvent.AXIS_LTRIGGER in axes ||
                MotionEvent.AXIS_RTRIGGER in axes ||
                MotionEvent.AXIS_BRAKE in axes ||
                MotionEvent.AXIS_THROTTLE in axes ||
                device.hasKeys(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2).any { it }
        val hasL3R3 = device.hasKeys(KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR).any { it }
        val hasRumble =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                device.vibratorManager.vibratorIds.isNotEmpty()
            } else {
                @Suppress("DEPRECATION")
                device.vibrator.hasVibrator()
            }
        val descriptor = device.descriptor.orEmpty()
        val isBtHint =
            descriptor.contains("bluetooth", ignoreCase = true) ||
                device.name.contains("bluetooth", ignoreCase = true) ||
                device.name.contains("wireless", ignoreCase = true)

        return classifyProfile(
            deviceId = device.id,
            descriptor = descriptor,
            rawName = device.name.orEmpty(),
            vendorId = device.vendorId,
            productId = device.productId,
            hasRightAnalogStick = hasRightStick,
            hasAnalogTriggers = hasTriggers,
            hasL3R3 = hasL3R3,
            hasRumble = hasRumble,
            isBluetoothHint = isBtHint,
        )
    }

    fun scanConnectedControllers(): List<DetectedControllerProfile> =
        runCatching {
            InputDevice.getDeviceIds()
                .map { id -> InputDevice.getDevice(id) }
                .filterNotNull()
                .filter { device -> isPlayableController(device) }
                .sortedBy { device -> device.controllerNumber }
                .map { device -> inspectDevice(device) }
        }.getOrDefault(emptyList())

    /**
     * Event-driven Flow emitting connection/disconnection transitions via native InputDeviceListener
     * with zero polling.
     */
    fun observeControllers(context: Context): Flow<ControllerConnectionEvent> =
        callbackFlow {
            val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
            var previous = scanConnectedControllers()
            trySend(ControllerConnectionEvent(controllers = previous))

            fun emitDiff() {
                val current = scanConnectedControllers()
                val prevById = previous.associateBy { it.deviceId }
                val currById = current.associateBy { it.deviceId }
                val added = current.firstOrNull { it.deviceId !in prevById }
                val removed = previous.firstOrNull { it.deviceId !in currById }
                if (added != null || removed != null || current.size != previous.size) {
                    previous = current
                    trySend(
                        ControllerConnectionEvent(
                            controllers = current,
                            newlyConnected = added,
                            newlyDisconnected = removed,
                        ),
                    )
                }
            }

            val listener =
                object : InputManager.InputDeviceListener {
                    override fun onInputDeviceAdded(deviceId: Int) = emitDiff()

                    override fun onInputDeviceRemoved(deviceId: Int) = emitDiff()

                    override fun onInputDeviceChanged(deviceId: Int) = emitDiff()
                }

            inputManager.registerInputDeviceListener(listener, Handler(Looper.getMainLooper()))
            awaitClose {
                inputManager.unregisterInputDeviceListener(listener)
            }
        }.distinctUntilChanged()
}
