package com.happypuppy.puppybounce.sim

import kotlin.math.abs
import kotlin.math.max

/**
 * Pure-Kotlin 60 Hz fixed-timestep simulation engine for Puppy Bounce.
 * Zero android.* or com.badlogic.gdx.* imports.
 */
class BounceEngine(
    initialProgress: BounceProgress = BounceProgress(),
    seed: Long = 0x5055505059424F55L,
) {
    var progress: BounceProgress = initialProgress
    var ruleset: Ruleset = Ruleset.ARCADE_16BIT
        private set
    var phase: GamePhase = GamePhase.INTRO
        private set

    var currentStageIndex: Int = 0
        private set
    var stageConfig: StageConfig = StageCatalog.stageAt(0)
        private set

    var activeColumn: Int = 1
        private set
    var marshmallowX: Float = WorldConstants.COL_X[1]
        private set
    var squashTimer: Float = 0f
        private set
    var wideBoneTimer: Float = 0f
        private set
    var pugBoneCharge: Int = 0
        private set

    var score: Int = 0
        private set
    var combo: Int = 1
        private set
    var rescuedInWave: Int = 0
        private set
    var totalRescuedInRun: Int = 0
        private set
    var napsInWave: Int = 0
        private set
    var napPillowsUsed: Int = 0
        private set
    var maxNapPillows: Int = WorldConstants.ARCADE_MAX_NAP_PILLOWS
        private set
    var isNewBestInRun: Boolean = false
        private set
    var lastStageWideAwakeBonus: Int = 0
        private set
    var lastStagePillowFluffed: Boolean = false
        private set

    var rascalAnimTimer: Float = 0f
        private set
    var mamaAnimTimer: Float = 0f
        private set
    val cushionBoingTimers = FloatArray(3)

    val activeFlyers = ArrayList<ActiveFlyer>(16)
    val activeCushionEvents = ArrayList<CushionEvent>(8)
    val snoozingPups = ArrayList<SnoozingPup>(8)

    var simTime: Float = 0f
        private set
    private var accumulator: Float = 0f
    private var nextFlyerId: Int = 1
    private var nextCushionId: Int = 1
    private var spawnedPuppiesInWave: Int = 0
    private var nextScheduledSpawnTime: Float = 0.6f
    private var nextEndlessRallyAt: Int = 12
    private var scheduledBoneInWave: Boolean = false
    private var balloonActiveInWave: Boolean = false
    private var balloonRetryTimer: Float = -1f
    private var pendingEndlessStageNumber: Int = 1
    private var cachedDynamicTier: Int = -1
    private val scratchArcSample = MutableArcSample()

    private var rng = SplitMix64(seed)
    private var scheduler = WaveScheduler(WorldConstants.MIN_CROSS_COL_GAP_ARCADE)

    val wideBoneActive: Boolean
        get() = wideBoneTimer > 0f

    val activeMarshmallowHalfWidth: Float
        get() = ArcPhysics.marshmallowHalfWidth(ruleset, wideBoneActive)

    fun completeIntro() {
        if (phase == GamePhase.INTRO) {
            phase = GamePhase.READY
        }
    }

    fun openStageSelect() {
        phase = GamePhase.STAGE_SELECT
    }

    fun returnToReady() {
        activeFlyers.clear()
        activeCushionEvents.clear()
        phase = GamePhase.READY
    }

    fun startNewRun(
        selectedRuleset: Ruleset,
        startStageIndex: Int = 0,
        seed: Long? = null,
    ) {
        if (seed != null) {
            rng = SplitMix64(seed)
        }
        ruleset = selectedRuleset
        maxNapPillows = selectedRuleset.maxNapPillows
        score = 0
        combo = 1
        totalRescuedInRun = 0
        napPillowsUsed = 0
        isNewBestInRun = false
        snoozingPups.clear()
        wideBoneTimer = 0f
        pugBoneCharge = 0
        nextEndlessRallyAt = 12
        pendingEndlessStageNumber = 1

        val clampedStage = if (selectedRuleset == Ruleset.ARCADE_16BIT) {
            startStageIndex.coerceIn(0, StageCatalog.TOTAL_ARCADE_STAGES - 1)
        } else {
            0
        }
        beginStage(clampedStage)
        phase = GamePhase.PLAYING
    }

    fun advanceToNextWave() {
        if (ruleset != Ruleset.ARCADE_16BIT) {
            beginStage(0)
            phase = GamePhase.PLAYING
            return
        }
        val nextIndex = if (currentStageIndex + 1 >= StageCatalog.TOTAL_ARCADE_STAGES) {
            currentStageIndex
        } else {
            currentStageIndex + 1
        }
        beginStage(nextIndex)
        phase = GamePhase.PLAYING
    }

    fun restartCurrentRun() {
        startNewRun(ruleset, if (ruleset == Ruleset.ARCADE_16BIT) currentStageIndex else 0)
    }

    private fun beginStage(stageIndex: Int) {
        currentStageIndex = stageIndex
        stageConfig = when (ruleset) {
            Ruleset.ARCADE_16BIT -> {
                cachedDynamicTier = -1
                StageCatalog.stageAt(stageIndex)
            }
            Ruleset.CLASSIC_1984 -> {
                cachedDynamicTier = (totalRescuedInRun / 10).coerceIn(0, 8)
                StageCatalog.classicConfig(totalRescuedInRun)
            }
            Ruleset.ENDLESS_MEADOW -> {
                cachedDynamicTier = (totalRescuedInRun / 12).coerceIn(0, 8)
                StageCatalog.endlessConfig(totalRescuedInRun)
            }
        }
        activeFlyers.clear()
        activeCushionEvents.clear()
        rescuedInWave = 0
        napsInWave = 0
        spawnedPuppiesInWave = 0
        balloonActiveInWave = false
        balloonRetryTimer = -1f
        scheduledBoneInWave = false
        lastStageWideAwakeBonus = 0
        lastStagePillowFluffed = false
        activeColumn = 1
        marshmallowX = WorldConstants.COL_X[1]
        squashTimer = 0f
        rascalAnimTimer = 0f
        mamaAnimTimer = 0f
        for (i in 0..2) cushionBoingTimers[i] = 0f

        simTime = 0f
        accumulator = 0f
        val minGap = if (ruleset == Ruleset.CLASSIC_1984) {
            WorldConstants.MIN_CROSS_COL_GAP_CLASSIC
        } else {
            WorldConstants.MIN_CROSS_COL_GAP_ARCADE
        }
        scheduler = WaveScheduler(minGap)
        scheduleNextPuppy(earliestTime = 0.45f)
    }

    fun pauseGame() {
        if (phase == GamePhase.PLAYING) {
            phase = GamePhase.PAUSED
        }
    }

    fun resumeGame() {
        if (phase == GamePhase.PAUSED) {
            phase = GamePhase.PLAYING
        }
    }

    fun snapToColumn(column: Int, outEvents: MutableList<BounceEvent>? = null) {
        val clamped = column.coerceIn(0, 2)
        if (clamped != activeColumn) {
            activeColumn = clamped
            outEvents?.add(BounceEvent.LaneMoved(clamped))
        }
        marshmallowX = WorldConstants.COL_X[clamped]
    }

    fun stepColumn(delta: Int, outEvents: MutableList<BounceEvent>? = null) {
        snapToColumn(activeColumn + delta, outEvents)
    }

    /**
     * 1:1 zero-inertia horizontal drag across the 3 bounce stations with subtle
     * center magnetism when within [WorldConstants.DIRECT_DRAG_MAGNET_RADIUS] units.
     */
    fun setDirectDragX(worldX: Float, outEvents: MutableList<BounceEvent>? = null) {
        val clampedX = worldX.coerceIn(WorldConstants.COL_X[0], WorldConstants.COL_X[2])
        var nearestCol = 0
        var bestDist = Float.MAX_VALUE
        for (i in 0..2) {
            val d = abs(clampedX - WorldConstants.COL_X[i])
            if (d < bestDist) {
                bestDist = d
                nearestCol = i
            }
        }
        marshmallowX = if (bestDist <= WorldConstants.DIRECT_DRAG_MAGNET_RADIUS) {
            WorldConstants.COL_X[nearestCol]
        } else {
            clampedX
        }
        if (nearestCol != activeColumn) {
            activeColumn = nearestCol
            outEvents?.add(BounceEvent.LaneMoved(nearestCol))
        }
    }

    fun update(rawDt: Float, outEvents: MutableList<BounceEvent> = ArrayList(0)) {
        if (phase != GamePhase.PLAYING) return

        val clampedDt = rawDt.coerceIn(0f, WorldConstants.MAX_DT)
        accumulator += clampedDt
        var substeps = 0
        while (accumulator >= WorldConstants.FIXED_STEP && substeps < WorldConstants.MAX_SUBSTEPS) {
            stepFixed(WorldConstants.FIXED_STEP, outEvents)
            accumulator -= WorldConstants.FIXED_STEP
            substeps++
            if (phase != GamePhase.PLAYING) break
        }
    }

    private fun stepFixed(dt: Float, outEvents: MutableList<BounceEvent>) {
        simTime += dt

        if (squashTimer > 0f) squashTimer = (squashTimer - dt).coerceAtLeast(0f)
        if (wideBoneTimer > 0f) wideBoneTimer = (wideBoneTimer - dt).coerceAtLeast(0f)
        if (rascalAnimTimer > 0f) rascalAnimTimer = (rascalAnimTimer - dt).coerceAtLeast(0f)
        if (mamaAnimTimer > 0f) mamaAnimTimer = (mamaAnimTimer - dt).coerceAtLeast(0f)
        for (i in 0..2) {
            if (cushionBoingTimers[i] > 0f) {
                cushionBoingTimers[i] = (cushionBoingTimers[i] - dt).coerceAtLeast(0f)
            }
        }
        for (i in 0 until snoozingPups.size) {
            snoozingPups[i].zzzPhase += dt
        }

        // Refresh Classic / Endless dynamic pacing only on tier boundary changes (zero-GC hot path)
        if (ruleset == Ruleset.CLASSIC_1984) {
            val tier = (totalRescuedInRun / 10).coerceIn(0, 8)
            if (tier != cachedDynamicTier) {
                cachedDynamicTier = tier
                stageConfig = StageCatalog.classicConfig(totalRescuedInRun)
            }
        } else if (ruleset == Ruleset.ENDLESS_MEADOW) {
            val tier = (totalRescuedInRun / 12).coerceIn(0, 8)
            if (tier != cachedDynamicTier) {
                cachedDynamicTier = tier
                val refreshed = StageCatalog.endlessConfig(totalRescuedInRun)
                if (refreshed.stageNumber != pendingEndlessStageNumber) {
                    pendingEndlessStageNumber = refreshed.stageNumber
                }
                stageConfig = refreshed
            }
        }

        // Scheduled puppy launches
        val waitingForEndlessRally = ruleset == Ruleset.ENDLESS_MEADOW &&
            totalRescuedInRun >= nextEndlessRallyAt
        val inFlightPuppies = countActivePuppies()
        val canSpawnMorePuppies = when (ruleset) {
            Ruleset.ARCADE_16BIT -> (rescuedInWave + inFlightPuppies) < stageConfig.targetPuppies
            Ruleset.CLASSIC_1984 -> !balloonActiveInWave && balloonRetryTimer < 0f
            Ruleset.ENDLESS_MEADOW -> !balloonActiveInWave && balloonRetryTimer < 0f && !waitingForEndlessRally
        }
        if (canSpawnMorePuppies && simTime >= nextScheduledSpawnTime) {
            spawnScheduledPuppy(outEvents)
        }

        // Confetti Balloon launch condition
        if (ruleset == Ruleset.ARCADE_16BIT &&
            !balloonActiveInWave &&
            balloonRetryTimer < 0f &&
            rescuedInWave >= stageConfig.targetPuppies &&
            countActivePuppies() == 0
        ) {
            launchConfettiBalloon(outEvents)
        } else if (ruleset == Ruleset.ENDLESS_MEADOW &&
            !balloonActiveInWave &&
            balloonRetryTimer < 0f &&
            totalRescuedInRun >= nextEndlessRallyAt &&
            countActivePuppies() == 0
        ) {
            nextEndlessRallyAt += 12
            launchConfettiBalloon(outEvents)
        }

        // Retry Confetti Balloon if missed harmlessly on flower cushion
        if (balloonRetryTimer >= 0f) {
            balloonRetryTimer -= dt
            if (balloonRetryTimer <= 0f) {
                balloonRetryTimer = -1f
                launchConfettiBalloon(outEvents)
            }
        }

        // Update active flyers along analytical parabolic arcs
        stepFlyers(dt, outEvents)

        // Update adorable flower-cushion miss & giggle state machine
        stepCushionEvents(dt, outEvents)
    }

    private var queuedWindowTier: Int = 1
    private var queuedBreed: PuppyBreed = PuppyBreed.BISCUIT

    private fun scheduleNextPuppy(earliestTime: Float) {
        val windows = stageConfig.allowedWindows
        queuedWindowTier = windows[rng.nextInt(windows.size)]
        val breeds = stageConfig.allowedBreeds
        queuedBreed = breeds[rng.nextInt(breeds.size)]
        nextScheduledSpawnTime = scheduler.schedulePuppyLaunch(
            earliestTime = earliestTime,
            windowTier = queuedWindowTier,
            breed = queuedBreed,
            stageSpeedMultiplier = stageConfig.speedMultiplier,
        )
    }

    private fun spawnScheduledPuppy(outEvents: MutableList<BounceEvent>) {
        val windowY = WorldConstants.WINDOW_Y[queuedWindowTier.coerceIn(0, 2)]
        val duration = ArcPhysics.hopDuration(
            legIndex = 0,
            breed = queuedBreed,
            stageSpeedMultiplier = stageConfig.speedMultiplier,
            windowTier = queuedWindowTier,
        )
        val arc = ArcPhysics.solveArc(
            startX = WorldConstants.LAUNCH_X,
            startY = windowY,
            endX = WorldConstants.COL_X[0],
            endY = WorldConstants.CATCH_Y,
            duration = duration,
        )
        activeFlyers.add(
            ActiveFlyer(
                id = nextFlyerId++,
                kind = FlyerKind.PUPPY,
                breed = queuedBreed,
                startX = WorldConstants.LAUNCH_X,
                startY = windowY,
                endX = WorldConstants.COL_X[0],
                endY = WorldConstants.CATCH_Y,
                vx = arc.vx,
                vy0 = arc.vy0,
                arcElapsed = 0f,
                arcDuration = duration,
                x = WorldConstants.LAUNCH_X,
                y = windowY,
                vy = arc.vy0,
                bounceIndex = 0,
                targetColumn = 0,
            )
        )
        spawnedPuppiesInWave++
        rascalAnimTimer = 0.28f
        outEvents.add(BounceEvent.PupLaunched(WorldConstants.LAUNCH_X, windowY, queuedBreed))

        // Spawn a Golden Squeaky Bone mid-wave when enabled and due
        if (stageConfig.boneEnabled &&
            !scheduledBoneInWave &&
            ruleset == Ruleset.ARCADE_16BIT &&
            spawnedPuppiesInWave == (stageConfig.targetPuppies / 2).coerceAtLeast(2)
        ) {
            scheduledBoneInWave = true
            spawnGoldenBone(outEvents)
        }

        val inFlightAfter = countActivePuppies()
        val shouldScheduleAnother = when (ruleset) {
            Ruleset.ARCADE_16BIT -> (rescuedInWave + inFlightAfter) < stageConfig.targetPuppies
            Ruleset.CLASSIC_1984 -> true
            Ruleset.ENDLESS_MEADOW -> totalRescuedInRun < nextEndlessRallyAt
        }
        if (shouldScheduleAnother) {
            val jitter = (rng.nextFloat() - 0.5f) * 0.25f
            val earliest = simTime + (stageConfig.baseSpawnInterval + jitter).coerceAtLeast(0.65f)
            scheduleNextPuppy(earliest)
        }
    }

    /**
     * Spawns a Golden Squeaky Bone pickup arcing cleanly into one of the 3 columns.
     * Can also be invoked deterministically in unit tests or when Pug charge fills.
     */
    fun spawnGoldenBone(outEvents: MutableList<BounceEvent> = ArrayList(0), targetColumn: Int = 1) {
        val col = targetColumn.coerceIn(0, 2)
        val startY = WorldConstants.WINDOW_Y[0]
        val dur = (1.05f + col * 0.22f) / stageConfig.speedMultiplier.coerceAtLeast(0.8f)
        val arc = ArcPhysics.solveArc(
            startX = WorldConstants.LAUNCH_X,
            startY = startY,
            endX = WorldConstants.COL_X[col],
            endY = WorldConstants.CATCH_Y,
            duration = dur,
        )
        activeFlyers.add(
            ActiveFlyer(
                id = nextFlyerId++,
                kind = FlyerKind.GOLDEN_BONE,
                breed = PuppyBreed.BISCUIT,
                startX = WorldConstants.LAUNCH_X,
                startY = startY,
                endX = WorldConstants.COL_X[col],
                endY = WorldConstants.CATCH_Y,
                vx = arc.vx,
                vy0 = arc.vy0,
                arcElapsed = 0f,
                arcDuration = dur,
                x = WorldConstants.LAUNCH_X,
                y = startY,
                vy = arc.vy0,
                bounceIndex = 0,
                targetColumn = col,
            )
        )
        outEvents.add(BounceEvent.BoneSpawned(WorldConstants.LAUNCH_X, startY))
    }

    fun launchConfettiBalloon(outEvents: MutableList<BounceEvent> = ArrayList(0)) {
        balloonActiveInWave = true
        val startY = WorldConstants.WINDOW_Y[0]
        val dur = ArcPhysics.balloonHopDuration(0, stageConfig.speedMultiplier)
        val arc = ArcPhysics.solveArc(
            startX = WorldConstants.LAUNCH_X,
            startY = startY,
            endX = WorldConstants.COL_X[0],
            endY = WorldConstants.CATCH_Y,
            duration = dur,
        )
        scheduler.registerBalloonImpacts(simTime, stageConfig.speedMultiplier)
        activeFlyers.add(
            ActiveFlyer(
                id = nextFlyerId++,
                kind = FlyerKind.CONFETTI_BALLOON,
                breed = PuppyBreed.BISCUIT,
                startX = WorldConstants.LAUNCH_X,
                startY = startY,
                endX = WorldConstants.COL_X[0],
                endY = WorldConstants.CATCH_Y,
                vx = arc.vx,
                vy0 = arc.vy0,
                arcElapsed = 0f,
                arcDuration = dur,
                x = WorldConstants.LAUNCH_X,
                y = startY,
                vy = arc.vy0,
                bounceIndex = 0,
                targetColumn = 0,
                balloonState = BalloonState.TOWARD_WAGON,
                remainingRallies = stageConfig.rallyVolleys.coerceAtLeast(1),
            )
        )
        rascalAnimTimer = 0.35f
        outEvents.add(BounceEvent.BalloonLaunched(WorldConstants.LAUNCH_X, startY))
    }

    private fun stepFlyers(dt: Float, outEvents: MutableList<BounceEvent>) {
        val halfWidth = activeMarshmallowHalfWidth
        var i = activeFlyers.size - 1
        while (i >= 0) {
            val f = activeFlyers[i]
            if (!f.active) {
                activeFlyers.removeAt(i)
                i--
                continue
            }

            f.arcElapsed += dt
            if (f.happyPoseTimer > 0f) {
                f.happyPoseTimer = (f.happyPoseTimer - dt).coerceAtLeast(0f)
            }
            ArcPhysics.evaluatePositionInto(f.startX, f.startY, f.vx, f.vy0, f.arcElapsed, scratchArcSample)
            f.x = scratchArcSample.x
            f.y = scratchArcSample.y
            f.vy = scratchArcSample.vy

            when (f.kind) {
                FlyerKind.PUPPY -> handlePuppyStep(f, halfWidth, outEvents)
                FlyerKind.CONFETTI_BALLOON -> handleBalloonStep(f, halfWidth, outEvents)
                FlyerKind.GOLDEN_BONE -> handleBoneStep(f, halfWidth, outEvents)
            }

            if (!f.active) {
                activeFlyers.removeAt(i)
            }
            i--
        }
    }

    private fun handlePuppyStep(
        f: ActiveFlyer,
        halfWidth: Float,
        outEvents: MutableList<BounceEvent>,
    ) {
        if (f.targetColumn in 0..2) {
            val catchRes = ArcPhysics.evaluateCatch(
                flyerX = f.x,
                flyerY = f.y,
                flyerVy = f.vy,
                marshmallowX = marshmallowX,
                halfWidth = halfWidth,
                ruleset = ruleset,
            )
            if (catchRes != CatchResult.MISS) {
                bouncePuppyToNextStation(f, edgeSave = (catchRes == CatchResult.EDGE_SAVE), outEvents)
                return
            }
            if (f.y < WorldConstants.MISS_THRESHOLD_Y && f.vy < 0f) {
                triggerCuteCushionMiss(f, outEvents)
            }
        } else if (f.targetColumn == 3) {
            // Arrived at Mama Biscuit's Cozy Rescue Wagon
            if (f.arcElapsed >= f.arcDuration) {
                rescuePuppyInWagon(f, outEvents)
            }
        }
    }

    private fun bouncePuppyToNextStation(
        f: ActiveFlyer,
        edgeSave: Boolean,
        outEvents: MutableList<BounceEvent>,
    ) {
        val caughtCol = f.targetColumn
        val nextCol = caughtCol + 1
        val nextEndX = if (nextCol <= 2) WorldConstants.COL_X[nextCol] else WorldConstants.GOAL_X
        val nextEndY = if (nextCol <= 2) WorldConstants.CATCH_Y else WorldConstants.GOAL_Y
        val leg = nextCol
        val dur = ArcPhysics.hopDuration(leg, f.breed, stageConfig.speedMultiplier)
        val bounceStartX = WorldConstants.COL_X[caughtCol]
        val arc = ArcPhysics.solveArc(
            startX = bounceStartX,
            startY = WorldConstants.CATCH_Y,
            endX = nextEndX,
            endY = nextEndY,
            duration = dur,
        )

        f.startX = bounceStartX
        f.startY = WorldConstants.CATCH_Y
        f.endX = nextEndX
        f.endY = nextEndY
        f.vx = arc.vx
        f.vy0 = arc.vy0
        f.arcElapsed = 0f
        f.arcDuration = dur
        f.x = bounceStartX
        f.y = WorldConstants.CATCH_Y
        f.vy = arc.vy0
        f.bounceIndex += 1
        f.targetColumn = nextCol
        f.happyPoseTimer = 0.25f

        squashTimer = 0.18f
        val pts = f.breed.bouncePts * combo
        score += pts
        outEvents.add(
            BounceEvent.PupBounced(
                column = caughtCol,
                bounceIndex = f.bounceIndex,
                edgeSave = edgeSave,
                points = pts,
                x = bounceStartX,
                y = WorldConstants.CATCH_Y,
            )
        )
    }

    private fun rescuePuppyInWagon(f: ActiveFlyer, outEvents: MutableList<BounceEvent>) {
        f.active = false
        rescuedInWave += 1
        totalRescuedInRun += 1
        progress = progress.copy(totalPuppiesRescued = progress.totalPuppiesRescued + 1)
        val pts = f.breed.rescuePts * combo
        score += pts
        if (combo < WorldConstants.MAX_COMBO) {
            combo += 1
        }
        mamaAnimTimer = 0.40f
        outEvents.add(
            BounceEvent.PupRescued(
                breed = f.breed,
                points = pts,
                combo = combo,
                x = WorldConstants.GOAL_X,
                y = WorldConstants.GOAL_Y,
            )
        )

        // Pug bonus meter charge toward a Golden Squeaky Bone drop
        if (f.breed.boneCharge > 0 && stageConfig.boneEnabled) {
            pugBoneCharge += f.breed.boneCharge
            if (pugBoneCharge >= WorldConstants.PUG_BONE_THRESHOLD) {
                pugBoneCharge = 0
                spawnGoldenBone(outEvents, targetColumn = 1)
            }
        }

        recordScoreProgress()

        // In Classic 1984 or Endless, respawn another puppy if none remain scheduled
        if (ruleset == Ruleset.CLASSIC_1984 ||
            (ruleset == Ruleset.ENDLESS_MEADOW && totalRescuedInRun < nextEndlessRallyAt)
        ) {
            if (nextScheduledSpawnTime < simTime) {
                scheduleNextPuppy(simTime + 0.35f)
            }
        }
    }

    private fun triggerCuteCushionMiss(f: ActiveFlyer, outEvents: MutableList<BounceEvent>) {
        f.active = false
        val col = f.targetColumn.coerceIn(0, 2)
        val cushionX = WorldConstants.COL_X[col]
        combo = 1
        napsInWave += 1
        cushionBoingTimers[col] = 0.38f

        // Ensure replacement puppy is scheduled if a cushion nap happened near wave end
        if (ruleset == Ruleset.ARCADE_16BIT) {
            val inFlightAfter = countActivePuppies()
            if ((rescuedInWave + inFlightAfter) < stageConfig.targetPuppies && nextScheduledSpawnTime <= simTime) {
                scheduleNextPuppy(simTime + 0.45f)
            }
        }

        // Zero-harm state machine: BOING_CUSHION -> GIGGLE_SHAKE -> CURL_UP_NAP
        activeCushionEvents.add(
            CushionEvent(
                id = nextCushionId++,
                breed = f.breed,
                column = col,
                x = cushionX,
                y = WorldConstants.CUSHION_Y,
                phase = CushionPhase.BOING_CUSHION,
                timer = WorldConstants.BOING_CUSHION_DURATION,
                napSlotIndex = napPillowsUsed,
            )
        )
        outEvents.add(BounceEvent.CushionBoing(col, f.breed, cushionX, WorldConstants.CUSHION_Y))
    }

    private fun stepCushionEvents(dt: Float, outEvents: MutableList<BounceEvent>) {
        var i = activeCushionEvents.size - 1
        while (i >= 0) {
            val ev = activeCushionEvents[i]
            ev.timer -= dt
            when (ev.phase) {
                CushionPhase.BOING_CUSHION -> {
                    val progress = 1f - (ev.timer / WorldConstants.BOING_CUSHION_DURATION).coerceIn(0f, 1f)
                    val sink = kotlin.math.sin(progress * Math.PI.toFloat()) * 10f
                    ev.y = WorldConstants.CUSHION_Y - sink
                    if (ev.timer <= 0f) {
                        ev.phase = CushionPhase.GIGGLE_SHAKE
                        ev.timer = WorldConstants.GIGGLE_SHAKE_DURATION
                        ev.y = WorldConstants.CUSHION_Y + 6f
                        outEvents.add(BounceEvent.CushionGiggle(ev.column, ev.breed, ev.x, ev.y))
                    }
                }
                CushionPhase.GIGGLE_SHAKE -> {
                    if (ev.timer <= 0f) {
                        ev.phase = CushionPhase.CURL_UP_NAP
                        activeCushionEvents.removeAt(i)
                        completeCushionNap(ev, outEvents)
                    }
                }
                CushionPhase.CURL_UP_NAP -> {
                    activeCushionEvents.removeAt(i)
                }
            }
            i--
        }
    }

    private fun completeCushionNap(ev: CushionEvent, outEvents: MutableList<BounceEvent>) {
        if (napPillowsUsed < maxNapPillows) {
            val slot = napPillowsUsed
            napPillowsUsed += 1
            snoozingPups.add(
                SnoozingPup(
                    breed = ev.breed,
                    slotIndex = slot,
                    x = 206f + slot * 36f,
                    y = WorldConstants.CUSHION_Y + 2f,
                    zzzPhase = slot * 0.7f,
                )
            )
            outEvents.add(BounceEvent.CushionNapTucked(napPillowsUsed, maxNapPillows))
        }
        if (napPillowsUsed >= maxNapPillows && phase == GamePhase.PLAYING) {
            phase = GamePhase.NAPTIME_OVER
            recordScoreProgress()
            outEvents.add(BounceEvent.NaptimeReached(score, isNewBestInRun))
        }
    }

    private fun handleBalloonStep(
        f: ActiveFlyer,
        halfWidth: Float,
        outEvents: MutableList<BounceEvent>,
    ) {
        when (f.balloonState) {
            BalloonState.TOWARD_WAGON -> {
                if (f.targetColumn in 0..2) {
                    val catchRes = ArcPhysics.evaluateCatch(
                        flyerX = f.x,
                        flyerY = f.y,
                        flyerVy = f.vy,
                        marshmallowX = marshmallowX,
                        halfWidth = halfWidth,
                        ruleset = ruleset,
                    )
                    if (catchRes != CatchResult.MISS) {
                        val caughtCol = f.targetColumn
                        val nextCol = caughtCol + 1
                        val nextEndX = if (nextCol <= 2) WorldConstants.COL_X[nextCol] else WorldConstants.GOAL_X
                        val nextEndY = if (nextCol <= 2) WorldConstants.CATCH_Y else WorldConstants.GOAL_Y
                        val dur = ArcPhysics.balloonHopDuration(nextCol, stageConfig.speedMultiplier)
                        val startX = WorldConstants.COL_X[caughtCol]
                        val arc = ArcPhysics.solveArc(startX, WorldConstants.CATCH_Y, nextEndX, nextEndY, dur)
                        f.startX = startX
                        f.startY = WorldConstants.CATCH_Y
                        f.endX = nextEndX
                        f.endY = nextEndY
                        f.vx = arc.vx
                        f.vy0 = arc.vy0
                        f.arcElapsed = 0f
                        f.arcDuration = dur
                        f.x = startX
                        f.y = WorldConstants.CATCH_Y
                        f.vy = arc.vy0
                        f.targetColumn = nextCol
                        squashTimer = 0.20f
                        score += 25
                        outEvents.add(BounceEvent.BalloonBounced(caughtCol, startX, WorldConstants.CATCH_Y))
                        return
                    }
                    if (f.y < WorldConstants.MISS_THRESHOLD_Y && f.vy < 0f) {
                        // Harmless flower-cushion confetti pop (0 Nap Pillows consumed)
                        val col = f.targetColumn.coerceIn(0, 2)
                        f.active = false
                        balloonActiveInWave = false
                        balloonRetryTimer = WorldConstants.BALLOON_RETRY_DELAY
                        cushionBoingTimers[col] = 0.35f
                        outEvents.add(
                            BounceEvent.BalloonCushionPop(col, WorldConstants.COL_X[col], WorldConstants.CUSHION_Y)
                        )
                    }
                } else if (f.targetColumn == 3 && f.arcElapsed >= f.arcDuration) {
                    // Mama Biscuit bats the Confetti Balloon back to Rascal's balcony
                    val dur = WorldConstants.MAMA_BAT_DURATION
                    val arc = ArcPhysics.solveArc(
                        startX = WorldConstants.GOAL_X,
                        startY = WorldConstants.GOAL_Y,
                        endX = WorldConstants.RASCAL_X,
                        endY = WorldConstants.RASCAL_Y,
                        duration = dur,
                    )
                    f.balloonState = BalloonState.MAMA_BAT
                    f.startX = WorldConstants.GOAL_X
                    f.startY = WorldConstants.GOAL_Y
                    f.endX = WorldConstants.RASCAL_X
                    f.endY = WorldConstants.RASCAL_Y
                    f.vx = arc.vx
                    f.vy0 = arc.vy0
                    f.arcElapsed = 0f
                    f.arcDuration = dur
                    f.targetColumn = -1
                    mamaAnimTimer = 0.45f
                    outEvents.add(BounceEvent.BalloonMamaBat(WorldConstants.GOAL_X, WorldConstants.GOAL_Y))
                }
            }

            BalloonState.MAMA_BAT -> {
                if (f.arcElapsed >= f.arcDuration) {
                    if (f.remainingRallies > 1) {
                        f.remainingRallies -= 1
                        val dur = ArcPhysics.balloonHopDuration(0, stageConfig.speedMultiplier)
                        val arc = ArcPhysics.solveArc(
                            startX = WorldConstants.RASCAL_X,
                            startY = WorldConstants.RASCAL_Y,
                            endX = WorldConstants.COL_X[0],
                            endY = WorldConstants.CATCH_Y,
                            duration = dur,
                        )
                        f.balloonState = BalloonState.TOWARD_WAGON
                        f.startX = WorldConstants.RASCAL_X
                        f.startY = WorldConstants.RASCAL_Y
                        f.endX = WorldConstants.COL_X[0]
                        f.endY = WorldConstants.CATCH_Y
                        f.vx = arc.vx
                        f.vy0 = arc.vy0
                        f.arcElapsed = 0f
                        f.arcDuration = dur
                        f.targetColumn = 0
                        rascalAnimTimer = 0.35f
                        outEvents.add(
                            BounceEvent.BalloonRascalReturn(
                                remainingRallies = f.remainingRallies,
                                x = WorldConstants.RASCAL_X,
                                y = WorldConstants.RASCAL_Y,
                            )
                        )
                    } else {
                        f.balloonState = BalloonState.RASCAL_POP
                        f.active = false
                        balloonActiveInWave = false
                        rascalAnimTimer = 0.50f
                        score += WorldConstants.BALLOON_POP_BONUS
                        outEvents.add(
                            BounceEvent.BalloonRascalPop(
                                bonusPoints = WorldConstants.BALLOON_POP_BONUS,
                                x = WorldConstants.RASCAL_X,
                                y = WorldConstants.RASCAL_Y,
                            )
                        )
                        if (ruleset == Ruleset.ARCADE_16BIT) {
                            clearArcadeStage(outEvents)
                        } else {
                            // Endless Meadow celebration continues
                            recordScoreProgress()
                            scheduleNextPuppy(simTime + 0.65f)
                        }
                    }
                }
            }

            BalloonState.RALLY_RETURN,
            BalloonState.RASCAL_POP -> {
                f.active = false
                balloonActiveInWave = false
            }
        }
    }

    private fun handleBoneStep(
        f: ActiveFlyer,
        halfWidth: Float,
        outEvents: MutableList<BounceEvent>,
    ) {
        val catchRes = ArcPhysics.evaluateCatch(
            flyerX = f.x,
            flyerY = f.y,
            flyerVy = f.vy,
            marshmallowX = marshmallowX,
            halfWidth = halfWidth,
            ruleset = ruleset,
        )
        if (catchRes != CatchResult.MISS) {
            f.active = false
            wideBoneTimer = WorldConstants.WIDE_BONE_DURATION
            squashTimer = 0.22f
            score += 75
            outEvents.add(BounceEvent.BonePickedUp(f.x, f.y))
            return
        }
        if (f.y < WorldConstants.MISS_THRESHOLD_Y && f.vy < 0f) {
            // Golden Squeaky Bone harmlessly fades in grass if missed
            f.active = false
        }
    }

    private fun clearArcadeStage(outEvents: MutableList<BounceEvent>) {
        var bonus = 0
        var fluffed = false
        if (napsInWave == 0) {
            bonus = WorldConstants.WIDE_AWAKE_BONUS
            score += bonus
            if (napPillowsUsed > 0) {
                napPillowsUsed = max(0, napPillowsUsed - 1)
                if (snoozingPups.isNotEmpty()) {
                    snoozingPups.removeAt(snoozingPups.lastIndex)
                }
                fluffed = true
            }
        }
        lastStageWideAwakeBonus = bonus
        lastStagePillowFluffed = fluffed
        val unlockedNext = (currentStageIndex + 2).coerceIn(1, StageCatalog.TOTAL_ARCADE_STAGES)
        if (unlockedNext > progress.highestUnlockedStage) {
            progress = progress.copy(highestUnlockedStage = unlockedNext)
        }
        recordScoreProgress()
        phase = GamePhase.STAGE_CLEAR
        outEvents.add(BounceEvent.StageCleared(bonus, fluffed))
    }

    private fun recordScoreProgress() {
        val prevBest = progress.highScoreFor(ruleset)
        if (score > prevBest) {
            isNewBestInRun = true
        }
        progress = when (ruleset) {
            Ruleset.ARCADE_16BIT -> progress.copy(
                arcadeHighScore = max(progress.arcadeHighScore, score),
            )
            Ruleset.CLASSIC_1984 -> progress.copy(
                classicHighScore = max(progress.classicHighScore, score),
            )
            Ruleset.ENDLESS_MEADOW -> progress.copy(
                endlessHighScore = max(progress.endlessHighScore, score),
            )
        }
    }

    private fun countActivePuppies(): Int {
        var count = 0
        for (i in 0 until activeFlyers.size) {
            val f = activeFlyers[i]
            if (f.active && f.kind == FlyerKind.PUPPY) {
                count++
            }
        }
        return count
    }

    /**
     * Exposes predicted next launch for fairness verification tests.
     */
    fun scheduledImpactsSnapshot(): List<ScheduledImpact> = scheduler.activeImpactsSnapshot()
}
