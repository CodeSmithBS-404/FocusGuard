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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focusguard.app.core.prefs.SurfaceMode
import com.focusguard.app.core.prefs.ThemeAccent

private data class AccentPaletteSpec(
    val bg: Color,
    val card: Color,
    val cardHigh: Color,
    val outline: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val secondaryContainer: Color
)

private fun paletteSpecFor(accent: ThemeAccent): AccentPaletteSpec = when (accent) {
    ThemeAccent.BOTANICAL_SAGE, ThemeAccent.DYNAMIC_MATERIAL_YOU -> AccentPaletteSpec(
        bg = SageBackground,
        card = SageCard,
        cardHigh = SageCardHigh,
        outline = SageOutlineHairline,
        primary = SagePrimary,
        onPrimary = SageOnPrimary,
        primaryContainer = SagePrimaryContainer,
        onPrimaryContainer = SageOnPrimaryContainer,
        secondary = LinenSecondary,
        secondaryContainer = LinenContainer
    )

    ThemeAccent.NORDIC_SLATE -> AccentPaletteSpec(
        bg = NordicBg,
        card = NordicCard,
        cardHigh = NordicCardHigh,
        outline = NordicOutline,
        primary = NordicPrimary,
        onPrimary = Color(0xFF071B29),
        primaryContainer = NordicPrimaryContainer,
        onPrimaryContainer = Color(0xFFCDE6F6),
        secondary = NordicSecondary,
        secondaryContainer = Color(0xFF172D2B)
    )

    ThemeAccent.WARM_CLAY_SAND -> AccentPaletteSpec(
        bg = ClayBg,
        card = ClayCard,
        cardHigh = ClayCardHigh,
        outline = ClayOutline,
        primary = ClayPrimary,
        onPrimary = Color(0xFF2B1408),
        primaryContainer = ClayPrimaryContainer,
        onPrimaryContainer = Color(0xFFF3DACD),
        secondary = ClaySecondary,
        secondaryContainer = Color(0xFF332B23)
    )

    ThemeAccent.FOREST_MOSS -> AccentPaletteSpec(
        bg = MossBg,
        card = MossCard,
        cardHigh = MossCardHigh,
        outline = MossOutline,
        primary = MossPrimary,
        onPrimary = Color(0xFF162409),
        primaryContainer = MossPrimaryContainer,
        onPrimaryContainer = Color(0xFFD8E6C6),
        secondary = MossSecondary,
        secondaryContainer = Color(0xFF282D1F)
    )

    ThemeAccent.TWILIGHT_LAVENDER -> AccentPaletteSpec(
        bg = LavenderBg,
        card = LavenderCard,
        cardHigh = LavenderCardHigh,
        outline = LavenderOutline,
        primary = LavenderPrimary,
        onPrimary = Color(0xFF1B1638),
        primaryContainer = LavenderPrimaryContainer,
        onPrimaryContainer = Color(0xFFE1DEFA),
        secondary = LavenderSecondary,
        secondaryContainer = Color(0xFF2C2936)
    )
}

private fun lightPrimaryFor(accent: ThemeAccent): Color = when (accent) {
    ThemeAccent.BOTANICAL_SAGE, ThemeAccent.DYNAMIC_MATERIAL_YOU -> Color(0xFF2F7252)
    ThemeAccent.NORDIC_SLATE -> Color(0xFF2C668C)
    ThemeAccent.WARM_CLAY_SAND -> Color(0xFF9C5B3C)
    ThemeAccent.FOREST_MOSS -> Color(0xFF4F6F31)
    ThemeAccent.TWILIGHT_LAVENDER -> Color(0xFF5D5396)
}

fun previewSwatchColor(accent: ThemeAccent): Color = paletteSpecFor(accent).primary

private fun buildDarkScheme(accent: ThemeAccent, amoled: Boolean): ColorScheme {
    val s = paletteSpecFor(accent)
    val bg = if (amoled) Color(0xFF000000) else s.bg
    val surf = if (amoled) Color(0xFF060606) else s.bg
    val card = if (amoled) Color(0xFF0E100F) else s.card
    val cardHigh = if (amoled) Color(0xFF161918) else s.cardHigh
    return darkColorScheme(
        primary = s.primary,
        onPrimary = s.onPrimary,
        primaryContainer = s.primaryContainer,
        onPrimaryContainer = s.onPrimaryContainer,
        secondary = s.secondary,
        onSecondary = LinenOnSecondary,
        secondaryContainer = s.secondaryContainer,
        onSecondaryContainer = LinenOnContainer,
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
        surfaceContainerLowest = if (amoled) Color.Black else Color(0xFF0A0D0B),
        surfaceContainerLow = if (amoled) Color(0xFF080908) else s.card.copy(alpha = 0.85f),
        surfaceContainer = card,
        surfaceContainerHigh = cardHigh,
        surfaceContainerHighest = s.outline,
        outline = s.outline,
        outlineVariant = s.outline
    )
}

private fun buildLightScheme(accent: ThemeAccent): ColorScheme {
    val p = lightPrimaryFor(accent)
    return lightColorScheme(
        primary = p,
        onPrimary = Color.White,
        primaryContainer = p.copy(alpha = 0.14f),
        onPrimaryContainer = p,
        secondary = Color(0xFF5D5345),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFEBE4DA),
        onSecondaryContainer = Color(0xFF342C22),
        tertiary = Color(0xFFB37A25),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF9EBD2),
        onTertiaryContainer = Color(0xFF5C3B08),
        error = Color(0xFFB04A42),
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
        surfaceContainerLow = Color(0xFFF2F4F0),
        surfaceContainer = LightCard,
        surfaceContainerHigh = LightCardHigh,
        surfaceContainerHighest = Color(0xFFE2E7E0),
        outline = LightOutline,
        outlineVariant = Color(0xFFE2E7E1)
    )
}

val FocusGuardShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FocusGuardTheme(
    surfaceMode: SurfaceMode = SurfaceMode.DARK,
    accent: ThemeAccent = ThemeAccent.BOTANICAL_SAGE,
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
            val base = if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (useAmoled) base.copy(background = Color.Black, surface = Color(0xFF060606)) else base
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
