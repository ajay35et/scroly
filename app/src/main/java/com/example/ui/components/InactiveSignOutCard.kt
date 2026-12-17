package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BrainPink
import com.example.ui.theme.ChampionCardBottom
import com.example.ui.theme.ChampionCardMid
import com.example.ui.theme.ChampionCardTop
import com.example.ui.theme.ChampionGold
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.OnGoldDark
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.WarmCream

/**
 * Smooth bottom slide-up card shown once after a user is auto-signed out
 * from the weekly leaderboard following 30+ days of inactivity.
 */
@Composable
fun InactiveSignOutCard(
    visible: Boolean,
    onDismiss: () -> Unit,
    onRejoin: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = visible, onBack = onDismiss)

    val cardShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(durationMillis = 280)),
            exit = fadeOut(animationSpec = tween(durationMillis = 220)),
            modifier = Modifier.fillMaxSize()
        ) {
            val backdropInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = backdropInteraction,
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(durationMillis = 280)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(durationMillis = 220)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            val cardInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .clip(cardShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(ChampionCardTop, ChampionCardMid, ChampionCardBottom)
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                ChampionGold.copy(alpha = 0.65f),
                                AmberGlow.copy(alpha = 0.24f),
                                GlassStrokeSoft
                            )
                        ),
                        shape = cardShape
                    )
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                        onClick = {}
                    )
                    .testTag("inactive_signout_card")
                    .padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 16.dp)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("inactive_signout_close_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.30f))
                            .border(1.dp, GlassStrokeSoft, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss inactivity notice",
                            tint = WarmCream,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Top center drag handle pill
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(WarmCream.copy(alpha = 0.35f))
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Sleepy brain mascot with warm amber-pink radial halo
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        BrainPink.copy(alpha = 0.22f),
                                        ChampionGold.copy(alpha = 0.12f),
                                        Color.Transparent
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        BrainMascot(
                            mood = MascotMood.TIRED,
                            size = 76.dp,
                            showHands = true,
                            animateBounce = false
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ChampionGold.copy(alpha = 0.14f))
                            .border(1.dp, ChampionGold.copy(alpha = 0.35f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TimerOff,
                            contentDescription = null,
                            tint = ChampionGold,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "30+ DAYS INACTIVE",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                            color = ChampionGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "REMOVED DUE TO INACTIVITY",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            letterSpacing = 0.6.sp
                        ),
                        color = TextPureWhite,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "You were inactive for over 30 days, so your name was automatically removed from the leaderboard. Wapas join karne ke liye apna name daal kar dobara login karein! 🔥",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryWarm,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    ScrolyPrimaryButton(
                        text = "REJOIN LEADERBOARD ⚡",
                        onClick = onRejoin,
                        containerColor = ChampionGold,
                        contentColor = OnGoldDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inactive_signout_rejoin_button")
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("inactive_signout_later_button")
                    ) {
                        Text(
                            text = "Maybe Later",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextWarmGrey,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
