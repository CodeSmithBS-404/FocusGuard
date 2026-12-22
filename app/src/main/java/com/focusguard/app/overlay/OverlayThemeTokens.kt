package com.focusguard.app.overlay

import com.focusguard.app.core.prefs.OverlayBackdropStyle

/**
 * Pure-Kotlin color tokens for over-app pop-up overlays:
 * - Refined dark neutral glass surface (`#101513` / `#161E1A`) with calm Emerald Green
 *   accent border (`#2ECC71`) and CTA (`#22C55E`) so interventions feel distinct and soothing.
 * - Full-screen blocking backdrop behind the pop-up:
 *   Frosted Pine (default) / Soft Dark Dim / Warm Amber.
 */
object OverlayThemeTokens {
    // Dark Neutral Glass + Emerald Green Accent Pop-Up Card Palette
    const val CARD_SURFACE_HEX = "#101513"
    const val CARD_INNER_HEX = "#161E1A"
    const val CARD_BORDER_HEX = "#2ECC71"
    const val TEXT_PRIMARY_HEX = "#F0FDF4"
    const val TEXT_MUTED_HEX = "#A7F3D0"
    const val TEXT_SUBTLE_HEX = "#C7D2CC"
    const val PRIMARY_BUTTON_HEX = "#22C55E"
    const val PRIMARY_BUTTON_TEXT_HEX = "#052E16"
    const val SECONDARY_BUTTON_HEX = "#19221E"
    const val SECONDARY_BUTTON_BORDER_HEX = "#2ECC71"
    const val BREATHING_RING_HEX = "#4ADE80"
    const val BREATHING_RING_FILL_HEX = "#2B4ADE80"
    const val BADGE_BG_HEX = "#153624"

    // Full-screen blocking backdrop washes (behind the calm glass pop-up card)
    const val BACKDROP_FROSTED_PINE_HEX = "#E60C1814"       // Calm frosted pine dim
    const val BACKDROP_SOFT_DARK_DIM_HEX = "#EB0B0C0F"      // Pure neutral dark dim
    const val BACKDROP_WARM_AMBER_HEX = "#E0302310"         // Gentle warm amber hush

    // Non-blocking 10-second pre-shield subtle tint border warning
    const val SOFT_PRE_WARN_FILL_HEX = "#1FF0B45A"
    const val SOFT_PRE_WARN_BORDER_HEX = "#B32ECC71"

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
