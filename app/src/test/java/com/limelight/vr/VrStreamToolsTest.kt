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
        val row = VrKeyboard.rows.indexOfFirst { line -> line.any { it.code == code } }
        repeat((row - keys.row).mod(VrKeyboard.rows.size)) { move(0, 1) }
        val line = VrKeyboard.rows[row]
        val column = line.indexOfFirst { it.code == code }
        repeat((column - keys.column).mod(line.size)) { move(1, 0) }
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

    @Test fun closeKeySendsNothingAndNewSessionStartsWithoutLocksOrFocusFromPreviousSession() {
        val first = VrStreamTools()
        assertFalse(first.pressA())
        val initial = checkNotNull(first.keyboard).selected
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

    @Test fun deflectedStickCannotReachHostUntilAfterNeutral() {
        val axes = VrAxisOwnership()
        // During capture the regular navigation handler still needs each sample.
        assertFalse(axes.consumeTail(7, active = true, capturing = true))
        assertFalse(axes.consumeTail(7, active = true, capturing = true))
        repeat(3) { assertTrue(axes.consumeTail(7, active = true, capturing = false)) }
        assertTrue(axes.consumeTail(7, active = false, capturing = false))
        assertFalse(axes.consumeTail(7, active = true, capturing = false))
        assertFalse(axes.consumeTail(7, active = false, capturing = false))
    }

    @Test fun releaseOnOneControllerDoesNotAffectAnotherOrClaimIdleControllers() {
        val axes = VrAxisOwnership()
        for (id in listOf(3, 5)) assertFalse(axes.consumeTail(id, active = true, capturing = true))
        assertFalse(axes.consumeTail(9, active = false, capturing = true))
        assertFalse(axes.consumeTail(9, active = true, capturing = false))
        assertTrue(axes.consumeTail(3, active = false, capturing = false))
        assertTrue(axes.consumeTail(5, active = true, capturing = false))
        assertFalse(axes.consumeTail(3, active = true, capturing = false))
        assertTrue(axes.consumeTail(5, active = false, capturing = false))
        assertFalse(axes.consumeTail(5, active = true, capturing = false))
    }

    @Test fun neutralDuringCaptureOrDisconnectClearsThePendingTail() {
        val axes = VrAxisOwnership()
        assertFalse(axes.consumeTail(1, active = true, capturing = true))
        assertFalse(axes.consumeTail(1, active = false, capturing = true))
        assertFalse(axes.consumeTail(1, active = true, capturing = false))
        for (id in 1..2) assertFalse(axes.consumeTail(id, active = true, capturing = true))
        axes.clear()
        for (id in 1..2) assertFalse(axes.consumeTail(id, active = true, capturing = false))
    }
}
