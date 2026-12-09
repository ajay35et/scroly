package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Facebook
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DailyScroll
import com.example.data.ScrollRepository
import com.example.ui.components.BrainMascot
import com.example.ui.components.MascotMood
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.DeepAmberBrown
import com.example.ui.theme.FacebookColor
import com.example.ui.theme.GlassStrokeMedium
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.GoldLockBadge
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InstagramColor
import com.example.ui.theme.LeaderboardMagenta
import com.example.ui.theme.LeaderboardPlum
import com.example.ui.theme.OnGoldDark
import com.example.ui.theme.PodiumChipBlue
import com.example.ui.theme.PodiumChipGold
import com.example.ui.theme.PodiumChipGreen
import com.example.ui.theme.PodiumChipLilac
import com.example.ui.theme.PodiumChipYellow
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyIconBadge
import com.example.ui.theme.ScrolyOutlinedButton
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.ScrolyScreenHeader
import com.example.ui.theme.ScrolySectionHeader
import com.example.ui.theme.ScrolySlider
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.ScrolySwitch
import com.example.ui.theme.ScrolyTextStyles
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.TextWarmWhite
import com.example.ui.theme.WarmCardSubtle
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmCream
import com.example.ui.theme.WarmObsidianBg
import com.example.ui.theme.WinGreen
import com.example.ui.theme.WinGreenChipBg
import com.example.ui.theme.YoutubeColor
import kotlinx.coroutines.launch

@Composable
fun BlocksScreen(
    repository: ScrollRepository,
    initialSubTab: Int = 0,
    onOpenPaywall: () -> Unit = {}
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
                    1 -> "Squad showdown"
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
                0 -> BlocksRulesContent(repository = repository, onOpenPaywall = onOpenPaywall)
                1 -> BattleLeaderboardContent(repository = repository)
                else -> AnalyticsScreen(repository = repository, showTopHeader = false)
            }
        }
    }
}

@Composable
private fun BlocksRulesContent(
    repository: ScrollRepository,
    onOpenPaywall: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val todayScroll by repository.getTodayScrollFlow().collectAsState(initial = DailyScroll(""))
    val dailyGoal by repository.preferencesManager.dailyGoalFlow.collectAsState(initial = 200)
    val dailyProtectionEnabled by repository.preferencesManager.dailyProtectionEnabledFlow.collectAsState(initial = true)

    var igLocked by remember { mutableStateOf(true) }
    var ytLocked by remember { mutableStateOf(true) }
    var fbLocked by remember { mutableStateOf(true) }
    var selectedSchedule by remember { mutableStateOf("Bedtime 11pm") }

    val timeLockPresets = listOf("15m cooldown", "1h focus", "Bedtime 11pm", "Strict all day")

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

            // Time-Lock Presets Card
            ScrolySectionHeader(
                title = "Time-lock schedule",
                accentColor = AmberGlow
            )

            ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ScrolyIconBadge(
                        icon = Icons.Rounded.Schedule,
                        tint = GoldPrimary,
                        size = 38.dp,
                        iconSize = 20.dp
                    )
                    Column {
                        Text(
                            text = "Lock window",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextWarmWhite
                        )
                        Text(
                            text = "Active preset: $selectedSchedule",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextWarmGrey
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    timeLockPresets.forEach { preset ->
                        val isSelected = selectedSchedule == preset
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) GoldPrimary else WarmCardSubtle)
                                .border(
                                    1.dp,
                                    if (isSelected) GoldPrimary else GlassStrokeSoft,
                                    CircleShape
                                )
                                .clickable {
                                    selectedSchedule = preset
                                    Toast.makeText(context, "Time-lock set to $preset", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) OnGoldDark else TextWarmWhite,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                ScrolyPrimaryButton(
                    text = "Lock reels now",
                    icon = Icons.Rounded.Lock,
                    onClick = {
                        scope.launch {
                            repository.preferencesManager.setDailyProtectionEnabled(true)
                            igLocked = true
                            ytLocked = true
                            fbLocked = true
                            Toast.makeText(context, "Shield locked ($selectedSchedule) 🔒", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blocks_lock_now_button")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "🔒 Nothing leaves your phone. Strict mode available in Pro.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextWarmGrey,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPaywall() },
                    textAlign = TextAlign.Center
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

private data class PodiumFriend(
    val rank: Int,
    val name: String,
    val reels: Int,
    val barHeight: Dp,
    val chipColor: Color,
    val mood: MascotMood,
    val isUser: Boolean = false
)

@Composable
fun BattleLeaderboardContent(
    repository: ScrollRepository
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val todayScroll by repository.getTodayScrollFlow().collectAsState(initial = DailyScroll(""))
    val userName by repository.preferencesManager.userNameFlow.collectAsState(initial = "You")
    var battleAccepted by remember { mutableStateOf(false) }

    val userScore = todayScroll.total.coerceAtLeast(36)
    val rivalScore = 93
    val shortUserName = remember(userName) {
        val first = userName.trim().split(" ").firstOrNull().orEmpty()
        if (first.isBlank() || first.equals("Scroly", ignoreCase = true)) "You" else first.take(8)
    }

    // Visual podium order: 4th, 2nd, 1st (center tallest), 3rd, 5th
    val podiumEntries = remember(shortUserName, userScore) {
        listOf(
            PodiumFriend(4, "Maya", 74, 72.dp, PodiumChipLilac, MascotMood.TIRED),
            PodiumFriend(2, shortUserName, userScore, 108.dp, PodiumChipBlue, MascotMood.HAPPY, isUser = true),
            PodiumFriend(1, "Aarav", 18, 134.dp, PodiumChipGold, MascotMood.HAPPY),
            PodiumFriend(3, "Rohan", 52, 88.dp, PodiumChipGreen, MascotMood.OKAY),
            PodiumFriend(5, "Zoya", 119, 58.dp, PodiumChipYellow, MascotMood.WORN_OUT)
        )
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Anime 1v1 Duel Card with Lightning Bolt & Gold Score Bubbles
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .border(1.dp, GlassStrokeMedium, RoundedCornerShape(26.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_battle_duel_1796817502943),
                    contentDescription = "Scroll battle duel between you and a friend",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(215.dp)
                )
                // Bottom scrim so score bubbles & labels pop crisply
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(215.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.78f)
                                )
                            )
                        )
                )

                // Top status pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScrolyStatusPill(
                        text = if (battleAccepted) "Battle live ⚡" else "1v1 Duel",
                        color = GoldPrimary,
                        backgroundColor = Color.Black.copy(alpha = 0.55f),
                        showPulseDot = true
                    )
                    Text(
                        text = "Lowest reels wins 🏆",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmCream
                    )
                }

                // Round Gold Score Bubbles ("36", "93") + YOU / FRIEND labels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DuelScoreBubble(score = "$userScore", label = "YOU", isWinning = userScore <= rivalScore)
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "Versus",
                        tint = GoldPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                    DuelScoreBubble(score = "$rivalScore", label = "FRIEND", isWinning = rivalScore < userScore)
                }
            }

            ScrolyPrimaryButton(
                text = if (battleAccepted) "Battle accepted ⚡" else "Accept Battle",
                icon = Icons.Rounded.Bolt,
                onClick = {
                    battleAccepted = true
                    Toast.makeText(context, "Duel is ON! Keep your reels low 🔥", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("accept_battle_button")
            )

            // 2. Purple-Magenta Podium Card with 5 Friends & Pastel Name Chips
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.verticalGradient(listOf(LeaderboardPlum, LeaderboardMagenta)))
                    .border(1.dp, GlassStrokeMedium, RoundedCornerShape(28.dp))
                    .padding(18.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Weekly podium 👑",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPureWhite
                            )
                            Text(
                                text = "Defend your crown",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondaryWarm
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            ScrolyStatusPill(
                                text = "2nd of 5",
                                color = GoldPrimary,
                                backgroundColor = Color.Black.copy(alpha = 0.35f)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "14h 22m left",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmCream
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // 5 Stepped Bars with Brain Mascot on top & Pastel Name Tags below
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        podiumEntries.forEach { entry ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                BrainMascot(
                                    mood = entry.mood,
                                    size = if (entry.rank == 1) 52.dp else 40.dp,
                                    showCrown = entry.rank == 1,
                                    showHands = false,
                                    animateBounce = entry.rank <= 2
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(entry.barHeight)
                                        .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
                                        .background(
                                            if (entry.isUser) {
                                                Brush.verticalGradient(listOf(GoldPrimary, AmberGlow))
                                            } else {
                                                Brush.verticalGradient(
                                                    listOf(
                                                        Color.White.copy(alpha = 0.24f),
                                                        Color.White.copy(alpha = 0.08f)
                                                    )
                                                )
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            if (entry.isUser) WarmCream else GlassStrokeSoft,
                                            RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
                                        )
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "#${entry.rank}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (entry.isUser) DeepAmberBrown else WarmCream,
                                            fontWeight = FontWeight.Black
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${entry.reels}",
                                            style = ScrolyTextStyles.tabularNumberMedium.copy(fontSize = 15.sp),
                                            color = if (entry.isUser) OnGoldDark else TextPureWhite,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                // Pastel name chip
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(entry.chipColor)
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = OnGoldDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ScrolyOutlinedButton(
                text = "Challenge Your Friend",
                icon = Icons.Rounded.Share,
                accentColor = GoldPrimary,
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "I'm at $userScore reels today on Scroly 🧠🔥 Bet you can't beat my streak!"
                        )
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Challenge a friend"))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("challenge_friend_button")
            )

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun DuelScoreBubble(
    score: String,
    label: String,
    isWinning: Boolean
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(
                    if (isWinning) Brush.verticalGradient(listOf(GoldPrimary, AmberGlow))
                    else Brush.verticalGradient(listOf(WarmCardSurface, WarmCardSubtle))
                )
                .border(2.dp, if (isWinning) WarmCream else GlassStrokeMedium, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = score,
                style = ScrolyTextStyles.tabularNumberLarge.copy(fontSize = 22.sp),
                color = if (isWinning) OnGoldDark else TextPureWhite
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isWinning) GoldPrimary else TextSecondaryWarm,
            fontWeight = FontWeight.Black
        )
    }
}
