package com.happypuppy.puppybounce.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.puppybounce.ui.GameUiPrimitives
import kotlin.math.max
import kotlin.math.sin

/**
 * Cover-aspect chapter backdrop renderer with gentle ambient clouds and fireflies
 * (honors reducedMotion; zero per-frame heap allocations).
 */
class MeadowBackdropRenderer(private val sprites: BounceSprites) {
    private val fireflyColor = Color(0.98f, 0.85f, 0.35f, 0.65f)
    private val cloudColor = Color(1f, 1f, 1f, 0.14f)
    private var ambientTime = 0f

    fun update(dt: Float, reducedMotion: Boolean) {
        if (!reducedMotion) {
            ambientTime += dt
        }
    }

    fun renderBackdrop(
        batch: SpriteBatch,
        chapter: Int,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
    ) {
        val tex = sprites.backdropForChapter(chapter)
        val scale = max(worldW / tex.width.toFloat(), worldH / tex.height.toFloat())
        val drawW = tex.width * scale
        val drawH = tex.height * scale
        val dx = leftX + (worldW - drawW) * 0.5f
        val dy = bottomY + (worldH - drawH) * 0.5f

        batch.setColor(0.94f, 0.94f, 0.97f, 1f)
        batch.draw(tex, dx, dy, drawW, drawH)
        batch.setColor(1f, 1f, 1f, 1f)
    }

    fun renderAmbientOverlay(
        shapes: ShapeRenderer,
        chapter: Int,
        leftX: Float,
        worldW: Float,
        reducedMotion: Boolean,
    ) {
        if (reducedMotion) return
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (chapter == 4) {
            // Warm glowing fireflies for Starlight Barn
            for (i in 0 until 12) {
                val seed = i * 1.37f
                val fx = leftX + ((seed * 197f + ambientTime * (10f + (i % 3) * 4f)) % (worldW - 80f)) + 40f
                val fy = 170f + (i * 29f % 260f) + sin(ambientTime * 2.1f + seed) * 14f
                val pulse = 0.35f + 0.45f * (0.5f + 0.5f * sin(ambientTime * 3.4f + seed))
                fireflyColor.a = pulse
                shapes.color = fireflyColor
                shapes.circle(fx, fy, 2.5f + (i % 2) * 1.2f, 10)
            }
        } else {
            // Subtle drifting sky wisps
            shapes.color = cloudColor
            for (i in 0 until 4) {
                val cx = leftX + ((i * 270f + ambientTime * (7f + i * 2f)) % (worldW + 180f)) - 90f
                val cy = 415f + (i % 2) * 38f
                shapes.ellipse(cx, cy, 84f, 18f, 16)
            }
        }
        shapes.end()
    }
}
