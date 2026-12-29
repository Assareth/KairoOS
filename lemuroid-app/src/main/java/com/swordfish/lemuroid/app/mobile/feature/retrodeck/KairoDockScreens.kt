/*
 * KairoDockScreens.kt
 *
 * Entry point and page selector for the Kairo OS dock destinations:
 * App launcher, live Controller inspector, and State Preview Gallery.
 * Background, safe insets, global back handling, and manifest MAIN/LAUNCHER queries
 * are supplied by the host shell.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.dock.KairoAppsPage
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.dock.KairoControllerPage
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.dock.KairoGalleryPage

internal enum class DockPage {
    APPS,
    CONTROLLER,
    GALLERY,
}

@Composable
internal fun KairoDockScreen(
    page: DockPage,
    onConfigure: () -> Unit,
    onTouchLayout: () -> Unit,
    onBack: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when (page) {
            DockPage.APPS -> KairoAppsPage(onBack = onBack)
            DockPage.CONTROLLER ->
                KairoControllerPage(
                    onConfigure = onConfigure,
                    onTouchLayout = onTouchLayout,
                    onBack = onBack,
                )
            DockPage.GALLERY -> KairoGalleryPage(onBack = onBack)
        }
    }
}
