package com.happypuppy.puppybounce.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WaveFairnessTest {

    @Test
    fun `stage catalog defines exactly 15 unique waves across 5 chapters`() {
        assertEquals(15, StageCatalog.stages.size)
        val numbers = StageCatalog.stages.map { it.stageNumber }.toSet()
        assertEquals(15, numbers.size)
        assertEquals((1..15).toSet(), numbers)
        val chapters = StageCatalog.stages.map { it.chapter }.toSet()
        assertEquals(setOf(1, 2, 3, 4, 5), chapters)
        for (stage in StageCatalog.stages) {
            assertTrue(stage.targetPuppies >= 6)
            assertTrue(stage.rallyVolleys in 1..3)
            assertTrue(stage.allowedBreeds.isNotEmpty())
        }
    }

    @Test
    fun `WaveScheduler rejects impossible cross-column and same-column overlaps`() {
        val scheduler = WaveScheduler(minCrossColGap = 0.52f, minSameColGap = 0.72f)
        val existing = listOf(
            ScheduledImpact(0, 2.00f),
            ScheduledImpact(1, 3.00f),
            ScheduledImpact(2, 4.00f),
        )
        assertFalse(scheduler.isFair(listOf(ScheduledImpact(1, 2.30f)), existing))
        assertFalse(scheduler.isFair(listOf(ScheduledImpact(0, 2.50f)), existing))
        assertTrue(scheduler.isFair(listOf(ScheduledImpact(2, 1.40f)), existing))
    }

    @Test
    fun `all 15 Arcade campaign waves guarantee at least 0_52s cross-column separation`() {
        for (stageIndex in 0 until StageCatalog.TOTAL_ARCADE_STAGES) {
            val stage = StageCatalog.stageAt(stageIndex)
            val scheduler = WaveScheduler(WorldConstants.MIN_CROSS_COL_GAP_ARCADE)
            val rng = SplitMix64(1000L + stageIndex)
            val allImpacts = ArrayList<ScheduledImpact>()
            var t = 0.45f

            for (i in 0 until stage.targetPuppies) {
                val tier = stage.allowedWindows[rng.nextInt(stage.allowedWindows.size)]
                val breed = stage.allowedBreeds[rng.nextInt(stage.allowedBreeds.size)]
                val launchTime = scheduler.schedulePuppyLaunch(t, tier, breed, stage.speedMultiplier)
                val impacts = scheduler.predictColumnImpacts(launchTime, tier, breed, stage.speedMultiplier)
                allImpacts.addAll(impacts)
                t = launchTime + stage.baseSpawnInterval
            }

            assertSeparationInvariant(
                label = "Arcade stage ${stage.stageNumber}",
                impacts = allImpacts,
                minCrossCol = WorldConstants.MIN_CROSS_COL_GAP_ARCADE,
                minSameCol = WorldConstants.MIN_SAME_COL_GAP,
            )
        }
    }

    @Test
    fun `500 seconds of Classic 1984 scheduling guarantees at least 0_38s cross-column separation`() {
        val scheduler = WaveScheduler(WorldConstants.MIN_CROSS_COL_GAP_CLASSIC)
        val rng = SplitMix64(4242L)
        val allImpacts = ArrayList<ScheduledImpact>()
        var t = 0.45f
        var rescuedSim = 0

        while (t < 500f) {
            val cfg = StageCatalog.classicConfig(rescuedSim)
            val tier = cfg.allowedWindows[rng.nextInt(cfg.allowedWindows.size)]
            val launchTime = scheduler.schedulePuppyLaunch(t, tier, PuppyBreed.BISCUIT, cfg.speedMultiplier)
            allImpacts.addAll(scheduler.predictColumnImpacts(launchTime, tier, PuppyBreed.BISCUIT, cfg.speedMultiplier))
            rescuedSim += 1
            t = launchTime + cfg.baseSpawnInterval
        }

        assertTrue(allImpacts.size > 300)
        assertSeparationInvariant(
            label = "Classic 1984 500s",
            impacts = allImpacts,
            minCrossCol = WorldConstants.MIN_CROSS_COL_GAP_CLASSIC,
            minSameCol = WorldConstants.MIN_SAME_COL_GAP,
        )
    }

    @Test
    fun `500 seconds of Endless Meadow scheduling guarantees at least 0_52s cross-column separation`() {
        val scheduler = WaveScheduler(WorldConstants.MIN_CROSS_COL_GAP_ARCADE)
        val rng = SplitMix64(9001L)
        val allImpacts = ArrayList<ScheduledImpact>()
        var t = 0.45f
        var rescuedSim = 0

        while (t < 500f) {
            val cfg = StageCatalog.endlessConfig(rescuedSim)
            val tier = cfg.allowedWindows[rng.nextInt(cfg.allowedWindows.size)]
            val breed = cfg.allowedBreeds[rng.nextInt(cfg.allowedBreeds.size)]
            val launchTime = scheduler.schedulePuppyLaunch(t, tier, breed, cfg.speedMultiplier)
            allImpacts.addAll(scheduler.predictColumnImpacts(launchTime, tier, breed, cfg.speedMultiplier))
            rescuedSim += 1
            t = launchTime + cfg.baseSpawnInterval
        }

        assertTrue(allImpacts.size > 300)
        assertSeparationInvariant(
            label = "Endless Meadow 500s",
            impacts = allImpacts,
            minCrossCol = WorldConstants.MIN_CROSS_COL_GAP_ARCADE,
            minSameCol = WorldConstants.MIN_SAME_COL_GAP,
        )
    }

    @Test
    fun `SplitMix64 and WaveScheduler produce identical runs for identical seeds`() {
        val e1 = BounceEngine(seed = 777L).apply { startNewRun(Ruleset.ARCADE_16BIT, 0, seed = 777L) }
        val e2 = BounceEngine(seed = 777L).apply { startNewRun(Ruleset.ARCADE_16BIT, 0, seed = 777L) }
        repeat(600) {
            e1.update(WorldConstants.FIXED_STEP)
            e2.update(WorldConstants.FIXED_STEP)
        }
        assertEquals(e1.activeFlyers.size, e2.activeFlyers.size)
        for (i in e1.activeFlyers.indices) {
            assertEquals(e1.activeFlyers[i].x, e2.activeFlyers[i].x, 0.0001f)
            assertEquals(e1.activeFlyers[i].y, e2.activeFlyers[i].y, 0.0001f)
            assertEquals(e1.activeFlyers[i].breed, e2.activeFlyers[i].breed)
        }
    }

    @Test
    fun `classic config restricts breeds to Biscuit and escalates speed smoothly`() {
        val early = StageCatalog.classicConfig(0)
        val mid = StageCatalog.classicConfig(30)
        val late = StageCatalog.classicConfig(80)
        assertEquals(listOf(PuppyBreed.BISCUIT), early.allowedBreeds)
        assertTrue(mid.speedMultiplier > early.speedMultiplier)
        assertTrue(late.speedMultiplier > mid.speedMultiplier)
        assertTrue(late.baseSpawnInterval < early.baseSpawnInterval)
    }

    @Test
    fun `endless config cycles through all 5 scenic chapters and enables golden bones`() {
        val chaptersSeen = (0..4).map { tier -> StageCatalog.endlessConfig(tier * 12).chapter }.toSet()
        assertEquals(setOf(1, 2, 3, 4, 5), chaptersSeen)
        assertTrue(StageCatalog.endlessConfig(0).boneEnabled)
    }

    private fun assertSeparationInvariant(
        label: String,
        impacts: List<ScheduledImpact>,
        minCrossCol: Float,
        minSameCol: Float,
    ) {
        val eps = 0.001f
        for (i in impacts.indices) {
            for (j in i + 1 until impacts.size) {
                val a = impacts[i]
                val b = impacts[j]
                val gap = abs(a.time - b.time)
                val minRequired = if (a.column == b.column) minSameCol else minCrossCol
                assertTrue(
                    "$label violated fairness: ($a vs $b) gap=$gap < $minRequired",
                    gap + eps >= minRequired,
                )
            }
        }
    }
}
