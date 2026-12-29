/*
 * RetroDeckTouchLayoutEngine.kt
 *
 * Pure console-aware fullscreen translucent virtual control layouts + true multi-touch
 * pointer router with strict Nintendo DS / 3DS touchscreen isolation.
 * Zero Android View dependencies -> 100% JVM unit-testable.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import android.view.KeyEvent
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.sin

enum class VirtualControlKind {
    DPAD,
    ANALOG_LEFT,
    ANALOG_RIGHT,
    FACE_BUTTON,
    SHOULDER_BUTTON,
    UTILITY_PILL,
    SYSTEM_MENU,
    SYSTEM_LAYOUT,
}

/** Definition of one virtual control in normalized screen coordinates [0..1]. */
data class VirtualControlSpec(
    val id: String,
    val label: String,
    val kind: VirtualControlKind,
    val keyCode: Int = KeyEvent.KEYCODE_UNKNOWN,
    val motionSource: Int = -1,
    val defaultCenterX: Float,
    val defaultCenterY: Float,
    /** Normalized width relative to screen height (keeps circular ergonomics across aspect ratios). */
    val baseSizeH: Float,
    val aspectRatio: Float = 1f,
)

/** Resolved runtime hit-box & visual bounds of a virtual control in pixel coordinates. */
data class PlacedVirtualControl(
    val spec: VirtualControlSpec,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val opacity: Float,
    val isCircular: Boolean,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun contains(
        px: Float,
        py: Float,
        graceMultiplier: Float = 1.08f,
    ): Boolean {
        if (width <= 0f || height <= 0f) return false
        return if (isCircular) {
            val dx = (px - centerX) / (width * 0.5f * graceMultiplier)
            val dy = (py - centerY) / (height * 0.5f * graceMultiplier)
            hypot(dx, dy) <= 1f
        } else {
            val padX = width * (graceMultiplier - 1f) * 0.5f
            val padY = height * (graceMultiplier - 1f) * 0.5f
            px >= left - padX && px <= right + padX && py >= top - padY && py <= bottom + padY
        }
    }

    fun normalizedDistance(
        px: Float,
        py: Float,
    ): Float {
        val rx = (width * 0.5f).coerceAtLeast(1f)
        val ry = (height * 0.5f).coerceAtLeast(1f)
        return hypot((px - centerX) / rx, (py - centerY) / ry)
    }
}

/** Builds console-specific virtual control definitions for fullscreen overlay gameplay. */
object RetroDeckTouchLayoutCatalog {
    private val DUAL_STICK_SYSTEMS = setOf("psx", "n64", "3ds")
    private val LEFT_STICK_SYSTEMS = setOf("psp", "dc", "dreamcast", "psx", "n64", "3ds", "saturn")
    private val L2_R2_SYSTEMS = setOf("psx", "dc", "dreamcast", "saturn", "n64", "3ds")
    private val SHOULDER_SYSTEMS = setOf("gba", "snes", "nds", "3ds", "psx", "psp", "n64", "dc", "dreamcast", "saturn", "lynx")
    private val FOUR_FACE_SYSTEMS = setOf("snes", "nds", "3ds", "psx", "psp", "n64", "dc", "dreamcast", "saturn", "arcade", "fbneo", "mame2003plus", "md", "genesis")

    fun controlsForSystem(
        systemId: String,
        isLandscape: Boolean,
        isDualScreen: Boolean,
    ): List<VirtualControlSpec> {
        val sys = systemId.lowercase()
        val hasLeftStick = sys in LEFT_STICK_SYSTEMS
        val hasRightStick = sys == "psx"
        val hasShoulders = sys in SHOULDER_SYSTEMS
        val hasL2R2 = sys in L2_R2_SYSTEMS
        val hasFourFace = sys in FOUR_FACE_SYSTEMS
        val isPlayStation = sys == "psx" || sys == "psp"

        val list = mutableListOf<VirtualControlSpec>()

        if (isLandscape) {
            // Left thumb zone: D-pad + optional Left Analog
            list +=
                VirtualControlSpec(
                    id = "dpad",
                    label = "D-PAD",
                    kind = VirtualControlKind.DPAD,
                    motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                    defaultCenterX = 0.115f,
                    defaultCenterY = if (hasLeftStick) 0.54f else 0.67f,
                    baseSizeH = 0.30f,
                )
            if (hasLeftStick) {
                list +=
                    VirtualControlSpec(
                        id = "analog_left",
                        label = "L-STICK",
                        kind = VirtualControlKind.ANALOG_LEFT,
                        motionSource = ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK,
                        defaultCenterX = 0.215f,
                        defaultCenterY = 0.80f,
                        baseSizeH = 0.24f,
                    )
            }

            // Right thumb zone: Face buttons + optional Right Analog
            val faceCenterX = 0.885f
            val faceCenterY =
                when {
                    hasRightStick -> 0.54f
                    isDualScreen -> 0.755f
                    else -> 0.67f
                }
            val spreadX = if (isDualScreen) 0.052f else 0.056f
            val spreadY = if (isDualScreen) 0.112f else 0.125f
            val faceSizeH = if (isDualScreen) 0.132f else 0.145f

            if (hasFourFace) {
                val labelA = if (isPlayStation) "○" else "A"
                val labelB = if (isPlayStation) "✕" else "B"
                val labelX = if (isPlayStation) "△" else "X"
                val labelY = if (isPlayStation) "□" else "Y"
                list +=
                    VirtualControlSpec(
                        id = "btn_a",
                        label = labelA,
                        kind = VirtualControlKind.FACE_BUTTON,
                        keyCode = KeyEvent.KEYCODE_BUTTON_A,
                        defaultCenterX = faceCenterX + spreadX,
                        defaultCenterY = faceCenterY,
                        baseSizeH = faceSizeH,
                    )
                list +=
                    VirtualControlSpec(
                        id = "btn_b",
                        label = labelB,
                        kind = VirtualControlKind.FACE_BUTTON,
                        keyCode = KeyEvent.KEYCODE_BUTTON_B,
                        defaultCenterX = faceCenterX,
                        defaultCenterY = faceCenterY + spreadY,
                        baseSizeH = faceSizeH,
                    )
                list +=
                    VirtualControlSpec(
                        id = "btn_x",
                        label = labelX,
                        kind = VirtualControlKind.FACE_BUTTON,
                        keyCode = KeyEvent.KEYCODE_BUTTON_X,
                        defaultCenterX = faceCenterX,
                        defaultCenterY = faceCenterY - spreadY,
                        baseSizeH = faceSizeH,
                    )
                list +=
                    VirtualControlSpec(
                        id = "btn_y",
                        label = labelY,
                        kind = VirtualControlKind.FACE_BUTTON,
                        keyCode = KeyEvent.KEYCODE_BUTTON_Y,
                        defaultCenterX = faceCenterX - spreadX,
                        defaultCenterY = faceCenterY,
                        baseSizeH = faceSizeH,
                    )
            } else {
                list +=
                    VirtualControlSpec(
                        id = "btn_a",
                        label = "A",
                        kind = VirtualControlKind.FACE_BUTTON,
                        keyCode = KeyEvent.KEYCODE_BUTTON_A,
                        defaultCenterX = faceCenterX + 0.042f,
                        defaultCenterY = faceCenterY - 0.045f,
                        baseSizeH = 0.16f,
                    )
                list +=
                    VirtualControlSpec(
                        id = "btn_b",
                        label = "B",
                        kind = VirtualControlKind.FACE_BUTTON,
                        keyCode = KeyEvent.KEYCODE_BUTTON_B,
                        defaultCenterX = faceCenterX - 0.036f,
                        defaultCenterY = faceCenterY + 0.065f,
                        baseSizeH = 0.16f,
                    )
            }

            if (hasRightStick) {
                list +=
                    VirtualControlSpec(
                        id = "analog_right",
                        label = "R-STICK",
                        kind = VirtualControlKind.ANALOG_RIGHT,
                        motionSource = ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK,
                        defaultCenterX = 0.785f,
                        defaultCenterY = 0.80f,
                        baseSizeH = 0.24f,
                    )
            }

            // Shoulders L / R and optional L2 / R2
            if (hasShoulders) {
                list +=
                    VirtualControlSpec(
                        id = "btn_l1",
                        label = "L",
                        kind = VirtualControlKind.SHOULDER_BUTTON,
                        keyCode = KeyEvent.KEYCODE_BUTTON_L1,
                        defaultCenterX = 0.085f,
                        defaultCenterY = if (isDualScreen) 0.11f else 0.12f,
                        baseSizeH = 0.095f,
                        aspectRatio = 2.0f,
                    )
                list +=
                    VirtualControlSpec(
                        id = "btn_r1",
                        label = "R",
                        kind = VirtualControlKind.SHOULDER_BUTTON,
                        keyCode = KeyEvent.KEYCODE_BUTTON_R1,
                        // On dual-screen floating right, park R cleanly clear of the top-right DS mini-screen
                        defaultCenterX = if (isDualScreen) 0.655f else 0.915f,
                        defaultCenterY = if (isDualScreen) 0.075f else 0.12f,
                        baseSizeH = if (isDualScreen) 0.078f else 0.095f,
                        aspectRatio = 2.0f,
                    )
            }
            if (hasL2R2) {
                list +=
                    VirtualControlSpec(
                        id = "btn_l2",
                        label = "L2",
                        kind = VirtualControlKind.SHOULDER_BUTTON,
                        keyCode = KeyEvent.KEYCODE_BUTTON_L2,
                        defaultCenterX = 0.085f,
                        defaultCenterY = 0.25f,
                        baseSizeH = 0.09f,
                        aspectRatio = 1.85f,
                    )
                list +=
                    VirtualControlSpec(
                        id = "btn_r2",
                        label = "R2",
                        kind = VirtualControlKind.SHOULDER_BUTTON,
                        keyCode = KeyEvent.KEYCODE_BUTTON_R2,
                        defaultCenterX = 0.915f,
                        defaultCenterY = 0.25f,
                        baseSizeH = 0.09f,
                        aspectRatio = 1.85f,
                    )
            }

            // Bottom center Start / Select
            list +=
                VirtualControlSpec(
                    id = "btn_select",
                    label = "SELECT",
                    kind = VirtualControlKind.UTILITY_PILL,
                    keyCode = KeyEvent.KEYCODE_BUTTON_SELECT,
                    defaultCenterX = 0.42f,
                    defaultCenterY = 0.92f,
                    baseSizeH = 0.075f,
                    aspectRatio = 2.4f,
                )
            list +=
                VirtualControlSpec(
                    id = "btn_start",
                    label = "START",
                    kind = VirtualControlKind.UTILITY_PILL,
                    keyCode = KeyEvent.KEYCODE_BUTTON_START,
                    defaultCenterX = 0.58f,
                    defaultCenterY = 0.92f,
                    baseSizeH = 0.075f,
                    aspectRatio = 2.4f,
                )

            // Top center compact Menu pill & optional DS Layout switch pill
            list +=
                VirtualControlSpec(
                    id = VirtualControlsConfig.BUTTON_ID_MENU,
                    label = "MENU",
                    kind = VirtualControlKind.SYSTEM_MENU,
                    keyCode = KeyEvent.KEYCODE_BUTTON_MODE,
                    defaultCenterX = if (isDualScreen) 0.455f else 0.50f,
                    defaultCenterY = 0.075f,
                    baseSizeH = 0.072f,
                    aspectRatio = 2.2f,
                )
            if (isDualScreen) {
                list +=
                    VirtualControlSpec(
                        id = VirtualControlsConfig.BUTTON_ID_LAYOUT,
                        label = "LAYOUT",
                        kind = VirtualControlKind.SYSTEM_LAYOUT,
                        defaultCenterX = 0.555f,
                        defaultCenterY = 0.075f,
                        baseSizeH = 0.072f,
                        aspectRatio = 2.3f,
                    )
            }
        } else {
            // Portrait fullscreen overlay (controls cleanly parked in bottom lower third)
            list +=
                VirtualControlSpec(
                    id = "dpad",
                    label = "D-PAD",
                    kind = VirtualControlKind.DPAD,
                    motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                    defaultCenterX = 0.22f,
                    defaultCenterY = 0.78f,
                    baseSizeH = 0.16f,
                )
            if (hasLeftStick) {
                list +=
                    VirtualControlSpec(
                        id = "analog_left",
                        label = "L-STICK",
                        kind = VirtualControlKind.ANALOG_LEFT,
                        motionSource = ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK,
                        defaultCenterX = 0.22f,
                        defaultCenterY = 0.62f,
                        baseSizeH = 0.12f,
                    )
            }
            val faceX = 0.78f
            val faceY = 0.78f
            if (hasFourFace) {
                list += VirtualControlSpec("btn_a", if (isPlayStation) "○" else "A", VirtualControlKind.FACE_BUTTON, KeyEvent.KEYCODE_BUTTON_A, defaultCenterX = faceX + 0.11f, defaultCenterY = faceY, baseSizeH = 0.075f)
                list += VirtualControlSpec("btn_b", if (isPlayStation) "✕" else "B", VirtualControlKind.FACE_BUTTON, KeyEvent.KEYCODE_BUTTON_B, defaultCenterX = faceX, defaultCenterY = faceY + 0.055f, baseSizeH = 0.075f)
                list += VirtualControlSpec("btn_x", if (isPlayStation) "△" else "X", VirtualControlKind.FACE_BUTTON, KeyEvent.KEYCODE_BUTTON_X, defaultCenterX = faceX, defaultCenterY = faceY - 0.055f, baseSizeH = 0.075f)
                list += VirtualControlSpec("btn_y", if (isPlayStation) "□" else "Y", VirtualControlKind.FACE_BUTTON, KeyEvent.KEYCODE_BUTTON_Y, defaultCenterX = faceX - 0.11f, defaultCenterY = faceY, baseSizeH = 0.075f)
            } else {
                list += VirtualControlSpec("btn_a", "A", VirtualControlKind.FACE_BUTTON, KeyEvent.KEYCODE_BUTTON_A, defaultCenterX = faceX + 0.08f, defaultCenterY = faceY - 0.02f, baseSizeH = 0.085f)
                list += VirtualControlSpec("btn_b", "B", VirtualControlKind.FACE_BUTTON, KeyEvent.KEYCODE_BUTTON_B, defaultCenterX = faceX - 0.06f, defaultCenterY = faceY + 0.04f, baseSizeH = 0.085f)
            }
            if (hasShoulders) {
                list += VirtualControlSpec("btn_l1", "L", VirtualControlKind.SHOULDER_BUTTON, KeyEvent.KEYCODE_BUTTON_L1, defaultCenterX = 0.14f, defaultCenterY = 0.65f, baseSizeH = 0.048f, aspectRatio = 2.0f)
                list += VirtualControlSpec("btn_r1", "R", VirtualControlKind.SHOULDER_BUTTON, KeyEvent.KEYCODE_BUTTON_R1, defaultCenterX = 0.86f, defaultCenterY = 0.65f, baseSizeH = 0.048f, aspectRatio = 2.0f)
            }
            if (hasL2R2) {
                list += VirtualControlSpec("btn_l2", "L2", VirtualControlKind.SHOULDER_BUTTON, KeyEvent.KEYCODE_BUTTON_L2, defaultCenterX = 0.34f, defaultCenterY = 0.65f, baseSizeH = 0.044f, aspectRatio = 1.85f)
                list += VirtualControlSpec("btn_r2", "R2", VirtualControlKind.SHOULDER_BUTTON, KeyEvent.KEYCODE_BUTTON_R2, defaultCenterX = 0.66f, defaultCenterY = 0.65f, baseSizeH = 0.044f, aspectRatio = 1.85f)
            }
            list += VirtualControlSpec("btn_select", "SELECT", VirtualControlKind.UTILITY_PILL, KeyEvent.KEYCODE_BUTTON_SELECT, defaultCenterX = 0.38f, defaultCenterY = 0.93f, baseSizeH = 0.042f, aspectRatio = 2.2f)
            list += VirtualControlSpec("btn_start", "START", VirtualControlKind.UTILITY_PILL, KeyEvent.KEYCODE_BUTTON_START, defaultCenterX = 0.62f, defaultCenterY = 0.93f, baseSizeH = 0.042f, aspectRatio = 2.2f)
            list += VirtualControlSpec(VirtualControlsConfig.BUTTON_ID_MENU, "MENU", VirtualControlKind.SYSTEM_MENU, KeyEvent.KEYCODE_BUTTON_MODE, defaultCenterX = if (isDualScreen) 0.40f else 0.50f, defaultCenterY = 0.055f, baseSizeH = 0.040f, aspectRatio = 2.2f)
            if (isDualScreen) {
                list += VirtualControlSpec(VirtualControlsConfig.BUTTON_ID_LAYOUT, "LAYOUT", VirtualControlKind.SYSTEM_LAYOUT, defaultCenterX = 0.64f, defaultCenterY = 0.055f, baseSizeH = 0.040f, aspectRatio = 2.3f)
            }
        }

        return list
    }

    /** Places visible controls in screen pixels using current config transforms and controller visibility. */
    fun placeControls(
        specs: List<VirtualControlSpec>,
        config: VirtualControlsConfig,
        widthPx: Float,
        heightPx: Float,
        controllerConnected: Boolean,
        showTouchLayoutButton: Boolean,
        includeHiddenForEditor: Boolean = false,
    ): List<PlacedVirtualControl> {
        if (widthPx <= 0f || heightPx <= 0f) return emptyList()
        return specs.mapNotNull { spec ->
            if (spec.kind == VirtualControlKind.SYSTEM_LAYOUT && !showTouchLayoutButton && !includeHiddenForEditor) {
                return@mapNotNull null
            }
            val hidden = config.isHidden(spec.id)
            if (!includeHiddenForEditor) {
                if (hidden) return@mapNotNull null
                if (controllerConnected) {
                    val keepVisible =
                        config.isKeptWithController(spec.id) ||
                            (spec.kind == VirtualControlKind.SYSTEM_LAYOUT && showTouchLayoutButton)
                    if (!keepVisible) return@mapNotNull null
                }
            }
            val tr = config.transformOf(spec.id)
            val scale = config.effectiveScale(spec.id)
            val h = heightPx * spec.baseSizeH * scale
            val w = h * spec.aspectRatio
            val cx = ((spec.defaultCenterX + tr.offsetX) * widthPx).coerceIn(w * 0.5f, (widthPx - w * 0.5f).coerceAtLeast(w * 0.5f))
            val cy = ((spec.defaultCenterY + tr.offsetY) * heightPx).coerceIn(h * 0.5f, (heightPx - h * 0.5f).coerceAtLeast(h * 0.5f))
            val circular =
                spec.kind == VirtualControlKind.FACE_BUTTON ||
                    spec.kind == VirtualControlKind.DPAD ||
                    spec.kind == VirtualControlKind.ANALOG_LEFT ||
                    spec.kind == VirtualControlKind.ANALOG_RIGHT
            PlacedVirtualControl(
                spec = spec,
                left = cx - w * 0.5f,
                top = cy - h * 0.5f,
                right = cx + w * 0.5f,
                bottom = cy + h * 0.5f,
                opacity = if (hidden) 0.18f else config.effectiveOpacity(spec.id),
                isCircular = circular,
            )
        }
    }
}

/** Output events produced by [RetroDeckMultiTouchRouter]. */
sealed interface TouchRouterEvent {
    data class Key(val keyCode: Int, val pressed: Boolean) : TouchRouterEvent

    data class Motion(val source: Int, val x: Float, val y: Float) : TouchRouterEvent

    data class DsPointer(val glX: Float, val glY: Float) : TouchRouterEvent

    data object DsPointerUp : TouchRouterEvent

    data object OpenQuickMenu : TouchRouterEvent

    data object CycleDsLayout : TouchRouterEvent
}

/**
 * Pure multi-touch router supporting simultaneous buttons, D-pad, analog sticks, and DS stylus
 * with strict pointer ownership isolation (stylus drag never triggers buttons; button press never
 * leaks to DS touch screen).
 */
class RetroDeckMultiTouchRouter(
    private val onEvents: (List<TouchRouterEvent>) -> Unit,
    private val onPhysicalDsTouchChanged: (Boolean) -> Unit = {},
) {
    private sealed interface PointerOwner {
        data class Button(var controlId: String, val isFace: Boolean) : PointerOwner

        data class Steer(val controlId: String, var dirX: Float = 0f, var dirY: Float = 0f) : PointerOwner

        data class SystemTap(val controlId: String, val kind: VirtualControlKind) : PointerOwner

        data object DsTouchScreen : PointerOwner
    }

    var placedControls: List<PlacedVirtualControl> = emptyList()
    var surfaceWidthPx: Float = 1f
    var surfaceHeightPx: Float = 1f
    var dualScreenComposition: DualScreenComposition? = null

    private val owners = mutableMapOf<Long, PointerOwner>()
    private val positions = mutableMapOf<Long, Pair<Float, Float>>()
    private var dsPointerId: Long? = null

    private var activeKeys = setOf<Int>()
    private var activeMotions = mapOf<Int, Pair<Float, Float>>()

    /** Live visual feedback state for rendering pressed buttons & stick/dpad deflection. */
    val pressedControlIds: MutableSet<String> = mutableSetOf()
    val steerVectors: MutableMap<String, Pair<Float, Float>> = mutableMapOf()

    fun onPointerDown(
        id: Long,
        px: Float,
        py: Float,
    ) {
        positions[id] = px to py
        val hit = findHitControl(px, py)
        if (hit != null) {
            owners[id] =
                when (hit.spec.kind) {
                    VirtualControlKind.DPAD,
                    VirtualControlKind.ANALOG_LEFT,
                    VirtualControlKind.ANALOG_RIGHT,
                    -> PointerOwner.Steer(hit.spec.id)

                    VirtualControlKind.SYSTEM_MENU,
                    VirtualControlKind.SYSTEM_LAYOUT,
                    -> PointerOwner.SystemTap(hit.spec.id, hit.spec.kind)

                    else -> PointerOwner.Button(hit.spec.id, hit.spec.kind == VirtualControlKind.FACE_BUTTON)
                }
            recompute()
            return
        }

        // No virtual button hit -> check DS/3DS touch screen window.
        val comp = dualScreenComposition
        if (comp != null && dsPointerId == null && surfaceWidthPx > 0f && surfaceHeightPx > 0f) {
            val normX = (px / surfaceWidthPx).coerceIn(0f, 1f)
            val normY = (py / surfaceHeightPx).coerceIn(0f, 1f)
            val mapped = comp.mapDisplayPointToPointer(normX, normY)
            if (mapped != null) {
                dsPointerId = id
                owners[id] = PointerOwner.DsTouchScreen
                onPhysicalDsTouchChanged(true)
                onEvents(listOf(TouchRouterEvent.DsPointer(mapped.first, mapped.second)))
                return
            }
        }
    }

    fun onPointerMove(
        id: Long,
        px: Float,
        py: Float,
    ) {
        val owner = owners[id] ?: return
        positions[id] = px to py

        if (owner is PointerOwner.DsTouchScreen) {
            val comp = dualScreenComposition ?: return
            if (surfaceWidthPx <= 0f || surfaceHeightPx <= 0f) return
            // Clamp stylus drag smoothly inside the touch quad so dragging near edges never breaks strokes!
            val dst = comp.touchQuad.dst
            val normX = (px / surfaceWidthPx).coerceIn(dst.left, dst.right)
            val normY = (py / surfaceHeightPx).coerceIn(dst.top, dst.bottom)
            val glX = (normX * 2f - 1f).coerceIn(-1f, 1f)
            val glY = (normY * 2f - 1f).coerceIn(-1f, 1f)
            onEvents(listOf(TouchRouterEvent.DsPointer(glX, glY)))
            return
        }

        recompute()
    }

    fun onPointerUp(id: Long) {
        val owner = owners.remove(id)
        val lastPos = positions.remove(id)

        if (owner is PointerOwner.DsTouchScreen && dsPointerId == id) {
            dsPointerId = null
            onPhysicalDsTouchChanged(false)
            onEvents(listOf(TouchRouterEvent.DsPointerUp))
            return
        }

        if (owner is PointerOwner.SystemTap && lastPos != null) {
            val ctrl = placedControls.firstOrNull { it.spec.id == owner.controlId }
            if (ctrl != null && ctrl.contains(lastPos.first, lastPos.second, graceMultiplier = 1.3f)) {
                val ev =
                    if (owner.kind == VirtualControlKind.SYSTEM_MENU) {
                        TouchRouterEvent.OpenQuickMenu
                    } else {
                        TouchRouterEvent.CycleDsLayout
                    }
                recompute()
                onEvents(listOf(ev))
                return
            }
        }

        recompute()
    }

    fun releaseAll() {
        val hadDs = dsPointerId != null
        owners.clear()
        positions.clear()
        dsPointerId = null
        pressedControlIds.clear()
        steerVectors.clear()

        val events = mutableListOf<TouchRouterEvent>()
        activeKeys.forEach { events += TouchRouterEvent.Key(it, false) }
        activeKeys = emptySet()
        activeMotions.keys.forEach { events += TouchRouterEvent.Motion(it, 0f, 0f) }
        activeMotions = emptyMap()
        if (hadDs) {
            onPhysicalDsTouchChanged(false)
            events += TouchRouterEvent.DsPointerUp
        }
        if (events.isNotEmpty()) {
            onEvents(events)
        }
    }

    private fun findHitControl(
        px: Float,
        py: Float,
    ): PlacedVirtualControl? {
        var best: PlacedVirtualControl? = null
        var bestDist = Float.POSITIVE_INFINITY
        for (ctrl in placedControls) {
            if (!ctrl.contains(px, py)) continue
            val d = ctrl.normalizedDistance(px, py)
            if (d < bestDist) {
                bestDist = d
                best = ctrl
            }
        }
        return best
    }

    private fun recompute() {
        val nextKeys = mutableSetOf<Int>()
        val nextMotions = mutableMapOf<Int, Pair<Float, Float>>()
        pressedControlIds.clear()
        steerVectors.clear()

        for ((id, owner) in owners) {
            val (px, py) = positions[id] ?: continue
            when (owner) {
                is PointerOwner.Button -> {
                    // Support sliding thumb between face buttons or pressing two adjacent face buttons simultaneously.
                    val matched =
                        if (owner.isFace) {
                            val faceHits =
                                placedControls
                                    .filter { it.spec.kind == VirtualControlKind.FACE_BUTTON && it.contains(px, py, 1.18f) }
                                    .sortedBy { it.normalizedDistance(px, py) }
                            when {
                                faceHits.size >= 2 &&
                                    (faceHits[1].normalizedDistance(px, py) - faceHits[0].normalizedDistance(px, py)) <= 0.22f ->
                                    listOf(faceHits[0], faceHits[1])
                                faceHits.isNotEmpty() -> {
                                    owner.controlId = faceHits[0].spec.id
                                    listOf(faceHits[0])
                                }
                                else -> emptyList()
                            }
                        } else {
                            val ctrl = placedControls.firstOrNull { it.spec.id == owner.controlId }
                            if (ctrl != null && ctrl.contains(px, py, 1.25f)) listOf(ctrl) else emptyList()
                        }
                    matched.forEach { ctrl ->
                        pressedControlIds += ctrl.spec.id
                        if (ctrl.spec.keyCode != KeyEvent.KEYCODE_UNKNOWN) {
                            nextKeys += ctrl.spec.keyCode
                        }
                    }
                }

                is PointerOwner.Steer -> {
                    val ctrl = placedControls.firstOrNull { it.spec.id == owner.controlId } ?: continue
                    val (vx, vy) = computeSteer(ctrl, px, py, owner.dirX, owner.dirY)
                    owner.dirX = vx
                    owner.dirY = vy
                    pressedControlIds += ctrl.spec.id
                    steerVectors[ctrl.spec.id] = vx to vy
                    if (ctrl.spec.motionSource >= 0) {
                        nextMotions[ctrl.spec.motionSource] = vx to vy
                    }
                }

                is PointerOwner.SystemTap -> {
                    pressedControlIds += owner.controlId
                }

                PointerOwner.DsTouchScreen -> Unit
            }
        }

        val events = mutableListOf<TouchRouterEvent>()
        (activeKeys - nextKeys).forEach { events += TouchRouterEvent.Key(it, false) }
        (nextKeys - activeKeys).forEach { events += TouchRouterEvent.Key(it, true) }
        activeKeys = nextKeys

        val allSources = activeMotions.keys + nextMotions.keys
        for (src in allSources) {
            val prev = activeMotions[src] ?: (0f to 0f)
            val next = nextMotions[src] ?: (0f to 0f)
            if (abs(prev.first - next.first) > 0.005f || abs(prev.second - next.second) > 0.005f) {
                events += TouchRouterEvent.Motion(src, next.first, next.second)
            }
        }
        activeMotions = nextMotions.filterValues { abs(it.first) > 0.005f || abs(it.second) > 0.005f }

        if (events.isNotEmpty()) {
            onEvents(events)
        }
    }

    private fun computeSteer(
        ctrl: PlacedVirtualControl,
        px: Float,
        py: Float,
        prevX: Float,
        prevY: Float,
    ): Pair<Float, Float> {
        val radius = (minOf(ctrl.width, ctrl.height) * 0.5f).coerceAtLeast(1f)
        val dx = (px - ctrl.centerX) / radius
        val dy = (py - ctrl.centerY) / radius
        val len = hypot(dx, dy)

        if (ctrl.spec.kind != VirtualControlKind.DPAD) {
            return if (len <= 1f) dx to dy else (dx / len) to (dy / len)
        }

        val hadDir = prevX != 0f || prevY != 0f
        val deadZone = if (hadDir) 0.16f else 0.22f
        if (len < deadZone) return 0f to 0f

        val angle = (Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 360.0) % 360.0
        val slice = ((angle + 22.5) % 360.0 / 45.0).toInt()
        val snappedRad = Math.toRadians(slice * 45.0)
        return round(cos(snappedRad)).toFloat() to round(sin(snappedRad)).toFloat()
    }
}
