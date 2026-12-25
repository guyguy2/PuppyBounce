package com.happypuppy.puppybounce.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcPhysicsTest {

    @Test
    fun `solveArc lands precisely at Column 0 from all three treehouse windows`() {
        for (tier in 0..2) {
            val startY = WorldConstants.WINDOW_Y[tier]
            val dur = ArcPhysics.hopDuration(0, PuppyBreed.BISCUIT, 1.0f, tier)
            val arc = ArcPhysics.solveArc(
                startX = WorldConstants.LAUNCH_X,
                startY = startY,
                endX = WorldConstants.COL_X[0],
                endY = WorldConstants.CATCH_Y,
                duration = dur,
            )
            val end = ArcPhysics.evaluatePosition(WorldConstants.LAUNCH_X, startY, arc.vx, arc.vy0, dur)
            assertEquals("tier=$tier X mismatch", WorldConstants.COL_X[0], end.x, 0.01f)
            assertEquals("tier=$tier Y mismatch", WorldConstants.CATCH_Y, end.y, 0.01f)
            assertTrue("tier=$tier must descend on arrival (vy=${end.vy})", end.vy < -150f)
        }
    }

    @Test
    fun `solveArc lands precisely across Columns 0 to 1 to 2 to Rescue Wagon`() {
        val breed = PuppyBreed.FLUFFY
        val leg1Dur = ArcPhysics.hopDuration(1, breed, 1.0f)
        val arc1 = ArcPhysics.solveArc(WorldConstants.COL_X[0], WorldConstants.CATCH_Y, WorldConstants.COL_X[1], WorldConstants.CATCH_Y, leg1Dur)
        val end1 = ArcPhysics.evaluatePosition(WorldConstants.COL_X[0], WorldConstants.CATCH_Y, arc1.vx, arc1.vy0, leg1Dur)
        assertEquals(WorldConstants.COL_X[1], end1.x, 0.01f)
        assertEquals(WorldConstants.CATCH_Y, end1.y, 0.01f)
        assertTrue(end1.vy < -150f)

        val leg2Dur = ArcPhysics.hopDuration(2, breed, 1.0f)
        val arc2 = ArcPhysics.solveArc(WorldConstants.COL_X[1], WorldConstants.CATCH_Y, WorldConstants.COL_X[2], WorldConstants.CATCH_Y, leg2Dur)
        val end2 = ArcPhysics.evaluatePosition(WorldConstants.COL_X[1], WorldConstants.CATCH_Y, arc2.vx, arc2.vy0, leg2Dur)
        assertEquals(WorldConstants.COL_X[2], end2.x, 0.01f)
        assertEquals(WorldConstants.CATCH_Y, end2.y, 0.01f)

        val leg3Dur = ArcPhysics.hopDuration(3, breed, 1.0f)
        val arc3 = ArcPhysics.solveArc(WorldConstants.COL_X[2], WorldConstants.CATCH_Y, WorldConstants.GOAL_X, WorldConstants.GOAL_Y, leg3Dur)
        val end3 = ArcPhysics.evaluatePosition(WorldConstants.COL_X[2], WorldConstants.CATCH_Y, arc3.vx, arc3.vy0, leg3Dur)
        assertEquals(WorldConstants.GOAL_X, end3.x, 0.01f)
        assertEquals(WorldConstants.GOAL_Y, end3.y, 0.01f)
    }

    @Test
    fun `arc apex remains safely below top HUD bar across all chapters and breeds`() {
        for (breed in PuppyBreed.entries) {
            for (speed in listOf(0.92f, 1.18f, 1.38f)) {
                val dur = ArcPhysics.hopDuration(0, breed, speed, windowTier = 0)
                val arc = ArcPhysics.solveArc(WorldConstants.LAUNCH_X, WorldConstants.WINDOW_Y[0], WorldConstants.COL_X[0], WorldConstants.CATCH_Y, dur)
                var maxY = 0f
                var t = 0f
                while (t <= dur) {
                    val sample = ArcPhysics.evaluatePosition(WorldConstants.LAUNCH_X, WorldConstants.WINDOW_Y[0], arc.vx, arc.vy0, t)
                    if (sample.y > maxY) maxY = sample.y
                    t += 0.01f
                }
                assertTrue("Apex $maxY intrudes into HUD >= ${WorldConstants.HUD_BOTTOM_Y}", maxY < WorldConstants.HUD_BOTTOM_Y - 8f)
            }
        }
    }

    @Test
    fun `corgi has brisker hops than biscuit and fluffy has floatier hops`() {
        val corgi = ArcPhysics.hopDuration(1, PuppyBreed.CORGI, 1.0f)
        val biscuit = ArcPhysics.hopDuration(1, PuppyBreed.BISCUIT, 1.0f)
        val fluffy = ArcPhysics.hopDuration(1, PuppyBreed.FLUFFY, 1.0f)
        assertTrue(corgi < biscuit)
        assertTrue(biscuit < fluffy)
    }

    @Test
    fun `marshmallow half width scales cleanly across rulesets and Golden Squeaky Bone buff`() {
        val classic = ArcPhysics.marshmallowHalfWidth(Ruleset.CLASSIC_1984, wideBoneActive = false)
        val arcade = ArcPhysics.marshmallowHalfWidth(Ruleset.ARCADE_16BIT, wideBoneActive = false)
        val wide = ArcPhysics.marshmallowHalfWidth(Ruleset.ARCADE_16BIT, wideBoneActive = true)
        assertTrue(classic < arcade)
        assertTrue(wide >= arcade * 1.34f)
    }

    @Test
    fun `evaluateCatch rejects ascending flyers even inside catch box`() {
        val res = ArcPhysics.evaluateCatch(
            flyerX = 300f,
            flyerY = 112f,
            flyerVy = 120f,
            marshmallowX = 300f,
            halfWidth = 56f,
            ruleset = Ruleset.ARCADE_16BIT,
        )
        assertEquals(CatchResult.MISS, res)
    }

    @Test
    fun `evaluateCatch rejects descending flyers outside vertical catch window`() {
        val tooHigh = ArcPhysics.evaluateCatch(300f, 150f, -200f, 300f, 56f, Ruleset.ARCADE_16BIT)
        val tooLow = ArcPhysics.evaluateCatch(300f, 92f, -200f, 300f, 56f, Ruleset.ARCADE_16BIT)
        assertEquals(CatchResult.MISS, tooHigh)
        assertEquals(CatchResult.MISS, tooLow)
    }

    @Test
    fun `evaluateCatch detects clean catch vs edge save in Arcade and strict catch in Classic`() {
        val hwArcade = ArcPhysics.marshmallowHalfWidth(Ruleset.ARCADE_16BIT, false)
        assertEquals(
            CatchResult.CLEAN_CATCH,
            ArcPhysics.evaluateCatch(310f, 112f, -250f, 300f, hwArcade, Ruleset.ARCADE_16BIT),
        )
        assertEquals(
            CatchResult.EDGE_SAVE,
            ArcPhysics.evaluateCatch(350f, 112f, -250f, 300f, hwArcade, Ruleset.ARCADE_16BIT),
        )
        val hwClassic = ArcPhysics.marshmallowHalfWidth(Ruleset.CLASSIC_1984, false)
        assertEquals(
            CatchResult.CLEAN_CATCH,
            ArcPhysics.evaluateCatch(344f, 112f, -250f, 300f, hwClassic, Ruleset.CLASSIC_1984),
        )
        assertEquals(
            CatchResult.MISS,
            ArcPhysics.evaluateCatch(348f, 112f, -250f, 300f, hwClassic, Ruleset.CLASSIC_1984),
        )
    }

    @Test
    fun `balloon mama bat arc clears sky cleanly from rescue wagon to Rascal balcony`() {
        val dur = WorldConstants.MAMA_BAT_DURATION
        val arc = ArcPhysics.solveArc(WorldConstants.GOAL_X, WorldConstants.GOAL_Y, WorldConstants.RASCAL_X, WorldConstants.RASCAL_Y, dur)
        val end = ArcPhysics.evaluatePosition(WorldConstants.GOAL_X, WorldConstants.GOAL_Y, arc.vx, arc.vy0, dur)
        assertEquals(WorldConstants.RASCAL_X, end.x, 0.01f)
        assertEquals(WorldConstants.RASCAL_Y, end.y, 0.01f)
    }

    @Test
    fun `evaluatePositionInto matches evaluatePosition and StageCatalog reuses cached dynamic configs`() {
        val dur = ArcPhysics.hopDuration(0, PuppyBreed.BISCUIT, 1.0f, 1)
        val arc = ArcPhysics.solveArc(WorldConstants.LAUNCH_X, WorldConstants.WINDOW_Y[1], WorldConstants.COL_X[0], WorldConstants.CATCH_Y, dur)
        val expected = ArcPhysics.evaluatePosition(WorldConstants.LAUNCH_X, WorldConstants.WINDOW_Y[1], arc.vx, arc.vy0, dur * 0.5f)
        val out = MutableArcSample()
        ArcPhysics.evaluatePositionInto(WorldConstants.LAUNCH_X, WorldConstants.WINDOW_Y[1], arc.vx, arc.vy0, dur * 0.5f, out)

        assertEquals(expected.x, out.x, 0.0001f)
        assertEquals(expected.y, out.y, 0.0001f)
        assertEquals(expected.vy, out.vy, 0.0001f)

        assertTrue("Classic tier configs must be cached without per-step allocation", StageCatalog.classicConfig(0) === StageCatalog.classicConfig(9))
        assertTrue("Endless tier configs must be cached without per-step allocation", StageCatalog.endlessConfig(0) === StageCatalog.endlessConfig(11))
    }
}
