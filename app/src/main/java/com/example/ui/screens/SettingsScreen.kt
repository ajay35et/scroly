package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.ScrollApplication
import com.example.data.ScrollRepository
import com.example.leaderboard.ApiResult
import com.example.leaderboard.LeaderboardApi
import com.example.leaderboard.LeaderboardRepository
import com.example.leaderboard.WeekWinnerRow
import com.example.ui.components.AnimatedBrain
import com.example.ui.components.ChampionPopupDialog
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.GlassStrokeMedium
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.OnGoldDark
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyDangerButton
import com.example.ui.theme.ScrolyIconBadge
import com.example.ui.theme.ScrolyOutlinedButton
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.ScrolyScreenHeader
import com.example.ui.theme.ScrolySectionHeader
import com.example.ui.theme.ScrolySlider
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.ScrolySwitch
import com.example.ui.theme.ScrolyTextStyles
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.TextWarmWhite
import com.example.ui.theme.WarmCardSubtle
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmObsidianBg
import com.example.ui.theme.WinGreen
import com.example.ui.theme.WinGreenChipBg
import com.example.update.UpdateCheckOutcome
import com.example.update.UpdateManager
import com.example.utils.DebugLogManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    repository: ScrollRepository
) {
    var accountSubTab by remember { mutableIntStateOf(0) } // 0 = Settings, 1 = Trophies

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 10.dp)
        ) {
            ScrolyScreenHeader(
                eyebrow = "Profile & shield",
                title = "Account"
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(WarmCardSurface)
                    .border(1.dp, GlassStrokeSoft, CircleShape)
                    .padding(4.dp)
            ) {
                listOf("Preferences", "Trophies 🏆").forEachIndexed { idx, label ->
                    val active = accountSubTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (active) GoldPrimary else Color.Transparent)
                            .clickable { accountSubTab = idx }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) OnGoldDark else TextWarmGrey,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Bold
                        )
                    }
                }
            }
        }

        AnimatedContent(
            targetState = accountSubTab,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "account_subtab",
            modifier = Modifier.weight(1f)
        ) { tab ->
            if (tab == 0) {
                AccountPreferencesContent(repository = repository)
            } else {
                AchievementsScreen(repository = repository, showTopHeader = false)
            }
        }
    }
}

@Composable
private fun AccountPreferencesContent(
    repository: ScrollRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val dailyGoal by repository.preferencesManager.dailyGoalFlow.collectAsState(initial = 200)
    val dailyProtectionEnabled by repository.preferencesManager.dailyProtectionEnabledFlow.collectAsState(initial = false)
    val notificationsEnabled by repository.preferencesManager.notificationsEnabledFlow.collectAsState(initial = true)
    val longScrollAlertEnabled by repository.preferencesManager.longScrollAlertEnabledFlow.collectAsState(initial = true)
    val vibrationsEnabled by repository.preferencesManager.vibrationsEnabledFlow.collectAsState(initial = true)
    val overlayTransparency by repository.preferencesManager.overlayTransparencyFlow.collectAsState(initial = 0.85f)
    val overlayScale by repository.preferencesManager.overlayScaleFlow.collectAsState(initial = 1.0f)
    val userName by repository.preferencesManager.userNameFlow.collectAsState(initial = "Scroly User")
    val leaderboardJoined by repository.preferencesManager.leaderboardJoinedFlow.collectAsState(initial = false)
    val leaderboardEnabled by repository.preferencesManager.leaderboardEnabledFlow.collectAsState(initial = true)

    val app = context.applicationContext as ScrollApplication
    val leaderboardRepo = app.leaderboardRepository
    val syncManager = app.leaderboardSyncManager

    var devSettingsExpanded by remember { mutableStateOf(false) }

    var showEditNicknameDialog by remember { mutableStateOf(false) }
    var tempNickname by remember { mutableStateOf(userName) }
    var nicknameError by remember { mutableStateOf<String?>(null) }
    var isUpdatingNickname by remember { mutableStateOf(false) }

    var showDeleteLeaderboardDialog by remember { mutableStateOf(false) }
    var isDeletingLeaderboard by remember { mutableStateOf(false) }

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
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Weekly Leaderboard Controls
            Column {
                SettingsGroupHeader("Weekly leaderboard")
                ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            ScrolyIconBadge(
                                icon = Icons.Rounded.EmojiEvents,
                                tint = GoldPrimary,
                                size = 38.dp,
                                iconSize = 19.dp,
                                cornerRadius = 12.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Leaderboard nickname",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextWarmWhite
                                )
                                Text(
                                    text = if (leaderboardJoined) "$userName • changeable every 7 days" else userName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextWarmGrey
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(GoldPrimary.copy(alpha = 0.16f))
                                .border(1.dp, GoldPrimary.copy(alpha = 0.4f), CircleShape)
                                .testTag("settings_edit_nickname_button")
                                .clickable {
                                    tempNickname = userName
                                    nicknameError = null
                                    showEditNicknameDialog = true
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                androidx.compose.material3.Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit nickname",
                                    tint = GoldPrimary,
                                    modifier = Modifier.width(14.dp)
                                )
                                Text(
                                    text = "Edit",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = GlassStrokeSoft, modifier = Modifier.padding(vertical = 12.dp))

                    SettingsSwitchRow(
                        title = "Show me on leaderboard",
                        subtitle = "Share weekly reel counts in Champion & Doomscroller boards.",
                        checked = leaderboardEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                when (val res = leaderboardRepo.setLeaderboardVisibility(enabled)) {
                                    is ApiResult.Success -> {
                                        Toast.makeText(
                                            context,
                                            if (enabled) "Visible on weekly leaderboard" else "Hidden from weekly leaderboard",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    is ApiResult.Error -> {
                                        Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        icon = Icons.Rounded.Visibility,
                        paddingValues = PaddingValues(0.dp)
                    )

                    HorizontalDivider(color = GlassStrokeSoft, modifier = Modifier.padding(vertical = 14.dp))

                    ScrolyDangerButton(
                        text = if (isDeletingLeaderboard) "Deleting..." else "Delete my leaderboard data",
                        icon = Icons.Rounded.DeleteOutline,
                        onClick = {
                            if (!isDeletingLeaderboard) {
                                showDeleteLeaderboardDialog = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_leaderboard_data_button")
                    )
                }
            }

            // 1. Daily Limit Config
            Column {
                SettingsGroupHeader("Daily scroll limit")
                ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Daily limit target",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextWarmWhite
                            )
                            Text(
                                text = "Budget range up to 2000 reels",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextWarmGrey
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(GoldPrimary.copy(alpha = 0.16f))
                                .border(1.dp, GoldPrimary.copy(alpha = 0.4f), CircleShape)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "$dailyGoal reels",
                                style = MaterialTheme.typography.labelMedium,
                                color = GoldPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    ScrolySlider(
                        value = dailyGoal.toFloat(),
                        onValueChange = {
                            scope.launch { repository.preferencesManager.setDailyGoal(it.toInt()) }
                        },
                        valueRange = 50f..2000f,
                        steps = 38
                    )

                    HorizontalDivider(color = GlassStrokeSoft, modifier = Modifier.padding(vertical = 12.dp))

                    SettingsSwitchRow(
                        title = "Daily protection active",
                        subtitle = "Instantly block and lock apps once your daily limit is reached.",
                        checked = dailyProtectionEnabled,
                        onCheckedChange = {
                            scope.launch { repository.preferencesManager.setDailyProtectionEnabled(it) }
                        },
                        icon = Icons.Rounded.Shield,
                        paddingValues = PaddingValues(0.dp)
                    )
                }
            }

            // 2. Notifications Config
            Column {
                SettingsGroupHeader("Notifications")
                ScrolyCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
                    SettingsSwitchRow(
                        title = "Motivational reminders",
                        subtitle = "Friendly nudges to quit scrolling during long sessions.",
                        checked = notificationsEnabled,
                        onCheckedChange = {
                            scope.launch { repository.preferencesManager.setNotificationsEnabled(it) }
                        },
                        icon = Icons.Rounded.NotificationsActive,
                        paddingValues = PaddingValues(vertical = 12.dp)
                    )

                    HorizontalDivider(color = GlassStrokeSoft)

                    SettingsSwitchRow(
                        title = "Long Scroll Alert",
                        subtitle = if (notificationsEnabled) {
                            "Get a gentle notification after 40 minutes of continuous reels"
                        } else {
                            "Turn on Notifications above to enable 40-minute alerts"
                        },
                        checked = longScrollAlertEnabled,
                        onCheckedChange = {
                            scope.launch { repository.preferencesManager.setLongScrollAlertEnabled(it) }
                        },
                        icon = Icons.Rounded.Timer,
                        paddingValues = PaddingValues(vertical = 12.dp),
                        enabled = notificationsEnabled,
                        switchTestTag = "long_scroll_alert_switch"
                    )

                    HorizontalDivider(color = GlassStrokeSoft)

                    SettingsSwitchRow(
                        title = "Haptic vibration feedback",
                        subtitle = "Subtle buzz during warnings and goal updates.",
                        checked = vibrationsEnabled,
                        onCheckedChange = {
                            scope.launch { repository.preferencesManager.setVibrationsEnabled(it) }
                        },
                        icon = Icons.Rounded.Vibration,
                        paddingValues = PaddingValues(vertical = 12.dp)
                    )
                }
            }

            // 3. Overlay Customization
            Column {
                SettingsGroupHeader("Floating overlay")
                ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Overlay transparency",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextWarmWhite
                        )
                        Text(
                            text = "${(overlayTransparency * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = GoldPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    ScrolySlider(
                        value = overlayTransparency,
                        onValueChange = {
                            scope.launch { repository.preferencesManager.setOverlayTransparency(it) }
                        },
                        valueRange = 0.2f..1.0f
                    )
                }
            }

            // 4. Overlay Size Setting (separate section directly below Floating overlay)
            Column {
                SettingsGroupHeader("Overlay size")
                ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                    val safeScale = overlayScale.coerceIn(0.7f, 1.6f)
                    val cornerRadius = (16f * safeScale).dp

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bubble scale",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextWarmWhite
                            )
                            Text(
                                text = "Resize the floating counter bubble",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextWarmGrey
                            )
                        }
                        Text(
                            text = "${(safeScale * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = GoldPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Live scaled bubble preview
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(WarmCardSubtle)
                            .border(1.dp, GlassStrokeSoft, RoundedCornerShape(16.dp))
                            .padding(vertical = 16.dp, horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .alpha(overlayTransparency)
                                .clip(RoundedCornerShape(cornerRadius))
                                .background(Color(0xEE1A1A1A))
                                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(cornerRadius))
                                .padding(horizontal = (14f * safeScale).dp, vertical = (8f * safeScale).dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                AnimatedBrain(
                                    level = 1,
                                    size = (30f * safeScale).dp,
                                    minAnimatedSize = 96.dp
                                )
                                Spacer(modifier = Modifier.width((8f * safeScale).dp))
                                Text(
                                    text = "42",
                                    color = Color.White,
                                    style = ScrolyTextStyles.overlayCounter.copy(
                                        fontSize = (18f * safeScale).sp,
                                        lineHeight = (22f * safeScale).sp
                                    )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    ScrolySlider(
                        value = safeScale,
                        onValueChange = {
                            scope.launch { repository.preferencesManager.setOverlayScale(it) }
                        },
                        valueRange = 0.7f..1.6f,
                        modifier = Modifier.testTag("overlay_size_slider")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val presets = listOf(
                            "Small" to 0.80f,
                            "Normal" to 1.00f,
                            "Large" to 1.30f,
                            "XL" to 1.55f
                        )
                        presets.forEach { (label, presetValue) ->
                            val isSelected = kotlin.math.abs(safeScale - presetValue) < 0.08f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(if (isSelected) GoldPrimary else WarmCardSubtle)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) GoldPrimary else GlassStrokeSoft,
                                        shape = CircleShape
                                    )
                                    .testTag("overlay_size_preset_${label.lowercase()}")
                                    .clickable {
                                        scope.launch { repository.preferencesManager.setOverlayScale(presetValue) }
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) OnGoldDark else TextWarmGrey,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 5. App Updates (Beta channel & manual check)
            val betaUpdatesEnabled by repository.preferencesManager.betaUpdatesEnabledFlow.collectAsState(initial = false)
            val isCheckingUpdates by UpdateManager.isChecking.collectAsState()
            Column {
                SettingsGroupHeader("App updates")
                ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                    SettingsSwitchRow(
                        title = "Beta updates",
                        subtitle = "Get early test versions. May have bugs.",
                        checked = betaUpdatesEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                repository.preferencesManager.setBetaUpdatesEnabled(enabled)
                            }
                            UpdateManager.onBetaUpdatesToggled(enabled)
                        },
                        icon = Icons.Rounded.Science,
                        paddingValues = PaddingValues(0.dp),
                        switchTestTag = "beta_updates_switch"
                    )

                    HorizontalDivider(color = GlassStrokeSoft, modifier = Modifier.padding(vertical = 14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Installed version",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextWarmGrey
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextWarmWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    ScrolyOutlinedButton(
                        text = if (isCheckingUpdates) "Checking..." else "Check for updates",
                        icon = Icons.Rounded.Update,
                        onClick = {
                            if (!isCheckingUpdates) {
                                UpdateManager.checkForUpdate(force = true) { outcome ->
                                    when (outcome) {
                                        is UpdateCheckOutcome.UpToDate -> {
                                            Toast.makeText(
                                                context,
                                                "You're on the latest version (v${BuildConfig.VERSION_NAME}).",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                        is UpdateCheckOutcome.Failed -> {
                                            Toast.makeText(
                                                context,
                                                outcome.message,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                        else -> Unit
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("check_for_updates_button")
                    )
                }
            }

            // TODO: Remove temporary Champion Popup test button
            TemporaryChampionPopupTester(
                leaderboardApi = app.leaderboardApi
            )

            // 6. Collapsible Developer Settings (Diagnostics & Debug TreeDumps)
            val chevronRotation by animateFloatAsState(
                targetValue = if (devSettingsExpanded) 180f else 0f,
                animationSpec = tween(220),
                label = "dev_settings_chevron"
            )
            ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("developer_settings_toggle_row")
                        .clickable { devSettingsExpanded = !devSettingsExpanded },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScrolyIconBadge(
                        icon = Icons.Rounded.BugReport,
                        tint = if (devSettingsExpanded) GoldPrimary else TextWarmGrey,
                        size = 38.dp,
                        iconSize = 19.dp,
                        cornerRadius = 12.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Developer settings",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextWarmWhite
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Diagnostics & debug tools",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextWarmGrey
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (devSettingsExpanded) "Collapse developer settings" else "Expand developer settings",
                        tint = TextWarmGrey,
                        modifier = Modifier.rotate(chevronRotation)
                    )
                }

                AnimatedVisibility(
                    visible = devSettingsExpanded,
                    enter = expandVertically(tween(240)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = GlassStrokeSoft, modifier = Modifier.padding(vertical = 16.dp))

                        Text(
                            text = "Engine diagnostics",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextWarmWhite
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Verify live tracking status or force-restart the monitoring service. Counts stay safe.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextWarmGrey
                        )

                    Spacer(modifier = Modifier.height(14.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(WarmCardSubtle)
                            .border(1.dp, GlassStrokeSoft, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Tracking service",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextWarmWhite
                            )
                            ScrolyStatusPill(
                                text = if (isAccessibilityActive) "Active" else "Inactive",
                                color = if (isAccessibilityActive) WinGreen else DangerCrimson,
                                backgroundColor = if (isAccessibilityActive) WinGreenChipBg else DangerCrimson.copy(alpha = 0.2f),
                                showPulseDot = isAccessibilityActive
                            )
                        }

                        HorizontalDivider(color = GlassStrokeSoft)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Overlay permission",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextWarmWhite
                            )
                            ScrolyStatusPill(
                                text = if (isOverlayActive) "Granted" else "Not granted",
                                color = if (isOverlayActive) WinGreen else DangerCrimson,
                                backgroundColor = if (isOverlayActive) WinGreenChipBg else DangerCrimson.copy(alpha = 0.2f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    ScrolyPrimaryButton(
                        text = "Quick service restart",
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
                        text = "Hard reset permission (OFF/ON)",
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

                    HorizontalDivider(color = GlassStrokeSoft, modifier = Modifier.padding(vertical = 16.dp))

                    SettingsSwitchRow(
                        title = "TreeDump debug (IG, YT & FB)",
                        subtitle = "Log accessibility tree and layout fingerprints to debug/treedump.txt.",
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
                                if (started) "Open IG Reels or YT Shorts now, dump in 10s"
                                else "Accessibility service is not active. Enable Scroly first.",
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
                                if (started) "Open IG Reels or YT Shorts with comments open now, dump in 10s"
                                else "Accessibility service is not active. Enable Scroly first.",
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
                        accentColor = InfoBlue,
                        onClick = {
                            val started = com.example.service.ScrollAccessibilityService.startFacebookCountdownTreeDump()
                            Toast.makeText(
                                context,
                                if (started) "Open Facebook Reels now, dump in 10s"
                                else "Accessibility service is not active. Enable Scroly first.",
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
                        color = TextWarmGrey,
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

                    ScrolyDangerButton(
                        text = "Clear debug logs",
                        icon = Icons.Rounded.DeleteOutline,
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
                }
            }

            Spacer(modifier = Modifier.height(26.dp))
        }
    }

    if (showEditNicknameDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isUpdatingNickname) showEditNicknameDialog = false
            },
            containerColor = WarmCardSurface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = "Leaderboard nickname",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWarmWhite
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (leaderboardJoined) {
                            "2–16 characters (letters, numbers, spaces, _). You can change your nickname once every 7 days."
                        } else {
                            "Enter your display name."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryWarm
                    )
                    OutlinedTextField(
                        value = tempNickname,
                        onValueChange = { next ->
                            if (next.length <= 16) {
                                tempNickname = next
                                nicknameError = null
                            }
                        },
                        label = { Text("Nickname") },
                        singleLine = true,
                        enabled = !isUpdatingNickname,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldPrimary,
                            unfocusedBorderColor = GlassStrokeMedium,
                            focusedLabelColor = GoldPrimary,
                            unfocusedLabelColor = TextWarmGrey,
                            focusedTextColor = TextWarmWhite,
                            unfocusedTextColor = TextWarmWhite,
                            focusedContainerColor = WarmCardSubtle,
                            unfocusedContainerColor = WarmCardSubtle
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_nickname_input")
                    )
                    if (nicknameError != null) {
                        Text(
                            text = nicknameError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerCrimson
                        )
                    }
                }
            },
            confirmButton = {
                ScrolyPrimaryButton(
                    text = if (isUpdatingNickname) "Saving..." else "Save",
                    enabled = !isUpdatingNickname,
                    onClick = {
                        if (leaderboardJoined) {
                            val localError = LeaderboardRepository.validateNickname(tempNickname)
                            if (localError != null) {
                                nicknameError = localError
                                return@ScrolyPrimaryButton
                            }
                        }
                        isUpdatingNickname = true
                        nicknameError = null
                        scope.launch {
                            when (val res = leaderboardRepo.changeDisplayName(tempNickname)) {
                                is ApiResult.Success -> {
                                    isUpdatingNickname = false
                                    showEditNicknameDialog = false
                                    Toast.makeText(context, "Nickname updated!", Toast.LENGTH_SHORT).show()
                                }
                                is ApiResult.Error -> {
                                    isUpdatingNickname = false
                                    tempNickname = userName
                                    nicknameError = res.message
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("settings_save_nickname_button")
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (!isUpdatingNickname) showEditNicknameDialog = false
                    }
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextWarmGrey)
                }
            }
        )
    }

    if (showDeleteLeaderboardDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isDeletingLeaderboard) showDeleteLeaderboardDialog = false
            },
            containerColor = WarmCardSurface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = "Delete leaderboard data?",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWarmWhite
                )
            },
            text = {
                Text(
                    text = "This removes your profile and weekly scores from the online leaderboard. Your local phone stats stay untouched.\n\nYou won't be able to rejoin until next week's battle starts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondaryWarm
                )
            },
            confirmButton = {
                ScrolyDangerButton(
                    text = if (isDeletingLeaderboard) "Deleting..." else "Delete",
                    onClick = {
                        if (isDeletingLeaderboard) return@ScrolyDangerButton
                        isDeletingLeaderboard = true
                        scope.launch {
                            when (val res = leaderboardRepo.deleteMyLeaderboardData(syncManager)) {
                                is ApiResult.Success -> {
                                    isDeletingLeaderboard = false
                                    showDeleteLeaderboardDialog = false
                                    Toast.makeText(context, "Leaderboard data deleted.", Toast.LENGTH_SHORT).show()
                                }
                                is ApiResult.Error -> {
                                    isDeletingLeaderboard = false
                                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_delete_leaderboard_button")
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (!isDeletingLeaderboard) showDeleteLeaderboardDialog = false
                    }
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextWarmGrey)
                }
            }
        )
    }
}

@Composable
fun SettingsGroupHeader(title: String) {
    ScrolySectionHeader(title = title, accentColor = GoldPrimary)
}

@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector,
    paddingValues: PaddingValues = PaddingValues(16.dp),
    enabled: Boolean = true,
    switchTestTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.48f)
            .padding(paddingValues),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ScrolyIconBadge(
            icon = icon,
            tint = if (checked && enabled) GoldPrimary else TextWarmGrey,
            size = 38.dp,
            iconSize = 19.dp,
            cornerRadius = 12.dp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextWarmWhite
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextWarmGrey
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        ScrolySwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
        )
    }
}

// TODO: Remove temporary Champion Popup test button
@Composable
private fun TemporaryChampionPopupTester(
    leaderboardApi: LeaderboardApi
) {
    val scope = rememberCoroutineScope()
    var isLoadingPreview by remember { mutableStateOf(false) }
    var previewWinner by remember { mutableStateOf<WeekWinnerRow?>(null) }

    ScrolyOutlinedButton(
        text = if (isLoadingPreview) "Fetching champion..." else "Test Champion Popup 🏆",
        icon = Icons.Rounded.EmojiEvents,
        accentColor = GoldPrimary,
        onClick = {
            if (isLoadingPreview) return@ScrolyOutlinedButton
            isLoadingPreview = true
            scope.launch {
                val fetchedWinner = when (val res = leaderboardApi.getWeekWinners(weeksAgo = 1)) {
                    is ApiResult.Success -> res.data.firstOrNull {
                        it.board.equals("doomscroller", ignoreCase = true) && it.displayName.isNotBlank()
                    }
                    is ApiResult.Error -> null
                }
                previewWinner = fetchedWinner ?: WeekWinnerRow(
                    board = "doomscroller",
                    displayName = "AJAY",
                    total = 54,
                    isMe = true,
                    weekStart = "2026-12-07"
                )
                isLoadingPreview = false
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("test_champion_popup_button")
    )

    previewWinner?.let { winner ->
        ChampionPopupDialog(
            winner = winner,
            onDismiss = { previewWinner = null }
        )
    }
}
