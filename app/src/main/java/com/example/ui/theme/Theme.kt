package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class ScrolyExtendedColors(
    val coralGlow: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val depleted: Color,
    val cardBorder: Color,
    val cardElevated: Color,
    val cardBright: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val navBarBackground: Color,
    val isDark: Boolean
)

private val DarkExtendedColors = ScrolyExtendedColors(
    coralGlow = CoralPrimaryGlow,
    success = EmeraldSuccess,
    warning = WarningAmber,
    danger = DangerRed,
    depleted = DepletedSlate,
    cardBorder = ObsidianBorder,
    cardElevated = ObsidianSurfaceElevated,
    cardBright = ObsidianSurfaceBright,
    textSecondary = TextSecondaryDark,
    textMuted = TextMutedDark,
    navBarBackground = Color(0xFF11121A),
    isDark = true
)

private val LightExtendedColors = ScrolyExtendedColors(
    coralGlow = CoralPrimaryGlow,
    success = Color(0xFF059669),
    warning = AmberLightTertiary,
    danger = Color(0xFFE11D48),
    depleted = Color(0xFF64748B),
    cardBorder = CleanLightBorder,
    cardElevated = CleanLightSurfaceElevated,
    cardBright = Color(0xFFE3E6F2),
    textSecondary = TextSecondaryLight,
    textMuted = TextMutedLight,
    navBarBackground = CleanLightSurface,
    isDark = false
)

val LocalScrolyColors = staticCompositionLocalOf { DarkExtendedColors }

object ScrolyTheme {
    val colors: ScrolyExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalScrolyColors.current
}

private val DarkColorScheme = darkColorScheme(
    primary = CoralPrimary,
    onPrimary = Color.White,
    primaryContainer = CoralContainer,
    onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = CyanSecondary,
    onSecondary = Color(0xFF042220),
    secondaryContainer = CyanContainer,
    onSecondaryContainer = Color(0xFFB4F6F0),
    tertiary = AmberTertiary,
    onTertiary = Color(0xFF2B1900),
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = Color(0xFFFFE5BD),
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF202230),
    error = DangerRed,
    onError = Color.White,
    errorContainer = Color(0xFF3A1219),
    onErrorContainer = Color(0xFFFFDAD9)
)

private val LightColorScheme = lightColorScheme(
    primary = CoralLightPrimary,
    onPrimary = Color.White,
    primaryContainer = CoralLightContainer,
    onPrimaryContainer = Color(0xFF5A0B24),
    secondary = CyanLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF042F2E),
    tertiary = AmberLightTertiary,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF451A03),
    background = CleanLightBg,
    onBackground = TextPrimaryLight,
    surface = CleanLightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = CleanLightSurfaceElevated,
    onSurfaceVariant = TextSecondaryLight,
    outline = CleanLightBorder,
    outlineVariant = Color(0xFFEAECEF),
    error = Color(0xFFE11D48),
    onError = Color.White
)

/**
 * Centralized BrainPal-inspired visual theme for Scroly.
 * Defaults to the signature deep obsidian dark canvas with coral-pink & teal accents.
 */
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalScrolyColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = ScrolyShapes,
            content = content
        )
    }
}
