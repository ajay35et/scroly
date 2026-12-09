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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NaturePeople
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Achievement
import com.example.data.ScrollRepository
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.InstagramColor
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyScreenHeader
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.ScrolyTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AchievementsScreen(
    repository: ScrollRepository
) {
    val achievements by repository.allAchievements.collectAsState(initial = emptyList())

    val totalUnlocked = remember(achievements) {
        achievements.count { it.unlocked }
    }
    val unlockProgress = remember(achievements, totalUnlocked) {
        if (achievements.isEmpty()) 0f else totalUnlocked.toFloat() / achievements.size.toFloat()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            ScrolyScreenHeader(
                eyebrow = "Discipline Milestones",
                title = "Hall of Badges",
                trailing = {
                    ScrolyStatusPill(
                        text = "$totalUnlocked / ${achievements.size} UNLOCKED",
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Overall Milestone Progress Banner
            ScrolyCard(
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Badge Mastery",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${(unlockProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(ScrolyTheme.colors.cardBright)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(unlockProgress.coerceAtLeast(if (totalUnlocked > 0) 0.05f else 0f))
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                                )
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Grid of badges
            if (achievements.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(achievements) { achievement ->
                        AchievementItemCard(achievement = achievement)
                    }
                }
            }
        }
    }
}

@Composable
fun AchievementItemCard(achievement: Achievement) {
    val unlocked = achievement.unlocked

    val (accentColor, badgeGradient, mainIcon) = when (achievement.id) {
        "first_100" -> Triple(
            CoralPrimary,
            Brush.radialGradient(listOf(CoralPrimary, Color(0xFFB91C4A))),
            Icons.Rounded.Star
        )
        "under_100_today" -> Triple(
            CyanSecondary,
            Brush.radialGradient(listOf(CyanSecondary, Color(0xFF0D7A72))),
            Icons.Rounded.Shield
        )
        "seven_day_streak" -> Triple(
            AmberTertiary,
            Brush.radialGradient(listOf(AmberTertiary, Color(0xFFC26A00))),
            Icons.Rounded.EmojiEvents
        )
        "weekend_discipline" -> Triple(
            EmeraldSuccess,
            Brush.radialGradient(listOf(EmeraldSuccess, Color(0xFF047857))),
            Icons.Rounded.NaturePeople
        )
        "early_morning_free" -> Triple(
            Color(0xFFFF8A4C),
            Brush.radialGradient(listOf(Color(0xFFFF8A4C), Color(0xFFC2410C))),
            Icons.Rounded.LightMode
        )
        else -> Triple(
            InstagramColor,
            Brush.radialGradient(listOf(InstagramColor, Color(0xFF9D174D))),
            Icons.Rounded.Bolt
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(206.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (unlocked) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (unlocked) accentColor.copy(alpha = 0.42f) else ScrolyTheme.colors.cardBorder
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    if (unlocked) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(accentColor.copy(alpha = 0.16f), Color.Transparent),
                                center = Offset(size.width / 2f, size.height * 0.28f),
                                radius = size.width * 0.72f
                            )
                        )
                    }
                }
                .padding(14.dp)
                .alpha(if (unlocked) 1.0f else 0.55f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        if (unlocked) badgeGradient else Brush.radialGradient(
                            listOf(ScrolyTheme.colors.cardBright, ScrolyTheme.colors.cardElevated)
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (unlocked) Color.White.copy(alpha = 0.25f) else ScrolyTheme.colors.cardBorder,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (unlocked) mainIcon else Icons.Rounded.Lock,
                    contentDescription = achievement.title,
                    tint = if (unlocked) Color.White else ScrolyTheme.colors.textMuted,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = achievement.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = achievement.description,
                style = MaterialTheme.typography.bodySmall,
                color = ScrolyTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (unlocked && achievement.unlockedAt != null) {
                Spacer(modifier = Modifier.height(10.dp))
                val formattedDate = try {
                    val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                    sdf.format(Date(achievement.unlockedAt))
                } catch (_: Exception) {
                    ""
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Unlocked $formattedDate",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                }
            }
        }
    }
}
