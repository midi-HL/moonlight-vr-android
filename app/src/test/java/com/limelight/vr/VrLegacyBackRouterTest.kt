package com.limelight.vr

import com.limelight.vr.VrGamepadRouter.Command
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Exercise the same ownership and hold state machines that VrSession uses for Android keys. */
class VrLegacyBackRouterTest {
    private val router = VrGamepadRouter().apply { vrEnabled = true }

    private fun key(code: Int, action: Int, time: Long = 100L) =
        router.onKey(code, action, true, deviceId = 7, downTime = time)

    private fun back(action: Int, device: Int = 7, time: Long = 110L, repeat: Boolean = false,
                     canceled: Boolean = false, excluded: Boolean = false, ui: Boolean = false) =
        router.onBackKey(action, device, time, repeat, canceled, mouseOrSystemBack = excluded,
            backOwnedByHost = !ui, captureUiMenuKeys = ui)

    @Test fun startReleasedFirstKeepsSelectOwnershipThroughRepeatAndUp() {
        assertEquals(Command.PassThrough, key(VrKeys.BUTTON_START, VrKeys.ACTION_DOWN))
        assertEquals(Command.ArmMenuHold, back(VrKeys.ACTION_DOWN))
        assertTrue(router.isSelectHeld())
        assertEquals(Command.PassThrough, key(VrKeys.BUTTON_START, VrKeys.ACTION_UP))
        assertFalse(router.isMenuHoldArmed())
        assertEquals(Command.Consumed, back(VrKeys.ACTION_DOWN, repeat = true, excluded = true))
        assertEquals(Command.Consumed, back(VrKeys.ACTION_UP, excluded = true))
        assertFalse(router.isSelectHeld())
        assertNull(router.onMenuHoldElapsed())
    }

    @Test fun capturedCancelCannotInvokeBackOrLeaveSelectLatched() {
        key(VrKeys.BUTTON_START, VrKeys.ACTION_DOWN)
        assertEquals(Command.ArmMenuHold, back(VrKeys.ACTION_DOWN))
        router.cancelWindowInputPreservingMenu()
        assertEquals(Command.CancelMenuHold, back(VrKeys.ACTION_UP, canceled = true, ui = true))
        assertFalse(router.isSelectHeld())
        assertNull(router.onMenuHoldElapsed())
        assertEquals(Command.PassThrough, key(VrKeys.BUTTON_START, VrKeys.ACTION_UP))
    }

    @Test fun heldChordFiresOnceAndPanelKeysStayLocalThroughDismissal() {
        assertEquals(500L, VrKeys.MENU_LONG_PRESS_MS)
        key(VrKeys.BUTTON_START, VrKeys.ACTION_DOWN)
        assertEquals(Command.ArmMenuHold, back(VrKeys.ACTION_DOWN))
        assertEquals(Command.Consumed, back(VrKeys.ACTION_DOWN))
        assertEquals(Command.TogglePanel, router.onMenuHoldElapsed())
        router.panelOpen = true
        assertEquals(Command.Consumed, back(VrKeys.ACTION_DOWN, repeat = true))
        assertNull(router.onMenuHoldElapsed())
        assertEquals(Command.Move(1), key(VrKeys.DPAD_DOWN, VrKeys.ACTION_DOWN))
        assertEquals(Command.Confirm, key(VrKeys.BUTTON_A, VrKeys.ACTION_DOWN))
        assertEquals(Command.ClosePanel, key(VrKeys.BUTTON_B, VrKeys.ACTION_DOWN))
        router.panelOpen = false
        assertNull(router.onMenuHoldElapsed())
        for (code in listOf(VrKeys.DPAD_DOWN, VrKeys.BUTTON_A, VrKeys.BUTTON_B)) {
            assertEquals(Command.Consumed, key(code, VrKeys.ACTION_UP))
        }
        assertEquals(Command.PassThrough, key(VrKeys.BUTTON_START, VrKeys.ACTION_UP))
        assertEquals(Command.Consumed, back(VrKeys.ACTION_UP))
        assertEquals(Command.PassThrough, key(VrKeys.BUTTON_A, VrKeys.ACTION_DOWN, 300L))
        assertEquals(Command.PassThrough, key(VrKeys.BUTTON_A, VrKeys.ACTION_UP, 300L))
    }

    @Test fun ordinaryBackStaysWithGameOrPageEvenIfStartArrivesLater() {
        for (ui in listOf(false, true)) {
            assertEquals(Command.PassThrough, back(VrKeys.ACTION_DOWN, ui = ui))
            key(VrKeys.BUTTON_START, VrKeys.ACTION_DOWN, 120L)
            assertEquals(Command.PassThrough, back(VrKeys.ACTION_DOWN, repeat = true, ui = ui))
            assertEquals(Command.PassThrough, back(VrKeys.ACTION_UP, ui = ui))
            assertFalse(router.isSelectHeld())
            key(VrKeys.BUTTON_START, VrKeys.ACTION_UP, 120L)
        }
    }

    @Test fun mouseSystemAndOtherDeviceBackCannotCompleteTheChord() {
        key(VrKeys.BUTTON_START, VrKeys.ACTION_DOWN)
        assertEquals(Command.PassThrough, back(VrKeys.ACTION_DOWN, excluded = true))
        assertEquals(Command.PassThrough, back(VrKeys.ACTION_UP))
        assertEquals(Command.PassThrough, back(VrKeys.ACTION_DOWN, device = 8))
        assertEquals(Command.PassThrough, back(VrKeys.ACTION_UP, device = 8))
        assertFalse(router.isSelectHeld())
        assertFalse(router.isMenuHoldArmed())
    }

    @Test fun freshBackInPanelClosesItOnlyOnMatchingUncanceledRelease() {
        assertEquals(Command.PassThrough, back(VrKeys.ACTION_DOWN))
        router.panelOpen = true
        assertEquals(Command.PassThrough, back(VrKeys.ACTION_UP))
        assertEquals(Command.Consumed, back(VrKeys.ACTION_DOWN, time = 200L))
        assertEquals(Command.Consumed, back(VrKeys.ACTION_UP, time = 200L, canceled = true))
        assertEquals(Command.Consumed, back(VrKeys.ACTION_DOWN, time = 300L))
        assertEquals(Command.InvokeBack, back(VrKeys.ACTION_UP, time = 300L))
        assertFalse(router.isSelectHeld())
    }
}
