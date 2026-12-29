/*
 * KairoControllerPage.kt
 *
 * Live detected controller inventory (zero polling via InputDeviceListener) and real-time key
 * feedback. Key observation uses onPreviewKeyEvent returning false so B/BACK and navigation keys
 * are never trapped. Provides actions for controller settings and touch layout / skins.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.dock

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.system.connectedControllers
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.kairoGlass
import java.util.Locale

private const val MAX_HISTORY_ITEMS = 8

@Immutable
private data class DetectedControllerInfo(
    val id: Int,
    val name: String,
    val descriptorKey: String,
    val usbId: String,
    val kindLabel: String,
    val hasRumble: Boolean,
)

@Immutable
private data class ObservedKeyFeedback(
    val id: Long,
    val label: String,
    val keyCode: Int,
    val isDown: Boolean,
    val deviceName: String,
    val repeatCount: Int,
)

@Composable
internal fun KairoControllerPage(
    onConfigure: () -> Unit,
    onTouchLayout: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext

    var devices by remember(appContext) {
        mutableStateOf(readControllerInfos(appContext))
    }
    var activeKeyCodes by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var lastEvent by remember { mutableStateOf<ObservedKeyFeedback?>(null) }
    var history by remember { mutableStateOf<List<ObservedKeyFeedback>>(emptyList()) }
    val eventCounter = remember { longArrayOf(0L) }

    // Event-driven device listener scoped to ON_START/ON_STOP (zero background wakeups).
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(appContext, lifecycle) {
        val inputManager = appContext.getSystemService(Context.INPUT_SERVICE) as? InputManager
        var registered = false
        val listener =
            object : InputManager.InputDeviceListener {
                override fun onInputDeviceAdded(deviceId: Int) = refresh()

                override fun onInputDeviceRemoved(deviceId: Int) = refresh()

                override fun onInputDeviceChanged(deviceId: Int) = refresh()

                private fun refresh() {
                    devices = readControllerInfos(appContext)
                }
            }
        fun register() {
            if (registered) return
            registered = true
            devices = readControllerInfos(appContext)
            inputManager?.registerInputDeviceListener(listener, null)
        }
        fun unregister() {
            if (!registered) return
            registered = false
            runCatching { inputManager?.unregisterInputDeviceListener(listener) }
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

    val recordKeyEvent: (KeyEvent) -> Boolean = { native ->
        val action = native.action
        if (action == KeyEvent.ACTION_DOWN || action == KeyEvent.ACTION_UP) {
            val code = native.keyCode
            val isDown = action == KeyEvent.ACTION_DOWN
            activeKeyCodes =
                if (isDown) {
                    activeKeyCodes + code
                } else {
                    activeKeyCodes - code
                }

            val feedback =
                ObservedKeyFeedback(
                    id = ++eventCounter[0],
                    label = formatKeyLabel(code),
                    keyCode = code,
                    isDown = isDown,
                    deviceName = native.device?.name?.takeIf { it.isNotBlank() } ?: "Dispositivo input",
                    repeatCount = native.repeatCount,
                )
            lastEvent = feedback
            if (isDown && native.repeatCount == 0) {
                history = (listOf(feedback) + history).take(MAX_HISTORY_ITEMS)
            }
        }
        // Always return false so B, BACK, DPAD, A, and volume keys are never trapped.
        false
    }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { keyEvent -> recordKeyEvent(keyEvent.nativeKeyEvent) },
    ) {
        val compact = maxWidth < 620.dp
        val horizontalPadding = if (compact) 12.dp else 20.dp
        val scrollState = rememberScrollState()

        Column(modifier = Modifier.fillMaxSize()) {
            val subtitle =
                when (devices.size) {
                    0 -> "Nessun controller fisico rilevato"
                    1 -> "1 controller connesso · ${devices.first().name}"
                    else -> "${devices.size} controller connessi"
                }

            KairoDockHeader(
                title = "Controller",
                subtitle = subtitle,
                icon = Icons.Filled.SportsEsports,
                onBack = onBack,
                compact = compact,
            )

            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(
                            start = horizontalPadding,
                            end = horizontalPadding,
                            top = 4.dp,
                            bottom = 20.dp,
                        ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Prominent actions row for controller settings and touch layout / skins.
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        KairoGlassActionButton(
                            label = "Impostazioni controller",
                            icon = Icons.Filled.Settings,
                            onClick = onConfigure,
                            highlighted = true,
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        KairoGlassActionButton(
                            label = "Layout e skin touch",
                            icon = Icons.Filled.TouchApp,
                            onClick = onTouchLayout,
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        KairoGlassActionButton(
                            label = "Impostazioni controller",
                            icon = Icons.Filled.Settings,
                            onClick = onConfigure,
                            highlighted = true,
                            modifier = Modifier.weight(1f),
                        )
                        KairoGlassActionButton(
                            label = "Layout e skin touch",
                            icon = Icons.Filled.TouchApp,
                            onClick = onTouchLayout,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (compact) {
                    DetectedDevicesPanel(
                        devices = devices,
                        compact = true,
                    )
                    LiveKeyFeedbackPanel(
                        activeKeyCodes = activeKeyCodes,
                        lastEvent = lastEvent,
                        history = history,
                        compact = true,
                        onClear = {
                            history = emptyList()
                            lastEvent = null
                        },
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        DetectedDevicesPanel(
                            devices = devices,
                            compact = false,
                            modifier = Modifier.weight(1f),
                        )
                        LiveKeyFeedbackPanel(
                            activeKeyCodes = activeKeyCodes,
                            lastEvent = lastEvent,
                            history = history,
                            compact = false,
                            onClear = {
                                history = emptyList()
                                lastEvent = null
                            },
                            modifier = Modifier.weight(1.1f),
                        )
                    }
                }

                // Helpful non-trapping status caption
                Text(
                    text = "B torna indietro senza essere bloccato · I tasti ricevuti vengono mostrati in tempo reale.",
                    color = KairoGlass.Secondary,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun DetectedDevicesPanel(
    devices: List<DetectedControllerInfo>,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .kairoGlass(active = false, radius = KairoGlass.Radius)
                .padding(horizontal = if (compact) 14.dp else 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Dispositivi rilevati",
                color = KairoGlass.Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            KairoDockMetaBadge(
                text = "${devices.size}",
                color = if (devices.isNotEmpty()) palette.success else KairoGlass.Secondary,
            )
        }

        if (devices.isEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SportsEsports,
                    contentDescription = null,
                    tint = KairoGlass.Secondary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text =
                        "Nessun gamepad fisico collegato. Connetti un controller Bluetooth o USB-C: " +
                            "comparirà qui automaticamente.",
                    color = KairoGlass.Secondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        } else {
            devices.forEach { device ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .kairoGlass(active = false, radius = 12.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(palette.success),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = device.name,
                            color = KairoGlass.Ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            KairoDockMetaBadge(text = device.kindLabel, color = accent)
                            KairoDockMetaBadge(text = device.usbId, color = KairoGlass.Secondary)
                            if (device.hasRumble) {
                                KairoDockMetaBadge(text = "RUMBLE", color = palette.success)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveKeyFeedbackPanel(
    activeKeyCodes: Set<Int>,
    lastEvent: ObservedKeyFeedback?,
    history: List<ObservedKeyFeedback>,
    compact: Boolean,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalKairoAccent.current
    val palette = RetroDeckTheme.palette
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .kairoGlass(active = focused || activeKeyCodes.isNotEmpty(), radius = KairoGlass.Radius)
                .kairoFocusRing(focused = focused, accent = accent, radius = KairoGlass.Radius)
                .focusable(interactionSource = interactionSource)
                .padding(horizontal = if (compact) 14.dp else 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Feedback tasti live",
                color = KairoGlass.Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (activeKeyCodes.isNotEmpty()) {
                KairoDockMetaBadge(text = "${activeKeyCodes.size} ATTIVI", color = accent)
            } else {
                KairoDockMetaBadge(text = "IN ASCOLTO", color = KairoGlass.Secondary)
            }
        }

        // Primary live readout
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .kairoGlass(active = lastEvent?.isDown == true, radius = 12.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            val event = lastEvent
            if (event == null) {
                Text(
                    text = "Premi un tasto del controller o della tastiera per vedere codice e dispositivo.",
                    color = KairoGlass.Secondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = event.label,
                            color = if (event.isDown) accent else KairoGlass.Ink,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        KairoDockMetaBadge(
                            text = if (event.isDown) "DOWN" else "UP",
                            color = if (event.isDown) palette.success else KairoGlass.Secondary,
                        )
                    }
                    Text(
                        text =
                            "code=${event.keyCode} · ${event.deviceName}" +
                                if (event.repeatCount > 0) " · repeat=${event.repeatCount}" else "",
                        color = KairoGlass.Secondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Currently held keys
        if (activeKeyCodes.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                activeKeyCodes.sorted().forEach { code ->
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        modifier =
                            Modifier
                                .border(1.5.dp, accent, shape)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = formatKeyLabel(code),
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }

        // Recent history chips
        if (history.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Cronologia recente",
                    color = KairoGlass.Secondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
                KairoClearHistoryAction(onClick = onClear)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                history.forEach { item ->
                    KairoDockMetaBadge(
                        text = item.label,
                        color = KairoGlass.Ink.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}

@Composable
private fun KairoClearHistoryAction(onClick: () -> Unit) {
    val accent = LocalKairoAccent.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(6.dp)
    Text(
        text = "Svuota",
        color = accent,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier =
            Modifier
                .clip(shape)
                .kairoFocusRing(focused = focused, pressed = pressed, accent = accent, radius = 6.dp)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

private fun readControllerInfos(context: Context): List<DetectedControllerInfo> =
    connectedControllers(context)
        .sortedWith(compareBy<InputDevice> { it.name.lowercase(Locale.ROOT) }.thenBy { it.id })
        .map { device ->
            val sources = device.sources
            val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            val isJoystick = (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            val kind =
                when {
                    isGamepad && isJoystick -> "GAMEPAD+STICK"
                    isGamepad -> "GAMEPAD"
                    isJoystick -> "JOYSTICK"
                    else -> "INPUT"
                }
            val usbId = String.format(Locale.ROOT, "%04X:%04X", device.vendorId, device.productId)
            val hasRumble =
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        device.vibratorManager.defaultVibrator.hasVibrator()
                    } else {
                        @Suppress("DEPRECATION")
                        device.vibrator.hasVibrator()
                    }
                }.getOrDefault(false)

            DetectedControllerInfo(
                id = device.id,
                name = device.name.ifBlank { "Controller #${device.id}" },
                descriptorKey = device.descriptor.orEmpty().ifBlank { "${device.id}" },
                usbId = usbId,
                kindLabel = kind,
                hasRumble = hasRumble,
            )
        }

private fun formatKeyLabel(keyCode: Int): String =
    when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_A -> "A"
        KeyEvent.KEYCODE_BUTTON_B -> "B"
        KeyEvent.KEYCODE_BUTTON_X -> "X"
        KeyEvent.KEYCODE_BUTTON_Y -> "Y"
        KeyEvent.KEYCODE_BUTTON_L1 -> "L1"
        KeyEvent.KEYCODE_BUTTON_R1 -> "R1"
        KeyEvent.KEYCODE_BUTTON_L2 -> "L2"
        KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
        KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
        KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
        KeyEvent.KEYCODE_BUTTON_START -> "START"
        KeyEvent.KEYCODE_BUTTON_SELECT -> "SELECT"
        KeyEvent.KEYCODE_BUTTON_MODE -> "HOME"
        KeyEvent.KEYCODE_DPAD_UP -> "DPAD ↑"
        KeyEvent.KEYCODE_DPAD_DOWN -> "DPAD ↓"
        KeyEvent.KEYCODE_DPAD_LEFT -> "DPAD ←"
        KeyEvent.KEYCODE_DPAD_RIGHT -> "DPAD →"
        KeyEvent.KEYCODE_DPAD_CENTER -> "DPAD OK"
        KeyEvent.KEYCODE_BACK -> "BACK"
        KeyEvent.KEYCODE_ENTER -> "ENTER"
        KeyEvent.KEYCODE_SPACE -> "SPACE"
        else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
    }
