package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Achievement
import com.example.data.ScrollRepository
import com.example.ui.components.AchievementsSkeleton
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.DeepAmberBrown
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyScreenHeader
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.TextWarmWhite
import com.example.ui.theme.WarmCardSubtle
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmObsidianBg
import com.example.ui.theme.WinGreen
import com.example.ui.theme.WinGreenChipBg

@Composable
fun AchievementsScreen(
    repository: ScrollRepository,
    showTopHeader: Boolean = true
) {
    val achievementsOrNull: List<Achievement>? by repository.allAchievements.collectAsState(initial = null)
    if (achievementsOrNull == null) {
        AchievementsSkeleton(showTopHeader = showTopHeader)
        return
    }
    val achievements = achievementsOrNull!!
    val scrollState = rememberScrollState()

    val unlockedCount = achievements.count { it.unlocked }
    val totalCount = achievements.size
    val progressFraction = if (totalCount > 0) unlockedCount.toFloat() / totalCount.toFloat() else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg)
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
        ) {
            if (showTopHeader) {
                ScrolyScreenHeader(
                    eyebrow = "Focus trophies",
                    title = "Badges 🏆",
                    trailing = {
                        ScrolyStatusPill(
                            text = "$unlockedCount / $totalCount",
                            color = GoldPrimary
                        )
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Trophy Progress Card
            ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Trophy cabinet",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWarmWhite
                    )
                    Text(
                        text = "${(progressFraction * 100).toInt()}% unlocked",
                        style = MaterialTheme.typography.labelMedium,
                        color = GoldPrimary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(WarmCardSubtle)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction.coerceAtLeast(if (unlockedCount > 0) 0.05f else 0f))
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(GoldPrimary, AmberGlow)))
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 2-Column Trophy Grid
            val chunked = achievements.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                chunked.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { badge ->
                            BadgeCard(
                                achievement = badge,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun BadgeCard(
    achievement: Achievement,
    modifier: Modifier = Modifier
) {
    val isUnlocked = achievement.unlocked
    val (icon, badgeColor) = getAchievementIconAndColor(achievement.id)

    Card(
        modifier = modifier
            .height(212.dp)
            .alpha(if (isUnlocked) 1f else 0.72f),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isUnlocked) GoldPrimary.copy(alpha = 0.50f) else GlassStrokeSoft
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (isUnlocked) Brush.verticalGradient(listOf(GoldPrimary, AmberGlow))
                        else Brush.verticalGradient(listOf(WarmCardSubtle, WarmCardSubtle))
                    )
                    .border(
                        width = 1.dp,
                        color = if (isUnlocked) GoldPrimary else GlassStrokeSoft,
                        shape = RoundedCornerShape(18.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isUnlocked) icon else Icons.Rounded.Lock,
                    contentDescription = achievement.title,
                    tint = if (isUnlocked) DeepAmberBrown else TextWarmGrey,
                    modifier = Modifier.size(28.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = achievement.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isUnlocked) TextPureWhite else TextSecondaryWarm,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = achievement.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextWarmGrey,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isUnlocked) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(WinGreenChipBg)
                        .border(1.dp, WinGreen.copy(alpha = 0.4f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Unlocked",
                        tint = WinGreen,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Unlocked",
                        style = MaterialTheme.typography.labelSmall,
                        color = WinGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(WarmCardSubtle)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Locked",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextWarmGrey
                    )
                }
            }
        }
    }
}
