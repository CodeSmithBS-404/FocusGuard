package com.focusguard.app

import com.focusguard.app.core.prefs.OverlayBackdropStyle
import com.focusguard.app.core.prefs.SurfaceMode
import com.focusguard.app.core.prefs.ThemeAccent
import com.focusguard.app.overlay.OverlayThemeTokens
import com.focusguard.app.ui.theme.previewSwatchColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayThemeRulesTest {

    @Test
    fun allAlertPopupCardAccentColorsAreCalmGreen() {
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.CARD_SURFACE_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.CARD_INNER_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.CARD_BORDER_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.PRIMARY_BUTTON_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.BREATHING_RING_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.BADGE_BG_HEX))
    }

    @Test
    fun backdropDefaultsToFrostedPineAndSupportsAllNaturalModes() {
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.backdropColorHexFor(OverlayBackdropStyle.FROSTED_PINE)))
        assertEquals(
            OverlayThemeTokens.BACKDROP_SOFT_DARK_DIM_HEX,
            OverlayThemeTokens.backdropColorHexFor(OverlayBackdropStyle.SOFT_DARK_DIM)
        )
        assertEquals(
            OverlayThemeTokens.BACKDROP_WARM_AMBER_HEX,
            OverlayThemeTokens.backdropColorHexFor(OverlayBackdropStyle.WARM_AMBER)
        )
    }

    @Test
    fun themeStudioHasTenPalettesFourSurfaceModesAndGlacierCobaltDefault() {
        assertEquals(10, ThemeAccent.entries.size)
        assertEquals(4, SurfaceMode.entries.size)
        val glacier = previewSwatchColor(ThemeAccent.GLACIER_COBALT)
        assertTrue("Expected Glacier Cobalt primary to be blue-dominant", glacier.blue > glacier.red && glacier.blue > glacier.green)
        val sage = previewSwatchColor(ThemeAccent.BOTANICAL_SAGE)
        assertTrue("Expected Botanical Sage accent to be green-dominant", sage.green > sage.red && sage.green > sage.blue)
    }
}
