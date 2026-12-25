package com.happypuppy.puppybounce.ui

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Pure-Kotlin Option A surface palette and WCAG 2.1 contrast calculator.
 * Zero android.* or com.badlogic.gdx.* imports so ThemeContrastTest runs on JVM.
 */
object BounceTheme {
    const val BG_CANVAS_HEX = "#0B1020"
    const val SURFACE_HUD_HEX = "#11182C"
    const val SURFACE_CARD_HEX = "#11182C"
    const val SURFACE_CARD_ELEVATED_HEX = "#18223D"
    const val BORDER_SUBTLE_HEX = "#2B3A5C"
    const val SCRIM_MODAL_HEX = "#070B16"

    const val TEXT_PRIMARY_HEX = "#F8FAFC"
    const val TEXT_SECONDARY_HEX = "#94A3B8"
    const val BUTTON_TEXT_DARK_HEX = "#0B1020"

    const val ACCENT_PRIMARY_HEX = "#22D3EE"
    const val ACCENT_WARN_HEX = "#F59E0B"
    const val ACCENT_DANGER_HEX = "#FB7185"
    const val ACCENT_SUCCESS_HEX = "#34D399"

    const val DECK_BG_HEX = "#0E1525"
    const val DECK_PAD_HEX = "#1C2947"
    const val DECK_PAD_ACTIVE_HEX = "#15607A"

    const val SPACE_XS = 4f
    const val SPACE_SM = 8f
    const val SPACE_MD = 12f
    const val SPACE_LG = 16f
    const val SPACE_XL = 24f

    const val RADIUS_SM = 8f
    const val RADIUS_MD = 12f
    const val RADIUS_LG = 16f
    const val TOUCH_MIN = 48f
    const val PHYSICAL_TOUCH_MIN = 64f

    fun relativeLuminance(hex: String): Double {
        val clean = hex.removePrefix("#")
        require(clean.length == 6) { "Expected 6-digit hex color: $hex" }
        val r = channelLuminance(clean.substring(0, 2).toInt(16) / 255.0)
        val g = channelLuminance(clean.substring(2, 4).toInt(16) / 255.0)
        val b = channelLuminance(clean.substring(4, 6).toInt(16) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun channelLuminance(srgb: Double): Double {
        return if (srgb <= 0.03928) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
    }

    fun contrastRatio(fgHex: String, bgHex: String): Double {
        val l1 = relativeLuminance(fgHex)
        val l2 = relativeLuminance(bgHex)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}
