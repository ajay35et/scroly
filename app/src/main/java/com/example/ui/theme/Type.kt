package com.example.ui.theme

import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

private val isUnderTest: Boolean = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

/**
 * Chunky, friendly geometric grotesque (Bricolage Grotesque — Cabinet Grotesk aesthetic)
 */
val GroteskFontFamily: FontFamily = if (isUnderTest) {
    FontFamily.SansSerif
} else {
    FontFamily(
        Font(R.font.bricolage_grotesque, FontWeight.Normal),
        Font(R.font.bricolage_grotesque, FontWeight.Medium),
        Font(R.font.bricolage_grotesque, FontWeight.SemiBold),
        Font(R.font.bricolage_grotesque, FontWeight.Bold),
        Font(R.font.bricolage_grotesque, FontWeight.ExtraBold),
        Font(R.font.bricolage_grotesque, FontWeight.Black)
    )
}

/**
 * Clean humanist body font for descriptions and permission explainers (Instrument Sans)
 */
val InstrumentFontFamily: FontFamily = if (isUnderTest) {
    FontFamily.SansSerif
} else {
    FontFamily(
        Font(R.font.instrument_sans, FontWeight.Normal),
        Font(R.font.instrument_sans, FontWeight.Medium),
        Font(R.font.instrument_sans, FontWeight.SemiBold),
        Font(R.font.instrument_sans, FontWeight.Bold)
    )
}

/**
 * Condensed impact poster font for roast cards & victory share cards (Anton)
 */
val PosterFontFamily: FontFamily = if (isUnderTest) {
    FontFamily.SansSerif
} else {
    FontFamily(
        Font(R.font.anton, FontWeight.Normal),
        Font(R.font.anton, FontWeight.Bold)
    )
}

/**
 * Handwritten sticker/caption accent (Caveat)
 */
val HandwrittenFontFamily: FontFamily = if (isUnderTest) {
    FontFamily.Cursive
} else {
    FontFamily(
        Font(R.font.caveat, FontWeight.Normal),
        Font(R.font.caveat, FontWeight.Bold)
    )
}

/**
 * Tabular numeric font so reel counters never jitter (Roboto Medium + tnum)
 */
val TabularNumberFontFamily: FontFamily = if (isUnderTest) {
    FontFamily.Monospace
} else {
    FontFamily(
        Font(R.font.roboto, FontWeight.Medium),
        Font(R.font.roboto, FontWeight.Bold)
    )
}

/**
 * Cut-down Roboto Medium digits-only font for the floating overlay bubble counter
 */
val RobotoMediumNumbersFontFamily: FontFamily = if (isUnderTest) {
    FontFamily.Monospace
} else {
    FontFamily(
        Font(R.font.roboto_medium_numbers, FontWeight.Medium)
    )
}

// Compatibility aliases
val OutfitFontFamily = GroteskFontFamily
val PlusJakartaSansFontFamily = InstrumentFontFamily

object ScrolyTextStyles {
    val heroCounter = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 56.sp,
        lineHeight = 58.sp,
        letterSpacing = (-1.8).sp,
        fontFeatureSettings = "tnum"
    )

    val tabularNumberLarge = TextStyle(
        fontFamily = TabularNumberFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        fontFeatureSettings = "tnum"
    )

    val tabularNumberMedium = TextStyle(
        fontFamily = TabularNumberFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 22.sp,
        fontFeatureSettings = "tnum"
    )

    val overlayCounter = TextStyle(
        fontFamily = RobotoMediumNumbersFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum"
    )

    val posterHeadline = TextStyle(
        fontFamily = PosterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 36.sp,
        lineHeight = 38.sp,
        letterSpacing = 0.6.sp
    )

    val handwrittenNote = TextStyle(
        fontFamily = HandwrittenFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 22.sp
    )
}

val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 48.sp,
        lineHeight = 52.sp,
        letterSpacing = (-1.4).sp,
        fontFeatureSettings = "tnum"
    ),
    displayMedium = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-1.0).sp,
        fontFeatureSettings = "tnum"
    ),
    displaySmall = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InstrumentFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InstrumentFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InstrumentFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = GroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp
    )
)
