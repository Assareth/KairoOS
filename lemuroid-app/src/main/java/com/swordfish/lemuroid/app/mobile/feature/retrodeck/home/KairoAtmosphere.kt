package com.swordfish.lemuroid.app.mobile.feature.retrodeck.home

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckMotion
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class Atmosphere(val accent: Color, val art: ImageBitmap? = null)

/** Ignore black borders and neutral title text. A hue histogram avoids muddy RGB averages. */
private fun dominantAccent(bitmap: Bitmap): Color {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return KairoGlass.Accent
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val bins = FloatArray(24)
    val hsv = FloatArray(3)
    var y = 0
    while (y < height) {
        val rowOffset = y * width
        var x = 0
        while (x < width) {
            val pixel = pixels[rowOffset + x]
            if ((pixel ushr 24) >= 160) {
                AndroidColor.colorToHSV(pixel, hsv)
                if (hsv[1] > .18f && hsv[2] > .18f) {
                    bins[(hsv[0] / 15f).toInt() % 24] += hsv[1] * hsv[2]
                }
            }
            x += 3
        }
        y += 3
    }
    val bin = bins.indices.maxByOrNull { bins[it] } ?: return KairoGlass.Accent
    if (bins[bin] == 0f) return KairoGlass.Accent
    return Color(AndroidColor.HSVToColor(floatArrayOf(bin * 15f + 7.5f, .52f, 1f)))
}

private suspend fun loadAtmosphere(context: Context, url: String, side: Int): Atmosphere? {
    val request = ImageRequest.Builder(context).data(url).size(320, 320).allowHardware(false).build()
    val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
    val source = (result.drawable as? BitmapDrawable)?.bitmap ?: return null
    return withContext(Dispatchers.Default) {
        // Filtered downsample + bilinear upscale soften only the backdrop, never the cover.
        val ratio = side.toFloat() / maxOf(source.width, source.height)
        val small = Bitmap.createScaledBitmap(
            source, (source.width * ratio).toInt().coerceAtLeast(1),
            (source.height * ratio).toInt().coerceAtLeast(1), true,
        )
        Atmosphere(dominantAccent(small), small.asImageBitmap())
    }
}

@Composable
internal fun KairoAtmosphere(game: Game?, reduced: Boolean, content: @Composable BoxScope.() -> Unit) {
    val context = LocalContext.current.applicationContext
    val palette = RetroDeckTheme.palette
    val fallback = remember(palette) { Atmosphere(palette.accent) }
    val cache = remember { LruCache<String, Atmosphere>(6) }
    val side = remember(context) {
        if ((context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice) 64 else 160
    }
    val url = if (reduced) null else game?.displayCoverUrl()
    var scene by remember { mutableStateOf(fallback) }
    LaunchedEffect(url, fallback) {
        if (url.isNullOrBlank()) {
            scene = fallback
        } else {
            scene = cache.get(url) ?: run {
                delay(85)
                loadAtmosphere(context, url, side)?.also { cache.put(url, it) } ?: fallback
            }
        }
    }
    val dark = palette.bgTop == Color.Black
    Box(Modifier.fillMaxSize().background(palette.bgTop)) {
        if (!reduced) {
            Crossfade(scene, Modifier.fillMaxSize(), tween(RetroDeckMotion.ArtMs), label = "atmosphere") { layer ->
                val edge = if (dark) Color.Black else KairoGlass.BackdropDeep
                val middle = lerp(KairoGlass.BackdropMid, layer.accent, if (dark) .08f else .31f)
                val backdropBrush = remember(edge, middle) { Brush.verticalGradient(listOf(edge, middle, edge)) }
                val vignetteBrush = remember(edge) {
                    Brush.verticalGradient(listOf(edge.copy(alpha = .55f), Color.Transparent, edge.copy(alpha = .7f)))
                }
                Box(Modifier.fillMaxSize().background(backdropBrush)) {
                    layer.art?.let {
                        Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (dark) .12f else .27f)
                    }
                    Box(Modifier.fillMaxSize().background(vignetteBrush))
                }
            }
        }
        CompositionLocalProvider(LocalKairoAccent provides (if (reduced) palette.accent else scene.accent)) {
            content()
        }
    }
}
