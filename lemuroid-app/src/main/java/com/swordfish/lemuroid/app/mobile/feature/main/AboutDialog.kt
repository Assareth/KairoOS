package com.swordfish.lemuroid.app.mobile.feature.main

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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.KairoGlass
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.LocalKairoAccent
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckBevelButton
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckLogo
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSectionHeader
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckSoundEffects
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTheme
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.RetroDeckTokens
import com.swordfish.lemuroid.app.mobile.feature.retrodeck.ui.kairoGlass
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem

private const val REPOSITORY_URL = "https://github.com/shahrukhmaniyar/Arcadune"
private const val PRIVACY_URL = "https://github.com/shahrukhmaniyar/Arcadune/blob/master/PRIVACY.md"

/** About Kairo OS: supported consoles, import steps, FOSS core licenses, and upstream credits. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val palette = RetroDeckTheme.palette
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.84f
    val sheetShape = RoundedCornerShape(KairoGlass.Radius)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier =
                Modifier
                    .padding(horizontal = 20.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .clip(sheetShape)
                    .background(palette.shellSurface.copy(alpha = 0.92f), sheetShape)
                    .kairoGlass(active = false, radius = KairoGlass.Radius),
        ) {
            Column {
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Header()

                    Section(title = stringResource(R.string.about_consoles_title)) {
                        Text(
                            text = stringResource(R.string.about_consoles_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                        Spacer(Modifier.size(4.dp))
                        ConsoleList()
                    }

                    Section(title = stringResource(R.string.about_start_title)) {
                        Step(number = 1, text = stringResource(R.string.about_start_step_folder))
                        Step(number = 2, text = stringResource(R.string.about_start_step_scan))
                        Step(number = 3, text = stringResource(R.string.about_start_step_missing))
                        FlowRow(
                            modifier = Modifier.padding(start = 34.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            GameSystem.all().forEach { FolderChip(it.id.dbname) }
                        }
                    }

                    Section(title = stringResource(R.string.about_cores_title)) {
                        Text(
                            text = stringResource(R.string.about_cores_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                        Spacer(Modifier.size(4.dp))
                        CoreLicensesList()
                    }

                    Section(title = stringResource(R.string.about_credits_title)) {
                        Text(
                            text = stringResource(R.string.about_credits_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }

                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(KairoGlass.Divider),
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RetroDeckBevelButton(
                        label = stringResource(R.string.ra_privacy_policy_button),
                        height = 38.dp,
                        onClick = { openExternalUrl(context, PRIVACY_URL) },
                    )
                    RetroDeckBevelButton(
                        label = stringResource(R.string.about_github),
                        height = 38.dp,
                        onClick = { openExternalUrl(context, REPOSITORY_URL) },
                    )
                    RetroDeckBevelButton(
                        label = stringResource(R.string.about_close),
                        primary = true,
                        height = 38.dp,
                        sfx = RetroDeckSoundEffects.Sfx.BACK,
                        onClick = onDismiss,
                    )
                }
            }
        }
    }
}

@Composable
private fun Header() {
    val palette = RetroDeckTheme.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier =
                Modifier
                    .size(54.dp)
                    .kairoGlass(active = true, radius = KairoGlass.PillRadius),
            contentAlignment = Alignment.Center,
        ) {
            RetroDeckLogo(size = 34.dp)
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                text = "Kairo OS",
                style = MaterialTheme.typography.headlineSmall,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }
    }
}

@Composable
private fun Section(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RetroDeckSectionHeader(title = title)
        content()
    }
}

/** Every console, with the emulators that play it, inside a Kairo glass surface. */
@Composable
private fun ConsoleList() {
    val context = LocalContext.current
    val palette = RetroDeckTheme.palette
    val consoles =
        remember {
            GameSystem.all()
                .map { system ->
                    val names = system.systemCoreConfigs.joinToString(", ") { it.coreID.coreDisplayName }
                    context.getString(system.titleResId) to names
                }
                .sortedBy { it.first.lowercase() }
        }
    Column(
        modifier = Modifier.fillMaxWidth().kairoGlass(active = false, radius = RetroDeckTokens.RadiusMedium),
    ) {
        consoles.forEachIndexed { index, (console, emulator) ->
            if (index > 0) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(KairoGlass.Divider))
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = console,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = emulator,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Every shipped and downloadable FOSS core, its license, and a focusable link to its upstream repo. */
@Composable
private fun CoreLicensesList() {
    val context = LocalContext.current
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val cores =
        remember {
            CoreID.values().sortedBy { it.coreDisplayName.lowercase() }
        }
    Column(
        modifier = Modifier.fillMaxWidth().kairoGlass(active = false, radius = RetroDeckTokens.RadiusMedium),
    ) {
        cores.forEachIndexed { index, core ->
            if (index > 0) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(KairoGlass.Divider))
            }
            val interactionSource = remember { MutableInteractionSource() }
            val focused by interactionSource.collectIsFocusedAsState()
            val focusShape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(if (focused) accent.copy(alpha = 0.14f) else Color.Transparent)
                        .then(
                            if (focused) {
                                Modifier.border(RetroDeckTokens.FocusBorderWidth, palette.focusRing, focusShape)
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
                            openExternalUrl(context, core.upstreamUrl)
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = core.coreDisplayName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = palette.textPrimary,
                    )
                    Text(
                        text =
                            if (core.isBundledByDefault) {
                                "${core.license} · Built-in"
                            } else {
                                "${core.license} · On-demand"
                            },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = core.coreDisplayName,
                    tint = if (focused) palette.focusRing else accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun Step(
    number: Int,
    text: String,
) {
    val palette = RetroDeckTheme.palette
    val accent = LocalKairoAccent.current
    val numberInk = if (accent.luminance() > 0.45f) Color(0xFF04141E) else Color.White
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier.size(24.dp).clip(CircleShape).background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = numberInk,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun FolderChip(name: String) {
    val palette = RetroDeckTheme.palette
    val shape = RoundedCornerShape(RetroDeckTokens.RadiusSmall)
    Text(
        text = name,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = palette.badgeText,
        modifier =
            Modifier
                .clip(shape)
                .background(palette.badgeBg, shape)
                .border(RetroDeckTokens.BorderWidth, palette.border, shape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

private fun openExternalUrl(
    context: Context,
    url: String,
) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        Toast.makeText(context, "Nessun browser Android disponibile.", Toast.LENGTH_SHORT).show()
    }
}
