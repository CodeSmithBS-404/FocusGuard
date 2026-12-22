package com.focusguard.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focusguard.app.core.prefs.SurfaceMode
import com.focusguard.app.core.prefs.ThemeAccent

@Immutable
data class AccentPaletteSpec(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val lightPrimary: Color
)

fun paletteSpecFor(accent: ThemeAccent): AccentPaletteSpec = when (accent) {
    ThemeAccent.GLACIER_COBALT, ThemeAccent.DYNAMIC_MATERIAL_YOU -> AccentPaletteSpec(
        primary = GlacierPrimary,
        onPrimary = GlacierOnPrimary,
        primaryContainer = GlacierContainer,
        onPrimaryContainer = GlacierOnContainer,
        secondary = GlacierSecondary,
        lightPrimary = Color(0xFF2162B8)
    )

    ThemeAccent.MIDNIGHT_INDIGO -> AccentPaletteSpec(
        primary = IndigoPrimary,
        onPrimary = IndigoOnPrimary,
        primaryContainer = IndigoContainer,
        onPrimaryContainer = IndigoOnContainer,
        secondary = IndigoSecondary,
        lightPrimary = Color(0xFF4248C2)
    )

    ThemeAccent.WARM_AMBER_SAND -> AccentPaletteSpec(
        primary = AmberPrimary,
        onPrimary = AmberOnPrimary,
        primaryContainer = AmberContainer,
        onPrimaryContainer = AmberOnContainer,
        secondary = AmberSecondary,
        lightPrimary = Color(0xFFA66608)
    )

    ThemeAccent.OCEANIC_TEAL -> AccentPaletteSpec(
        primary = TealPrimary,
        onPrimary = TealOnPrimary,
        primaryContainer = TealContainer,
        onPrimaryContainer = TealOnContainer,
        secondary = TealSecondary,
        lightPrimary = Color(0xFF0E7476)
    )

    ThemeAccent.BOTANICAL_SAGE -> AccentPaletteSpec(
        primary = SagePrimary,
        onPrimary = SageOnPrimary,
        primaryContainer = SageContainer,
        onPrimaryContainer = SageOnContainer,
        secondary = SageSecondary,
        lightPrimary = Color(0xFF2D7351)
    )

    ThemeAccent.SUNSET_CORAL -> AccentPaletteSpec(
        primary = CoralPrimary,
        onPrimary = CoralOnPrimary,
        primaryContainer = CoralContainer,
        onPrimaryContainer = CoralOnContainer,
        secondary = CoralSecondary,
        lightPrimary = Color(0xFFB54D32)
    )

    ThemeAccent.AMETHYST_DUSK -> AccentPaletteSpec(
        primary = AmethystPrimary,
        onPrimary = AmethystOnPrimary,
        primaryContainer = AmethystContainer,
        onPrimaryContainer = AmethystOnContainer,
        secondary = AmethystSecondary,
        lightPrimary = Color(0xFF6B42B8)
    )

    ThemeAccent.MONOCHROME_MINIMAL -> AccentPaletteSpec(
        primary = MonoPrimary,
        onPrimary = MonoOnPrimary,
        primaryContainer = MonoContainer,
        onPrimaryContainer = MonoOnContainer,
        secondary = MonoSecondary,
        lightPrimary = Color(0xFF181B22)
    )

    ThemeAccent.ROSE_CHAMPAGNE -> AccentPaletteSpec(
        primary = RosePrimary,
        onPrimary = RoseOnPrimary,
        primaryContainer = RoseContainer,
        onPrimaryContainer = RoseOnContainer,
        secondary = RoseSecondary,
        lightPrimary = Color(0xFF9C4B60)
    )
}

fun previewSwatchColor(accent: ThemeAccent): Color = paletteSpecFor(accent).primary
fun previewSecondarySwatchColor(accent: ThemeAccent): Color = paletteSpecFor(accent).secondary

private fun buildDarkScheme(accent: ThemeAccent, amoled: Boolean): ColorScheme {
    val s = paletteSpecFor(accent)
    val bg = if (amoled) Color(0xFF000000) else NeutralBg
    val surf = if (amoled) Color(0xFF000000) else NeutralBg
    val surfLow = if (amoled) Color(0xFF060708) else NeutralSurfaceLow
    val card = if (amoled) Color(0xFF0D0E11) else NeutralCard
    val cardHigh = if (amoled) Color(0xFF16181D) else NeutralCardHigh
    val outline = if (amoled) Color(0xFF22252E) else NeutralOutline
    return darkColorScheme(
        primary = s.primary,
        onPrimary = s.onPrimary,
        primaryContainer = s.primaryContainer,
        onPrimaryContainer = s.onPrimaryContainer,
        secondary = s.secondary,
        onSecondary = Color(0xFF111318),
        secondaryContainer = cardHigh,
        onSecondaryContainer = TextPrimaryDark,
        tertiary = SoftAmberWarning,
        onTertiary = SoftAmberOn,
        tertiaryContainer = SoftAmberContainer,
        onTertiaryContainer = SoftAmberOnContainer,
        error = MutedError,
        onError = MutedOnError,
        errorContainer = MutedErrorContainer,
        onErrorContainer = MutedOnErrorContainer,
        background = bg,
        onBackground = TextPrimaryDark,
        surface = surf,
        onSurface = TextPrimaryDark,
        surfaceVariant = cardHigh,
        onSurfaceVariant = TextSecondaryDark,
        surfaceContainerLowest = if (amoled) Color.Black else NeutralSurfaceLowest,
        surfaceContainerLow = surfLow,
        surfaceContainer = card,
        surfaceContainerHigh = cardHigh,
        surfaceContainerHighest = if (amoled) Color(0xFF1E2027) else NeutralCardHighest,
        outline = outline,
        outlineVariant = outline
    )
}

private fun buildLightScheme(accent: ThemeAccent): ColorScheme {
    val s = paletteSpecFor(accent)
    val p = s.lightPrimary
    return lightColorScheme(
        primary = p,
        onPrimary = Color.White,
        primaryContainer = p.copy(alpha = 0.12f),
        onPrimaryContainer = p,
        secondary = Color(0xFF565E6D),
        onSecondary = Color.White,
        secondaryContainer = LightCardHigh,
        onSecondaryContainer = TextPrimaryLight,
        tertiary = Color(0xFFB37419),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF9EBD2),
        onTertiaryContainer = Color(0xFF5A3806),
        error = Color(0xFFB54137),
        onError = Color.White,
        errorContainer = Color(0xFFF8DFDD),
        onErrorContainer = Color(0xFF6B221D),
        background = LightBackground,
        onBackground = TextPrimaryLight,
        surface = LightSurface,
        onSurface = TextPrimaryLight,
        surfaceVariant = LightCardHigh,
        onSurfaceVariant = TextSecondaryLight,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = LightCardLow,
        surfaceContainer = LightCard,
        surfaceContainerHigh = LightCardHigh,
        surfaceContainerHighest = LightCardHighest,
        outline = LightOutline,
        outlineVariant = LightOutline
    )
}

val FocusGuardShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FocusGuardTheme(
    surfaceMode: SurfaceMode = SurfaceMode.DARK,
    accent: ThemeAccent = ThemeAccent.GLACIER_COBALT,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (surfaceMode) {
        SurfaceMode.FOLLOW_SYSTEM -> systemDark
        SurfaceMode.LIGHT -> false
        SurfaceMode.DARK, SurfaceMode.AMOLED_BLACK -> true
    }
    val useAmoled = surfaceMode == SurfaceMode.AMOLED_BLACK
    val context = LocalContext.current

    val colorScheme = when {
        accent == ThemeAccent.DYNAMIC_MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dyn = if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (useDark) {
                buildDarkScheme(accent, useAmoled).copy(
                    primary = dyn.primary,
                    onPrimary = dyn.onPrimary,
                    primaryContainer = dyn.primaryContainer,
                    onPrimaryContainer = dyn.onPrimaryContainer,
                    secondary = dyn.secondary
                )
            } else {
                buildLightScheme(accent).copy(
                    primary = dyn.primary,
                    onPrimary = dyn.onPrimary,
                    primaryContainer = dyn.primaryContainer,
                    onPrimaryContainer = dyn.onPrimaryContainer,
                    secondary = dyn.secondary
                )
            }
        }
        useDark -> buildDarkScheme(accent, useAmoled)
        else -> buildLightScheme(accent)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FocusGuardTypography,
        shapes = FocusGuardShapes,
        content = content
    )
}
