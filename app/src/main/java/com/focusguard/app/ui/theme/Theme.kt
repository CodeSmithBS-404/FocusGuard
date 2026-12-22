package com.focusguard.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.focusguard.app.core.prefs.ThemeAccent

private fun darkSchemeFor(accent: ThemeAccent) = when (accent) {
    ThemeAccent.CRIMSON_RED -> darkColorScheme(
        primary = CrimsonPrimary,
        onPrimary = CrimsonOnPrimary,
        primaryContainer = CrimsonPrimaryContainer,
        onPrimaryContainer = CrimsonOnPrimaryContainer,
        secondary = RoseCoralSecondary,
        onSecondary = RoseCoralOnSecondary,
        secondaryContainer = RoseCoralContainer,
        onSecondaryContainer = RoseCoralOnContainer,
        tertiary = AmberTertiary,
        onTertiary = AmberOnTertiary,
        tertiaryContainer = AmberContainer,
        onTertiaryContainer = AmberOnContainer,
        error = BloodError,
        onError = BloodOnError,
        errorContainer = BloodErrorContainer,
        onErrorContainer = BloodOnErrorContainer,
        background = CrimsonBackground,
        onBackground = TextPrimaryDark,
        surface = CrimsonSurface,
        onSurface = TextPrimaryDark,
        surfaceVariant = CrimsonCardHigh,
        onSurfaceVariant = TextSecondaryDark,
        surfaceContainerLowest = Color(0xFF080506),
        surfaceContainerLow = CrimsonSurfaceLow,
        surfaceContainer = CrimsonCard,
        surfaceContainerHigh = CrimsonCardHigh,
        surfaceContainerHighest = CrimsonCardHighest,
        outline = CrimsonOutline,
        outlineVariant = CrimsonOutlineHairline
    )

    ThemeAccent.EMERALD_MINT -> darkColorScheme(
        primary = AltEmeraldPrimary,
        onPrimary = Color(0xFF042619),
        primaryContainer = AltEmeraldContainer,
        onPrimaryContainer = Color(0xFFA7F3D0),
        secondary = Color(0xFF38BDF8),
        onSecondary = Color(0xFF062333),
        secondaryContainer = Color(0xFF0F2B3D),
        onSecondaryContainer = Color(0xFFBAE6FD),
        tertiary = AmberTertiary,
        onTertiary = AmberOnTertiary,
        tertiaryContainer = AmberContainer,
        onTertiaryContainer = AmberOnContainer,
        error = BloodError,
        onError = BloodOnError,
        errorContainer = BloodErrorContainer,
        onErrorContainer = BloodOnErrorContainer,
        background = Color(0xFF0B0F14),
        onBackground = Color(0xFFF1F5F9),
        surface = Color(0xFF10161D),
        onSurface = Color(0xFFF1F5F9),
        surfaceVariant = Color(0xFF1B232D),
        onSurfaceVariant = Color(0xFF94A3B8),
        surfaceContainerLowest = Color(0xFF070A0D),
        surfaceContainerLow = Color(0xFF11171E),
        surfaceContainer = Color(0xFF141A22),
        surfaceContainerHigh = Color(0xFF1B232D),
        surfaceContainerHighest = Color(0xFF232D3A),
        outline = Color(0xFF2D3947),
        outlineVariant = Color(0xFF222D38)
    )

    ThemeAccent.WARM_AMBER -> darkColorScheme(
        primary = AltAmberPrimary,
        onPrimary = Color(0xFF2D1900),
        primaryContainer = AltAmberContainer,
        onPrimaryContainer = Color(0xFFFFE6B8),
        secondary = RoseCoralSecondary,
        onSecondary = RoseCoralOnSecondary,
        secondaryContainer = RoseCoralContainer,
        onSecondaryContainer = RoseCoralOnContainer,
        tertiary = Color(0xFFFCD34D),
        onTertiary = Color(0xFF2D1D02),
        tertiaryContainer = Color(0xFF36280A),
        onTertiaryContainer = Color(0xFFFEF3C7),
        error = BloodError,
        onError = BloodOnError,
        errorContainer = BloodErrorContainer,
        onErrorContainer = BloodOnErrorContainer,
        background = CrimsonBackground,
        onBackground = TextPrimaryDark,
        surface = CrimsonSurface,
        onSurface = TextPrimaryDark,
        surfaceVariant = CrimsonCardHigh,
        onSurfaceVariant = TextSecondaryDark,
        surfaceContainerLowest = Color(0xFF080506),
        surfaceContainerLow = CrimsonSurfaceLow,
        surfaceContainer = CrimsonCard,
        surfaceContainerHigh = CrimsonCardHigh,
        surfaceContainerHighest = CrimsonCardHighest,
        outline = CrimsonOutline,
        outlineVariant = CrimsonOutlineHairline
    )

    ThemeAccent.SAPPHIRE_BLUE -> darkColorScheme(
        primary = AltSapphirePrimary,
        onPrimary = Color(0xFF041D38),
        primaryContainer = AltSapphireContainer,
        onPrimaryContainer = Color(0xFFDBEAFE),
        secondary = Color(0xFF818CF8),
        onSecondary = Color(0xFF10133C),
        secondaryContainer = Color(0xFF1F244D),
        onSecondaryContainer = Color(0xFFE0E7FF),
        tertiary = AmberTertiary,
        onTertiary = AmberOnTertiary,
        tertiaryContainer = AmberContainer,
        onTertiaryContainer = AmberOnContainer,
        error = BloodError,
        onError = BloodOnError,
        errorContainer = BloodErrorContainer,
        onErrorContainer = BloodOnErrorContainer,
        background = Color(0xFF0A0D12),
        onBackground = Color(0xFFF1F5F9),
        surface = Color(0xFF0F141C),
        onSurface = Color(0xFFF1F5F9),
        surfaceVariant = Color(0xFF1A222F),
        onSurfaceVariant = Color(0xFF94A3B8),
        surfaceContainerLowest = Color(0xFF06080C),
        surfaceContainerLow = Color(0xFF10161F),
        surfaceContainer = Color(0xFF131A24),
        surfaceContainerHigh = Color(0xFF1A222F),
        surfaceContainerHighest = Color(0xFF222D3D),
        outline = Color(0xFF2B3A4E),
        outlineVariant = Color(0xFF1F2B3C)
    )
}

private val FocusGuardLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = Color(0xFF69000E),
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD8DC),
    onSecondaryContainer = Color(0xFF68001A),
    tertiary = LightTertiary,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    error = LightError,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF690005),
    background = LightBackground,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightCardHigh,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAF3F4),
    surfaceContainer = LightCard,
    surfaceContainerHigh = LightCardHigh,
    surfaceContainerHighest = Color(0xFFEBDCDE),
    outline = LightOutline,
    outlineVariant = Color(0xFFEADCDD)
)

val FocusGuardShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FocusGuardTheme(
    darkTheme: Boolean = true,
    accent: ThemeAccent = ThemeAccent.CRIMSON_RED,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) darkSchemeFor(accent) else FocusGuardLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = FocusGuardTypography,
        shapes = FocusGuardShapes,
        content = content
    )
}
