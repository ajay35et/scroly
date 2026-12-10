package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.leaderboard.LastWeekWinners
import com.example.leaderboard.WeekWinnerRow
import com.example.ui.theme.GlassStrokeMedium
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LeaderboardMagenta
import com.example.ui.theme.LeaderboardPlum
import com.example.ui.theme.OnGoldDark
import com.example.ui.theme.ScrolyTextStyles
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.WarmCream

@Composable
fun WeeklyResultsCard(
    winners: LastWeekWinners,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val doom = winners.doomscroller ?: return
    val champ = winners.champion
    val pagerState = rememberPagerState(pageCount = { 2 })

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 144.dp, max = 166.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.horizontalGradient(listOf(LeaderboardPlum, LeaderboardMagenta)))
            .border(1.dp, GlassStrokeMedium, RoundedCornerShape(24.dp))
            .testTag("weekly_results_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) { page ->
                if (page == 0) {
                    WeeklyResultPage(
                        title = "Champion 🏆 • Last week",
                        brainResId = R.drawable.brain_still_1,
                        brainDesc = "Happy brain",
                        winner = champ,
                        emptyMessage = "No champion last week",
                        showSwipeHint = true
                    )
                } else {
                    WeeklyResultPage(
                        title = "Doomscroller 👑 • Last week",
                        brainResId = R.drawable.brain_still_5,
                        brainDesc = "Tired brain",
                        winner = doom,
                        emptyMessage = "No doomscroller last week",
                        showSwipeHint = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(2) { idx ->
                    val selected = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(6.dp)
                            .width(if (selected) 16.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) GoldPrimary else Color.White.copy(alpha = 0.35f)
                            )
                    )
                }
            }
        }

        // Top-right close button
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.28f))
                .testTag("weekly_results_close_button")
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Dismiss weekly results",
                tint = WarmCream,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun WeeklyResultPage(
    title: String,
    brainResId: Int,
    brainDesc: String,
    winner: WeekWinnerRow?,
    emptyMessage: String,
    showSwipeHint: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, end = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Image(
            painter = painterResource(id = brainResId),
            contentDescription = brainDesc,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(62.dp)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = GoldPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (winner != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = winner.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPureWhite,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (winner.isMe) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(GoldPrimary)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "You 🎉",
                                style = MaterialTheme.typography.labelSmall,
                                color = OnGoldDark,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${winner.total} reels",
                        style = ScrolyTextStyles.tabularNumberMedium,
                        color = TextSecondaryWarm,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (showSwipeHint) {
                        Text(
                            text = "Swipe →",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmCream.copy(alpha = 0.85f)
                        )
                    }
                }
            } else {
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.titleMedium,
                    color = WarmCream,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showSwipeHint) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "Swipe →",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmCream.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}
