package com.happypuppy.puppybounce.ui

import com.happypuppy.puppybounce.sim.GamePhase
import com.happypuppy.puppybounce.sim.WorldConstants

/**
 * Pure-Kotlin axis-aligned rectangle in Y-up virtual world units.
 * Zero android.* or com.badlogic.gdx.* imports so layout tests run on JVM.
 */
data class HitRect(
    val x: Float = 0f,
    val y: Float = 0f,
    val w: Float = 0f,
    val h: Float = 0f,
) {
    val right: Float get() = x + w
    val top: Float get() = y + h
    val centerX: Float get() = x + w * 0.5f
    val centerY: Float get() = y + h * 0.5f

    fun contains(px: Float, py: Float): Boolean =
        w > 0f && h > 0f && px >= x && px <= x + w && py >= y && py <= y + h

    fun containsRect(inner: HitRect): Boolean =
        inner.x >= x && inner.right <= right && inner.y >= y && inner.top <= top

    fun overlaps(other: HitRect): Boolean =
        x < other.right && right > other.x && y < other.top && top > other.y

    fun expandedToMinSize(
        minW: Float = BounceTheme.PHYSICAL_TOUCH_MIN,
        minH: Float = BounceTheme.PHYSICAL_TOUCH_MIN,
    ): HitRect {
        val nw = maxOf(w, minW)
        val nh = maxOf(h, minH)
        return HitRect(
            x = x - (nw - w) * 0.5f,
            y = y - (nh - h) * 0.5f,
            w = nw,
            h = nh,
        )
    }
}

/** Display cutout and edge-gesture safe insets converted to virtual world/UI units. */
data class SafeAreaInsets(
    val left: Float = 0f,
    val right: Float = 0f,
    val top: Float = 0f,
    val bottom: Float = 0f,
) {
    companion object {
        val ZERO = SafeAreaInsets()
    }
}

/** Thread-safe zero-allocation holder for raw Android display cutout/gesture pixel insets. */
class PixelInsetsHolder {
    @Volatile var left: Int = 0
    @Volatile var right: Int = 0
    @Volatile var top: Int = 0
    @Volatile var bottom: Int = 0
}

/**
 * Pure-Kotlin bottom control deck geometry and touch-mapping math shared by
 * BounceWorldRenderer, BounceInputController, and JVM unit tests.
 */
class DeckLayout(
    leftX: Float,
    worldW: Float,
    safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
) {
    val safeLeft: Float = maxOf(16f, safeInsets.left)
    val safeRight: Float = maxOf(16f, safeInsets.right)
    val contentLeft: Float = leftX + safeLeft
    val contentRight: Float = leftX + worldW - safeRight
    val usableW: Float = (contentRight - contentLeft).coerceAtLeast(320f)

    val laneTapVisualRects: List<HitRect>
    val laneTapHitRects: List<HitRect>
    val leftStepVisualRect: HitRect
    val leftStepHitRect: HitRect
    val rightStepVisualRect: HitRect
    val rightStepHitRect: HitRect
    val dragRailVisualRect: HitRect
    val dragRailHitRect: HitRect

    init {
        val gap = 10f
        val padW = (usableW - gap * 2f) / 3f
        laneTapVisualRects = List(3) { i ->
            HitRect(
                x = contentLeft + i * (padW + gap),
                y = 4f,
                w = padW,
                h = 56f,
            )
        }
        laneTapHitRects = List(3) { i ->
            HitRect(
                x = contentLeft + i * (padW + gap),
                y = 0f,
                w = padW,
                h = WorldConstants.DECK_TOP_Y,
            )
        }

        val stepMarginL = maxOf(20f, safeInsets.left)
        val stepMarginR = maxOf(20f, safeInsets.right)
        leftStepVisualRect = HitRect(x = leftX + stepMarginL, y = 4f, w = BounceControlMapping.STEP_BTN_W, h = 56f)
        leftStepHitRect = HitRect(x = leftX + stepMarginL, y = 0f, w = BounceControlMapping.STEP_BTN_W, h = WorldConstants.DECK_TOP_Y)
        rightStepVisualRect = HitRect(
            x = leftX + worldW - stepMarginR - BounceControlMapping.STEP_BTN_W,
            y = 4f,
            w = BounceControlMapping.STEP_BTN_W,
            h = 56f,
        )
        rightStepHitRect = HitRect(
            x = leftX + worldW - stepMarginR - BounceControlMapping.STEP_BTN_W,
            y = 0f,
            w = BounceControlMapping.STEP_BTN_W,
            h = WorldConstants.DECK_TOP_Y,
        )

        // Align the Direct Drag rail 1:1 beneath COL_X[0]..COL_X[2] so knob center matches marshmallowX
        val halfKnob = BounceControlMapping.DECK_KNOB_W * 0.5f
        val railLeft = (WorldConstants.COL_X[0] - halfKnob).coerceAtLeast(contentLeft)
        val railRight = (WorldConstants.COL_X[2] + halfKnob).coerceAtMost(contentRight)
        val railW = (railRight - railLeft).coerceAtLeast(200f)
        dragRailVisualRect = HitRect(x = railLeft, y = 4f, w = railW, h = 56f)
        dragRailHitRect = HitRect(x = railLeft, y = 0f, w = railW, h = WorldConstants.DECK_TOP_Y)
    }
}

object BounceControlMapping {
    const val DECK_KNOB_W: Float = 96f
    const val STEP_BTN_W: Float = 148f
    private const val LR_DEADZONE_HALF_W: Float = 48f

    fun computeCameraCenterX(): Float = WorldConstants.VIRTUAL_W * 0.5f

    fun computeWorldLeft(worldW: Float): Float = computeCameraCenterX() - worldW * 0.5f

    fun shouldRenderTitleModal(phase: GamePhase, isRevealingUnderlying: Boolean): Boolean =
        phase == GamePhase.READY || (phase == GamePhase.INTRO && isRevealingUnderlying)

    fun laneForTap(worldX: Float, worldY: Float, deck: DeckLayout): Int {
        if (worldY <= WorldConstants.DECK_TOP_Y) {
            for (i in 0..2) {
                if (deck.laneTapHitRects[i].contains(worldX, worldY)) return i
            }
            val mid01 = (deck.laneTapHitRects[0].right + deck.laneTapHitRects[1].x) * 0.5f
            val mid12 = (deck.laneTapHitRects[1].right + deck.laneTapHitRects[2].x) * 0.5f
            return when {
                worldX < mid01 -> 0
                worldX < mid12 -> 1
                else -> 2
            }
        }
        val mid01 = (WorldConstants.COL_X[0] + WorldConstants.COL_X[1]) * 0.5f
        val mid12 = (WorldConstants.COL_X[1] + WorldConstants.COL_X[2]) * 0.5f
        return when {
            worldX < mid01 -> 0
            worldX < mid12 -> 1
            else -> 2
        }
    }

    fun directDragTargetX(worldX: Float): Float =
        worldX.coerceIn(WorldConstants.COL_X[0], WorldConstants.COL_X[2])

    fun leftRightStepDelta(worldX: Float, worldY: Float, deck: DeckLayout): Int {
        if (deck.leftStepHitRect.contains(worldX, worldY)) return -1
        if (deck.rightStepHitRect.contains(worldX, worldY)) return 1
        val centerX = computeCameraCenterX()
        return when {
            worldX < centerX - LR_DEADZONE_HALF_W -> -1
            worldX > centerX + LR_DEADZONE_HALF_W -> 1
            else -> 0
        }
    }
}

/**
 * Pure-Kotlin typography tokens for Puppy Bounce (`960x540` landscape, `arcade_ui.fnt` size=36).
 * All scales stay <= 1.00 so the 36px BMFont atlas is never upscaled; equivalent sp on Pixel 10
 * is `eqSp = 27.43 * scale`.
 */
object BounceTypography {
    /** Nominal font em-size (`size=36`) of `arcade_ui.fnt` in atlas pixels. */
    const val ARCADE_FONT_EM_SIZE: Float = 36f

    /** Tight capital ink height (`capHeight`) in atlas pixels after optical centering. */
    const val ARCADE_FONT_CAP_HEIGHT: Float = 27f

    /** Descender depth below the cap baseline (`-descent`) in atlas pixels. */
    const val ARCADE_FONT_DESCENT: Float = 8f

    /** Crispness ceiling: never upscale the 36px bitmap atlas above 1.00x. */
    const val MAX_SCALE: Float = 1.00f

    // Display & screen/modal titles (<= 1.00)
    const val HERO_TITLE: Float = 0.88f          // 24.1 sp - Title & Splash "PUPPY BOUNCE"
    const val MODAL_TITLE: Float = 0.68f         // 18.7 sp - Settings, HowTo, StageSelect, Pause, StageClear, ConfirmReset, NaptimeOver
    const val ABOUT_APP_NAME: Float = 0.68f      // 18.7 sp - About "Puppy Bounce"

    // Primary CTAs (0.56 - 0.60)
    const val PRIMARY_CTA: Float = 0.58f         // 15.9 sp - PLAY, RESUME, NEXT WAVE, PLAY AGAIN, GOT IT!, DONE, CLOSE, CANCEL, RESET, BACK

    // Secondary / menu / settings / stage buttons (0.50 - 0.54)
    const val BUTTON_LABEL: Float = 0.52f        // 14.3 sp - Menu buttons, Pause/Clear/Nap secondary, StageSelect rows & waves, About links
    const val SETTINGS_BUTTON: Float = 0.50f     // 13.7 sp - Settings toggles, control presets, Reset/About row, Title ruleset tabs, score stat lines

    // Subtitles, headers, body copy, trust pill, version, footer (0.42 - 0.44)
    const val SECTION_HEADER: Float = 0.44f      // 12.1 sp - Settings section headers
    const val SUBTITLE: Float = 0.44f            // 12.1 sp - Modal subtitles, bonus/stat sub-lines, Splash header
    const val BODY: Float = 0.43f                // 11.8 sp - HowToPlay lines, ConfirmReset & NaptimeOver body copy
    const val ABOUT_VERSION: Float = 0.42f       // 11.5 sp - Split About version line "v1.0.0 (1)"
    const val TRUST_PILL: Float = 0.43f          // 11.8 sp - About trust pill
    const val FOOTER: Float = 0.42f              // 11.5 sp - About tagline/footer & Splash skip hint

    // HUD & bottom control deck
    const val HUD_SCORE: Float = 0.56f           // 15.4 sp
    const val HUD_LABEL: Float = 0.46f           // 12.6 sp - HUD rescued count, combo, PAUSE
    const val HUD_PILL: Float = 0.44f            // 12.1 sp - HUD stage key & WIDE timer
    const val DECK_LABEL: Float = 0.50f          // 13.7 sp - Bottom control deck lane & L/R buttons
    const val DECK_DRAG_LABEL: Float = 0.46f     // 12.6 sp - Bottom control deck drag rail label

    val allScales: List<Pair<String, Float>> = listOf(
        "HERO_TITLE" to HERO_TITLE,
        "MODAL_TITLE" to MODAL_TITLE,
        "ABOUT_APP_NAME" to ABOUT_APP_NAME,
        "PRIMARY_CTA" to PRIMARY_CTA,
        "BUTTON_LABEL" to BUTTON_LABEL,
        "SETTINGS_BUTTON" to SETTINGS_BUTTON,
        "SECTION_HEADER" to SECTION_HEADER,
        "SUBTITLE" to SUBTITLE,
        "BODY" to BODY,
        "ABOUT_VERSION" to ABOUT_VERSION,
        "TRUST_PILL" to TRUST_PILL,
        "FOOTER" to FOOTER,
        "HUD_SCORE" to HUD_SCORE,
        "HUD_LABEL" to HUD_LABEL,
        "HUD_PILL" to HUD_PILL,
        "DECK_LABEL" to DECK_LABEL,
        "DECK_DRAG_LABEL" to DECK_DRAG_LABEL,
    )
}

/** Top HUD bar geometry for a given viewport span, height, safe insets, and nap pillow count. */
class HudBarLayout(
    leftX: Float,
    worldW: Float,
    maxNapPillows: Int,
    worldH: Float = WorldConstants.VIRTUAL_H,
    safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
) {
    val hudH: Float = WorldConstants.HUD_HEIGHT
    val hudTop: Float = worldH - safeInsets.top
    val hudY: Float = hudTop - hudH
    val hudBackgroundH: Float = worldH - hudY
    val centerY: Float = hudY + hudH * 0.5f
    val safeInsetLeft: Float = maxOf(24f, safeInsets.left)
    val safeInsetRight: Float = maxOf(24f, safeInsets.right)
    val contentLeft: Float = leftX + safeInsetLeft
    val contentRight: Float = leftX + worldW - safeInsetRight
    val contentW: Float = (contentRight - contentLeft).coerceAtLeast(1f)

    val pillowsStartX: Float = contentLeft
    val pillowsPitch: Float = 30f
    val stagePillRect: HitRect = HitRect(
        x = pillowsStartX + maxNapPillows * pillowsPitch + 10f,
        y = hudY + 9f,
        w = 108f,
        h = 34f,
    )
    val widePillRect: HitRect = HitRect(
        x = stagePillRect.right + 8f,
        y = hudY + 9f,
        w = 94f,
        h = 34f,
    )
    val pauseButtonRect: HitRect = HitRect(
        x = contentRight - BounceUiControls.PAUSE_BTN_W,
        y = hudY + 2f,
        w = BounceUiControls.PAUSE_BTN_W,
        h = BounceUiControls.PAUSE_BTN_H,
    )
    val pauseHitRect: HitRect = HitRect(
        x = pauseButtonRect.x,
        y = (hudTop - BounceTheme.PHYSICAL_TOUCH_MIN).coerceAtMost(pauseButtonRect.y),
        w = maxOf(pauseButtonRect.w, BounceTheme.PHYSICAL_TOUCH_MIN),
        h = BounceTheme.PHYSICAL_TOUCH_MIN,
    )
    val scoreRightX: Float = pauseButtonRect.x - 16f
    val rescuedCenterX: Float = maxOf(
        contentLeft + contentW * 0.49f,
        widePillRect.right + 74f,
    )
    val comboPillRect: HitRect = HitRect(
        x = maxOf(
            contentLeft + contentW * 0.58f,
            rescuedCenterX + 68f,
        ),
        y = hudY + 9f,
        w = 56f,
        h = 34f,
    )
}

/** Title screen modal geometry (`660 x 444`). */
class TitleModalLayout(cx: Float, cy: Float) {
    val card: HitRect = HitRect(cx - 330f, cy - 222f, 660f, 444f)
    val mascotLeftX: Float = card.x + 68f
    val mascotRightX: Float = card.right - 68f
    val mascotBottomY: Float = card.y + 362f
    val mascotH: Float = 44f

    val titleY: Float = card.y + 394f
    val subtitleY: Float = card.y + 344f

    val rulesetRects: List<HitRect> = run {
        val tabW = 192f
        val tabGap = 14f
        val startX = cx - (tabW * 3f + tabGap * 2f) * 0.5f
        val tabY = card.y + 260f
        List(3) { i -> HitRect(startX + i * (tabW + tabGap), tabY, tabW, 50f) }
    }
    val rulesetHitRects: List<HitRect> = rulesetRects.map { it.expandedToMinSize() }

    val statsPillRect: HitRect = HitRect(cx - 210f, card.y + 212f, 420f, 34f)
    val playRect: HitRect = HitRect(cx - 190f, card.y + 144f, 380f, 54f)
    val chaptersRect: HitRect = HitRect(card.x + 28f, card.y + 80f, 294f, 50f)
    val howToRect: HitRect = HitRect(card.x + 338f, card.y + 80f, 294f, 50f)
    val settingsRect: HitRect = HitRect(card.x + 28f, card.y + 16f, 294f, 50f)
    val aboutRect: HitRect = HitRect(card.x + 338f, card.y + 16f, 294f, 50f)

    val playHitRect: HitRect = playRect.expandedToMinSize()
    val chaptersHitRect: HitRect = chaptersRect.expandedToMinSize()
    val howToHitRect: HitRect = howToRect.expandedToMinSize()
    val settingsHitRect: HitRect = settingsRect.expandedToMinSize()
    val aboutHitRect: HitRect = aboutRect.expandedToMinSize()

    val interactiveRects: List<HitRect> = rulesetRects + listOf(
        playRect,
        chaptersRect,
        howToRect,
        settingsRect,
        aboutRect,
    )

    val interactiveHitRects: List<HitRect> = rulesetHitRects + listOf(
        playHitRect,
        chaptersHitRect,
        howToHitRect,
        settingsHitRect,
        aboutHitRect,
    )

    companion object {
        const val SUBTITLE: String = "Bounce puppies safely into Mama Biscuit's Cozy Wagon"
    }
}

/** Stage Select modal geometry (`760 x 468`). */
class StageSelectModalLayout(cx: Float, cy: Float) {
    val card: HitRect = HitRect(cx - 380f, cy - 234f, 760f, 468f)
    val titleY: Float = card.y + 428f
    val rowStartY: Float = card.y + 346f
    val rowPitch: Float = 64f

    val chapterLabelRects: List<HitRect> = List(5) { ch ->
        val ry = rowStartY - ch * rowPitch
        HitRect(card.x + 24f, ry + 2f, 368f, 46f)
    }
    val chapterLabelTextX: Float = card.x + 40f

    val stageButtons: List<HitRect> = List(15) { idx ->
        val ch = idx / 3
        val w = idx % 3
        val ry = rowStartY - ch * rowPitch
        HitRect(card.x + 408f + w * 112f, ry, 100f, 50f)
    }
    val stageButtonHitRects: List<HitRect> = stageButtons.map { it.expandedToMinSize() }

    val backRect: HitRect = HitRect(cx - 104f, card.y + 18f, 208f, 52f)
    val backHitRect: HitRect = backRect.expandedToMinSize()

    val interactiveRects: List<HitRect> = stageButtons + listOf(backRect)
    val interactiveHitRects: List<HitRect> = stageButtonHitRects + listOf(backHitRect)

    companion object {
        val CHAPTER_TITLES: List<String> = listOf(
            "1. Sunny Treehouse Yard",
            "2. Bakery Balcony",
            "3. Boardwalk Pier",
            "4. Starlight Barn",
            "5. Cloudtop Carnival",
        )
    }
}

/** Paused modal geometry (`480 x 380`). */
class PausedModalLayout(cx: Float, cy: Float) {
    val card: HitRect = HitRect(cx - 240f, cy - 190f, 480f, 380f)
    val titleY: Float = card.y + 338f
    val scoreY: Float = card.y + 298f

    val resumeRect: HitRect = HitRect(cx - 170f, card.y + 216f, 340f, 54f)
    val restartRect: HitRect = HitRect(cx - 170f, card.y + 152f, 340f, 50f)
    val settingsRect: HitRect = HitRect(cx - 170f, card.y + 88f, 340f, 50f)
    val menuRect: HitRect = HitRect(cx - 170f, card.y + 24f, 340f, 50f)

    val resumeHitRect: HitRect = resumeRect.expandedToMinSize()
    val restartHitRect: HitRect = restartRect.expandedToMinSize()
    val settingsHitRect: HitRect = settingsRect.expandedToMinSize()
    val menuHitRect: HitRect = menuRect.expandedToMinSize()

    val interactiveRects: List<HitRect> = listOf(resumeRect, restartRect, settingsRect, menuRect)
    val interactiveHitRects: List<HitRect> = listOf(resumeHitRect, restartHitRect, settingsHitRect, menuHitRect)
}

/** Stage Clear modal geometry (`620 x 380`). */
class StageClearModalLayout(cx: Float, cy: Float) {
    val card: HitRect = HitRect(cx - 310f, cy - 190f, 620f, 380f)
    val mascotLeftX: Float = card.x + 64f
    val mascotLeftBottomY: Float = card.y + 286f
    val mascotLeftH: Float = 54f
    val mascotRightX: Float = card.right - 64f
    val mascotRightBottomY: Float = card.y + 292f
    val mascotRightH: Float = 44f

    val titleY: Float = card.y + 334f
    val subtitleY: Float = card.y + 288f
    val statsY: Float = card.y + 244f
    val bonusY: Float = card.y + 200f

    val nextRect: HitRect = HitRect(cx - 190f, card.y + 94f, 380f, 54f)
    val menuRect: HitRect = HitRect(cx - 190f, card.y + 28f, 380f, 50f)

    val nextHitRect: HitRect = nextRect.expandedToMinSize()
    val menuHitRect: HitRect = menuRect.expandedToMinSize()

    val interactiveRects: List<HitRect> = listOf(nextRect, menuRect)
    val interactiveHitRects: List<HitRect> = listOf(nextHitRect, menuHitRect)
}

/** Naptime Over modal geometry (`640 x 440`). */
class NaptimeOverModalLayout(cx: Float, cy: Float) {
    val card: HitRect = HitRect(cx - 320f, cy - 220f, 640f, 440f)
    val titleY: Float = card.y + 396f
    val bodyLine1Y: Float = card.y + 356f
    val bodyLine2Y: Float = card.y + 332f

    val snoozePanelRect: HitRect = HitRect(card.x + 36f, card.y + 246f, card.w - 72f, 66f)
    val snoozePupBottomY: Float = card.y + 258f
    val snoozeZzzBottomY: Float = card.y + 282f

    val scoreY: Float = card.y + 214f
    val subScoreY: Float = card.y + 178f

    val againRect: HitRect = HitRect(cx - 180f, card.y + 92f, 360f, 54f)
    val menuRect: HitRect = HitRect(cx - 180f, card.y + 26f, 360f, 50f)

    val againHitRect: HitRect = againRect.expandedToMinSize()
    val menuHitRect: HitRect = menuRect.expandedToMinSize()

    val interactiveRects: List<HitRect> = listOf(againRect, menuRect)
    val interactiveHitRects: List<HitRect> = listOf(againHitRect, menuHitRect)

    companion object {
        const val TITLE: String = "NAPTIME! GREAT BOUNCING!"
        const val BODY_LINE_1: String = "All puppies landed safely on soft flower cushions"
        const val BODY_LINE_2: String = "and curled up to snooze."
    }
}

/** How To Play sheet geometry (`780 x 456`). */
class HowToPlayModalLayout(cx: Float, cy: Float) {
    val card: HitRect = HitRect(cx - 390f, cy - 228f, 780f, 456f)
    val titleY: Float = card.y + 416f
    val panelRect: HitRect = HitRect(card.x + 24f, card.y + 92f, card.w - 48f, 292f)
    val lineTextX: Float = card.x + 44f
    val lineStartY: Float = card.y + 356f
    val linePitch: Float = 44f

    val gotItRect: HitRect = HitRect(cx - 130f, card.y + 22f, 260f, 52f)
    val closeXRect: HitRect = HitRect(card.right - 14f - BounceUiControls.CLOSE_X_SIZE, card.top - 14f - BounceUiControls.CLOSE_X_SIZE, BounceUiControls.CLOSE_X_SIZE, BounceUiControls.CLOSE_X_SIZE)

    val gotItHitRect: HitRect = gotItRect.expandedToMinSize()
    val closeXHitRect: HitRect = HitRect(
        card.right - BounceTheme.PHYSICAL_TOUCH_MIN,
        card.top - BounceTheme.PHYSICAL_TOUCH_MIN,
        BounceTheme.PHYSICAL_TOUCH_MIN,
        BounceTheme.PHYSICAL_TOUCH_MIN,
    )

    val interactiveRects: List<HitRect> = listOf(gotItRect, closeXRect)
    val interactiveHitRects: List<HitRect> = listOf(gotItHitRect, closeXHitRect)

    companion object {
        val LINES: List<String> = listOf(
            "1. Snap Barnaby & Pip across 3 columns to catch bouncing puppies.",
            "2. Bounce each pup 3 times into Mama Biscuit's Cozy Rescue Wagon.",
            "3. Catch Golden Squeaky Bones for a 1.35x Wide Marshmallow (6s).",
            "4. Bounce Rascal's Confetti Balloon to Mama Biscuit to clear waves!",
            "5. Missed pups boing safely onto Flower Cushions & curl up to nap.",
            "6. Switch between 3-Lane Tap, Direct Drag, or L/R Buttons in Settings.",
        )
    }
}

/** Settings sheet geometry (`792 x 472`). */
class SettingsModalLayout(cx: Float, cy: Float) {
    val card: HitRect = HitRect(cx - 396f, cy - 236f, 792f, 472f)
    val headerX: Float = card.x + 28f

    val titleY: Float = card.y + 434f
    val audioHeaderY: Float = card.y + 392f
    val controlsHeaderY: Float = card.y + 296f
    val accessHeaderY: Float = card.y + 200f

    val musicRect: HitRect = HitRect(card.x + 28f, card.y + 324f, 236f, 50f)
    val sfxRect: HitRect = HitRect(card.x + 278f, card.y + 324f, 236f, 50f)
    val hapticsRect: HitRect = HitRect(card.x + 528f, card.y + 324f, 236f, 50f)

    val presetRects: List<HitRect> = List(3) { i ->
        HitRect(card.x + 28f + i * 250f, card.y + 228f, 236f, 50f)
    }

    val motionRect: HitRect = HitRect(card.x + 28f, card.y + 132f, 360f, 50f)
    val resetRect: HitRect = HitRect(card.x + 404f, card.y + 132f, 360f, 50f)

    val aboutRect: HitRect = HitRect(card.x + 28f, card.y + 28f, 360f, 54f)
    val doneRect: HitRect = HitRect(card.x + 404f, card.y + 28f, 360f, 54f)
    val closeXRect: HitRect = HitRect(card.right - 14f - BounceUiControls.CLOSE_X_SIZE, card.top - 14f - BounceUiControls.CLOSE_X_SIZE, BounceUiControls.CLOSE_X_SIZE, BounceUiControls.CLOSE_X_SIZE)

    val musicHitRect: HitRect = musicRect.expandedToMinSize()
    val sfxHitRect: HitRect = sfxRect.expandedToMinSize()
    val hapticsHitRect: HitRect = hapticsRect.expandedToMinSize()
    val presetHitRects: List<HitRect> = presetRects.map { it.expandedToMinSize() }
    val motionHitRect: HitRect = motionRect.expandedToMinSize()
    val resetHitRect: HitRect = resetRect.expandedToMinSize()
    val aboutHitRect: HitRect = aboutRect.expandedToMinSize()
    val doneHitRect: HitRect = doneRect.expandedToMinSize()
    val closeXHitRect: HitRect = HitRect(
        card.right - BounceTheme.PHYSICAL_TOUCH_MIN,
        card.top - BounceTheme.PHYSICAL_TOUCH_MIN,
        BounceTheme.PHYSICAL_TOUCH_MIN,
        BounceTheme.PHYSICAL_TOUCH_MIN,
    )

    val interactiveRects: List<HitRect> = listOf(musicRect, sfxRect, hapticsRect) +
        presetRects +
        listOf(motionRect, resetRect, aboutRect, doneRect, closeXRect)

    val interactiveHitRects: List<HitRect> = listOf(musicHitRect, sfxHitRect, hapticsHitRect) +
        presetHitRects +
        listOf(motionHitRect, resetHitRect, aboutHitRect, doneHitRect, closeXHitRect)
}

/** Confirm Reset sheet geometry (`580 x 290`). */
class ConfirmResetModalLayout(cx: Float, cy: Float) {
    val card: HitRect = HitRect(cx - 290f, cy - 145f, 580f, 290f)
    val titleY: Float = card.y + 244f
    val bodyLine1Y: Float = card.y + 186f
    val bodyLine2Y: Float = card.y + 158f

    // Safe default (Cancel) on left primary slot; destructive confirm on right
    val cancelRect: HitRect = HitRect(card.x + 28f, card.y + 32f, 254f, 54f)
    val resetRect: HitRect = HitRect(card.x + 298f, card.y + 32f, 254f, 54f)

    val cancelHitRect: HitRect = cancelRect.expandedToMinSize()
    val resetHitRect: HitRect = resetRect.expandedToMinSize()

    val interactiveRects: List<HitRect> = listOf(cancelRect, resetRect)
    val interactiveHitRects: List<HitRect> = listOf(cancelHitRect, resetHitRect)

    companion object {
        const val TITLE: String = "RESET PROGRESS?"
        const val BODY_LINE_1: String = "Clears all high scores and chapter unlocks."
        const val BODY_LINE_2: String = "Settings stay intact."
    }
}

/** About sheet geometry (`620 x 430`, trust pill width `500`). */
class AboutModalLayout(cx: Float, cy: Float) {
    val card: HitRect = HitRect(cx - 310f, cy - 215f, 620f, 430f)

    val logoH: Float = 54f
    val logoBottomY: Float = card.y + 354f

    val appNameY: Float = card.y + 326f
    val versionY: Float = card.y + 296f

    val trustPillRect: HitRect = HitRect(cx - 250f, card.y + 244f, 500f, 34f)
    val taglineY: Float = card.y + 214f
    val footerY: Float = card.y + 184f

    val privacyRect: HitRect = HitRect(card.x + 32f, card.y + 96f, 270f, 50f)
    val rateRect: HitRect = HitRect(card.x + 318f, card.y + 96f, 270f, 50f)
    val closeRect: HitRect = HitRect(cx - 130f, card.y + 26f, 260f, 52f)
    val closeXRect: HitRect = HitRect(card.right - 14f - BounceUiControls.CLOSE_X_SIZE, card.top - 14f - BounceUiControls.CLOSE_X_SIZE, BounceUiControls.CLOSE_X_SIZE, BounceUiControls.CLOSE_X_SIZE)

    val privacyHitRect: HitRect = privacyRect.expandedToMinSize()
    val rateHitRect: HitRect = rateRect.expandedToMinSize()
    val closeHitRect: HitRect = closeRect.expandedToMinSize()
    val closeXHitRect: HitRect = HitRect(
        card.right - BounceTheme.PHYSICAL_TOUCH_MIN,
        card.top - BounceTheme.PHYSICAL_TOUCH_MIN,
        BounceTheme.PHYSICAL_TOUCH_MIN,
        BounceTheme.PHYSICAL_TOUCH_MIN,
    )

    val interactiveRects: List<HitRect> = listOf(privacyRect, rateRect, closeRect, closeXRect)
    val interactiveHitRects: List<HitRect> = listOf(privacyHitRect, rateHitRect, closeHitRect, closeXHitRect)

    companion object {
        const val APP_NAME: String = "Puppy Bounce"
        const val TRUST_TEXT: String = "Offline - Ad-free - No data collected"
        const val TAGLINE: String = "16-bit tribute to Bouncing Babies (1984) & Puppy Love"
        const val FOOTER: String = "Happy Puppy Apps  |  MIT License"
    }
}
