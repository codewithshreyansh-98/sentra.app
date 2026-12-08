package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SentraDarkColorScheme = darkColorScheme(
    primary = SentraElectricBlue,
    onPrimary = SentraTextPrimary,
    primaryContainer = SentraCardBgElevated,
    onPrimaryContainer = SentraBrightCyan,
    secondary = SentraBrightCyan,
    onSecondary = SentraBgPrimary,
    secondaryContainer = SentraBgSecondary,
    onSecondaryContainer = SentraTextPrimary,
    tertiary = SentraSuccessGreen,
    onTertiary = SentraBgPrimary,
    error = SentraEmergencyRed,
    onError = SentraTextPrimary,
    errorContainer = SentraEmergencyRedDeep,
    onErrorContainer = SentraTextPrimary,
    background = SentraBgPrimary,
    onBackground = SentraTextPrimary,
    surface = SentraBgSecondary,
    onSurface = SentraTextPrimary,
    surfaceVariant = SentraCardBg,
    onSurfaceVariant = SentraTextSecondary,
    outline = SentraBorderSubtle,
    outlineVariant = SentraBorderSubtle.copy(alpha = 0.5f)
)

val SentraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SentraTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SentraDarkColorScheme,
        typography = SentraTypography,
        shapes = SentraShapes,
        content = content
    )
}
