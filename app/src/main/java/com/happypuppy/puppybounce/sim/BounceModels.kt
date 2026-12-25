package com.happypuppy.puppybounce.sim

/**
 * Virtual world geometry, physics constants, and timing contracts for Puppy Bounce.
 * 100% pure Kotlin (zero android.* or com.badlogic.gdx.* imports).
 */
object WorldConstants {
    const val VIRTUAL_W = 960f
    const val VIRTUAL_H = 540f

    const val HUD_BOTTOM_Y = 488f
    const val HUD_HEIGHT = 52f

    const val DECK_TOP_Y = 64f
    const val CUSHION_Y = 76f
    const val CATCH_Y = 112f
    const val CATCH_MIN_Y = 98f
    const val CATCH_MAX_Y = 136f
    const val MISS_THRESHOLD_Y = 96f

    const val LAUNCH_X = 128f
    val WINDOW_Y = floatArrayOf(390f, 320f, 250f)
    val COL_X = floatArrayOf(300f, 500f, 700f)

    const val GOAL_X = 855f
    const val GOAL_Y = 148f

    const val RASCAL_X = 136f
    const val RASCAL_Y = 396f

    const val GRAVITY = -980f
    const val FIXED_STEP = 1f / 60f
    const val MAX_DT = 0.05f
    const val MAX_SUBSTEPS = 4

    const val MARSHMALLOW_HALF_W_ARCADE = 56f
    const val MARSHMALLOW_HALF_W_WIDE = 76f
    const val MARSHMALLOW_HALF_W_CLASSIC = 46f
    const val EDGE_SAVE_OUTER_MARGIN = 12f
    const val DIRECT_DRAG_MAGNET_RADIUS = 16f

    const val WIDE_BONE_DURATION = 6.0f
    const val PUG_BONE_THRESHOLD = 3
    const val BALLOON_RETRY_DELAY = 1.2f
    const val MAMA_BAT_DURATION = 1.15f

    const val BOING_CUSHION_DURATION = 0.35f
    const val GIGGLE_SHAKE_DURATION = 0.55f

    const val ARCADE_MAX_NAP_PILLOWS = 5
    const val CLASSIC_MAX_NAP_PILLOWS = 3

    const val MIN_CROSS_COL_GAP_ARCADE = 0.52f
    const val MIN_CROSS_COL_GAP_CLASSIC = 0.38f
    const val MIN_SAME_COL_GAP = 0.72f

    const val BALLOON_POP_BONUS = 300
    const val WIDE_AWAKE_BONUS = 250
    const val MAX_COMBO = 5
}

enum class Ruleset(val displayName: String, val maxNapPillows: Int) {
    ARCADE_16BIT("ARCADE 16-BIT", WorldConstants.ARCADE_MAX_NAP_PILLOWS),
    CLASSIC_1984("CLASSIC 1984", WorldConstants.CLASSIC_MAX_NAP_PILLOWS),
    ENDLESS_MEADOW("ENDLESS", WorldConstants.ARCADE_MAX_NAP_PILLOWS),
}

enum class ControlPreset(val label: String) {
    THREE_LANE_TAP("3-Lane Tap"),
    DIRECT_DRAG("Direct Drag"),
    LEFT_RIGHT_BUTTONS("L/R Buttons"),
}

enum class GamePhase {
    INTRO,
    READY,
    STAGE_SELECT,
    PLAYING,
    PAUSED,
    STAGE_CLEAR,
    NAPTIME_OVER,
}

enum class PuppyBreed(
    val displayName: String,
    val speedScale: Float,
    val bouncePts: Int,
    val rescuePts: Int,
    val boneCharge: Int,
) {
    BISCUIT("Biscuit", 1.00f, 10, 100, 0),
    FLUFFY("Fluffy", 1.18f, 15, 120, 0),
    CORGI("Zoomie Corgi", 0.82f, 20, 150, 0),
    PUG("Sleepy Pug", 0.95f, 15, 130, 1),
}

enum class FlyerKind {
    PUPPY,
    CONFETTI_BALLOON,
    GOLDEN_BONE,
}

enum class BalloonState {
    TOWARD_WAGON,
    MAMA_BAT,
    RALLY_RETURN,
    RASCAL_POP,
}

enum class CushionPhase {
    BOING_CUSHION,
    GIGGLE_SHAKE,
    CURL_UP_NAP,
}

enum class CatchResult {
    MISS,
    CLEAN_CATCH,
    EDGE_SAVE,
}

data class ActiveFlyer(
    val id: Int,
    val kind: FlyerKind,
    val breed: PuppyBreed,
    var startX: Float,
    var startY: Float,
    var endX: Float,
    var endY: Float,
    var vx: Float,
    var vy0: Float,
    var arcElapsed: Float,
    var arcDuration: Float,
    var x: Float,
    var y: Float,
    var vy: Float,
    var bounceIndex: Int,
    var targetColumn: Int,
    var balloonState: BalloonState = BalloonState.TOWARD_WAGON,
    var remainingRallies: Int = 1,
    var happyPoseTimer: Float = 0f,
    var active: Boolean = true,
)

/**
 * Cute, 100% non-destructive flower-cushion landing event.
 * Zero harm, zero splat, zero injury, zero death fields exist anywhere in the model.
 */
data class CushionEvent(
    val id: Int,
    val breed: PuppyBreed,
    val column: Int,
    val x: Float,
    var y: Float,
    var phase: CushionPhase,
    var timer: Float,
    val napSlotIndex: Int,
) {
    val isUnharmed: Boolean get() = true
}

data class SnoozingPup(
    val breed: PuppyBreed,
    val slotIndex: Int,
    val x: Float,
    val y: Float,
    var zzzPhase: Float,
)

data class StageConfig(
    val stageNumber: Int,
    val chapter: Int,
    val waveInChapter: Int,
    val chapterTitle: String,
    val backdropId: String,
    val targetPuppies: Int,
    val rallyVolleys: Int,
    val speedMultiplier: Float,
    val baseSpawnInterval: Float,
    val allowedBreeds: List<PuppyBreed>,
    val allowedWindows: List<Int>,
    val boneEnabled: Boolean,
)

data class BounceSettings(
    val musicEnabled: Boolean = true,
    val sfxEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val controlPreset: ControlPreset = ControlPreset.THREE_LANE_TAP,
    val reducedMotion: Boolean = false,
) {
    fun effectiveReducedMotion(systemReducedMotion: Boolean): Boolean =
        reducedMotion || systemReducedMotion
}

data class BounceProgress(
    val arcadeHighScore: Int = 0,
    val classicHighScore: Int = 0,
    val endlessHighScore: Int = 0,
    val highestUnlockedStage: Int = 1,
    val totalPuppiesRescued: Int = 0,
    val settings: BounceSettings = BounceSettings(),
) {
    fun highScoreFor(ruleset: Ruleset): Int = when (ruleset) {
        Ruleset.ARCADE_16BIT -> arcadeHighScore
        Ruleset.CLASSIC_1984 -> classicHighScore
        Ruleset.ENDLESS_MEADOW -> endlessHighScore
    }
}

sealed class BounceEvent {
    data class PupLaunched(val x: Float, val y: Float, val breed: PuppyBreed) : BounceEvent()
    data class PupBounced(
        val column: Int,
        val bounceIndex: Int,
        val edgeSave: Boolean,
        val points: Int,
        val x: Float,
        val y: Float,
    ) : BounceEvent()
    data class PupRescued(
        val breed: PuppyBreed,
        val points: Int,
        val combo: Int,
        val x: Float,
        val y: Float,
    ) : BounceEvent()
    data class CushionBoing(val column: Int, val breed: PuppyBreed, val x: Float, val y: Float) : BounceEvent()
    data class CushionGiggle(val column: Int, val breed: PuppyBreed, val x: Float, val y: Float) : BounceEvent()
    data class CushionNapTucked(val napPillowsUsed: Int, val maxNapPillows: Int) : BounceEvent()
    data class BalloonLaunched(val x: Float, val y: Float) : BounceEvent()
    data class BalloonBounced(val column: Int, val x: Float, val y: Float) : BounceEvent()
    data class BalloonMamaBat(val x: Float, val y: Float) : BounceEvent()
    data class BalloonRascalReturn(val remainingRallies: Int, val x: Float, val y: Float) : BounceEvent()
    data class BalloonRascalPop(val bonusPoints: Int, val x: Float, val y: Float) : BounceEvent()
    data class BalloonCushionPop(val column: Int, val x: Float, val y: Float) : BounceEvent()
    data class BoneSpawned(val x: Float, val y: Float) : BounceEvent()
    data class BonePickedUp(val x: Float, val y: Float) : BounceEvent()
    data class StageCleared(val wideAwakeBonus: Int, val pillowFluffed: Boolean) : BounceEvent()
    data class NaptimeReached(val finalScore: Int, val isNewBest: Boolean) : BounceEvent()
    data class LaneMoved(val column: Int) : BounceEvent()
}

/**
 * Deterministic 64-bit SplitMix PRNG for reproducible waves and unit tests.
 */
class SplitMix64(seed: Long = 0x5055505059424F55L) {
    private var state: Long = seed

    fun nextLong(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        val r = (nextLong() ushr 1) % bound.toLong()
        return r.toInt()
    }

    fun nextFloat(): Float {
        return ((nextLong() ushr 40).toInt() and 0xFFFFFF) / 16777216f
    }
}
