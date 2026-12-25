package com.happypuppy.puppybounce.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.puppybounce.sim.ArcPhysics
import com.happypuppy.puppybounce.sim.BounceEngine
import com.happypuppy.puppybounce.sim.BounceEvent
import com.happypuppy.puppybounce.sim.ControlPreset
import com.happypuppy.puppybounce.sim.CushionPhase
import com.happypuppy.puppybounce.sim.FlyerKind
import com.happypuppy.puppybounce.sim.GamePhase
import com.happypuppy.puppybounce.sim.MutableArcSample
import com.happypuppy.puppybounce.sim.WorldConstants
import com.happypuppy.puppybounce.ui.BounceControlMapping
import com.happypuppy.puppybounce.ui.BounceTypography
import com.happypuppy.puppybounce.ui.DeckLayout
import com.happypuppy.puppybounce.ui.GameUiPalette
import com.happypuppy.puppybounce.ui.GameUiPrimitives
import com.happypuppy.puppybounce.ui.SafeAreaInsets
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private enum class FxKind {
    DANDELION,
    HEART,
    CONFETTI,
    SPARK,
}

private class PooledFx {
    var active = false
    var kind = FxKind.SPARK
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var age = 0f
    var life = 0.6f
    var size = 24f
    val color = Color(Color.WHITE)
}

private class PooledPopup {
    var active = false
    var text = ""
    var x = 0f
    var y = 0f
    var age = 0f
    var life = 0.85f
    var scale = 0.55f
    val color = Color(Color.WHITE)
}

/**
 * Zero-allocation world renderer preserving strict painter's order and GL_BLEND hygiene.
 */
class BounceWorldRenderer(private val sprites: BounceSprites) {
    private val backdropRenderer = MeadowBackdropRenderer(sprites)
    private val fxPool = Array(48) { PooledFx() }
    private val popupPool = Array(16) { PooledPopup() }
    private val layout = GlyphLayout()

    private val scratchColor = Color()
    private val scratchArcSample = MutableArcSample()
    private val meadowStripColor = Color(0.08f, 0.24f, 0.14f, 0.88f)
    private val meadowGrassTop = Color(0.18f, 0.45f, 0.24f, 0.94f)
    private val ringColor = Color(0.13f, 0.83f, 0.93f, 0.7f)
    private val dotArcColor = Color(0.97f, 0.98f, 0.99f, 0.35f)
    private val wideBoneGlow = Color(0.96f, 0.72f, 0.12f, 0.45f)

    // Cached deck layout rebuilt only when viewport bounds or safe insets change (zero-GC render)
    private var lastDeckLeftX = Float.NaN
    private var lastDeckWorldW = Float.NaN
    private var lastDeckSafeLeft = Float.NaN
    private var lastDeckSafeRight = Float.NaN
    private var lastDragKnobCenterX = WorldConstants.COL_X[1]
    var deckLayout: DeckLayout = DeckLayout(0f, WorldConstants.VIRTUAL_W)
        private set

    private var animTime = 0f
    private var fxCursor = 0
    private var popupCursor = 0

    fun resetPools() {
        for (p in fxPool) p.active = false
        for (t in popupPool) t.active = false
    }

    fun updateEffects(dt: Float, reducedMotion: Boolean, events: List<BounceEvent>) {
        animTime += dt
        backdropRenderer.update(dt, reducedMotion)

        for (i in 0 until events.size) {
            when (val ev = events[i]) {
                is BounceEvent.PupBounced -> {
                    spawnPopup(
                        text = if (ev.edgeSave) "NICE SAVE! +${ev.points}" else "+${ev.points}",
                        x = ev.x,
                        y = ev.y + 34f,
                        color = if (ev.edgeSave) GameUiPalette.ACCENT_WARN else GameUiPalette.TEXT_PRIMARY,
                        scale = if (ev.edgeSave) 0.56f else 0.48f,
                    )
                    if (!reducedMotion) {
                        spawnBurst(FxKind.SPARK, ev.x, ev.y, 4, GameUiPalette.ACCENT_PRIMARY)
                    }
                }
                is BounceEvent.PupRescued -> {
                    val label = if (ev.combo > 1) "+${ev.points} x${ev.combo}" else "+${ev.points}"
                    spawnPopup(label, ev.x - 24f, ev.y + 48f, GameUiPalette.ACCENT_SUCCESS, 0.58f)
                    spawnBurst(FxKind.HEART, ev.x, ev.y + 28f, if (reducedMotion) 1 else 3, GameUiPalette.ACCENT_WARN)
                }
                is BounceEvent.CushionBoing -> {
                    spawnPopup("BOING-YIP!", ev.x, ev.y + 42f, GameUiPalette.ACCENT_WARN, 0.50f)
                    spawnBurst(FxKind.DANDELION, ev.x, ev.y + 12f, if (reducedMotion) 1 else 4, Color.WHITE)
                }
                is BounceEvent.CushionGiggle -> {
                    spawnBurst(FxKind.HEART, ev.x, ev.y + 26f, 2, GameUiPalette.ACCENT_WARN)
                }
                is BounceEvent.BalloonBounced -> {
                    spawnPopup("VOLLEY +25", ev.x, ev.y + 36f, GameUiPalette.ACCENT_PRIMARY, 0.50f)
                }
                is BounceEvent.BalloonRascalPop -> {
                    spawnPopup("+${ev.bonusPoints} POP!", ev.x + 36f, ev.y + 28f, GameUiPalette.ACCENT_WARN, 0.64f)
                    spawnBurst(FxKind.CONFETTI, ev.x + 20f, ev.y, if (reducedMotion) 2 else 8, Color.WHITE)
                }
                is BounceEvent.BalloonCushionPop -> {
                    spawnPopup("POOF!", ev.x, ev.y + 38f, GameUiPalette.ACCENT_PRIMARY, 0.50f)
                    spawnBurst(FxKind.CONFETTI, ev.x, ev.y + 18f, if (reducedMotion) 1 else 5, Color.WHITE)
                }
                is BounceEvent.BonePickedUp -> {
                    spawnPopup("WIDE PILLOW 6s!", ev.x, ev.y + 44f, GameUiPalette.ACCENT_WARN, 0.56f)
                    spawnBurst(FxKind.SPARK, ev.x, ev.y + 12f, if (reducedMotion) 1 else 6, GameUiPalette.ACCENT_WARN)
                }
                else -> Unit
            }
        }

        for (p in fxPool) {
            if (!p.active) continue
            p.age += dt
            if (p.age >= p.life) {
                p.active = false
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.vy -= 120f * dt
            }
        }

        for (t in popupPool) {
            if (!t.active) continue
            t.age += dt
            if (t.age >= t.life) {
                t.active = false
            } else {
                t.y += 38f * dt
            }
        }
    }

    private fun spawnBurst(kind: FxKind, x: Float, y: Float, count: Int, color: Color) {
        for (i in 0 until count) {
            val slot = fxPool[fxCursor]
            fxCursor = (fxCursor + 1) % fxPool.size
            val angle = (i.toFloat() / count.coerceAtLeast(1)) * 3.14159f + 0.35f
            val speed = 60f + (i % 3) * 35f
            slot.active = true
            slot.kind = kind
            slot.x = x
            slot.y = y
            slot.vx = cos(angle) * speed * (if (i % 2 == 0) 1f else -1f)
            slot.vy = abs(sin(angle)) * speed + 45f
            slot.age = 0f
            slot.life = if (kind == FxKind.CONFETTI) 0.85f else 0.58f
            slot.size = when (kind) {
                FxKind.CONFETTI -> 32f
                FxKind.DANDELION -> 28f
                FxKind.HEART -> 22f
                FxKind.SPARK -> 10f
            }
            slot.color.set(color)
        }
    }

    private fun spawnPopup(text: String, x: Float, y: Float, color: Color, scale: Float) {
        val slot = popupPool[popupCursor]
        popupCursor = (popupCursor + 1) % popupPool.size
        slot.active = true
        slot.text = text
        slot.x = x
        slot.y = y
        slot.age = 0f
        slot.life = 0.90f
        slot.scale = scale
        slot.color.set(color)
    }

    fun updateDeckLayout(
        leftX: Float,
        worldW: Float,
        safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
    ) {
        if (leftX != lastDeckLeftX ||
            worldW != lastDeckWorldW ||
            safeInsets.left != lastDeckSafeLeft ||
            safeInsets.right != lastDeckSafeRight
        ) {
            lastDeckLeftX = leftX
            lastDeckWorldW = worldW
            lastDeckSafeLeft = safeInsets.left
            lastDeckSafeRight = safeInsets.right
            deckLayout = DeckLayout(leftX, worldW, safeInsets)
        }
    }

    fun render(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: BounceEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        effectiveReducedMotion: Boolean = engine.progress.settings.reducedMotion,
        safeInsets: SafeAreaInsets = SafeAreaInsets.ZERO,
    ) {
        updateDeckLayout(leftX, worldW, safeInsets)
        val reducedMotion = effectiveReducedMotion
        val chapter = engine.stageConfig.chapter

        // 1. Cover-aspect backdrop
        batch.begin()
        backdropRenderer.renderBackdrop(batch, chapter, leftX, bottomY, worldW, worldH)
        batch.end()

        // 2. Ambient sky overlay + meadow floor strip + dotted trajectory guides + cushion target rings
        backdropRenderer.renderAmbientOverlay(shapes, chapter, leftX, worldW, reducedMotion)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = meadowStripColor
        shapes.rect(leftX, WorldConstants.DECK_TOP_Y, worldW, 28f)
        shapes.color = meadowGrassTop
        shapes.rect(leftX, WorldConstants.DECK_TOP_Y + 24f, worldW, 5f)

        // Subtle dotted trajectory guide ahead of descending flyers
        if (engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.PAUSED) {
            shapes.color = dotArcColor
            val flyers = engine.activeFlyers
            for (i in 0 until flyers.size) {
                val f = flyers[i]
                if (!f.active || f.targetColumn !in 0..2) continue
                for (step in 1..4) {
                    val sampleT = (f.arcElapsed + step * 0.14f).coerceAtMost(f.arcDuration)
                    ArcPhysics.evaluatePositionInto(f.startX, f.startY, f.vx, f.vy0, sampleT, scratchArcSample)
                    if (scratchArcSample.y > WorldConstants.CATCH_Y) {
                        shapes.circle(scratchArcSample.x, scratchArcSample.y, 2.5f, 8)
                    }
                }
            }
        }

        // Ground cushion target rings showing approaching landings per column
        drawCushionTargetRings(shapes, engine)

        // Golden glow beneath marshmallow during Wide Bone pickup
        if (engine.wideBoneActive) {
            shapes.color = wideBoneGlow
            shapes.ellipse(
                engine.marshmallowX - engine.activeMarshmallowHalfWidth - 6f,
                WorldConstants.CATCH_Y - 14f,
                (engine.activeMarshmallowHalfWidth + 6f) * 2f,
                22f,
                20,
            )
        }
        shapes.end()

        // 3. World sprites in painter's order
        batch.begin()
        drawStageStructuresAndNPCs(batch, engine)
        drawFlowerCushions(batch, engine)
        drawPlayerAndMarshmallow(batch, engine)
        drawActiveFlyers(batch, engine, reducedMotion)
        drawCushionEventsAndSnoozers(batch, engine, reducedMotion)
        drawSpriteEffects(batch)
        batch.end()

        // 4. Vector spark particles + bottom control deck chrome
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (p in fxPool) {
            if (!p.active || p.kind != FxKind.SPARK) continue
            val alpha = (1f - p.age / p.life).coerceIn(0f, 1f)
            scratchColor.set(p.color)
            scratchColor.a = alpha
            shapes.color = scratchColor
            shapes.circle(p.x, p.y, p.size * (0.4f + 0.6f * alpha), 10)
        }
        drawControlDeckShapes(shapes, engine, leftX, worldW)
        shapes.end()

        // 5. Floating popups & bottom control deck labels
        batch.begin()
        drawFloatingPopups(batch)
        drawControlDeckLabels(batch, engine)
        batch.end()
    }

    private fun drawCushionTargetRings(shapes: ShapeRenderer, engine: BounceEngine) {
        val flyers = engine.activeFlyers
        for (col in 0..2) {
            var closestRem = Float.MAX_VALUE
            var totalDur = 1f
            for (i in 0 until flyers.size) {
                val f = flyers[i]
                if (!f.active || f.targetColumn != col) continue
                val rem = (f.arcDuration - f.arcElapsed).coerceAtLeast(0f)
                if (rem < closestRem) {
                    closestRem = rem
                    totalDur = f.arcDuration.coerceAtLeast(0.2f)
                }
            }
            if (closestRem < Float.MAX_VALUE) {
                val urgency = (1f - (closestRem / totalDur)).coerceIn(0f, 1f)
                val rx = (52f - 28f * urgency).coerceAtLeast(20f)
                ringColor.set(
                    if (urgency > 0.72f) GameUiPalette.ACCENT_WARN else GameUiPalette.ACCENT_PRIMARY,
                )
                ringColor.a = 0.25f + 0.55f * urgency
                shapes.color = ringColor
                shapes.ellipse(WorldConstants.COL_X[col] - rx, WorldConstants.CUSHION_Y - 6f, rx * 2f, 12f, 20)
            }
        }
    }

    private fun drawStageStructuresAndNPCs(batch: SpriteBatch, engine: BounceEngine) {
        // Left treehouse facade aligned so windows match LAUNCH_X=128, WINDOW_Y=[390,320,250]
        drawScaledHeight(batch, sprites.treehouseWall, centerX = 82f, bottomY = WorldConstants.DECK_TOP_Y, targetH = 372f)

        // Rascal Raccoon perched by upper balcony
        val rascalTex = if (engine.rascalAnimTimer > 0f) sprites.rascalToss else sprites.rascalGiggle
        drawScaledHeight(batch, rascalTex, centerX = 128f, bottomY = 398f, targetH = 56f)

        // Right Cozy Rescue Wagon + Mama Biscuit
        drawScaledHeight(batch, sprites.rescueWagon, centerX = WorldConstants.GOAL_X + 6f, bottomY = WorldConstants.DECK_TOP_Y + 4f, targetH = 122f)
        val mamaTex = when {
            engine.mamaAnimTimer > 0.2f -> sprites.mamaBiscuitBat
            engine.mamaAnimTimer > 0f -> sprites.mamaBiscuitCheer
            else -> sprites.mamaBiscuitCatch
        }
        drawScaledHeight(batch, mamaTex, centerX = WorldConstants.GOAL_X + 64f, bottomY = WorldConstants.DECK_TOP_Y + 4f, targetH = 74f)
    }

    private fun drawFlowerCushions(batch: SpriteBatch, engine: BounceEngine) {
        for (col in 0..2) {
            val boing = engine.cushionBoingTimers[col] > 0f
            val tex = if (boing) sprites.flowerCushionBoing else sprites.flowerCushionIdle
            drawScaledHeight(batch, tex, centerX = WorldConstants.COL_X[col], bottomY = WorldConstants.DECK_TOP_Y - 2f, targetH = 44f)
        }
    }

    private fun drawPlayerAndMarshmallow(batch: SpriteBatch, engine: BounceEngine) {
        val squished = engine.squashTimer > 0f
        val mx = engine.marshmallowX
        val halfW = engine.activeMarshmallowHalfWidth
        val tex = if (squished) sprites.marshmallowSquish else sprites.marshmallowNormal
        val drawW = halfW * 2f
        val drawH = if (squished) 34f else 40f
        val marshmallowY = WorldConstants.CATCH_Y - 18f

        batch.draw(tex, mx - halfW, marshmallowY, drawW, drawH)

        val barnabyTex = if (squished) sprites.rescuerBarnabyBounce else sprites.rescuerBarnabyIdle
        val pipTex = if (squished) sprites.rescuerPipBounce else sprites.rescuerPipIdle
        val hopY = if (squished) 8f else 0f
        drawScaledHeight(batch, barnabyTex, centerX = mx - halfW - 18f, bottomY = WorldConstants.DECK_TOP_Y + 10f + hopY, targetH = 66f)
        drawScaledHeight(batch, pipTex, centerX = mx + halfW + 18f, bottomY = WorldConstants.DECK_TOP_Y + 10f + hopY, targetH = 64f)
    }

    private fun drawActiveFlyers(batch: SpriteBatch, engine: BounceEngine, reducedMotion: Boolean) {
        val flyers = engine.activeFlyers
        for (i in 0 until flyers.size) {
            val f = flyers[i]
            if (!f.active) continue
            when (f.kind) {
                FlyerKind.PUPPY -> {
                    val tex = if (f.happyPoseTimer > 0f) sprites.puppyHappy(f.breed) else sprites.puppyFly(f.breed)
                    val targetH = 40f
                    val drawW = tex.width * (targetH / tex.height.toFloat())
                    val rot = if (reducedMotion) 0f else (f.vy * 0.032f).coerceIn(-18f, 18f)
                    batch.draw(
                        tex,
                        f.x - drawW * 0.5f,
                        f.y - targetH * 0.5f,
                        drawW * 0.5f,
                        targetH * 0.5f,
                        drawW,
                        targetH,
                        1f,
                        1f,
                        rot,
                        0,
                        0,
                        tex.width,
                        tex.height,
                        false,
                        false,
                    )
                }
                FlyerKind.CONFETTI_BALLOON -> {
                    val frame = ((animTime * 5f).toInt() % 2 == 0)
                    val tex = if (frame) sprites.confettiBalloon1 else sprites.confettiBalloon2
                    val targetH = 44f
                    val drawW = tex.width * (targetH / tex.height.toFloat())
                    val rot = if (reducedMotion) 0f else sin(animTime * 6f) * 8f
                    batch.draw(
                        tex,
                        f.x - drawW * 0.5f,
                        f.y - targetH * 0.5f,
                        drawW * 0.5f,
                        targetH * 0.5f,
                        drawW,
                        targetH,
                        1f,
                        1f,
                        rot,
                        0,
                        0,
                        tex.width,
                        tex.height,
                        false,
                        false,
                    )
                }
                FlyerKind.GOLDEN_BONE -> {
                    val tex = sprites.pickupSqueakyBone
                    val targetH = 30f
                    val drawW = tex.width * (targetH / tex.height.toFloat())
                    val rot = if (reducedMotion) 0f else sin(animTime * 8f) * 14f
                    batch.draw(
                        tex,
                        f.x - drawW * 0.5f,
                        f.y - targetH * 0.5f,
                        drawW * 0.5f,
                        targetH * 0.5f,
                        drawW,
                        targetH,
                        1f,
                        1f,
                        rot,
                        0,
                        0,
                        tex.width,
                        tex.height,
                        false,
                        false,
                    )
                }
            }
        }
    }

    private fun drawCushionEventsAndSnoozers(batch: SpriteBatch, engine: BounceEngine, reducedMotion: Boolean) {
        val cushionEvents = engine.activeCushionEvents
        for (i in 0 until cushionEvents.size) {
            val ev = cushionEvents[i]
            val tex = sprites.puppyHappy(ev.breed)
            val wobbleX = if (ev.phase == CushionPhase.GIGGLE_SHAKE && !reducedMotion) {
                sin(animTime * 28f) * 4f
            } else {
                0f
            }
            drawScaledHeight(batch, tex, centerX = ev.x + wobbleX, bottomY = ev.y + 4f, targetH = 38f)
        }

        val snoozers = engine.snoozingPups
        for (i in 0 until snoozers.size) {
            val s = snoozers[i]
            drawScaledHeight(batch, sprites.puppyNap(s.breed), centerX = s.x, bottomY = s.y, targetH = 24f)
            val bob = if (reducedMotion) 0f else sin(s.zzzPhase * 2.4f) * 4f
            drawScaledHeight(batch, sprites.fxZzzBubble, centerX = s.x + 12f, bottomY = s.y + 20f + bob, targetH = 18f)
        }
    }

    private fun drawSpriteEffects(batch: SpriteBatch) {
        for (p in fxPool) {
            if (!p.active || p.kind == FxKind.SPARK) continue
            val alpha = (1f - p.age / p.life).coerceIn(0f, 1f)
            val tex = when (p.kind) {
                FxKind.DANDELION -> sprites.fxDandelionPuff
                FxKind.HEART -> sprites.fxHeartSparkle
                FxKind.CONFETTI -> sprites.fxConfettiBurst
                FxKind.SPARK -> continue
            }
            batch.setColor(1f, 1f, 1f, alpha)
            drawScaledHeight(batch, tex, centerX = p.x, bottomY = p.y - p.size * 0.5f, targetH = p.size)
        }
        batch.setColor(1f, 1f, 1f, 1f)
    }

    private fun drawFloatingPopups(batch: SpriteBatch) {
        for (t in popupPool) {
            if (!t.active) continue
            val alpha = (1f - t.age / t.life).coerceIn(0f, 1f)
            scratchColor.set(t.color)
            scratchColor.a = alpha
            GameUiPrimitives.drawCenteredText(
                batch = batch,
                font = sprites.font,
                layout = layout,
                text = t.text,
                centerX = t.x,
                centerY = t.y,
                scale = t.scale,
                color = scratchColor,
            )
        }
    }

    private fun drawControlDeckShapes(
        shapes: ShapeRenderer,
        engine: BounceEngine,
        leftX: Float,
        worldW: Float,
    ) {
        val deck = deckLayout
        shapes.color = GameUiPalette.DECK_BG
        shapes.rect(leftX, 0f, worldW, WorldConstants.DECK_TOP_Y)
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(leftX, WorldConstants.DECK_TOP_Y - 2f, worldW, 2f)

        when (engine.progress.settings.controlPreset) {
            ControlPreset.THREE_LANE_TAP -> {
                for (i in 0..2) {
                    val active = engine.activeColumn == i
                    val r = deck.laneTapVisualRects[i]
                    GameUiPrimitives.drawButtonFilled(
                        shapes = shapes,
                        rect = r,
                        bg = if (active) GameUiPalette.DECK_PAD_ACTIVE else GameUiPalette.DECK_PAD,
                        radius = 12f,
                        borderColor = if (active) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE,
                    )
                }
            }
            ControlPreset.DIRECT_DRAG -> {
                val rail = deck.dragRailVisualRect
                GameUiPrimitives.drawRoundedRectFilled(
                    shapes,
                    rail.x,
                    rail.y + 12f,
                    rail.w,
                    32f,
                    16f,
                    GameUiPalette.DECK_PAD,
                )
                val norm = ((engine.marshmallowX - WorldConstants.COL_X[0]) /
                    (WorldConstants.COL_X[2] - WorldConstants.COL_X[0])).coerceIn(0f, 1f)
                val knobW = BounceControlMapping.DECK_KNOB_W
                val knobX = rail.x + norm * (rail.w - knobW)
                lastDragKnobCenterX = knobX + knobW * 0.5f
                GameUiPrimitives.drawRoundedRectFilled(
                    shapes,
                    knobX,
                    rail.y + 4f,
                    knobW,
                    48f,
                    14f,
                    GameUiPalette.ACCENT_PRIMARY,
                )
            }
            ControlPreset.LEFT_RIGHT_BUTTONS -> {
                GameUiPrimitives.drawButtonFilled(
                    shapes,
                    deck.leftStepVisualRect,
                    GameUiPalette.DECK_PAD,
                    radius = 12f,
                    borderColor = GameUiPalette.ACCENT_PRIMARY,
                )
                GameUiPrimitives.drawButtonFilled(
                    shapes,
                    deck.rightStepVisualRect,
                    GameUiPalette.DECK_PAD,
                    radius = 12f,
                    borderColor = GameUiPalette.ACCENT_PRIMARY,
                )
                // Center 3-dot station indicator aligned with centered world camera
                val centerX = BounceControlMapping.computeCameraCenterX()
                for (i in 0..2) {
                    val cx = centerX + (i - 1) * 42f
                    shapes.color = if (engine.activeColumn == i) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE
                    shapes.circle(cx, 32f, if (engine.activeColumn == i) 9f else 6f, 16)
                }
            }
        }
    }

    private fun drawControlDeckLabels(batch: SpriteBatch, engine: BounceEngine) {
        val deck = deckLayout
        when (engine.progress.settings.controlPreset) {
            ControlPreset.THREE_LANE_TAP -> {
                for (i in 0..2) {
                    val r = deck.laneTapVisualRects[i]
                    val active = engine.activeColumn == i
                    GameUiPrimitives.drawCenteredText(
                        batch = batch,
                        font = sprites.font,
                        layout = layout,
                        text = LANE_LABELS[i],
                        centerX = r.centerX,
                        centerY = r.centerY,
                        scale = BounceTypography.DECK_LABEL,
                        color = if (active) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
                    )
                }
            }
            ControlPreset.DIRECT_DRAG -> {
                val rail = deck.dragRailVisualRect
                GameUiPrimitives.drawCenteredText(
                    batch = batch,
                    font = sprites.font,
                    layout = layout,
                    text = DRAG_KNOB_LABEL,
                    centerX = lastDragKnobCenterX,
                    centerY = rail.centerY,
                    scale = BounceTypography.DECK_DRAG_LABEL,
                    color = GameUiPalette.BUTTON_TEXT_DARK,
                )
            }
            ControlPreset.LEFT_RIGHT_BUTTONS -> {
                GameUiPrimitives.drawCenteredText(
                    batch = batch,
                    font = sprites.font,
                    layout = layout,
                    text = "< LEFT",
                    centerX = deck.leftStepVisualRect.centerX,
                    centerY = deck.leftStepVisualRect.centerY,
                    scale = BounceTypography.DECK_LABEL,
                    color = GameUiPalette.TEXT_PRIMARY,
                )
                GameUiPrimitives.drawCenteredText(
                    batch = batch,
                    font = sprites.font,
                    layout = layout,
                    text = "RIGHT >",
                    centerX = deck.rightStepVisualRect.centerX,
                    centerY = deck.rightStepVisualRect.centerY,
                    scale = BounceTypography.DECK_LABEL,
                    color = GameUiPalette.TEXT_PRIMARY,
                )
            }
        }
    }

    private fun drawScaledHeight(
        batch: SpriteBatch,
        tex: Texture,
        centerX: Float,
        bottomY: Float,
        targetH: Float,
    ) {
        val drawW = tex.width * (targetH / tex.height.toFloat())
        batch.draw(tex, centerX - drawW * 0.5f, bottomY, drawW, targetH)
    }

    companion object {
        private val LANE_LABELS = arrayOf("1  LEFT", "2  CENTER", "3  RIGHT")
        const val DRAG_KNOB_LABEL = "SLIDE"
    }
}
