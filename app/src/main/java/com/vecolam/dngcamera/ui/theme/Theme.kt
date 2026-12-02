package com.vecolam.dngcamera.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = RawAmber,
    onPrimary = Color.Black,
    secondary = RawTextSecondary,
    onSecondary = Color.Black,
    tertiary = RawAmberGlow,
    background = RawDarkBackground,
    onBackground = RawTextPrimary,
    surface = RawSurfaceDark,
    onSurface = RawTextPrimary,
    surfaceVariant = RawSurfaceVariant,
    onSurfaceVariant = RawTextSecondary,
    outline = RawBorder
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    // Camera interface is always framed in a deep, distraction-free pro dark theme
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = androidx.compose.material3.Typography(),
        content = content
    )
}
