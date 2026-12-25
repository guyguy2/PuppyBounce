package com.happypuppy.puppybounce.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PuppyRescueAndNapTest {

    /**
     * Helper bot that always moves the marshmallow under the lowest descending flyer.
     */
    private fun autoTrackNextCatch(engine: BounceEngine) {
        val next = engine.activeFlyers
            .filter { it.active && it.targetColumn in 0..2 }
            .minByOrNull { it.arcDuration - it.arcElapsed }
        if (next != null) {
            engine.snapToColumn(next.targetColumn)
        }
    }

    @Test
    fun `3-bounce rescue delivers puppy into Mama Biscuit Rescue Wagon and awards combo`() {
        val engine = BounceEngine(seed = 101L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 0, seed = 101L)
        val events = ArrayList<BounceEvent>()
        var bouncesObserved = 0
        var rescuedObserved = 0

        for (step in 0 until 600) {
            autoTrackNextCatch(engine)
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            bouncesObserved += events.count { it is BounceEvent.PupBounced }
            rescuedObserved += events.count { it is BounceEvent.PupRescued }
            if (rescuedObserved >= 1) break
        }

        assertTrue("Expected at least 3 bounces for first rescue, got $bouncesObserved", bouncesObserved >= 3)
        assertEquals(1, rescuedObserved)
        assertEquals(1, engine.rescuedInWave)
        assertEquals(2, engine.combo)
        assertTrue(engine.score >= 130)
        assertEquals(0, engine.napPillowsUsed)
    }

    @Test
    fun `combo multiplier caps cleanly at x5 across consecutive rescues`() {
        val engine = BounceEngine(seed = 202L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 1, seed = 202L)

        for (step in 0 until 3000) {
            autoTrackNextCatch(engine)
            engine.update(WorldConstants.FIXED_STEP)
            if (engine.rescuedInWave >= 6) break
        }

        assertTrue(engine.rescuedInWave >= 6)
        assertEquals(WorldConstants.MAX_COMBO, engine.combo)
    }

    @Test
    fun `all 4 puppy breeds have distinct scoring and Pug carries Golden Bone charge`() {
        assertEquals(10, PuppyBreed.BISCUIT.bouncePts)
        assertEquals(15, PuppyBreed.FLUFFY.bouncePts)
        assertEquals(20, PuppyBreed.CORGI.bouncePts)
        assertEquals(15, PuppyBreed.PUG.bouncePts)
        assertEquals(1, PuppyBreed.PUG.boneCharge)
        assertEquals(0, PuppyBreed.BISCUIT.boneCharge)
    }

    @Test
    fun `Golden Squeaky Bone expands marshmallow width to 1_35x for 6_0 seconds and expires cleanly`() {
        val engine = BounceEngine(seed = 303L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 2, seed = 303L)
        val baseWidth = engine.activeMarshmallowHalfWidth

        val events = ArrayList<BounceEvent>()
        engine.spawnGoldenBone(events, targetColumn = 1)
        assertTrue(events.any { it is BounceEvent.BoneSpawned })

        engine.snapToColumn(1)
        var pickedUp = false
        for (step in 0 until 200) {
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            if (events.any { it is BounceEvent.BonePickedUp }) {
                pickedUp = true
                break
            }
        }

        assertTrue(pickedUp)
        assertTrue(engine.wideBoneActive)
        assertEquals(WorldConstants.MARSHMALLOW_HALF_W_WIDE, engine.activeMarshmallowHalfWidth, 0.01f)
        assertTrue(engine.activeMarshmallowHalfWidth >= baseWidth * 1.34f)

        // Advance 6.1 seconds and confirm wide buff expires cleanly
        repeat(370) {
            autoTrackNextCatch(engine)
            engine.update(WorldConstants.FIXED_STEP)
        }
        assertFalse(engine.wideBoneActive)
        assertEquals(baseWidth, engine.activeMarshmallowHalfWidth, 0.01f)
    }

    @Test
    fun `missed puppy triggers zero-harm flower cushion boing giggle and cozy nap pillow`() {
        val engine = BounceEngine(seed = 404L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 0, seed = 404L)
        // Park marshmallow in Column 2 so Column 0 puppy lands softly on flower cushion
        engine.snapToColumn(2)

        val events = ArrayList<BounceEvent>()
        var boingSeen = false
        var giggleSeen = false
        var tuckedSeen = false

        for (step in 0 until 400) {
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            if (events.any { it is BounceEvent.CushionBoing }) {
                boingSeen = true
                assertTrue(engine.activeCushionEvents.all { it.isUnharmed })
            }
            if (events.any { it is BounceEvent.CushionGiggle }) giggleSeen = true
            if (events.any { it is BounceEvent.CushionNapTucked }) {
                tuckedSeen = true
                break
            }
        }

        assertTrue(boingSeen)
        assertTrue(giggleSeen)
        assertTrue(tuckedSeen)
        assertEquals(1, engine.napPillowsUsed)
        assertEquals(1, engine.snoozingPups.size)
        assertEquals(1, engine.combo)
        assertEquals(GamePhase.PLAYING, engine.phase)
    }

    @Test
    fun `5 cushion naps in Arcade transition cleanly to NAPTIME_OVER`() {
        val engine = BounceEngine(seed = 505L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 2, seed = 505L)
        engine.snapToColumn(2) // Leave Column 0 open for soft flower-cushion naps

        val events = ArrayList<BounceEvent>()
        var naptimeReached = false
        for (step in 0 until 2400) {
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            if (events.any { it is BounceEvent.NaptimeReached }) {
                naptimeReached = true
                break
            }
        }

        assertTrue(naptimeReached)
        assertEquals(GamePhase.NAPTIME_OVER, engine.phase)
        assertEquals(WorldConstants.ARCADE_MAX_NAP_PILLOWS, engine.napPillowsUsed)
        assertEquals(5, engine.snoozingPups.size)
    }

    @Test
    fun `3 cushion naps in Classic 1984 transition cleanly to NAPTIME_OVER`() {
        val engine = BounceEngine(seed = 606L)
        engine.startNewRun(Ruleset.CLASSIC_1984, startStageIndex = 0, seed = 606L)
        engine.snapToColumn(2)

        for (step in 0 until 2000) {
            engine.update(WorldConstants.FIXED_STEP)
            if (engine.phase == GamePhase.NAPTIME_OVER) break
        }

        assertEquals(GamePhase.NAPTIME_OVER, engine.phase)
        assertEquals(WorldConstants.CLASSIC_MAX_NAP_PILLOWS, engine.napPillowsUsed)
        assertEquals(3, engine.snoozingPups.size)
    }

    @Test
    fun `clearing a wave with zero cushion naps awards Wide Awake bonus and fluffs one pillow`() {
        val engine = BounceEngine(seed = 707L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 0, seed = 707L)
        engine.snapToColumn(2)

        // Intentionally take 1 cute nap in Stage 1 first
        for (step in 0 until 300) {
            engine.update(WorldConstants.FIXED_STEP)
            if (engine.napPillowsUsed >= 1) break
        }
        assertEquals(1, engine.napPillowsUsed)

        // Now rescue the remaining puppies and pop the balloon to clear Stage 1
        for (step in 0 until 3000) {
            autoTrackNextCatch(engine)
            engine.update(WorldConstants.FIXED_STEP)
            if (engine.phase == GamePhase.STAGE_CLEAR) break
        }
        assertEquals(GamePhase.STAGE_CLEAR, engine.phase)
        assertEquals(1, engine.napPillowsUsed)

        // Advance to Stage 2 and clear with ZERO naps -> should award +250 and fluff pillow back open
        engine.advanceToNextWave()
        val events = ArrayList<BounceEvent>()
        var stageClearedEvent: BounceEvent.StageCleared? = null
        for (step in 0 until 3500) {
            autoTrackNextCatch(engine)
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            stageClearedEvent = events.filterIsInstance<BounceEvent.StageCleared>().firstOrNull()
            if (engine.phase == GamePhase.STAGE_CLEAR) break
        }

        assertEquals(GamePhase.STAGE_CLEAR, engine.phase)
        assertEquals(WorldConstants.WIDE_AWAKE_BONUS, stageClearedEvent?.wideAwakeBonus)
        assertTrue(stageClearedEvent?.pillowFluffed == true)
        assertEquals(0, engine.napPillowsUsed)
    }

    @Test
    fun `pauseGame freezes simulation state until resumeGame`() {
        val engine = BounceEngine(seed = 808L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, 0, seed = 808L)
        repeat(40) { engine.update(WorldConstants.FIXED_STEP) }
        val timeBeforePause = engine.simTime
        val scoreBeforePause = engine.score

        engine.pauseGame()
        assertEquals(GamePhase.PAUSED, engine.phase)
        repeat(60) { engine.update(WorldConstants.FIXED_STEP) }
        assertEquals(timeBeforePause, engine.simTime, 0.0001f)
        assertEquals(scoreBeforePause, engine.score)

        engine.resumeGame()
        assertEquals(GamePhase.PLAYING, engine.phase)
        engine.update(WorldConstants.FIXED_STEP)
        assertTrue(engine.simTime > timeBeforePause)
    }

    @Test
    fun `large delta time spikes are clamped to MAX_DT and max 4 substeps`() {
        val engine = BounceEngine(seed = 909L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, 0, seed = 909L)
        engine.update(5.0f)
        // Clamped dt = 0.05s -> at 1/60s = 0.01667s/step, max 3 steps fit in 0.05s (< 4)
        assertTrue("simTime should be <= 0.055s but was ${engine.simTime}", engine.simTime <= 0.055f)
        assertEquals(GamePhase.PLAYING, engine.phase)
    }

    @Test
    fun `direct drag snaps smoothly to column centers within magnet radius and clamps bounds`() {
        val engine = BounceEngine(seed = 111L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, 0)

        engine.setDirectDragX(100f)
        assertEquals(WorldConstants.COL_X[0], engine.marshmallowX, 0.01f)
        assertEquals(0, engine.activeColumn)

        engine.setDirectDragX(510f) // within 16u magnet of 500
        assertEquals(WorldConstants.COL_X[1], engine.marshmallowX, 0.01f)
        assertEquals(1, engine.activeColumn)

        engine.setDirectDragX(620f) // between col 1 and 2
        assertEquals(620f, engine.marshmallowX, 0.01f)

        engine.setDirectDragX(900f)
        assertEquals(WorldConstants.COL_X[2], engine.marshmallowX, 0.01f)
        assertEquals(2, engine.activeColumn)
    }

    @Test
    fun `stepColumn and snapToColumn emit LaneMoved events and clamp to 0_2`() {
        val engine = BounceEngine()
        engine.startNewRun(Ruleset.ARCADE_16BIT, 0)
        val events = ArrayList<BounceEvent>()

        engine.stepColumn(-1, events)
        assertEquals(0, engine.activeColumn)
        engine.stepColumn(-1, events)
        assertEquals(0, engine.activeColumn) // already at 0, no duplicate move
        engine.snapToColumn(2, events)
        assertEquals(2, engine.activeColumn)
        assertEquals(2, events.count { it is BounceEvent.LaneMoved })
    }

    @Test
    fun `returnToReady clears active flyers and restores READY phase`() {
        val engine = BounceEngine()
        engine.startNewRun(Ruleset.ARCADE_16BIT, 0)
        repeat(60) { engine.update(WorldConstants.FIXED_STEP) }
        assertTrue(engine.activeFlyers.isNotEmpty())

        engine.returnToReady()
        assertEquals(GamePhase.READY, engine.phase)
        assertTrue(engine.activeFlyers.isEmpty())
    }

    @Test
    fun `totalPuppiesRescued accumulates lifetime total across runs instead of single-run max`() {
        val engine = BounceEngine(seed = 1010L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 0, seed = 1010L)
        for (step in 0 until 2000) {
            autoTrackNextCatch(engine)
            engine.update(WorldConstants.FIXED_STEP)
            if (engine.totalRescuedInRun >= 2) break
        }
        assertEquals(2, engine.totalRescuedInRun)
        assertEquals(2, engine.progress.totalPuppiesRescued)

        // Start a second run and rescue 1 puppy; lifetime total must accumulate to 3 (not stay at max(2, 1) = 2)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 0, seed = 2020L)
        for (step in 0 until 1500) {
            autoTrackNextCatch(engine)
            engine.update(WorldConstants.FIXED_STEP)
            if (engine.totalRescuedInRun >= 1) break
        }
        assertEquals(1, engine.totalRescuedInRun)
        assertEquals(3, engine.progress.totalPuppiesRescued)
    }
}
