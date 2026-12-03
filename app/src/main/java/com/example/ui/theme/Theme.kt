package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaLight,
    onPrimaryContainer = TerracottaDark,
    secondary = IndigoInk,
    onSecondary = Color.White,
    secondaryContainer = IndigoContainer,
    onSecondaryContainer = IndigoInk,
    tertiary = SageGreen,
    onTertiary = Color.White,
    tertiaryContainer = SageLight,
    onTertiaryContainer = SageGreen,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorCrimsonLight,
    onErrorContainer = ErrorCrimson,
    background = ParchmentBg,
    onBackground = IndigoInk,
    surface = ParchmentSurface,
    onSurface = IndigoInk,
    surfaceVariant = ParchmentElevated,
    onSurfaceVariant = IndigoInkMuted,
    outline = ParchmentOutline,
    outlineVariant = ParchmentOutline
)

private val DarkColorScheme = darkColorScheme(
    primary = TerracottaSoft,
    onPrimary = DarkFolioBg,
    primaryContainer = Color(0xFF4C2518),
    onPrimaryContainer = TerracottaLight,
    secondary = Color(0xFF9BB0CC),
    onSecondary = DarkFolioBg,
    secondaryContainer = DarkFolioElevated,
    onSecondaryContainer = DarkParchmentText,
    tertiary = SageSoft,
    onTertiary = DarkFolioBg,
    tertiaryContainer = Color(0xFF173D35),
    onTertiaryContainer = SageLight,
    error = Color(0xFFFCA5A5),
    onError = DarkFolioBg,
    errorContainer = Color(0xFF5C1D1D),
    onErrorContainer = ErrorCrimsonLight,
    background = DarkFolioBg,
    onBackground = DarkParchmentText,
    surface = DarkFolioSurface,
    onSurface = DarkParchmentText,
    surfaceVariant = DarkFolioElevated,
    onSurfaceVariant = DarkParchmentMuted,
    outline = DarkFolioOutline,
    outlineVariant = DarkFolioOutline
)

private val TurjumaanShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun TurjumaanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = TurjumaanTypography,
        shapes = TurjumaanShapes,
        content = content
    )
}
