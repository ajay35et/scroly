package com.example.ui.components

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R

@RawRes
private fun animatedBrainRawRes(level: Int): Int = when (level) {
    1 -> R.raw.brain_state_1
    2 -> R.raw.brain_state_2
    3 -> R.raw.brain_state_3
    4 -> R.raw.brain_state_4
    else -> R.raw.brain_state_5
}

@DrawableRes
private fun stillBrainDrawableRes(level: Int): Int = when (level) {
    1 -> R.drawable.brain_still_1
    2 -> R.drawable.brain_still_2
    3 -> R.drawable.brain_still_3
    4 -> R.drawable.brain_still_4
    else -> R.drawable.brain_still_5
}

@Composable
fun AnimatedBrain(
    level: Int,
    modifier: Modifier = Modifier,
    size: Dp = 136.dp,
    minAnimatedSize: Dp = 96.dp
) {
    val clampedLevel = level.coerceIn(1, 5)
    val stillRes = stillBrainDrawableRes(clampedLevel)
    val shouldAnimate = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && size >= minAnimatedSize
    var decodeFailed by remember(clampedLevel) { mutableStateOf(false) }

    if (shouldAnimate && !decodeFailed) {
        val rawRes = animatedBrainRawRes(clampedLevel)
        key(clampedLevel) {
            AndroidView(
                modifier = modifier.size(size),
                factory = { context ->
                    ImageView(context).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        contentDescription = "Brain mascot state $clampedLevel"
                        try {
                            val source = ImageDecoder.createSource(context.resources, rawRes)
                            val drawable = ImageDecoder.decodeDrawable(source)
                            setImageDrawable(drawable)
                            if (drawable is AnimatedImageDrawable) {
                                drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                                drawable.start()
                            }
                        } catch (_: Throwable) {
                            decodeFailed = true
                            setImageResource(stillRes)
                        }
                    }
                },
                onRelease = { view ->
                    (view.drawable as? AnimatedImageDrawable)?.stop()
                    view.setImageDrawable(null)
                }
            )
        }
    } else {
        Image(
            painter = painterResource(id = stillRes),
            contentDescription = "Brain mascot state $clampedLevel",
            modifier = modifier.size(size),
            contentScale = ContentScale.Fit
        )
    }
}
