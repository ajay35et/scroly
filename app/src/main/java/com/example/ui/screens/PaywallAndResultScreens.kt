package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.BrainMascot
import com.example.ui.components.ConfettiBurstOverlay
import com.example.ui.components.MascotMood
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BrainPink
import com.example.ui.theme.DeepAmberBrown
import com.example.ui.theme.GlassStrokeMedium
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MoodScene
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyDangerButton
import com.example.ui.theme.ScrolyOutlinedButton
import com.example.ui.theme.ScrolyPosterCard
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.ScrolyTextStyles
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.TextWarmWhite
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmCream
import com.example.ui.theme.WarmObsidianBg
import com.example.ui.theme.WinGreen
import com.example.ui.theme.WinGreenChipBg

/**
 * Screen 6: Paywall with cinematic Before/After illustration, Caveat handwritten stickers,
 * gold vertical timeline (lock / bell / star), and "Start free trial" gold pill CTA.
 */
@Composable
fun PaywallScreen(
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Close Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScrolyStatusPill(
                        text = "👑 Scroly Pro",
                        color = GoldPrimary,
                        backgroundColor = GoldPrimary.copy(alpha = 0.16f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(WarmCardSurface)
                            .testTag("paywall_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close paywall",
                            tint = TextWarmWhite
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Before / After Cinematic Illustration with Handwritten Caveat Stickers
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .border(1.dp, GlassStrokeMedium, RoundedCornerShape(26.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_paywall_before_after_1796817502551),
                        contentDescription = "Before doomscrolling at night versus after playing guitar at golden sunset",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Subtle bottom vignette for sticker legibility
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.65f))
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.62f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Before 😴",
                                style = ScrolyTextStyles.handwrittenNote,
                                color = TextSecondaryWarm
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(GoldPrimary.copy(alpha = 0.92f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "After 🎸✨",
                                style = ScrolyTextStyles.handwrittenNote,
                                color = DeepAmberBrown
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Reclaim your evenings",
                    style = MaterialTheme.typography.displaySmall,
                    color = TextPureWhite,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Strict locks, unlimited friend battles, and mood-adaptive widgets.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondaryWarm,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Gold Vertical Trial Timeline (Lock -> Bell -> Star)
                ScrolyCard(contentPadding = PaddingValues(18.dp)) {
                    TimelineRow(
                        icon = Icons.Rounded.Lock,
                        title = "Today — Instant reel locks",
                        subtitle = "Unlock strict bedtime schedules and custom per-app limits.",
                        showConnector = true
                    )
                    TimelineRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Day 5 — Friendly heads-up",
                        subtitle = "We'll remind you before your 7-day trial ever ends. Zero surprises.",
                        showConnector = true
                    )
                    TimelineRow(
                        icon = Icons.Rounded.Star,
                        title = "Day 7 — Stay sharp forever",
                        subtitle = "Keep your focus crown and weekly squad battles going strong.",
                        showConnector = false
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                ScrolyPrimaryButton(
                    text = "Start free trial",
                    icon = Icons.Rounded.Star,
                    onClick = {
                        Toast.makeText(
                            context,
                            "7-day free trial preview activated ✨",
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paywall_start_trial_button")
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Restore purchases",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextWarmGrey,
                        modifier = Modifier.clickable {
                            Toast.makeText(context, "No previous purchases found.", Toast.LENGTH_SHORT).show()
                        }
                    )
                    Text("•", color = TextWarmGrey)
                    Text(
                        text = "Nothing leaves your phone.",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextWarmGrey
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun TimelineRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    showConnector: Boolean
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(GoldPrimary, AmberGlow)))
                    .border(1.dp, WarmCream, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = DeepAmberBrown,
                    modifier = Modifier.size(19.dp)
                )
            }
            if (showConnector) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(34.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(AmberGlow, GoldPrimary.copy(alpha = 0.25f))
                            )
                        )
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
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
            if (showConnector) {
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

/**
 * Screen 7: Win and Lose states with full-screen 3-stop scene gradient (green vs red),
 * animated confetti for wins, and condensed Anton roast poster card for losses.
 */
@Composable
fun MoodResultScreen(
    isWin: Boolean,
    todayCount: Int,
    dailyGoal: Int,
    streak: Int,
    onDismiss: () -> Unit,
    onLockNow: () -> Unit
) {
    BackHandler { onDismiss() }
    val context = LocalContext.current
    val scene = if (isWin) MoodScene.WIN else MoodScene.LOSING

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scene.verticalBrush())
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (isWin) {
            ConfettiBurstOverlay(active = true)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Close Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScrolyStatusPill(
                    text = if (isWin) "🏆 Victory" else "😴 Limit breached",
                    color = if (isWin) WinGreen else BrainPink,
                    backgroundColor = if (isWin) WinGreenChipBg else Color.Black.copy(alpha = 0.45f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.35f))
                        .testTag("mood_result_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close result",
                        tint = TextPureWhite
                    )
                }
            }

            // Center Hero Celebration or Roast Poster Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BrainMascot(
                    mood = if (isWin) MascotMood.HAPPY else MascotMood.DESTROYED,
                    size = 166.dp,
                    showCrown = isWin,
                    showHands = true,
                    animateBounce = true
                )

                Spacer(modifier = Modifier.height(18.dp))

                if (isWin) {
                    Text(
                        text = "BEST WEEK YET 🏆",
                        style = ScrolyTextStyles.posterHeadline.copy(fontSize = 42.sp),
                        color = GoldPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Defend your crown 👑 Only $todayCount of $dailyGoal reels today!",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPureWhite,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    ScrolyStatusPill(
                        text = "🔥 ${streak.coerceAtLeast(1)} day streak safe",
                        color = GoldPrimary,
                        backgroundColor = Color.Black.copy(alpha = 0.35f)
                    )
                } else {
                    ScrolyPosterCard(
                        borderColor = GlassStrokeMedium,
                        contentPadding = PaddingValues(22.dp)
                    ) {
                        Text(
                            text = "roast card 🔥",
                            style = ScrolyTextStyles.handwrittenNote,
                            color = BrainPink
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "LAO, MOBILE DO IDHAR",
                            style = ScrolyTextStyles.posterHeadline.copy(fontSize = 38.sp),
                            color = TextPureWhite
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Streak back to 0 — your thumb scrolled $todayCount reels (budget: $dailyGoal). Win it back today?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondaryWarm
                        )
                    }
                }
            }

            // Bottom Thumb-Friendly Actions
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isWin) {
                    ScrolyPrimaryButton(
                        text = "Share win 🏆",
                        icon = Icons.Rounded.Share,
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Best week yet 🏆 Staying under $dailyGoal reels on Scroly! ($todayCount today)"
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share victory"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    ScrolyOutlinedButton(
                        text = "Back to Today",
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ScrolyDangerButton(
                        text = "Lock now",
                        icon = Icons.Rounded.Lock,
                        onClick = {
                            onLockNow()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    ScrolyOutlinedButton(
                        text = "Fresh start tomorrow",
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
