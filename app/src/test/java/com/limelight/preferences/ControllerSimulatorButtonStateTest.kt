package com.limelight.preferences

import com.limelight.nvstream.input.ControllerPacket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerSimulatorButtonStateTest {
    @Test fun anotherControllerDownDoesNotCompleteTheFirstControllersChord() {
        val state = ControllerSimulatorButtonState()
        state.updateSnapshot("android:1", ControllerPacket.PLAY_FLAG)
        val secondFlags = state.flagsForSource("android:2") or ControllerPacket.BACK_FLAG

        assertTrue(state.updateSnapshot("android:2", secondFlags))
        assertEquals(ControllerPacket.BACK_FLAG, state.pressedFlags)
        assertEquals("android:2", state.source)
    }

    @Test fun anotherControllersReleaseCannotCarryOverHeldButtons() {
        val state = ControllerSimulatorButtonState()
        state.updateSnapshot("android:1", ControllerPacket.PLAY_FLAG or ControllerPacket.A_FLAG)
        val secondFlags = state.flagsForSource("android:2") and ControllerPacket.B_FLAG.inv()

        assertTrue(state.updateSnapshot("android:2", secondFlags))
        assertEquals(0, state.pressedFlags)
    }

    @Test fun sameControllerDeltaRetainsItsOtherHeldButtons() {
        val state = ControllerSimulatorButtonState()
        state.updateSnapshot("android:1", ControllerPacket.PLAY_FLAG)
        val flags = state.flagsForSource("android:1") or ControllerPacket.A_FLAG

        assertFalse(state.updateSnapshot("android:1", flags))
        assertEquals(ControllerPacket.PLAY_FLAG or ControllerPacket.A_FLAG, state.pressedFlags)
        assertFalse(state.updateSnapshot("android:1",
            state.flagsForSource("android:1") and ControllerPacket.A_FLAG.inv()))
        assertEquals(ControllerPacket.PLAY_FLAG, state.pressedFlags)
    }

    @Test fun hatAndTriggerEventsStartWithOnlyTheirOwnSourcesButtons() {
        val state = ControllerSimulatorButtonState()
        state.updateSnapshot("android:1", ControllerPacket.PLAY_FLAG or ControllerPacket.UP_FLAG)
        val dpad = ControllerPacket.UP_FLAG or ControllerPacket.DOWN_FLAG or
            ControllerPacket.LEFT_FLAG or ControllerPacket.RIGHT_FLAG
        val secondHat = (state.flagsForSource("android:2") and dpad.inv()) or ControllerPacket.LEFT_FLAG

        assertTrue(state.updateSnapshot("android:2", secondHat))
        assertEquals(ControllerPacket.LEFT_FLAG, state.pressedFlags)
        // Digital triggers leave button flags unchanged, but must still select a clean source.
        assertTrue(state.updateSnapshot("android:3", state.flagsForSource("android:3")))
        assertEquals(0, state.pressedFlags)
    }

    @Test fun usbFullSnapshotsAndAndroidDeltasHaveSeparateOwnership() {
        val state = ControllerSimulatorButtonState()
        state.updateSnapshot("usb:1", ControllerPacket.PLAY_FLAG or ControllerPacket.BACK_FLAG)
        assertTrue(state.updateSnapshot("android:1",
            state.flagsForSource("android:1") or ControllerPacket.A_FLAG))
        assertEquals(ControllerPacket.A_FLAG, state.pressedFlags)
        assertTrue(state.updateSnapshot("usb:1", ControllerPacket.B_FLAG))
        assertEquals(ControllerPacket.B_FLAG, state.pressedFlags)
    }

    @Test fun resetForgetsBothFlagsAndSource() {
        val state = ControllerSimulatorButtonState()
        state.updateSnapshot("android:1", ControllerPacket.PLAY_FLAG)
        state.reset()

        assertNull(state.source)
        assertEquals(0, state.pressedFlags)
        assertEquals(0, state.flagsForSource("android:1"))
        assertTrue(state.updateSnapshot("android:1", ControllerPacket.A_FLAG))
    }
}
