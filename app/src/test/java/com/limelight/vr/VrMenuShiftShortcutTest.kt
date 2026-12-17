package com.limelight.vr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VrMenuShiftShortcutTest {
    @Test
    fun menuWithoutShiftIsConsumedWithoutArmingTheShortcut() {
        val shortcut = VrMenuShiftShortcut()
        assertEquals(VrMenuShiftShortcut.Command.CONSUMED,
            shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_DOWN, 1, false, false))
        assertFalse(shortcut.isArmed())
        assertFalse(shortcut.onHoldElapsed())
        assertEquals(VrMenuShiftShortcut.Command.CONSUMED,
            shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_UP, 1, false, false))
    }

    @Test
    fun menuThenShiftArmsAndOpensOnlyAfterLongHold() {
        val shortcut = VrMenuShiftShortcut()
        shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_DOWN, 2, false, false)
        assertEquals(VrMenuShiftShortcut.Command.ARM,
            shortcut.onKey(VrKeys.SHIFT_LEFT, VrKeys.ACTION_DOWN, 2, false, false))
        assertTrue(shortcut.isArmed())
        assertTrue(shortcut.onHoldElapsed())
        assertFalse(shortcut.onHoldElapsed())
        assertEquals(VrMenuShiftShortcut.Command.CANCEL,
            shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_UP, 2, false, false))
        assertFalse(shortcut.isArmed())
    }

    @Test fun shortMenuShiftTapTogglesKeyboardAndLongHoldRemainsSettingsOnly() {
        val shortTap = VrMenuShiftShortcut()
        shortTap.onKey(VrKeys.MENU, VrKeys.ACTION_DOWN, 12, false, false)
        assertEquals(VrMenuShiftShortcut.Command.ARM,
            shortTap.onKey(VrKeys.SHIFT_LEFT, VrKeys.ACTION_DOWN, 12, false, false))
        assertFalse(shortTap.onHoldElapsed())
        assertEquals(VrMenuShiftShortcut.Command.TOGGLE_KEYBOARD,
            shortTap.onKey(VrKeys.SHIFT_LEFT, VrKeys.ACTION_UP, 12, false, false))
        assertEquals(VrMenuShiftShortcut.Command.CONSUMED,
            shortTap.onKey(VrKeys.MENU, VrKeys.ACTION_UP, 12, false, false))

        val longHold = VrMenuShiftShortcut()
        longHold.onKey(VrKeys.MENU, VrKeys.ACTION_DOWN, 13, false, false)
        longHold.onKey(VrKeys.SHIFT_LEFT, VrKeys.ACTION_DOWN, 13, false, false)
        assertTrue(longHold.onHoldElapsed())
        assertEquals(VrMenuShiftShortcut.Command.CANCEL,
            longHold.onKey(VrKeys.MENU, VrKeys.ACTION_UP, 13, false, false))
    }

    @Test fun shortChordAlsoWorksWhenMenuIsReleasedBeforeShift() {
        val shortcut = VrMenuShiftShortcut()
        shortcut.onKey(VrKeys.SHIFT_LEFT, VrKeys.ACTION_DOWN, 14, false, false)
        assertEquals(VrMenuShiftShortcut.Command.ARM,
            shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_DOWN, 14, false, false))
        assertEquals(VrMenuShiftShortcut.Command.TOGGLE_KEYBOARD,
            shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_UP, 14, false, false))
        assertEquals(VrMenuShiftShortcut.Command.PASS_THROUGH,
            shortcut.onKey(VrKeys.SHIFT_LEFT, VrKeys.ACTION_UP, 14, false, false))
        assertFalse(shortcut.isArmed())
    }

    @Test
    fun shiftMetaOnMenuDownArmsAndShiftReleaseCancels() {
        val shortcut = VrMenuShiftShortcut()
        assertEquals(VrMenuShiftShortcut.Command.ARM,
            shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_DOWN, 3, false, true))
        assertTrue(shortcut.onHoldElapsed())
        assertEquals(VrMenuShiftShortcut.Command.CANCEL,
            shortcut.onKey(VrKeys.SHIFT_LEFT, VrKeys.ACTION_UP, 3, false, false))
        assertFalse(shortcut.isArmed())
    }

    @Test
    fun keysFromDifferentDevicesNeverFormAChord() {
        val shortcut = VrMenuShiftShortcut()
        shortcut.onKey(VrKeys.SHIFT_LEFT, VrKeys.ACTION_DOWN, 4, false, false)
        assertEquals(VrMenuShiftShortcut.Command.CONSUMED,
            shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_DOWN, 5, false, false))
        assertFalse(shortcut.isArmed())
        assertFalse(shortcut.onHoldElapsed())
    }

    @Test fun disconnectDoesNotLeaveAnArmedChordOrModifyAnotherKeyboard() {
        val shortcut = VrMenuShiftShortcut()
        shortcut.onKey(VrKeys.SHIFT_RIGHT, VrKeys.ACTION_DOWN, 7, false, false)
        assertEquals(VrMenuShiftShortcut.Command.ARM,
            shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_DOWN, 7, false, false))
        assertFalse(shortcut.disconnect(6))
        assertTrue(shortcut.isArmed())
        assertTrue(shortcut.disconnect(7))
        assertFalse(shortcut.onHoldElapsed())
        assertFalse(shortcut.ownsMenu(7))
        assertFalse(shortcut.isShiftHeld(7))
        assertEquals(VrMenuShiftShortcut.Command.CONSUMED,
            shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_DOWN, 7, false, false))
    }

    @Test fun releasingOneOfTwoShiftsAndAutoRepeatDoNotRestartTheTimer() {
        val shortcut = VrMenuShiftShortcut()
        shortcut.onKey(VrKeys.SHIFT_RIGHT, VrKeys.ACTION_DOWN, 2, false, false)
        shortcut.onKey(VrKeys.SHIFT_LEFT, VrKeys.ACTION_DOWN, 2, false, false)
        shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_DOWN, 2, false, false)
        shortcut.onKey(VrKeys.SHIFT_LEFT, VrKeys.ACTION_UP, 2, false, false)
        assertTrue(shortcut.onHoldElapsed())
        assertEquals(VrMenuShiftShortcut.Command.CONSUMED,
            shortcut.onKey(VrKeys.MENU, VrKeys.ACTION_DOWN, 2, true, true))
        assertFalse(shortcut.onHoldElapsed())
        assertEquals(VrMenuShiftShortcut.Command.CANCEL,
            shortcut.onKey(VrKeys.SHIFT_RIGHT, VrKeys.ACTION_UP, 2, false, false))
    }
}
