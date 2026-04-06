package com.X.tracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val CtPulseColors = darkColorScheme(
    primary = BluePulse,
    secondary = VioletSignal,
    tertiary = TealAccent,
    background = Ink900,
    surface = Ink800,
    surfaceVariant = SurfacePanel,
    onPrimary = TextPrimary,
    onSecondary = TextPrimary,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
)

@Composable
fun CtPulseTheme(
    useDarkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CtPulseColors,
        typography = Typography,
        content = content,
    )
}
