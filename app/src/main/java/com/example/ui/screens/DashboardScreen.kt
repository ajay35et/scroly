package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Facebook
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NaturePeople
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ScrollApplication
import com.example.data.DailyScroll
import com.example.data.ScrollRepository
import com.example.leaderboard.ApiErrorCode
import com.example.leaderboard.ApiResult
import com.example.leaderboard.HomeHighlights
import com.example.leaderboard.LastWeekWinners
import com.example.leaderboard.LeaderboardRepository
import com.example.ui.components.MascotProgressRing
import com.example.ui.components.UpdateDownloadIcon
import com.example.ui.components.WeeklyResultsCard
import com.example.ui.components.mascotMoodFor
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BrainPink
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.DangerRed
import com.example.ui.theme.FacebookColor
import com.example.ui.theme.GlassStrokeMedium
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.GoldLockBadge
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InfoCyan
import com.example.ui.theme.InstagramColor
import com.example.ui.theme.LeaderboardMagenta
import com.example.ui.theme.LeaderboardPlum
import com.example.ui.theme.SceneLosingStops
import com.example.ui.theme.SceneMorningStops
import com.example.ui.theme.SceneWinStops
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyIconBadge
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.ScrolySectionHeader
import com.example.ui.theme.ScrolySlider
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.ScrolySwitch
import com.example.ui.theme.ScrolyTextStyles
import com.example.ui.theme.ScrolyTheme
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.TextWarmWhite
import com.example.ui.theme.WarmCardElevated
import com.example.ui.theme.WarmCardSubtle
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmCream
import com.example.ui.theme.WarmObsidianBg
import com.example.ui.theme.WinGreen
import com.example.ui.theme.WinGreenChipBg
import com.example.ui.theme.YoutubeColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    repository: ScrollRepository,
    onOpenBattle: () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val context = LocalContext.current
    val app = context.applicationContext as ScrollApplication
    val leaderboardRepo = app.leaderboardRepository

    val todayScroll by repository.getTodayScrollFlow().collectAsState(initial = DailyScroll(""))
    val allScrolls by repository.allDailyScrolls.collectAsState(initial = emptyList())
    val dailyGoal by repository.preferencesManager.dailyGoalFlow.collectAsState(initial = 200)
    val dailyProtectionEnabled by repository.preferencesManager.dailyProtectionEnabledFlow.collectAsState(initial = true)
    val userName by repository.preferencesManager.userNameFlow.collectAsState(initial = "Scroly User")
    val userAvatarUri by repository.preferencesManager.userAvatarUriFlow.collectAsState(initial = "")
    val leaderboardJoined by repository.preferencesManager.leaderboardJoinedFlow.collectAsState(initial = false)
    val rejoinBlockedUntilSec by repository.preferencesManager.leaderboardRejoinBlockedUntilEpochSecFlow.collectAsState(initial = 0L)
    val dismissedResultsWeekStart by repository.preferencesManager.dismissedResultsWeekStartFlow.collectAsState(initial = "")

    var showProfileDialog by remember { mutableStateOf(false) }
    var showLockSheet by remember { mutableStateOf(false) }

    var homeHighlights by remember { mutableStateOf<HomeHighlights?>(null) }
    var highlightsLoading by remember { mutableStateOf(false) }
    var highlightsOffline by remember { mutableStateOf(false) }
    var lastWeekWinners by remember { mutableStateOf<LastWeekWinners?>(null) }
    var nowEpochSec by remember { mutableStateOf(System.currentTimeMillis() / 1000L) }

    LaunchedEffect(rejoinBlockedUntilSec) {
        nowEpochSec = System.currentTimeMillis() / 1000L
        while (rejoinBlockedUntilSec > nowEpochSec) {
            delay(30_000L)
            nowEpochSec = System.currentTimeMillis() / 1000L
        }
    }

    LaunchedEffect(leaderboardJoined) {
        val cached = leaderboardRepo.getCachedHomeHighlights()
        if (cached != null) {
            homeHighlights = cached
        }
        val cachedWinners = leaderboardRepo.getCachedLastWeekWinners()
        if (cachedWinners != null) {
            lastWeekWinners = cachedWinners
        }
        if (!leaderboardJoined) {
            highlightsLoading = false
            highlightsOffline = false
            lastWeekWinners = null
            return@LaunchedEffect
        }
        if (cached == null) {
            highlightsLoading = true
        }
        launch {
            val fetchedWinners = leaderboardRepo.fetchLastWeekWinners()
            if (fetchedWinners != null) {
                lastWeekWinners = fetchedWinners
            }
        }
        val (snapshot, result) = leaderboardRepo.fetchHomeHighlights(forceRefresh = false)
        highlightsLoading = false
        when (result) {
            is ApiResult.Success -> {
                homeHighlights = result.data
                highlightsOffline = false
            }
            is ApiResult.Error -> {
                if (snapshot != null) {
                    homeHighlights = snapshot
                }
                highlightsOffline = result.code == ApiErrorCode.NETWORK
            }
        }
    }

    var isLoading by remember { mutableStateOf(true) }
    LaunchedEffect(todayScroll, allScrolls) {
        if (todayScroll.date.isNotEmpty() && allScrolls.isNotEmpty()) {
            delay(320)
            isLoading = false
        } else {
            delay(500)
            isLoading = false
        }
    }

    if (isLoading) {
        SkeletonLoader()
        return
    }

    val rawRatio = if (dailyGoal > 0) todayScroll.total.toFloat() / dailyGoal.toFloat() else 0f
    val remainingGoal = max(0, dailyGoal - todayScroll.total)
    val overBy = max(0, todayScroll.total - dailyGoal)
    val isOverLimit = todayScroll.total >= dailyGoal && dailyGoal > 0
    val estimatedMinutes = remember(todayScroll.total) {
        (todayScroll.total * 12) / 60
    }
    val mascotMood = mascotMoodFor(rawRatio, estimatedMinutes)

    // Smooth lightweight auto-cycling background gradient: red -> blue -> green -> red
    val bgTransition = rememberInfiniteTransition(label = "home_bg_cycle")
    val bgPhase by bgTransition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "home_bg_phase"
    )
    val heroGradientStops = when {
        bgPhase < 1f -> List(3) { i -> lerp(SceneLosingStops[i], SceneMorningStops[i], bgPhase) }
        bgPhase < 2f -> List(3) { i -> lerp(SceneMorningStops[i], SceneWinStops[i], bgPhase - 1f) }
        else -> List(3) { i -> lerp(SceneWinStops[i], SceneLosingStops[i], bgPhase - 2f) }
    } + WarmObsidianBg

    val weeklyAverage = remember(allScrolls) {
        if (allScrolls.isEmpty()) 0 else {
            val total = allScrolls.take(7).sumOf { it.total }
            total / max(1, allScrolls.take(7).size)
        }
    }

    val productivityScore = remember(todayScroll.total, dailyGoal) {
        if (todayScroll.total == 0) 100
        else {
            val ratio = todayScroll.total.toFloat() / dailyGoal.toFloat()
            max(0, (100 * (1.0f - ratio)).toInt())
        }
    }

    val mostUsedPlatform = remember(todayScroll) {
        val list = listOf(
            "Instagram" to todayScroll.instagram,
            "YouTube" to todayScroll.youtube,
            "Facebook" to todayScroll.facebook
        )
        val maxPair = list.maxByOrNull { it.second }
        if (maxPair == null || maxPair.second == 0) "None" else maxPair.first
    }

    val statusPillText = when {
        overBy > 0 -> "$overBy over $dailyGoal"
        isOverLimit -> "Limit hit"
        else -> "$remainingGoal left of $dailyGoal"
    }
    val statusPillColor = when {
        isOverLimit -> DangerCrimson
        rawRatio >= 0.70f -> AmberGlow
        else -> WinGreen
    }
    val statusPillBg = when {
        isOverLimit -> DangerRed.copy(alpha = 0.24f)
        rawRatio >= 0.70f -> AmberGlow.copy(alpha = 0.20f)
        else -> WinGreenChipBg.copy(alpha = 0.85f)
    }

    val heroTitle = when {
        overBy > 0 -> "Over your limit"
        isOverLimit -> "Lao, mobile do idhar"
        rawRatio >= 0.70f -> "Easy there 🧠"
        else -> "Brain feeling fresh"
    }
    val heroSubtitle = when {
        isOverLimit -> "Daily limit reached — lock reels now?"
        rawRatio >= 0.70f -> "Only $remainingGoal reels left before shield locks"
        else -> "Daily limit: $dailyGoal reels"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg)
            .verticalScroll(scrollState),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Auto-cycling red -> blue -> green gradient melting cleanly into #0A0907
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(colors = heroGradientStops))
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top bar: Greeting + Avatar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Today",
                            style = MaterialTheme.typography.headlineLarge,
                            color = TextPureWhite
                        )
                        val displayName = remember(userName) {
                            if (userName.length > 16) userName.take(14) + ".." else userName
                        }
                        Text(
                            text = "Hey $displayName 🧠",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondaryWarm
                        )
                    }

                    // Update icon (when postponed/minimized) + Clickable profile avatar
                    val initials = remember(userName) {
                        userName.split(" ")
                            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                            .take(2)
                            .joinToString("")
                            .ifEmpty { "SG" }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UpdateDownloadIcon()

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(WarmCardSurface.copy(alpha = 0.75f))
                                .border(1.5.dp, GoldPrimary.copy(alpha = 0.7f), CircleShape)
                                .testTag("profile_avatar_button")
                                .clickable { showProfileDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            if (userAvatarUri.isNotEmpty()) {
                                Text(text = userAvatarUri, fontSize = 20.sp)
                            } else {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = GoldPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // HERO ELEMENT: Progress Ring with Bouncing Pink Brain Mascot
                MascotProgressRing(
                    progress = rawRatio,
                    mood = mascotMood,
                    size = 212.dp,
                    showCrown = false
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Key Number (56sp Black tabular counter)
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "${todayScroll.total}",
                        style = ScrolyTextStyles.heroCounter,
                        color = TextPureWhite
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "/ $dailyGoal reels",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextSecondaryWarm,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Status Pill ("X left of Y" / "Limit hit" / "X over Y")
                ScrolyStatusPill(
                    text = statusPillText,
                    color = statusPillColor,
                    backgroundColor = statusPillBg,
                    showPulseDot = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = heroTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPureWhite,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = heroSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondaryWarm,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Primary Gold 56dp Pill CTA ("Lock reels" / "Lock now")
                ScrolyPrimaryButton(
                    text = if (dailyProtectionEnabled) "Lock reels" else "Lock now",
                    icon = Icons.Rounded.Lock,
                    onClick = { showLockSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("today_lock_button")
                )
            }
        }

        // Body Content on Warm Near-Black (#0A0907)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val visibleWinners = lastWeekWinners?.takeIf {
                leaderboardJoined &&
                    it.doomscroller != null &&
                    dismissedResultsWeekStart != it.weekStart
            }
            if (visibleWinners != null) {
                WeeklyResultsCard(
                    winners = visibleWinners,
                    onDismiss = {
                        coroutineScope.launch {
                            repository.preferencesManager.setDismissedResultsWeekStart(visibleWinners.weekStart)
                        }
                    }
                )
            }

            // 1. Friend Battle / Podium Entry Banner (Plum -> Magenta gradient)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.horizontalGradient(listOf(LeaderboardPlum, LeaderboardMagenta)))
                    .border(1.dp, GlassStrokeMedium, RoundedCornerShape(24.dp))
                    .testTag("today_battle_banner")
                    .clickable { onOpenBattle() }
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val topDoom = homeHighlights?.topDoomscroller
                    val topChamp = homeHighlights?.topChampion
                    val isRejoinBlocked = !leaderboardJoined && rejoinBlockedUntilSec > nowEpochSec
                    val bannerTitle = when {
                        !leaderboardJoined -> "Join the weekly leaderboard"
                        highlightsLoading && homeHighlights == null -> "Loading weekly leaders..."
                        topDoom != null -> "${topDoom.displayName} • ${topDoom.total} reels"
                        else -> "No reels logged this week"
                    }
                    val bannerSubtitle = when {
                        isRejoinBlocked -> "Wait for next week's battle"
                        !leaderboardJoined -> "Tap Podium to set your nickname & compete"
                        highlightsLoading && homeHighlights == null -> "🏆 Champion: Fetching..."
                        else -> {
                            val champPart = if (topChamp != null) {
                                "🏆 Champion: ${topChamp.displayName} • ${topChamp.total}"
                            } else {
                                "🏆 Champion: Qualifying..."
                            }
                            if (highlightsOffline) "$champPart • Offline" else champPart
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Weekly Doomscroller 👑",
                            style = MaterialTheme.typography.labelMedium,
                            color = GoldPrimary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = bannerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = bannerSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondaryWarm,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(GoldPrimary)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Podium →",
                            style = MaterialTheme.typography.labelMedium,
                            color = ScrolyTheme.colors.onGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // 3. Platform Metrics Row (Instagram, YouTube, Facebook)
            ScrolySectionHeader(
                title = "Platform counts",
                accentColor = GoldPrimary,
                trailing = "${todayScroll.total} total"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PlatformMiniCard(
                    name = "Insta",
                    count = todayScroll.instagram,
                    brandColor = InstagramColor,
                    icon = Icons.Rounded.PhotoCamera,
                    modifier = Modifier.weight(1f)
                )
                PlatformMiniCard(
                    name = "YouTube",
                    count = todayScroll.youtube,
                    brandColor = YoutubeColor,
                    icon = Icons.Rounded.PlayArrow,
                    modifier = Modifier.weight(1f)
                )
                PlatformMiniCard(
                    name = "Facebook",
                    count = todayScroll.facebook,
                    brandColor = FacebookColor,
                    icon = Icons.Rounded.Facebook,
                    modifier = Modifier.weight(1f)
                )
            }

            // 4. Discipline Engine Compact Grid
            ScrolySectionHeader(
                title = "Focus pulse",
                accentColor = AmberGlow
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCardPolish(
                    title = "Focus score",
                    value = "$productivityScore%",
                    subtext = "Mindfulness index",
                    icon = Icons.Rounded.Bolt,
                    color = GoldPrimary,
                    modifier = Modifier.weight(1f)
                )
                MetricCardPolish(
                    title = "Weekly avg",
                    value = "$weeklyAverage",
                    subtext = "reels / day",
                    icon = Icons.Rounded.ShowChart,
                    color = InfoCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCardPolish(
                    title = "Est. time",
                    value = "~${estimatedMinutes}m",
                    subtext = "spent scrolling",
                    icon = Icons.Rounded.Timer,
                    color = WinGreen,
                    modifier = Modifier.weight(1f)
                )
                MetricCardPolish(
                    title = "Top app",
                    value = mostUsedPlatform,
                    subtext = "Most active today",
                    icon = Icons.Rounded.PieChart,
                    color = BrainPink,
                    modifier = Modifier.weight(1f)
                )
            }

            // 5. Segmented Platform Distribution Bar
            DistributionChartPolish(todayScroll = todayScroll)

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Bottom Sheet: Quick Lock & Limit Sheet (28dp top radius, drag handle, stacked gold CTA)
    if (showLockSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showLockSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = WarmCardSurface,
            contentColor = TextWarmWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GoldLockBadge(size = 44.dp)
                    Column {
                        Text(
                            text = "Lock reels",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPureWhite
                        )
                        Text(
                            text = "Shield snaps shut as soon as you hit your budget.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextWarmGrey
                        )
                    }
                }

                // Daily Limit Slider
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(WarmCardSubtle)
                        .border(1.dp, GlassStrokeSoft, RoundedCornerShape(20.dp))
                        .padding(16.dp)
                ) {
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
                    Spacer(modifier = Modifier.height(8.dp))
                    ScrolySlider(
                        value = dailyGoal.toFloat(),
                        onValueChange = {
                            coroutineScope.launch {
                                repository.preferencesManager.setDailyGoal(it.toInt())
                            }
                        },
                        valueRange = 50f..2000f,
                        steps = 38
                    )
                }

                // Protection Toggle Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(WarmCardSubtle)
                        .border(1.dp, GlassStrokeSoft, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-lock apps at limit",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextWarmWhite
                        )
                        Text(
                            text = "Blocks IG Reels, YT Shorts & FB Reels",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextWarmGrey
                        )
                    }
                    ScrolySwitch(
                        checked = dailyProtectionEnabled,
                        onCheckedChange = { checked ->
                            coroutineScope.launch {
                                repository.preferencesManager.setDailyProtectionEnabled(checked)
                            }
                        },
                        modifier = Modifier.testTag("dashboard_daily_protection_switch")
                    )
                }

                ScrolyPrimaryButton(
                    text = if (dailyProtectionEnabled) "Keep shield locked" else "Lock now",
                    icon = Icons.Rounded.Lock,
                    onClick = {
                        coroutineScope.launch {
                            if (!dailyProtectionEnabled) {
                                repository.preferencesManager.setDailyProtectionEnabled(true)
                            }
                            showLockSheet = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Profile Setup Dialog
    if (showProfileDialog) {
        var tempName by remember { mutableStateOf(userName) }
        var tempAvatar by remember { mutableStateOf(userAvatarUri) }
        var profileNameError by remember { mutableStateOf<String?>(null) }
        var isSavingProfile by remember { mutableStateOf(false) }
        val avatars = listOf("🧠", "🔥", "👑", "🛡️", "🦅", "🦊", "🦁", "🦉", "⚡", "😴")

        AlertDialog(
            onDismissRequest = { if (!isSavingProfile) showProfileDialog = false },
            containerColor = WarmCardSurface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = "Customize profile",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWarmWhite
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OutlinedTextField(
                        value = tempName,
                        onValueChange = {
                            if (!leaderboardJoined || it.length <= 16) {
                                tempName = it
                                profileNameError = null
                            }
                        },
                        label = { Text("Your name") },
                        singleLine = true,
                        enabled = !isSavingProfile,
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
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (profileNameError != null) {
                        Text(
                            text = profileNameError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerCrimson
                        )
                    }

                    Text(
                        text = "Pick your vibe emoji",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondaryWarm
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        avatars.forEach { emoji ->
                            val isSelected = tempAvatar == emoji
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) GoldPrimary.copy(alpha = 0.22f)
                                        else WarmCardSubtle
                                    )
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) GoldPrimary else GlassStrokeSoft,
                                        shape = CircleShape
                                    )
                                    .clickable { tempAvatar = emoji },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(emoji, fontSize = 22.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                ScrolyPrimaryButton(
                    text = if (isSavingProfile) "Saving..." else "Save",
                    enabled = !isSavingProfile,
                    onClick = {
                        if (leaderboardJoined && tempName.trim() != userName.trim()) {
                            val localError = LeaderboardRepository.validateNickname(tempName)
                            if (localError != null) {
                                profileNameError = localError
                                return@ScrolyPrimaryButton
                            }
                        }
                        isSavingProfile = true
                        profileNameError = null
                        coroutineScope.launch {
                            repository.preferencesManager.setUserAvatarUri(tempAvatar)
                            when (val res = leaderboardRepo.changeDisplayName(tempName)) {
                                is ApiResult.Success -> {
                                    isSavingProfile = false
                                    showProfileDialog = false
                                }
                                is ApiResult.Error -> {
                                    isSavingProfile = false
                                    tempName = userName
                                    profileNameError = res.message
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("profile_save_button")
                )
            },
            dismissButton = {
                TextButton(onClick = { if (!isSavingProfile) showProfileDialog = false }) {
                    Text(
                        "Cancel",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextWarmGrey
                    )
                }
            }
        )
    }
}

@Composable
fun PlatformMiniCard(
    name: String,
    count: Int,
    brandColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
        border = BorderStroke(1.dp, GlassStrokeSoft),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ScrolyIconBadge(
                icon = icon,
                tint = brandColor,
                contentDescription = "$name icon",
                size = 38.dp,
                iconSize = 19.dp,
                cornerRadius = 13.dp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                color = TextWarmGrey
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "$count",
                style = ScrolyTextStyles.tabularNumberLarge.copy(fontSize = 24.sp),
                color = TextPureWhite
            )
        }
    }
}

@Composable
fun MetricCardPolish(
    title: String,
    value: String,
    subtext: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
        border = BorderStroke(1.dp, GlassStrokeSoft),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextWarmGrey,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                ScrolyIconBadge(
                    icon = icon,
                    tint = color,
                    size = 30.dp,
                    iconSize = 16.dp,
                    cornerRadius = 10.dp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = value,
                style = ScrolyTextStyles.tabularNumberLarge.copy(fontSize = 24.sp),
                color = TextPureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = subtext,
                style = MaterialTheme.typography.bodySmall,
                color = TextWarmGrey,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DistributionChartPolish(todayScroll: DailyScroll) {
    val total = todayScroll.total
    val hasData = total > 0

    val igRatio = if (hasData) todayScroll.instagram.toFloat() / total.toFloat() else 0f
    val ytRatio = if (hasData) todayScroll.youtube.toFloat() / total.toFloat() else 0f
    val fbRatio = if (hasData) todayScroll.facebook.toFloat() / total.toFloat() else 0f

    ScrolyCard(contentPadding = PaddingValues(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Scroll breakdown",
                style = MaterialTheme.typography.titleMedium,
                color = TextWarmWhite
            )
            Text(
                text = if (hasData) "$total reels" else "Zero today 🔥",
                style = MaterialTheme.typography.labelMedium,
                color = GoldPrimary
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (!hasData) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(WarmCardSubtle)
                    .padding(vertical = 16.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Clean slate so far — your brain is thriving 🧠✨",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryWarm,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(WarmCardSubtle)
            ) {
                if (igRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(igRatio)
                            .fillMaxHeight()
                            .background(InstagramColor)
                    )
                }
                if (ytRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(ytRatio)
                            .fillMaxHeight()
                            .background(YoutubeColor)
                    )
                }
                if (fbRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(fbRatio)
                            .fillMaxHeight()
                            .background(FacebookColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DistributionLegendChip("Insta", "${(igRatio * 100).toInt()}%", InstagramColor)
                DistributionLegendChip("YT", "${(ytRatio * 100).toInt()}%", YoutubeColor)
                DistributionLegendChip("FB", "${(fbRatio * 100).toInt()}%", FacebookColor)
            }
        }
    }
}

@Composable
private fun DistributionLegendChip(label: String, percent: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = "$label $percent",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondaryWarm
        )
    }
}

@Composable
fun SkeletonLoader() {
    val infiniteTransition = rememberInfiniteTransition(label = "skeleton_shimmer")
    val shimmerTranslate by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(WarmCardSurface, WarmCardElevated, WarmCardSurface),
        start = Offset(shimmerTranslate - 300f, 0f),
        end = Offset(shimmerTranslate, 200f)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(20.dp))
        Box(
            modifier = Modifier
                .size(190.dp)
                .clip(CircleShape)
                .background(shimmerBrush)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(CircleShape)
                .background(shimmerBrush)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(shimmerBrush)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(110.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(shimmerBrush)
                )
            }
        }
    }
}

fun getAchievementIconAndColor(badgeId: String): Pair<ImageVector, Color> {
    return when {
        badgeId.contains("streak", ignoreCase = true) -> Icons.Rounded.LocalFireDepartment to AmberGlow
        badgeId.contains("goal", ignoreCase = true) || badgeId.contains("master", ignoreCase = true) -> Icons.Rounded.EmojiEvents to GoldPrimary
        badgeId.contains("mindful", ignoreCase = true) || badgeId.contains("zen", ignoreCase = true) -> Icons.Rounded.NaturePeople to WinGreen
        badgeId.contains("morning", ignoreCase = true) || badgeId.contains("early", ignoreCase = true) -> Icons.Rounded.LightMode to WarmCream
        badgeId.contains("shield", ignoreCase = true) -> Icons.Rounded.Shield to InfoCyan
        else -> Icons.Rounded.Star to GoldPrimary
    }
}
