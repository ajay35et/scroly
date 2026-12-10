package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Facebook
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DailyScroll
import com.example.data.ScrollRepository
import com.example.ui.components.BlocksSkeleton
import com.example.ui.theme.FacebookColor
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.GoldLockBadge
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InstagramColor
import com.example.ui.theme.OnGoldDark
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyIconBadge
import com.example.ui.theme.ScrolyScreenHeader
import com.example.ui.theme.ScrolySectionHeader
import com.example.ui.theme.ScrolySlider
import com.example.ui.theme.ScrolySwitch
import com.example.ui.theme.ScrolyTextStyles
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.TextWarmWhite
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmObsidianBg
import com.example.ui.theme.WinGreen
import com.example.ui.theme.YoutubeColor
import kotlinx.coroutines.launch

@Composable
fun BlocksScreen(
    repository: ScrollRepository,
    initialSubTab: Int = 0
) {
    var selectedSubTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header + 3-way pill segmented control (Rules / Battle / Stats)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 10.dp)
        ) {
            ScrolyScreenHeader(
                eyebrow = when (selectedSubTab) {
                    0 -> "App shield & timers"
                    1 -> "Weekly leaderboard"
                    else -> "Scroll trends"
                },
                title = when (selectedSubTab) {
                    0 -> "Blocks"
                    1 -> "Battle 🏆"
                    else -> "Stats"
                }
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
                listOf("Rules", "Battle 🏆", "Stats").forEachIndexed { idx, label ->
                    val active = selectedSubTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (active) GoldPrimary else Color.Transparent)
                            .testTag("blocks_subtab_$idx")
                            .clickable { selectedSubTab = idx }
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
            targetState = selectedSubTab,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "blocks_subtab_content",
            modifier = Modifier.weight(1f)
        ) { tab ->
            when (tab) {
                0 -> BlocksRulesContent(repository = repository)
                1 -> BattleLeaderboardContent(repository = repository)
                else -> AnalyticsScreen(repository = repository, showTopHeader = false)
            }
        }
    }
}

@Composable
private fun BlocksRulesContent(
    repository: ScrollRepository
) {
    val todayScrollOrNull: DailyScroll? by repository.getTodayScrollFlow().collectAsState(initial = null)
    if (todayScrollOrNull == null) {
        BlocksSkeleton()
        return
    }
    val todayScroll = todayScrollOrNull!!

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val dailyGoal by repository.preferencesManager.dailyGoalFlow.collectAsState(initial = 200)
    val dailyProtectionEnabled by repository.preferencesManager.dailyProtectionEnabledFlow.collectAsState(initial = true)

    var igLocked by remember { mutableStateOf(true) }
    var ytLocked by remember { mutableStateOf(true) }
    var fbLocked by remember { mutableStateOf(true) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Master Shield Card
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
                        GoldLockBadge(size = 44.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Master reel shield",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPureWhite
                            )
                            Text(
                                text = if (dailyProtectionEnabled) "Active • locks at $dailyGoal reels" else "Paused • tap to arm",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (dailyProtectionEnabled) WinGreen else TextWarmGrey
                            )
                        }
                    }
                    ScrolySwitch(
                        checked = dailyProtectionEnabled,
                        onCheckedChange = { checked ->
                            scope.launch {
                                repository.preferencesManager.setDailyProtectionEnabled(checked)
                            }
                        },
                        modifier = Modifier.testTag("blocks_master_shield_switch")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = GlassStrokeSoft)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Daily reel budget",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWarmWhite
                    )
                    Text(
                        text = "$dailyGoal reels",
                        style = ScrolyTextStyles.tabularNumberMedium,
                        color = GoldPrimary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                ScrolySlider(
                    value = dailyGoal.toFloat(),
                    onValueChange = {
                        scope.launch { repository.preferencesManager.setDailyGoal(it.toInt()) }
                    },
                    valueRange = 50f..2000f,
                    steps = 38
                )
            }

            // App Block Rows
            ScrolySectionHeader(
                title = "Guarded apps",
                accentColor = GoldPrimary,
                trailing = "${listOf(igLocked, ytLocked, fbLocked).count { it }} of 3 active"
            )

            ScrolyCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                AppRuleRow(
                    appName = "Instagram Reels",
                    subtitle = "${todayScroll.instagram} reels today • auto-shield",
                    icon = Icons.Rounded.PhotoCamera,
                    brandColor = InstagramColor,
                    checked = igLocked && dailyProtectionEnabled,
                    onCheckedChange = {
                        igLocked = it
                        Toast.makeText(
                            context,
                            if (it) "Instagram Reels guarded 🔒" else "Instagram Reels unguarded",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
                HorizontalDivider(color = GlassStrokeSoft)
                AppRuleRow(
                    appName = "YouTube Shorts",
                    subtitle = "${todayScroll.youtube} shorts today • auto-shield",
                    icon = Icons.Rounded.PlayArrow,
                    brandColor = YoutubeColor,
                    checked = ytLocked && dailyProtectionEnabled,
                    onCheckedChange = {
                        ytLocked = it
                        Toast.makeText(
                            context,
                            if (it) "YouTube Shorts guarded 🔒" else "YouTube Shorts unguarded",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
                HorizontalDivider(color = GlassStrokeSoft)
                AppRuleRow(
                    appName = "Facebook Reels",
                    subtitle = "${todayScroll.facebook} reels today • auto-shield",
                    icon = Icons.Rounded.Facebook,
                    brandColor = FacebookColor,
                    checked = fbLocked && dailyProtectionEnabled,
                    onCheckedChange = {
                        fbLocked = it
                        Toast.makeText(
                            context,
                            if (it) "Facebook Reels guarded 🔒" else "Facebook Reels unguarded",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun AppRuleRow(
    appName: String,
    subtitle: String,
    icon: ImageVector,
    brandColor: Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ScrolyIconBadge(
            icon = icon,
            tint = brandColor,
            size = 42.dp,
            iconSize = 21.dp,
            cornerRadius = 14.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = appName,
                style = MaterialTheme.typography.titleSmall,
                color = TextWarmWhite
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextWarmGrey
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        ScrolySwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
