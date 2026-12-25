package com.happypuppy.puppybounce.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.puppybounce.render.BounceSprites
import com.happypuppy.puppybounce.sim.BounceEngine
import com.happypuppy.puppybounce.sim.BounceSettings
import com.happypuppy.puppybounce.sim.ControlPreset
import com.happypuppy.puppybounce.sim.GamePhase
import com.happypuppy.puppybounce.sim.Ruleset
import com.happypuppy.puppybounce.sim.StageCatalog
import com.happypuppy.puppybounce.sim.WorldConstants
import kotlin.math.ceil

data class AppBuildInfo(
    val versionName: String,
    val versionCode: Long,
    val systemReducedMotion: Boolean = false,
    val systemReducedMotionProvider: () -> Boolean = { false },
)

enum class ActiveSheet {
    NONE,
    HOW_TO_PLAY,
    SETTINGS,
    CONFIRM_RESET,
    ABOUT,
}

/**
 * Option A dark-first HUD bar and modal overlays for Puppy Bounce.
 * Maintains >= 48u touch targets, >= 8u gaps, tabular monospace score caching (zero-GC render),
 * and full input isolation while sheets or non-playing screens are visible.
 */
class BounceHudAndModals(
    private val sprites: BounceSprites,
    private val buildInfo: AppBuildInfo,
    private val engineProvider: () -> BounceEngine,
    private val onStartRun: (Ruleset, Int) -> Unit,
    private val onOpenStageSelect: () -> Unit,
    private val onPauseGame: () -> Unit,
    private val onResumeGame: () -> Unit,
    private val onRestartRun: () -> Unit,
    private val onAdvanceWave: () -> Unit,
    private val onReturnToTitle: () -> Unit,
    private val onUpdateSettings: (BounceSettings) -> Unit,
    private val onResetProgress: () -> Unit,
    private val onSkipSplash: () -> Unit,
    private val onUiClick: () -> Unit,
    private val onOpenPrivacy: () -> Unit,
    private val onRateApp: () -> Unit,
) {
    private val layout = GlyphLayout()
    private val scratchColor = Color()
    private val versionText = "v${buildInfo.versionName} (${buildInfo.versionCode})"

    var pendingRuleset: Ruleset = Ruleset.ARCADE_16BIT
    var activeSheet: ActiveSheet = ActiveSheet.NONE
        private set

    // Cached HUD strings so render() performs zero string allocations on steady frames
    private var cachedScoreVal = -1
    private var cachedScoreText = "000000"
    private var cachedRescuedVal = -1
    private var cachedTargetVal = -1
    private var cachedRescuedText = "0/6 PUPS"
    private var cachedStageRuleset: Ruleset? = null
    private var cachedStageChapter = -1
    private var cachedStageWave = -1
    private var cachedStageKey = ""
    private var cachedWideSec = -1
    private var cachedWideText = ""
    private var cachedComboVal = -1
    private var cachedComboText = ""

    // Cached layout geometry rebuilt only when viewport dimensions, safe insets, or pillow count change (zero-GC render)
    private var layoutLeftX = Float.NaN
    private var layoutWorldW = Float.NaN
    private var layoutWorldH = Float.NaN
    private var layoutMaxPillows = -1
    private var layoutSafeInsets = SafeAreaInsets.ZERO
    private var lastSystemReducedMotion = buildInfo.systemReducedMotion

    private var hudLayout = HudBarLayout(0f, WorldConstants.VIRTUAL_W, WorldConstants.ARCADE_MAX_NAP_PILLOWS)
    private var titleLayout = TitleModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
    private var stageSelectLayout = StageSelectModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
    private var pausedLayout = PausedModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
    private var stageClearLayout = StageClearModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
    private var naptimeLayout = NaptimeOverModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
    private var howToLayout = HowToPlayModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
    private var settingsLayout = SettingsModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
    private var confirmResetLayout = ConfirmResetModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)
    private var aboutLayout = AboutModalLayout(WorldConstants.VIRTUAL_W * 0.5f, WorldConstants.VIRTUAL_H * 0.5f)

    val pauseButtonRect: HitRect
        get() = hudLayout.pauseButtonRect

    val pauseHitRect: HitRect
        get() = hudLayout.pauseHitRect

    val hudBottomY: Float
        get() = hudLayout.hudY

    fun closeSheet() {
        activeSheet = ActiveSheet.NONE
    }

    fun skipSplashFromTouch() {
        onSkipSplash()
    }

    private fun ensureLayouts(
        leftX: Float,
        worldW: Float,
        worldH: Float,
        maxNapPillows: Int,
        safeInsets: SafeAreaInsets,
    ) {
        if (leftX != layoutLeftX || worldW != layoutWorldW || worldH != layoutWorldH) {
            layoutLeftX = leftX
            layoutWorldW = worldW
            layoutWorldH = worldH
            layoutMaxPillows = maxNapPillows
            layoutSafeInsets = safeInsets
            val cx = leftX + worldW * 0.5f
            val cy = worldH * 0.5f
            hudLayout = HudBarLayout(leftX, worldW, maxNapPillows, worldH, safeInsets)
            titleLayout = TitleModalLayout(cx, cy)
            stageSelectLayout = StageSelectModalLayout(cx, cy)
            pausedLayout = PausedModalLayout(cx, cy)
            stageClearLayout = StageClearModalLayout(cx, cy)
            naptimeLayout = NaptimeOverModalLayout(cx, cy)
            howToLayout = HowToPlayModalLayout(cx, cy)
            settingsLayout = SettingsModalLayout(cx, cy)
            confirmResetLayout = ConfirmResetModalLayout(cx, cy)
            aboutLayout = AboutModalLayout(cx, cy)
        } else if (maxNapPillows != layoutMaxPillows || safeInsets != layoutSafeInsets) {
            layoutMaxPillows = maxNapPillows
            layoutSafeInsets = safeInsets
            hudLayout = HudBarLayout(leftX, worldW, maxNapPillows, worldH, safeInsets)
        }
    }

    fun render(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        splash: StartupSplashController,
        leftX: Float,
        worldW: Float,
        worldH: Float,
        systemReducedMotion: Boolean = buildInfo.systemReducedMotionProvider(),
        safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
    ) {
        val engine = engineProvider()
        lastSystemReducedMotion = systemReducedMotion
        ensureLayouts(leftX, worldW, worldH, engine.maxNapPillows, safeInsets)
        val cx = leftX + worldW * 0.5f

        if (engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.PAUSED) {
            renderTopHudBar(batch, shapes, engine, leftX, worldW)
        }

        if (activeSheet != ActiveSheet.NONE) {
            when (activeSheet) {
                ActiveSheet.HOW_TO_PLAY -> renderHowToPlaySheet(batch, shapes, cx, leftX, worldW, worldH)
                ActiveSheet.SETTINGS -> renderSettingsSheet(batch, shapes, engine, cx, leftX, worldW, worldH, systemReducedMotion)
                ActiveSheet.CONFIRM_RESET -> renderConfirmResetSheet(batch, shapes, cx, leftX, worldW, worldH)
                ActiveSheet.ABOUT -> renderAboutSheet(batch, shapes, cx, leftX, worldW, worldH)
                ActiveSheet.NONE -> Unit
            }
        } else {
            when {
                BounceControlMapping.shouldRenderTitleModal(engine.phase, splash.isRevealingUnderlying) ->
                    renderTitleModal(batch, shapes, engine, cx, leftX, worldW, worldH)
                engine.phase == GamePhase.STAGE_SELECT -> renderStageSelectModal(batch, shapes, engine, cx, leftX, worldW, worldH)
                engine.phase == GamePhase.PAUSED -> renderPausedModal(batch, shapes, engine, cx, leftX, worldW, worldH)
                engine.phase == GamePhase.STAGE_CLEAR -> renderStageClearModal(batch, shapes, engine, cx, leftX, worldW, worldH)
                engine.phase == GamePhase.NAPTIME_OVER -> renderNaptimeOverModal(batch, shapes, engine, cx, leftX, worldW, worldH)
                else -> Unit
            }
        }

        if (splash.isActive) {
            renderSplashOverlay(batch, shapes, splash, leftX, worldW, worldH)
        }
    }

    private fun renderTopHudBar(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        leftX: Float,
        worldW: Float,
    ) {
        val hud = hudLayout

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(leftX, hud.hudY, worldW, hud.hudBackgroundH)
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(leftX, hud.hudY, worldW, 2f)

        // Stage / Mode pill
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            hud.stagePillRect.x,
            hud.stagePillRect.y,
            hud.stagePillRect.w,
            hud.stagePillRect.h,
            8f,
            GameUiPalette.SURFACE_ELEVATED,
        )

        // Wide Bone timer chip
        if (engine.wideBoneActive) {
            GameUiPrimitives.drawRoundedRectFilled(
                shapes,
                hud.widePillRect.x,
                hud.widePillRect.y,
                hud.widePillRect.w,
                hud.widePillRect.h,
                8f,
                GameUiPalette.ACCENT_WARN,
            )
        }

        // Combo pill
        if (engine.combo > 1) {
            GameUiPrimitives.drawRoundedRectFilled(
                shapes,
                hud.comboPillRect.x,
                hud.comboPillRect.y,
                hud.comboPillRect.w,
                hud.comboPillRect.h,
                8f,
                GameUiPalette.ACCENT_SUCCESS,
            )
        }

        // Pause button (>= 48u, Tier 1 vector pause bars)
        GameUiPrimitives.drawButtonFilled(
            shapes = shapes,
            rect = hud.pauseButtonRect,
            bg = GameUiPalette.SURFACE_ELEVATED,
            radius = 10f,
            borderColor = GameUiPalette.BORDER_SUBTLE,
        )
        BounceUiIcons.drawPauseIcon(shapes, hud.pauseButtonRect.centerX, hud.pauseButtonRect.centerY, GameUiPalette.TEXT_PRIMARY)
        shapes.end()

        // Cache formatted text values only when changed
        if (engine.score != cachedScoreVal) {
            cachedScoreVal = engine.score
            cachedScoreText = engine.score.toString().padStart(6, '0')
        }
        val target = if (engine.ruleset == Ruleset.ARCADE_16BIT) engine.stageConfig.targetPuppies else 0
        if (engine.rescuedInWave != cachedRescuedVal || target != cachedTargetVal) {
            cachedRescuedVal = engine.rescuedInWave
            cachedTargetVal = target
            cachedRescuedText = if (engine.ruleset == Ruleset.ARCADE_16BIT) {
                "${engine.rescuedInWave}/${engine.stageConfig.targetPuppies} PUPS"
            } else {
                "${engine.totalRescuedInRun} PUPS"
            }
        }
        val curRuleset = engine.ruleset
        val curChapter = engine.stageConfig.chapter
        val curWave = engine.stageConfig.waveInChapter
        if (curRuleset != cachedStageRuleset ||
            curChapter != cachedStageChapter ||
            curWave != cachedStageWave
        ) {
            cachedStageRuleset = curRuleset
            cachedStageChapter = curChapter
            cachedStageWave = curWave
            cachedStageKey = when (curRuleset) {
                Ruleset.ARCADE_16BIT -> "C$curChapter-W$curWave"
                Ruleset.CLASSIC_1984 -> "CLASSIC"
                Ruleset.ENDLESS_MEADOW -> "ENDLESS"
            }
        }
        val wideSec = ceil(engine.wideBoneTimer).toInt()
        if (wideSec != cachedWideSec) {
            cachedWideSec = wideSec
            cachedWideText = "WIDE ${wideSec}s"
        }
        if (engine.combo != cachedComboVal) {
            cachedComboVal = engine.combo
            cachedComboText = "x${engine.combo}"
        }

        batch.begin()
        // Nap Pillows row
        for (i in 0 until engine.maxNapPillows) {
            val tex = if (i < engine.napPillowsUsed) sprites.hudNapPillowSnooze else sprites.hudNapPillowOpen
            val drawH = 26f
            val drawW = tex.width * (drawH / tex.height.toFloat())
            batch.draw(tex, hud.pillowsStartX + i * hud.pillowsPitch, hud.hudY + 13f, drawW, drawH)
        }

        val cy = hud.centerY
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            cachedStageKey,
            hud.stagePillRect.centerX,
            hud.stagePillRect.centerY,
            BounceTypography.HUD_PILL,
            GameUiPalette.ACCENT_PRIMARY,
        )

        if (engine.wideBoneActive) {
            GameUiPrimitives.drawCenteredText(
                batch,
                sprites.font,
                layout,
                cachedWideText,
                hud.widePillRect.centerX,
                hud.widePillRect.centerY,
                BounceTypography.HUD_PILL,
                GameUiPalette.BUTTON_TEXT_DARK,
            )
        }

        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            cachedRescuedText,
            hud.rescuedCenterX,
            cy,
            BounceTypography.HUD_LABEL,
            GameUiPalette.TEXT_PRIMARY,
        )

        if (engine.combo > 1) {
            GameUiPrimitives.drawCenteredText(
                batch,
                sprites.font,
                layout,
                cachedComboText,
                hud.comboPillRect.centerX,
                hud.comboPillRect.centerY,
                BounceTypography.HUD_LABEL,
                GameUiPalette.BUTTON_TEXT_DARK,
            )
        }

        GameUiPrimitives.drawRightText(
            batch = batch,
            font = sprites.font,
            layout = layout,
            text = cachedScoreText,
            rightX = hud.scoreRightX,
            centerY = cy,
            scale = BounceTypography.HUD_SCORE,
            color = GameUiPalette.TEXT_PRIMARY,
        )
        batch.end()
    }

    private fun renderTitleModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        leftX: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val m = titleLayout
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, m.card, GameUiPalette.ACCENT_PRIMARY, leftX)

        val rulesets = Ruleset.entries
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in 0..2) {
            val selected = rulesets[i] == pendingRuleset
            GameUiPrimitives.drawButtonFilled(
                shapes = shapes,
                rect = m.rulesetRects[i],
                bg = if (selected) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
                radius = 10f,
                borderColor = if (selected) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE,
            )
        }
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            m.statsPillRect.x,
            m.statsPillRect.y,
            m.statsPillRect.w,
            m.statsPillRect.h,
            999f,
            GameUiPalette.SURFACE_ELEVATED,
        )
        GameUiPrimitives.drawButtonFilled(shapes, m.playRect, GameUiPalette.ACCENT_SUCCESS, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, m.chaptersRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, m.howToRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawHelpIcon(shapes, m.howToRect.x + BounceUiControls.ICON_INSET_X, m.howToRect.centerY, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.82f)
        GameUiPrimitives.drawButtonFilled(shapes, m.settingsRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawSettingsGearIcon(shapes, m.settingsRect.x + BounceUiControls.ICON_INSET_X, m.settingsRect.centerY, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.82f)
        GameUiPrimitives.drawButtonFilled(shapes, m.aboutRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawInfoIcon(shapes, m.aboutRect.x + BounceUiControls.ICON_INSET_X, m.aboutRect.centerY, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.82f)
        shapes.end()

        batch.begin()
        // Cute header mascot sprites flanking title
        drawMiniSprite(batch, sprites.pupBiscuitHappy, m.mascotLeftX, m.mascotBottomY, m.mascotH)
        drawMiniSprite(batch, sprites.pupFluffyHappy, m.mascotRightX, m.mascotBottomY, m.mascotH)

        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "PUPPY BOUNCE",
            cx,
            m.titleY,
            BounceTypography.HERO_TITLE,
            GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            TitleModalLayout.SUBTITLE,
            cx,
            m.subtitleY,
            BounceTypography.SUBTITLE,
            GameUiPalette.TEXT_SECONDARY,
        )

        for (i in 0..2) {
            val selected = rulesets[i] == pendingRuleset
            val r = m.rulesetRects[i]
            GameUiPrimitives.drawCenteredText(
                batch,
                sprites.font,
                layout,
                rulesets[i].displayName,
                r.centerX,
                r.centerY,
                BounceTypography.SETTINGS_BUTTON,
                if (selected) GameUiPalette.BUTTON_TEXT_DARK else GameUiPalette.TEXT_PRIMARY,
            )
        }

        val best = engine.progress.highScoreFor(pendingRuleset)
        val bestStr = "BEST: $best   RESCUED: ${engine.progress.totalPuppiesRescued}"
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            bestStr,
            m.statsPillRect.centerX,
            m.statsPillRect.centerY,
            BounceTypography.SUBTITLE,
            GameUiPalette.ACCENT_WARN,
        )

        val playLabel = if (pendingRuleset == Ruleset.ARCADE_16BIT) "PLAY ARCADE" else "PLAY ${pendingRuleset.displayName}"
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, playLabel, m.playRect.centerX, m.playRect.centerY, BounceTypography.PRIMARY_CTA, GameUiPalette.BUTTON_TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "CHAPTERS (15)", m.chaptersRect.centerX, m.chaptersRect.centerY, BounceTypography.BUTTON_LABEL, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "HOW TO PLAY", m.howToRect.centerX + BounceUiControls.ICON_TEXT_SHIFT_X, m.howToRect.centerY, BounceTypography.BUTTON_LABEL, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "SETTINGS", m.settingsRect.centerX + BounceUiControls.ICON_TEXT_SHIFT_X, m.settingsRect.centerY, BounceTypography.BUTTON_LABEL, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "ABOUT", m.aboutRect.centerX + BounceUiControls.ICON_TEXT_SHIFT_X, m.aboutRect.centerY, BounceTypography.BUTTON_LABEL, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderStageSelectModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        leftX: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val m = stageSelectLayout
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, m.card, GameUiPalette.ACCENT_PRIMARY, leftX)

        val unlocked = engine.progress.highestUnlockedStage
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (ch in 0 until 5) {
            val labelRect = m.chapterLabelRects[ch]
            GameUiPrimitives.drawRoundedRectFilled(
                shapes,
                labelRect.x,
                labelRect.y,
                labelRect.w,
                labelRect.h,
                10f,
                GameUiPalette.SURFACE_ELEVATED,
            )
            for (w in 0 until 3) {
                val idx = ch * 3 + w
                val isUnlocked = (idx + 1) <= unlocked
                GameUiPrimitives.drawButtonFilled(
                    shapes,
                    m.stageButtons[idx],
                    bg = if (isUnlocked) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
                    radius = 10f,
                    borderColor = if (isUnlocked) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE,
                )
            }
        }
        GameUiPrimitives.drawButtonFilled(shapes, m.backRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawBackArrowIcon(shapes, m.backRect.x + BounceUiControls.ICON_INSET_X, m.backRect.centerY, GameUiPalette.TEXT_PRIMARY, 0.86f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "SELECT CHAPTER & WAVE",
            cx,
            m.titleY,
            BounceTypography.MODAL_TITLE,
            GameUiPalette.TEXT_PRIMARY,
        )
        for (ch in 0 until 5) {
            val labelRect = m.chapterLabelRects[ch]
            GameUiPrimitives.drawLeftText(
                batch,
                sprites.font,
                layout,
                StageSelectModalLayout.CHAPTER_TITLES[ch],
                m.chapterLabelTextX,
                labelRect.centerY,
                BounceTypography.BUTTON_LABEL,
                GameUiPalette.TEXT_PRIMARY,
            )
            for (w in 0 until 3) {
                val idx = ch * 3 + w
                val isUnlocked = (idx + 1) <= unlocked
                val r = m.stageButtons[idx]
                GameUiPrimitives.drawCenteredText(
                    batch,
                    sprites.font,
                    layout,
                    if (isUnlocked) "W${w + 1}" else "LOCK",
                    r.centerX,
                    r.centerY,
                    BounceTypography.BUTTON_LABEL,
                    if (isUnlocked) GameUiPalette.BUTTON_TEXT_DARK else GameUiPalette.TEXT_SECONDARY,
                )
            }
        }
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "BACK",
            m.backRect.centerX + BounceUiControls.ICON_TEXT_SHIFT_X,
            m.backRect.centerY,
            BounceTypography.PRIMARY_CTA,
            GameUiPalette.TEXT_PRIMARY,
        )
        batch.end()
    }

    private fun renderPausedModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        leftX: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val m = pausedLayout
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, m.card, GameUiPalette.ACCENT_PRIMARY, leftX)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, m.resumeRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, m.restartRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawRestartIcon(shapes, m.restartRect.x + BounceUiControls.ICON_INSET_X, m.restartRect.centerY, GameUiPalette.ACCENT_PRIMARY, 0.82f)
        GameUiPrimitives.drawButtonFilled(shapes, m.settingsRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawSettingsGearIcon(shapes, m.settingsRect.x + BounceUiControls.ICON_INSET_X, m.settingsRect.centerY, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.82f)
        GameUiPrimitives.drawButtonFilled(shapes, m.menuRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawHomeIcon(shapes, m.menuRect.x + BounceUiControls.ICON_INSET_X, m.menuRect.centerY, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.82f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "PAUSED", cx, m.titleY, BounceTypography.MODAL_TITLE, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "SCORE: ${engine.score}", cx, m.scoreY, BounceTypography.SUBTITLE, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "RESUME", m.resumeRect.centerX, m.resumeRect.centerY, BounceTypography.PRIMARY_CTA, GameUiPalette.BUTTON_TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "RESTART WAVE", m.restartRect.centerX + BounceUiControls.ICON_TEXT_SHIFT_X, m.restartRect.centerY, BounceTypography.BUTTON_LABEL, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "SETTINGS", m.settingsRect.centerX + BounceUiControls.ICON_TEXT_SHIFT_X, m.settingsRect.centerY, BounceTypography.BUTTON_LABEL, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "MAIN MENU", m.menuRect.centerX + BounceUiControls.ICON_TEXT_SHIFT_X, m.menuRect.centerY, BounceTypography.BUTTON_LABEL, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderStageClearModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        leftX: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val m = stageClearLayout
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, m.card, GameUiPalette.ACCENT_SUCCESS, leftX)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, m.nextRect, GameUiPalette.ACCENT_SUCCESS, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, m.menuRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawHomeIcon(shapes, m.menuRect.x + BounceUiControls.ICON_INSET_X, m.menuRect.centerY, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.82f)
        shapes.end()

        batch.begin()
        drawMiniSprite(batch, sprites.mamaBiscuitCheer, m.mascotLeftX, m.mascotLeftBottomY, m.mascotLeftH)
        drawMiniSprite(batch, sprites.fxConfettiBurst, m.mascotRightX, m.mascotRightBottomY, m.mascotRightH)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "WAVE CLEAR!", cx, m.titleY, BounceTypography.MODAL_TITLE, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "Ch.${engine.stageConfig.chapter} Wave ${engine.stageConfig.waveInChapter}: ${engine.stageConfig.chapterTitle}",
            cx,
            m.subtitleY,
            BounceTypography.SUBTITLE,
            GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "Rescued ${engine.rescuedInWave} Pups   Score: ${engine.score}",
            cx,
            m.statsY,
            BounceTypography.SETTINGS_BUTTON,
            GameUiPalette.TEXT_PRIMARY,
        )
        if (engine.lastStageWideAwakeBonus > 0) {
            val bonusMsg = if (engine.lastStagePillowFluffed) {
                "WIDE AWAKE! +${engine.lastStageWideAwakeBonus} & 1 Pillow Fluffed"
            } else {
                "WIDE AWAKE! +${engine.lastStageWideAwakeBonus} Bonus"
            }
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, bonusMsg, cx, m.bonusY, BounceTypography.SUBTITLE, GameUiPalette.ACCENT_WARN)
        }
        val nextLabel = if (engine.currentStageIndex + 1 >= StageCatalog.TOTAL_ARCADE_STAGES) "PLAY FINALE AGAIN" else "NEXT WAVE"
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, nextLabel, m.nextRect.centerX, m.nextRect.centerY, BounceTypography.PRIMARY_CTA, GameUiPalette.BUTTON_TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "MAIN MENU", m.menuRect.centerX + BounceUiControls.ICON_TEXT_SHIFT_X, m.menuRect.centerY, BounceTypography.BUTTON_LABEL, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderNaptimeOverModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        leftX: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val m = naptimeLayout
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, m.card, GameUiPalette.ACCENT_WARN, leftX)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            m.snoozePanelRect.x,
            m.snoozePanelRect.y,
            m.snoozePanelRect.w,
            m.snoozePanelRect.h,
            12f,
            GameUiPalette.SURFACE_ELEVATED,
        )
        GameUiPrimitives.drawButtonFilled(shapes, m.againRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, m.menuRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawHomeIcon(shapes, m.menuRect.x + BounceUiControls.ICON_INSET_X, m.menuRect.centerY, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.82f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            NaptimeOverModalLayout.TITLE,
            cx,
            m.titleY,
            BounceTypography.MODAL_TITLE,
            GameUiPalette.ACCENT_WARN,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            NaptimeOverModalLayout.BODY_LINE_1,
            cx,
            m.bodyLine1Y,
            BounceTypography.BODY,
            GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            NaptimeOverModalLayout.BODY_LINE_2,
            cx,
            m.bodyLine2Y,
            BounceTypography.BODY,
            GameUiPalette.TEXT_SECONDARY,
        )

        // Row of cozy snoozing puppies + dream bubbles
        val count = engine.snoozingPups.size.coerceAtLeast(1)
        val spacing = 68f
        val startX = cx - (count - 1) * spacing * 0.5f
        for (i in 0 until count) {
            val pupTex = if (i < engine.snoozingPups.size) {
                sprites.puppyNap(engine.snoozingPups[i].breed)
            } else {
                sprites.pupBiscuitNap
            }
            drawMiniSprite(batch, pupTex, startX + i * spacing, m.snoozePupBottomY, 32f)
            drawMiniSprite(batch, sprites.fxZzzBubble, startX + i * spacing + 16f, m.snoozeZzzBottomY, 18f)
        }

        val best = engine.progress.highScoreFor(engine.ruleset)
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "SCORE: ${engine.score}   BEST: $best",
            cx,
            m.scoreY,
            BounceTypography.SETTINGS_BUTTON,
            GameUiPalette.TEXT_PRIMARY,
        )
        if (engine.isNewBestInRun) {
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "NEW BEST!", cx, m.subScoreY, BounceTypography.SUBTITLE, GameUiPalette.ACCENT_SUCCESS)
        } else {
            GameUiPrimitives.drawCenteredText(
                batch,
                sprites.font,
                layout,
                "Puppies Rescued This Run: ${engine.totalRescuedInRun}",
                cx,
                m.subScoreY,
                BounceTypography.SUBTITLE,
                GameUiPalette.TEXT_SECONDARY,
            )
        }

        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "PLAY AGAIN", m.againRect.centerX, m.againRect.centerY, BounceTypography.PRIMARY_CTA, GameUiPalette.BUTTON_TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "MAIN MENU", m.menuRect.centerX + BounceUiControls.ICON_TEXT_SHIFT_X, m.menuRect.centerY, BounceTypography.BUTTON_LABEL, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderHowToPlaySheet(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        cx: Float,
        leftX: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val m = howToLayout
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, m.card, GameUiPalette.ACCENT_PRIMARY, leftX)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, m.closeXRect, GameUiPalette.SURFACE_ELEVATED, 10f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawCloseIcon(shapes, m.closeXRect.centerX, m.closeXRect.centerY, GameUiPalette.TEXT_PRIMARY, 0.86f)
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            m.panelRect.x,
            m.panelRect.y,
            m.panelRect.w,
            m.panelRect.h,
            12f,
            GameUiPalette.SURFACE_ELEVATED,
        )
        GameUiPrimitives.drawButtonFilled(shapes, m.gotItRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "HOW TO PLAY", cx, m.titleY, BounceTypography.MODAL_TITLE, GameUiPalette.TEXT_PRIMARY)
        for (i in HowToPlayModalLayout.LINES.indices) {
            GameUiPrimitives.drawLeftText(
                batch,
                sprites.font,
                layout,
                HowToPlayModalLayout.LINES[i],
                m.lineTextX,
                m.lineStartY - i * m.linePitch,
                BounceTypography.BODY,
                GameUiPalette.TEXT_PRIMARY,
            )
        }
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "GOT IT!",
            m.gotItRect.centerX,
            m.gotItRect.centerY,
            BounceTypography.PRIMARY_CTA,
            GameUiPalette.BUTTON_TEXT_DARK,
        )
        batch.end()
    }

    private fun renderSettingsSheet(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        leftX: Float,
        worldW: Float,
        worldH: Float,
        systemReducedMotion: Boolean,
    ) {
        val m = settingsLayout
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, m.card, GameUiPalette.ACCENT_PRIMARY, leftX)

        val settings = engine.progress.settings
        val effectiveMotion = settings.effectiveReducedMotion(systemReducedMotion)
        val presets = ControlPreset.entries

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, m.closeXRect, GameUiPalette.SURFACE_ELEVATED, 10f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawCloseIcon(shapes, m.closeXRect.centerX, m.closeXRect.centerY, GameUiPalette.TEXT_PRIMARY, 0.86f)
        drawToggleButton(shapes, m.musicRect, settings.musicEnabled)
        BounceUiIcons.drawMusicIcon(
            shapes, m.musicRect.x + BounceUiControls.ICON_INSET_X, m.musicRect.centerY,
            if (settings.musicEnabled) GameUiPalette.BUTTON_TEXT_DARK else GameUiPalette.TEXT_SECONDARY,
            muted = !settings.musicEnabled, scale = 0.80f,
        )
        drawToggleButton(shapes, m.sfxRect, settings.sfxEnabled)
        BounceUiIcons.drawSpeakerIcon(
            shapes, m.sfxRect.x + BounceUiControls.ICON_INSET_X, m.sfxRect.centerY,
            if (settings.sfxEnabled) GameUiPalette.BUTTON_TEXT_DARK else GameUiPalette.TEXT_SECONDARY,
            muted = !settings.sfxEnabled, scale = 0.80f,
        )
        drawToggleButton(shapes, m.hapticsRect, settings.hapticsEnabled)
        BounceUiIcons.drawHapticsIcon(
            shapes, m.hapticsRect.x + BounceUiControls.ICON_INSET_X, m.hapticsRect.centerY,
            if (settings.hapticsEnabled) GameUiPalette.BUTTON_TEXT_DARK else GameUiPalette.TEXT_SECONDARY,
            if (settings.hapticsEnabled) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.SURFACE_ELEVATED,
            muted = !settings.hapticsEnabled, scale = 0.80f,
        )
        for (i in 0..2) {
            val active = settings.controlPreset == presets[i]
            GameUiPrimitives.drawButtonFilled(
                shapes,
                m.presetRects[i],
                if (active) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
                10f,
                if (active) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE,
            )
        }
        drawToggleButton(shapes, m.motionRect, effectiveMotion)
        BounceUiIcons.drawMotionIcon(
            shapes, m.motionRect.x + BounceUiControls.ICON_INSET_X, m.motionRect.centerY,
            if (effectiveMotion) GameUiPalette.BUTTON_TEXT_DARK else GameUiPalette.TEXT_SECONDARY,
            reduced = effectiveMotion, scale = 0.80f,
        )
        GameUiPrimitives.drawButtonFilled(shapes, m.resetRect, GameUiPalette.SURFACE_ELEVATED, 10f, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawButtonFilled(shapes, m.aboutRect, GameUiPalette.SURFACE_ELEVATED, 10f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawInfoIcon(
            shapes, m.aboutRect.x + BounceUiControls.ICON_INSET_X, m.aboutRect.centerY,
            GameUiPalette.ACCENT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, scale = 0.82f,
        )
        GameUiPrimitives.drawButtonFilled(shapes, m.doneRect, GameUiPalette.ACCENT_PRIMARY, 10f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "SETTINGS", cx, m.titleY, BounceTypography.MODAL_TITLE, GameUiPalette.TEXT_PRIMARY)

        GameUiPrimitives.drawLeftText(batch, sprites.font, layout, "AUDIO & FEEDBACK", m.headerX, m.audioHeaderY, BounceTypography.SECTION_HEADER, GameUiPalette.TEXT_SECONDARY)
        drawToggleLabel(batch, m.musicRect, "MUSIC: ${if (settings.musicEnabled) "ON" else "OFF"}", settings.musicEnabled, shiftX = BounceUiControls.ICON_TEXT_SHIFT_X)
        drawToggleLabel(batch, m.sfxRect, "SFX: ${if (settings.sfxEnabled) "ON" else "OFF"}", settings.sfxEnabled, shiftX = BounceUiControls.ICON_TEXT_SHIFT_X)
        drawToggleLabel(batch, m.hapticsRect, "HAPTICS: ${if (settings.hapticsEnabled) "ON" else "OFF"}", settings.hapticsEnabled, shiftX = BounceUiControls.ICON_TEXT_SHIFT_X)

        GameUiPrimitives.drawLeftText(batch, sprites.font, layout, "TOUCH CONTROL PRESET", m.headerX, m.controlsHeaderY, BounceTypography.SECTION_HEADER, GameUiPalette.TEXT_SECONDARY)
        for (i in 0..2) {
            val r = m.presetRects[i]
            val active = settings.controlPreset == presets[i]
            GameUiPrimitives.drawCenteredText(
                batch,
                sprites.font,
                layout,
                presets[i].label,
                r.centerX,
                r.centerY,
                BounceTypography.SETTINGS_BUTTON,
                if (active) GameUiPalette.BUTTON_TEXT_DARK else GameUiPalette.TEXT_PRIMARY,
            )
        }

        GameUiPrimitives.drawLeftText(batch, sprites.font, layout, "ACCESSIBILITY & DATA", m.headerX, m.accessHeaderY, BounceTypography.SECTION_HEADER, GameUiPalette.TEXT_SECONDARY)
        val motionLabel = when {
            systemReducedMotion -> "REDUCED MOTION: SYSTEM"
            settings.reducedMotion -> "REDUCED MOTION: ON"
            else -> "REDUCED MOTION: OFF"
        }
        drawToggleLabel(batch, m.motionRect, motionLabel, effectiveMotion, shiftX = BounceUiControls.ICON_TEXT_SHIFT_X)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "RESET PROGRESS", m.resetRect.centerX, m.resetRect.centerY, BounceTypography.SETTINGS_BUTTON, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "ABOUT PUPPY BOUNCE", m.aboutRect.centerX + BounceUiControls.ICON_TEXT_SHIFT_X, m.aboutRect.centerY, BounceTypography.SETTINGS_BUTTON, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "DONE", m.doneRect.centerX, m.doneRect.centerY, BounceTypography.PRIMARY_CTA, GameUiPalette.BUTTON_TEXT_DARK)
        batch.end()
    }

    private fun renderConfirmResetSheet(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        cx: Float,
        leftX: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val m = confirmResetLayout
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, m.card, GameUiPalette.ACCENT_DANGER, leftX)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, m.cancelRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, m.resetRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.ACCENT_DANGER)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, ConfirmResetModalLayout.TITLE, cx, m.titleY, BounceTypography.MODAL_TITLE, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            ConfirmResetModalLayout.BODY_LINE_1,
            cx,
            m.bodyLine1Y,
            BounceTypography.BODY,
            GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            ConfirmResetModalLayout.BODY_LINE_2,
            cx,
            m.bodyLine2Y,
            BounceTypography.BODY,
            GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "CANCEL", m.cancelRect.centerX, m.cancelRect.centerY, BounceTypography.PRIMARY_CTA, GameUiPalette.BUTTON_TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "RESET", m.resetRect.centerX, m.resetRect.centerY, BounceTypography.PRIMARY_CTA, GameUiPalette.ACCENT_DANGER)
        batch.end()
    }

    private fun renderAboutSheet(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        cx: Float,
        leftX: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val m = aboutLayout
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, m.card, GameUiPalette.ACCENT_PRIMARY, leftX)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, m.closeXRect, GameUiPalette.SURFACE_ELEVATED, 10f, GameUiPalette.BORDER_SUBTLE)
        BounceUiIcons.drawCloseIcon(shapes, m.closeXRect.centerX, m.closeXRect.centerY, GameUiPalette.TEXT_PRIMARY, 0.86f)
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            m.trustPillRect.x,
            m.trustPillRect.y,
            m.trustPillRect.w,
            m.trustPillRect.h,
            999f,
            GameUiPalette.SURFACE_ELEVATED,
        )
        GameUiPrimitives.drawButtonFilled(shapes, m.privacyRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, m.rateRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, m.closeRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        shapes.end()

        batch.begin()
        val logoTex = sprites.happyPuppyLogo
        val logoH = m.logoH
        val logoW = logoTex.width * (logoH / logoTex.height.toFloat())
        batch.draw(logoTex, cx - logoW * 0.5f, m.logoBottomY, logoW, logoH)

        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            AboutModalLayout.APP_NAME,
            cx,
            m.appNameY,
            BounceTypography.ABOUT_APP_NAME,
            GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            versionText,
            cx,
            m.versionY,
            BounceTypography.ABOUT_VERSION,
            GameUiPalette.TEXT_SECONDARY,
        )
        val trustText = AboutModalLayout.TRUST_TEXT
        val trustMaxW = m.trustPillRect.w - 24f
        sprites.font.data.setScale(BounceTypography.TRUST_PILL)
        layout.setText(sprites.font, trustText)
        val trustScale = if (layout.width > trustMaxW && layout.width > 0f) {
            BounceTypography.TRUST_PILL * (trustMaxW / layout.width)
        } else {
            BounceTypography.TRUST_PILL
        }
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            trustText,
            m.trustPillRect.centerX,
            m.trustPillRect.centerY,
            trustScale,
            GameUiPalette.ACCENT_SUCCESS,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            AboutModalLayout.TAGLINE,
            cx,
            m.taglineY,
            BounceTypography.FOOTER,
            GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            AboutModalLayout.FOOTER,
            cx,
            m.footerY,
            BounceTypography.FOOTER,
            GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "PRIVACY POLICY", m.privacyRect.centerX, m.privacyRect.centerY, BounceTypography.BUTTON_LABEL, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "RATE ON PLAY", m.rateRect.centerX, m.rateRect.centerY, BounceTypography.BUTTON_LABEL, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "CLOSE", m.closeRect.centerX, m.closeRect.centerY, BounceTypography.PRIMARY_CTA, GameUiPalette.BUTTON_TEXT_DARK)
        batch.end()
    }

    private fun renderSplashOverlay(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        splash: StartupSplashController,
        leftX: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val cx = leftX + worldW * 0.5f
        val cy = worldH * 0.5f

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        scratchColor.set(GameUiPalette.BG_CANVAS)
        scratchColor.a = splash.backdropAlpha
        shapes.color = scratchColor
        shapes.rect(leftX, 0f, worldW, worldH)

        if (splash.contentAlpha > 0.01f) {
            val barW = 240f
            val barX = cx - barW * 0.5f
            val barY = cy - 118f
            scratchColor.set(GameUiPalette.SURFACE_ELEVATED)
            scratchColor.a = splash.contentAlpha
            GameUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, barW, 8f, 4f, scratchColor)

            scratchColor.set(GameUiPalette.ACCENT_PRIMARY)
            scratchColor.a = splash.contentAlpha
            GameUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, (barW * splash.progress).coerceAtLeast(8f), 8f, 4f, scratchColor)
        }
        shapes.end()

        if (splash.contentAlpha > 0.01f) {
            batch.begin()
            val scale = splash.contentScale
            val logoTex = sprites.happyPuppyLogo
            val logoH = 84f * scale
            val logoW = logoTex.width * (logoH / logoTex.height.toFloat())
            batch.setColor(1f, 1f, 1f, splash.contentAlpha)
            batch.draw(logoTex, cx - logoW * 0.5f, cy + 48f, logoW, logoH)

            drawMiniSprite(batch, sprites.pupBiscuitFly, cx - 150f, cy - 30f, 48f * scale, splash.contentAlpha)
            drawMiniSprite(batch, sprites.marshmallowNormal, cx + 150f, cy - 26f, 34f * scale, splash.contentAlpha)
            batch.setColor(1f, 1f, 1f, 1f)

            scratchColor.set(GameUiPalette.TEXT_SECONDARY)
            scratchColor.a = splash.contentAlpha
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "HAPPY PUPPY APPS PRESENTS", cx, cy + 20f, BounceTypography.SUBTITLE, scratchColor)

            scratchColor.set(GameUiPalette.TEXT_PRIMARY)
            scratchColor.a = splash.contentAlpha
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "PUPPY BOUNCE", cx, cy - 34f, BounceTypography.HERO_TITLE * scale, scratchColor)

            scratchColor.set(GameUiPalette.ACCENT_PRIMARY)
            scratchColor.a = splash.contentAlpha * 0.85f
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "TAP TO SKIP", cx, cy - 154f, BounceTypography.FOOTER, scratchColor)
            batch.end()
        }
    }

    fun handleTouchDown(ux: Float, uy: Float): Boolean {
        val engine = engineProvider()

        if (activeSheet != ActiveSheet.NONE) {
            when (activeSheet) {
                ActiveSheet.HOW_TO_PLAY -> {
                    if (howToLayout.gotItHitRect.contains(ux, uy) || howToLayout.closeXHitRect.contains(ux, uy)) {
                        onUiClick()
                        activeSheet = ActiveSheet.NONE
                    }
                }
                ActiveSheet.SETTINGS -> handleSettingsTouch(ux, uy, engine)
                ActiveSheet.CONFIRM_RESET -> {
                    if (confirmResetLayout.cancelHitRect.contains(ux, uy)) {
                        onUiClick()
                        activeSheet = ActiveSheet.SETTINGS
                    } else if (confirmResetLayout.resetHitRect.contains(ux, uy)) {
                        onUiClick()
                        onResetProgress()
                        activeSheet = ActiveSheet.SETTINGS
                    }
                }
                ActiveSheet.ABOUT -> {
                    when {
                        aboutLayout.privacyHitRect.contains(ux, uy) -> {
                            onUiClick()
                            onOpenPrivacy()
                        }
                        aboutLayout.rateHitRect.contains(ux, uy) -> {
                            onUiClick()
                            onRateApp()
                        }
                        aboutLayout.closeHitRect.contains(ux, uy) || aboutLayout.closeXHitRect.contains(ux, uy) -> {
                            onUiClick()
                            activeSheet = ActiveSheet.NONE
                        }
                    }
                }
                ActiveSheet.NONE -> Unit
            }
            return true
        }

        when (engine.phase) {
            GamePhase.READY -> {
                for (i in 0..2) {
                    if (titleLayout.rulesetHitRects[i].contains(ux, uy)) {
                        onUiClick()
                        pendingRuleset = Ruleset.entries[i]
                        return true
                    }
                }
                when {
                    titleLayout.playHitRect.contains(ux, uy) -> {
                        onUiClick()
                        onStartRun(pendingRuleset, 0)
                    }
                    titleLayout.chaptersHitRect.contains(ux, uy) -> {
                        onUiClick()
                        onOpenStageSelect()
                    }
                    titleLayout.howToHitRect.contains(ux, uy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.HOW_TO_PLAY
                    }
                    titleLayout.settingsHitRect.contains(ux, uy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.SETTINGS
                    }
                    titleLayout.aboutHitRect.contains(ux, uy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.ABOUT
                    }
                }
            }
            GamePhase.STAGE_SELECT -> {
                if (stageSelectLayout.backHitRect.contains(ux, uy)) {
                    onUiClick()
                    onReturnToTitle()
                    return true
                }
                val unlocked = engine.progress.highestUnlockedStage
                for (idx in stageSelectLayout.stageButtonHitRects.indices) {
                    if ((idx + 1) <= unlocked && stageSelectLayout.stageButtonHitRects[idx].contains(ux, uy)) {
                        onUiClick()
                        pendingRuleset = Ruleset.ARCADE_16BIT
                        onStartRun(Ruleset.ARCADE_16BIT, idx)
                        return true
                    }
                }
            }
            GamePhase.PAUSED -> {
                when {
                    pausedLayout.resumeHitRect.contains(ux, uy) -> {
                        onUiClick()
                        onResumeGame()
                    }
                    pausedLayout.restartHitRect.contains(ux, uy) -> {
                        onUiClick()
                        onRestartRun()
                    }
                    pausedLayout.settingsHitRect.contains(ux, uy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.SETTINGS
                    }
                    pausedLayout.menuHitRect.contains(ux, uy) -> {
                        onUiClick()
                        onReturnToTitle()
                    }
                }
            }
            GamePhase.STAGE_CLEAR -> {
                when {
                    stageClearLayout.nextHitRect.contains(ux, uy) -> {
                        onUiClick()
                        onAdvanceWave()
                    }
                    stageClearLayout.menuHitRect.contains(ux, uy) -> {
                        onUiClick()
                        onReturnToTitle()
                    }
                }
            }
            GamePhase.NAPTIME_OVER -> {
                when {
                    naptimeLayout.againHitRect.contains(ux, uy) -> {
                        onUiClick()
                        onRestartRun()
                    }
                    naptimeLayout.menuHitRect.contains(ux, uy) -> {
                        onUiClick()
                        onReturnToTitle()
                    }
                }
            }
            else -> Unit
        }
        return true
    }

    private fun handleSettingsTouch(ux: Float, uy: Float, engine: BounceEngine) {
        val cur = engine.progress.settings
        val m = settingsLayout
        when {
            m.musicHitRect.contains(ux, uy) -> {
                onUiClick()
                onUpdateSettings(cur.copy(musicEnabled = !cur.musicEnabled))
            }
            m.sfxHitRect.contains(ux, uy) -> {
                val next = cur.copy(sfxEnabled = !cur.sfxEnabled)
                onUpdateSettings(next)
                if (next.sfxEnabled) onUiClick()
            }
            m.hapticsHitRect.contains(ux, uy) -> {
                onUiClick()
                onUpdateSettings(cur.copy(hapticsEnabled = !cur.hapticsEnabled))
            }
            m.motionHitRect.contains(ux, uy) -> {
                if (!lastSystemReducedMotion) {
                    onUiClick()
                    onUpdateSettings(cur.copy(reducedMotion = !cur.reducedMotion))
                }
            }
            m.resetHitRect.contains(ux, uy) -> {
                onUiClick()
                activeSheet = ActiveSheet.CONFIRM_RESET
            }
            m.aboutHitRect.contains(ux, uy) -> {
                onUiClick()
                activeSheet = ActiveSheet.ABOUT
            }
            m.doneHitRect.contains(ux, uy) || m.closeXHitRect.contains(ux, uy) -> {
                onUiClick()
                activeSheet = ActiveSheet.NONE
            }
            else -> {
                for (i in 0..2) {
                    if (m.presetHitRects[i].contains(ux, uy)) {
                        onUiClick()
                        onUpdateSettings(cur.copy(controlPreset = ControlPreset.entries[i]))
                        return
                    }
                }
            }
        }
    }

    private fun drawToggleButton(shapes: ShapeRenderer, rect: HitRect, enabled: Boolean) {
        GameUiPrimitives.drawButtonFilled(
            shapes = shapes,
            rect = rect,
            bg = if (enabled) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.SURFACE_ELEVATED,
            radius = 10f,
            borderColor = if (enabled) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.BORDER_SUBTLE,
        )
    }

    private fun drawToggleLabel(batch: SpriteBatch, rect: HitRect, label: String, enabled: Boolean, shiftX: Float = 0f) {
        GameUiPrimitives.drawCenteredText(
            batch = batch,
            font = sprites.font,
            layout = layout,
            text = label,
            centerX = rect.centerX + shiftX,
            centerY = rect.centerY,
            scale = BounceTypography.SETTINGS_BUTTON,
            color = if (enabled) GameUiPalette.BUTTON_TEXT_DARK else GameUiPalette.TEXT_PRIMARY,
        )
    }

    private fun drawMiniSprite(
        batch: SpriteBatch,
        tex: com.badlogic.gdx.graphics.Texture,
        centerX: Float,
        bottomY: Float,
        targetH: Float,
        alpha: Float = 1f,
    ) {
        val drawW = tex.width * (targetH / tex.height.toFloat())
        batch.setColor(1f, 1f, 1f, alpha)
        batch.draw(tex, centerX - drawW * 0.5f, bottomY, drawW, targetH)
        batch.setColor(1f, 1f, 1f, 1f)
    }
}
