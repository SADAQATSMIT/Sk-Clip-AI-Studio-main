package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SkStudioDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = VoidBlack,
    primaryContainer = ColorTokens.PrimaryContainer,
    onPrimaryContainer = TextPrimary,
    secondary = ElectricPurple,
    onSecondary = TextPrimary,
    secondaryContainer = ColorTokens.SecondaryContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = RoyalBlue,
    onTertiary = TextPrimary,
    tertiaryContainer = ColorTokens.TertiaryContainer,
    onTertiaryContainer = TextPrimary,
    background = DeepNavy,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavySurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = DeepNavy,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavySurfaceElevated,
    surfaceContainerHighest = NavySurfaceHighest,
    outline = NavyBorder,
    outlineVariant = NavyBorderGlow,
    error = StatusError,
    onError = TextPrimary
)

private object ColorTokens {
    val PrimaryContainer = androidx.compose.ui.graphics.Color(0xFF0A2E47)
    val SecondaryContainer = androidx.compose.ui.graphics.Color(0xFF2B1B59)
    val TertiaryContainer = androidx.compose.ui.graphics.Color(0xFF172C5C)
}

private val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SkClipStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SkStudioDarkColorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
