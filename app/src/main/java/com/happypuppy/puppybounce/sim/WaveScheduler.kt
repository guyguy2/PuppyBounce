package com.happypuppy.puppybounce.sim

import kotlin.math.abs

data class ScheduledImpact(
    val column: Int,
    val time: Float,
)

/**
 * Deterministic launch scheduler proving minimum cross-column and same-column
 * landing separation so two distant puppies never demand an impossible catch.
 * Pure Kotlin (zero android.* or com.badlogic.gdx.* imports).
 */
class WaveScheduler(
    private val minCrossColGap: Float = WorldConstants.MIN_CROSS_COL_GAP_ARCADE,
    private val minSameColGap: Float = WorldConstants.MIN_SAME_COL_GAP,
) {
    private val activeImpacts = ArrayList<ScheduledImpact>(32)

    fun clear() {
        activeImpacts.clear()
    }

    fun pruneBefore(simTime: Float) {
        var i = activeImpacts.size - 1
        while (i >= 0) {
            if (activeImpacts[i].time < simTime - 0.1f) {
                activeImpacts.removeAt(i)
            }
            i--
        }
    }

    fun activeImpactsSnapshot(): List<ScheduledImpact> = activeImpacts.toList()

    fun predictColumnImpacts(
        spawnTime: Float,
        windowTier: Int,
        breed: PuppyBreed,
        stageSpeedMultiplier: Float,
    ): List<ScheduledImpact> {
        val t0 = spawnTime + ArcPhysics.hopDuration(0, breed, stageSpeedMultiplier, windowTier)
        val t1 = t0 + ArcPhysics.hopDuration(1, breed, stageSpeedMultiplier, windowTier)
        val t2 = t1 + ArcPhysics.hopDuration(2, breed, stageSpeedMultiplier, windowTier)
        return listOf(
            ScheduledImpact(0, t0),
            ScheduledImpact(1, t1),
            ScheduledImpact(2, t2),
        )
    }

    fun predictBalloonImpacts(
        spawnTime: Float,
        stageSpeedMultiplier: Float,
    ): List<ScheduledImpact> {
        val t0 = spawnTime + ArcPhysics.balloonHopDuration(0, stageSpeedMultiplier)
        val t1 = t0 + ArcPhysics.balloonHopDuration(1, stageSpeedMultiplier)
        val t2 = t1 + ArcPhysics.balloonHopDuration(2, stageSpeedMultiplier)
        return listOf(
            ScheduledImpact(0, t0),
            ScheduledImpact(1, t1),
            ScheduledImpact(2, t2),
        )
    }

    fun isFair(
        candidateImpacts: List<ScheduledImpact>,
        existingImpacts: List<ScheduledImpact> = activeImpacts,
    ): Boolean {
        for (cand in candidateImpacts) {
            for (ex in existingImpacts) {
                val gap = abs(cand.time - ex.time)
                val required = if (cand.column == ex.column) minSameColGap else minCrossColGap
                if (gap < required) return false
            }
        }
        return true
    }

    /**
     * Finds the earliest spawn timestamp >= [earliestTime] that satisfies fairness
     * against all currently scheduled column impacts, records the resulting impacts,
     * and returns the approved launch time.
     */
    fun schedulePuppyLaunch(
        earliestTime: Float,
        windowTier: Int,
        breed: PuppyBreed,
        stageSpeedMultiplier: Float,
    ): Float {
        pruneBefore(earliestTime)
        var candidateTime = earliestTime
        var attempts = 0
        while (attempts < 400) {
            val impacts = predictColumnImpacts(candidateTime, windowTier, breed, stageSpeedMultiplier)
            if (isFair(impacts)) {
                activeImpacts.addAll(impacts)
                return candidateTime
            }
            candidateTime += SEARCH_STEP
            attempts++
        }
        // Fallback past all remaining impacts if queue is extremely dense
        val maxExisting = activeImpacts.maxOfOrNull { it.time } ?: earliestTime
        val safeTime = maxOf(earliestTime, maxExisting + minSameColGap)
        activeImpacts.addAll(predictColumnImpacts(safeTime, windowTier, breed, stageSpeedMultiplier))
        return safeTime
    }

    fun registerBalloonImpacts(spawnTime: Float, stageSpeedMultiplier: Float) {
        activeImpacts.addAll(predictBalloonImpacts(spawnTime, stageSpeedMultiplier))
    }

    companion object {
        const val SEARCH_STEP = 0.05f
    }
}
