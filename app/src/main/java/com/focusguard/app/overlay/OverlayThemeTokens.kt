package com.focusguard.app.overlay

import com.focusguard.app.core.prefs.OverlayBackdropStyle

/**
 * Pure-Kotlin color tokens for the flagship glass over-app intervention sheets:
 * - Zero wireframe neon borders!
 * - Deep frosted-charcoal scrim (`#F20B0D12`) obscuring distraction apps completely
 * - Elevated dark neutral glass card (`#151820`) with subtle `1dp` top sheen (`#22FFFFFF`)
 * - Borderless tonal context rows (`#1E222C`)
 * - Calming Emerald accent strictly for breathing ring, pill dot & primary CTA (`#22C55E`)
 */
object OverlayThemeTokens {
    const val CARD_SURFACE_HEX = "#151820"
    const val CARD_INNER_HEX = "#1E222C"
    const val CARD_BORDER_HEX = "#22FFFFFF"       // Subtle hairline glass sheen (zero neon wireframe)
    const val CARD_ACCENT_HEX = "#2ECC71"       // Surgical emerald accent
    const val TEXT_PRIMARY_HEX = "#F5F7FA"
    const val TEXT_MUTED_HEX = "#9AA2B1"
    const val TEXT_SUBTLE_HEX = "#CBD5E1"
    const val PRIMARY_BUTTON_HEX = "#22C55E"
    const val PRIMARY_BUTTON_TEXT_HEX = "#052E16"
    const val SECONDARY_BUTTON_HEX = "#222733"
    const val SECONDARY_BUTTON_BORDER_HEX = "#1FFFFFFF"
    const val BREATHING_RING_HEX = "#4ADE80"
    const val BREATHING_RING_FILL_HEX = "#244ADE80"
    const val BREATHING_RING_TRACK_HEX = "#1AFFFFFF"
    const val BADGE_BG_HEX = "#1E222C"

    // Full-screen opaque frosted scrims (completely obscures Instagram Reels / X)
    const val BACKDROP_FROSTED_PINE_HEX = "#F2091210"
    const val BACKDROP_SOFT_DARK_DIM_HEX = "#F20B0D12"
    const val BACKDROP_WARM_AMBER_HEX = "#F018130B"

    // Subtle non-blocking pre-shield tint warning
    const val SOFT_PRE_WARN_FILL_HEX = "#18F0B45A"
    const val SOFT_PRE_WARN_BORDER_HEX = "#804ADE80"

    fun backdropColorHexFor(style: OverlayBackdropStyle): String = when (style) {
        OverlayBackdropStyle.FROSTED_PINE -> BACKDROP_FROSTED_PINE_HEX
        OverlayBackdropStyle.SOFT_DARK_DIM -> BACKDROP_SOFT_DARK_DIM_HEX
        OverlayBackdropStyle.WARM_AMBER -> BACKDROP_WARM_AMBER_HEX
    }

    fun isGreenDominant(hexColor: String): Boolean {
        val clean = hexColor.removePrefix("#")
        val rgb = if (clean.length == 8) clean.substring(2) else clean
        val r = rgb.substring(0, 2).toInt(16)
        val g = rgb.substring(2, 4).toInt(16)
        val b = rgb.substring(4, 6).toInt(16)
        return g > r && g >= b
    }
}
