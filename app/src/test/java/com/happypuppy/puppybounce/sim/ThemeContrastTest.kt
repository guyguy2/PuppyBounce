package com.happypuppy.puppybounce.sim

import com.happypuppy.puppybounce.ui.BounceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {

    @Test
    fun `primary text meets WCAG 4_5 to 1 across all Option A dark surfaces`() {
        val onCanvas = BounceTheme.contrastRatio(BounceTheme.TEXT_PRIMARY_HEX, BounceTheme.BG_CANVAS_HEX)
        val onHud = BounceTheme.contrastRatio(BounceTheme.TEXT_PRIMARY_HEX, BounceTheme.SURFACE_HUD_HEX)
        val onElevated = BounceTheme.contrastRatio(BounceTheme.TEXT_PRIMARY_HEX, BounceTheme.SURFACE_CARD_ELEVATED_HEX)

        assertTrue("onCanvas $onCanvas < 4.5", onCanvas >= 4.5)
        assertTrue("onHud $onHud < 4.5", onHud >= 4.5)
        assertTrue("onElevated $onElevated < 4.5", onElevated >= 4.5)
    }

    @Test
    fun `secondary text meets WCAG 4_5 to 1 across HUD and elevated cards`() {
        val onCanvas = BounceTheme.contrastRatio(BounceTheme.TEXT_SECONDARY_HEX, BounceTheme.BG_CANVAS_HEX)
        val onHud = BounceTheme.contrastRatio(BounceTheme.TEXT_SECONDARY_HEX, BounceTheme.SURFACE_HUD_HEX)
        val onElevated = BounceTheme.contrastRatio(BounceTheme.TEXT_SECONDARY_HEX, BounceTheme.SURFACE_CARD_ELEVATED_HEX)

        assertTrue("secondary onCanvas $onCanvas < 4.5", onCanvas >= 4.5)
        assertTrue("secondary onHud $onHud < 4.5", onHud >= 4.5)
        assertTrue("secondary onElevated $onElevated < 4.5", onElevated >= 4.5)
    }

    @Test
    fun `dark button text meets WCAG 4_5 to 1 on primary, warn, and success CTA fills`() {
        val onCyan = BounceTheme.contrastRatio(BounceTheme.BUTTON_TEXT_DARK_HEX, BounceTheme.ACCENT_PRIMARY_HEX)
        val onAmber = BounceTheme.contrastRatio(BounceTheme.BUTTON_TEXT_DARK_HEX, BounceTheme.ACCENT_WARN_HEX)
        val onEmerald = BounceTheme.contrastRatio(BounceTheme.BUTTON_TEXT_DARK_HEX, BounceTheme.ACCENT_SUCCESS_HEX)

        assertTrue("dark text on cyan $onCyan < 4.5", onCyan >= 4.5)
        assertTrue("dark text on amber $onAmber < 4.5", onAmber >= 4.5)
        assertTrue("dark text on emerald $onEmerald < 4.5", onEmerald >= 4.5)
    }

    @Test
    fun `UI accent colors meet WCAG 3_0 to 1 on dark HUD surfaces`() {
        val cyan = BounceTheme.contrastRatio(BounceTheme.ACCENT_PRIMARY_HEX, BounceTheme.SURFACE_HUD_HEX)
        val warn = BounceTheme.contrastRatio(BounceTheme.ACCENT_WARN_HEX, BounceTheme.SURFACE_HUD_HEX)
        val danger = BounceTheme.contrastRatio(BounceTheme.ACCENT_DANGER_HEX, BounceTheme.SURFACE_HUD_HEX)
        val success = BounceTheme.contrastRatio(BounceTheme.ACCENT_SUCCESS_HEX, BounceTheme.SURFACE_HUD_HEX)

        assertTrue("cyan $cyan < 3.0", cyan >= 3.0)
        assertTrue("warn $warn < 3.0", warn >= 3.0)
        assertTrue("danger $danger < 3.0", danger >= 3.0)
        assertTrue("success $success < 3.0", success >= 3.0)
    }

    @Test
    fun `touch minimum and spacing constants uphold Android accessibility floor`() {
        assertTrue(BounceTheme.TOUCH_MIN >= 48f)
        assertTrue(BounceTheme.PHYSICAL_TOUCH_MIN >= 64f)
        assertTrue(BounceTheme.SPACE_SM >= 8f)
        assertEquals(52f, WorldConstants.HUD_HEIGHT, 0.01f)
    }

    @Test
    fun `control deck text and fill pairs meet WCAG 4_5 to 1 contrast`() {
        val activePadContrast = BounceTheme.contrastRatio(
            BounceTheme.TEXT_PRIMARY_HEX,
            BounceTheme.DECK_PAD_ACTIVE_HEX,
        )
        val inactivePadPrimary = BounceTheme.contrastRatio(
            BounceTheme.TEXT_PRIMARY_HEX,
            BounceTheme.DECK_PAD_HEX,
        )
        val inactivePadSecondary = BounceTheme.contrastRatio(
            BounceTheme.TEXT_SECONDARY_HEX,
            BounceTheme.DECK_PAD_HEX,
        )
        val dragKnobContrast = BounceTheme.contrastRatio(
            BounceTheme.BUTTON_TEXT_DARK_HEX,
            BounceTheme.ACCENT_PRIMARY_HEX,
        )

        assertTrue("active deck pad text contrast $activePadContrast < 4.5", activePadContrast >= 4.5)
        assertTrue("inactive deck pad primary contrast $inactivePadPrimary < 4.5", inactivePadPrimary >= 4.5)
        assertTrue("inactive deck pad secondary contrast $inactivePadSecondary < 4.5", inactivePadSecondary >= 4.5)
        assertTrue("drag knob text contrast $dragKnobContrast < 4.5", dragKnobContrast >= 4.5)
    }
}
