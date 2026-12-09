package com.example.ui.components

import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BrainCoral
import com.example.ui.theme.BrainDestroyedGrey
import com.example.ui.theme.BrainOutline
import com.example.ui.theme.BrainPink
import com.example.ui.theme.BrainTiredGrey
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DeepAmberBrown
import com.example.ui.theme.GlassStrokeMedium
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InfoCyan
import com.example.ui.theme.MoodScene
import com.example.ui.theme.ScrolyTextStyles
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.TextWarmWhite
import com.example.ui.theme.WarmCardSubtle
import com.example.ui.theme.WarmCream
import com.example.ui.theme.WinGreen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class MascotMood {
    HAPPY,
    OKAY,
    TIRED,
    WORN_OUT,
    DESTROYED,
    HYPNOTIZED
}

fun mascotMoodForRatio(ratio: Float): MascotMood = when {
    ratio < 0.30f -> MascotMood.HAPPY
    ratio < 0.65f -> MascotMood.OKAY
    ratio < 0.90f -> MascotMood.TIRED
    ratio < 1.15f -> MascotMood.WORN_OUT
    else -> MascotMood.DESTROYED
}

/**
 * Combines daily goal ratio and estimated scrolling time (minutes) and returns the more tired mood.
 */
fun mascotMoodFor(ratio: Float, estimatedMinutes: Int): MascotMood {
    val ratioMood = mascotMoodForRatio(ratio)
    val timeMood = when {
        estimatedMinutes >= 180 -> MascotMood.DESTROYED
        estimatedMinutes >= 120 -> MascotMood.WORN_OUT
        estimatedMinutes >= 60 -> MascotMood.TIRED
        else -> MascotMood.HAPPY
    }
    return if (timeMood.ordinal > ratioMood.ordinal) timeMood else ratioMood
}

/**
 * Maps a [MascotMood] to the 1..5 brain mascot asset level shared by the overlay, widget, and in-app UI.
 */
fun brainLevelFor(mood: MascotMood): Int = when (mood) {
    MascotMood.HAPPY -> 1
    MascotMood.OKAY -> 2
    MascotMood.TIRED -> 3
    MascotMood.WORN_OUT -> 4
    MascotMood.DESTROYED -> 5
    MascotMood.HYPNOTIZED -> 1
}

private fun moodToAnimatedLevel(mood: MascotMood): Int? = when (mood) {
    MascotMood.HYPNOTIZED -> null
    else -> brainLevelFor(mood)
}

/**
 * Public brain mascot entry point.
 * Renders the animated WebP brain for HAPPY..DESTROYED and keeps the drawn vector brain for HYPNOTIZED.
 */
@Composable
fun BrainMascot(
    mood: MascotMood,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    showCrown: Boolean = false,
    showHands: Boolean = true,
    animateBounce: Boolean = true
) {
    val animatedLevel = moodToAnimatedLevel(mood)
    if (animatedLevel != null) {
        if (showCrown) {
            Box(
                modifier = modifier.size(size),
                contentAlignment = Alignment.Center
            ) {
                AnimatedBrain(
                    level = animatedLevel,
                    size = size * 0.90f,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
                Canvas(
                    modifier = Modifier
                        .size(size * 0.36f)
                        .align(Alignment.TopCenter)
                ) {
                    drawGoldenCrown(
                        cx = this.size.width / 2f,
                        topY = 2.dp.toPx(),
                        crownWidth = this.size.width * 0.85f,
                        crownHeight = this.size.height * 0.62f,
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
        } else {
            AnimatedBrain(
                level = animatedLevel,
                modifier = modifier,
                size = size
            )
        }
    } else {
        VectorBrainMascot(
            mood = mood,
            modifier = modifier,
            size = size,
            showCrown = showCrown,
            showHands = showHands,
            animateBounce = animateBounce
        )
    }
}

@Composable
private fun VectorBrainMascot(
    mood: MascotMood,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    showCrown: Boolean = false,
    showHands: Boolean = true,
    animateBounce: Boolean = true
) {
    val infiniteTransition = rememberInfiniteTransition(label = "mascot_bounce")
    val bounceOffset by infiniteTransition.animateFloat(
        initialValue = if (animateBounce) -3.5f else 0f,
        targetValue = if (animateBounce) 3.5f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mood == MascotMood.HAPPY) 1150 else 1800,
                easing = EaseInOutSine
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mascot_y"
    )
    val spiralSpin by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spiral_spin"
    )

    val (topColor, bottomColor, cheekAlpha) = when (mood) {
        MascotMood.HAPPY -> Triple(Color(0xFFFFA7C7), BrainPink, 0.55f)
        MascotMood.OKAY -> Triple(BrainPink, Color(0xFFF37D9F), 0.35f)
        MascotMood.TIRED -> Triple(Color(0xFFD5B0B6), BrainTiredGrey, 0.12f)
        MascotMood.WORN_OUT -> Triple(BrainTiredGrey, Color(0xFF978C8A), 0f)
        MascotMood.DESTROYED -> Triple(Color(0xFF9E9492), BrainDestroyedGrey, 0f)
        MascotMood.HYPNOTIZED -> Triple(Color(0xFFFFA5C5), BrainCoral, 0.30f)
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                translationY = bounceOffset
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h * if (showCrown) 0.57f else 0.52f
            val rx = w * 0.38f
            val ry = h * 0.30f
            val outlineWidth = (w * 0.042f).coerceIn(2.4.dp.toPx(), 5.dp.toPx())

            // Soft ground shadow
            drawOval(
                color = Color.Black.copy(alpha = 0.25f),
                topLeft = Offset(cx - rx * 0.72f, cy + ry * 0.96f),
                size = Size(rx * 1.44f, ry * 0.24f)
            )

            // Tiny hands (raised joyfully when happy, clasped when sad/tired)
            if (showHands) {
                drawMascotHands(
                    cx = cx,
                    cy = cy,
                    rx = rx,
                    ry = ry,
                    mood = mood,
                    fillColor = bottomColor,
                    outlineWidth = outlineWidth * 0.85f
                )
            }

            // Build fluffy multi-lobed brain silhouette
            val brainPath = buildBrainCloudPath(cx, cy, rx, ry)

            // Main 3D-shaded gradient fill
            drawPath(
                path = brainPath,
                brush = Brush.verticalGradient(
                    colors = listOf(topColor, bottomColor),
                    startY = cy - ry * 1.1f,
                    endY = cy + ry * 1.1f
                )
            )

            // Soft top-left glossy dome highlight
            drawOval(
                color = Color.White.copy(alpha = if (mood == MascotMood.DESTROYED) 0.12f else 0.28f),
                topLeft = Offset(cx - rx * 0.62f, cy - ry * 0.82f),
                size = Size(rx * 0.56f, ry * 0.32f)
            )
            drawOval(
                color = Color.White.copy(alpha = if (mood == MascotMood.DESTROYED) 0.08f else 0.20f),
                topLeft = Offset(cx + rx * 0.12f, cy - ry * 0.78f),
                size = Size(rx * 0.44f, ry * 0.26f)
            )

            // Thick dark-maroon cartoon outline (#5A1F2A)
            drawPath(
                path = brainPath,
                color = BrainOutline,
                style = Stroke(width = outlineWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Cute brain folds (gyri) on top & sides
            val foldStroke = Stroke(width = outlineWidth * 0.62f, cap = StrokeCap.Round)
            val centerCrease = Path().apply {
                moveTo(cx, cy - ry * 0.94f)
                quadraticTo(cx - rx * 0.03f, cy - ry * 0.58f, cx, cy - ry * 0.44f)
            }
            drawPath(centerCrease, color = BrainOutline, style = foldStroke)

            val leftFold = Path().apply {
                moveTo(cx - rx * 0.68f, cy - ry * 0.42f)
                quadraticTo(cx - rx * 0.45f, cy - ry * 0.62f, cx - rx * 0.28f, cy - ry * 0.46f)
            }
            drawPath(leftFold, color = BrainOutline.copy(alpha = 0.85f), style = foldStroke)

            val rightFold = Path().apply {
                moveTo(cx + rx * 0.68f, cy - ry * 0.42f)
                quadraticTo(cx + rx * 0.45f, cy - ry * 0.62f, cx + rx * 0.28f, cy - ry * 0.46f)
            }
            drawPath(rightFold, color = BrainOutline.copy(alpha = 0.85f), style = foldStroke)

            // Rosy cheeks
            if (cheekAlpha > 0f) {
                val cheekColor = BrainCoral.copy(alpha = cheekAlpha)
                drawOval(
                    color = cheekColor,
                    topLeft = Offset(cx - rx * 0.68f, cy + ry * 0.16f),
                    size = Size(rx * 0.28f, ry * 0.18f)
                )
                drawOval(
                    color = cheekColor,
                    topLeft = Offset(cx + rx * 0.40f, cy + ry * 0.16f),
                    size = Size(rx * 0.28f, ry * 0.18f)
                )
            }

            // Eyes
            val eyeOffsetX = rx * 0.34f
            val eyeY = cy - ry * 0.02f
            val eyeRadius = rx * 0.23f

            if (mood == MascotMood.HYPNOTIZED) {
                drawHypnoticEye(Offset(cx - eyeOffsetX, eyeY), eyeRadius * 1.12f, outlineWidth * 0.5f, spiralSpin)
                drawHypnoticEye(Offset(cx + eyeOffsetX, eyeY), eyeRadius * 1.12f, outlineWidth * 0.5f, -spiralSpin)
            } else {
                drawGlossyEye(
                    center = Offset(cx - eyeOffsetX, eyeY),
                    radius = eyeRadius,
                    mood = mood,
                    outlineWidth = outlineWidth * 0.6f,
                    isLeft = true
                )
                drawGlossyEye(
                    center = Offset(cx + eyeOffsetX, eyeY),
                    radius = eyeRadius,
                    mood = mood,
                    outlineWidth = outlineWidth * 0.6f,
                    isLeft = false
                )
            }

            // Mouth
            drawMascotMouth(
                cx = cx,
                cy = cy + ry * 0.38f,
                rx = rx,
                ry = ry,
                mood = mood,
                strokeWidth = outlineWidth * 0.68f
            )

            // Optional Golden Crown on top
            if (showCrown) {
                drawGoldenCrown(
                    cx = cx,
                    topY = cy - ry * 1.56f,
                    crownWidth = rx * 0.92f,
                    crownHeight = ry * 0.62f,
                    strokeWidth = outlineWidth * 0.62f
                )
            }
        }
    }
}

private fun buildBrainCloudPath(cx: Float, cy: Float, rx: Float, ry: Float): Path {
    return Path().apply {
        // Fluffy 8-lobe symmetric cloud/brain silhouette
        moveTo(cx, cy - ry * 0.92f)
        // Top-right inner lobe
        cubicTo(
            cx + rx * 0.16f, cy - ry * 1.14f,
            cx + rx * 0.54f, cy - ry * 1.08f,
            cx + rx * 0.66f, cy - ry * 0.78f
        )
        // Upper-right outer lobe
        cubicTo(
            cx + rx * 0.98f, cy - ry * 0.72f,
            cx + rx * 1.12f, cy - ry * 0.25f,
            cx + rx * 0.98f, cy + ry * 0.08f
        )
        // Lower-right lobe
        cubicTo(
            cx + rx * 1.10f, cy + ry * 0.45f,
            cx + rx * 0.84f, cy + ry * 0.88f,
            cx + rx * 0.46f, cy + ry * 0.86f
        )
        // Bottom-right to bottom center
        cubicTo(
            cx + rx * 0.30f, cy + ry * 1.06f,
            cx + rx * 0.08f, cy + ry * 1.02f,
            cx, cy + ry * 0.88f
        )
        // Bottom-left lobe
        cubicTo(
            cx - rx * 0.08f, cy + ry * 1.02f,
            cx - rx * 0.30f, cy + ry * 1.06f,
            cx - rx * 0.46f, cy + ry * 0.86f
        )
        // Lower-left outer lobe
        cubicTo(
            cx - rx * 0.84f, cy + ry * 0.88f,
            cx - rx * 1.10f, cy + ry * 0.45f,
            cx - rx * 0.98f, cy + ry * 0.08f
        )
        // Upper-left outer lobe
        cubicTo(
            cx - rx * 1.12f, cy - ry * 0.25f,
            cx - rx * 0.98f, cy - ry * 0.72f,
            cx - rx * 0.66f, cy - ry * 0.78f
        )
        // Top-left inner lobe closing at top dip
        cubicTo(
            cx - rx * 0.54f, cy - ry * 1.08f,
            cx - rx * 0.16f, cy - ry * 1.14f,
            cx, cy - ry * 0.92f
        )
        close()
    }
}

private fun DrawScope.drawGlossyEye(
    center: Offset,
    radius: Float,
    mood: MascotMood,
    outlineWidth: Float,
    isLeft: Boolean
) {
    // Eye-bags for tired / worn-out / destroyed states
    if (mood == MascotMood.TIRED || mood == MascotMood.WORN_OUT || mood == MascotMood.DESTROYED) {
        val bagColor = Color(0xFF5A3B48).copy(alpha = if (mood == MascotMood.TIRED) 0.45f else 0.72f)
        val bagPath = Path().apply {
            moveTo(center.x - radius * 0.95f, center.y + radius * 0.85f)
            quadraticTo(center.x, center.y + radius * 1.45f, center.x + radius * 0.95f, center.y + radius * 0.85f)
        }
        drawPath(bagPath, color = bagColor, style = Stroke(width = outlineWidth * 0.9f, cap = StrokeCap.Round))
    }

    if (mood == MascotMood.DESTROYED) {
        // Dizzy X eyes
        val d = radius * 0.72f
        drawLine(
            color = Color(0xFF140B0E),
            start = Offset(center.x - d, center.y - d),
            end = Offset(center.x + d, center.y + d),
            strokeWidth = outlineWidth * 1.1f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFF140B0E),
            start = Offset(center.x + d, center.y - d),
            end = Offset(center.x - d, center.y + d),
            strokeWidth = outlineWidth * 1.1f,
            cap = StrokeCap.Round
        )
        return
    }

    // Big glossy black eyeball
    drawCircle(color = Color(0xFF150C10), radius = radius, center = center)

    // Primary white sparkle
    drawCircle(
        color = Color.White,
        radius = radius * 0.34f,
        center = Offset(center.x - radius * 0.28f, center.y - radius * 0.28f)
    )
    // Secondary tiny sparkle
    drawCircle(
        color = Color.White.copy(alpha = 0.85f),
        radius = radius * 0.14f,
        center = Offset(center.x + radius * 0.28f, center.y + radius * 0.25f)
    )

    // Heavy droopy eyelids for TIRED / WORN_OUT
    if (mood == MascotMood.TIRED || mood == MascotMood.WORN_OUT) {
        val lidDrop = if (mood == MascotMood.WORN_OUT) radius * 0.35f else 0f
        val lidColor = if (mood == MascotMood.WORN_OUT) BrainTiredGrey else Color(0xFFD5B0B6)
        val lidPath = Path().apply {
            moveTo(center.x - radius * 1.15f, center.y - radius * 1.05f)
            lineTo(center.x + radius * 1.15f, center.y - radius * 1.05f)
            lineTo(center.x + radius * 1.15f, center.y - radius * 0.2f + lidDrop)
            lineTo(center.x - radius * 1.15f, center.y - radius * 0.2f + lidDrop)
            close()
        }
        drawPath(lidPath, color = lidColor)
        val tilt = if (isLeft) -radius * 0.18f else radius * 0.18f
        drawLine(
            color = BrainOutline,
            start = Offset(center.x - radius * 1.05f, center.y - radius * 0.18f + lidDrop - tilt),
            end = Offset(center.x + radius * 1.05f, center.y - radius * 0.18f + lidDrop + tilt),
            strokeWidth = outlineWidth * 0.85f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawHypnoticEye(
    center: Offset,
    radius: Float,
    strokeWidth: Float,
    rotationDeg: Float
) {
    drawCircle(color = Color.White, radius = radius, center = center)
    drawCircle(color = BrainOutline, radius = radius, center = center, style = Stroke(width = strokeWidth))
    rotate(degrees = rotationDeg, pivot = center) {
        val spiral = Path()
        val turns = 2.6f
        val steps = 42
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val angle = t * turns * 2f * PI.toFloat()
            val r = t * radius * 0.82f
            val x = center.x + cos(angle) * r
            val y = center.y + sin(angle) * r
            if (i == 0) spiral.moveTo(x, y) else spiral.lineTo(x, y)
        }
        drawPath(
            path = spiral,
            color = Color(0xFF150C10),
            style = Stroke(width = strokeWidth * 0.9f, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawMascotMouth(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    mood: MascotMood,
    strokeWidth: Float
) {
    when (mood) {
        MascotMood.HAPPY -> {
            val smile = Path().apply {
                moveTo(cx - rx * 0.24f, cy - ry * 0.04f)
                quadraticTo(cx, cy + ry * 0.34f, cx + rx * 0.24f, cy - ry * 0.04f)
                close()
            }
            drawPath(smile, color = BrainOutline)
            // Cute pink tongue
            drawOval(
                color = BrainCoral,
                topLeft = Offset(cx - rx * 0.11f, cy + ry * 0.08f),
                size = Size(rx * 0.22f, ry * 0.13f)
            )
        }
        MascotMood.OKAY -> {
            val smile = Path().apply {
                moveTo(cx - rx * 0.18f, cy)
                quadraticTo(cx, cy + ry * 0.18f, cx + rx * 0.18f, cy)
            }
            drawPath(smile, color = BrainOutline, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
        }
        MascotMood.TIRED -> {
            drawLine(
                color = BrainOutline,
                start = Offset(cx - rx * 0.15f, cy + ry * 0.05f),
                end = Offset(cx + rx * 0.15f, cy + ry * 0.02f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
        MascotMood.WORN_OUT, MascotMood.DESTROYED -> {
            val frown = Path().apply {
                moveTo(cx - rx * 0.19f, cy + ry * 0.14f)
                quadraticTo(cx, cy - ry * 0.06f, cx + rx * 0.19f, cy + ry * 0.14f)
            }
            drawPath(frown, color = BrainOutline, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
        }
        MascotMood.HYPNOTIZED -> {
            drawOval(
                color = BrainOutline,
                topLeft = Offset(cx - rx * 0.17f, cy - ry * 0.08f),
                size = Size(rx * 0.34f, ry * 0.34f)
            )
            drawOval(
                color = BrainCoral,
                topLeft = Offset(cx - rx * 0.09f, cy + ry * 0.11f),
                size = Size(rx * 0.18f, ry * 0.11f)
            )
        }
    }
}

private fun DrawScope.drawMascotHands(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    mood: MascotMood,
    fillColor: Color,
    outlineWidth: Float
) {
    if (mood == MascotMood.HAPPY || mood == MascotMood.OKAY) {
        // Tiny cheerful hands raised on left & right
        val leftHand = Offset(cx - rx * 1.06f, cy + ry * 0.12f)
        val rightHand = Offset(cx + rx * 1.06f, cy + ry * 0.12f)
        val handR = rx * 0.16f
        drawCircle(color = fillColor, radius = handR, center = leftHand)
        drawCircle(color = BrainOutline, radius = handR, center = leftHand, style = Stroke(outlineWidth))
        drawCircle(color = fillColor, radius = handR, center = rightHand)
        drawCircle(color = BrainOutline, radius = handR, center = rightHand, style = Stroke(outlineWidth))
    } else if (mood == MascotMood.TIRED || mood == MascotMood.WORN_OUT || mood == MascotMood.DESTROYED) {
        // Clasped hands underneath looking sad
        val handY = cy + ry * 0.90f
        val handR = rx * 0.14f
        drawCircle(color = fillColor, radius = handR, center = Offset(cx - handR * 0.7f, handY))
        drawCircle(color = BrainOutline, radius = handR, center = Offset(cx - handR * 0.7f, handY), style = Stroke(outlineWidth))
        drawCircle(color = fillColor, radius = handR, center = Offset(cx + handR * 0.7f, handY))
        drawCircle(color = BrainOutline, radius = handR, center = Offset(cx + handR * 0.7f, handY), style = Stroke(outlineWidth))
    }
}

private fun DrawScope.drawGoldenCrown(
    cx: Float,
    topY: Float,
    crownWidth: Float,
    crownHeight: Float,
    strokeWidth: Float
) {
    val halfW = crownWidth / 2f
    val baseY = topY + crownHeight
    val crownPath = Path().apply {
        moveTo(cx - halfW * 0.82f, baseY)
        lineTo(cx - halfW, topY + crownHeight * 0.25f)
        lineTo(cx - halfW * 0.36f, topY + crownHeight * 0.56f)
        lineTo(cx, topY)
        lineTo(cx + halfW * 0.36f, topY + crownHeight * 0.56f)
        lineTo(cx + halfW, topY + crownHeight * 0.25f)
        lineTo(cx + halfW * 0.82f, baseY)
        close()
    }
    drawPath(
        path = crownPath,
        brush = Brush.verticalGradient(listOf(GoldPrimary, AmberGlow))
    )
    drawPath(
        path = crownPath,
        color = DeepAmberBrown,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/**
 * Thick 12dp progress ring in white 10% with glowing gold/amber arc and bouncing brain mascot inside.
 */
@Composable
fun MascotProgressRing(
    progress: Float,
    mood: MascotMood,
    modifier: Modifier = Modifier,
    size: Dp = 208.dp,
    showCrown: Boolean = false
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animatedSweep by animateFloatAsState(
        targetValue = clamped * 360f,
        animationSpec = tween(durationMillis = 450, easing = EaseInOutSine),
        label = "ring_sweep"
    )
    val isOver = progress >= 1.0f

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 12.dp.toPx()
            val inset = strokePx / 2f + 4.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)

            // Ambient radial halo behind mascot
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isOver) DangerRed else GoldPrimary).copy(alpha = 0.20f),
                        Color.Transparent
                    ),
                    center = Offset(this.size.width / 2f, this.size.height / 2f),
                    radius = this.size.minDimension * 0.52f
                )
            )

            // 10% white ring track
            drawArc(
                color = Color.White.copy(alpha = 0.12f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Gold -> Amber (or Danger Crimson) progress arc
            val arcColors = if (isOver) {
                listOf(DangerRed, DangerCrimson, BrainCoral)
            } else {
                listOf(GoldPrimary, AmberGlow, GoldPrimary)
            }
            drawArc(
                brush = Brush.sweepGradient(arcColors),
                startAngle = -90f,
                sweepAngle = animatedSweep.coerceAtLeast(10f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        BrainMascot(
            mood = mood,
            size = size * 0.64f,
            showCrown = showCrown,
            showHands = true,
            animateBounce = true
        )
    }
}

/**
 * Flickering orange-gold streak flame in a soft rounded frame; grey outline when off.
 */
@Composable
fun StreakFlameBadge(
    isActive: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "flame_flicker")
    val flicker by infiniteTransition.animateFloat(
        initialValue = if (isActive) 0.94f else 1f,
        targetValue = if (isActive) 1.08f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flame_scale"
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isActive) AmberGlow.copy(alpha = 0.16f) else WarmCardSubtle
            )
            .border(
                width = 1.dp,
                color = if (isActive) GoldPrimary.copy(alpha = 0.45f) else GlassStrokeMedium,
                shape = RoundedCornerShape(16.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(size * 0.62f)
                .graphicsLayer(scaleX = flicker, scaleY = flicker)
        ) {
            val w = this.size.width
            val h = this.size.height
            val outerFlame = Path().apply {
                moveTo(w * 0.50f, h * 0.06f)
                cubicTo(w * 0.78f, h * 0.32f, w * 0.92f, h * 0.58f, w * 0.80f, h * 0.80f)
                cubicTo(w * 0.70f, h * 0.96f, w * 0.30f, h * 0.96f, w * 0.20f, h * 0.80f)
                cubicTo(w * 0.08f, h * 0.58f, w * 0.22f, h * 0.36f, w * 0.35f, h * 0.24f)
                cubicTo(w * 0.36f, h * 0.36f, w * 0.44f, h * 0.34f, w * 0.50f, h * 0.06f)
                close()
            }
            if (isActive) {
                drawPath(
                    path = outerFlame,
                    brush = Brush.verticalGradient(listOf(GoldPrimary, AmberGlow, Color(0xFFFF6B00)))
                )
                val innerFlame = Path().apply {
                    moveTo(w * 0.50f, h * 0.44f)
                    cubicTo(w * 0.64f, h * 0.58f, w * 0.66f, h * 0.76f, w * 0.50f, h * 0.84f)
                    cubicTo(w * 0.34f, h * 0.76f, w * 0.36f, h * 0.58f, w * 0.50f, h * 0.44f)
                    close()
                }
                drawPath(path = innerFlame, color = WarmCream)
            } else {
                drawPath(
                    path = outerFlame,
                    color = TextWarmGrey,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

private data class ConfettiPiece(
    val startX: Float,
    val startY: Float,
    val speed: Float,
    val width: Float,
    val height: Float,
    val drift: Float,
    val color: Color,
    val phase: Float
)

/**
 * Animated celebratory confetti overlay for Win states and badge unlocks.
 */
@Composable
fun ConfettiBurstOverlay(
    active: Boolean,
    modifier: Modifier = Modifier
) {
    if (!active) return

    val palette = remember {
        listOf(GoldPrimary, WinGreen, BrainPink, InfoCyan, WarmCream, AmberGlow)
    }
    val pieces = remember {
        List(36) { idx ->
            val seed = (idx * 37 + 13) % 100
            ConfettiPiece(
                startX = ((idx * 29 + 7) % 94 + 3) / 100f,
                startY = -((idx * 17) % 60) / 100f,
                speed = 0.65f + (seed % 45) / 100f,
                width = 6f + (idx % 5) * 2.2f,
                height = 10f + (idx % 4) * 3f,
                drift = ((idx % 7) - 3) * 14f,
                color = palette[idx % palette.size],
                phase = idx * 0.6f
            )
        }
    }

    val infinite = rememberInfiniteTransition(label = "confetti")
    val progress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "confetti_t"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        pieces.forEach { p ->
            val yFrac = (p.startY + progress * p.speed * 1.45f) % 1.15f
            val x = size.width * p.startX + sin(progress * 6.28f + p.phase) * p.drift
            val y = size.height * yFrac
            val angle = (progress * 360f + p.phase * 57f) % 360f
            rotate(degrees = angle, pivot = Offset(x, y)) {
                drawRoundRect(
                    color = p.color.copy(alpha = 0.92f),
                    topLeft = Offset(x - p.width / 2f, y - p.height / 2f),
                    size = Size(p.width, p.height),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }
        }
    }
}

/**
 * In-app high-fidelity preview of Small & Medium Android Home-Screen Widgets with scene gradients.
 */
@Composable
fun HomeWidgetPreviewPair(
    todayCount: Int,
    dailyGoal: Int,
    streak: Int,
    scene: MoodScene,
    modifier: Modifier = Modifier
) {
    val leftCount = max(0, dailyGoal - todayCount)
    val isOver = todayCount >= dailyGoal && dailyGoal > 0
    val ratio = if (dailyGoal > 0) todayCount.toFloat() / dailyGoal.toFloat() else 0f
    val estimatedMinutes = (todayCount * 12) / 60
    val mood = mascotMoodFor(ratio, estimatedMinutes)
    val statusLine = if (isOver) "${todayCount - dailyGoal} over $dailyGoal 😴" else "$leftCount left of $dailyGoal"

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Small 2x2 Widget Card
        Box(
            modifier = Modifier
                .weight(0.95f)
                .height(146.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(scene.verticalBrush())
                .border(1.dp, GlassStrokeMedium, RoundedCornerShape(24.dp))
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Small",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmCream
                    )
                    BrainMascot(mood = mood, size = 38.dp, showHands = false, animateBounce = false)
                }
                Column {
                    Text(
                        text = "$todayCount",
                        style = ScrolyTextStyles.tabularNumberLarge.copy(fontSize = 34.sp, lineHeight = 36.sp),
                        color = TextPureWhite
                    )
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextWarmWhite.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
            }
        }

        // Medium 4x2 Widget Card
        Box(
            modifier = Modifier
                .weight(1.35f)
                .height(146.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(scene.verticalBrush())
                .border(1.dp, GlassStrokeMedium, RoundedCornerShape(24.dp))
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Medium • 🔥 $streak",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "$todayCount",
                        style = ScrolyTextStyles.heroCounter.copy(fontSize = 40.sp, lineHeight = 42.sp),
                        color = TextPureWhite
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextWarmWhite.copy(alpha = 0.90f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                BrainMascot(
                    mood = mood,
                    size = 76.dp,
                    showCrown = !isOver && streak > 0,
                    showHands = true,
                    animateBounce = false
                )
            }
        }
    }
}
