package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = TealLight,
    onPrimary = Color.White,
    primaryContainer = TealBubbleDark,
    onPrimaryContainer = Color(0xFFD9FDD3),
    secondary = SoftCoral,
    onSecondary = Color.White,
    secondaryContainer = SoftCoralDarkContainer,
    onSecondaryContainer = Color(0xFFFFDADA),
    tertiary = AccentAmber,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = MutedGrayDark,
    outline = MutedGrayDark
)

private val LightColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealBubbleLight,
    onPrimaryContainer = TealDark,
    secondary = SoftCoral,
    onSecondary = Color.White,
    secondaryContainer = SoftCoralContainer,
    onSecondaryContainer = Color(0xFF7A1C1C),
    tertiary = AccentAmber,
    background = CreamBackground,
    onBackground = LightOnSurface,
    surface = Color.White,
    onSurface = LightOnSurface,
    surfaceVariant = Color(0xFFE9F0ED),
    onSurfaceVariant = MutedGray,
    outline = MutedGray
)

@Composable
fun MeraSukoonTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
