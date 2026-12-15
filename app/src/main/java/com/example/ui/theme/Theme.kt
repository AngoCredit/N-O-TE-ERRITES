package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val TabletopColorScheme = darkColorScheme(
    primary = BrassGold,
    onPrimary = WoodDark,
    primaryContainer = FeltEmerald,
    onPrimaryContainer = CreamText,
    secondary = FeltEmeraldLight,
    onSecondary = CreamText,
    secondaryContainer = WoodElevated,
    onSecondaryContainer = CreamText,
    tertiary = YellowPrimary,
    onTertiary = WoodDark,
    background = WoodDark,
    onBackground = CreamText,
    surface = WoodSurface,
    onSurface = CreamText,
    surfaceVariant = WoodCard,
    onSurfaceVariant = MutedTanText,
    outline = BoardBorder,
    error = RedPrimary,
    onError = Color.White
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun NaoTeErritesTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TabletopColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
