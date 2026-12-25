package com.happypuppy.puppybounce

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.puppybounce.audio.BounceAudioController
import com.happypuppy.puppybounce.data.GameRepository
import com.happypuppy.puppybounce.input.BounceInputController
import com.happypuppy.puppybounce.render.BounceSprites
import com.happypuppy.puppybounce.render.BounceWorldRenderer
import com.happypuppy.puppybounce.sim.BounceEngine
import com.happypuppy.puppybounce.sim.BounceEvent
import com.happypuppy.puppybounce.sim.FlyerKind
import com.happypuppy.puppybounce.sim.GamePhase
import com.happypuppy.puppybounce.sim.WorldConstants
import com.happypuppy.puppybounce.ui.ActiveSheet
import com.happypuppy.puppybounce.ui.AppBuildInfo
import com.happypuppy.puppybounce.ui.BounceControlMapping
import com.happypuppy.puppybounce.ui.BounceHudAndModals
import com.happypuppy.puppybounce.ui.GameUiPalette
import com.happypuppy.puppybounce.ui.PixelInsetsHolder
import com.happypuppy.puppybounce.ui.SafeAreaInsets
import com.happypuppy.puppybounce.ui.StartupSplashController

/**
 * Thin libGDX ApplicationAdapter coordinating ExtendViewport(960, 540),
 * fixed-timestep BounceEngine, renderers, audio, input, and Android lifecycle.
 */
class PuppyBounceGdxGame(
    private val buildInfo: AppBuildInfo,
    private val pixelInsets: PixelInsetsHolder = PixelInsetsHolder(),
    private val onOpenPrivacy: () -> Unit = {},
    private val onRateApp: () -> Unit = {},
    private val onFirstFrameRendered: () -> Unit = {},
) : ApplicationAdapter() {

    private lateinit var worldCam: OrthographicCamera
    private lateinit var worldViewport: ExtendViewport
    private lateinit var uiCam: OrthographicCamera
    private lateinit var uiViewport: ExtendViewport

    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer

    private lateinit var repository: GameRepository
    private lateinit var sprites: BounceSprites
    private lateinit var worldRenderer: BounceWorldRenderer
    private lateinit var audio: BounceAudioController
    private lateinit var engine: BounceEngine
    private lateinit var hudAndModals: BounceHudAndModals
    private lateinit var inputController: BounceInputController

    private val splashController = StartupSplashController()
    private val frameEvents = ArrayList<BounceEvent>(16)

    private var firstFrameNotified = false
    private var lastPersistedPhase = GamePhase.INTRO
    private var lastPersistedScore = 0
    private var lastScreenW = -1
    private var lastScreenH = -1
    private var lastInsetLeftPx = -1
    private var lastInsetRightPx = -1
    private var lastInsetTopPx = -1
    private var lastInsetBottomPx = -1
    private var cachedSafeInsets = SafeAreaInsets.ZERO

    override fun create() {
        worldCam = OrthographicCamera()
        worldViewport = ExtendViewport(WorldConstants.VIRTUAL_W, WorldConstants.VIRTUAL_H, worldCam)
        uiCam = OrthographicCamera()
        uiViewport = ExtendViewport(WorldConstants.VIRTUAL_W, WorldConstants.VIRTUAL_H, uiCam)

        batch = SpriteBatch()
        shapes = ShapeRenderer()

        repository = GameRepository()
        val initialProgress = repository.loadProgress()

        sprites = BounceSprites()
        worldRenderer = BounceWorldRenderer(sprites)
        audio = BounceAudioController()
        engine = BounceEngine(initialProgress = initialProgress)

        hudAndModals = BounceHudAndModals(
            sprites = sprites,
            buildInfo = buildInfo,
            engineProvider = { engine },
            onStartRun = { ruleset, startStageIndex ->
                worldRenderer.resetPools()
                engine.startNewRun(ruleset, startStageIndex)
            },
            onOpenStageSelect = {
                engine.openStageSelect()
            },
            onPauseGame = {
                engine.pauseGame()
                audio.pauseAll()
            },
            onResumeGame = {
                engine.resumeGame()
            },
            onRestartRun = {
                worldRenderer.resetPools()
                engine.restartCurrentRun()
            },
            onAdvanceWave = {
                worldRenderer.resetPools()
                engine.advanceToNextWave()
            },
            onReturnToTitle = {
                worldRenderer.resetPools()
                audio.stopAll()
                engine.returnToReady()
            },
            onUpdateSettings = { newSettings ->
                val updated = repository.saveSettings(engine.progress, newSettings)
                engine.progress = updated
            },
            onResetProgress = {
                val reset = repository.resetProgress(engine.progress)
                engine.progress = reset
            },
            onSkipSplash = {
                splashController.skip()
                engine.completeIntro()
            },
            onUiClick = {
                audio.playUiClick(engine.progress.settings)
            },
            onOpenPrivacy = onOpenPrivacy,
            onRateApp = onRateApp,
        )

        inputController = BounceInputController(
            uiViewport = uiViewport,
            worldViewport = worldViewport,
            engine = engine,
            worldRenderer = worldRenderer,
            hudAndModals = hudAndModals,
            splashController = splashController,
            onLaneMoved = {
                audio.playLaneTick(engine.progress.settings)
            },
            onPauseToggle = {
                when (engine.phase) {
                    GamePhase.PLAYING -> {
                        engine.pauseGame()
                        audio.pauseAll()
                    }
                    GamePhase.PAUSED -> if (hudAndModals.activeSheet == ActiveSheet.NONE) {
                        engine.resumeGame()
                    } else {
                        hudAndModals.closeSheet()
                    }
                    else -> Unit
                }
            },
            onQuickBack = {
                when {
                    hudAndModals.activeSheet != ActiveSheet.NONE -> hudAndModals.closeSheet()
                    engine.phase == GamePhase.STAGE_SELECT -> engine.returnToReady()
                    engine.phase == GamePhase.PLAYING -> {
                        engine.pauseGame()
                        audio.pauseAll()
                    }
                    engine.phase == GamePhase.PAUSED -> engine.resumeGame()
                    else -> Unit
                }
            },
        )
        Gdx.input.inputProcessor = inputController
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
    }

    override fun resize(width: Int, height: Int) {
        worldViewport.update(width, height, true)
        worldCam.position.set(
            BounceControlMapping.computeCameraCenterX(),
            worldViewport.worldHeight * 0.5f,
            0f,
        )
        worldCam.update()
        uiViewport.update(width, height, true)
        lastScreenW = -1
    }

    private fun refreshSafeInsets(): SafeAreaInsets {
        val screenW = Gdx.graphics.width
        val screenH = Gdx.graphics.height
        val lPx = pixelInsets.left
        val rPx = pixelInsets.right
        val tPx = pixelInsets.top
        val bPx = pixelInsets.bottom
        if (screenW != lastScreenW ||
            screenH != lastScreenH ||
            lPx != lastInsetLeftPx ||
            rPx != lastInsetRightPx ||
            tPx != lastInsetTopPx ||
            bPx != lastInsetBottomPx
        ) {
            lastScreenW = screenW
            lastScreenH = screenH
            lastInsetLeftPx = lPx
            lastInsetRightPx = rPx
            lastInsetTopPx = tPx
            lastInsetBottomPx = bPx
            val scaleX = if (screenW > 0) uiViewport.worldWidth / screenW.toFloat() else 0f
            val scaleY = if (screenH > 0) uiViewport.worldHeight / screenH.toFloat() else 0f
            cachedSafeInsets = SafeAreaInsets(
                left = lPx * scaleX,
                right = rPx * scaleX,
                top = tPx * scaleY,
                bottom = bPx * scaleY,
            )
        }
        return cachedSafeInsets
    }

    override fun render() {
        val rawDt = Gdx.graphics.deltaTime
        val systemReducedMotion = buildInfo.systemReducedMotionProvider()
        val effectiveReducedMotion = engine.progress.settings.effectiveReducedMotion(systemReducedMotion)
        val safeInsets = refreshSafeInsets()

        if (splashController.isActive) {
            splashController.step(rawDt, effectiveReducedMotion)
            if (!splashController.isActive) {
                engine.completeIntro()
            }
        }

        frameEvents.clear()
        engine.update(rawDt, frameEvents)

        if (frameEvents.isNotEmpty()) {
            worldRenderer.updateEffects(rawDt.coerceIn(0f, WorldConstants.MAX_DT), effectiveReducedMotion, frameEvents)
            audio.handleEvents(frameEvents, engine.progress.settings, engine.wideBoneActive)
        } else {
            worldRenderer.updateEffects(rawDt.coerceIn(0f, WorldConstants.MAX_DT), effectiveReducedMotion, frameEvents)
        }

        // Persist progress whenever stage clears, naptime ends, or score changes at phase boundaries
        if (engine.phase != lastPersistedPhase ||
            ((engine.phase == GamePhase.STAGE_CLEAR || engine.phase == GamePhase.NAPTIME_OVER) && engine.score != lastPersistedScore)
        ) {
            lastPersistedPhase = engine.phase
            lastPersistedScore = engine.score
            if (engine.phase == GamePhase.STAGE_CLEAR || engine.phase == GamePhase.NAPTIME_OVER || engine.phase == GamePhase.PAUSED) {
                repository.saveProgress(engine.progress)
            }
        }

        var hasBalloon = false
        for (i in 0 until engine.activeFlyers.size) {
            if (engine.activeFlyers[i].kind == FlyerKind.CONFETTI_BALLOON) {
                hasBalloon = true
                break
            }
        }
        audio.syncMusic(
            phase = engine.phase,
            settings = engine.progress.settings,
            splashActive = splashController.isActive,
            hasBalloon = hasBalloon,
            chapter = engine.stageConfig.chapter,
        )

        Gdx.gl.glClearColor(
            GameUiPalette.BG_CANVAS.r,
            GameUiPalette.BG_CANVAS.g,
            GameUiPalette.BG_CANVAS.b,
            1f,
        )
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        worldViewport.apply()
        val worldLeft = worldCam.position.x - worldViewport.worldWidth * 0.5f
        val worldBottom = worldCam.position.y - worldViewport.worldHeight * 0.5f
        batch.projectionMatrix = worldCam.combined
        shapes.projectionMatrix = worldCam.combined
        worldRenderer.render(
            batch = batch,
            shapes = shapes,
            engine = engine,
            leftX = worldLeft,
            bottomY = worldBottom,
            worldW = worldViewport.worldWidth,
            worldH = worldViewport.worldHeight,
            effectiveReducedMotion = effectiveReducedMotion,
            safeInsets = safeInsets,
        )

        uiViewport.apply()
        val uiLeft = uiCam.position.x - uiViewport.worldWidth * 0.5f
        batch.projectionMatrix = uiCam.combined
        shapes.projectionMatrix = uiCam.combined
        hudAndModals.render(
            batch = batch,
            shapes = shapes,
            splash = splashController,
            leftX = uiLeft,
            worldW = uiViewport.worldWidth,
            worldH = uiViewport.worldHeight,
            systemReducedMotion = systemReducedMotion,
            safeInsets = safeInsets,
        )

        if (!firstFrameNotified) {
            firstFrameNotified = true
            onFirstFrameRendered()
        }
    }

    override fun pause() {
        if (engine.phase == GamePhase.PLAYING) {
            engine.pauseGame()
        }
        audio.pauseAll()
        repository.saveProgress(engine.progress)
    }

    override fun dispose() {
        repository.saveProgress(engine.progress)
        audio.dispose()
        sprites.dispose()
        batch.dispose()
        shapes.dispose()
    }
}
