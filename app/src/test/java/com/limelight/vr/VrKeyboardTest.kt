package com.limelight.vr

import android.view.KeyEvent
import com.limelight.nvstream.input.KeyboardPacket
import com.limelight.vr.VrKeyboard.Layer
import com.limelight.vr.VrKeyboard.Mode
import com.limelight.vr.VrKeyboard.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VrKeyboardTest {
    private fun VrKeyboard.focusRequired(code: Int) {
        assertTrue("keycode $code should exist on the current keyboard layer", focus(code))
        assertEquals(code, selected.code)
    }

    @Test fun textLayerUsesCompactQwertyRowsAndKeepsEveryLetterReachable() {
        val keyboard = VrKeyboard()
        assertEquals(Layer.TEXT, keyboard.layer)
        assertEquals("1234567890", keyboard.currentRows[0].joinToString("") { it.label })
        assertEquals("qwertyuiop", keyboard.currentRows[1].joinToString("") { it.label })
        assertEquals("asdfghjkl", keyboard.currentRows[2].joinToString("") { it.label })
        assertEquals("zxcvbnm", keyboard.currentRows[3].filter { it.code in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z }
            .joinToString("") { it.label })
        for (letter in 'a'..'z') {
            keyboard.focusRequired(KeyEvent.KEYCODE_A + letter.code - 'a'.code)
            assertEquals(letter.toString(), keyboard.selected.label)
        }
    }

    @Test fun symbolsLayerUsesUnderlyingShiftedKeyCodesAndReturnsToText() {
        val keyboard = VrKeyboard()
        keyboard.focusRequired(-2) // ?123
        assertNull(keyboard.confirm())
        assertEquals(Layer.SYMBOLS, keyboard.layer)
        keyboard.focusRequired(KeyEvent.KEYCODE_SHIFT_LEFT)
        assertNull(keyboard.confirm())
        // The symbols page intentionally shows several shifted variants of the
        // same physical key. Navigate to the top-row `$` cell by position so
        // this assertion does not select the later `#` cell with the same code.
        keyboard.move(0, -3)
        keyboard.move(3 - keyboard.column, 0)
        assertEquals("$", keyboard.label(keyboard.selected))
        assertEquals(VrKeyboard.Stroke(KeyEvent.KEYCODE_3, listOf(Modifier.SHIFT)), keyboard.confirm())

        keyboard.focusRequired(-3) // ABC
        assertNull(keyboard.confirm())
        assertEquals(Layer.TEXT, keyboard.layer)
        assertTrue(keyboard.currentRows.flatten().any { it.label == "space" })
    }

    @Test fun shiftedPunctuationLabelsMatchTheEmittedStroke() {
        val keyboard = VrKeyboard()
        for ((code, expected) in listOf(
            KeyEvent.KEYCODE_COMMA to "<",
            KeyEvent.KEYCODE_PERIOD to ">",
        )) {
            keyboard.focusRequired(KeyEvent.KEYCODE_SHIFT_LEFT)
            assertNull(keyboard.confirm())
            keyboard.focusRequired(code)
            assertEquals(expected, keyboard.label(keyboard.selected))
            assertEquals(VrKeyboard.Stroke(code, listOf(Modifier.SHIFT)), keyboard.confirm())
        }

        keyboard.focusRequired(-2) // ?123
        assertNull(keyboard.confirm())
        keyboard.focusRequired(KeyEvent.KEYCODE_SHIFT_LEFT)
        assertNull(keyboard.confirm())
        keyboard.focusRequired(KeyEvent.KEYCODE_MINUS)
        assertEquals("_", keyboard.label(keyboard.selected))
        assertEquals(VrKeyboard.Stroke(KeyEvent.KEYCODE_MINUS, listOf(Modifier.SHIFT)), keyboard.confirm())
    }

    @Test fun faceButtonsSwitchLayersAndPcModeRetainsFullDesktopKeySet() {
        val keyboard = VrKeyboard()
        assertTrue(keyboard.onFaceButton(VrKeys.BUTTON_X))
        assertEquals(Layer.SYMBOLS, keyboard.layer)
        assertTrue(keyboard.onFaceButton(VrKeys.BUTTON_X))
        assertEquals(Layer.TEXT, keyboard.layer)
        assertTrue(keyboard.onFaceButton(VrKeys.BUTTON_Y))
        assertEquals(Layer.PC, keyboard.layer)
        assertTrue(keyboard.currentRows.flatten().map { it.code }.containsAll(
            listOf(KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_F12, KeyEvent.KEYCODE_CTRL_LEFT,
                KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_MOVE_HOME,
                KeyEvent.KEYCODE_MOVE_END, KeyEvent.KEYCODE_FORWARD_DEL)))
        assertTrue(keyboard.onFaceButton(VrKeys.BUTTON_Y))
        assertEquals(Layer.TEXT, keyboard.layer)
        assertFalse(keyboard.onFaceButton(VrKeys.BUTTON_A))
    }

    @Test fun pcLayerKeepsShiftedUsCharactersAndAllActionsControllerReachable() {
        val keyboard = VrKeyboard(Layer.PC)
        val buttons = keyboard.currentRows.flatten().associateBy { it.code }
        assertEquals(VrKeyboard.rows.flatten().size, buttons.size)
        val required = listOf(
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_FORWARD_DEL,
            KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_SHIFT_LEFT,
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_META_LEFT, VrKeyboard.CLOSE,
        ) + (KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12)
        assertTrue(buttons.keys.containsAll(required))
        for (code in buttons.keys) {
            keyboard.focusRequired(code)
            if (keyboard.selected.modifier == null && keyboard.selected.action == null &&
                code != VrKeyboard.CLOSE) {
                assertEquals(VrKeyboard.Stroke(code, emptyList()), keyboard.confirm())
            }
        }

        val shiftedPairs = listOf(
            KeyEvent.KEYCODE_A to "A", KeyEvent.KEYCODE_2 to "@",
            KeyEvent.KEYCODE_MINUS to "_", KeyEvent.KEYCODE_EQUALS to "+",
            KeyEvent.KEYCODE_LEFT_BRACKET to "{", KeyEvent.KEYCODE_SEMICOLON to ":",
            KeyEvent.KEYCODE_APOSTROPHE to "\"",
        )
        for ((code, expected) in shiftedPairs) {
            keyboard.focusRequired(KeyEvent.KEYCODE_SHIFT_LEFT)
            assertNull(keyboard.confirm())
            keyboard.focusRequired(code)
            assertEquals(expected, keyboard.label(keyboard.selected))
            assertEquals(VrKeyboard.Stroke(code, listOf(Modifier.SHIFT)), keyboard.confirm())
        }
        keyboard.focusRequired(VrKeyboard.CLOSE)
        assertNull(keyboard.confirm())
    }

    @Test fun focusWrapsAndVerticalMovementPreservesTheAimAcrossUnevenRows() {
        val keyboard = VrKeyboard(Layer.TEXT)
        keyboard.focusRequired(KeyEvent.KEYCODE_F)
        keyboard.move(0, 1)
        assertEquals(KeyEvent.KEYCODE_C, keyboard.selected.code)
        keyboard.move(0, -1)
        assertEquals(KeyEvent.KEYCODE_F, keyboard.selected.code)

        for (row in keyboard.currentRows.indices) {
            keyboard.focus(keyboard.currentRows[row].first().code)
            keyboard.move(-1, 0)
            assertEquals(keyboard.currentRows[keyboard.row].last(), keyboard.selected)
            keyboard.move(1, 0)
            assertEquals(keyboard.currentRows[keyboard.row].first(), keyboard.selected)
        }
    }

    @Test fun modifiersRemainLocalAndOneShotModifiersAreConsumedByOneKey() {
        val keyboard = VrKeyboard(Layer.PC)
        for (mod in Modifier.entries) {
            keyboard.focusRequired(mod.code)
            assertEquals(Mode.OFF, keyboard.mode(mod))
            assertNull(keyboard.confirm())
            assertEquals(Mode.ONCE, keyboard.mode(mod))
            assertNull(keyboard.confirm())
            assertEquals(Mode.LOCKED, keyboard.mode(mod))
            val once = if (mod == Modifier.SHIFT) Modifier.CTRL else Modifier.SHIFT
            keyboard.focusRequired(once.code)
            assertNull(keyboard.confirm())
            keyboard.focusRequired(KeyEvent.KEYCODE_O)
            assertEquals(listOf(mod, once), keyboard.confirm()!!.modifiers)
            assertEquals(Mode.OFF, keyboard.mode(once))
            assertEquals(listOf(mod), keyboard.confirm()!!.modifiers)
            assertEquals(Mode.OFF, VrKeyboard(Layer.PC).mode(mod))
            keyboard.focusRequired(mod.code)
            assertNull(keyboard.confirm())
            assertEquals(Mode.OFF, keyboard.mode(mod))
        }
    }

    private data class Event(val code: Int, val down: Boolean, val mask: Int)

    @Test fun chordReleasesInReverseOrderAndPreservesPhysicalModifierMask() {
        val events = mutableListOf<Event>()
        VrKeyboard.Stroke(KeyEvent.KEYCODE_2, listOf(Modifier.CTRL, Modifier.SHIFT))
            .dispatch(KeyboardPacket.MODIFIER_ALT.toInt()) { code, down, mask ->
                events.add(Event(code, down, mask.toInt()))
            }
        assertEquals(listOf(
            Event(KeyEvent.KEYCODE_CTRL_LEFT, true, 6),
            Event(KeyEvent.KEYCODE_SHIFT_LEFT, true, 7),
            Event(KeyEvent.KEYCODE_2, true, 7),
            Event(KeyEvent.KEYCODE_2, false, 7),
            Event(KeyEvent.KEYCODE_SHIFT_LEFT, false, 6),
            Event(KeyEvent.KEYCODE_CTRL_LEFT, false, 4),
        ), events)
    }

    @Test fun interruptedKeyDownStillAttemptsEveryRelease() {
        val stroke = VrKeyboard.Stroke(KeyEvent.KEYCODE_O, listOf(Modifier.WIN, Modifier.CTRL))
        val releases = mutableListOf<Int>()
        val failure = IllegalStateException("simulated interrupted send")
        val result = runCatching {
            stroke.dispatch(0) { code, down, _ ->
                if (down && code == KeyEvent.KEYCODE_O) throw failure
                if (!down) releases.add(code)
            }
        }
        assertEquals(failure, result.exceptionOrNull())
        assertEquals(listOf(KeyEvent.KEYCODE_O, KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_META_LEFT), releases)
    }
}
