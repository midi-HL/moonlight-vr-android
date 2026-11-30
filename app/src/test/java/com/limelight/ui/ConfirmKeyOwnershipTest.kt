package com.limelight.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmKeyOwnershipTest {
    @Test
    fun keyUpMustMatchDeviceKeyAndOriginalDownTime() {
        val state = ConfirmKeyOwnership()
        state.down(1, 96, 10, 0)

        assertFalse(state.up(2, 96, 10, false))
        assertFalse(state.up(1, 97, 10, false))
        assertFalse(state.up(1, 96, 9, false))
        assertTrue(state.up(1, 96, 10, false))
        assertFalse(state.up(1, 96, 10, false))
    }

    @Test
    fun canceledAndFocusRetiredPressesDoNotConfirm() {
        val state = ConfirmKeyOwnership()
        state.down(1, 96, 10, 0)
        assertFalse(state.up(1, 96, 10, true))

        state.down(1, 96, 20, 0)
        state.clear()
        assertFalse(state.up(1, 96, 20, false))
    }

    @Test
    fun repeatsDoNotReplaceOwnerAndNewerUnmatchedReleaseRetiresStalePress() {
        val state = ConfirmKeyOwnership()
        state.down(1, 96, 10, 0)
        state.down(1, 96, 10, 1)
        assertFalse(state.up(1, 96, 20, false))
        assertFalse(state.up(1, 96, 10, false))
    }

    @Test
    fun simultaneousDevicesAndKeysRemainIndependent() {
        val state = ConfirmKeyOwnership()
        state.down(1, 96, 10, 0)
        state.down(2, 96, 11, 0)
        state.down(1, 66, 12, 0)

        assertTrue(state.up(2, 96, 11, false))
        assertTrue(state.up(1, 66, 12, false))
        assertTrue(state.up(1, 96, 10, false))
    }
}
