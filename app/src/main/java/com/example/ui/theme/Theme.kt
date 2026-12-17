package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NtRecapLightColorScheme = lightColorScheme(
    primary = SoftBlue,
    onPrimary = PureWhite,
    primaryContainer = LightBlue,
    onPrimaryContainer = DarkNavy,
    secondary = SoftBlueDark,
    onSecondary = PureWhite,
    secondaryContainer = SoftSkyBlue,
    onSecondaryContainer = DarkNavy,
    tertiary = SoftGreenText,
    onTertiary = PureWhite,
    tertiaryContainer = SoftGreenBg,
    onTertiaryContainer = SoftGreenText,
    background = PureWhite,
    onBackground = DarkNavy,
    surface = PureWhite,
    onSurface = DarkNavy,
    surfaceVariant = SoftSkyBlue,
    onSurfaceVariant = MutedGray,
    surfaceContainerLow = PendingBgGray,
    surfaceContainer = SoftSkyBlue,
    surfaceContainerHigh = LightBlue,
    outline = CardBorderBlue,
    outlineVariant = LightBorderGray,
    error = SoftRed,
    onError = PureWhite,
    errorContainer = SoftRedBg,
    onErrorContainer = SoftRedText
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun BurmaDubTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NtRecapLightColorScheme,
        typography = AppTypography,
        shapes = StudioShapes,
        content = content
    )
}
