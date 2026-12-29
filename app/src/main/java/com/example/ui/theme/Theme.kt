package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DivulgeDarkColorScheme = darkColorScheme(
    primary = CoralSignal,
    onPrimary = Color(0xFF1A0804),
    primaryContainer = CoralContainerDark,
    onPrimaryContainer = CoralTextDark,
    secondary = SageAccentDark,
    onSecondary = Color(0xFF0A241E),
    secondaryContainer = SageContainerDark,
    onSecondaryContainer = Color(0xFFC5ECE3),
    tertiary = AmberWarm,
    onTertiary = Color(0xFF281800),
    background = ObsidianBg,
    onBackground = ParchmentText,
    surface = ObsidianSurface,
    onSurface = ParchmentText,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = ParchmentMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF33332E),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = ErrorDark,
    onError = Color(0xFF3D0000),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD6)
)

private val DivulgeLightColorScheme = lightColorScheme(
    primary = CoralDeep,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = CoralContainerLight,
    onPrimaryContainer = CoralTextLight,
    secondary = SageAccentLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = SageContainerLight,
    onSecondaryContainer = Color(0xFF0E332B),
    tertiary = Color(0xFF8C5B17),
    onTertiary = Color(0xFFFFFFFF),
    background = PaperBg,
    onBackground = InkText,
    surface = PaperSurface,
    onSurface = InkText,
    surfaceVariant = PaperSurfaceElevated,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = Color(0xFFFBF8F2),
    surfaceContainer = PaperSurfaceElevated,
    surfaceContainerHigh = PaperSurfaceHighest,
    surfaceContainerHighest = Color(0xFFDDD7CA),
    outline = PaperOutline,
    outlineVariant = PaperOutlineVariant,
    error = ErrorLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF410E0B)
)

val DivulgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun DivulgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DivulgeDarkColorScheme else DivulgeLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = DivulgeTypography,
        shapes = DivulgeShapes,
        content = content
    )
}
