package com.focusguard.app.overlay

import com.focusguard.app.core.prefs.OverlayBackdropStyle

/**
 * Pure-Kotlin color tokens enforcing FocusGuard's calm natural pop-up aesthetic:
 * - ALL Alert Pop-Up Windows: Soothing Natural Forest / Emerald Green (NEVER red!)
 * - Full-screen blocking backdrop behind the green pop-up:
 *   Frosted Pine (default) / Soft Dark Dim / Warm Amber.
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
    const val BACKDROP_FROSTED_PINE_HEX = "#E60C251C"       // Calm translucent frosted pine
    const val BACKDROP_SOFT_DARK_DIM_HEX = "#EB0B100E"      // Soft charcoal-slate dim
    const val BACKDROP_WARM_AMBER_HEX = "#E03A2910"         // Gentle warm amber hush

    // Non-blocking 10-second pre-shield subtle amber/sage tint border warning
    const val SOFT_PRE_WARN_FILL_HEX = "#24D9A75A"
    const val SOFT_PRE_WARN_BORDER_HEX = "#CC74BC96"

    fun backdropColorHexFor(style: OverlayBackdropStyle): String = when (style) {
        OverlayBackdropStyle.FROSTED_PINE -> BACKDROP_FROSTED_PINE_HEX
        OverlayBackdropStyle.SOFT_DARK_DIM -> BACKDROP_SOFT_DARK_DIM_HEX
        OverlayBackdropStyle.WARM_AMBER -> BACKDROP_WARM_AMBER_HEX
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
