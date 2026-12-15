package com.limelight.vr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VrMenuHoldAndEnvironmentTest {

    @Test
    fun focusHandoffPreservesArmedMenuHold() {
        val router = VrGamepadRouter().apply { vrEnabled = true }
        router.onKey(VrKeys.BUTTON_START, VrKeys.ACTION_DOWN, true, deviceId = 1,
            captureUiMenuKeys = true, downTime = 1000L)
        assertEquals(VrGamepadRouter.Command.ArmMenuHold,
            router.onKey(VrKeys.BUTTON_SELECT, VrKeys.ACTION_DOWN, true, deviceId = 1,
                captureUiMenuKeys = true, downTime = 1001L))
        // Dialog/IME focus handoff mid-hold must not kill the gesture.
        router.cancelWindowInputPreservingMenu()
        assertTrue(router.isMenuHoldArmed())
        assertEquals(VrGamepadRouter.Command.TogglePanel, router.onMenuHoldElapsed())
    }

    @Test
    fun focusHandoffWithoutArmedHoldStillCancels() {
        val router = VrGamepadRouter().apply { vrEnabled = true }
        router.onKey(VrKeys.BUTTON_START, VrKeys.ACTION_DOWN, true, deviceId = 1, downTime = 1000L)
        router.cancelWindowInputPreservingMenu()
        assertFalse(router.isMenuHoldArmed())
        assertNull(router.onMenuHoldElapsed())
    }

    @Test
    fun disconnectCancelsPendingMenuAndPreservesReleaseOwnership() {
        for (opener in listOf(VrKeys.BUTTON_MODE, VrKeys.BUTTON_SELECT)) {
            val router = VrGamepadRouter().apply { vrEnabled = true }
            fun key(code: Int, action: Int, at: Long) =
                router.onKey(code, action, true, deviceId = 1, downTime = at)
            // START reaches the game before SELECT completes the chord. MODE arms alone.
            val forwarded = if (opener == VrKeys.BUTTON_SELECT) VrKeys.BUTTON_START else VrKeys.BUTTON_X
            assertEquals(VrGamepadRouter.Command.PassThrough, key(forwarded, VrKeys.ACTION_DOWN, 1000L))
            assertEquals(VrGamepadRouter.Command.ArmMenuHold, key(opener, VrKeys.ACTION_DOWN, 1001L))
            var canceled = false
            router.cancelStreamMenuHold { canceled = true }
            assertTrue(canceled)
            assertFalse(router.isMenuHoldArmed())
            assertNull(router.onMenuHoldElapsed())
            assertEquals(VrGamepadRouter.Command.Consumed, key(opener, VrKeys.ACTION_UP, 1001L))
            assertEquals(VrGamepadRouter.Command.PassThrough, key(forwarded, VrKeys.ACTION_UP, 1000L))

            assertEquals(VrGamepadRouter.Command.ArmMenuHold, key(VrKeys.BUTTON_MODE, VrKeys.ACTION_DOWN, 2000L))
            assertEquals(VrGamepadRouter.Command.TogglePanel, router.onMenuHoldElapsed())
        }
    }

    @Test
    fun startAndSelectHeldQueriesTrackPhysicalState() {
        val router = VrGamepadRouter().apply { vrEnabled = true }
        assertFalse(router.isStartHeld())
        router.onKey(VrKeys.BUTTON_START, VrKeys.ACTION_DOWN, true, deviceId = 1, downTime = 1000L)
        assertTrue(router.isStartHeld())
        router.onKey(VrKeys.BUTTON_SELECT, VrKeys.ACTION_DOWN, true, deviceId = 1, downTime = 1001L)
        assertTrue(router.isSelectHeld())
        router.onKey(VrKeys.BUTTON_START, VrKeys.ACTION_UP, true, deviceId = 1, downTime = 1000L)
        assertFalse(router.isStartHeld())
        assertTrue(router.isSelectHeld())
    }

    @Test
    fun environmentSettingsDefaultOnAndStyleClamps() {
        assertTrue(VrSettings.DEFAULT.environmentEnabled)
        assertEquals(0, VrSettings.DEFAULT.environmentStyle)
        assertEquals(2, VrSettings(environmentStyle = 9).sanitized().environmentStyle)
        assertEquals(0, VrSettings(environmentStyle = -3).sanitized().environmentStyle)
    }

    @Test
    fun quickPanelEnvironmentRowsRoundTrip() {
        val off = VrQuickPanel.withValue(VrSettings.DEFAULT, VrSettingsStore.K_ENVIRONMENT, 0f)
        assertFalse(off.environmentEnabled)
        val styled = VrQuickPanel.withValue(VrSettings.DEFAULT, VrSettingsStore.K_ENVIRONMENT_STYLE, 2f)
        assertEquals(2, styled.environmentStyle)
        assertEquals(2f, VrQuickPanel.valueOf(styled, VrSettingsStore.K_ENVIRONMENT_STYLE))
        val row = VrQuickPanel.rows.first { it.key == VrSettingsStore.K_ENVIRONMENT_STYLE }
        assertEquals("极简网格", VrQuickPanel.labelOf(row, styled))
    }
}
