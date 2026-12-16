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
}
