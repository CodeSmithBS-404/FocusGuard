package com.focusguard.app

import com.focusguard.app.core.prefs.OverlayBackdropStyle
import com.focusguard.app.overlay.OverlayThemeTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayThemeRulesTest {

    @Test
    fun allAlertPopupCardColorsAreStrictlyGreen() {
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.CARD_SURFACE_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.CARD_INNER_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.CARD_BORDER_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.PRIMARY_BUTTON_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.BREATHING_RING_HEX))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.BADGE_BG_HEX))
    }

    @Test
    fun backdropDefaultsToRedStopWashAndSupportsAllModes() {
        assertFalse(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.backdropColorHexFor(OverlayBackdropStyle.RED_STOP_WASH)))
        assertTrue(OverlayThemeTokens.isGreenDominant(OverlayThemeTokens.backdropColorHexFor(OverlayBackdropStyle.CALMING_GREEN_WASH)))
        assertEquals(
            OverlayThemeTokens.BACKDROP_DARK_BLUR_HEX,
            OverlayThemeTokens.backdropColorHexFor(OverlayBackdropStyle.DARK_BLUR)
        )
    }
}
