package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OutbrokerLightColorScheme = lightColorScheme(
    primary = OutbrokerRed,
    onPrimary = OutbrokerOnRed,
    primaryContainer = OutbrokerRedContainer,
    onPrimaryContainer = OutbrokerRedDark,
    secondary = InkPrimary,
    onSecondary = PureWhite,
    secondaryContainer = SurfaceMuted,
    onSecondaryContainer = InkPrimary,
    tertiary = OutbrokerRedDark,
    onTertiary = PureWhite,
    background = CanvasGrey,
    onBackground = InkPrimary,
    surface = PureWhite,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = InkSecondary,
    outline = BorderHairline,
    outlineVariant = BorderSubtle,
    error = StatusRejectedText,
    onError = PureWhite,
    errorContainer = StatusRejectedBg,
    onErrorContainer = StatusRejectedText
)

private val OutbrokerShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun OutbrokerTheme(
    content: @Composable () -> Unit
) {
    // Consistently enforces the mandatory Red & White OUTBROKER identity across every role and screen.
    MaterialTheme(
        colorScheme = OutbrokerLightColorScheme,
        typography = Typography,
        shapes = OutbrokerShapes,
        content = content
    )
}
