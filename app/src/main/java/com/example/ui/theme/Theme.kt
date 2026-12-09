package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class MoodScene(val label: String, val stops: List<Color>) {
    NIGHT("Night", SceneNightStops),
    MORNING("Morning", SceneMorningStops),
    WIN("Win", SceneWinStops),
    LOSING("Losing", SceneLosingStops);

    fun verticalBrush(): Brush = Brush.verticalGradient(stops)
}

@Immutable
data class ScrolyExtendedColors(
    val cardSurface: Color,
    val cardElevated: Color,
    val cardSubtle: Color,
    val cardBorder: Color,
    val cardBorderStrong: Color,
    val navBarBackground: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val gold: Color,
    val amber: Color,
    val cream: Color,
    val onGold: Color,
    val deepAmberBrown: Color,
    val brainPink: Color,
    val brainOutline: Color,
    val success: Color,
    val successChipBg: Color,
    val warning: Color,
    val danger: Color,
    val dangerMaroon: Color,
    val infoBlue: Color,
    // Compat aliases
    val cardBright: Color,
    val coralGlow: Color,
    val depleted: Color
)

private val WarmDarkExtendedColors = ScrolyExtendedColors(
    cardSurface = WarmCardSurface,
    cardElevated = WarmCardElevated,
    cardSubtle = WarmCardSubtle,
    cardBorder = GlassStrokeSoft,
    cardBorderStrong = GlassStrokeStrong,
    navBarBackground = NavBarWarmBg,
    textPrimary = TextWarmWhite,
    textSecondary = TextSecondaryWarm,
    textMuted = TextWarmGrey,
    gold = GoldPrimary,
    amber = AmberGlow,
    cream = WarmCream,
    onGold = OnGoldDark,
    deepAmberBrown = DeepAmberBrown,
    brainPink = BrainPink,
    brainOutline = BrainOutline,
    success = WinGreen,
    successChipBg = WinGreenChipBg,
    warning = AmberGlow,
    danger = DangerCrimson,
    dangerMaroon = DangerMaroon,
    infoBlue = InfoBlue,
    cardBright = WarmCardElevated,
    coralGlow = AmberGlow,
    depleted = TextBrownMuted
)

val LocalScrolyColors = staticCompositionLocalOf { WarmDarkExtendedColors }

private val WarmObsidianColorScheme = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = OnGoldDark,
    primaryContainer = DeepEspresso,
    onPrimaryContainer = WarmCream,
    secondary = AmberGlow,
    onSecondary = OnGoldDark,
    secondaryContainer = Color(0xFF3A280A),
    onSecondaryContainer = WarmCreamSoft,
    tertiary = BrainPink,
    onTertiary = BrainOutline,
    tertiaryContainer = Color(0xFF3E1924),
    onTertiaryContainer = Color(0xFFFFD9E5),
    background = WarmObsidianBg,
    onBackground = TextWarmWhite,
    surface = WarmCardSurface,
    onSurface = TextWarmWhite,
    surfaceVariant = WarmCardElevated,
    onSurfaceVariant = TextWarmGrey,
    outline = GlassStrokeStrong,
    outlineVariant = GlassStrokeSoft,
    error = DangerRed,
    onError = TextPureWhite,
    errorContainer = DangerMaroon,
    onErrorContainer = TextPureWhite
)

object ScrolyTheme {
    val colors: ScrolyExtendedColors
        @Composable
        get() = LocalScrolyColors.current
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalScrolyColors provides WarmDarkExtendedColors) {
        MaterialTheme(
            colorScheme = WarmObsidianColorScheme,
            typography = Typography,
            shapes = ScrolyShapes,
            content = content
        )
    }
}
