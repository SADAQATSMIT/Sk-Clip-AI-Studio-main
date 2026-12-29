package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Brand & Neon Accent Palette for SK Clip AI Studio
val VoidBlack = Color(0xFF03060E)
val DeepNavy = Color(0xFF060A18)
val NavySurface = Color(0xFF0B1226)
val NavySurfaceElevated = Color(0xFF121C38)
val NavySurfaceHighest = Color(0xFF1A274A)
val NavyBorder = Color(0xFF23355E)
val NavyBorderGlow = Color(0xFF2E4B80)

val ElectricCyan = Color(0xFF00E5FF)
val CyanMuted = Color(0xFF0099B8)
val RoyalBlue = Color(0xFF3B82F6)
val ElectricPurple = Color(0xFF8B5CF6)
val DeepPurple = Color(0xFF6D28D9)
val NeonViolet = Color(0xFFA855F7)

val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFFCBD5E1)
val TextMuted = Color(0xFF8CA0C2)

val StatusSuccess = Color(0xFF10B981)
val StatusWarning = Color(0xFFF59E0B)
val StatusError = Color(0xFFEF4444)

object StudioBrushes {
    val brandGradient = Brush.linearGradient(
        colors = listOf(ElectricCyan, RoyalBlue, ElectricPurple)
    )
    val accentCyanBlue = Brush.horizontalGradient(
        colors = listOf(ElectricCyan, RoyalBlue)
    )
    val accentPurpleCyan = Brush.horizontalGradient(
        colors = listOf(ElectricPurple, ElectricCyan)
    )
    val surfaceBackground = Brush.verticalGradient(
        colors = listOf(DeepNavy, VoidBlack)
    )
    val cardBorderGlow = Brush.linearGradient(
        colors = listOf(
            ElectricCyan.copy(alpha = 0.55f),
            ElectricPurple.copy(alpha = 0.40f),
            RoyalBlue.copy(alpha = 0.35f)
        )
    )
    val cardGlassFill = Brush.verticalGradient(
        colors = listOf(
            NavySurfaceElevated.copy(alpha = 0.90f),
            NavySurface.copy(alpha = 0.95f)
        )
    )
    val premiumBannerGradient = Brush.linearGradient(
        colors = listOf(
            DeepPurple.copy(alpha = 0.85f),
            Color(0xFF1E3A8A).copy(alpha = 0.90f),
            Color(0xFF0E7490).copy(alpha = 0.85f)
        )
    )
}
