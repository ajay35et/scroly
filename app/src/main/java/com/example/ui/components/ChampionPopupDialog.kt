package com.example.ui.components

import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.leaderboard.WeekWinnerRow
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BrainPink
import com.example.ui.theme.ChampionCardBottom
import com.example.ui.theme.ChampionCardMid
import com.example.ui.theme.ChampionCardTop
import com.example.ui.theme.ChampionConfettiPurple
import com.example.ui.theme.ChampionGold
import com.example.ui.theme.ChampionStatBoxBg
import com.example.ui.theme.GlassStrokeMedium
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InfoCyan
import com.example.ui.theme.OnGoldDark
import com.example.ui.theme.ScrolyIconBadge
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.ScrolyTextStyles
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.WarmCream
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
- Validates that current IST time (`Asia/Kolkata`) falls strictly within the 24-hour window
- on the Monday immediately following the ended week (`weekStart` is Monday, `weekEnd` is Sunday,
- so the popup is valid ONLY on `weekStart + 7 days` from 00:00 IST to 23:59:59.999 IST).
 */
internal fun isWithinChampionPopupWindowIst(
    weekStart: String,
    nowMs: Long = System.currentTimeMillis()
): Boolean {
    val datePart = Regex("""^(\d{4}-\d{2}-\d{2})""").find(weekStart.trim())?.groupValues?.getOrNull(1)
        ?: return false
    val tz = TimeZone.getTimeZone("Asia/Kolkata")
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = tz
        isLenient = false
    }
    val parsedDate = try {
        sdf.parse(datePart)
    } catch (_: Exception) {
        null
    } ?: return false

    val windowStartCal = Calendar.getInstance(tz).apply {
        time = parsedDate
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, 7)
    }
    val windowStartMs = windowStartCal.timeInMillis

    val windowEndCal = (windowStartCal.clone() as Calendar).apply {
        add(Calendar.DAY_OF_MONTH, 1)
    }
    val windowEndMs = windowEndCal.timeInMillis

    return nowMs >= windowStartMs && nowMs < windowEndMs
}

/**
- Estimates total time wasted from weekly reels watched (~30 seconds per reel),
- formatted cleanly as "28 Mins" or "1h 15m".
 */
internal fun formatEstimatedTimeWasted(totalReels: Int): String {
    if (totalReels <= 0) return "0 Mins"
    val totalSeconds = totalReels * 30L
    if (totalSeconds < 60L) return "< 1 Min"
    val totalMinutes = (totalSeconds / 60L).toInt()
    if (totalMinutes < 60) {
        return if (totalMinutes == 1) "1 Min" else "$totalMinutes Mins"
    }
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return if (mins == 0) "${hours}h" else "${hours}h ${mins}m"
}

internal fun doomscrollerSubtitlesFor(displayName: String, total: Int, isMe: Boolean): List<String> {
    val safeName = displayName.trim().ifBlank { "Doomscroller" }
    return if (isMe) {
        listOf(
            "Bhai ne poora hafta angutha ghisne mein nikaal diya! $total reels?! Touch some grass 💀🌱",
            "You scrolled $total reels and officially fried your dopamine receptors! Ab toh phone rakh de 😂📱",
            "Thumb workout complete! $total reels dekh kar kaunsa medal mil gaya bhai? 💀🔥",
            "Even the algorithm got tired recommending reels to you! $total scrolls is crazy 😂💀"
        )
    } else {
        listOf(
            "$safeName ne poora hafta angutha ghisne mein nikaal diya! $total reels watched 💀🌱",
            "All hail the King of Time Waste! $safeName scrolled $total reels last week 😂📱",
            "$safeName donated their entire week to the algorithm ($total reels)! Touch grass bro 🔥💀",
            "Bhai koi $safeName ka phone chheeno! $total reels in one week?! 😂💀"
        )
    }
}

internal fun doomscrollerCtasFor(isMe: Boolean): List<String> {
    return if (isMe) {
        listOf(
            "AB PHONE RAKH DUNGA 😅",
            "SUDHAR JAUNGA BHAI 🙏",
            "I'LL TOUCH GRASS 😅"
        )
    } else {
        listOf(
            "CHHI BHAI CHHI 😂",
            "PHONE CHHEENO ISKA 💀",
            "SHAME ON THEM 😂"
        )
    }
}

private enum class PopperSide {
    LEFT, RIGHT, TOP
}

private data class PopperParticle(
    val originSide: PopperSide,
    val angleRad: Float,
    val speed: Float,
    val widthDp: Float,
    val heightDp: Float,
    val isCircle: Boolean,
    val color: Color,
    val initialRotation: Float,
    val spinSpeed: Float,
    val flutterPhase: Float
)

@Composable
fun ChampionPopupDialog(
    winner: WeekWinnerRow,
    onDismiss: () -> Unit
) {
    val cardScale = remember { Animatable(0.86f) }
    val cardAlpha = remember { Animatable(0f) }

    LaunchedEffect(winner.weekStart, winner.displayName) {
        launch {
            cardAlpha.animateTo(1f, animationSpec = tween(durationMillis = 220))
        }
        launch {
            cardScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.68f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    val context = LocalContext.current
    val audioHolder = remember {
        object {
            var player: MediaPlayer? = null
            var disposed = false
        }
    }

    LaunchedEffect(Unit) {
        try {
            val soundResId = context.resources.getIdentifier(
                "doomscroller_sound",
                "raw",
                context.packageName
            )
            if (soundResId != 0 && !audioHolder.disposed) {
                val player = MediaPlayer.create(context, soundResId)
                if (player != null) {
                    if (audioHolder.disposed) {
                        player.release()
                    } else {
                        player.setVolume(1.0f, 1.0f)
                        player.isLooping = false
                        player.setOnCompletionListener { completed ->
                            try {
                                completed.release()
                            } catch (_: Exception) {
                            }
                            if (audioHolder.player === completed) {
                                audioHolder.player = null
                            }
                        }
                        audioHolder.player = player
                        player.start()
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            audioHolder.disposed = true
            try {
                audioHolder.player?.let { player ->
                    try {
                        if (player.isPlaying) {
                            player.stop()
                        }
                    } catch (_: Exception) {
                    }
                    player.release()
                }
            } catch (_: Exception) {
            } finally {
                audioHolder.player = null
            }
        }
    }

    val safeDisplayName = winner.displayName.trim().ifBlank { "Doomscroller" }
    val titleText = "CONGRATULATIONS, ${safeDisplayName.uppercase()}!"
    val subtitleText = remember(winner.weekStart, safeDisplayName, winner.total, winner.isMe) {
        val options = doomscrollerSubtitlesFor(safeDisplayName, winner.total, winner.isMe)
        options[Random.nextInt(options.size)]
    }
    val ctaText = remember(winner.weekStart, safeDisplayName, winner.isMe) {
        val options = doomscrollerCtasFor(winner.isMe)
        options[Random.nextInt(options.size)]
    }
    val formattedTimeWasted = remember(winner.total) {
        formatEstimatedTimeWasted(winner.total)
    }

    val backdropInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.76f))
                .clickable(
                    interactionSource = backdropInteraction,
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            // Card Container with subtle golden outer glow
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 400.dp)
                    .graphicsLayer {
                        scaleX = cardScale.value
                        scaleY = cardScale.value
                        alpha = cardAlpha.value
                    }
                    .drawBehind {
                        val glowPad = 10.dp.toPx()
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ChampionGold.copy(alpha = 0.24f),
                                    AmberGlow.copy(alpha = 0.08f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width / 2f, size.height * 0.42f),
                                radius = size.maxDimension * 0.72f
                            ),
                            topLeft = Offset(-glowPad, -glowPad),
                            size = Size(size.width + glowPad * 2f, size.height + glowPad * 2f),
                            cornerRadius = CornerRadius(34.dp.toPx(), 34.dp.toPx())
                        )
                    }
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(ChampionCardTop, ChampionCardMid, ChampionCardBottom)
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                ChampionGold.copy(alpha = 0.88f),
                                AmberGlow.copy(alpha = 0.40f),
                                ChampionGold.copy(alpha = 0.88f)
                            )
                        ),
                        shape = RoundedCornerShape(28.dp)
                    )
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                        onClick = {}
                    )
                    .testTag("champion_popup_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header Badge ("LAST WEEK DOOMSCROLLER")
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ChampionGold.copy(alpha = 0.16f))
                            .border(1.dp, ChampionGold.copy(alpha = 0.55f), CircleShape)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = "Last Week Doomscroller Trophy",
                            tint = ChampionGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "LAST WEEK DOOMSCROLLER",
                            style = MaterialTheme.typography.labelMedium.copy(
                                letterSpacing = 1.1.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = ChampionGold
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Cute Pink Brain Mascot wearing Golden Crown over warm golden halo
                    Box(
                        modifier = Modifier.size(134.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        ChampionGold.copy(alpha = 0.28f),
                                        BrainPink.copy(alpha = 0.12f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    radius = size.minDimension * 0.52f
                                )
                            )
                        }
                        BrainMascot(
                            mood = MascotMood.HAPPY,
                            size = 118.dp,
                            showCrown = true,
                            showHands = true,
                            animateBounce = true
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Dynamic Title
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 21.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Black
                        ),
                        color = TextPureWhite,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Dynamic Subtitle/Message
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryWarm,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // Two Side-by-Side Stat Boxes
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ChampionStatBox(
                            icon = Icons.Rounded.PlayCircle,
                            iconTint = BrainPink,
                            label = "REELS WATCHED",
                            value = "${winner.total} Reels",
                            valueColor = TextPureWhite,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        ChampionStatBox(
                            icon = Icons.Rounded.Timer,
                            iconTint = ChampionGold,
                            label = "TOTAL TIME WASTED",
                            value = formattedTimeWasted,
                            valueColor = ChampionGold,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Bottom Golden CTA Button
                    ScrolyPrimaryButton(
                        text = ctaText,
                        onClick = onDismiss,
                        containerColor = ChampionGold,
                        contentColor = OnGoldDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("champion_popup_cta_button")
                    )
                }

                // Top-Right Close Button (48dp touch target)
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(48.dp)
                        .testTag("champion_popup_close_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.36f))
                            .border(1.dp, GlassStrokeMedium, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close weekly champion popup",
                            tint = WarmCream,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 3-second Party Popper / Confetti Burst rendered over/around the card
            PartyPopperConfettiCanvas(
                triggerKey = "${winner.weekStart}:${winner.displayName}",
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun ChampionStatBox(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(ChampionStatBoxBg.copy(alpha = 0.85f))
            .border(1.dp, GlassStrokeMedium, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ScrolyIconBadge(
            icon = icon,
            tint = iconTint,
            contentDescription = label,
            size = 36.dp,
            iconSize = 19.dp,
            cornerRadius = 11.dp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                letterSpacing = 0.7.sp
            ),
            color = TextWarmGrey,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = ScrolyTextStyles.tabularNumberMedium.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            ),
            color = valueColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PartyPopperConfettiCanvas(
    triggerKey: String,
    modifier: Modifier = Modifier
) {
    val progress = remember(triggerKey) { Animatable(0f) }

    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 3000, easing = LinearEasing)
        )
    }

    val t = progress.value
    if (t >= 1f) return

    val particles = remember(triggerKey) {
        val palette = listOf(
            ChampionGold,
            ChampionConfettiPurple,
            InfoCyan,
            BrainPink,
            GoldPrimary
        )
        List(56) { idx ->
            val side = when {
                idx < 20 -> PopperSide.LEFT
                idx < 40 -> PopperSide.RIGHT
                else -> PopperSide.TOP
            }
            val seedA = ((idx * 43 + 17) % 100) / 100f
            val seedB = ((idx * 67 + 29) % 100) / 100f
            val angleDeg = when (side) {
                PopperSide.LEFT -> -78f + seedA * 46f
                PopperSide.RIGHT -> -102f - seedA * 46f
                PopperSide.TOP -> 65f + seedA * 50f
            }
            PopperParticle(
                originSide = side,
                angleRad = Math.toRadians(angleDeg.toDouble()).toFloat(),
                speed = when (side) {
                    PopperSide.TOP -> 0.55f + seedB * 0.50f
                    else -> 0.85f + seedB * 0.65f
                },
                widthDp = 6f + (idx % 4) * 2.2f,
                heightDp = 9f + (idx % 3) * 3.5f,
                isCircle = idx % 5 == 0,
                color = palette[idx % palette.size],
                initialRotation = (idx * 37f) % 360f,
                spinSpeed = if (idx % 2 == 0) 420f + seedA * 320f else -(420f + seedA * 320f),
                flutterPhase = idx * 0.55f
            )
        }
    }

    val fadeAlpha = when {
        t < 0.72f -> 1f
        else -> ((1f - t) / 0.28f).coerceIn(0f, 1f)
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val gravity = h * 0.92f

        particles.forEach { p ->
            val startX = when (p.originSide) {
                PopperSide.LEFT -> w * 0.08f
                PopperSide.RIGHT -> w * 0.92f
                PopperSide.TOP -> w * (0.14f + ((p.flutterPhase * 0.31f) % 0.72f))
            }
            val startY = when (p.originSide) {
                PopperSide.LEFT, PopperSide.RIGHT -> h * 0.62f
                PopperSide.TOP -> h * 0.06f
            }

            val launchVelocity = h * p.speed
            val vx = cos(p.angleRad) * launchVelocity * 0.75f
            val vy = sin(p.angleRad) * launchVelocity

            val flutterX = sin(t * 14f + p.flutterPhase) * 14.dp.toPx() * t
            val x = startX + vx * t + flutterX
            val y = startY + vy * t + 0.5f * gravity * t * t

            if (x < -40f || x > w + 40f || y < -40f || y > h + 40f) return@forEach

            val angle = p.initialRotation + p.spinSpeed * t
            val particleColor = p.color.copy(alpha = 0.94f * fadeAlpha)
            val pw = p.widthDp.dp.toPx()
            val ph = p.heightDp.dp.toPx()

            if (p.isCircle) {
                drawCircle(
                    color = particleColor,
                    radius = pw * 0.5f,
                    center = Offset(x, y)
                )
            } else {
                rotate(degrees = angle, pivot = Offset(x, y)) {
                    drawRoundRect(
                        color = particleColor,
                        topLeft = Offset(x - pw / 2f, y - ph / 2f),
                        size = Size(pw, ph),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }
        }
    }
}