package com.swordfish.lemuroid.app.mobile.feature.retrodeck.gameplay

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Exports and validates exact Galaxy A33 5G (2400x1080) layout geometry snapshots directly from the
 * production engines ([RetroDeckDualScreenEngine] & [RetroDeckTouchLayoutCatalog]) for NDS and N3DS.
 * Note: despite the historical class name, this test validates geometry/hit-target bounds only,
 * NOT rendered OpenGL/Compose pixels.
 */
class RetroDeckScreenshotRenderTest {
    private val w = 2400f
    private val h = 1080f

    @Test
    fun exportAndValidateAllPhase2SceneSnapshots() {
        val scenes = JSONArray()

        scenes.put(
            buildScene(
                id = "01_ds_layout_floating_right",
                mode = DsLayoutMode.FLOATING_RIGHT,
                scaleMode = RetroDeckScaleMode.FILL,
                controllerConnected = true,
                editorMode = null,
                badge = "Layout 1 • Floating Right (GameSir X5 Lite USB-C)",
                showStylus = false,
            ),
        )
        scenes.put(
            buildScene(
                id = "02_ds_layout_floating_left",
                mode = DsLayoutMode.FLOATING_LEFT,
                scaleMode = RetroDeckScaleMode.FILL,
                controllerConnected = true,
                editorMode = null,
                badge = "Layout 2 • Floating Left (2 Click Shortcut)",
                showStylus = false,
            ),
        )
        scenes.put(
            buildScene(
                id = "03_ds_layout_dual_split",
                mode = DsLayoutMode.DUAL_SPLIT,
                scaleMode = RetroDeckScaleMode.ORIGINAL,
                controllerConnected = true,
                editorMode = null,
                badge = "Layout 3 • Dual Split 50/50 (3 Click Shortcut • Original 4:3)",
                showStylus = false,
            ),
        )
        scenes.put(
            buildScene(
                id = "04_ds_layout_screen_swap",
                mode = DsLayoutMode.SCREEN_SWAP,
                scaleMode = RetroDeckScaleMode.FILL,
                controllerConnected = true,
                editorMode = null,
                badge = "Layout 4 • Screen Swap (4 Click Shortcut • Touch Fullscreen + Virtual Stylus)",
                showStylus = true,
            ),
        )
        scenes.put(
            buildScene(
                id = "05_touchscreen_mode_fullscreen",
                mode = DsLayoutMode.FLOATING_RIGHT,
                scaleMode = RetroDeckScaleMode.FILL,
                controllerConnected = false,
                editorMode = null,
                badge = "Modalita Touchscreen • Nessun Controller • Opacita 33%",
                showStylus = false,
            ),
        )
        scenes.put(
            buildScene(
                id = "06_virtual_controls_editor",
                mode = DsLayoutMode.FLOATING_RIGHT,
                scaleMode = RetroDeckScaleMode.FILL,
                controllerConnected = false,
                editorMode = "TOUCH_EDITOR",
                badge = "EDITOR CONTROLLI VIRTUALI • Selezionato: A (Scala 115% • Opacita 40%)",
                showStylus = false,
            ),
        )

        val root =
            JSONObject()
                .put("width", w.toInt())
                .put("height", h.toInt())
                .put("scenes", scenes)

        val outFile = File("build/retrodeck-layout-snapshots.json")
        outFile.parentFile?.mkdirs()
        outFile.writeText(root.toString(2))
        assertTrue(outFile.exists() && outFile.length() > 500L)
    }

    @Test
    fun allFourNintendo3dsLayoutsProduceValidBoundsAndTouchProjection() {
        val miniCfg = DsMiniScreenConfig()
        for (mode in DsLayoutMode.entries) {
            for (scale in RetroDeckScaleMode.entries) {
                val comp =
                    RetroDeckDualScreenEngine.computeComposition(
                        system = DualScreenSystem.N3DS,
                        displayWidthPx = w,
                        displayHeightPx = h,
                        layoutMode = mode,
                        scaleMode = scale,
                        miniConfig = miniCfg,
                    )
                assertEquals("Expected 2 quads for 3DS $mode/$scale", 2, comp.quads.size)
                for (q in comp.quads) {
                    assertTrue("3DS quad X out of bounds in $mode/$scale", q.dst.left >= -0.001f && q.dst.right <= 1.001f)
                    assertTrue("3DS quad Y out of bounds in $mode/$scale", q.dst.top >= -0.001f && q.dst.bottom <= 1.001f)
                    assertTrue("3DS src X out of bounds in $mode/$scale", q.src.left >= -0.001f && q.src.right <= 1.001f)
                    assertTrue("3DS src Y out of bounds in $mode/$scale", q.src.top >= -0.001f && q.src.bottom <= 1.001f)
                }
                val touchCenter = comp.mapDisplayPointToPointer(comp.touchQuad.dst.centerX, comp.touchQuad.dst.centerY)
                if (mode != DsLayoutMode.SCREEN_SWAP) {
                    assertTrue("3DS touch quad center must resolve in $mode/$scale", touchCenter != null)
                }
            }
        }
    }

    private fun buildScene(
        id: String,
        mode: DsLayoutMode,
        scaleMode: RetroDeckScaleMode,
        controllerConnected: Boolean,
        editorMode: String?,
        badge: String,
        showStylus: Boolean,
    ): JSONObject {
        val miniCfg = DsMiniScreenConfig()
        val comp =
            RetroDeckDualScreenEngine.computeComposition(
                system = DualScreenSystem.NDS,
                displayWidthPx = w,
                displayHeightPx = h,
                layoutMode = mode,
                scaleMode = scaleMode,
                miniConfig = miniCfg,
            )

        assertEquals(2, comp.quads.size)
        val quadsArr = JSONArray()
        for (q in comp.quads) {
            assertTrue("Quad out of horizontal bounds in $id", q.dst.left >= -0.001f && q.dst.right <= 1.001f)
            assertTrue("Quad out of vertical bounds in $id", q.dst.top >= -0.001f && q.dst.bottom <= 1.001f)
            quadsArr.put(
                JSONObject()
                    .put("label", q.label)
                    .put("isTouch", q.isTouchScreen)
                    .put("isFloating", q.isFloating)
                    .put("left", (q.dst.left * w).toDouble())
                    .put("top", (q.dst.top * h).toDouble())
                    .put("right", (q.dst.right * w).toDouble())
                    .put("bottom", (q.dst.bottom * h).toDouble()),
            )
        }

        val touchCfg =
            if (editorMode == "TOUCH_EDITOR") {
                VirtualControlsConfig().updateButton("btn_a", VirtualButtonTransform(scale = 1.15f, opacity = 0.40f))
            } else {
                VirtualControlsConfig()
            }
        val specs = RetroDeckTouchLayoutCatalog.controlsForSystem("nds", isLandscape = true, isDualScreen = true)
        val placed =
            RetroDeckTouchLayoutCatalog.placeControls(
                specs = specs,
                config = touchCfg,
                widthPx = w,
                heightPx = h,
                controllerConnected = controllerConnected,
                showTouchLayoutButton = true,
                includeHiddenForEditor = editorMode == "TOUCH_EDITOR",
            )

        val ctrlsArr = JSONArray()
        for (c in placed) {
            assertTrue("Control out of screen bounds in $id: ${c.spec.id}", c.left >= -1f && c.right <= w + 1f && c.top >= -1f && c.bottom <= h + 1f)
            ctrlsArr.put(
                JSONObject()
                    .put("id", c.spec.id)
                    .put("label", c.spec.label)
                    .put("kind", c.spec.kind.name)
                    .put("left", c.left.toDouble())
                    .put("top", c.top.toDouble())
                    .put("right", c.right.toDouble())
                    .put("bottom", c.bottom.toDouble())
                    .put("opacity", c.opacity.toDouble())
                    .put("circular", c.isCircular),
            )
        }

        val sceneObj =
            JSONObject()
                .put("id", id)
                .put("badge", badge)
                .put("layoutMode", mode.name)
                .put("scaleMode", scaleMode.name)
                .put("controllerConnected", controllerConnected)
                .put("editorMode", editorMode ?: "")
                .put("quads", quadsArr)
                .put("controls", ctrlsArr)

        if (showStylus) {
            val (nx, ny) = comp.mapStylusNormalizedToDisplay(0.36f, 0.54f)
            sceneObj.put(
                "stylus",
                JSONObject()
                    .put("x", (nx * w).toDouble())
                    .put("y", (ny * h).toDouble()),
            )
        }

        return sceneObj
    }
}
