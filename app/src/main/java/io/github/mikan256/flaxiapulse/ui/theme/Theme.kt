package io.github.mikan256.flaxiapulse.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = FlaxiaGreen,
    onPrimary = Color.White,
    primaryContainer = FlaxiaGreenSoft,
    onPrimaryContainer = FlaxiaGreenDark,
    inversePrimary = FlaxiaGreenOnDark,
    secondary = FlaxiaGreenAccent,
    onSecondary = Color.White,
    secondaryContainer = FlaxiaGreenSoft,
    onSecondaryContainer = LightTextPrimary,
    tertiary = FlaxiaGreenDark,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = FlaxiaGreenSoft,
    onSurfaceVariant = LightTextSecondary,
    surfaceTint = FlaxiaGreen,
    surfaceDim = LightSurfaceDim,
    surfaceBright = LightSurfaceBright,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    inverseSurface = LightTextPrimary,
    inverseOnSurface = Color.White,
    error = ErrorLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    scrim = Color.Black,
)

private val DarkColors = darkColorScheme(
    primary = FlaxiaGreen,
    onPrimary = Color.White,
    primaryContainer = FlaxiaGreenDark,
    onPrimaryContainer = FlaxiaGreenSoft,
    inversePrimary = FlaxiaGreenDark,
    secondary = FlaxiaGreenAccent,
    onSecondary = Color.Black,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = FlaxiaGreenOnDark,
    onTertiary = Color.Black,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceTint = FlaxiaGreen,
    surfaceDim = DarkSurfaceDim,
    surfaceBright = DarkSurfaceBright,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    inverseSurface = DarkTextPrimary,
    inverseOnSurface = DarkBackground,
    error = ErrorDark,
    onError = Color.White,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    scrim = Color.Black,
)

@Composable
fun FlaxiaPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = FlaxiaTypography,
        content = content,
    )
}
