package com.happypuppy.puppybounce.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfettiRallyTest {

    private fun autoTrackNextCatch(engine: BounceEngine) {
        val next = engine.activeFlyers
            .filter { it.active && it.targetColumn in 0..2 }
            .minByOrNull { it.arcDuration - it.arcElapsed }
        if (next != null) {
            engine.snapToColumn(next.targetColumn)
        }
    }

    @Test
    fun `Confetti Balloon launches automatically once stage target puppies are rescued`() {
        val engine = BounceEngine(seed = 1234L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 0, seed = 1234L)
        val events = ArrayList<BounceEvent>()
        var balloonLaunched = false

        for (step in 0 until 2500) {
            autoTrackNextCatch(engine)
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            if (events.any { it is BounceEvent.BalloonLaunched }) {
                balloonLaunched = true
                break
            }
        }

        assertTrue(balloonLaunched)
        assertTrue(engine.activeFlyers.any { it.kind == FlyerKind.CONFETTI_BALLOON })
    }

    @Test
    fun `Chapter 1 Confetti Balloon clears wave after 1 Mama Biscuit bat to Rascal balcony`() {
        val engine = BounceEngine(seed = 2345L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 0, seed = 2345L)
        val events = ArrayList<BounceEvent>()
        var mamaBatCount = 0
        var popCount = 0

        for (step in 0 until 3000) {
            autoTrackNextCatch(engine)
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            mamaBatCount += events.count { it is BounceEvent.BalloonMamaBat }
            popCount += events.count { it is BounceEvent.BalloonRascalPop }
            if (engine.phase == GamePhase.STAGE_CLEAR) break
        }

        assertEquals(GamePhase.STAGE_CLEAR, engine.phase)
        assertEquals(1, mamaBatCount)
        assertEquals(1, popCount)
        assertEquals(2, engine.progress.highestUnlockedStage)
    }

    @Test
    fun `Chapter 3 Confetti Balloon requires 2-volley rally before popping`() {
        val engine = BounceEngine(seed = 3456L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 6, seed = 3456L) // Ch3 W1 (rallyVolleys = 2)
        val events = ArrayList<BounceEvent>()
        var mamaBatCount = 0
        var rascalReturnCount = 0
        var popCount = 0

        for (step in 0 until 4500) {
            autoTrackNextCatch(engine)
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            mamaBatCount += events.count { it is BounceEvent.BalloonMamaBat }
            rascalReturnCount += events.count { it is BounceEvent.BalloonRascalReturn }
            popCount += events.count { it is BounceEvent.BalloonRascalPop }
            if (engine.phase == GamePhase.STAGE_CLEAR) break
        }

        assertEquals(GamePhase.STAGE_CLEAR, engine.phase)
        assertEquals(2, mamaBatCount)
        assertEquals(1, rascalReturnCount)
        assertEquals(1, popCount)
    }

    @Test
    fun `Chapter 5 Confetti Balloon requires 3-volley rally before popping`() {
        val engine = BounceEngine(seed = 4567L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 12, seed = 4567L) // Ch5 W1 (rallyVolleys = 3)
        val events = ArrayList<BounceEvent>()
        var mamaBatCount = 0
        var rascalReturnCount = 0
        var popCount = 0

        for (step in 0 until 6000) {
            autoTrackNextCatch(engine)
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            mamaBatCount += events.count { it is BounceEvent.BalloonMamaBat }
            rascalReturnCount += events.count { it is BounceEvent.BalloonRascalReturn }
            popCount += events.count { it is BounceEvent.BalloonRascalPop }
            if (engine.phase == GamePhase.STAGE_CLEAR) break
        }

        assertEquals(GamePhase.STAGE_CLEAR, engine.phase)
        assertEquals(3, mamaBatCount)
        assertEquals(2, rascalReturnCount)
        assertEquals(1, popCount)
    }

    @Test
    fun `missed Confetti Balloon pops harmlessly on flower cushion with zero Nap Pillows consumed`() {
        val engine = BounceEngine(seed = 5678L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 0, seed = 5678L)
        val events = ArrayList<BounceEvent>()

        // Trigger balloon directly and park marshmallow away in Column 2
        engine.launchConfettiBalloon(events)
        engine.snapToColumn(2)

        var cushionPopSeen = false
        for (step in 0 until 200) {
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            if (events.any { it is BounceEvent.BalloonCushionPop }) {
                cushionPopSeen = true
                break
            }
        }

        assertTrue(cushionPopSeen)
        assertEquals(0, engine.napPillowsUsed)
        assertEquals(GamePhase.PLAYING, engine.phase)
    }

    @Test
    fun `missed Confetti Balloon retries cleanly after 1_2 seconds so wave always resolves`() {
        val engine = BounceEngine(seed = 6789L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 0, seed = 6789L)
        val events = ArrayList<BounceEvent>()

        engine.launchConfettiBalloon(events)
        engine.snapToColumn(2)

        var cushionPopSeen = false
        var retryLaunched = false
        for (step in 0 until 300) {
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            if (events.any { it is BounceEvent.BalloonCushionPop }) cushionPopSeen = true
            if (cushionPopSeen && events.any { it is BounceEvent.BalloonLaunched }) {
                retryLaunched = true
                break
            }
        }

        assertTrue(cushionPopSeen)
        assertTrue(retryLaunched)
        assertEquals(0, engine.napPillowsUsed)
    }

    @Test
    fun `Confetti Balloon pop awards 300 bonus points`() {
        val engine = BounceEngine(seed = 7890L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = 0, seed = 7890L)
        val events = ArrayList<BounceEvent>()
        var popEvent: BounceEvent.BalloonRascalPop? = null

        for (step in 0 until 3000) {
            autoTrackNextCatch(engine)
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            val p = events.filterIsInstance<BounceEvent.BalloonRascalPop>().firstOrNull()
            if (p != null) {
                popEvent = p
                break
            }
        }

        assertEquals(WorldConstants.BALLOON_POP_BONUS, popEvent?.bonusPoints)
    }

    @Test
    fun `Endless Meadow triggers periodic Confetti Balloon rallies every 12 rescues without stopping play`() {
        val engine = BounceEngine(seed = 8901L)
        engine.startNewRun(Ruleset.ENDLESS_MEADOW, startStageIndex = 0, seed = 8901L)
        val events = ArrayList<BounceEvent>()
        var balloonPoppedInEndless = false

        for (step in 0 until 6000) {
            autoTrackNextCatch(engine)
            events.clear()
            engine.update(WorldConstants.FIXED_STEP, events)
            if (events.any { it is BounceEvent.BalloonRascalPop }) {
                balloonPoppedInEndless = true
                break
            }
        }

        assertTrue(balloonPoppedInEndless)
        assertEquals(GamePhase.PLAYING, engine.phase)
        assertTrue(engine.totalRescuedInRun >= 12)
    }

    @Test
    fun `clearing Stage 15 finale and advancing replays Stage 15 instead of wrapping to Stage 1`() {
        val finaleIndex = StageCatalog.TOTAL_ARCADE_STAGES - 1
        val engine = BounceEngine(seed = 9012L)
        engine.startNewRun(Ruleset.ARCADE_16BIT, startStageIndex = finaleIndex, seed = 9012L)

        for (step in 0 until 9000) {
            autoTrackNextCatch(engine)
            engine.update(WorldConstants.FIXED_STEP)
            if (engine.phase == GamePhase.STAGE_CLEAR) break
        }
        assertEquals(GamePhase.STAGE_CLEAR, engine.phase)
        assertEquals(finaleIndex, engine.currentStageIndex)

        engine.advanceToNextWave()
        assertEquals(GamePhase.PLAYING, engine.phase)
        assertEquals(
            "PLAY FINALE AGAIN CTA must replay Stage 15 (index $finaleIndex), not wrap to Stage 1",
            finaleIndex,
            engine.currentStageIndex,
        )
    }
}
