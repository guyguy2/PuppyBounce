package com.happypuppy.puppybounce.input

import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.puppybounce.render.BounceWorldRenderer
import com.happypuppy.puppybounce.sim.BounceEngine
import com.happypuppy.puppybounce.sim.BounceEvent
import com.happypuppy.puppybounce.sim.ControlPreset
import com.happypuppy.puppybounce.sim.GamePhase
import com.happypuppy.puppybounce.sim.WorldConstants
import com.happypuppy.puppybounce.ui.ActiveSheet
import com.happypuppy.puppybounce.ui.BounceHudAndModals
import com.happypuppy.puppybounce.ui.StartupSplashController

/**
 * Pointer-isolated multi-touch and hardware keyboard input controller.
 * Modal overlays and startup splash strictly consume pointer events with zero gameplay passthrough.
 */
class BounceInputController(
    private val uiViewport: ExtendViewport,
    private val worldViewport: ExtendViewport,
    private val engine: BounceEngine,
    private val worldRenderer: BounceWorldRenderer,
    private val hudAndModals: BounceHudAndModals,
    private val splashController: StartupSplashController,
    private val onLaneMoved: () -> Unit,
    private val onPauseToggle: () -> Unit,
    private val onQuickBack: () -> Unit,
) : InputAdapter() {

    private val scratchUi = Vector2()
    private val scratchWorld = Vector2()
    private val moveEvents = ArrayList<BounceEvent>(2)

    private var activeDragPointer = -1

    override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        if (splashController.isActive || engine.phase == GamePhase.INTRO) {
            hudAndModals.skipSplashFromTouch()
            return true
        }

        uiViewport.unproject(scratchUi.set(screenX.toFloat(), screenY.toFloat()))
        val ux = scratchUi.x
        val uy = scratchUi.y

        // Modal sheets & non-playing screens strictly consume all taps
        if (hudAndModals.activeSheet != ActiveSheet.NONE || engine.phase != GamePhase.PLAYING) {
            hudAndModals.handleTouchDown(ux, uy)
            return true
        }

        // Top HUD Pause button during active play
        if (hudAndModals.pauseButtonRect.contains(ux, uy)) {
            onPauseToggle()
            return true
        }

        // Ignore taps inside the top HUD bar
        if (uy >= WorldConstants.HUD_BOTTOM_Y) {
            return true
        }

        worldViewport.unproject(scratchWorld.set(screenX.toFloat(), screenY.toFloat()))
        val wx = scratchWorld.x
        val wy = scratchWorld.y

        when (engine.progress.settings.controlPreset) {
            ControlPreset.THREE_LANE_TAP -> {
                val lane = laneForTap(wx)
                moveEvents.clear()
                engine.snapToColumn(lane, moveEvents)
                if (moveEvents.isNotEmpty()) onLaneMoved()
            }
            ControlPreset.DIRECT_DRAG -> {
                activeDragPointer = pointer
                applyDirectDrag(wx)
            }
            ControlPreset.LEFT_RIGHT_BUTTONS -> {
                when {
                    worldRenderer.leftStepRect.contains(wx, wy) || wx < WorldConstants.VIRTUAL_W * 0.45f -> {
                        moveEvents.clear()
                        engine.stepColumn(-1, moveEvents)
                        if (moveEvents.isNotEmpty()) onLaneMoved()
                    }
                    worldRenderer.rightStepRect.contains(wx, wy) || wx > WorldConstants.VIRTUAL_W * 0.55f -> {
                        moveEvents.clear()
                        engine.stepColumn(1, moveEvents)
                        if (moveEvents.isNotEmpty()) onLaneMoved()
                    }
                }
            }
        }
        return true
    }

    override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
        if (splashController.isActive ||
            hudAndModals.activeSheet != ActiveSheet.NONE ||
            engine.phase != GamePhase.PLAYING
        ) {
            return true
        }
        if (engine.progress.settings.controlPreset == ControlPreset.DIRECT_DRAG &&
            (pointer == activeDragPointer || activeDragPointer == -1)
        ) {
            activeDragPointer = pointer
            worldViewport.unproject(scratchWorld.set(screenX.toFloat(), screenY.toFloat()))
            applyDirectDrag(scratchWorld.x)
        }
        return true
    }

    override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        if (pointer == activeDragPointer) {
            activeDragPointer = -1
        }
        return true
    }

    override fun keyDown(keycode: Int): Boolean {
        if (splashController.isActive || engine.phase == GamePhase.INTRO) {
            hudAndModals.skipSplashFromTouch()
            return true
        }
        when (keycode) {
            Input.Keys.P, Input.Keys.ESCAPE, Input.Keys.BACK -> {
                onQuickBack()
                return true
            }
            Input.Keys.NUM_1 -> if (engine.phase == GamePhase.PLAYING && hudAndModals.activeSheet == ActiveSheet.NONE) {
                moveEvents.clear()
                engine.snapToColumn(0, moveEvents)
                if (moveEvents.isNotEmpty()) onLaneMoved()
                return true
            }
            Input.Keys.NUM_2 -> if (engine.phase == GamePhase.PLAYING && hudAndModals.activeSheet == ActiveSheet.NONE) {
                moveEvents.clear()
                engine.snapToColumn(1, moveEvents)
                if (moveEvents.isNotEmpty()) onLaneMoved()
                return true
            }
            Input.Keys.NUM_3 -> if (engine.phase == GamePhase.PLAYING && hudAndModals.activeSheet == ActiveSheet.NONE) {
                moveEvents.clear()
                engine.snapToColumn(2, moveEvents)
                if (moveEvents.isNotEmpty()) onLaneMoved()
                return true
            }
            Input.Keys.LEFT, Input.Keys.A -> if (engine.phase == GamePhase.PLAYING && hudAndModals.activeSheet == ActiveSheet.NONE) {
                moveEvents.clear()
                engine.stepColumn(-1, moveEvents)
                if (moveEvents.isNotEmpty()) onLaneMoved()
                return true
            }
            Input.Keys.RIGHT, Input.Keys.D -> if (engine.phase == GamePhase.PLAYING && hudAndModals.activeSheet == ActiveSheet.NONE) {
                moveEvents.clear()
                engine.stepColumn(1, moveEvents)
                if (moveEvents.isNotEmpty()) onLaneMoved()
                return true
            }
        }
        return false
    }

    private fun laneForTap(worldX: Float): Int {
        for (i in 0..2) {
            if (worldRenderer.laneTapRects[i].contains(worldX, 24f)) return i
        }
        val mid01 = (WorldConstants.COL_X[0] + WorldConstants.COL_X[1]) * 0.5f // 400
        val mid12 = (WorldConstants.COL_X[1] + WorldConstants.COL_X[2]) * 0.5f // 600
        return when {
            worldX < mid01 -> 0
            worldX < mid12 -> 1
            else -> 2
        }
    }

    private fun applyDirectDrag(worldX: Float) {
        val rail = worldRenderer.dragRailRect
        val mappedX = if (rail.w > 1f) {
            val norm = ((worldX - rail.x) / rail.w).coerceIn(0f, 1f)
            WorldConstants.COL_X[0] + norm * (WorldConstants.COL_X[2] - WorldConstants.COL_X[0])
        } else {
            worldX
        }
        moveEvents.clear()
        engine.setDirectDragX(mappedX, moveEvents)
        if (moveEvents.isNotEmpty()) onLaneMoved()
    }
}
