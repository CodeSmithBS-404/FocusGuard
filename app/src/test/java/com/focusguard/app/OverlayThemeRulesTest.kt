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
    fun flagshipGlassSheetUsesNeutralDarkSurfaceAndCalmEmeraldAccents() {
        assertEquals("#151820", OverlayThemeTokens.CARD_SURFACE_HEX)
        assertEquals("#1E222C", OverlayThemeTokens.CARD_INNER_HEX)
        assertEquals("#F20B0D12", OverlayThemeTokens.BACKDROP_SOFT_DARK_DIM_HEX)
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.CARD_ACCENT_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.PRIMARY_BUTTON_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.BREATHING_RING_HEX))
    }

    @Test
    fun backdropSupportsAllFrostedStyles() {
        assertEquals(
            OverlayThemeTokens.BACKDROP_FROSTED_PINE_HEX,
            OverlayThemeTokens.backdropColorHexFor(OverlayBackdropStyle.FROSTED_PINE)
        )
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
    fun themeStudioHasTwelvePalettesFourSurfaceModesAndObsidianIceDefault() {
        assertEquals(12, ThemeAccent.entries.size)
        assertEquals(4, SurfaceMode.entries.size)
        val ice = previewSwatchColor(ThemeAccent.OBSIDIAN_ICE_BLUE)
        assertTrue("Expected Obsidian & Ice primary to be blue-dominant", ice.blue > ice.red && ice.blue > ice.green)
        val euc = previewSwatchColor(ThemeAccent.EUCALYPTUS_STONE)
        assertTrue("Expected Eucalyptus accent to be green-dominant", euc.green > euc.red && euc.green > euc.blue)
    }
}
