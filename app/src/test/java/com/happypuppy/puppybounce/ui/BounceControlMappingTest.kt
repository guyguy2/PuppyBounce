package com.happypuppy.puppybounce.ui

import com.happypuppy.puppybounce.sim.BounceSettings
import com.happypuppy.puppybounce.sim.GamePhase
import com.happypuppy.puppybounce.sim.WorldConstants
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BounceControlMappingTest {

    @Test
    fun `playfield taps and direct drag align to all 3 columns on both 16x9 and 20x9 viewports`() {
        for (worldW in listOf(960f, 1212f)) {
            val leftX = BounceControlMapping.computeWorldLeft(worldW)
            val deck = DeckLayout(leftX, worldW)

            // Playfield 3-lane taps directly on each column cushion/catch spot
            for (col in 0..2) {
                val tappedLane = BounceControlMapping.laneForTap(
                    worldX = WorldConstants.COL_X[col],
                    worldY = WorldConstants.CATCH_Y,
                    deck = deck,
                )
                assertEquals("Playfield tap at COL_X[$col] on worldW=$worldW must select column $col", col, tappedLane)
            }

            // Bottom deck 3-lane pad taps
            for (col in 0..2) {
                val pad = deck.laneTapHitRects[col]
                val tappedLane = BounceControlMapping.laneForTap(
                    worldX = pad.centerX,
                    worldY = pad.centerY,
                    deck = deck,
                )
                assertEquals("Deck pad $col tap on worldW=$worldW must select column $col", col, tappedLane)
            }

            // Direct Drag 1:1 mapping lands within magnet radius of each column
            for (col in 0..2) {
                val targetX = BounceControlMapping.directDragTargetX(WorldConstants.COL_X[col])
                assertTrue(
                    "Direct drag at COL_X[$col] on worldW=$worldW drifted to $targetX",
                    abs(targetX - WorldConstants.COL_X[col]) <= WorldConstants.DIRECT_DRAG_MAGNET_RADIUS,
                )
            }

            // Direct Drag knob center aligns directly under COL_X[0..2]
            val rail = deck.dragRailVisualRect
            val knobW = BounceControlMapping.DECK_KNOB_W
            assertEquals(WorldConstants.COL_X[0], rail.x + knobW * 0.5f, 0.01f)
            assertEquals(WorldConstants.COL_X[2], rail.right - knobW * 0.5f, 0.01f)

            // L/R Buttons split symmetrically around camera center 480f
            assertEquals(-1, BounceControlMapping.leftRightStepDelta(deck.leftStepHitRect.centerX, deck.leftStepHitRect.centerY, deck))
            assertEquals(1, BounceControlMapping.leftRightStepDelta(deck.rightStepHitRect.centerX, deck.rightStepHitRect.centerY, deck))
            assertEquals(-1, BounceControlMapping.leftRightStepDelta(400f, 220f, deck))
            assertEquals(0, BounceControlMapping.leftRightStepDelta(480f, 220f, deck))
            assertEquals(1, BounceControlMapping.leftRightStepDelta(560f, 220f, deck))
        }
    }

    @Test
    fun `effectiveReducedMotion honors either user toggle or system animator_duration_scale`() {
        assertFalse(BounceSettings(reducedMotion = false).effectiveReducedMotion(systemReducedMotion = false))
        assertTrue(BounceSettings(reducedMotion = true).effectiveReducedMotion(systemReducedMotion = false))
        assertTrue(BounceSettings(reducedMotion = false).effectiveReducedMotion(systemReducedMotion = true))
        assertTrue(BounceSettings(reducedMotion = true).effectiveReducedMotion(systemReducedMotion = true))
    }

    @Test
    fun `title modal renders underneath fading splash backdrop during two-stage reveal`() {
        val splash = StartupSplashController()
        assertFalse(BounceControlMapping.shouldRenderTitleModal(GamePhase.INTRO, splash.isRevealingUnderlying))

        // Step into second half of fade-out where isRevealingUnderlying == true while isActive == true
        repeat(26) { splash.step(0.05f, reducedMotion = false) }
        assertTrue(splash.isActive)
        assertTrue(splash.isRevealingUnderlying)
        assertTrue(BounceControlMapping.shouldRenderTitleModal(GamePhase.INTRO, splash.isRevealingUnderlying))
        assertTrue(BounceControlMapping.shouldRenderTitleModal(GamePhase.READY, false))
        assertFalse(BounceControlMapping.shouldRenderTitleModal(GamePhase.PLAYING, false))
    }
}
