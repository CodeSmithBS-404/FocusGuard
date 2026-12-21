package com.focusguard.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val FocusGuardDarkColorScheme = darkColorScheme(
    primary = SagePrimary,
    onPrimary = SageOnPrimary,
    primaryContainer = SagePrimaryContainer,
    onPrimaryContainer = SageOnPrimaryContainer,
    secondary = TealSecondary,
    onSecondary = TealOnSecondary,
    secondaryContainer = TealSecondaryContainer,
    onSecondaryContainer = TealOnSecondaryContainer,
    tertiary = AmberTertiary,
    onTertiary = AmberOnTertiary,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberOnContainer,
    error = CoralError,
    onError = CoralOnError,
    errorContainer = CoralErrorContainer,
    onErrorContainer = CoralOnErrorContainer,
    background = CharcoalBackground,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Color(0xFF0C1013),
    surfaceContainerLow = SlateSurfaceContainerLow,
    surfaceContainer = SlateSurfaceContainer,
    surfaceContainerHigh = SlateSurfaceContainerHigh,
    surfaceContainerHighest = SlateSurfaceContainerHighest,
    outline = SlateOutline,
    outlineVariant = SlateOutlineVariant
)

private val FocusGuardLightColorScheme = lightColorScheme(
    primary = Color(0xFF2D7351),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC2EED5),
    onPrimaryContainer = Color(0xFF0B291C),
    secondary = Color(0xFF336A78),
    onSecondary = Color.White,
    tertiary = Color(0xFF8A5D10),
    error = Color(0xFFB54136),
    background = Color(0xFFF5F8F6),
    onBackground = Color(0xFF151C20),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF151C20),
    surfaceVariant = Color(0xFFE5ECE9),
    onSurfaceVariant = Color(0xFF495A63)
)

val FocusGuardShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FocusGuardTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FocusGuardDarkColorScheme else FocusGuardLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = FocusGuardTypography,
        shapes = FocusGuardShapes,
        content = content
    )
}
