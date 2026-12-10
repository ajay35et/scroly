package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.WarmCardElevated
import com.example.ui.theme.WarmCardSubtle
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmObsidianBg

@Composable
fun rememberShimmerBrush(
    baseColor: Color = WarmCardSurface,
    highlightColor: Color = WarmCardElevated
): Brush {
    val infiniteTransition = rememberInfiniteTransition(label = "scroly_skeleton_shimmer")
    val translate by infiniteTransition.animateFloat(
        initialValue = -320f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_translate"
    )
    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(translate, 0f),
        end = Offset(translate + 340f, 220f)
    )
}

@Composable
fun ShimmerBlock(
    brush: Brush,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

@Composable
fun DashboardSkeleton() {
    val brush = rememberShimmerBrush()
    val subtleBrush = rememberShimmerBrush(
        baseColor = WarmCardSubtle,
        highlightColor = WarmCardElevated
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("dashboard_skeleton"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar: Title + Avatar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShimmerBlock(
                        brush = brush,
                        modifier = Modifier
                            .width(108.dp)
                            .height(28.dp),
                        shape = RoundedCornerShape(10.dp)
                    )
                    ShimmerBlock(
                        brush = subtleBrush,
                        modifier = Modifier
                            .width(148.dp)
                            .height(16.dp),
                        shape = RoundedCornerShape(8.dp)
                    )
                }
                ShimmerBlock(
                    brush = brush,
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Ring Hero Placeholder
            Box(
                modifier = Modifier
                    .size(204.dp)
                    .clip(CircleShape)
                    .background(brush)
                    .border(1.dp, GlassStrokeSoft, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(168.dp)
                        .clip(CircleShape)
                        .background(WarmObsidianBg)
                )
                ShimmerBlock(
                    brush = subtleBrush,
                    modifier = Modifier.size(104.dp),
                    shape = CircleShape
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Hero counter + pill + subtitle lines
            ShimmerBlock(
                brush = brush,
                modifier = Modifier
                    .width(170.dp)
                    .height(44.dp),
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            ShimmerBlock(
                brush = subtleBrush,
                modifier = Modifier
                    .width(126.dp)
                    .height(28.dp),
                shape = CircleShape
            )
            Spacer(modifier = Modifier.height(14.dp))
            ShimmerBlock(
                brush = brush,
                modifier = Modifier
                    .width(200.dp)
                    .height(22.dp),
                shape = RoundedCornerShape(8.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            ShimmerBlock(
                brush = subtleBrush,
                modifier = Modifier
                    .width(156.dp)
                    .height(16.dp),
                shape = RoundedCornerShape(8.dp)
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Primary CTA Pill Placeholder
            ShimmerBlock(
                brush = brush,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = CircleShape
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Battle Banner Card Placeholder
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(WarmCardSurface)
                    .border(1.dp, GlassStrokeSoft, RoundedCornerShape(24.dp))
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShimmerBlock(
                            brush = subtleBrush,
                            modifier = Modifier
                                .width(128.dp)
                                .height(14.dp),
                            shape = RoundedCornerShape(6.dp)
                        )
                        ShimmerBlock(
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(18.dp),
                            shape = RoundedCornerShape(8.dp)
                        )
                        ShimmerBlock(
                            brush = subtleBrush,
                            modifier = Modifier
                                .fillMaxWidth(0.60f)
                                .height(14.dp),
                            shape = RoundedCornerShape(6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    ShimmerBlock(
                        brush = subtleBrush,
                        modifier = Modifier
                            .width(86.dp)
                            .height(34.dp),
                        shape = CircleShape
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Platform Mini Cards Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(112.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(WarmCardSurface)
                            .border(1.dp, GlassStrokeSoft, RoundedCornerShape(22.dp))
                            .padding(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            ShimmerBlock(
                                brush = subtleBrush,
                                modifier = Modifier.size(36.dp),
                                shape = RoundedCornerShape(12.dp)
                            )
                            ShimmerBlock(
                                brush = subtleBrush,
                                modifier = Modifier
                                    .width(48.dp)
                                    .height(12.dp),
                                shape = RoundedCornerShape(6.dp)
                            )
                            ShimmerBlock(
                                brush = brush,
                                modifier = Modifier
                                    .width(38.dp)
                                    .height(20.dp),
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Focus Pulse 2x2 Metric Grid
            repeat(2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(102.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(WarmCardSurface)
                                .border(1.dp, GlassStrokeSoft, RoundedCornerShape(22.dp))
                                .padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                ShimmerBlock(
                                    brush = subtleBrush,
                                    modifier = Modifier
                                        .width(80.dp)
                                        .height(12.dp),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                ShimmerBlock(
                                    brush = brush,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .height(22.dp),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                ShimmerBlock(
                                    brush = subtleBrush,
                                    modifier = Modifier
                                        .width(96.dp)
                                        .height(12.dp),
                                    shape = RoundedCornerShape(6.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
fun AnalyticsSkeleton(
    showTopHeader: Boolean = true
) {
    val brush = rememberShimmerBrush()
    val subtleBrush = rememberShimmerBrush(
        baseColor = WarmCardSubtle,
        highlightColor = WarmCardElevated
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("analytics_skeleton"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
        ) {
            if (showTopHeader) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(92.dp, 14.dp), shape = RoundedCornerShape(6.dp))
                        ShimmerBlock(brush = brush, modifier = Modifier.size(136.dp, 28.dp), shape = RoundedCornerShape(10.dp))
                    }
                    ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(84.dp, 28.dp), shape = CircleShape)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Segmented Tab Skeleton
            ShimmerBlock(
                brush = brush,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = CircleShape
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 7-Day Chart Card Skeleton
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(WarmCardSurface)
                    .border(1.dp, GlassStrokeSoft, RoundedCornerShape(24.dp))
                    .padding(20.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShimmerBlock(brush = brush, modifier = Modifier.size(140.dp, 18.dp))
                            ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(164.dp, 14.dp))
                        }
                        ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(64.dp, 16.dp))
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    val barHeights = listOf(84.dp, 128.dp, 64.dp, 146.dp, 98.dp, 114.dp, 72.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(174.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        barHeights.forEach { barHeight ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                ShimmerBlock(
                                    brush = subtleBrush,
                                    modifier = Modifier
                                        .width(22.dp)
                                        .height(barHeight),
                                    shape = RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                ShimmerBlock(
                                    brush = subtleBrush,
                                    modifier = Modifier.size(26.dp, 12.dp),
                                    shape = RoundedCornerShape(6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(132.dp, 18.dp))
            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(4) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(WarmCardSurface)
                            .border(1.dp, GlassStrokeSoft, RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ShimmerBlock(brush = brush, modifier = Modifier.size(98.dp, 16.dp))
                                ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(152.dp, 12.dp))
                            }
                            ShimmerBlock(
                                brush = subtleBrush,
                                modifier = Modifier.size(56.dp, 32.dp),
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AchievementsSkeleton(
    showTopHeader: Boolean = true
) {
    val brush = rememberShimmerBrush()
    val subtleBrush = rememberShimmerBrush(
        baseColor = WarmCardSubtle,
        highlightColor = WarmCardElevated
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("achievements_skeleton"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
        ) {
            if (showTopHeader) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(96.dp, 14.dp))
                        ShimmerBlock(brush = brush, modifier = Modifier.size(134.dp, 28.dp))
                    }
                    ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(64.dp, 28.dp), shape = CircleShape)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Trophy Progress Card Skeleton
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(WarmCardSurface)
                    .border(1.dp, GlassStrokeSoft, RoundedCornerShape(24.dp))
                    .padding(18.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ShimmerBlock(brush = brush, modifier = Modifier.size(116.dp, 16.dp))
                        ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(84.dp, 14.dp))
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    ShimmerBlock(
                        brush = subtleBrush,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp),
                        shape = CircleShape
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 2-column Trophy Grid Skeleton
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        repeat(2) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(212.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(WarmCardSurface)
                                    .border(1.dp, GlassStrokeSoft, RoundedCornerShape(24.dp))
                                    .padding(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    ShimmerBlock(
                                        brush = subtleBrush,
                                        modifier = Modifier.size(58.dp),
                                        shape = RoundedCornerShape(18.dp)
                                    )
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ShimmerBlock(brush = brush, modifier = Modifier.size(104.dp, 16.dp))
                                        ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(120.dp, 12.dp))
                                    }
                                    ShimmerBlock(
                                        brush = subtleBrush,
                                        modifier = Modifier.size(72.dp, 24.dp),
                                        shape = CircleShape
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BlocksSkeleton() {
    val brush = rememberShimmerBrush()
    val subtleBrush = rememberShimmerBrush(
        baseColor = WarmCardSubtle,
        highlightColor = WarmCardElevated
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .testTag("blocks_skeleton"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(WarmCardSurface)
                    .border(1.dp, GlassStrokeSoft, RoundedCornerShape(24.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(44.dp), shape = CircleShape)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ShimmerBlock(brush = brush, modifier = Modifier.size(132.dp, 18.dp))
                                ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(152.dp, 14.dp))
                            }
                        }
                        ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(52.dp, 30.dp), shape = CircleShape)
                    }
                    ShimmerBlock(brush = subtleBrush, modifier = Modifier.fillMaxWidth().height(12.dp), shape = CircleShape)
                }
            }

            ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(112.dp, 18.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(WarmCardSurface)
                    .border(1.dp, GlassStrokeSoft, RoundedCornerShape(24.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(3) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ShimmerBlock(
                                    brush = subtleBrush,
                                    modifier = Modifier.size(42.dp),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ShimmerBlock(brush = brush, modifier = Modifier.size(124.dp, 16.dp))
                                    ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(144.dp, 12.dp))
                                }
                            }
                            ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(48.dp, 28.dp), shape = CircleShape)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PodiumShimmerPlaceholder(
    barHeights: List<Pair<Int, Dp>>
) {
    val brush = rememberShimmerBrush(
        baseColor = Color.White.copy(alpha = 0.12f),
        highlightColor = Color.White.copy(alpha = 0.28f)
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("podium_skeleton"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        barHeights.forEach { (rank, barHeight) ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ShimmerBlock(
                    brush = brush,
                    modifier = Modifier.size(if (rank == 1) 48.dp else 38.dp),
                    shape = CircleShape
                )
                Spacer(modifier = Modifier.height(6.dp))
                ShimmerBlock(
                    brush = brush,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight),
                    shape = RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = 8.dp,
                        bottomEnd = 8.dp
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                ShimmerBlock(
                    brush = brush,
                    modifier = Modifier
                        .width(44.dp)
                        .height(18.dp),
                    shape = CircleShape
                )
            }
        }
    }
}

@Composable
fun LeaderboardSheetSkeleton(rowCount: Int = 6) {
    val brush = rememberShimmerBrush()
    val subtleBrush = rememberShimmerBrush(
        baseColor = WarmCardSubtle,
        highlightColor = WarmCardElevated
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(340.dp)
            .testTag("leaderboard_sheet_skeleton"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(rowCount) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(WarmCardSubtle)
                    .border(1.dp, GlassStrokeSoft, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(26.dp, 16.dp), shape = RoundedCornerShape(6.dp))
                        ShimmerBlock(brush = brush, modifier = Modifier.size(124.dp, 16.dp), shape = RoundedCornerShape(6.dp))
                    }
                    ShimmerBlock(brush = subtleBrush, modifier = Modifier.size(64.dp, 16.dp), shape = RoundedCornerShape(6.dp))
                }
            }
        }
    }
}
