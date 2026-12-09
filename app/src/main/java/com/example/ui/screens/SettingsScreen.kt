package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.ScrollRepository
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyIconBadge
import com.example.ui.theme.ScrolyOutlinedButton
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.ScrolyScreenHeader
import com.example.ui.theme.ScrolySectionHeader
import com.example.ui.theme.ScrolySlider
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.ScrolySwitch
import com.example.ui.theme.ScrolyTheme
import com.example.utils.DebugLogManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    repository: ScrollRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val scrollState = rememberScrollState()

    // Preferences Flows (preserved 100%)
    val userName by repository.preferencesManager.userNameFlow.collectAsState(initial = "Scroly User")
    val userAvatarUri by repository.preferencesManager.userAvatarUriFlow.collectAsState(initial = "")
    val dailyGoal by repository.preferencesManager.dailyGoalFlow.collectAsState(initial = 200)
    val dailyProtectionEnabled by repository.preferencesManager.dailyProtectionEnabledFlow.collectAsState(initial = false)
    val notificationsEnabled by repository.preferencesManager.notificationsEnabledFlow.collectAsState(initial = true)
    val vibrationsEnabled by repository.preferencesManager.vibrationsEnabledFlow.collectAsState(initial = true)
    val soundEnabled by repository.preferencesManager.soundEnabledFlow.collectAsState(initial = true)

    val overlayTransparency by repository.preferencesManager.overlayTransparencyFlow.collectAsState(initial = 0.85f)
    val overlaySize by repository.preferencesManager.overlaySizeFlow.collectAsState(initial = 2)
    val overlayAutoHide by repository.preferencesManager.overlayAutoHideFlow.collectAsState(initial = false)

    var importText by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }

    var isAccessibilityActive by remember { mutableStateOf(false) }
    var isOverlayActive by remember { mutableStateOf(false) }
    var treeDumpSizeBytes by remember { mutableStateOf(0L) }
    var reelCountSizeBytes by remember { mutableStateOf(0L) }
    val treeDumpEnabled by com.example.service.ScrollAccessibilityService.treeDumpEnabled.collectAsState()
    val countdownRemainingSeconds by com.example.service.ScrollAccessibilityService.countdownRemainingSeconds.collectAsState()
    val countdownCommentsMode by com.example.service.ScrollAccessibilityService.countdownCommentsMode.collectAsState()
    val countdownFacebookMode by com.example.service.ScrollAccessibilityService.countdownFacebookMode.collectAsState()

    LaunchedEffect(Unit) {
        while (true) {
            isAccessibilityActive = isAccessibilityServiceEnabled(context)
            isOverlayActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
            val (treeSize, reelSize) = withContext(Dispatchers.IO) {
                DebugLogManager.getLogFileSizes(context)
            }
            treeDumpSizeBytes = treeSize
            reelCountSizeBytes = reelSize
            delay(1500)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            ScrolyScreenHeader(
                eyebrow = "Preferences & Shield",
                title = "Settings"
            )

            Spacer(modifier = Modifier.height(20.dp))

            // 1. Daily Limit Config
            SettingsGroupHeader("Daily Scroll Limit")
            ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Daily Limit target",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Limit range up to 2000 scrolls",
                            style = MaterialTheme.typography.bodySmall,
                            color = ScrolyTheme.colors.textSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "$dailyGoal swipes",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                ScrolySlider(
                    value = dailyGoal.toFloat(),
                    onValueChange = {
                        scope.launch {
                            repository.preferencesManager.setDailyGoal(it.toInt())
                        }
                    },
                    valueRange = 50f..2000f,
                    steps = 38
                )

                HorizontalDivider(
                    color = ScrolyTheme.colors.cardBorder,
                    modifier = Modifier.padding(vertical = 12.dp)
                )

                SettingsSwitchRow(
                    title = "Daily Protection Active",
                    subtitle = "Instantly block and lock apps once your daily limit is reached.",
                    checked = dailyProtectionEnabled,
                    onCheckedChange = {
                        scope.launch {
                            repository.preferencesManager.setDailyProtectionEnabled(it)
                        }
                    },
                    icon = Icons.Rounded.Shield,
                    paddingValues = PaddingValues(0.dp)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 2. Notifications Config
            SettingsGroupHeader("Notifications")
            ScrolyCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
                SettingsSwitchRow(
                    title = "Motivational Reminders",
                    subtitle = "Get random, inspiring warnings to quit scrolling every hour of active use.",
                    checked = notificationsEnabled,
                    onCheckedChange = {
                        scope.launch { repository.preferencesManager.setNotificationsEnabled(it) }
                    },
                    icon = Icons.Rounded.NotificationsActive,
                    paddingValues = PaddingValues(vertical = 12.dp)
                )

                HorizontalDivider(color = ScrolyTheme.colors.cardBorder)

                SettingsSwitchRow(
                    title = "Haptic Vibration feedback",
                    subtitle = "Vibrate phone briefly during warnings and goal updates.",
                    checked = vibrationsEnabled,
                    onCheckedChange = {
                        scope.launch { repository.preferencesManager.setVibrationsEnabled(it) }
                    },
                    icon = Icons.Rounded.Vibration,
                    paddingValues = PaddingValues(vertical = 12.dp)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 3. Overlay Customization
            SettingsGroupHeader("Overlay Interface")
            ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Widget Transparency",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${(overlayTransparency * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                ScrolySlider(
                    value = overlayTransparency,
                    onValueChange = {
                        scope.launch {
                            repository.preferencesManager.setOverlayTransparency(it)
                        }
                    },
                    valueRange = 0.2f..1.0f
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 4. Backups, Export and Restore
            SettingsGroupHeader("Data Backups")
            ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = "Manage your discipline logs. Export configurations to backup and sync devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ScrolyTheme.colors.textSecondary
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ScrolyPrimaryButton(
                        text = "Export JSON",
                        icon = Icons.Rounded.CloudDownload,
                        onClick = {
                            scope.launch {
                                val json = repository.exportToJson()
                                clipboardManager.setText(AnnotatedString(json))
                                Toast.makeText(context, "Data JSON copied to clipboard!", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_json_button")
                    )

                    ScrolyPrimaryButton(
                        text = "Export CSV",
                        icon = Icons.Rounded.TableChart,
                        containerColor = CyanSecondary,
                        onClick = {
                            scope.launch {
                                val csv = repository.exportToCsv()
                                clipboardManager.setText(AnnotatedString(csv))
                                Toast.makeText(context, "Data CSV copied to clipboard!", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_csv_button")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                ScrolyOutlinedButton(
                    text = "Import Backup JSON",
                    icon = Icons.Rounded.CloudUpload,
                    onClick = { showImportDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_backup_button")
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 5. System Diagnostics & Force Restart
            SettingsGroupHeader("System Diagnostics")
            ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = "Engine Diagnostics",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Verify real-time system status. If tracking stops, crashes, or background processes are paused by your device, use the buttons below to force-restart the monitoring system. Counts will safely resume from where they left off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ScrolyTheme.colors.textSecondary
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Live status rows in nested elevated panel
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ScrolyTheme.colors.cardElevated)
                        .border(1.dp, ScrolyTheme.colors.cardBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tracking Service",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ScrolyStatusPill(
                            text = if (isAccessibilityActive) "ACTIVE" else "INACTIVE",
                            color = if (isAccessibilityActive) ScrolyTheme.colors.success else ScrolyTheme.colors.danger,
                            showPulseDot = isAccessibilityActive
                        )
                    }

                    HorizontalDivider(color = ScrolyTheme.colors.cardBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Overlay Permission",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ScrolyStatusPill(
                            text = if (isOverlayActive) "GRANTED" else "NOT GRANTED",
                            color = if (isOverlayActive) ScrolyTheme.colors.success else ScrolyTheme.colors.danger
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                ScrolyPrimaryButton(
                    text = "Quick Service Restart",
                    icon = Icons.Rounded.Autorenew,
                    onClick = {
                        try {
                            val intent = Intent(context, com.example.service.ScrollForegroundService::class.java)
                            context.stopService(intent)
                            scope.launch {
                                delay(300)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    context.startForegroundService(intent)
                                } else {
                                    context.startService(intent)
                                }
                                Toast.makeText(context, "Monitoring service restarted! Counts preserved.", Toast.LENGTH_SHORT).show()
                            }
                        } catch (_: Exception) {
                            Toast.makeText(context, "Quick restart initiated.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_service_restart_button")
                )

                Spacer(modifier = Modifier.height(10.dp))

                ScrolyOutlinedButton(
                    text = "Hard Reset Permission (OFF/ON)",
                    icon = Icons.Rounded.Settings,
                    onClick = {
                        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        context.startActivity(intent)
                        Toast.makeText(context, "Please toggle Scroly service OFF then ON to hard reset.", Toast.LENGTH_LONG).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hard_reset_permission_button")
                )

                HorizontalDivider(
                    color = ScrolyTheme.colors.cardBorder,
                    modifier = Modifier.padding(vertical = 16.dp)
                )

                SettingsSwitchRow(
                    title = "TreeDump Debug (IG, YT & FB)",
                    subtitle = "Log accessibility tree and layout fingerprints to Logcat and debug/treedump.txt.",
                    checked = treeDumpEnabled,
                    onCheckedChange = { enabled ->
                        com.example.service.ScrollAccessibilityService.setTreeDumpEnabled(enabled)
                        Toast.makeText(
                            context,
                            if (enabled) "TreeDump ON: open IG Reels, YT Shorts, or FB Reels to log tree." else "TreeDump OFF.",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    icon = Icons.Rounded.BugReport,
                    paddingValues = PaddingValues(0.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                val label = when {
                    countdownRemainingSeconds != null && !countdownCommentsMode && !countdownFacebookMode && countdownRemainingSeconds!! > 0 ->
                        "Dumping IG / YT tree in ${countdownRemainingSeconds}s..."
                    countdownRemainingSeconds == 0 && !countdownCommentsMode && !countdownFacebookMode ->
                        "Capturing IG / YT tree dumps..."
                    else -> "Dump IG / YT Shorts tree in 10s"
                }
                ScrolyOutlinedButton(
                    text = label,
                    icon = Icons.Rounded.BugReport,
                    onClick = {
                        val started = com.example.service.ScrollAccessibilityService.startCountdownTreeDump(
                            commentsOpen = false
                        )
                        Toast.makeText(
                            context,
                            if (started) {
                                "Open IG Reels or YT Shorts now, dump in 10s"
                            } else {
                                "Accessibility service is not active. Enable Scroly first."
                            },
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("countdown_tree_dump_button")
                )

                Spacer(modifier = Modifier.height(8.dp))

                val commentsLabel = when {
                    countdownRemainingSeconds != null && countdownCommentsMode && !countdownFacebookMode && countdownRemainingSeconds!! > 0 ->
                        "Dumping comments tree in ${countdownRemainingSeconds}s..."
                    countdownRemainingSeconds == 0 && countdownCommentsMode && !countdownFacebookMode ->
                        "Capturing comments tree dumps..."
                    else -> "Dump tree in 10s (comments open)"
                }
                ScrolyOutlinedButton(
                    text = commentsLabel,
                    icon = Icons.Rounded.Forum,
                    onClick = {
                        val started = com.example.service.ScrollAccessibilityService.startCountdownTreeDump(
                            commentsOpen = true
                        )
                        Toast.makeText(
                            context,
                            if (started) {
                                "Open IG Reels or YT Shorts with comments open now, dump in 10s"
                            } else {
                                "Accessibility service is not active. Enable Scroly first."
                            },
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("countdown_tree_dump_comments_button")
                )

                Spacer(modifier = Modifier.height(8.dp))

                val fbDumpLabel = when {
                    countdownRemainingSeconds != null && countdownFacebookMode && countdownRemainingSeconds!! > 0 ->
                        "Dumping Facebook tree in ${countdownRemainingSeconds}s..."
                    countdownRemainingSeconds == 0 && countdownFacebookMode ->
                        "Capturing Facebook tree dumps..."
                    else -> "Dump Facebook node tree"
                }
                ScrolyOutlinedButton(
                    text = fbDumpLabel,
                    icon = Icons.Rounded.BugReport,
                    accentColor = CyanSecondary,
                    onClick = {
                        val started = com.example.service.ScrollAccessibilityService.startFacebookCountdownTreeDump()
                        Toast.makeText(
                            context,
                            if (started) {
                                "Open Facebook Reels now, dump in 10s"
                            } else {
                                "Accessibility service is not active. Enable Scroly first."
                            },
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dump_facebook_tree_button")
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Logs: treedump.txt (${DebugLogManager.formatSize(treeDumpSizeBytes)}) • reelcount.txt (${DebugLogManager.formatSize(reelCountSizeBytes)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = ScrolyTheme.colors.textMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debug_log_sizes_text")
                )

                Spacer(modifier = Modifier.height(12.dp))

                ScrolyPrimaryButton(
                    text = "Share debug logs",
                    icon = Icons.Rounded.Share,
                    onClick = {
                        scope.launch {
                            val chooserIntent = withContext(Dispatchers.IO) {
                                DebugLogManager.createShareLogsIntent(context)
                            }
                            if (chooserIntent == null) {
                                Toast.makeText(
                                    context,
                                    "No debug logs to share yet. Open IG Reels, YT Shorts, or FB Reels first.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                try {
                                    context.startActivity(chooserIntent)
                                } catch (e: Exception) {
                                    Toast.makeText(
                                        context,
                                        "Unable to open share sheet: ${e.message}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_debug_logs_button")
                )

                Spacer(modifier = Modifier.height(8.dp))

                ScrolyOutlinedButton(
                    text = "Clear debug logs",
                    icon = Icons.Rounded.DeleteOutline,
                    accentColor = MaterialTheme.colorScheme.error,
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                DebugLogManager.clearLogs(context)
                            }
                            treeDumpSizeBytes = 0L
                            reelCountSizeBytes = 0L
                            Toast.makeText(context, "Debug logs cleared.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clear_debug_logs_button")
                )
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    // Custom Import Dialog
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = "Import Backup JSON",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column {
                    Text(
                        text = "Paste your previously exported Scroly backup JSON string here to merge logs:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ScrolyTheme.colors.textSecondary,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        shape = RoundedCornerShape(16.dp),
                        placeholder = {
                            Text(
                                "Paste JSON text...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ScrolyTheme.colors.textMuted
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = ScrolyTheme.colors.cardBorder,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedContainerColor = ScrolyTheme.colors.cardElevated,
                            unfocusedContainerColor = ScrolyTheme.colors.cardElevated
                        )
                    )
                }
            },
            confirmButton = {
                ScrolyPrimaryButton(
                    text = "Import",
                    onClick = {
                        if (importText.isNotEmpty()) {
                            scope.launch {
                                val success = repository.importFromJson(importText)
                                if (success) {
                                    Toast.makeText(context, "Logs successfully imported!", Toast.LENGTH_SHORT).show()
                                    showImportDialog = false
                                    importText = ""
                                } else {
                                    Toast.makeText(context, "Failed to parse JSON. Please try again.", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text(
                        "Cancel",
                        style = MaterialTheme.typography.labelLarge,
                        color = ScrolyTheme.colors.textSecondary
                    )
                }
            }
        )
    }
}

@Composable
fun SettingsGroupHeader(title: String) {
    ScrolySectionHeader(
        title = title,
        accentColor = MaterialTheme.colorScheme.primary
    )
}

@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector,
    paddingValues: PaddingValues = PaddingValues(16.dp)
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(paddingValues),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ScrolyIconBadge(
            icon = icon,
            tint = if (checked) MaterialTheme.colorScheme.primary else ScrolyTheme.colors.textMuted,
            size = 38.dp,
            iconSize = 19.dp,
            cornerRadius = 12.dp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ScrolyTheme.colors.textSecondary
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        ScrolySwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
