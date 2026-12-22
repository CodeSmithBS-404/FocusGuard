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
    ThemeAccent.OBSIDIAN_ICE_BLUE, ThemeAccent.DYNAMIC_MATERIAL_YOU -> AccentPaletteSpec(
        primary = IceBluePrimary,
        onPrimary = IceBlueOnPrimary,
        primaryContainer = IceBlueContainer,
        onPrimaryContainer = IceBlueOnContainer,
        secondary = IceBlueSecondary,
        lightPrimary = Color(0xFF1F60B5)
    )
    ThemeAccent.NORDIC_SLATE_MIST -> AccentPaletteSpec(
        primary = NordicPrimary,
        onPrimary = NordicOnPrimary,
        primaryContainer = NordicContainer,
        onPrimaryContainer = NordicOnContainer,
        secondary = NordicSecondary,
        lightPrimary = Color(0xFF1E6E80)
    )
    ThemeAccent.WARM_ESPRESSO_HONEY -> AccentPaletteSpec(
        primary = HoneyPrimary,
        onPrimary = HoneyOnPrimary,
        primaryContainer = HoneyContainer,
        onPrimaryContainer = HoneyOnContainer,
        secondary = HoneySecondary,
        lightPrimary = Color(0xFF9F6408)
    )
    ThemeAccent.EUCALYPTUS_STONE -> AccentPaletteSpec(
        primary = EucalyptusPrimary,
        onPrimary = EucalyptusOnPrimary,
        primaryContainer = EucalyptusContainer,
        onPrimaryContainer = EucalyptusOnContainer,
        secondary = EucalyptusSecondary,
        lightPrimary = Color(0xFF2B704F)
    )
    ThemeAccent.GRAPHITE_PURE_WHITE -> AccentPaletteSpec(
        primary = GraphitePrimary,
        onPrimary = GraphiteOnPrimary,
        primaryContainer = GraphiteContainer,
        onPrimaryContainer = GraphiteOnContainer,
        secondary = GraphiteSecondary,
        lightPrimary = Color(0xFF181B22)
    )
    ThemeAccent.MIDNIGHT_INDIGO -> AccentPaletteSpec(
        primary = IndigoPrimary,
        onPrimary = IndigoOnPrimary,
        primaryContainer = IndigoContainer,
        onPrimaryContainer = IndigoOnContainer,
        secondary = IndigoSecondary,
        lightPrimary = Color(0xFF4248C2)
    )
    ThemeAccent.TERRACOTTA_OAT -> AccentPaletteSpec(
        primary = TerracottaPrimary,
        onPrimary = TerracottaOnPrimary,
        primaryContainer = TerracottaContainer,
        onPrimaryContainer = TerracottaOnContainer,
        secondary = TerracottaSecondary,
        lightPrimary = Color(0xFFA84C31)
    )
    ThemeAccent.DUSK_VIOLET -> AccentPaletteSpec(
        primary = VioletPrimary,
        onPrimary = VioletOnPrimary,
        primaryContainer = VioletContainer,
        onPrimaryContainer = VioletOnContainer,
        secondary = VioletSecondary,
        lightPrimary = Color(0xFF6942B2)
    )
    ThemeAccent.DEEP_OCEAN_CYAN -> AccentPaletteSpec(
        primary = OceanPrimary,
        onPrimary = OceanOnPrimary,
        primaryContainer = OceanContainer,
        onPrimaryContainer = OceanOnContainer,
        secondary = OceanSecondary,
        lightPrimary = Color(0xFF0E7476)
    )
    ThemeAccent.CHAMPAGNE_ROSE -> AccentPaletteSpec(
        primary = RosePrimary,
        onPrimary = RoseOnPrimary,
        primaryContainer = RoseContainer,
        onPrimaryContainer = RoseOnContainer,
        secondary = RoseSecondary,
        lightPrimary = Color(0xFF994A60)
    )
    ThemeAccent.MATCHA_CREAM -> AccentPaletteSpec(
        primary = MatchaPrimary,
        onPrimary = MatchaOnPrimary,
        primaryContainer = MatchaContainer,
        onPrimaryContainer = MatchaOnContainer,
        secondary = MatchaSecondary,
        lightPrimary = Color(0xFF4B6B28)
    )
}

fun previewSwatchColor(accent: ThemeAccent): Color = paletteSpecFor(accent).primary
fun previewSecondarySwatchColor(accent: ThemeAccent): Color = paletteSpecFor(accent).secondary

private fun buildDarkScheme(accent: ThemeAccent, amoled: Boolean): ColorScheme {
    val s = paletteSpecFor(accent)
    val bg = if (amoled) Color(0xFF000000) else NeutralBg
    val surfLow = if (amoled) Color(0xFF060708) else NeutralSurfaceLow
    val card = if (amoled) Color(0xFF0D0E11) else NeutralCard
    val cardHigh = if (amoled) Color(0xFF16181E) else NeutralCardHigh
    val outline = if (amoled) Color(0xFF1E222B) else NeutralOutline
    return darkColorScheme(
        primary = s.primary,
        onPrimary = s.onPrimary,
        primaryContainer = s.primaryContainer,
        onPrimaryContainer = s.onPrimaryContainer,
        secondary = s.secondary,
        onSecondary = Color(0xFF101216),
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
        surface = bg,
        onSurface = TextPrimaryDark,
        surfaceVariant = cardHigh,
        onSurfaceVariant = TextSecondaryDark,
        surfaceContainerLowest = if (amoled) Color.Black else NeutralSurfaceLowest,
        surfaceContainerLow = surfLow,
        surfaceContainer = card,
        surfaceContainerHigh = cardHigh,
        surfaceContainerHighest = if (amoled) Color(0xFF1D2028) else NeutralCardHighest,
        outline = outline,
        outlineVariant = NeutralOutlineHairline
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
        outlineVariant = Color(0x14000000)
    )
}

val FocusGuardShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun FocusGuardTheme(
    surfaceMode: SurfaceMode = SurfaceMode.DARK,
    accent: ThemeAccent = ThemeAccent.OBSIDIAN_ICE_BLUE,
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
