/*
 * KairoAppsPage.kt
 *
 * Displays actual user-launchable Android activities via queryIntentActivities (MAIN/LAUNCHER),
 * with no QUERY_ALL_PACKAGES requirement. Labels and bounded icons load lazily off the main thread,
 * sorting is deterministic, and launch failures are handled safely without crashes.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.dock

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.kairoGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private const val APP_ICON_MAX_PX = 112
private const val APP_ICON_CACHE_ENTRIES = 72

@Immutable
private data class LaunchableAppEntry(
    val key: String,
    val component: ComponentName,
    val packageName: String,
    val fallbackLabel: String,
    val sortKey: String,
    val resolveInfo: ResolveInfo,
)

@Composable
internal fun KairoAppsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val packageManager = remember(appContext) { appContext.packageManager }
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current

    var reloadVersion by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var apps by remember { mutableStateOf<List<LaunchableAppEntry>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var focusedPackage by remember { mutableStateOf<String?>(null) }

    val labelCache = remember { mutableStateMapOf<String, String>() }
    val iconCache = remember { LruCache<String, ImageBitmap>(APP_ICON_CACHE_ENTRIES) }

    // Refresh automatically when packages are added, removed, or replaced while visible.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(appContext, lifecycle) {
        var registered = false
        var stoppedOnce = false
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    ctx: Context?,
                    intent: Intent?,
                ) {
                    val pkg = intent?.data?.schemeSpecificPart
                    if (!pkg.isNullOrBlank()) {
                        labelCache.keys.filter { it.startsWith("$pkg/") }.forEach { key ->
                            labelCache.remove(key)
                            iconCache.remove(key)
                        }
                    }
                    reloadVersion++
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addDataScheme("package")
            }
        fun register() {
            if (registered) return
            registered = true
            if (stoppedOnce) {
                reloadVersion++
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    appContext.registerReceiver(receiver, filter)
                }
            }
        }
        fun unregister() {
            if (!registered) return
            registered = false
            stoppedOnce = true
            runCatching { appContext.unregisterReceiver(receiver) }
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

    LaunchedEffect(appContext, reloadVersion) {
        isLoading = true
        errorMessage = null
        val loaded =
            withContext(Dispatchers.IO) {
                queryLaunchableApps(packageManager, appContext.packageName)
            }
        apps = loaded
        isLoading = false
    }

    val gridState = rememberLazyGridState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = maxWidth < 560.dp
        val minCellWidth = if (compact) 98.dp else 116.dp
        val horizontalPadding = if (compact) 12.dp else 20.dp

        Column(modifier = Modifier.fillMaxSize()) {
            val subtitle =
                when {
                    isLoading -> "Lettura app installate..."
                    apps.isEmpty() -> "Nessuna app esterna visibile"
                    else -> focusedPackage ?: "${apps.size} app pronte all'avvio"
                }

            KairoDockHeader(
                title = "App",
                subtitle = subtitle,
                icon = Icons.Filled.Apps,
                onBack = onBack,
                compact = compact,
                trailing = {
                    KairoGlassIconButton(
                        icon = Icons.Filled.Refresh,
                        contentDescription = "Aggiorna elenco app",
                        onClick = {
                            RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TAB)
                            labelCache.clear()
                            iconCache.evictAll()
                            reloadVersion++
                        },
                    )
                },
            )

            if (!errorMessage.isNullOrBlank()) {
                KairoDockNoticeBanner(
                    message = errorMessage.orEmpty(),
                    accentColor = palette.error,
                    modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 4.dp),
                )
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                apps.isEmpty() -> {
                    KairoDockEmptyState(
                        icon = Icons.Filled.Apps,
                        title = "Nessuna app avviabile trovata",
                        description =
                            "Le app esterne compatibili con l'avvio launcher compariranno qui automaticamente. " +
                                "Verifica la visibilità del launcher nelle impostazioni Android o riprova.",
                        modifier = Modifier.weight(1f),
                        action = {
                            KairoGlassActionButton(
                                label = "Aggiorna",
                                icon = Icons.Filled.Refresh,
                                onClick = { reloadVersion++ },
                                compact = compact,
                            )
                        },
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = minCellWidth),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding =
                            PaddingValues(
                                start = horizontalPadding,
                                end = horizontalPadding,
                                top = 6.dp,
                                bottom = 18.dp,
                            ),
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
                    ) {
                        items(
                            items = apps,
                            key = { it.key },
                        ) { entry ->
                            AppLauncherTile(
                                entry = entry,
                                packageManager = packageManager,
                                labelCache = labelCache,
                                iconCache = iconCache,
                                compact = compact,
                                onFocusChanged = { focused ->
                                    if (focused) {
                                        focusedPackage = entry.packageName
                                    } else if (focusedPackage == entry.packageName) {
                                        focusedPackage = null
                                    }
                                },
                                onClick = {
                                    errorMessage = null
                                    val launched = launchExternalActivity(context, entry.component)
                                    if (launched) {
                                        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                                    } else {
                                        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.BACK)
                                        errorMessage = "Impossibile avviare ${labelCache[entry.key] ?: entry.fallbackLabel}."
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppLauncherTile(
    entry: LaunchableAppEntry,
    packageManager: PackageManager,
    labelCache: MutableMap<String, String>,
    iconCache: LruCache<String, ImageBitmap>,
    compact: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val accent = LocalKairoAccent.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    var label by remember(entry.key) { mutableStateOf(labelCache[entry.key] ?: entry.fallbackLabel) }
    var iconBitmap by remember(entry.key) { mutableStateOf(iconCache.get(entry.key)) }

    LaunchedEffect(focused) {
        onFocusChanged(focused)
    }

    DisposableEffect(entry.key) {
        onDispose { onFocusChanged(false) }
    }

    // Lazy async label + icon load triggered only while this grid tile is composed.
    LaunchedEffect(entry.key, packageManager) {
        if (!labelCache.containsKey(entry.key)) {
            val resolvedLabel =
                withContext(Dispatchers.IO) {
                    runCatching {
                        entry.resolveInfo.loadLabel(packageManager)?.toString()?.trim()
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: entry.fallbackLabel
                }
            labelCache[entry.key] = resolvedLabel
            label = resolvedLabel
        }
        if (iconCache.get(entry.key) == null) {
            val decoded =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val drawable = entry.resolveInfo.loadIcon(packageManager) ?: return@runCatching null
                        renderDrawableToBitmap(drawable, APP_ICON_MAX_PX)?.asImageBitmap()
                    }.getOrNull()
                }
            if (decoded != null) {
                iconCache.put(entry.key, decoded)
                iconBitmap = decoded
            }
        }
    }

    val radius = KairoGlass.Radius
    val shape = RoundedCornerShape(radius)
    val iconSize = if (compact) 46.dp else 54.dp

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(if (compact) 104.dp else 118.dp)
                .kairoGlass(active = focused || pressed, radius = radius)
                .kairoFocusRing(focused = focused, pressed = pressed, accent = accent, radius = radius)
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val currentIcon = iconBitmap
        if (currentIcon != null) {
            Image(
                bitmap = currentIcon,
                contentDescription = label,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .size(iconSize)
                        .clip(RoundedCornerShape(12.dp)),
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .size(iconSize)
                        .kairoGlass(active = false, radius = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label.take(2).uppercase(Locale.ROOT),
                    color = accent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            color = KairoGlass.Ink,
            fontSize = if (compact) 11.5.sp else 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 14.sp,
        )
    }
}

private fun queryLaunchableApps(
    packageManager: PackageManager,
    ownPackageName: String,
): List<LaunchableAppEntry> {
    val queryIntent =
        Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
    val resolveInfos =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    queryIntent,
                    PackageManager.ResolveInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(queryIntent, 0)
            }
        }.getOrDefault(emptyList())

    val seen = HashSet<String>(resolveInfos.size)
    val result = ArrayList<LaunchableAppEntry>(resolveInfos.size)
    for (info in resolveInfos) {
        val activityInfo = info.activityInfo ?: continue
        val pkg = activityInfo.packageName ?: continue
        val cls = activityInfo.name ?: continue
        if (pkg == ownPackageName) continue

        val component = ComponentName(pkg, cls)
        val key = component.flattenToShortString()
        if (!seen.add(key)) continue

        val fallbackLabel = deriveFallbackLabel(info, pkg, cls)
        val sortKey = "${fallbackLabel.lowercase(Locale.ROOT)}|$pkg|$cls"
        result.add(
            LaunchableAppEntry(
                key = key,
                component = component,
                packageName = pkg,
                fallbackLabel = fallbackLabel,
                sortKey = sortKey,
                resolveInfo = info,
            ),
        )
    }
    return result.sortedWith(
        compareBy<LaunchableAppEntry> { it.sortKey }
            .thenBy { it.packageName }
            .thenBy { it.component.className },
    )
}

private fun deriveFallbackLabel(
    info: ResolveInfo,
    packageName: String,
    className: String,
): String {
    val nonLocalized = info.nonLocalizedLabel?.toString()?.trim()
    if (!nonLocalized.isNullOrEmpty()) return nonLocalized

    val pkgSegment =
        packageName
            .substringAfterLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
    if (pkgSegment.isNotEmpty()) {
        return pkgSegment.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
        }
    }
    return className.substringAfterLast('.')
}

private fun renderDrawableToBitmap(
    drawable: Drawable,
    maxSizePx: Int,
): Bitmap? {
    val rawW = drawable.intrinsicWidth
    val rawH = drawable.intrinsicHeight
    val width: Int
    val height: Int
    if (rawW > 0 && rawH > 0) {
        val scale = minOf(maxSizePx.toFloat() / rawW, maxSizePx.toFloat() / rawH, 1f)
        width = (rawW * scale).toInt().coerceAtLeast(1)
        height = (rawH * scale).toInt().coerceAtLeast(1)
    } else {
        width = maxSizePx
        height = maxSizePx
    }
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
}

private fun launchExternalActivity(
    context: Context,
    component: ComponentName,
): Boolean =
    runCatching {
        val intent =
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                this.component = component
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
