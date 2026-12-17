package com.limelight.vr

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VrStreamToolsTest {
    private val strokes = mutableListOf<VrKeyboard.Stroke>()
    private var recentered = 0

    private fun VrStreamTools.pressA() = confirm({ strokes.add(it) }, { recentered++ })

    private fun VrStreamTools.focus(code: Int) {
        val keys = checkNotNull(keyboard)
        assertTrue("keycode $code should be reachable in the current keyboard layer", keys.focus(code))
        assertEquals(code, keys.selected.code)
    }

    @Test fun enteringKeyboardOnlyTransfersFocusAndNextPressSendsOneStroke() {
        val tools = VrStreamTools()
        assertEquals(VrTool.DOCK, tools.tool)
        assertEquals(VrDockAction.KEYBOARD, tools.dockAction)
        assertNull(tools.keyboard)
        assertFalse(tools.pressA())
        assertEquals(VrTool.KEYBOARD, tools.tool)
        assertTrue(strokes.isEmpty())
        tools.focus(KeyEvent.KEYCODE_SHIFT_LEFT)
        assertFalse(tools.pressA())
        tools.focus(KeyEvent.KEYCODE_2)
        assertTrue(strokes.isEmpty())
        assertFalse(tools.pressA())
        assertEquals(listOf(VrKeyboard.Stroke(KeyEvent.KEYCODE_2, listOf(VrKeyboard.Modifier.SHIFT))), strokes)
        assertEquals(VrTool.KEYBOARD, tools.tool)
        assertEquals(0, recentered)
    }

    @Test fun faceButtonsSwitchTheVisibleTextSymbolsAndPcKeyboardLayers() {
        val tools = VrStreamTools().apply { openKeyboard() }
        assertEquals(VrKeyboard.Layer.TEXT, checkNotNull(tools.keyboard).layer)
        assertTrue(tools.onKeyboardFaceButton(VrKeys.BUTTON_X))
        assertEquals(VrKeyboard.Layer.SYMBOLS, checkNotNull(tools.keyboard).layer)
        assertTrue(tools.onKeyboardFaceButton(VrKeys.BUTTON_Y))
        assertEquals(VrKeyboard.Layer.PC, checkNotNull(tools.keyboard).layer)
        assertTrue(tools.onKeyboardFaceButton(VrKeys.BUTTON_Y))
        assertEquals(VrKeyboard.Layer.TEXT, checkNotNull(tools.keyboard).layer)
        assertFalse(tools.onKeyboardFaceButton(VrKeys.BUTTON_A))
    }

    @Test fun closeKeySendsNothingAndNewSessionStartsWithoutLocksOrFocusFromPreviousSession() {
        val first = VrStreamTools()
        assertFalse(first.pressA())
        val initial = checkNotNull(first.keyboard).selected
        assertTrue(checkNotNull(first.keyboard).onFaceButton(VrKeys.BUTTON_Y))
        first.focus(KeyEvent.KEYCODE_CTRL_LEFT)
        repeat(2) { assertFalse(first.pressA()) }
        first.focus(KeyEvent.KEYCODE_SHIFT_LEFT)
        assertFalse(first.pressA())
        assertEquals(VrKeyboard.Mode.LOCKED, checkNotNull(first.keyboard).mode(VrKeyboard.Modifier.CTRL))
        assertEquals(VrKeyboard.Mode.ONCE, checkNotNull(first.keyboard).mode(VrKeyboard.Modifier.SHIFT))
        first.focus(VrKeyboard.CLOSE)
        assertTrue(first.pressA())
        assertTrue(strokes.isEmpty())
        assertEquals(0, recentered)

        // VrSession discards the entire tools instance on close or stream termination.
        val reopened = VrStreamTools()
        assertEquals(VrTool.DOCK, reopened.tool)
        assertNull(reopened.keyboard)
        assertFalse(reopened.pressA())
        val keyboard = checkNotNull(reopened.keyboard)
        assertEquals(initial, keyboard.selected)
        for (modifier in VrKeyboard.Modifier.entries) assertEquals(VrKeyboard.Mode.OFF, keyboard.mode(modifier))
        assertFalse(reopened.pressA())
        assertEquals(listOf(VrKeyboard.Stroke(initial.code, emptyList())), strokes)
    }

    @Test fun dockWrapsAndOnlyRecenterRequestsPoseReset() {
        val resume = VrStreamTools()
        resume.move(-1, 0)
        assertEquals(VrDockAction.RESUME, resume.dockAction)
        resume.move(-1, 0)
        assertEquals(VrDockAction.RECENTER, resume.dockAction)
        resume.move(1, 0)
        assertEquals(VrDockAction.RESUME, resume.dockAction)
        assertTrue(resume.pressA())
        assertEquals(0, recentered)

        val recenter = VrStreamTools()
        repeat(2) { recenter.move(0, -1) }
        assertEquals(VrDockAction.RECENTER, recenter.dockAction)
        assertTrue(recenter.pressA())
        assertEquals(1, recentered)
        assertTrue(strokes.isEmpty())
    }

    @Test fun settingsKeepPanelOpenWithoutInstantiatingAKeyboard() {
        val tools = VrStreamTools()
        tools.move(1, 0)
        assertEquals(VrDockAction.SETTINGS, tools.dockAction)
        assertFalse(tools.pressA())
        assertEquals(VrTool.SETTINGS, tools.tool)
        assertNull(tools.keyboard)
        assertTrue(strokes.isEmpty())
        assertEquals(0, recentered)
    }

    @Test fun tailFollowsHostCalibrationAndEachStickRadiusUntilRelease() {
        val axes = VrAxisOwnership()
        fun sample(left: Float = 0f, right: Float = 0f, hat: Float = 0f, trigger: Float = 0f,
                   capturing: Boolean = false): Boolean {
            val calibrated = com.limelight.binding.input.recenterStickAxis(left, .1f)
            val position = VrAxisPosition.of(calibrated, 0f, 0f, right, 0f, trigger, .07f, .11f, .3f, hatY = hat)
            return axes.consumeTail(1, position, capturing, 10L)
        }
        assertFalse(sample(left = 1f, capturing = true))
        assertTrue(sample(left = .25f))
        assertTrue(sample(left = .21f))
        assertTrue(sample(left = .1f, right = -.13f))
        assertTrue(sample(left = .1f, hat = 1f))
        assertTrue(sample(left = .1f, trigger = .31f))
        assertTrue(sample(left = .1f, right = .1f, trigger = .3f))
        assertFalse(sample(left = 1f))
    }

    @Test fun driftNeedsTimeToSettleAndDisconnectDropsOnlyThatPadsTail() {
        val axes = VrAxisOwnership()
        for (id in 1..2) assertFalse(axes.consumeTail(id, VrAxisPosition.ACTIVE, true, 0L))
        axes.forget(1)
        assertFalse(axes.owns(1))
        assertTrue(axes.consumeTail(2, VrAxisPosition.DRIFT, false, 10L))
        assertTrue(axes.consumeTail(2, VrAxisPosition.ACTIVE, false, 20L))
        assertTrue(axes.consumeTail(2, VrAxisPosition.DRIFT, false, 50L))
        assertTrue(axes.consumeTail(2, VrAxisPosition.DRIFT, false, 260L))
        assertTrue(axes.owns(2))
        assertTrue(axes.consumeTail(2, VrAxisPosition.DRIFT, false, 300L))
        assertFalse(axes.owns(2))
    }

    @Test fun edgeOnlyPadCanStartANewMovementAfterSettlingOffCenter() {
        val axes = VrAxisOwnership()
        assertFalse(axes.consumeTail(1, VrAxisPosition.ACTIVE, true, 0L))
        assertTrue(axes.consumeTail(1, VrAxisPosition.DRIFT, false, 10L))
        assertFalse(axes.consumeTail(1, VrAxisPosition.ACTIVE, false, 500L))
        assertFalse(axes.owns(1))
    }

    @Test fun deflectedStickCannotReachHostUntilAfterNeutral() {
        val axes = VrAxisOwnership()
        // During capture the regular navigation handler still needs each sample.
        assertFalse(axes.consumeTail(7, VrAxisPosition.ACTIVE, true, 0L))
        assertFalse(axes.consumeTail(7, VrAxisPosition.ACTIVE, true, 0L))
        repeat(3) { assertTrue(axes.consumeTail(7, VrAxisPosition.ACTIVE, false, 10L)) }
        assertTrue(axes.consumeTail(7, VrAxisPosition.NEUTRAL, false, 10L))
        assertFalse(axes.consumeTail(7, VrAxisPosition.ACTIVE, false, 10L))
        assertFalse(axes.consumeTail(7, VrAxisPosition.NEUTRAL, false, 10L))
    }

    @Test fun releaseOnOneControllerDoesNotAffectAnotherOrClaimIdleControllers() {
        val axes = VrAxisOwnership()
        for (id in listOf(3, 5)) assertFalse(axes.consumeTail(id, VrAxisPosition.ACTIVE, true, 0L))
        assertFalse(axes.consumeTail(9, VrAxisPosition.NEUTRAL, true, 0L))
        assertFalse(axes.consumeTail(9, VrAxisPosition.ACTIVE, false, 10L))
        assertTrue(axes.consumeTail(3, VrAxisPosition.NEUTRAL, false, 10L))
        assertTrue(axes.consumeTail(5, VrAxisPosition.ACTIVE, false, 10L))
        assertFalse(axes.consumeTail(3, VrAxisPosition.ACTIVE, false, 10L))
        assertTrue(axes.consumeTail(5, VrAxisPosition.NEUTRAL, false, 10L))
        assertFalse(axes.consumeTail(5, VrAxisPosition.ACTIVE, false, 10L))
    }

    @Test fun neutralDuringCaptureOrDisconnectClearsThePendingTail() {
        val axes = VrAxisOwnership()
        assertFalse(axes.consumeTail(1, VrAxisPosition.ACTIVE, true, 0L))
        assertFalse(axes.consumeTail(1, VrAxisPosition.NEUTRAL, true, 0L))
        assertFalse(axes.consumeTail(1, VrAxisPosition.ACTIVE, false, 10L))
        for (id in 1..2) assertFalse(axes.consumeTail(id, VrAxisPosition.ACTIVE, true, 0L))
        axes.clear()
        for (id in 1..2) assertFalse(axes.consumeTail(id, VrAxisPosition.ACTIVE, false, 10L))
    }
}
