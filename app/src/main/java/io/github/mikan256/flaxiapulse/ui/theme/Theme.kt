package io.github.mikan256.flaxiapulse.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = FlaxiaGreenDark,
    onPrimary = Color.White,
    primaryContainer = FlaxiaGreenSoft,
    onPrimaryContainer = FlaxiaGreenInk,
    inversePrimary = FlaxiaGreenOnDark,
    secondary = FlaxiaGreen,
    onSecondary = Color.White,
    secondaryContainer = FlaxiaGreenSoft,
    onSecondaryContainer = FlaxiaGreenInk,
    tertiary = FlaxiaGreenDark,
    onTertiary = Color.White,
    tertiaryContainer = FlaxiaGreenSoft,
    onTertiaryContainer = FlaxiaGreenInk,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceContainerLow,
    onSurfaceVariant = LightTextMuted,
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
    primary = FlaxiaGreenOnDark,
    onPrimary = Color(0xFF05230F),
    primaryContainer = FlaxiaGreenSoftDark,
    onPrimaryContainer = Color(0xFFB8F5C8),
    inversePrimary = FlaxiaGreenDark,
    secondary = Color(0xFF86EFAC),
    onSecondary = Color(0xFF05230F),
    secondaryContainer = Color(0xFF1C2E23),
    onSecondaryContainer = Color(0xFFD9FBE3),
    tertiary = Color(0xFF86EFAC),
    onTertiary = Color(0xFF05230F),
    tertiaryContainer = Color(0xFF1C2E23),
    onTertiaryContainer = Color(0xFFD9FBE3),
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextMuted,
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
    onError = Color(0xFF2B0909),
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    scrim = Color.Black,
)

private val FlaxiaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FlaxiaPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = FlaxiaTypography,
        shapes = FlaxiaShapes,
        content = content,
    )
}
