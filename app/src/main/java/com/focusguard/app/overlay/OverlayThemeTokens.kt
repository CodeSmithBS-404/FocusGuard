package com.focusguard.app.overlay

import com.focusguard.app.core.prefs.OverlayBackdropStyle

/**
 * Pure-Kotlin color tokens enforcing FocusGuard's strict Color System Split:
 * - Main App UI: Crimson / Ruby Red Dark Theme
 * - ALL Alert Pop-Up Windows: Calming, high-contrast Emerald / Forest Green (NEVER Red!)
 * - Full-screen blocking backdrop behind the green pop-up: configurable (default Red Stop Wash).
 */
object OverlayThemeTokens {
    // Strictly GREEN Alert Pop-Up Card Palette
    const val CARD_SURFACE_HEX = "#0D261B"
    const val CARD_INNER_HEX = "#123524"
    const val CARD_BORDER_HEX = "#2ECC71"
    const val TEXT_PRIMARY_HEX = "#F0FDF4"
    const val TEXT_MUTED_HEX = "#A7F3D0"
    const val TEXT_SUBTLE_HEX = "#BBF7D0"
    const val PRIMARY_BUTTON_HEX = "#22C55E"
    const val PRIMARY_BUTTON_TEXT_HEX = "#052E16"
    const val SECONDARY_BUTTON_HEX = "#143D2B"
    const val SECONDARY_BUTTON_BORDER_HEX = "#2ECC71"
    const val BREATHING_RING_HEX = "#4ADE80"
    const val BREATHING_RING_FILL_HEX = "#334ADE80"
    const val BADGE_BG_HEX = "#14532D"

    // Full-screen blocking backdrop washes (behind the green pop-up card)
    const val BACKDROP_RED_STOP_WASH_HEX = "#E6A50A14"      // rgba(165, 10, 20, 0.90)
    const val BACKDROP_GREEN_WASH_HEX = "#EB062E1C"         // rgba(6, 46, 28, 0.92)
    const val BACKDROP_DARK_BLUR_HEX = "#F00A0C10"          // rgba(10, 12, 16, 0.94)

    // Non-blocking 10-second pre-shield red tint border wash
    const val SOFT_RED_TINT_FILL_HEX = "#28C62828"
    const val SOFT_RED_TINT_BORDER_HEX = "#CCFF4554"

    fun backdropColorHexFor(style: OverlayBackdropStyle): String = when (style) {
        OverlayBackdropStyle.RED_STOP_WASH -> BACKDROP_RED_STOP_WASH_HEX
        OverlayBackdropStyle.CALMING_GREEN_WASH -> BACKDROP_GREEN_WASH_HEX
        OverlayBackdropStyle.DARK_BLUR -> BACKDROP_DARK_BLUR_HEX
    }

    /**
     * Sanity helper used by unit tests to assert alert card surfaces are never red-dominant.
     */
    fun isGreenDominant(hexColor: String): Boolean {
        val clean = hexColor.removePrefix("#")
        val rgb = if (clean.length == 8) clean.substring(2) else clean
        val r = rgb.substring(0, 2).toInt(16)
        val g = rgb.substring(2, 4).toInt(16)
        val b = rgb.substring(4, 6).toInt(16)
        return g > r && g >= b
    }
}
