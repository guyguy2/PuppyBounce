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

    var pendingRuleset: Ruleset = Ruleset.ARCADE_16BIT
    var activeSheet: ActiveSheet = ActiveSheet.NONE
        private set

    // Cached HUD strings so render() performs zero string allocations on steady frames
    private var cachedScoreVal = -1
    private var cachedScoreText = "000000"
    private var cachedRescuedVal = -1
    private var cachedTargetVal = -1
    private var cachedRescuedText = "0/6 PUPS"
    private var cachedStageKey = ""
    private var cachedWideSec = -1
    private var cachedWideText = ""
    private var cachedComboVal = -1
    private var cachedComboText = ""

    // Hit rects updated each layout pass
    var pauseButtonRect = HitRect()
        private set

    private val titleRulesetRects = Array(3) { HitRect() }
    private var titlePlayRect = HitRect()
    private var titleChaptersRect = HitRect()
    private var titleHowToRect = HitRect()
    private var titleSettingsRect = HitRect()
    private var titleAboutRect = HitRect()

    private val stageButtons = Array(15) { HitRect() }
    private var stageBackRect = HitRect()

    private var pauseResumeRect = HitRect()
    private var pauseRestartRect = HitRect()
    private var pauseSettingsRect = HitRect()
    private var pauseMenuRect = HitRect()

    private var clearNextRect = HitRect()
    private var clearMenuRect = HitRect()

    private var napAgainRect = HitRect()
    private var napMenuRect = HitRect()

    private var sheetPrimaryRect = HitRect()
    private var sheetSecondaryRect = HitRect()
    private var settingsMusicRect = HitRect()
    private var settingsSfxRect = HitRect()
    private var settingsHapticsRect = HitRect()
    private val settingsPresetRects = Array(3) { HitRect() }
    private var settingsMotionRect = HitRect()
    private var settingsResetRect = HitRect()
    private var settingsAboutRect = HitRect()
    private var settingsDoneRect = HitRect()
    private var aboutPrivacyRect = HitRect()
    private var aboutRateRect = HitRect()
    private var aboutCloseRect = HitRect()

    fun closeSheet() {
        activeSheet = ActiveSheet.NONE
    }

    fun skipSplashFromTouch() {
        onSkipSplash()
    }

    fun render(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        splash: StartupSplashController,
        leftX: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val engine = engineProvider()
        val cx = leftX + worldW * 0.5f
        val cy = worldH * 0.5f

        if (engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.PAUSED) {
            renderTopHudBar(batch, shapes, engine, leftX, worldW)
        }

        if (activeSheet != ActiveSheet.NONE) {
            when (activeSheet) {
                ActiveSheet.HOW_TO_PLAY -> renderHowToPlaySheet(batch, shapes, cx, cy, worldW, worldH)
                ActiveSheet.SETTINGS -> renderSettingsSheet(batch, shapes, engine, cx, cy, worldW, worldH)
                ActiveSheet.CONFIRM_RESET -> renderConfirmResetSheet(batch, shapes, cx, cy, worldW, worldH)
                ActiveSheet.ABOUT -> renderAboutSheet(batch, shapes, cx, cy, worldW, worldH)
                ActiveSheet.NONE -> Unit
            }
        } else {
            when (engine.phase) {
                GamePhase.INTRO -> Unit
                GamePhase.READY -> renderTitleModal(batch, shapes, engine, cx, cy, worldW, worldH)
                GamePhase.STAGE_SELECT -> renderStageSelectModal(batch, shapes, engine, cx, cy, worldW, worldH)
                GamePhase.PAUSED -> renderPausedModal(batch, shapes, engine, cx, cy, worldW, worldH)
                GamePhase.STAGE_CLEAR -> renderStageClearModal(batch, shapes, engine, cx, cy, worldW, worldH)
                GamePhase.NAPTIME_OVER -> renderNaptimeOverModal(batch, shapes, engine, cx, cy, worldW, worldH)
                GamePhase.PLAYING -> Unit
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
        val hudY = WorldConstants.HUD_BOTTOM_Y
        val hudH = WorldConstants.HUD_HEIGHT
        val safeInset = 24f
        pauseButtonRect = HitRect(leftX + worldW - safeInset - 88f, hudY + 2f, 88f, 48f)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(leftX, hudY, worldW, hudH)
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(leftX, hudY, worldW, 2f)

        // Stage / Mode pill
        val stagePillX = leftX + safeInset + engine.maxNapPillows * 30f + 12f
        GameUiPrimitives.drawRoundedRectFilled(shapes, stagePillX, hudY + 10f, 98f, 32f, 8f, GameUiPalette.SURFACE_ELEVATED)

        // Wide Bone timer chip
        if (engine.wideBoneActive) {
            GameUiPrimitives.drawRoundedRectFilled(shapes, stagePillX + 106f, hudY + 10f, 86f, 32f, 8f, GameUiPalette.ACCENT_WARN)
        }

        // Combo pill
        if (engine.combo > 1) {
            GameUiPrimitives.drawRoundedRectFilled(shapes, leftX + worldW * 0.54f, hudY + 10f, 52f, 32f, 8f, GameUiPalette.ACCENT_SUCCESS)
        }

        // Pause button (>= 48u)
        GameUiPrimitives.drawButtonFilled(
            shapes = shapes,
            rect = pauseButtonRect,
            bg = GameUiPalette.SURFACE_ELEVATED,
            radius = 10f,
            borderColor = GameUiPalette.BORDER_SUBTLE,
        )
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
        val stageKey = when (engine.ruleset) {
            Ruleset.ARCADE_16BIT -> "C${engine.stageConfig.chapter}-W${engine.stageConfig.waveInChapter}"
            Ruleset.CLASSIC_1984 -> "CLASSIC"
            Ruleset.ENDLESS_MEADOW -> "ENDLESS"
        }
        if (stageKey != cachedStageKey) {
            cachedStageKey = stageKey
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
            batch.draw(tex, leftX + safeInset + i * 30f, hudY + 13f, drawW, drawH)
        }

        val cy = hudY + hudH * 0.5f
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, stageKey, stagePillX + 49f, cy, 0.42f, GameUiPalette.ACCENT_PRIMARY)

        if (engine.wideBoneActive) {
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, cachedWideText, stagePillX + 149f, cy, 0.38f, GameUiPalette.BUTTON_TEXT_DARK)
        }

        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, cachedRescuedText, leftX + worldW * 0.45f, cy, 0.44f, GameUiPalette.TEXT_PRIMARY)

        if (engine.combo > 1) {
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, cachedComboText, leftX + worldW * 0.54f + 26f, cy, 0.44f, GameUiPalette.BUTTON_TEXT_DARK)
        }

        GameUiPrimitives.drawRightText(
            batch = batch,
            font = sprites.font,
            layout = layout,
            text = cachedScoreText,
            rightX = pauseButtonRect.x - 16f,
            centerY = cy,
            scale = 0.54f,
            color = GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch = batch,
            font = sprites.font,
            layout = layout,
            text = "PAUSE",
            centerX = pauseButtonRect.x + pauseButtonRect.w * 0.5f,
            centerY = cy,
            scale = 0.40f,
            color = GameUiPalette.TEXT_PRIMARY,
        )
        batch.end()
    }

    private fun renderTitleModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        cy: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val card = HitRect(cx - 280f, cy - 208f, 560f, 416f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, card, GameUiPalette.ACCENT_PRIMARY)

        val rulesets = Ruleset.entries
        val tabW = 164f
        val tabGap = 10f
        val tabsStartX = cx - (tabW * 3f + tabGap * 2f) * 0.5f
        val tabY = card.y + 236f
        for (i in 0..2) {
            titleRulesetRects[i] = HitRect(tabsStartX + i * (tabW + tabGap), tabY, tabW, 48f)
        }

        titlePlayRect = HitRect(cx - 170f, card.y + 132f, 340f, 52f)
        titleChaptersRect = HitRect(card.x + 28f, card.y + 72f, 246f, 48f)
        titleHowToRect = HitRect(card.x + 286f, card.y + 72f, 246f, 48f)
        titleSettingsRect = HitRect(card.x + 28f, card.y + 16f, 246f, 48f)
        titleAboutRect = HitRect(card.x + 286f, card.y + 16f, 246f, 48f)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in 0..2) {
            val selected = rulesets[i] == pendingRuleset
            GameUiPrimitives.drawButtonFilled(
                shapes = shapes,
                rect = titleRulesetRects[i],
                bg = if (selected) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
                radius = 10f,
                borderColor = if (selected) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE,
            )
        }
        GameUiPrimitives.drawRoundedRectFilled(shapes, cx - 180f, card.y + 194f, 360f, 30f, 999f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawButtonFilled(shapes, titlePlayRect, GameUiPalette.ACCENT_SUCCESS, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, titleChaptersRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, titleHowToRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, titleSettingsRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, titleAboutRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        shapes.end()

        batch.begin()
        // Cute header mascot sprites flanking title
        drawMiniSprite(batch, sprites.pupBiscuitHappy, card.x + 64f, card.y + 332f, 44f)
        drawMiniSprite(batch, sprites.pupFluffyHappy, card.x + card.w - 64f, card.y + 332f, 44f)

        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "PUPPY BOUNCE", cx, card.y + 372f, 0.86f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "Bounce puppies safely into Mama Biscuit's Cozy Wagon",
            cx,
            card.y + 324f,
            0.38f,
            GameUiPalette.TEXT_SECONDARY,
        )

        for (i in 0..2) {
            val selected = rulesets[i] == pendingRuleset
            val r = titleRulesetRects[i]
            GameUiPrimitives.drawCenteredText(
                batch,
                sprites.font,
                layout,
                rulesets[i].displayName,
                r.x + r.w * 0.5f,
                r.y + r.h * 0.5f,
                0.38f,
                if (selected) GameUiPalette.BUTTON_TEXT_DARK else GameUiPalette.TEXT_PRIMARY,
            )
        }

        val best = engine.progress.highScoreFor(pendingRuleset)
        val bestStr = "BEST: $best   RESCUED: ${engine.progress.totalPuppiesRescued}"
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, bestStr, cx, card.y + 209f, 0.36f, GameUiPalette.ACCENT_WARN)

        val playLabel = if (pendingRuleset == Ruleset.ARCADE_16BIT) "PLAY ARCADE" else "PLAY ${pendingRuleset.displayName}"
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, playLabel, cx, titlePlayRect.y + 26f, 0.52f, GameUiPalette.BUTTON_TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "CHAPTERS (15)", titleChaptersRect.x + 123f, titleChaptersRect.y + 24f, 0.40f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "HOW TO PLAY", titleHowToRect.x + 123f, titleHowToRect.y + 24f, 0.40f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "SETTINGS", titleSettingsRect.x + 123f, titleSettingsRect.y + 24f, 0.40f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "ABOUT", titleAboutRect.x + 123f, titleAboutRect.y + 24f, 0.40f, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderStageSelectModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        cy: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val card = HitRect(cx - 330f, cy - 220f, 660f, 440f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, card, GameUiPalette.ACCENT_PRIMARY)

        stageBackRect = HitRect(cx - 90f, card.y + 16f, 180f, 48f)
        val rowStartY = card.y + 332f
        val rowPitch = 62f
        for (ch in 0 until 5) {
            val ry = rowStartY - ch * rowPitch
            for (w in 0 until 3) {
                val idx = ch * 3 + w
                stageButtons[idx] = HitRect(card.x + 356f + w * 94f, ry, 84f, 48f)
            }
        }

        val unlocked = engine.progress.highestUnlockedStage
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (ch in 0 until 5) {
            val ry = rowStartY - ch * rowPitch
            GameUiPrimitives.drawRoundedRectFilled(shapes, card.x + 24f, ry + 4f, 316f, 40f, 10f, GameUiPalette.SURFACE_ELEVATED)
            for (w in 0 until 3) {
                val idx = ch * 3 + w
                val isUnlocked = (idx + 1) <= unlocked
                GameUiPrimitives.drawButtonFilled(
                    shapes,
                    stageButtons[idx],
                    bg = if (isUnlocked) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
                    radius = 10f,
                    borderColor = if (isUnlocked) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE,
                )
            }
        }
        GameUiPrimitives.drawButtonFilled(shapes, stageBackRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        shapes.end()

        val chapterTitles = arrayOf(
            "1. Sunny Treehouse Yard",
            "2. Bakery Balcony",
            "3. Boardwalk Pier",
            "4. Starlight Barn",
            "5. Cloudtop Carnival",
        )
        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "SELECT CHAPTER & WAVE", cx, card.y + 406f, 0.56f, GameUiPalette.TEXT_PRIMARY)
        for (ch in 0 until 5) {
            val ry = rowStartY - ch * rowPitch + 24f
            GameUiPrimitives.drawLeftText(batch, sprites.font, layout, chapterTitles[ch], card.x + 38f, ry, 0.40f, GameUiPalette.TEXT_PRIMARY)
            for (w in 0 until 3) {
                val idx = ch * 3 + w
                val isUnlocked = (idx + 1) <= unlocked
                val r = stageButtons[idx]
                GameUiPrimitives.drawCenteredText(
                    batch,
                    sprites.font,
                    layout,
                    if (isUnlocked) "W${w + 1}" else "LOCK",
                    r.x + r.w * 0.5f,
                    r.y + r.h * 0.5f,
                    0.40f,
                    if (isUnlocked) GameUiPalette.BUTTON_TEXT_DARK else GameUiPalette.TEXT_SECONDARY,
                )
            }
        }
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "BACK", cx, stageBackRect.y + 24f, 0.44f, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderPausedModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        cy: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val card = HitRect(cx - 210f, cy - 172f, 420f, 344f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, card, GameUiPalette.ACCENT_PRIMARY)

        pauseResumeRect = HitRect(cx - 150f, card.y + 206f, 300f, 52f)
        pauseRestartRect = HitRect(cx - 150f, card.y + 144f, 300f, 48f)
        pauseSettingsRect = HitRect(cx - 150f, card.y + 84f, 300f, 48f)
        pauseMenuRect = HitRect(cx - 150f, card.y + 24f, 300f, 48f)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, pauseResumeRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, pauseRestartRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, pauseSettingsRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, pauseMenuRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "PAUSED", cx, card.y + 306f, 0.64f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "SCORE: ${engine.score}", cx, card.y + 272f, 0.40f, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "RESUME", cx, pauseResumeRect.y + 26f, 0.48f, GameUiPalette.BUTTON_TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "RESTART WAVE", cx, pauseRestartRect.y + 24f, 0.42f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "SETTINGS", cx, pauseSettingsRect.y + 24f, 0.42f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "MAIN MENU", cx, pauseMenuRect.y + 24f, 0.42f, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderStageClearModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        cy: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val card = HitRect(cx - 240f, cy - 170f, 480f, 340f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, card, GameUiPalette.ACCENT_SUCCESS)

        clearNextRect = HitRect(cx - 160f, card.y + 84f, 320f, 52f)
        clearMenuRect = HitRect(cx - 160f, card.y + 24f, 320f, 48f)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, clearNextRect, GameUiPalette.ACCENT_SUCCESS, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, clearMenuRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        shapes.end()

        batch.begin()
        drawMiniSprite(batch, sprites.mamaBiscuitCheer, card.x + 58f, card.y + 236f, 54f)
        drawMiniSprite(batch, sprites.fxConfettiBurst, card.x + card.w - 58f, card.y + 244f, 44f)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "WAVE CLEAR!", cx, card.y + 296f, 0.66f, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "Ch.${engine.stageConfig.chapter} Wave ${engine.stageConfig.waveInChapter}: ${engine.stageConfig.chapterTitle}",
            cx,
            card.y + 258f,
            0.38f,
            GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "Rescued ${engine.rescuedInWave} Pups   Score: ${engine.score}",
            cx,
            card.y + 216f,
            0.44f,
            GameUiPalette.TEXT_PRIMARY,
        )
        if (engine.lastStageWideAwakeBonus > 0) {
            val bonusMsg = if (engine.lastStagePillowFluffed) {
                "WIDE AWAKE! +${engine.lastStageWideAwakeBonus} & 1 Pillow Fluffed"
            } else {
                "WIDE AWAKE! +${engine.lastStageWideAwakeBonus} Bonus"
            }
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, bonusMsg, cx, card.y + 172f, 0.40f, GameUiPalette.ACCENT_WARN)
        }
        val nextLabel = if (engine.currentStageIndex + 1 >= StageCatalog.TOTAL_ARCADE_STAGES) "PLAY FINALE AGAIN" else "NEXT WAVE"
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, nextLabel, cx, clearNextRect.y + 26f, 0.48f, GameUiPalette.BUTTON_TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "MAIN MENU", cx, clearMenuRect.y + 24f, 0.42f, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderNaptimeOverModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        cy: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val card = HitRect(cx - 260f, cy - 190f, 520f, 380f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, card, GameUiPalette.ACCENT_WARN)

        napAgainRect = HitRect(cx - 165f, card.y + 84f, 330f, 52f)
        napMenuRect = HitRect(cx - 165f, card.y + 24f, 330f, 48f)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawRoundedRectFilled(shapes, card.x + 36f, card.y + 212f, card.w - 72f, 64f, 12f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawButtonFilled(shapes, napAgainRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, napMenuRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "NAPTIME! GREAT BOUNCING!", cx, card.y + 340f, 0.56f, GameUiPalette.ACCENT_WARN)
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "All puppies landed safely on soft flower cushions and curled up to snooze.",
            cx,
            card.y + 302f,
            0.34f,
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
            drawMiniSprite(batch, pupTex, startX + i * spacing, card.y + 224f, 32f)
            drawMiniSprite(batch, sprites.fxZzzBubble, startX + i * spacing + 16f, card.y + 248f, 18f)
        }

        val best = engine.progress.highScoreFor(engine.ruleset)
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "SCORE: ${engine.score}   BEST: $best",
            cx,
            card.y + 178f,
            0.46f,
            GameUiPalette.TEXT_PRIMARY,
        )
        if (engine.isNewBestInRun) {
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "NEW BEST!", cx, card.y + 150f, 0.42f, GameUiPalette.ACCENT_SUCCESS)
        } else {
            GameUiPrimitives.drawCenteredText(
                batch,
                sprites.font,
                layout,
                "Puppies Rescued This Run: ${engine.totalRescuedInRun}",
                cx,
                card.y + 150f,
                0.38f,
                GameUiPalette.TEXT_SECONDARY,
            )
        }

        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "PLAY AGAIN", cx, napAgainRect.y + 26f, 0.48f, GameUiPalette.BUTTON_TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "MAIN MENU", cx, napMenuRect.y + 24f, 0.42f, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderHowToPlaySheet(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val card = HitRect(cx - 310f, cy - 210f, 620f, 420f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, card, GameUiPalette.ACCENT_PRIMARY)

        sheetPrimaryRect = HitRect(cx - 120f, card.y + 20f, 240f, 50f)
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawRoundedRectFilled(shapes, card.x + 24f, card.y + 84f, card.w - 48f, 266f, 12f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawButtonFilled(shapes, sheetPrimaryRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "HOW TO PLAY", cx, card.y + 384f, 0.58f, GameUiPalette.TEXT_PRIMARY)
        val lines = arrayOf(
            "1. Snap Barnaby & Pip across 3 columns to catch bouncing puppies.",
            "2. Bounce each pup 3 times into Mama Biscuit's Cozy Rescue Wagon.",
            "3. Catch Golden Squeaky Bones for a 1.35x Wide Marshmallow (6s).",
            "4. Bounce Rascal's Confetti Balloon to Mama Biscuit to clear waves!",
            "5. Missed pups boing safely onto Flower Cushions & curl up to nap.",
            "6. Switch between 3-Lane Tap, Direct Drag, or L/R Buttons in Settings.",
        )
        for (i in lines.indices) {
            GameUiPrimitives.drawLeftText(batch, sprites.font, layout, lines[i], card.x + 42f, card.y + 322f - i * 40f, 0.36f, GameUiPalette.TEXT_PRIMARY)
        }
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "GOT IT!", cx, sheetPrimaryRect.y + 25f, 0.46f, GameUiPalette.BUTTON_TEXT_DARK)
        batch.end()
    }

    private fun renderSettingsSheet(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        cx: Float,
        cy: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val card = HitRect(cx - 330f, cy - 224f, 660f, 448f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, card, GameUiPalette.ACCENT_PRIMARY)

        val settings = engine.progress.settings
        settingsMusicRect = HitRect(card.x + 28f, card.y + 308f, 192f, 48f)
        settingsSfxRect = HitRect(card.x + 234f, card.y + 308f, 192f, 48f)
        settingsHapticsRect = HitRect(card.x + 440f, card.y + 308f, 192f, 48f)

        val presets = ControlPreset.entries
        for (i in 0..2) {
            settingsPresetRects[i] = HitRect(card.x + 28f + i * 206f, card.y + 218f, 192f, 48f)
        }

        settingsMotionRect = HitRect(card.x + 28f, card.y + 132f, 294f, 48f)
        settingsResetRect = HitRect(card.x + 338f, card.y + 132f, 294f, 48f)
        settingsAboutRect = HitRect(card.x + 28f, card.y + 24f, 294f, 48f)
        settingsDoneRect = HitRect(card.x + 338f, card.y + 24f, 294f, 48f)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawToggleButton(shapes, settingsMusicRect, settings.musicEnabled)
        drawToggleButton(shapes, settingsSfxRect, settings.sfxEnabled)
        drawToggleButton(shapes, settingsHapticsRect, settings.hapticsEnabled)
        for (i in 0..2) {
            val active = settings.controlPreset == presets[i]
            GameUiPrimitives.drawButtonFilled(
                shapes,
                settingsPresetRects[i],
                if (active) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED,
                10f,
                if (active) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE,
            )
        }
        drawToggleButton(shapes, settingsMotionRect, settings.reducedMotion)
        GameUiPrimitives.drawButtonFilled(shapes, settingsResetRect, GameUiPalette.SURFACE_ELEVATED, 10f, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawButtonFilled(shapes, settingsAboutRect, GameUiPalette.SURFACE_ELEVATED, 10f, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, settingsDoneRect, GameUiPalette.ACCENT_PRIMARY, 10f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "SETTINGS", cx, card.y + 414f, 0.58f, GameUiPalette.TEXT_PRIMARY)

        GameUiPrimitives.drawLeftText(batch, sprites.font, layout, "AUDIO & FEEDBACK", card.x + 28f, card.y + 372f, 0.36f, GameUiPalette.TEXT_SECONDARY)
        drawToggleLabel(batch, settingsMusicRect, "MUSIC: ${if (settings.musicEnabled) "ON" else "OFF"}", settings.musicEnabled)
        drawToggleLabel(batch, settingsSfxRect, "SFX: ${if (settings.sfxEnabled) "ON" else "OFF"}", settings.sfxEnabled)
        drawToggleLabel(batch, settingsHapticsRect, "HAPTICS: ${if (settings.hapticsEnabled) "ON" else "OFF"}", settings.hapticsEnabled)

        GameUiPrimitives.drawLeftText(batch, sprites.font, layout, "TOUCH CONTROL PRESET", card.x + 28f, card.y + 282f, 0.36f, GameUiPalette.TEXT_SECONDARY)
        for (i in 0..2) {
            val r = settingsPresetRects[i]
            val active = settings.controlPreset == presets[i]
            GameUiPrimitives.drawCenteredText(
                batch,
                sprites.font,
                layout,
                presets[i].label,
                r.x + r.w * 0.5f,
                r.y + r.h * 0.5f,
                0.38f,
                if (active) GameUiPalette.BUTTON_TEXT_DARK else GameUiPalette.TEXT_PRIMARY,
            )
        }

        GameUiPrimitives.drawLeftText(batch, sprites.font, layout, "ACCESSIBILITY & DATA", card.x + 28f, card.y + 194f, 0.36f, GameUiPalette.TEXT_SECONDARY)
        drawToggleLabel(batch, settingsMotionRect, "REDUCED MOTION: ${if (settings.reducedMotion) "ON" else "OFF"}", settings.reducedMotion)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "RESET PROGRESS", settingsResetRect.x + 147f, settingsResetRect.y + 24f, 0.38f, GameUiPalette.ACCENT_DANGER)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "ABOUT PUPPY BOUNCE", settingsAboutRect.x + 147f, settingsAboutRect.y + 24f, 0.38f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "DONE", settingsDoneRect.x + 147f, settingsDoneRect.y + 24f, 0.44f, GameUiPalette.BUTTON_TEXT_DARK)
        batch.end()
    }

    private fun renderConfirmResetSheet(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val card = HitRect(cx - 220f, cy - 130f, 440f, 260f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, card, GameUiPalette.ACCENT_DANGER)

        // Safe default (Cancel) on left primary slot; destructive confirm on right
        sheetPrimaryRect = HitRect(card.x + 28f, card.y + 28f, 184f, 50f)
        sheetSecondaryRect = HitRect(card.x + 228f, card.y + 28f, 184f, 50f)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, sheetPrimaryRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, sheetSecondaryRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.ACCENT_DANGER)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "RESET PROGRESS?", cx, card.y + 212f, 0.52f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "Clears all high scores and chapter unlocks. Settings stay intact.",
            cx,
            card.y + 150f,
            0.34f,
            GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "CANCEL", sheetPrimaryRect.x + 92f, sheetPrimaryRect.y + 25f, 0.44f, GameUiPalette.BUTTON_TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "RESET", sheetSecondaryRect.x + 92f, sheetSecondaryRect.y + 25f, 0.44f, GameUiPalette.ACCENT_DANGER)
        batch.end()
    }

    private fun renderAboutSheet(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val card = HitRect(cx - 270f, cy - 196f, 540f, 392f)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, worldW, worldH, card, GameUiPalette.ACCENT_PRIMARY)

        aboutPrivacyRect = HitRect(card.x + 32f, card.y + 84f, 232f, 48f)
        aboutRateRect = HitRect(card.x + 276f, card.y + 84f, 232f, 48f)
        aboutCloseRect = HitRect(cx - 120f, card.y + 22f, 240f, 48f)

        val trustPillW = 404f
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawRoundedRectFilled(shapes, cx - trustPillW * 0.5f, card.y + 224f, trustPillW, 30f, 999f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawButtonFilled(shapes, aboutPrivacyRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, aboutRateRect, GameUiPalette.SURFACE_ELEVATED, 12f, GameUiPalette.BORDER_SUBTLE)
        GameUiPrimitives.drawButtonFilled(shapes, aboutCloseRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        shapes.end()

        batch.begin()
        val logoTex = sprites.happyPuppyLogo
        val logoH = 52f
        val logoW = logoTex.width * (logoH / logoTex.height.toFloat())
        batch.draw(logoTex, cx - logoW * 0.5f, card.y + 318f, logoW, logoH)

        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "Puppy Bounce  v${buildInfo.versionName} (${buildInfo.versionCode})",
            cx,
            card.y + 286f,
            0.46f,
            GameUiPalette.TEXT_PRIMARY,
        )
        val trustText = "Offline - Ad-free - No data collected"
        val trustMaxW = trustPillW - 24f
        sprites.font.data.setScale(0.34f)
        layout.setText(sprites.font, trustText)
        val trustScale = if (layout.width > trustMaxW && layout.width > 0f) 0.34f * (trustMaxW / layout.width) else 0.34f
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            trustText,
            cx,
            card.y + 239f,
            trustScale,
            GameUiPalette.ACCENT_SUCCESS,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "16-bit tribute to Bouncing Babies (1984) & Puppy Love",
            cx,
            card.y + 188f,
            0.36f,
            GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            sprites.font,
            layout,
            "Happy Puppy Apps  |  MIT License",
            cx,
            card.y + 158f,
            0.34f,
            GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "PRIVACY POLICY", aboutPrivacyRect.x + 116f, aboutPrivacyRect.y + 24f, 0.38f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "RATE ON PLAY", aboutRateRect.x + 116f, aboutRateRect.y + 24f, 0.38f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "CLOSE", cx, aboutCloseRect.y + 24f, 0.44f, GameUiPalette.BUTTON_TEXT_DARK)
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
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "HAPPY PUPPY APPS PRESENTS", cx, cy + 20f, 0.38f, scratchColor)

            scratchColor.set(GameUiPalette.TEXT_PRIMARY)
            scratchColor.a = splash.contentAlpha
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "PUPPY BOUNCE", cx, cy - 34f, 0.86f * scale, scratchColor)

            scratchColor.set(GameUiPalette.ACCENT_PRIMARY)
            scratchColor.a = splash.contentAlpha * 0.85f
            GameUiPrimitives.drawCenteredText(batch, sprites.font, layout, "TAP TO SKIP", cx, cy - 154f, 0.36f, scratchColor)
            batch.end()
        }
    }

    fun handleTouchDown(ux: Float, uy: Float): Boolean {
        val engine = engineProvider()

        if (activeSheet != ActiveSheet.NONE) {
            when (activeSheet) {
                ActiveSheet.HOW_TO_PLAY -> {
                    if (sheetPrimaryRect.contains(ux, uy)) {
                        onUiClick()
                        activeSheet = ActiveSheet.NONE
                    }
                }
                ActiveSheet.SETTINGS -> handleSettingsTouch(ux, uy, engine)
                ActiveSheet.CONFIRM_RESET -> {
                    if (sheetPrimaryRect.contains(ux, uy)) {
                        onUiClick()
                        activeSheet = ActiveSheet.SETTINGS
                    } else if (sheetSecondaryRect.contains(ux, uy)) {
                        onUiClick()
                        onResetProgress()
                        activeSheet = ActiveSheet.SETTINGS
                    }
                }
                ActiveSheet.ABOUT -> {
                    when {
                        aboutPrivacyRect.contains(ux, uy) -> {
                            onUiClick()
                            onOpenPrivacy()
                        }
                        aboutRateRect.contains(ux, uy) -> {
                            onUiClick()
                            onRateApp()
                        }
                        aboutCloseRect.contains(ux, uy) -> {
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
                    if (titleRulesetRects[i].contains(ux, uy)) {
                        onUiClick()
                        pendingRuleset = Ruleset.entries[i]
                        return true
                    }
                }
                when {
                    titlePlayRect.contains(ux, uy) -> {
                        onUiClick()
                        onStartRun(pendingRuleset, 0)
                    }
                    titleChaptersRect.contains(ux, uy) -> {
                        onUiClick()
                        onOpenStageSelect()
                    }
                    titleHowToRect.contains(ux, uy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.HOW_TO_PLAY
                    }
                    titleSettingsRect.contains(ux, uy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.SETTINGS
                    }
                    titleAboutRect.contains(ux, uy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.ABOUT
                    }
                }
            }
            GamePhase.STAGE_SELECT -> {
                if (stageBackRect.contains(ux, uy)) {
                    onUiClick()
                    onReturnToTitle()
                    return true
                }
                val unlocked = engine.progress.highestUnlockedStage
                for (idx in stageButtons.indices) {
                    if ((idx + 1) <= unlocked && stageButtons[idx].contains(ux, uy)) {
                        onUiClick()
                        pendingRuleset = Ruleset.ARCADE_16BIT
                        onStartRun(Ruleset.ARCADE_16BIT, idx)
                        return true
                    }
                }
            }
            GamePhase.PAUSED -> {
                when {
                    pauseResumeRect.contains(ux, uy) -> {
                        onUiClick()
                        onResumeGame()
                    }
                    pauseRestartRect.contains(ux, uy) -> {
                        onUiClick()
                        onRestartRun()
                    }
                    pauseSettingsRect.contains(ux, uy) -> {
                        onUiClick()
                        activeSheet = ActiveSheet.SETTINGS
                    }
                    pauseMenuRect.contains(ux, uy) -> {
                        onUiClick()
                        onReturnToTitle()
                    }
                }
            }
            GamePhase.STAGE_CLEAR -> {
                when {
                    clearNextRect.contains(ux, uy) -> {
                        onUiClick()
                        onAdvanceWave()
                    }
                    clearMenuRect.contains(ux, uy) -> {
                        onUiClick()
                        onReturnToTitle()
                    }
                }
            }
            GamePhase.NAPTIME_OVER -> {
                when {
                    napAgainRect.contains(ux, uy) -> {
                        onUiClick()
                        onRestartRun()
                    }
                    napMenuRect.contains(ux, uy) -> {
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
        when {
            settingsMusicRect.contains(ux, uy) -> {
                onUiClick()
                onUpdateSettings(cur.copy(musicEnabled = !cur.musicEnabled))
            }
            settingsSfxRect.contains(ux, uy) -> {
                val next = cur.copy(sfxEnabled = !cur.sfxEnabled)
                onUpdateSettings(next)
                if (next.sfxEnabled) onUiClick()
            }
            settingsHapticsRect.contains(ux, uy) -> {
                onUiClick()
                onUpdateSettings(cur.copy(hapticsEnabled = !cur.hapticsEnabled))
            }
            settingsMotionRect.contains(ux, uy) -> {
                onUiClick()
                onUpdateSettings(cur.copy(reducedMotion = !cur.reducedMotion))
            }
            settingsResetRect.contains(ux, uy) -> {
                onUiClick()
                activeSheet = ActiveSheet.CONFIRM_RESET
            }
            settingsAboutRect.contains(ux, uy) -> {
                onUiClick()
                activeSheet = ActiveSheet.ABOUT
            }
            settingsDoneRect.contains(ux, uy) -> {
                onUiClick()
                activeSheet = ActiveSheet.NONE
            }
            else -> {
                for (i in 0..2) {
                    if (settingsPresetRects[i].contains(ux, uy)) {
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

    private fun drawToggleLabel(batch: SpriteBatch, rect: HitRect, label: String, enabled: Boolean) {
        GameUiPrimitives.drawCenteredText(
            batch = batch,
            font = sprites.font,
            layout = layout,
            text = label,
            centerX = rect.x + rect.w * 0.5f,
            centerY = rect.y + rect.h * 0.5f,
            scale = 0.36f,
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
