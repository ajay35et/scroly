package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutBack
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.NaturePeople
import androidx.compose.material.icons.rounded.NotificationsActive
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DailyScroll
import com.example.data.ScrollRepository
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.FacebookColor
import com.example.ui.theme.InstagramColor
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyIconBadge
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.ScrolySectionHeader
import com.example.ui.theme.ScrolySlider
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.ScrolySwitch
import com.example.ui.theme.ScrolyTheme
import com.example.ui.theme.YoutubeColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

@Composable
fun DashboardScreen(
    repository: ScrollRepository
) {
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val todayScroll by repository.getTodayScrollFlow().collectAsState(initial = DailyScroll(""))
    val allScrolls by repository.allDailyScrolls.collectAsState(initial = emptyList())
    val dailyGoal by repository.preferencesManager.dailyGoalFlow.collectAsState(initial = 200)
    val dailyProtectionEnabled by repository.preferencesManager.dailyProtectionEnabledFlow.collectAsState(initial = true)
    val currentStreak by repository.preferencesManager.currentStreakFlow.collectAsState(initial = 0)
    val userName by repository.preferencesManager.userNameFlow.collectAsState(initial = "Scroly User")
    val userAvatarUri by repository.preferencesManager.userAvatarUriFlow.collectAsState(initial = "")
    val achievements by repository.allAchievements.collectAsState(initial = emptyList())
    var showProfileDialog by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(true) }
    LaunchedEffect(todayScroll, allScrolls) {
        if (todayScroll.date.isNotEmpty() && allScrolls.isNotEmpty()) {
            delay(500) // smooth shimmer transition
            isLoading = false
        } else {
            delay(800) // safety fallback
            isLoading = false
        }
    }

    if (isLoading) {
        SkeletonLoader()
        return
    }

    // Calculate aggregated metrics (preserved 100%)
    val weeklyAverage = remember(allScrolls) {
        if (allScrolls.isEmpty()) 0 else {
            val total = allScrolls.take(7).sumOf { it.total }
            total / max(1, allScrolls.take(7).size)
        }
    }

    val estimatedMinutes = remember(todayScroll.total) {
        (todayScroll.total * 12) / 60 // ~12 seconds of screen time per scroll
    }

    val productivityScore = remember(todayScroll.total, dailyGoal) {
        if (todayScroll.total == 0) 100
        else {
            val ratio = todayScroll.total.toFloat() / dailyGoal.toFloat()
            max(0, (100 * (1.0f - ratio)).toInt())
        }
    }

    val remainingGoal = max(0, dailyGoal - todayScroll.total)

    val mostUsedPlatform = remember(todayScroll) {
        val list = listOf(
            "Instagram" to todayScroll.instagram,
            "YouTube" to todayScroll.youtube,
            "Facebook" to todayScroll.facebook
        )
        val maxPair = list.maxByOrNull { it.second }
        if (maxPair == null || maxPair.second == 0) "None" else maxPair.first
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

            // Top Brand & Greeting Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val shieldScale by rememberInfiniteTransition(label = "shield_pulse").animateFloat(
                            initialValue = 0.94f,
                            targetValue = 1.07f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1400, easing = EaseInOutBack),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "shield_scale"
                        )
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "App Logo",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer(scaleX = shieldScale, scaleY = shieldScale)
                        )
                        Text(
                            text = "SCROLY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val displayName = remember(userName) {
                            if (userName.length > 14) userName.take(12) + ".." else userName
                        }
                        Text(
                            text = "Hi, $displayName",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        val unlockedBadges = remember(achievements) {
                            achievements.filter { it.unlocked }
                        }

                        if (unlockedBadges.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                unlockedBadges.take(4).forEach { badge ->
                                    val (icon, color) = getAchievementIconAndColor(badge.id)
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(color.copy(alpha = 0.16f))
                                            .border(1.dp, color.copy(alpha = 0.35f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = badge.title,
                                            tint = color,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                            val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                            val alpha by infiniteTransition.animateFloat(
                                initialValue = 0.35f,
                                targetValue = 1.0f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(1000, easing = LinearEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "alpha"
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(ScrolyTheme.colors.success.copy(alpha = alpha))
                            )
                        }
                    }
                }

                // Clickable avatar showing profile setup dialog
                val initials = remember(userName) {
                    userName.split(" ")
                        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                        .take(2)
                        .joinToString("")
                        .ifEmpty { "SG" }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                    ScrolyTheme.colors.coralGlow.copy(alpha = 0.14f)
                                )
                            )
                        )
                        .border(
                            1.5.dp,
                            Brush.linearGradient(
                                listOf(MaterialTheme.colorScheme.primary, ScrolyTheme.colors.coralGlow)
                            ),
                            CircleShape
                        )
                        .testTag("profile_avatar_button")
                        .clickable { showProfileDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    if (userAvatarUri.isNotEmpty()) {
                        Text(
                            text = userAvatarUri,
                            fontSize = 21.sp
                        )
                    } else {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 1. BrainPal-Inspired Dynamic Vitality Hero Card
            HeroProgressCard(todayCount = todayScroll.total, dailyGoal = dailyGoal)

            Spacer(modifier = Modifier.height(18.dp))

            // 2. Daily target configuration slider & active protection toggle
            ScrolyCard(
                contentPadding = PaddingValues(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Daily Scroll Limit",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Shield active beyond this target",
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
                        coroutineScope.launch {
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ScrolyIconBadge(
                            icon = Icons.Rounded.Shield,
                            tint = if (dailyProtectionEnabled) MaterialTheme.colorScheme.primary else ScrolyTheme.colors.textMuted,
                            contentDescription = "Shield",
                            size = 38.dp,
                            iconSize = 19.dp,
                            cornerRadius = 12.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Daily Protection Active",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Instantly restrict apps when reached",
                                style = MaterialTheme.typography.bodySmall,
                                color = ScrolyTheme.colors.textSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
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
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 3. Platform Breakdown Row (Insta, YT, FB grid)
            ScrolySectionHeader(
                title = "Platform Metrics",
                accentColor = MaterialTheme.colorScheme.primary,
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
                    name = "YT",
                    count = todayScroll.youtube,
                    brandColor = YoutubeColor,
                    icon = Icons.Rounded.PlayArrow,
                    modifier = Modifier.weight(1f)
                )
                PlatformMiniCard(
                    name = "FB",
                    count = todayScroll.facebook,
                    brandColor = FacebookColor,
                    icon = Icons.Rounded.Facebook,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 4. Discipline Engine Grid Cards
            ScrolySectionHeader(
                title = "Discipline Engine",
                accentColor = MaterialTheme.colorScheme.secondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCardPolish(
                    title = "Productivity",
                    value = "$productivityScore%",
                    subtext = "Mindfulness index",
                    icon = Icons.Rounded.Bolt,
                    color = CoralPrimary,
                    modifier = Modifier.weight(1f)
                )
                MetricCardPolish(
                    title = "Streak",
                    value = "$currentStreak 🔥",
                    subtext = "Days under limit",
                    icon = Icons.Rounded.LocalFireDepartment,
                    color = AmberTertiary,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCardPolish(
                    title = "Weekly Avg",
                    value = "$weeklyAverage",
                    subtext = "swipes / day",
                    icon = Icons.Rounded.ShowChart,
                    color = CyanSecondary,
                    modifier = Modifier.weight(1f)
                )
                MetricCardPolish(
                    title = "Est. Time",
                    value = "~${estimatedMinutes}m",
                    subtext = "minutes swiped",
                    icon = Icons.Rounded.Timer,
                    color = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCardPolish(
                    title = "Most Used",
                    value = mostUsedPlatform,
                    subtext = "Active platform",
                    icon = Icons.Rounded.PieChart,
                    color = InstagramColor,
                    modifier = Modifier.weight(1f)
                )
                MetricCardPolish(
                    title = "Remaining",
                    value = "$remainingGoal",
                    subtext = "before shield alerts",
                    icon = Icons.Rounded.NotificationsActive,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 5. Segmented Distribution Chart
            DistributionChartPolish(todayScroll = todayScroll)

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showProfileDialog) {
        var tempName by remember { mutableStateOf(userName) }
        var tempAvatar by remember { mutableStateOf(userAvatarUri) }
        val avatars = listOf("🛡️", "🦅", "🐼", "🦊", "🦁", "🦉", "🌸", "💪", "⚡", "🧠")

        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = "Customize Profile",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OutlinedTextField(
                        value = tempName,
                        onValueChange = { tempName = it },
                        label = { Text("Your Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = ScrolyTheme.colors.cardBorder,
                            focusedLabelColor = MaterialTheme.colorScheme.primary,
                            unfocusedLabelColor = ScrolyTheme.colors.textSecondary,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedContainerColor = ScrolyTheme.colors.cardElevated,
                            unfocusedContainerColor = ScrolyTheme.colors.cardElevated
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Choose Avatar Accent Emoji",
                        style = MaterialTheme.typography.labelLarge,
                        color = ScrolyTheme.colors.textSecondary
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
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                        else ScrolyTheme.colors.cardElevated
                                    )
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else ScrolyTheme.colors.cardBorder,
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
                    text = "Save",
                    onClick = {
                        coroutineScope.launch {
                            repository.preferencesManager.setUserName(tempName)
                            repository.preferencesManager.setUserAvatarUri(tempAvatar)
                            showProfileDialog = false
                        }
                    },
                    modifier = Modifier.testTag("profile_save_button")
                )
            },
            dismissButton = {
                TextButton(onClick = { showProfileDialog = false }) {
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
fun HeroProgressCard(todayCount: Int, dailyGoal: Int) {
    val rawRatio = if (dailyGoal > 0) todayCount.toFloat() / dailyGoal.toFloat() else 0f
    val clampedProgress = rawRatio.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = tween(durationMillis = 900, easing = EaseInOutSine),
        label = "hero_progress"
    )

    // Dynamic BrainPal-inspired vitality state based on scroll consumption
    val (statusLabel, statusSubtext, accentColor, secondaryGlow) = when {
        rawRatio >= 1.0f -> Quadruple(
            "LIMIT REACHED",
            "Time to take a mindful breather",
            ScrolyTheme.colors.danger,
            ScrolyTheme.colors.depleted
        )
        rawRatio >= 0.70f -> Quadruple(
            "HIGH SCROLLING",
            "Focus energy is running low",
            ScrolyTheme.colors.warning,
            MaterialTheme.colorScheme.primary
        )
        rawRatio >= 0.35f -> Quadruple(
            "WARMING UP",
            "Stay mindful of your pace",
            MaterialTheme.colorScheme.primary,
            ScrolyTheme.colors.coralGlow
        )
        else -> Quadruple(
            "SHARP & FRESH",
            "Mind is clear and protected",
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary
        )
    }

    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(450),
        label = "vitality_accent"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = secondaryGlow,
        animationSpec = tween(450),
        label = "vitality_secondary"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    animatedAccent.copy(alpha = 0.48f),
                    ScrolyTheme.colors.cardBorder,
                    animatedSecondary.copy(alpha = 0.35f)
                )
            )
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(animatedAccent.copy(alpha = 0.22f), Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.25f),
                            radius = size.width * 0.65f
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(animatedSecondary.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width * 0.15f, size.height * 0.90f),
                            radius = size.width * 0.55f
                        )
                    )
                }
                .padding(22.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TODAY'S TOTAL SCROLLS",
                        style = MaterialTheme.typography.labelSmall,
                        color = ScrolyTheme.colors.textSecondary,
                        letterSpacing = 1.2.sp
                    )
                    ScrolyStatusPill(
                        text = statusLabel,
                        color = animatedAccent,
                        showPulseDot = true
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$todayCount",
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "/ $dailyGoal",
                                style = MaterialTheme.typography.titleMedium,
                                color = ScrolyTheme.colors.textSecondary,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = statusSubtext,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ScrolyTheme.colors.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Dynamic Brain-Vitality / Focus Orb Visualizer
                    FocusVitalityOrb(
                        progress = animatedProgress,
                        accentColor = animatedAccent,
                        secondaryColor = animatedSecondary,
                        isOverloaded = rawRatio >= 1.0f
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Daily Quota Used",
                        style = MaterialTheme.typography.bodySmall,
                        color = ScrolyTheme.colors.textMuted
                    )
                    Text(
                        text = "${(rawRatio * 100).toInt().coerceAtMost(999)}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = animatedAccent
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Glowing Coral-Pink Gradient Progress Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(ScrolyTheme.colors.cardBright)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress.coerceAtLeast(if (todayCount > 0) 0.03f else 0f))
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(animatedAccent, animatedSecondary)
                                )
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusVitalityOrb(
    progress: Float,
    accentColor: Color,
    secondaryColor: Color,
    isOverloaded: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "vitality_orb")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val trackColor = ScrolyTheme.colors.cardBright

    Box(
        modifier = Modifier.size(92.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 7.dp.toPx()
            val inset = strokePx / 2f + 3.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val center = Offset(size.width / 2f, size.height / 2f)

            // Ambient breathing inner glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.28f), Color.Transparent),
                    center = center,
                    radius = (size.minDimension / 2f) * pulse
                )
            )

            // Outer track ring
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Active progress sweep ring
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(accentColor, secondaryColor, accentColor)
                ),
                startAngle = -90f,
                sweepAngle = (progress * 360f).coerceAtLeast(10f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Center stylized focus-wave pulse mark
            val waveWidth = size.width * 0.40f
            val startX = center.x - waveWidth / 2f
            val waveY = center.y
            val amp = if (isOverloaded) 3.dp.toPx() else 10.dp.toPx() * (1f - progress * 0.45f)
            val wavePath = Path().apply {
                moveTo(startX, waveY)
                lineTo(startX + waveWidth * 0.22f, waveY)
                lineTo(startX + waveWidth * 0.36f, waveY - amp)
                lineTo(startX + waveWidth * 0.56f, waveY + amp * 0.85f)
                lineTo(startX + waveWidth * 0.74f, waveY - amp * 0.45f)
                lineTo(startX + waveWidth, waveY)
            }
            drawPath(
                path = wavePath,
                color = accentColor,
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, brandColor.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(brandColor.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width * 0.5f, 0f),
                            radius = size.width * 0.9f
                        )
                    )
                }
                .padding(vertical = 16.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ScrolyIconBadge(
                icon = icon,
                tint = brandColor,
                contentDescription = "$name logo",
                size = 38.dp,
                iconSize = 19.dp,
                cornerRadius = 13.dp
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = name.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = ScrolyTheme.colors.textSecondary,
                letterSpacing = 0.9.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "$count",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ScrolyTheme.colors.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ScrolyTheme.colors.textSecondary,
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

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(3.dp))

            Text(
                text = subtext,
                style = MaterialTheme.typography.bodySmall,
                color = ScrolyTheme.colors.textMuted,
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

    ScrolyCard(
        contentPadding = PaddingValues(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PLATFORM DISTRIBUTION",
                style = MaterialTheme.typography.labelSmall,
                color = ScrolyTheme.colors.textSecondary,
                letterSpacing = 1.1.sp
            )
            Text(
                text = if (hasData) "$total swipes" else "Idle",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (!hasData) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ScrolyTheme.colors.cardElevated)
                    .padding(vertical = 18.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No scroll events tracked today. Your mind is fresh!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ScrolyTheme.colors.textMuted,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(CircleShape)
                    .background(ScrolyTheme.colors.cardBright)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (igRatio > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(igRatio)
                                .clip(CircleShape)
                                .background(InstagramColor)
                        )
                    }
                    if (ytRatio > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(ytRatio)
                                .clip(CircleShape)
                                .background(YoutubeColor)
                        )
                    }
                    if (fbRatio > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(fbRatio)
                                .clip(CircleShape)
                                .background(FacebookColor)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                LegendItemPolish("Instagram", "${(igRatio * 100).toInt()}%", InstagramColor)
                LegendItemPolish("YouTube", "${(ytRatio * 100).toInt()}%", YoutubeColor)
                LegendItemPolish("Facebook", "${(fbRatio * 100).toInt()}%", FacebookColor)
            }
        }
    }
}

@Composable
fun LegendItemPolish(name: String, percentage: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall,
                color = ScrolyTheme.colors.textMuted
            )
            Text(
                text = percentage,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun AccessibilityProtectionBanner(repository: ScrollRepository) {
    val coroutineScope = rememberCoroutineScope()
    val dailyProtectionEnabled by repository.preferencesManager.dailyProtectionEnabledFlow.collectAsState(initial = true)

    ScrolyCard(
        modifier = Modifier.clickable {
            coroutineScope.launch {
                repository.preferencesManager.setDailyProtectionEnabled(!dailyProtectionEnabled)
            }
        },
        containerColor = if (dailyProtectionEnabled) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        borderColor = if (dailyProtectionEnabled) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
        } else {
            ScrolyTheme.colors.cardBorder
        },
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ScrolyIconBadge(
                icon = Icons.Rounded.Shield,
                tint = if (dailyProtectionEnabled) MaterialTheme.colorScheme.primary else ScrolyTheme.colors.textMuted,
                size = 46.dp,
                iconSize = 24.dp,
                cornerRadius = 15.dp
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (dailyProtectionEnabled) "Daily Protection Active" else "Daily Protection Disabled",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (dailyProtectionEnabled) "Accessibility service is monitoring habits." else "Tap to reactivate shield protection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ScrolyTheme.colors.textSecondary
                )
            }

            ScrolySwitch(
                checked = dailyProtectionEnabled,
                onCheckedChange = { checked ->
                    coroutineScope.launch {
                        repository.preferencesManager.setDailyProtectionEnabled(checked)
                    }
                }
            )
        }
    }
}

@Composable
fun SkeletonLoader() {
    val infiniteTransition = rememberInfiniteTransition(label = "shimmer")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmer_alpha"
    )

    val shimmerColor = ScrolyTheme.colors.cardBright.copy(alpha = alpha)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .size(width = 86.dp, height = 12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = alpha * 0.45f))
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .size(width = 140.dp, height = 24.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(shimmerColor)
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(shimmerColor)
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, ScrolyTheme.colors.cardBorder, RoundedCornerShape(28.dp))
                .padding(22.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 140.dp, height = 14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmerColor)
                )
                Box(
                    modifier = Modifier
                        .size(width = 120.dp, height = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(shimmerColor)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(shimmerColor)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, ScrolyTheme.colors.cardBorder, RoundedCornerShape(24.dp))
        )

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(118.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, ScrolyTheme.colors.cardBorder, RoundedCornerShape(22.dp))
                )
            }
        }
    }
}

fun getAchievementIconAndColor(id: String): Pair<ImageVector, Color> {
    return when (id) {
        "first_100" -> Pair(Icons.Rounded.Star, CoralPrimary)
        "under_100_today" -> Pair(Icons.Rounded.Shield, CyanSecondary)
        "seven_day_streak" -> Pair(Icons.Rounded.EmojiEvents, AmberTertiary)
        "weekend_discipline" -> Pair(Icons.Rounded.NaturePeople, EmeraldSuccess)
        "early_morning_free" -> Pair(Icons.Rounded.LightMode, Color(0xFFFF8A4C))
        else -> Pair(Icons.Rounded.Bolt, InstagramColor)
    }
}
