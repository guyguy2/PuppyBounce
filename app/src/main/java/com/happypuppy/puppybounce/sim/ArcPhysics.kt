package com.happypuppy.puppybounce.sim

import kotlin.math.abs

data class ArcParams(
    val vx: Float,
    val vy0: Float,
)

data class ArcSample(
    val x: Float,
    val y: Float,
    val vy: Float,
)

/**
 * Reusable zero-allocation holder for 60 Hz simulation and render-loop arc sampling.
 */
class MutableArcSample(
    var x: Float = 0f,
    var y: Float = 0f,
    var vy: Float = 0f,
)

/**
 * Exact analytical parabolic arc solver & catch evaluator.
 * Pure Kotlin (zero android.* or com.badlogic.gdx.* imports).
 */
object ArcPhysics {

    /**
     * Solves exact initial velocities (vx, vy0) so an object released at (startX, startY)
     * lands precisely at (endX, endY) after [duration] seconds under [WorldConstants.GRAVITY].
     */
    fun solveArc(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        duration: Float,
    ): ArcParams {
        val safeDur = duration.coerceAtLeast(0.15f)
        val vx = (endX - startX) / safeDur
        val vy0 = (endY - startY - 0.5f * WorldConstants.GRAVITY * safeDur * safeDur) / safeDur
        return ArcParams(vx = vx, vy0 = vy0)
    }

    /**
     * Analytical parabolic position and vertical velocity at [elapsed] seconds.
     * Avoids Euler integration drift so predicted WaveScheduler impact timestamps stay exact.
     */
    fun evaluatePosition(
        startX: Float,
        startY: Float,
        vx: Float,
        vy0: Float,
        elapsed: Float,
    ): ArcSample {
        val x = startX + vx * elapsed
        val y = startY + vy0 * elapsed + 0.5f * WorldConstants.GRAVITY * elapsed * elapsed
        val vy = vy0 + WorldConstants.GRAVITY * elapsed
        return ArcSample(x = x, y = y, vy = vy)
    }

    /**
     * Zero-allocation analytical parabolic evaluation into a caller-owned [MutableArcSample].
     */
    fun evaluatePositionInto(
        startX: Float,
        startY: Float,
        vx: Float,
        vy0: Float,
        elapsed: Float,
        out: MutableArcSample,
    ) {
        out.x = startX + vx * elapsed
        out.y = startY + vy0 * elapsed + 0.5f * WorldConstants.GRAVITY * elapsed * elapsed
        out.vy = vy0 + WorldConstants.GRAVITY * elapsed
    }

    /**
     * Deterministic hop duration for each leg:
     * leg 0 = Treehouse window -> Column 0
     * leg 1 = Column 0 -> Column 1
     * leg 2 = Column 1 -> Column 2
     * leg 3 = Column 2 -> Cozy Rescue Wagon
     */
    fun hopDuration(
        legIndex: Int,
        breed: PuppyBreed,
        stageSpeedMultiplier: Float,
        windowTier: Int = 1,
    ): Float {
        val base = when (legIndex) {
            0 -> when (windowTier.coerceIn(0, 2)) {
                0 -> 0.84f
                1 -> 0.88f
                else -> 0.92f
            }
            1, 2 -> 0.96f
            3 -> 0.84f
            else -> 0.92f
        }
        val speed = stageSpeedMultiplier.coerceAtLeast(0.5f)
        return (base * breed.speedScale / speed).coerceIn(0.45f, 1.35f)
    }

    fun balloonHopDuration(legIndex: Int, stageSpeedMultiplier: Float): Float {
        val base = when (legIndex) {
            0 -> 1.04f
            1, 2 -> 0.98f
            3 -> 0.86f
            else -> 0.96f
        }
        return (base / stageSpeedMultiplier.coerceAtLeast(0.5f)).coerceIn(0.50f, 1.25f)
    }

    fun marshmallowHalfWidth(ruleset: Ruleset, wideBoneActive: Boolean): Float {
        return when {
            ruleset == Ruleset.CLASSIC_1984 -> WorldConstants.MARSHMALLOW_HALF_W_CLASSIC
            wideBoneActive -> WorldConstants.MARSHMALLOW_HALF_W_WIDE
            else -> WorldConstants.MARSHMALLOW_HALF_W_ARCADE
        }
    }

    fun evaluateCatch(
        flyerX: Float,
        flyerY: Float,
        flyerVy: Float,
        marshmallowX: Float,
        halfWidth: Float,
        ruleset: Ruleset,
    ): CatchResult {
        if (flyerVy >= 0f) return CatchResult.MISS
        if (flyerY < WorldConstants.CATCH_MIN_Y || flyerY > WorldConstants.CATCH_MAX_Y) {
            return CatchResult.MISS
        }
        val dx = abs(flyerX - marshmallowX)
        if (dx > halfWidth) return CatchResult.MISS
        if (ruleset != Ruleset.CLASSIC_1984 && dx > (halfWidth - WorldConstants.EDGE_SAVE_OUTER_MARGIN)) {
            return CatchResult.EDGE_SAVE
        }
        return CatchResult.CLEAN_CATCH
    }
}
