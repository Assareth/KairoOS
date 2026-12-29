/*
 * KairoGalleryPage.kt
 *
 * Displays real state preview screenshots read off the main thread from the app's
 * state-previews directory (DirectoriesManager.getStatesPreviewDirectory). Pressing any item opens
 * a full-screen preview dismissed with Back/B or the close button. Includes an optional safe
 * handoff to the Android system gallery app.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.dock

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.kairoGlass
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private val SUPPORTED_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
private val SLOT_SUFFIX_REGEX = Regex("""\.slot(\d+)$""", RegexOption.IGNORE_CASE)
private val FULLSCREEN_SCRIM = Color(0xE6040A12)

@Immutable
private data class GalleryPreviewEntry(
    val path: String,
    val file: File,
    val title: String,
    val coreLabel: String?,
    val slotLabel: String?,
    val lastModified: Long,
    val sizeBytes: Long,
)

@Composable
internal fun KairoGalleryPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val accent = LocalKairoAccent.current
    val palette = RetroDeckTheme.palette

    var reloadVersion by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var entries by remember { mutableStateOf<List<GalleryPreviewEntry>>(emptyList()) }
    var selectedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var noticeMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(appContext, reloadVersion) {
        isLoading = true
        entries =
            withContext(Dispatchers.IO) {
                scanStatePreviews(appContext)
            }
        // Clear selection if the file is no longer present.
        if (selectedPath != null && entries.none { it.path == selectedPath }) {
            selectedPath = null
        }
        isLoading = false
    }

    val selectedEntry =
        remember(entries, selectedPath) {
            selectedPath?.let { path -> entries.firstOrNull { it.path == path } }
        }

    val dismissPreview: () -> Unit = {
        if (selectedPath != null) {
            RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.BACK)
            selectedPath = null
        }
    }

    // Intercept Back only while the full-screen preview is open.
    BackHandler(enabled = selectedEntry != null, onBack = dismissPreview)

    val gridState = rememberLazyGridState()

    val openSystemGallery: () -> Unit = {
        noticeMessage = null
        val opened = launchSystemGallery(context)
        if (!opened) {
            noticeMessage = "Nessuna app galleria disponibile su questo dispositivo."
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val compact = maxWidth < 560.dp
            val horizontalPadding = if (compact) 12.dp else 20.dp
            val minCellWidth = if (compact) 142.dp else 176.dp

            Column(modifier = Modifier.fillMaxSize()) {
                val subtitle =
                    when {
                        isLoading -> "Lettura anteprime salvataggi..."
                        entries.isEmpty() -> "Nessuna anteprima salvata"
                        entries.size == 1 -> "1 screenshot di stato"
                        else -> "${entries.size} screenshot di stato"
                    }

                KairoDockHeader(
                    title = "Gallery",
                    subtitle = subtitle,
                    icon = Icons.Filled.PhotoLibrary,
                    onBack = onBack,
                    compact = compact,
                    trailing = {
                        if (!compact) {
                            KairoGlassActionButton(
                                label = "Galleria sistema",
                                icon = Icons.Filled.OpenInNew,
                                onClick = openSystemGallery,
                                compact = true,
                            )
                        } else {
                            KairoGlassIconButton(
                                icon = Icons.Filled.OpenInNew,
                                contentDescription = "Apri galleria di sistema",
                                onClick = openSystemGallery,
                            )
                        }
                        KairoGlassIconButton(
                            icon = Icons.Filled.Refresh,
                            contentDescription = "Aggiorna galleria",
                            onClick = {
                                RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.TAB)
                                noticeMessage = null
                                reloadVersion++
                            },
                        )
                    },
                )

                if (!noticeMessage.isNullOrBlank()) {
                    KairoDockNoticeBanner(
                        message = noticeMessage.orEmpty(),
                        accentColor = palette.warning,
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
                    entries.isEmpty() -> {
                        KairoDockEmptyState(
                            icon = Icons.Filled.PhotoLibrary,
                            title = "Nessuno screenshot presente",
                            description =
                                "Le anteprime create con i salvataggi rapidi verranno mostrate qui " +
                                    "direttamente dalla cartella interna dell'app.",
                            modifier = Modifier.weight(1f),
                            action = {
                                KairoGlassActionButton(
                                    label = "Apri galleria di sistema",
                                    icon = Icons.Filled.OpenInNew,
                                    onClick = openSystemGallery,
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
                                items = entries,
                                key = { it.path },
                            ) { entry ->
                                GalleryPreviewTile(
                                    entry = entry,
                                    compact = compact,
                                    onClick = {
                                        RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                                        selectedPath = entry.path
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Full-screen preview isolated in its own Dialog window so D-pad/keyboard focus
        // cannot leak into the background gallery grid or toolbar while open.
        if (selectedEntry != null) {
            GalleryFullScreenOverlay(
                entry = selectedEntry,
                onDismiss = dismissPreview,
            )
        }
    }
}

@Composable
private fun GalleryPreviewTile(
    entry: GalleryPreviewEntry,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val accent = LocalKairoAccent.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    var failed by remember(entry.path) { mutableStateOf(false) }

    val request =
        remember(context, entry.path, entry.lastModified) {
            ImageRequest.Builder(context)
                .data(entry.file)
                .size(480, 480)
                .crossfade(false)
                .build()
        }

    val radius = KairoGlass.Radius
    val shape = RoundedCornerShape(radius)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .kairoGlass(active = focused || pressed, radius = radius)
                .kairoFocusRing(focused = focused, pressed = pressed, accent = accent, radius = radius)
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(Color(0x55040A12)),
            contentAlignment = Alignment.Center,
        ) {
            if (failed) {
                Icon(
                    imageVector = Icons.Filled.BrokenImage,
                    contentDescription = "Anteprima non leggibile",
                    tint = KairoGlass.Secondary,
                    modifier = Modifier.size(26.dp),
                )
            } else {
                AsyncImage(
                    model = request,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    onError = { failed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!entry.slotLabel.isNullOrBlank()) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .background(Color(0xB3040A12), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = entry.slotLabel,
                        color = KairoGlass.Ink,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = if (compact) 7.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = entry.title,
                color = KairoGlass.Ink,
                fontSize = if (compact) 11.5.sp else 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta =
                buildList {
                    entry.coreLabel?.let { add(it.uppercase(Locale.ROOT)) }
                    add(formatShortDate(entry.lastModified))
                }.joinToString(" · ")
            Text(
                text = meta,
                color = KairoGlass.Secondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GalleryFullScreenOverlay(
    entry: GalleryPreviewEntry,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val closeFocusRequester = remember { FocusRequester() }
    var failed by remember(entry.path) { mutableStateOf(false) }

    LaunchedEffect(entry.path) {
        runCatching { closeFocusRequester.requestFocus() }
    }

    val fullRequest =
        remember(context, entry.path, entry.lastModified) {
            ImageRequest.Builder(context)
                .data(entry.file)
                .size(1920, 1920)
                .crossfade(false)
                .build()
        }

    val dialogInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(FULLSCREEN_SCRIM)
                    .onPreviewKeyEvent { keyEvent ->
                        val native = keyEvent.nativeKeyEvent
                        val isBackKey =
                            native.keyCode == KeyEvent.KEYCODE_BUTTON_B ||
                                native.keyCode == KeyEvent.KEYCODE_BACK ||
                                native.keyCode == KeyEvent.KEYCODE_ESCAPE
                        if (isBackKey) {
                            if (native.action == KeyEvent.ACTION_DOWN && native.repeatCount == 0) {
                                onDismiss()
                            }
                            true
                        } else {
                            false
                        }
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(dialogInsets)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.title,
                            color = KairoGlass.Ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            entry.coreLabel?.let {
                                KairoDockMetaBadge(text = it.uppercase(Locale.ROOT), color = LocalKairoAccent.current)
                            }
                            entry.slotLabel?.let {
                                KairoDockMetaBadge(text = it.uppercase(Locale.ROOT), color = KairoGlass.Ink)
                            }
                            KairoDockMetaBadge(
                                text = "${formatShortDate(entry.lastModified)} · ${formatFileSize(entry.sizeBytes)}",
                                color = KairoGlass.Secondary,
                            )
                        }
                    }
                    KairoGlassIconButton(
                        icon = Icons.Filled.Close,
                        contentDescription = "Chiudi anteprima",
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(closeFocusRequester),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (failed) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.BrokenImage,
                                contentDescription = null,
                                tint = KairoGlass.Secondary,
                                modifier = Modifier.size(40.dp),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Impossibile decodificare l'immagine selezionata.",
                                color = KairoGlass.Secondary,
                                fontSize = 13.sp,
                            )
                        }
                    } else {
                        AsyncImage(
                            model = fullRequest,
                            contentDescription = entry.title,
                            contentScale = ContentScale.Fit,
                            onError = { failed = true },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

private fun scanStatePreviews(appContext: Context): List<GalleryPreviewEntry> {
    val rootDir =
        runCatching {
            DirectoriesManager(appContext).getStatesPreviewDirectory()
        }.getOrNull() ?: return emptyList()
    if (!rootDir.exists() || !rootDir.isDirectory) return emptyList()

    val rootCanonical = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
    return rootDir
        .walkTopDown()
        .maxDepth(3)
        .filter { file ->
            file.isFile &&
                !file.name.startsWith(".") &&
                file.length() > 0L &&
                file.extension.lowercase(Locale.ROOT) in SUPPORTED_IMAGE_EXTENSIONS
        }
        .map { file ->
            val parent = file.parentFile
            val parentCanonical =
                parent?.let { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
            val coreLabel =
                if (parent != null && parentCanonical != rootCanonical) {
                    parent.name.takeIf { it.isNotBlank() }
                } else {
                    null
                }
            val baseName = file.nameWithoutExtension
            val slotMatch = SLOT_SUFFIX_REGEX.find(baseName)
            val slotLabel = slotMatch?.groupValues?.getOrNull(1)?.let { "Slot $it" }
            val cleanTitle =
                (if (slotMatch != null) baseName.removeRange(slotMatch.range) else baseName)
                    .replace('_', ' ')
                    .trim()
                    .ifBlank { file.name }

            GalleryPreviewEntry(
                path = file.absolutePath,
                file = file,
                title = cleanTitle,
                coreLabel = coreLabel,
                slotLabel = slotLabel,
                lastModified = file.lastModified(),
                sizeBytes = file.length(),
            )
        }
        .sortedWith(
            compareByDescending<GalleryPreviewEntry> { it.lastModified }
                .thenBy { it.path },
        )
        .toList()
}

private fun launchSystemGallery(context: Context): Boolean {
    val needsNewTask = context !is Activity
    val selectorIntent =
        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY).apply {
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    if (runCatching { context.startActivity(selectorIntent) }.isSuccess) return true

    val viewIntent =
        Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    return runCatching { context.startActivity(viewIntent) }.isSuccess
}

private fun formatShortDate(timestampMs: Long): String =
    runCatching {
        DateFormat.getDateInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(timestampMs))
    }.getOrDefault("")

private fun formatFileSize(bytes: Long): String =
    when {
        bytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024f * 1024f))
        bytes >= 1024L -> String.format(Locale.ROOT, "%d KB", bytes / 1024L)
        else -> "$bytes B"
    }
