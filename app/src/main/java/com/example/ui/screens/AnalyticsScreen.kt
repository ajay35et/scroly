package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import com.example.ui.components.AnalyticsSkeleton
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.FacebookColor
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InfoCyan
import com.example.ui.theme.InstagramColor
import com.example.ui.theme.OnGoldDark
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyScreenHeader
import com.example.ui.theme.ScrolySectionHeader
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.ScrolyTextStyles
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.TextWarmWhite
import com.example.ui.theme.WarmCardSubtle
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmObsidianBg
import com.example.ui.theme.YoutubeColor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

internal fun formatTimelineDurationFromReels(totalReels: Int): String {
    if (totalReels <= 0) return "0 mins"
    val totalSeconds = totalReels.coerceAtLeast(0) * 12L
    if (totalSeconds < 60L) return "< 1 min"
    val totalMinutes = (totalSeconds / 60L).toInt()
    if (totalMinutes < 60) {
        return if (totalMinutes == 1) "1 min" else "$totalMinutes mins"
    }
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return if (mins == 0) "${hours}h" else "${hours}h ${mins}m"
}

@Composable
fun AnalyticsScreen(
    repository: ScrollRepository,
    showTopHeader: Boolean = true
) {
    LaunchedEffect(Unit) {
        repository.purgeExpiredTimelineData(force = true)
    }

    val allScrollsOrNull: List<DailyScroll>? by repository.allDailyScrolls.collectAsState(initial = null)
    if (allScrollsOrNull == null) {
        AnalyticsSkeleton(showTopHeader = showTopHeader)
        return
    }
    val allScrolls = allScrollsOrNull!!
    val scrollState = rememberScrollState()
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Weekly, 1 = Monthly

    val calendar = remember { Calendar.getInstance() }
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
    val dayNameFormat = remember { SimpleDateFormat("EEE", Locale.getDefault()) }

    val weeklyData = remember(allScrolls) {
        val list = mutableListOf<Pair<String, DailyScroll>>()
        val tempCal = Calendar.getInstance()
        for (i in 6 downTo 0) {
            tempCal.timeInMillis = calendar.timeInMillis
            tempCal.add(Calendar.DAY_OF_YEAR, -i)
            val dateStr = dateFormat.format(tempCal.time)
            val dayLabel = dayNameFormat.format(tempCal.time)
            val record = allScrolls.find { it.date == dateStr } ?: DailyScroll(date = dateStr)
            list.add(dayLabel to record)
        }
        list
    }

    val monthlyData = remember(allScrolls) {
        val list = mutableListOf<Pair<String, DailyScroll>>()
        val tempCal = Calendar.getInstance()
        val shortFormat = SimpleDateFormat("dd", Locale.getDefault())
        for (i in 29 downTo 0) {
            tempCal.timeInMillis = calendar.timeInMillis
            tempCal.add(Calendar.DAY_OF_YEAR, -i)
            val dateStr = dateFormat.format(tempCal.time)
            val dayNum = shortFormat.format(tempCal.time)
            val record = allScrolls.find { it.date == dateStr } ?: DailyScroll(date = dateStr)
            list.add(dayNum to record)
        }
        list
    }

    val weeklyTotal = remember(weeklyData) { weeklyData.sumOf { it.second.total } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmObsidianBg)
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showTopHeader) {
                ScrolyScreenHeader(
                    eyebrow = "Scroll insights",
                    title = "Analytics",
                    trailing = {
                        ScrolyStatusPill(
                            text = "$weeklyTotal / 7d",
                            color = GoldPrimary
                        )
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Pill Segmented Tab Switcher (Weekly / Monthly)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(WarmCardSurface)
                    .border(1.dp, GlassStrokeSoft, CircleShape)
                    .padding(4.dp)
            ) {
                listOf("Weekly", "Monthly").forEachIndexed { index, label ->
                    val isSelected = selectedTab == index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (isSelected) GoldPrimary else Color.Transparent)
                            .testTag("analytics_tab_${label.lowercase()}")
                            .clickable { selectedTab = index }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) OnGoldDark else TextWarmGrey,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "analytics_chart_switch"
            ) { tab ->
                if (tab == 0) {
                    WeeklyBarChart(weeklyData = weeklyData)
                } else {
                    MonthlyLineChart(monthlyData = monthlyData)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            val totalTimelineReels = remember(allScrolls) { allScrolls.sumOf { it.total } }
            val totalTimelineDuration = remember(totalTimelineReels) {
                formatTimelineDurationFromReels(totalTimelineReels)
            }

            ScrolySectionHeader(
                title = "Usage timeline",
                accentColor = GoldPrimary,
                trailing = "${allScrolls.size} days • $totalTimelineDuration"
            )

            UsageTimelineList(allScrolls = allScrolls)

            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
fun WeeklyBarChart(weeklyData: List<Pair<String, DailyScroll>>) {
    val maxVal = remember(weeklyData) { max(10, weeklyData.maxOfOrNull { it.second.total } ?: 10) }
    val weeklyTotal = remember(weeklyData) { weeklyData.sumOf { it.second.total } }
    val weeklyDuration = remember(weeklyTotal) { formatTimelineDurationFromReels(weeklyTotal) }
    var selectedDayIndex by remember { mutableStateOf<Int?>(null) }

    ScrolyCard(contentPadding = PaddingValues(20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "7-day scroll volume",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextWarmWhite
                )
                Text(
                    text = "Tap any bar • $weeklyDuration wasted",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextWarmGrey
                )
            }
            Text(
                text = "Peak $maxVal",
                style = MaterialTheme.typography.labelMedium,
                color = GoldPrimary
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                repeat(4) {
                    HorizontalDivider(color = GlassStrokeSoft, thickness = 1.dp)
                }
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                weeklyData.forEachIndexed { index, (dayLabel, scroll) ->
                    val targetHeightFraction = (scroll.total.toFloat() / maxVal.toFloat()).coerceIn(0.05f, 1f)
                    val animatedHeightFraction by animateFloatAsState(
                        targetValue = targetHeightFraction,
                        animationSpec = tween(durationMillis = 650, easing = EaseInOutSine),
                        label = "bar_$index"
                    )
                    val isSelected = selectedDayIndex == index
                    val isToday = index == weeklyData.lastIndex

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { selectedDayIndex = if (isSelected) null else index },
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        if (scroll.total > 0 || isSelected) {
                            Text(
                                text = "${scroll.total}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected || isToday) GoldPrimary else TextSecondaryWarm
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxHeight(0.76f)
                                .width(22.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(animatedHeightFraction)
                                    .clip(RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                    .background(
                                        when {
                                            isSelected || isToday -> Brush.verticalGradient(listOf(GoldPrimary, AmberGlow))
                                            scroll.total > 0 -> Brush.verticalGradient(
                                                listOf(InfoCyan.copy(alpha = 0.85f), InfoCyan.copy(alpha = 0.32f))
                                            )
                                            else -> Brush.verticalGradient(listOf(WarmCardSubtle, WarmCardSubtle))
                                        }
                                    )
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected || isToday) GoldPrimary else TextWarmGrey,
                            fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        selectedDayIndex?.let { index ->
            val (label, data) = weeklyData[index]
            val dayDuration = formatTimelineDurationFromReels(data.total)
            Spacer(modifier = Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(WarmCardSubtle)
                    .border(1.dp, GlassStrokeSoft, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$label (${data.date})",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextWarmWhite
                    )
                    Text(
                        text = "${data.total} reels • $dayDuration",
                        style = MaterialTheme.typography.labelMedium,
                        color = GoldPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("IG ${data.instagram}", style = MaterialTheme.typography.labelSmall, color = InstagramColor)
                    Text("YT ${data.youtube}", style = MaterialTheme.typography.labelSmall, color = YoutubeColor)
                    Text("FB ${data.facebook}", style = MaterialTheme.typography.labelSmall, color = FacebookColor)
                }
            }
        }
    }
}

@Composable
fun MonthlyLineChart(monthlyData: List<Pair<String, DailyScroll>>) {
    val maxVal = remember(monthlyData) { max(20, monthlyData.maxOfOrNull { it.second.total } ?: 20) }
    val monthTotal = remember(monthlyData) { monthlyData.sumOf { it.second.total } }
    val monthDuration = remember(monthTotal) { formatTimelineDurationFromReels(monthTotal) }

    ScrolyCard(contentPadding = PaddingValues(20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "30-day scroll trend",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextWarmWhite
                )
                Text(
                    text = "$monthTotal reels • $monthDuration wasted",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextWarmGrey
                )
            }
            Text(
                text = "Peak $maxVal",
                style = MaterialTheme.typography.labelMedium,
                color = GoldPrimary
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .padding(horizontal = 4.dp)
        ) {
            val width = size.width
            val height = size.height
            val stepX = width / (monthlyData.size - 1).coerceAtLeast(1)

            for (i in 0..3) {
                val y = height * (i / 3f)
                drawLine(
                    color = GlassStrokeSoft,
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val linePath = Path()
            val fillPath = Path()

            monthlyData.forEachIndexed { index, (_, scroll) ->
                val x = index * stepX
                val y = height - ((scroll.total.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * (height * 0.88f)) - (height * 0.04f)
                if (index == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, height)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }

            fillPath.lineTo(width, height)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(GoldPrimary.copy(alpha = 0.34f), Color.Transparent)
                )
            )
            drawPath(
                path = linePath,
                brush = Brush.horizontalGradient(listOf(AmberGlow, GoldPrimary)),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("30 days ago", style = MaterialTheme.typography.labelSmall, color = TextWarmGrey)
            Text("15 days ago", style = MaterialTheme.typography.labelSmall, color = TextWarmGrey)
            Text("Today", style = MaterialTheme.typography.labelSmall, color = GoldPrimary)
        }
    }
}

@Composable
fun UsageTimelineList(allScrolls: List<DailyScroll>) {
    if (allScrolls.isEmpty()) {
        ScrolyCard(contentPadding = PaddingValues(24.dp)) {
            Text(
                text = "No scroll history recorded yet. Once you watch Reels or Shorts, your daily breakdown will show up here 🧠",
                style = MaterialTheme.typography.bodyMedium,
                color = TextWarmGrey,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        return
    }

    val totalReels = remember(allScrolls) { allScrolls.sumOf { it.total } }
    val totalDuration = remember(totalReels) { formatTimelineDurationFromReels(totalReels) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 2-week rolling timeline summary row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(WarmCardSubtle)
                .border(1.dp, GlassStrokeSoft, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Last 2 weeks total",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondaryWarm
                )
                Text(
                    text = "$totalReels reels watched",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPureWhite,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Time wasted",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextWarmGrey
                )
                Text(
                    text = totalDuration,
                    style = ScrolyTextStyles.tabularNumberMedium,
                    color = GoldPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        allScrolls.forEach { record ->
            val durationText = formatTimelineDurationFromReels(record.total)
            ScrolyCard(
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.date,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextWarmWhite
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PlatformStatDot("IG ${record.instagram}", InstagramColor)
                            PlatformStatDot("YT ${record.youtube}", YoutubeColor)
                            PlatformStatDot("FB ${record.facebook}", FacebookColor)
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(GoldPrimary.copy(alpha = 0.16f))
                                .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${record.total} reels",
                                style = ScrolyTextStyles.tabularNumberMedium,
                                color = GoldPrimary,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = durationText,
                            style = MaterialTheme.typography.labelSmall,
                            color = InfoCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlatformStatDot(text: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondaryWarm
        )
    }
}
