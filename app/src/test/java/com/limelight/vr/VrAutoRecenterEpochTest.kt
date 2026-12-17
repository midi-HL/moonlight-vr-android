package com.limelight.vr

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VrAutoRecenterEpochTest {
    @Test fun automaticCenterIsConsumedOnceAcrossActivityRendererHandoffs() {
        val epoch = VrAutoRecenterEpoch()

        epoch.updateSession(enabled = false, recenterOnEnter = true)
        assertFalse(epoch.consume())

        epoch.updateSession(enabled = true, recenterOnEnter = true)
        assertTrue("The first stable tracker basis in a VR session may establish the center", epoch.consume())
        assertFalse("A renderer created for the next Activity must keep the existing center", epoch.consume())

        // Reapplying settings, including the preference, while VR stays enabled is not a new entry.
        epoch.updateSession(enabled = true, recenterOnEnter = true)
        epoch.updateSession(enabled = true, recenterOnEnter = false)
        assertFalse(epoch.consume())

        // Only leaving and entering VR again starts a new epoch.
        epoch.updateSession(enabled = false, recenterOnEnter = true)
        assertFalse(epoch.consume())
        epoch.updateSession(enabled = true, recenterOnEnter = true)
        assertTrue(epoch.consume())
        assertFalse(epoch.consume())
    }

    @Test fun enteringWithAutomaticCenterDisabledDoesNotArmARecenter() {
        val epoch = VrAutoRecenterEpoch()
        epoch.updateSession(enabled = true, recenterOnEnter = false)
        assertFalse(epoch.consume())
        epoch.updateSession(enabled = true, recenterOnEnter = true)
        assertFalse("Changing the preference mid-session takes effect on the next VR entry", epoch.consume())
    }
}
