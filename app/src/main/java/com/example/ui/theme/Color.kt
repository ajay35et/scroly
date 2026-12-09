package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// =========================================================================
// BRAINPAL-INSPIRED OBSIDIAN DARK + VIBRANT CORAL-PINK & TEAL PALETTE
// =========================================================================

// Dark Canvas & Modular Elevated Surfaces
val ObsidianBg = Color(0xFF0B0B10)              // Deep OLED obsidian canvas
val ObsidianSurface = Color(0xFF14151E)         // Primary modular card surface
val ObsidianSurfaceElevated = Color(0xFF1C1E2B) // Nested tiles, pills, segmented controls
val ObsidianSurfaceBright = Color(0xFF252839)   // Interactive hover / selected containers
val ObsidianBorder = Color(0xFF2A2D3E)          // Crisp 1dp hairline card stroke

// Signature Accents (Coral-Pink vitality, Electric Teal focus, Warm Gold streaks)
val CoralPrimary = Color(0xFFFF4D79)            // Vibrant coral-pink CTA & active state
val CoralPrimaryGlow = Color(0xFFFF7A59)        // Warm peach-coral gradient partner
val CoralContainer = Color(0xFF341524)          // Tinted coral pill / icon backdrop
val CyanSecondary = Color(0xFF2ED3C6)           // Electric teal-cyan for focus & trends
val CyanContainer = Color(0xFF112C2D)           // Tinted cyan pill backdrop
val AmberTertiary = Color(0xFFFFB547)           // Warm amber-gold for streaks & milestones
val AmberContainer = Color(0xFF332512)          // Tinted amber pill backdrop

// Semantic Status Tokens
val EmeraldSuccess = Color(0xFF34D399)          // Healthy / Fresh / Granted
val WarningAmber = Color(0xFFFFB547)            // Moderate fatigue / Caution
val DangerRed = Color(0xFFFF4757)               // Limit breached / Critical / Error
val DepletedSlate = Color(0xFF7A819A)           // Low-energy / Overloaded neutral

// Dark Typography Hierarchy
val TextPrimaryDark = Color(0xFFF6F7FB)         // High-contrast crisp white
val TextSecondaryDark = Color(0xFF9EA5BC)       // Cool readable slate
val TextMutedDark = Color(0xFF6A7189)           // Subtle metadata & captions

// Cohesive Light Palette (when light mode is explicitly requested)
val CleanLightBg = Color(0xFFF5F6FA)
val CleanLightSurface = Color(0xFFFFFFFF)
val CleanLightSurfaceElevated = Color(0xFFECEEF6)
val CleanLightBorder = Color(0xFFDFE3F0)
val CoralLightPrimary = Color(0xFFE93B68)
val CoralLightContainer = Color(0xFFFFE4EC)
val CyanLightSecondary = Color(0xFF0D9488)
val AmberLightTertiary = Color(0xFFD97706)
val TextPrimaryLight = Color(0xFF121420)
val TextSecondaryLight = Color(0xFF5A6178)
val TextMutedLight = Color(0xFF838BA3)

// Preserved Semantic / Brand Color Tokens (harmonized for high contrast)
val InstagramColor = Color(0xFFFF3E7F)
val YoutubeColor = Color(0xFFFF453A)
val FacebookColor = Color(0xFF3B82F6)
val StreakColor = AmberTertiary
val GoalColor = EmeraldSuccess
val TotalColor = CoralPrimary
