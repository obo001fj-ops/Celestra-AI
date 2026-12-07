package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val CelestraLightBlueColorScheme = lightColorScheme(
    primary = CelestraCyan,
    onPrimary = Color.White,
    primaryContainer = CelestraSurfaceElevated,
    onPrimaryContainer = CelestraTextPrimary,
    secondary = CelestraEmerald,
    onSecondary = Color.White,
    secondaryContainer = CelestraEmeraldDark,
    onSecondaryContainer = CelestraEmerald,
    tertiary = CelestraViolet,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEDE4FF),
    onTertiaryContainer = CelestraViolet,
    background = CelestraBg,
    onBackground = CelestraTextPrimary,
    surface = CelestraSurface,
    onSurface = CelestraTextPrimary,
    surfaceVariant = CelestraSurfaceVariant,
    onSurfaceVariant = CelestraTextSecondary,
    outline = CelestraBorder,
    outlineVariant = CelestraBorderActive,
    error = CelestraRose,
    onError = Color.White
)

@Composable
fun CelestraTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CelestraLightBlueColorScheme,
        typography = Typography,
        content = content
    )
}
