package com.example.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.BetaOrange
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.GlassStrokeMedium
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ScrolyOutlinedButton
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.WarmCardSubtle
import com.example.ui.theme.WarmCardSurface
import com.example.update.DownloadState
import com.example.update.UpdateManager

@Composable
fun UpdateDialogHost() {
    val update by UpdateManager.update.collectAsState()
    val showPopup by UpdateManager.showPopup.collectAsState()
    val downloadState by UpdateManager.download.collectAsState()

    val info = update ?: return
    if (!showPopup) return

    Dialog(
        onDismissRequest = { UpdateManager.later() },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(WarmCardSurface)
                    .border(1.dp, GlassStrokeMedium, RoundedCornerShape(28.dp))
                    .padding(24.dp)
                    .testTag("update_dialog_card"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BrainMascot(
                    mood = MascotMood.HAPPY,
                    size = 96.dp
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (info.isPrerelease) "New beta available" else "Update available",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPureWhite,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("update_dialog_title")
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScrolyStatusPill(
                        text = "v${info.versionName} • ${info.formattedSizeMb} MB",
                        color = GoldPrimary
                    )
                    if (info.isPrerelease) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(BetaOrange.copy(alpha = 0.20f))
                                .border(1.dp, BetaOrange.copy(alpha = 0.65f), CircleShape)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("update_beta_badge")
                        ) {
                            Text(
                                text = "BETA",
                                style = MaterialTheme.typography.labelSmall,
                                color = BetaOrange,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (info.isPrerelease) {
                    Text(
                        text = "This is a test version and may contain bugs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BetaOrange,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .testTag("update_beta_warning")
                    )
                }

                val changelogScroll = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp, max = 96.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(WarmCardSubtle)
                        .border(1.dp, GlassStrokeSoft, RoundedCornerShape(16.dp))
                        .verticalScroll(changelogScroll)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = info.changelog.ifBlank { "Bug fixes and performance improvements." },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryWarm
                    )
                }

                when (val state = downloadState) {
                    is DownloadState.Downloading -> {
                        val pct = (state.progress * 100f).toInt().coerceIn(0, 100)
                        Spacer(modifier = Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = GoldPrimary,
                            trackColor = WarmCardSubtle,
                            strokeCap = StrokeCap.Round
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Downloading… $pct%",
                            style = MaterialTheme.typography.labelMedium,
                            color = GoldPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    is DownloadState.Failed -> {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerCrimson,
                            textAlign = TextAlign.Center
                        )
                    }
                    else -> Unit
                }

                Spacer(modifier = Modifier.height(20.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (val state = downloadState) {
                        is DownloadState.Idle -> {
                            ScrolyPrimaryButton(
                                text = "Download",
                                icon = Icons.Rounded.Download,
                                onClick = { UpdateManager.startDownload() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_primary_button")
                            )
                        }
                        is DownloadState.Downloading -> {
                            ScrolyPrimaryButton(
                                text = "Downloading…",
                                icon = Icons.Rounded.Download,
                                enabled = false,
                                onClick = {},
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_primary_button")
                            )
                        }
                        is DownloadState.Ready -> {
                            ScrolyPrimaryButton(
                                text = "Install",
                                icon = Icons.Rounded.DownloadDone,
                                onClick = { UpdateManager.install(state.file) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_primary_button")
                            )
                        }
                        is DownloadState.Failed -> {
                            ScrolyPrimaryButton(
                                text = "Try again",
                                icon = Icons.Rounded.Refresh,
                                onClick = { UpdateManager.startDownload() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_primary_button")
                            )
                        }
                    }

                    ScrolyOutlinedButton(
                        text = "Later",
                        onClick = { UpdateManager.later() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_later_button")
                    )
                }
            }
        }
    }
}

@Composable
fun UpdateDownloadIcon(
    modifier: Modifier = Modifier
) {
    val update by UpdateManager.update.collectAsState()
    val showPopup by UpdateManager.showPopup.collectAsState()
    val downloadState by UpdateManager.download.collectAsState()

    if (update == null || showPopup) return

    val downloadingProgress = (downloadState as? DownloadState.Downloading)?.progress

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .testTag("update_download_icon")
            .clickable { UpdateManager.reopenPopup() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(GoldPrimary.copy(alpha = 0.20f))
                .border(1.2.dp, GoldPrimary.copy(alpha = 0.50f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (downloadingProgress != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 2.5.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    drawArc(
                        color = GoldPrimary.copy(alpha = 0.25f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = GoldPrimary,
                        startAngle = -90f,
                        sweepAngle = (downloadingProgress.coerceIn(0f, 1f) * 360f).coerceAtLeast(8f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = "App update available",
                tint = GoldPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
