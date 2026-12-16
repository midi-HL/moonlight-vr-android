package com.limelight.vr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VrHomeDockRouterTest {
    @Test
    fun dockNeedsExplicitFocusAndWrapsSelection() {
        val dock = VrHomeDockRouter()
        assertEquals(null, dock.onKey(VrKeys.DPAD_LEFT, VrKeys.ACTION_DOWN, false))
        assertEquals(VrHomeDockRouter.Action.FOCUS_CHANGED,
            dock.onKey(VrKeys.BUTTON_Y, VrKeys.ACTION_DOWN, false))
        assertTrue(dock.focused)
        dock.onKey(VrKeys.BUTTON_Y, VrKeys.ACTION_UP, false)
        assertEquals(VrHomeDockRouter.Action.CONSUMED,
            dock.onKey(VrKeys.DPAD_LEFT, VrKeys.ACTION_DOWN, false))
        assertEquals(4, dock.selectedIndex)
    }

    @Test
    fun confirmDispatchesTheHighlightedBottomActionAndOwnsItsRelease() {
        val dock = VrHomeDockRouter()
        dock.onKey(VrKeys.BUTTON_Y, VrKeys.ACTION_DOWN, false)
        dock.onKey(VrKeys.BUTTON_Y, VrKeys.ACTION_UP, false)
        assertEquals(VrHomeDockRouter.Action.ACTIVATE_COMPUTERS,
            dock.onKey(VrKeys.BUTTON_A, VrKeys.ACTION_DOWN, false))
        dock.resetFocus()
        assertEquals(VrHomeDockRouter.Action.CONSUMED,
            dock.onKey(VrKeys.BUTTON_A, VrKeys.ACTION_UP, false))
        assertFalse(dock.focused)
    }

    @Test
    fun bReturnsToPageFocusWithoutLeakingItsRelease() {
        val dock = VrHomeDockRouter()
        dock.onKey(VrKeys.BUTTON_Y, VrKeys.ACTION_DOWN, false)
        dock.onKey(VrKeys.BUTTON_Y, VrKeys.ACTION_UP, false)
        assertEquals(VrHomeDockRouter.Action.FOCUS_CHANGED,
            dock.onKey(VrKeys.BUTTON_B, VrKeys.ACTION_DOWN, false))
        assertFalse(dock.focused)
        assertEquals(VrHomeDockRouter.Action.CONSUMED,
            dock.onKey(VrKeys.BUTTON_B, VrKeys.ACTION_UP, false))
    }
}
