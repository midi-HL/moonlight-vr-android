package com.limelight.vr

import android.view.KeyEvent
import com.limelight.nvstream.input.KeyboardPacket
import com.limelight.vr.VrGamepadRouter.Command
import com.limelight.vr.VrKeyboard.Mode
import com.limelight.vr.VrKeyboard.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VrKeyboardTest {
    private val buttons = VrKeyboard.rows.flatten().associateBy { it.code }

    /** Reach each target via the public movements, including rows of different widths. */
    private fun VrKeyboard.focus(code: Int) {
        val target = buttons.getValue(code)
        val targetRow = VrKeyboard.rows.indexOfFirst { target in it }
        repeat((targetRow - row).mod(VrKeyboard.rows.size)) { move(0, 1) }
        val line = VrKeyboard.rows[row]
        repeat((line.indexOf(target) - column).mod(line.size)) { move(1, 0) }
        assertEquals(target, selected)
    }

    @Test fun everyKeyIsReachableAndRequiredActionsArePresent() {
        val keyboard = VrKeyboard()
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
            keyboard.focus(code)
            if (keyboard.selected.modifier == null && code != VrKeyboard.CLOSE) {
                assertEquals(VrKeyboard.Stroke(code, emptyList()), keyboard.confirm())
            }
        }
        keyboard.focus(VrKeyboard.CLOSE)
        assertNull(keyboard.confirm())
    }

    @Test fun shiftDisplaysTheUsLayoutAndSendsTheUnderlyingPhysicalKey() {
        val keyboard = VrKeyboard()
        val codePairs = buildMap {
            for (i in 0..25) put(KeyEvent.KEYCODE_A + i, ('a' + i) to ('A' + i))
            for (i in 0..9) put(KeyEvent.KEYCODE_0 + i, ('0' + i) to ")!@#$%^&*("[i])
            put(KeyEvent.KEYCODE_GRAVE, '`' to '~')
            put(KeyEvent.KEYCODE_MINUS, '-' to '_')
            put(KeyEvent.KEYCODE_EQUALS, '=' to '+')
            put(KeyEvent.KEYCODE_LEFT_BRACKET, '[' to '{')
            put(KeyEvent.KEYCODE_RIGHT_BRACKET, ']' to '}')
            put(KeyEvent.KEYCODE_BACKSLASH, '\\' to '|')
            put(KeyEvent.KEYCODE_SEMICOLON, ';' to ':')
            put(KeyEvent.KEYCODE_APOSTROPHE, '\'' to '"')
            put(KeyEvent.KEYCODE_COMMA, ',' to '<')
            put(KeyEvent.KEYCODE_PERIOD, '.' to '>')
            put(KeyEvent.KEYCODE_SLASH, '/' to '?')
        }
        for ((code, pair) in codePairs) {
            val button = buttons.getValue(code)
            assertEquals(pair.first.toString(), keyboard.label(button))
            keyboard.focus(KeyEvent.KEYCODE_SHIFT_LEFT)
            assertNull(keyboard.confirm())
            keyboard.focus(code)
            assertEquals(pair.second.toString(), keyboard.label(keyboard.selected))
            assertEquals(VrKeyboard.Stroke(code, listOf(Modifier.SHIFT)), keyboard.confirm())
            assertEquals(pair.first.toString(), keyboard.label(button))
        }
    }

    @Test fun focusWrapsBothWaysWithoutLosingItsColumnThroughTheSpaceBar() {
        val keyboard = VrKeyboard()
        for (row in VrKeyboard.rows) {
            keyboard.focus(row.first().code)
            keyboard.move(-1, 0)
            assertEquals(row.last(), keyboard.selected)
            keyboard.move(1, 0)
            assertEquals(row.first(), keyboard.selected)
        }
        keyboard.focus(KeyEvent.KEYCODE_V)
        keyboard.move(0, 1)
        assertEquals(KeyEvent.KEYCODE_SPACE, keyboard.selected.code)
        keyboard.move(0, 1)
        assertEquals(0, keyboard.row)
        keyboard.move(0, -1)
        assertEquals(VrKeyboard.rows.lastIndex, keyboard.row)
        keyboard.move(0, -1)
        assertEquals(KeyEvent.KEYCODE_V, keyboard.selected.code)
    }

    @Test fun modifiersAreLocalUntilConfirmationAndOnlyLocksSurviveTyping() {
        val keyboard = VrKeyboard()
        for (mod in Modifier.entries) {
            keyboard.focus(mod.code)
            assertEquals(Mode.OFF, keyboard.mode(mod))
            assertNull(keyboard.confirm())
            assertEquals(Mode.ONCE, keyboard.mode(mod))
            assertNull(keyboard.confirm())
            assertEquals(Mode.LOCKED, keyboard.mode(mod))
            val once = if (mod == Modifier.SHIFT) Modifier.CTRL else Modifier.SHIFT
            keyboard.focus(once.code)
            assertNull(keyboard.confirm())
            keyboard.focus(KeyEvent.KEYCODE_O)
            assertEquals(listOf(mod, once), keyboard.confirm()!!.modifiers)
            assertEquals(Mode.OFF, keyboard.mode(once))
            assertEquals(listOf(mod), keyboard.confirm()!!.modifiers)
            assertEquals(Mode.OFF, VrKeyboard().mode(mod))
            keyboard.focus(mod.code)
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
        // ALT=4 on the physical keyboard. CTRL adds 2 and SHIFT adds 1.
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

    @Test fun heldConfirmDoesNotTypeTwiceAndCloseDoesNotLeakButtonReleases() {
        val router = VrGamepadRouter().apply { vrEnabled = true; panelOpen = true }
        assertEquals(Command.Confirm, router.onKey(VrKeys.BUTTON_A, VrKeys.ACTION_DOWN, true))
        assertEquals(Command.Consumed, router.onKey(VrKeys.BUTTON_A, VrKeys.ACTION_DOWN, true, isRepeat = true))
        assertEquals(Command.Move(-1), router.onAxis(0f, -1f, 1L))
        assertEquals(Command.Adjust(1), router.onHat(1f, 0f))
        assertEquals(Command.ClosePanel, router.onKey(VrKeys.BUTTON_B, VrKeys.ACTION_DOWN, true))
        router.panelOpen = false
        assertEquals(Command.Consumed, router.onKey(VrKeys.BUTTON_B, VrKeys.ACTION_UP, true))
        assertEquals(Command.Consumed, router.onKey(VrKeys.BUTTON_A, VrKeys.ACTION_UP, true))
        assertEquals(Command.PassThrough, router.onKey(VrKeys.BUTTON_A, VrKeys.ACTION_DOWN, true))
        assertEquals(Command.PassThrough, router.onKey(VrKeys.BUTTON_A, VrKeys.ACTION_UP, true))
    }
}
