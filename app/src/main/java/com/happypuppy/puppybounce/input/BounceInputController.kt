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
import com.happypuppy.puppybounce.ui.ActiveSheet
import com.happypuppy.puppybounce.ui.BounceControlMapping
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

        // Top HUD Pause button during active play (>= 64u physical touch target)
        if (hudAndModals.pauseHitRect.contains(ux, uy)) {
            onPauseToggle()
            return true
        }

        // Ignore taps inside the dynamically anchored top HUD bar
        if (uy >= hudAndModals.hudBottomY) {
            return true
        }

        worldViewport.unproject(scratchWorld.set(screenX.toFloat(), screenY.toFloat()))
        val wx = scratchWorld.x
        val wy = scratchWorld.y
        val deck = worldRenderer.deckLayout

        when (engine.progress.settings.controlPreset) {
            ControlPreset.THREE_LANE_TAP -> {
                val lane = BounceControlMapping.laneForTap(wx, wy, deck)
                moveEvents.clear()
                engine.snapToColumn(lane, moveEvents)
                if (moveEvents.isNotEmpty()) onLaneMoved()
            }
            ControlPreset.DIRECT_DRAG -> {
                activeDragPointer = pointer
                applyDirectDrag(wx)
            }
            ControlPreset.LEFT_RIGHT_BUTTONS -> {
                val delta = BounceControlMapping.leftRightStepDelta(wx, wy, deck)
                if (delta != 0) {
                    moveEvents.clear()
                    engine.stepColumn(delta, moveEvents)
                    if (moveEvents.isNotEmpty()) onLaneMoved()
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

    private fun applyDirectDrag(worldX: Float) {
        val mappedX = BounceControlMapping.directDragTargetX(worldX)
        moveEvents.clear()
        engine.setDirectDragX(mappedX, moveEvents)
        if (moveEvents.isNotEmpty()) onLaneMoved()
    }
}
