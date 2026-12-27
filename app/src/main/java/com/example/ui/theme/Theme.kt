package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkCockpitColorScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = CockpitObsidian,
    primaryContainer = Color(0xFF0E3A4D),
    onPrimaryContainer = Color(0xFFC2F3FF),
    secondary = AlertSpeedAzure,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF172C4D),
    onSecondaryContainer = Color(0xFFD6E4FF),
    tertiary = AlertNoStopAmber,
    onTertiary = CockpitObsidian,
    error = SpeedDangerRed,
    onError = Color.White,
    errorContainer = Color(0xFF5F1414),
    onErrorContainer = Color(0xFFFFDAD6),
    background = CockpitObsidian,
    onBackground = DarkOnSurface,
    surface = CockpitSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = CockpitSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = CockpitBorder
)

private val LightCockpitColorScheme = lightColorScheme(
    primary = NavRouteBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E6FF),
    onPrimaryContainer = Color(0xFF0B2A5B),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF082F49),
    tertiary = AlertNoStopAmber,
    onTertiary = Color.White,
    error = AlertCameraRed,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = Color(0xFFCBD5E1)
)

val CockpitShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MapCanhBaoTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkCockpitColorScheme else LightCockpitColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = CockpitShapes,
        content = content
    )
}
