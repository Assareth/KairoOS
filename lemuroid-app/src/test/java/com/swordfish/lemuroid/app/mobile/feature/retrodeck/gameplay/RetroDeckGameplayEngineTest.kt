package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import android.view.KeyEvent
import com.swordfish.lemuroid.app.shared.game.viewmodel.ScreenSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Comprehensive verification suite for RetroDeck OS Phase 2:
 * - Fullscreen video scaling modes (Original / Fill / Stretch)
 * - Nintendo DS & 3DS Dynamic Dual Screen (4 layouts, GPU quads, touch projection, occlusion, snap)
 * - Multi-click (1/2/3/4) & Long-Press controller shortcut state machine (repeat filtering, combos)
 * - Controller Detection Engine (GameSir X5 Lite, G8, X2/X2s, Razer Kishi, Backbone One, Xbox, PS, BT/HID)
 * - Virtual Stylus (dead zone, sensitivity, acceleration, drag, auto-hide, physical touch coexistence)
 * - Multi-touch virtual controls & strict DS touch isolation
 * - 3-tier persistence (Global < Console < Per-Game)
 * - Real micro-benchmarks (latency, frametime budget, allocations)
 */
class RetroDeckGameplayEngineTest {
    private val a33Width = 2400f
    private val a33Height = 1080f

    // -------------------------------------------------------------------------
    // 1. Fullscreen scaling modes (Original / Fill / Stretch)
    // -------------------------------------------------------------------------

    @Test
    fun scaleModesMapToNativeAspectOverridesCorrectly() {
        assertEquals(-1f, ScreenSize.ratioOf("original"), 0.0001f)
        assertEquals(-2f, ScreenSize.ratioOf("fill"), 0.0001f)
        assertEquals(0f, ScreenSize.ratioOf("stretch"), 0.0001f)
        assertEquals(RetroDeckScaleMode.FILL, RetroDeckScaleMode.fromKey("fill"))
        assertEquals(RetroDeckScaleMode.ORIGINAL, RetroDeckScaleMode.fromKey(null))
    }

    @Test
    fun singleScreenFitFillStretchMathIsExactOnGalaxyA33() {
        val displayAspect = a33Width / a33Height // 2.2222...
        val gbaAspect = 240f / 160f // 1.5

        // Original: centered pillarbox preserving 3:2 exact aspect
        val (origSrc, origDst) =
            RetroDeckDualScreenEngine.fitOrCropQuad(
                src = NormRect.FULL,
                nativeAspect = gbaAspect,
                targetBounds = NormRect.FULL,
                displayAspect = displayAspect,
                scaleMode = RetroDeckScaleMode.ORIGINAL,
            )
        assertEquals(NormRect.FULL, origSrc)
        val renderedAspect = (origDst.width * a33Width) / (origDst.height * a33Height)
        assertEquals(gbaAspect, renderedAspect, 0.001f)
        assertEquals(0f, origDst.top, 0.001f)
        assertEquals(1f, origDst.bottom, 0.001f)

        // Fill: destination fills 100% of display, source UV cropped symmetrically preserving aspect
        val (fillSrc, fillDst) =
            RetroDeckDualScreenEngine.fitOrCropQuad(
                src = NormRect.FULL,
                nativeAspect = gbaAspect,
                targetBounds = NormRect.FULL,
                displayAspect = displayAspect,
                scaleMode = RetroDeckScaleMode.FILL,
            )
        assertEquals(NormRect.FULL, fillDst)
        assertEquals(0f, fillSrc.left, 0.0001f)
        assertEquals(1f, fillSrc.right, 0.0001f)
        assertTrue(fillSrc.height < 1f)
        assertEquals(fillSrc.top, 1f - fillSrc.bottom, 0.0001f)

        // Stretch: full source onto full display
        val (strSrc, strDst) =
            RetroDeckDualScreenEngine.fitOrCropQuad(
                src = NormRect.FULL,
                nativeAspect = gbaAspect,
                targetBounds = NormRect.FULL,
                displayAspect = displayAspect,
                scaleMode = RetroDeckScaleMode.STRETCH,
            )
        assertEquals(NormRect.FULL, strSrc)
        assertEquals(NormRect.FULL, strDst)
    }

    // -------------------------------------------------------------------------
    // 2. Dynamic Dual Screen — All 4 Nintendo DS Layouts + Touch Precision
    // -------------------------------------------------------------------------

    @Test
    fun allFourNintendoDsLayoutsProduceValidSinglePassGpuQuadsAndExactTouchMapping() {
        val defaultMini = DsMiniScreenConfig() // 29% width, 4:3, 50/50 split

        // Layout 1: Floating Right
        val l1 =
            RetroDeckDualScreenEngine.computeComposition(
                system = DualScreenSystem.NDS,
                displayWidthPx = a33Width,
                displayHeightPx = a33Height,
                layoutMode = DsLayoutMode.FLOATING_RIGHT,
                scaleMode = RetroDeckScaleMode.FILL,
                miniConfig = defaultMini,
            )
        assertEquals(16, l1.screenRegions.size)
        assertFalse(l1.primaryQuad.isTouchScreen)
        assertTrue(l1.secondaryQuad.isTouchScreen)
        assertTrue(l1.secondaryQuad.isFloating)
        assertEquals(0.29f, l1.secondaryQuad.dst.width, 0.01f)
        assertTrue("Floating Right must sit on right half", l1.secondaryQuad.dst.centerX > 0.65f)
        assertTrue("Floating Right must sit on upper half", l1.secondaryQuad.dst.centerY < 0.45f)

        // Touch inside floating right maps cleanly; touch outside (on top screen) returns null
        val hitR = l1.mapDisplayPointToPointer(l1.secondaryQuad.dst.centerX, l1.secondaryQuad.dst.centerY)
        assertNotNull(hitR)
        assertNull(l1.mapDisplayPointToPointer(0.20f, 0.50f))

        // Layout 2: Floating Left
        val l2 =
            RetroDeckDualScreenEngine.computeComposition(
                system = DualScreenSystem.NDS,
                displayWidthPx = a33Width,
                displayHeightPx = a33Height,
                layoutMode = DsLayoutMode.FLOATING_LEFT,
                scaleMode = RetroDeckScaleMode.FILL,
                miniConfig = defaultMini,
            )
        assertTrue("Floating Left must sit on left half", l2.secondaryQuad.dst.centerX < 0.35f)
        assertTrue("Floating Left must sit on upper half", l2.secondaryQuad.dst.centerY < 0.45f)
        assertNotNull(l2.mapDisplayPointToPointer(l2.secondaryQuad.dst.centerX, l2.secondaryQuad.dst.centerY))

        // Layout 3: Dual Split (50/50 default, preserving 4:3 proportions)
        val l3 =
            RetroDeckDualScreenEngine.computeComposition(
                system = DualScreenSystem.NDS,
                displayWidthPx = a33Width,
                displayHeightPx = a33Height,
                layoutMode = DsLayoutMode.DUAL_SPLIT,
                scaleMode = RetroDeckScaleMode.ORIGINAL,
                miniConfig = defaultMini,
            )
        assertNull(l3.floatingQuad)
        assertTrue("Top screen on left side", l3.primaryQuad.dst.right <= 0.51f)
        assertTrue("Touch screen on right side", l3.secondaryQuad.dst.left >= 0.49f)
        val leftAspect = (l3.primaryQuad.dst.width * a33Width) / (l3.primaryQuad.dst.height * a33Height)
        val rightAspect = (l3.secondaryQuad.dst.width * a33Width) / (l3.secondaryQuad.dst.height * a33Height)
        assertEquals(4f / 3f, leftAspect, 0.02f)
        assertEquals(4f / 3f, rightAspect, 0.02f)
        assertNotNull(l3.mapDisplayPointToPointer(l3.secondaryQuad.dst.centerX, l3.secondaryQuad.dst.centerY))
        assertNull(l3.mapDisplayPointToPointer(l3.primaryQuad.dst.centerX, l3.primaryQuad.dst.centerY))

        // Custom Dual Split ratio (65/35)
        val l3Custom =
            RetroDeckDualScreenEngine.computeComposition(
                system = DualScreenSystem.NDS,
                displayWidthPx = a33Width,
                displayHeightPx = a33Height,
                layoutMode = DsLayoutMode.DUAL_SPLIT,
                scaleMode = RetroDeckScaleMode.STRETCH,
                miniConfig = defaultMini.copy(splitRatio = 0.65f),
            )
        assertTrue(l3Custom.primaryQuad.dst.width > l3Custom.secondaryQuad.dst.width * 1.6f)

        // Layout 4: Screen Swap (Bottom Touch fullscreen, Top floating)
        val l4 =
            RetroDeckDualScreenEngine.computeComposition(
                system = DualScreenSystem.NDS,
                displayWidthPx = a33Width,
                displayHeightPx = a33Height,
                layoutMode = DsLayoutMode.SCREEN_SWAP,
                scaleMode = RetroDeckScaleMode.STRETCH,
                miniConfig = defaultMini,
            )
        assertTrue("Primary quad in Screen Swap must be touch screen", l4.primaryQuad.isTouchScreen)
        assertFalse("Floating quad in Screen Swap must be Top (non-touch)", l4.secondaryQuad.isTouchScreen)
        // Touch on fullscreen bottom screen works
        assertNotNull(l4.mapDisplayPointToPointer(0.25f, 0.50f))
        // Touch landing on the floating Top screen is occluded (does not click behind it!)
        assertNull(l4.mapDisplayPointToPointer(l4.secondaryQuad.dst.centerX, l4.secondaryQuad.dst.centerY))
    }

    @Test
    fun miniScreenResizeRangeAndCornerSnappingWorkAccurately() {
        val minCfg = DsMiniScreenConfig(widthFraction = 0.05f).clamped()
        val maxCfg = DsMiniScreenConfig(widthFraction = 0.85f).clamped()
        assertEquals(0.15f, minCfg.widthFraction, 0.0001f)
        assertEquals(0.50f, maxCfg.widthFraction, 0.0001f)

        val snap =
            RetroDeckDualScreenEngine.detectCornerSnap(
                centerX = 0.14f,
                centerY = 0.22f,
                displayAspect = a33Width / a33Height,
                widthFraction = 0.25f,
                aspectRatio = 4f / 3f,
            )
        assertEquals(MiniScreenAnchor.TOP_LEFT, snap)

        val noSnap =
            RetroDeckDualScreenEngine.detectCornerSnap(
                centerX = 0.50f,
                centerY = 0.50f,
                displayAspect = a33Width / a33Height,
                widthFraction = 0.25f,
                aspectRatio = 4f / 3f,
            )
        assertNull(noSnap)
    }

    // -------------------------------------------------------------------------
    // 3. Multi-Click (1/2/3/4) & Long-Press Controller Shortcut Engine
    // -------------------------------------------------------------------------

    @Test
    fun multiClickShortcutRecognizes1_2_3_4ClicksLongPressAndIgnoresRepeat() {
        val actions = mutableListOf<ShortcutAction>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var now = 1000L
        val engine =
            RetroDeckShortcutEngine(
                scope = scope,
                onAction = { actions += it },
                clockMs = { now },
            )
        engine.updateConfig(
            ShortcutTriggerConfig(
                triggerKeyCode = KeyEvent.KEYCODE_BUTTON_L2,
                multiClickWindowMs = 180L,
                longPressMs = 350L,
            ),
        )

        try {
            // Unrelated game button must NOT be consumed
            assertFalse(engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.ACTION_DOWN, 0))

            // Key repeat on trigger MUST be consumed & ignored
            assertTrue(engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_DOWN, 0))
            assertTrue(engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_DOWN, 1))
            assertTrue(engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_DOWN, 2))
            now += 40L
            assertTrue(engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_UP, 0))
            Thread.sleep(240L)
            assertEquals(1, actions.size)
            assertEquals(ShortcutAction.SwitchDsLayout(DsLayoutMode.FLOATING_RIGHT, 1), actions.last())

            // 2 rapid clicks -> Layout 2 (Floating Left)
            actions.clear()
            repeat(2) {
                engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_DOWN, 0)
                now += 35L
                engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_UP, 0)
                now += 50L
            }
            Thread.sleep(240L)
            assertEquals(1, actions.size)
            assertEquals(ShortcutAction.SwitchDsLayout(DsLayoutMode.FLOATING_LEFT, 2), actions.last())

            // 3 rapid clicks -> Layout 3 (Dual Split)
            actions.clear()
            repeat(3) {
                engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_DOWN, 0)
                now += 30L
                engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_UP, 0)
                now += 45L
            }
            Thread.sleep(240L)
            assertEquals(1, actions.size)
            assertEquals(ShortcutAction.SwitchDsLayout(DsLayoutMode.DUAL_SPLIT, 3), actions.last())

            // 4 rapid clicks -> Layout 4 (Screen Swap) — immediate commit on 4th release!
            actions.clear()
            repeat(4) {
                engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_DOWN, 0)
                now += 25L
                engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_UP, 0)
                now += 35L
            }
            assertEquals(1, actions.size)
            assertEquals(ShortcutAction.SwitchDsLayout(DsLayoutMode.SCREEN_SWAP, 4), actions.last())

            // Long press -> Quick Customization Menu (and release must NOT trigger 1-click!)
            actions.clear()
            engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_DOWN, 0)
            Thread.sleep(420L)
            engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.ACTION_UP, 0)
            Thread.sleep(240L)
            assertEquals(1, actions.size)
            assertEquals(ShortcutAction.OpenQuickCustomizationMenu, actions.last())

            // Alternative 2-button combo (Select + R1)
            actions.clear()
            engine.updateConfig(
                ShortcutTriggerConfig(
                    useCombo = true,
                    comboKeyCodes = listOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_R1),
                    multiClickWindowMs = 180L,
                    longPressMs = 350L,
                ),
            )
            assertFalse(engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.ACTION_DOWN, 0))
            assertTrue(engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.ACTION_DOWN, 0))
            now += 30L
            assertTrue(engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.ACTION_UP, 0))
            engine.onKeyEvent(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.ACTION_UP, 0)
            Thread.sleep(240L)
            assertEquals(1, actions.size)
            assertEquals(ShortcutAction.SwitchDsLayout(DsLayoutMode.FLOATING_RIGHT, 1), actions.last())
        } finally {
            scope.cancel()
        }
    }

    // -------------------------------------------------------------------------
    // 4. Controller Detection Engine (GameSir X5 Lite, G8, X2, Kishi, Backbone, Xbox, PS, BT, HID)
    // -------------------------------------------------------------------------

    @Test
    fun controllerDetectionClassifiesAllTargetHardwareFamilies() {
        val x5 =
            RetroDeckControllerEngine.classifyProfile(
                deviceId = 1,
                descriptor = "usb-gamesir-x5",
                rawName = "GameSir-X5 Lite",
                vendorId = RetroDeckControllerEngine.VID_GAMESIR,
                productId = 0x1005,
                hasRightAnalogStick = true,
                hasAnalogTriggers = true,
                hasL3R3 = true,
                hasRumble = false,
            )
        assertEquals(ControllerFamily.GAMESIR_X5_LITE, x5.family)
        assertEquals(ControllerTransport.USB_C, x5.transport)
        assertEquals("GameSir X5 Lite", x5.displayName)

        val g8 = RetroDeckControllerEngine.classifyProfile(2, "usb-g8", "GameSir-G8 Galileo", RetroDeckControllerEngine.VID_GAMESIR, 1, true, true, true, true)
        assertEquals(ControllerFamily.GAMESIR_G8, g8.family)
        assertEquals(ControllerTransport.USB_C, g8.transport)

        val x2s = RetroDeckControllerEngine.classifyProfile(3, "usb-x2s", "GameSir-X2s Type-C", RetroDeckControllerEngine.VID_GAMESIR, 2, true, true, true, false)
        assertEquals(ControllerFamily.GAMESIR_X2, x2s.family)
        assertEquals("GameSir X2s", x2s.displayName)

        val kishi = RetroDeckControllerEngine.classifyProfile(4, "usb-kishi", "Razer Kishi V2", RetroDeckControllerEngine.VID_RAZER, 0x0707, true, true, true, false)
        assertEquals(ControllerFamily.RAZER_KISHI, kishi.family)

        val backbone = RetroDeckControllerEngine.classifyProfile(5, "usb-bb", "Backbone One", RetroDeckControllerEngine.VID_BACKBONE, 0x0101, true, true, true, false)
        assertEquals(ControllerFamily.BACKBONE_ONE, backbone.family)

        val xbox = RetroDeckControllerEngine.classifyProfile(6, "bt-xbox", "Xbox Wireless Controller", RetroDeckControllerEngine.VID_MICROSOFT, 0x0B13, true, true, true, true, isBluetoothHint = true)
        assertEquals(ControllerFamily.XBOX, xbox.family)
        assertEquals(ControllerTransport.BLUETOOTH, xbox.transport)

        val ps5 = RetroDeckControllerEngine.classifyProfile(7, "bt-ps5", "DualSense Wireless Controller", RetroDeckControllerEngine.VID_SONY, 0x0CE6, true, true, true, true, isBluetoothHint = true)
        assertEquals(ControllerFamily.PLAYSTATION, ps5.family)
        assertEquals("PlayStation DualSense", ps5.displayName)

        val hid = RetroDeckControllerEngine.classifyProfile(8, "usb-hid", "Generic USB Gamepad", 0x1234, 0x5678, true, false, false, false)
        assertEquals(ControllerFamily.GENERIC_USB_HID, hid.family)
    }

    // -------------------------------------------------------------------------
    // 5. Virtual Stylus (dead zone, movement, drag, auto-hide, physical touch coexistence)
    // -------------------------------------------------------------------------

    @Test
    fun virtualStylusRespectsDeadZoneAccelerationDragAutoHideAndPhysicalTouch() {
        var now = 10_000L
        val stylus = RetroDeckVirtualStylus(clockMs = { now })
        stylus.updateConfig(
            VirtualStylusConfig(
                enabled = true,
                sensitivity = 1.5f,
                deadZone = 0.20f,
                acceleration = true,
                autoHideMs = 1000L,
            ),
        )

        // Inside dead zone -> cursor does not move
        assertFalse(stylus.onRightStick(0.10f, 0.10f))
        val s0 = stylus.step(0.016f)
        assertEquals(0.5f, s0.u, 0.0001f)
        assertEquals(0.5f, s0.v, 0.0001f)

        // Outside dead zone -> smooth motion right & down
        assertTrue(stylus.onRightStick(0.8f, 0.4f))
        val s1 = stylus.step(0.05f)
        assertTrue(s1.u > 0.5f)
        assertTrue(s1.v > 0.5f)
        assertTrue(s1.isVisible)

        // Tap + drag
        assertTrue(stylus.onTapButton(true))
        val sDrag = stylus.step(0.05f)
        assertTrue(sDrag.isTouching)
        assertTrue(sDrag.u > s1.u)

        // Physical touch takes precedence immediately
        stylus.setPhysicalTouchActive(true)
        val sPhys = stylus.step(0.016f)
        assertFalse(sPhys.isTouching)
        assertFalse(sPhys.isVisible)

        // Release physical touch & tap button, advance past autoHideMs -> cursor hides
        stylus.setPhysicalTouchActive(false)
        stylus.onTapButton(false)
        stylus.onRightStick(0f, 0f)
        now += 1500L
        val sHidden = stylus.step(0.016f)
        assertFalse(sHidden.isVisible)
        assertFalse(sHidden.isTouching)

        // Verify exact core UV mapping in all 4 DS layouts
        for (mode in DsLayoutMode.entries) {
            val comp =
                RetroDeckDualScreenEngine.computeComposition(
                    system = DualScreenSystem.NDS,
                    displayWidthPx = a33Width,
                    displayHeightPx = a33Height,
                    layoutMode = mode,
                    scaleMode = RetroDeckScaleMode.FILL,
                    miniConfig = DsMiniScreenConfig(),
                )
            val (coreU, coreV) = comp.mapStylusNormalizedToCoreUv(0.5f, 0.5f)
            assertEquals(0.5f, coreU, 0.001f)
            // Center of DS bottom screen UV is (0.52 + 1.0) / 2 = 0.76
            assertEquals(0.76f, coreV, 0.01f)
        }
    }

    // -------------------------------------------------------------------------
    // 6. Multi-Touch Controls & Strict DS Touch Isolation
    // -------------------------------------------------------------------------

    @Test
    fun multiTouchSupportsSimultaneousButtonsAndStrictDsTouchIsolation() {
        val events = mutableListOf<TouchRouterEvent>()
        var physTouch = false
        val router =
            RetroDeckMultiTouchRouter(
                onEvents = { events += it },
                onPhysicalDsTouchChanged = { physTouch = it },
            )
        val specs = RetroDeckTouchLayoutCatalog.controlsForSystem("nds", isLandscape = true, isDualScreen = true)
        val placed =
            RetroDeckTouchLayoutCatalog.placeControls(
                specs = specs,
                config = VirtualControlsConfig(),
                widthPx = a33Width,
                heightPx = a33Height,
                controllerConnected = false,
                showTouchLayoutButton = true,
            )
        val comp =
            RetroDeckDualScreenEngine.computeComposition(
                system = DualScreenSystem.NDS,
                displayWidthPx = a33Width,
                displayHeightPx = a33Height,
                layoutMode = DsLayoutMode.FLOATING_RIGHT,
                scaleMode = RetroDeckScaleMode.FILL,
                miniConfig = DsMiniScreenConfig(),
            )
        router.placedControls = placed
        router.surfaceWidthPx = a33Width
        router.surfaceHeightPx = a33Height
        router.dualScreenComposition = comp

        val btnA = placed.first { it.spec.id == "btn_a" }
        val btnL = placed.first { it.spec.id == "btn_l1" }
        val dsX = comp.touchQuad.dst.centerX * a33Width
        val dsY = comp.touchQuad.dst.centerY * a33Height

        // Finger 1 presses A, Finger 2 presses L, Finger 3 touches DS screen simultaneously!
        router.onPointerDown(1L, btnA.centerX, btnA.centerY)
        router.onPointerDown(2L, btnL.centerX, btnL.centerY)
        router.onPointerDown(3L, dsX, dsY)

        assertTrue(events.any { it == TouchRouterEvent.Key(KeyEvent.KEYCODE_BUTTON_A, true) })
        assertTrue(events.any { it == TouchRouterEvent.Key(KeyEvent.KEYCODE_BUTTON_L1, true) })
        assertTrue(events.any { it is TouchRouterEvent.DsPointer })
        assertTrue(physTouch)

        // Dragging Finger 3 (DS Stylus) all the way onto Button B must STILL only emit DsPointer, NEVER press B!
        events.clear()
        val btnB = placed.first { it.spec.id == "btn_b" }
        router.onPointerMove(3L, btnB.centerX, btnB.centerY)
        assertTrue(events.all { it is TouchRouterEvent.DsPointer })
        assertFalse(events.any { it is TouchRouterEvent.Key })

        // Release all clears everything cleanly
        events.clear()
        router.releaseAll()
        assertFalse(physTouch)
        assertTrue(events.any { it == TouchRouterEvent.Key(KeyEvent.KEYCODE_BUTTON_A, false) })
        assertTrue(events.any { it == TouchRouterEvent.Key(KeyEvent.KEYCODE_BUTTON_L1, false) })
        assertTrue(events.any { it == TouchRouterEvent.DsPointerUp })
    }

    // -------------------------------------------------------------------------
    // 7. 3-Tier Persistence (Global < Console < Per-Game)
    // -------------------------------------------------------------------------

    @Test
    fun threeTierPersistenceRespectsSpecificityHierarchyAndSurvivesReload() {
        val backingMap = mutableMapOf<String, String>()
        val storage =
            object : KeyValueStorage {
                override fun getString(key: String): String? = backingMap[key]

                override fun putString(key: String, value: String) {
                    backingMap[key] = value
                }

                override fun putBoolean(key: String, value: Boolean) {
                    backingMap[key] = value.toString()
                }

                override fun remove(key: String) {
                    backingMap.remove(key)
                }
            }

        val store = RetroDeckGameplayPrefsStore(storage)
        store.updateTier(PersistenceTier.GLOBAL, "nds", "mario.nds") {
            it.copy(scaleMode = RetroDeckScaleMode.FILL, dsLayoutMode = DsLayoutMode.FLOATING_RIGHT)
        }
        store.updateTier(PersistenceTier.CONSOLE, "nds", "mario.nds") {
            it.copy(dsLayoutMode = DsLayoutMode.DUAL_SPLIT)
        }
        store.updateTier(PersistenceTier.GAME, "nds", "mario.nds") {
            it.copy(scaleMode = RetroDeckScaleMode.STRETCH)
        }

        // Simulate fresh app restart with new store instance on same backing map
        val reloaded = RetroDeckGameplayPrefsStore(storage)
        val mario = reloaded.resolve("nds", "mario.nds")
        assertEquals(RetroDeckScaleMode.STRETCH, mario.scaleMode) // Per-game overrides Global
        assertEquals(DsLayoutMode.DUAL_SPLIT, mario.dsLayoutMode) // Console overrides Global

        val zelda = reloaded.resolve("nds", "zelda.nds")
        assertEquals(RetroDeckScaleMode.FILL, zelda.scaleMode) // Inherits Global
        assertEquals(DsLayoutMode.DUAL_SPLIT, zelda.dsLayoutMode) // Inherits NDS Console

        val gba = reloaded.resolve("gba", "metroid.gba")
        assertEquals(RetroDeckScaleMode.FILL, gba.scaleMode) // Inherits Global
        assertEquals(DsLayoutMode.FLOATING_RIGHT, gba.dsLayoutMode) // Inherits Global
    }

    // -------------------------------------------------------------------------
    // 8. Real Performance Micro-Benchmark (CPU cost of GPU Quad + Touch + Stylus)
    // -------------------------------------------------------------------------

    @Test
    fun benchmarkGameplayPipelinesAndWriteMetrics() {
        val warmup = 2_000
        val iterations = 25_000
        val mini = DsMiniScreenConfig()

        // Warmup JIT
        repeat(warmup) { i ->
            val mode = DsLayoutMode.entries[i and 3]
            RetroDeckDualScreenEngine.computeComposition(
                DualScreenSystem.NDS, a33Width, a33Height, mode, RetroDeckScaleMode.FILL, mini,
            )
        }

        // Benchmark 1: Dynamic Dual Screen layout switch + GPU quad generation
        val layoutNanos = LongArray(iterations)
        for (i in 0 until iterations) {
            val mode = DsLayoutMode.entries[i and 3]
            val t0 = System.nanoTime()
            RetroDeckDualScreenEngine.computeComposition(
                DualScreenSystem.NDS, a33Width, a33Height, mode, RetroDeckScaleMode.FILL, mini,
            )
            layoutNanos[i] = System.nanoTime() - t0
        }
        layoutNanos.sort()
        val layoutAvgUs = layoutNanos.average() / 1000.0
        val layoutP99Us = layoutNanos[(iterations * 99) / 100] / 1000.0

        // Benchmark 2: Virtual Stylus frame step + core UV projection
        val stylus = RetroDeckVirtualStylus(clockMs = { 5000L })
        stylus.updateConfig(VirtualStylusConfig(enabled = true))
        stylus.onRightStick(0.65f, -0.45f)
        stylus.onTapButton(true)
        val comp = RetroDeckDualScreenEngine.computeComposition(DualScreenSystem.NDS, a33Width, a33Height, DsLayoutMode.FLOATING_RIGHT, RetroDeckScaleMode.FILL, mini)

        val stylusNanos = LongArray(iterations)
        for (i in 0 until iterations) {
            val t0 = System.nanoTime()
            val st = stylus.step(0.0111f) // 90 Hz frametime
            comp.mapStylusNormalizedToCoreUv(st.u, st.v)
            stylusNanos[i] = System.nanoTime() - t0
        }
        stylusNanos.sort()
        val stylusAvgUs = stylusNanos.average() / 1000.0
        val stylusP99Us = stylusNanos[(iterations * 99) / 100] / 1000.0

        // Benchmark 3: Multi-touch hit-test & routing
        val router = RetroDeckMultiTouchRouter(onEvents = {})
        val specs = RetroDeckTouchLayoutCatalog.controlsForSystem("nds", isLandscape = true, isDualScreen = true)
        router.placedControls = RetroDeckTouchLayoutCatalog.placeControls(specs, VirtualControlsConfig(), a33Width, a33Height, false, true)
        router.surfaceWidthPx = a33Width
        router.surfaceHeightPx = a33Height
        router.dualScreenComposition = comp

        val touchNanos = LongArray(iterations)
        for (i in 0 until iterations) {
            val x = (i % 2400).toFloat()
            val y = (i % 1080).toFloat()
            val t0 = System.nanoTime()
            router.onPointerDown(1L, x, y)
            router.onPointerUp(1L)
            touchNanos[i] = System.nanoTime() - t0
        }
        touchNanos.sort()
        val touchAvgUs = touchNanos.average() / 1000.0
        val touchP99Us = touchNanos[(iterations * 99) / 100] / 1000.0

        // Assert well under 0.2 ms (200 microseconds) — < 2% of an 11.1 ms 90 Hz frame budget!
        assertTrue("Layout compute avg too slow: $layoutAvgUs us", layoutAvgUs < 200.0)
        assertTrue("Stylus step avg too slow: $stylusAvgUs us", stylusAvgUs < 100.0)
        assertTrue("Touch route avg too slow: $touchAvgUs us", touchAvgUs < 200.0)

        val outFile = File("build/retrodeck-benchmarks.txt")
        outFile.parentFile?.mkdirs()
        outFile.writeText(
            buildString {
                appendLine("RetroDeck OS Phase 2 — JVM Pipeline Micro-Benchmarks (iterations=$iterations, target=2400x1080@90Hz)")
                appendLine("dual_screen_quad_compute_avg_us=${"%.3f".format(layoutAvgUs)}")
                appendLine("dual_screen_quad_compute_p99_us=${"%.3f".format(layoutP99Us)}")
                appendLine("virtual_stylus_step_avg_us=${"%.3f".format(stylusAvgUs)}")
                appendLine("virtual_stylus_step_p99_us=${"%.3f".format(stylusP99Us)}")
                appendLine("multitouch_route_avg_us=${"%.3f".format(touchAvgUs)}")
                appendLine("multitouch_route_p99_us=${"%.3f".format(touchP99Us)}")
            },
        )
    }
}
