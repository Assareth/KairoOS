/*
 * RetroDeckBrowserScreen.kt
 *
 * Console-styled Internet launcher portal.
 * Does NOT embed a custom browser engine — opens the installed Android browser
 * so the user can easily return to RetroDeck OS Home.
 */

package com.swordfish.lemuroid.app.mobile.feature.retrodeck.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelButton
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelPanel
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSectionHeader
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTokens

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
    val context = LocalContext.current
    var urlInput by remember { mutableStateOf("") }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RetroDeckBevelPanel(elevated = true) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RetroDeckSectionHeader(title = "RetroNet — Portale Web", trailing = "Browser Android")
                Text(
                    text = "Apri siti utili direttamente nel browser Android installato, mantenendo minima l'occupazione di RAM. Usa il tasto Indietro o Home per tornare subito a RetroDeck OS.",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(40.dp)
                                .background(palette.panelElevated, RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                                .border(1.dp, palette.border, RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                                .padding(horizontal = 10.dp),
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
                            onValueChange = { urlInput = it },
                            singleLine = true,
                            textStyle =
                                TextStyle(
                                    color = palette.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    RetroDeckBevelButton(
                        label = "Apri",
                        icon = Icons.Filled.Language,
                        primary = true,
                        onClick = {
                            val normalized = normalizeUrl(urlInput)
                            if (normalized != null) {
                                openExternalBrowser(context, normalized)
                            } else {
                                openExternalBrowser(context, "https://duckduckgo.com")
                            }
                        },
                    )
                }
            }
        }

        RetroDeckBevelPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RetroDeckSectionHeader(title = "Collegamenti rapidi")
                PORTAL_BOOKMARKS.forEach { bookmark ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                                .background(palette.shellSurface)
                                .border(1.dp, palette.border, RoundedCornerShape(RetroDeckTokens.RadiusSmall))
                                .clickable {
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
                                    .background(palette.accentSoft, RoundedCornerShape(8.dp))
                                    .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = bookmark.icon,
                                contentDescription = null,
                                tint = palette.accentDeep,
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
                            contentDescription = "Apri",
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        RetroDeckBevelButton(
            label = "Torna alla Home RetroDeck",
            icon = Icons.Filled.Home,
            onClick = onReturnHome,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun normalizeUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        trimmed
    } else {
        "https://$trimmed"
    }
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
