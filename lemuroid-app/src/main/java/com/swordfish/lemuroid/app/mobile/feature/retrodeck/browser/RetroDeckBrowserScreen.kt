/*
 * RetroDeckBrowserScreen.kt
 *
 * Kairo OS liquid-glass Internet launcher portal.
 * Does NOT embed a custom browser engine — opens the installed Android browser
 * so the user can easily return to Kairo OS Home.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelButton
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelPanel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSectionHeader
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTokens
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.kairoGlass

private data class WebBookmark(
    val title: String,
    val description: String,
    val url: String,
    val icon: ImageVector,
)

private val PORTAL_BOOKMARKS =
    listOf(
        WebBookmark(
            title = "RetroAchievements.org",
            description = "Profilo, liste trofei, classifiche e giochi supportati",
            url = "https://retroachievements.org",
            icon = Icons.Filled.EmojiEvents,
        ),
        WebBookmark(
            title = "Documentazione Libretro",
            description = "Guide sui core, BIOS necessari e compatibilità",
            url = "https://docs.libretro.com",
            icon = Icons.Filled.MenuBook,
        ),
        WebBookmark(
            title = "Arcadune su GitHub",
            description = "Progetto upstream, note di rilascio e licenza GPLv3",
            url = "https://github.com/shahrukhmaniyar/Arcadune",
            icon = Icons.Filled.Code,
        ),
        WebBookmark(
            title = "Ricerca Web",
            description = "Apri il browser Android predefinito",
            url = "https://duckduckgo.com",
            icon = Icons.Filled.Public,
        ),
    )

@Composable
fun RetroDeckBrowserScreen(
    onReturnHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var urlInput by remember { mutableStateOf("") }
    var urlFocused by remember { mutableStateOf(false) }
    var urlError by remember { mutableStateOf<String?>(null) }

    fun submitUrl() {
        val trimmed = urlInput.trim()
        if (trimmed.isEmpty()) {
            urlError = null
            openExternalBrowser(context, "https://duckduckgo.com")
            return
        }
        val normalized = normalizeUrl(trimmed)
        if (normalized == null) {
            urlError = "Inserisci un indirizzo HTTP/HTTPS valido."
        } else {
            urlError = null
            keyboardController?.hide()
            focusManager.clearFocus()
            openExternalBrowser(context, normalized)
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius, elevated = true) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RetroDeckSectionHeader(title = "Portale Web", trailing = "Browser Android")
                Text(
                    text = "Apri siti utili direttamente nel browser Android installato, mantenendo minima l'occupazione di RAM. Usa il tasto Indietro o Home per tornare subito a Kairo OS.",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val inputShape = RoundedCornerShape(KairoGlass.PillRadius)
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(40.dp)
                                .kairoGlass(active = urlFocused, radius = KairoGlass.PillRadius)
                                .then(
                                    if (urlFocused) {
                                        Modifier.border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, inputShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (urlInput.isEmpty()) {
                            Text(
                                text = "Inserisci indirizzo (es. retroachievements.org)",
                                color = palette.textMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = urlInput,
                            onValueChange = {
                                urlInput = it
                                if (urlError != null) urlError = null
                            },
                            singleLine = true,
                            keyboardOptions =
                                KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go,
                                ),
                            keyboardActions = KeyboardActions(onGo = { submitUrl() }),
                            textStyle =
                                TextStyle(
                                    color = palette.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                ),
                            cursorBrush = SolidColor(palette.focusRing),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { urlFocused = it.isFocused },
                        )
                    }
                    RetroDeckBevelButton(
                        label = "Apri",
                        icon = Icons.Filled.Language,
                        primary = true,
                        onClick = ::submitUrl,
                    )
                }
                urlError?.let { error ->
                    Text(
                        text = error,
                        color = palette.error,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        RetroDeckBevelPanel(cornerRadius = KairoGlass.Radius) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(title = "Collegamenti rapidi")
                PORTAL_BOOKMARKS.forEach { bookmark ->
                    val interactionSource = remember { MutableInteractionSource() }
                    val focused by interactionSource.collectIsFocusedAsState()
                    val rowShape = RoundedCornerShape(RetroDeckTokens.RadiusMedium)
                    val iconShape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)

                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .kairoGlass(active = focused, radius = RetroDeckTokens.RadiusMedium)
                                .then(
                                    if (focused) {
                                        Modifier.border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, rowShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Button,
                                ) {
                                    RetroDeckSoundEffects.play(RetroDeckSoundEffects.Sfx.CONFIRM)
                                    openExternalBrowser(context, bookmark.url)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(34.dp)
                                    .background(accent.copy(alpha = 0.16f), iconShape)
                                    .border(1.dp, accent.copy(alpha = 0.42f), iconShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = bookmark.icon,
                                contentDescription = null,
                                tint = if (focused) palette.focusRing else accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bookmark.title,
                                color = palette.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = bookmark.description,
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Apri ${bookmark.title}",
                            tint = if (focused) palette.focusRing else accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        RetroDeckBevelButton(
            label = "Torna alla Home",
            icon = Icons.Filled.Home,
            onClick = onReturnHome,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun normalizeUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val normalized =
        when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.contains("://") || trimmed.startsWith("javascript:", ignoreCase = true) -> return null
            else -> "https://$trimmed"
        }
    return runCatching {
        val uri = Uri.parse(normalized)
        if (uri.scheme == "http" || uri.scheme == "https") {
            if (!uri.host.isNullOrBlank()) normalized else null
        } else {
            null
        }
    }.getOrNull()
}

private fun openExternalBrowser(
    context: Context,
    url: String,
) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Nessun browser Android disponibile.", Toast.LENGTH_SHORT).show()
    }
}
