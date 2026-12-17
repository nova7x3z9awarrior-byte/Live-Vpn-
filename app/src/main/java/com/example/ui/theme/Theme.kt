package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class PulseGateSemanticColors(
    val connectedBg: Color,
    val onConnected: Color,
    val connectedSubtleBg: Color,
    val connectingBg: Color,
    val onConnecting: Color,
    val connectingSubtleBg: Color,
    val disconnectedBg: Color,
    val errorBg: Color,
    val errorSubtleBg: Color,
    val onErrorBanner: Color,
    val cardBorder: Color,
    val subtleSurface: Color
)

private val DarkSemanticColors = PulseGateSemanticColors(
    connectedBg = Emerald600,
    onConnected = PureWhite,
    connectedSubtleBg = Emerald950,
    connectingBg = Amber600,
    onConnecting = PureWhite,
    connectingSubtleBg = Amber950,
    disconnectedBg = Slate800,
    errorBg = Crimson600,
    errorSubtleBg = Crimson950,
    onErrorBanner = PureWhite,
    cardBorder = Slate700,
    subtleSurface = Slate800
)

private val LightSemanticColors = PulseGateSemanticColors(
    connectedBg = Emerald600,
    onConnected = PureWhite,
    connectedSubtleBg = Emerald100,
    connectingBg = Amber600,
    onConnecting = PureWhite,
    connectingSubtleBg = Amber100,
    disconnectedBg = Slate200,
    errorBg = Crimson600,
    errorSubtleBg = Crimson100,
    onErrorBanner = PureWhite,
    cardBorder = Slate200,
    subtleSurface = Slate100
)

val LocalPulseGateColors = staticCompositionLocalOf { DarkSemanticColors }

private val DarkColorScheme = darkColorScheme(
    primary = Cobalt500,
    onPrimary = PureWhite,
    primaryContainer = Cobalt900,
    onPrimaryContainer = Cobalt100,
    secondary = Emerald500,
    onSecondary = PureWhite,
    secondaryContainer = Emerald950,
    onSecondaryContainer = Emerald100,
    tertiary = Amber500,
    onTertiary = PureWhite,
    background = Slate950,
    onBackground = Slate50,
    surface = Slate900,
    onSurface = Slate50,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate300,
    outline = Slate700,
    outlineVariant = Slate700,
    error = Crimson600,
    onError = PureWhite,
    errorContainer = Crimson950,
    onErrorContainer = Crimson100
)

private val LightColorScheme = lightColorScheme(
    primary = Cobalt600,
    onPrimary = PureWhite,
    primaryContainer = Cobalt100,
    onPrimaryContainer = Cobalt900,
    secondary = Emerald600,
    onSecondary = PureWhite,
    secondaryContainer = Emerald100,
    onSecondaryContainer = Emerald950,
    tertiary = Amber600,
    onTertiary = PureWhite,
    background = Slate100,
    onBackground = Slate950,
    surface = PureWhite,
    onSurface = Slate950,
    surfaceVariant = Slate200,
    onSurfaceVariant = Slate600,
    outline = Slate200,
    outlineVariant = Slate200,
    error = Crimson600,
    onError = PureWhite,
    errorContainer = Crimson100,
    onErrorContainer = Crimson950
)

private val PulseGateShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun PulseGateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalPulseGateColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PulseGateTypography,
            shapes = PulseGateShapes,
            content = content
        )
    }
}
