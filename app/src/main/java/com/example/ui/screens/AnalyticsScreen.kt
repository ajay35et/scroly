package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.rounded.Facebook
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.DailyScroll
import com.example.data.ScrollRepository
import com.example.data.ScrollTimeline
import com.example.ui.theme.FacebookColor
import com.example.ui.theme.InstagramColor
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyScreenHeader
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.ScrolyTheme
import com.example.ui.theme.YoutubeColor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Composable
fun AnalyticsScreen(
    repository: ScrollRepository
) {
    val scrollState = rememberScrollState()

    val allScrolls by repository.allDailyScrolls.collectAsState(initial = emptyList())
    val timelineEvents by repository.getTodayTimelineFlow().collectAsState(initial = emptyList())

    var selectedTab by remember { mutableStateOf(0) } // 0 = Weekly, 1 = Monthly

    val sevenDayTotal = remember(allScrolls) { allScrolls.take(7).sumOf { it.total } }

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

            ScrolyScreenHeader(
                eyebrow = "Discipline Analytics",
                title = "Historic Insights",
                trailing = {
                    ScrolyStatusPill(
                        text = "$sevenDayTotal / 7D",
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Sleek BrainPal-inspired Pill Segmented Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ScrolyTheme.colors.cardElevated)
                    .border(1.dp, ScrolyTheme.colors.cardBorder, RoundedCornerShape(18.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AnalyticsSegmentButton(
                    label = "Weekly",
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("analytics_tab_weekly")
                )
                AnalyticsSegmentButton(
                    label = "Monthly",
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("analytics_tab_monthly")
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Render custom visual charts based on active tab
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                },
                label = "tabs"
            ) { tab ->
                if (tab == 0) {
                    WeeklyBarChart(scrolls = allScrolls)
                } else {
                    MonthlyLineChart(scrolls = allScrolls)
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun AnalyticsSegmentButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(200),
        label = "segment_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) Color.White else ScrolyTheme.colors.textSecondary,
        animationSpec = tween(200),
        label = "segment_text"
    )

    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun WeeklyBarChart(scrolls: List<DailyScroll>) {
    val last7 = remember(scrolls) {
        val list = scrolls.take(7).reversed()
        if (list.size < 7) {
            val dummyList = ArrayList<DailyScroll>()
            val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            for (i in (6 downTo 0)) {
                val cal = Calendar.getInstance()
                cal.add(Calendar.DAY_OF_YEAR, -i)
                val dateStr = formatter.format(cal.time)
                val existing = scrolls.find { it.date == dateStr }
                dummyList.add(existing ?: DailyScroll(dateStr, 0, 0, 0, 0))
            }
            dummyList
        } else list
    }

    val maxTotal = remember(last7) {
        max(100, last7.maxOf { it.total })
    }

    val chartPrimary = MaterialTheme.colorScheme.primary
    val chartGlow = ScrolyTheme.colors.coralGlow
    val chartSecondary = MaterialTheme.colorScheme.secondary
    val trackBg = ScrolyTheme.colors.cardElevated
    val gridColor = ScrolyTheme.colors.cardBorder

    var selectedIndex by remember { mutableStateOf(last7.lastIndex) }

    ScrolyCard(
        contentPadding = PaddingValues(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Last 7 Days",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tap any bar to inspect platform breakdown",
                    style = MaterialTheme.typography.bodySmall,
                    color = ScrolyTheme.colors.textMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height
                val chartBottom = height - 24.dp.toPx()
                val barSpacing = 12.dp.toPx()
                val totalSpacing = barSpacing * (last7.size + 1)
                val barWidth = (width - totalSpacing) / last7.size

                // Subtle horizontal reference gridlines
                for (step in 1..3) {
                    val lineY = chartBottom * (step / 4f)
                    drawLine(
                        color = gridColor.copy(alpha = 0.55f),
                        start = Offset(0f, lineY),
                        end = Offset(width, lineY),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                last7.forEachIndexed { index, dailyScroll ->
                    val isSelected = index == selectedIndex
                    val ratio = dailyScroll.total.toFloat() / maxTotal.toFloat()
                    val barHeight = (chartBottom * ratio * 0.88f).coerceAtLeast(
                        if (dailyScroll.total > 0) 10.dp.toPx() else 0f
                    )

                    val x = barSpacing + index * (barWidth + barSpacing)
                    val y = chartBottom - barHeight

                    // Rounded capsule background track
                    drawRoundRect(
                        color = if (isSelected) chartPrimary.copy(alpha = 0.14f) else trackBg,
                        topLeft = Offset(x, 0f),
                        size = Size(barWidth, chartBottom),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    )

                    if (barHeight > 0) {
                        val brush = Brush.verticalGradient(
                            colors = if (isSelected) {
                                listOf(chartPrimary, chartGlow)
                            } else {
                                listOf(chartSecondary.copy(alpha = 0.85f), chartSecondary.copy(alpha = 0.35f))
                            }
                        )
                        drawRoundRect(
                            brush = brush,
                            topLeft = Offset(x, y),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )

                        if (isSelected && barHeight >= 18.dp.toPx()) {
                            drawCircle(
                                color = Color.White,
                                radius = 3.dp.toPx(),
                                center = Offset(x + barWidth / 2f, y + 8.dp.toPx())
                            )
                        }
                    }
                }
            }

            // Invisible touch overlays for bar selection
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 22.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                last7.forEachIndexed { index, _ ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedIndex = index }
                    )
                }
            }

            // Day labels at bottom
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                last7.forEachIndexed { index, dailyScroll ->
                    val isSelected = index == selectedIndex
                    val dayLabel = try {
                        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(dailyScroll.date)
                        SimpleDateFormat("EEE", Locale.getDefault()).format(date ?: Date())
                    } catch (_: Exception) {
                        ""
                    }
                    Text(
                        text = dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else ScrolyTheme.colors.textMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(34.dp)
                    )
                }
            }
        }

        // Detailed platform stats card for selected week day
        val selectedScroll = last7.getOrNull(selectedIndex)
        if (selectedScroll != null) {
            Spacer(modifier = Modifier.height(18.dp))

            val dateLabel = try {
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(selectedScroll.date)
                SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(date ?: Date())
            } catch (_: Exception) {
                selectedScroll.date
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = ScrolyTheme.colors.cardElevated),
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
                            text = dateLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ScrolyStatusPill(
                            text = "${selectedScroll.total} SWIPES",
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        PlatformDetailItem("Instagram", selectedScroll.instagram, InstagramColor)
                        PlatformDetailItem("YouTube", selectedScroll.youtube, YoutubeColor)
                        PlatformDetailItem("Facebook", selectedScroll.facebook, FacebookColor)
                    }
                }
            }
        }
    }
}

@Composable
fun PlatformDetailItem(name: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall,
                color = ScrolyTheme.colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "$count swipes",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun MonthlyLineChart(scrolls: List<DailyScroll>) {
    val last30 = remember(scrolls) {
        val list = scrolls.take(30).reversed()
        if (list.size < 30) {
            val dummyList = ArrayList<DailyScroll>()
            val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            for (i in (29 downTo 0)) {
                val cal = Calendar.getInstance()
                cal.add(Calendar.DAY_OF_YEAR, -i)
                val dateStr = formatter.format(cal.time)
                val existing = scrolls.find { it.date == dateStr }
                dummyList.add(existing ?: DailyScroll(dateStr, 0, 0, 0, 0))
            }
            dummyList
        } else list
    }

    val maxTotal = remember(last30) {
        max(100, last30.maxOf { it.total })
    }
    val monthlyTotal = remember(last30) { last30.sumOf { it.total } }

    val chartPrimary = MaterialTheme.colorScheme.primary
    val chartSecondary = MaterialTheme.colorScheme.secondary
    val gridColor = ScrolyTheme.colors.cardBorder

    ScrolyCard(
        contentPadding = PaddingValues(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Last 30 Days Trend",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Daily scroll momentum overview",
                    style = MaterialTheme.typography.bodySmall,
                    color = ScrolyTheme.colors.textMuted
                )
            }
            ScrolyStatusPill(
                text = "$monthlyTotal TOTAL",
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height - 24.dp.toPx()
                val pointSpacing = width / (last30.size - 1)

                for (step in 1..3) {
                    val lineY = height * (step / 4f)
                    drawLine(
                        color = gridColor.copy(alpha = 0.55f),
                        start = Offset(0f, lineY),
                        end = Offset(width, lineY),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val path = Path()
                val areaPath = Path()
                var lastX = 0f
                var lastY = height

                last30.forEachIndexed { index, dailyScroll ->
                    val ratio = dailyScroll.total.toFloat() / maxTotal.toFloat()
                    val x = index * pointSpacing
                    val y = height - (height * ratio * 0.80f) - 4.dp.toPx()

                    if (index == 0) {
                        path.moveTo(x, y)
                        areaPath.moveTo(x, height)
                        areaPath.lineTo(x, y)
                    } else {
                        path.lineTo(x, y)
                        areaPath.lineTo(x, y)
                    }

                    if (index == last30.size - 1) {
                        lastX = x
                        lastY = y
                        areaPath.lineTo(x, height)
                        areaPath.close()
                    }
                }

                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(chartPrimary.copy(alpha = 0.28f), Color.Transparent)
                    )
                )

                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(listOf(chartSecondary, chartPrimary)),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )

                // Highlight glowing dot on Today
                drawCircle(
                    color = chartPrimary.copy(alpha = 0.30f),
                    radius = 9.dp.toPx(),
                    center = Offset(lastX, lastY)
                )
                drawCircle(
                    color = chartPrimary,
                    radius = 4.5.dp.toPx(),
                    center = Offset(lastX, lastY)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "30 Days Ago",
                    style = MaterialTheme.typography.labelSmall,
                    color = ScrolyTheme.colors.textMuted
                )
                Text(
                    "Today",
                    style = MaterialTheme.typography.labelSmall,
                    color = chartPrimary
                )
            }
        }
    }
}

@Composable
fun UsageTimelineList(events: List<ScrollTimeline>) {
    val reversedEvents = remember(events) { events.reversed() } // newest first
    val dateFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
    ) {
        reversedEvents.forEachIndexed { index, event ->
            val isFirst = index == 0
            val isLast = index == reversedEvents.size - 1

            val (brandColor, brandIcon) = when (event.platform.lowercase()) {
                "instagram" -> InstagramColor to Icons.Rounded.PhotoCamera
                "youtube" -> YoutubeColor to Icons.Rounded.PlayArrow
                else -> FacebookColor to Icons.Rounded.Facebook
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(36.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .weight(1f)
                            .background(
                                if (isFirst) Color.Transparent else ScrolyTheme.colors.cardBorder
                            )
                    )

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(brandColor.copy(alpha = 0.14f))
                            .border(1.dp, brandColor.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = brandIcon,
                            contentDescription = null,
                            tint = brandColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .weight(1f)
                            .background(
                                if (isLast) Color.Transparent else ScrolyTheme.colors.cardBorder
                            )
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ScrolyTheme.colors.cardBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Swiped in ${event.platform.replaceFirstChar { it.uppercase() }}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Interval interaction logged",
                                style = MaterialTheme.typography.bodySmall,
                                color = ScrolyTheme.colors.textMuted
                            )
                        }

                        Text(
                            text = dateFormat.format(Date(event.timestamp)),
                            style = MaterialTheme.typography.labelMedium,
                            color = ScrolyTheme.colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}
