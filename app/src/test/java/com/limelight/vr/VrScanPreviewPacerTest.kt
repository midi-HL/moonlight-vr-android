package com.limelight.vr

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VrScanPreviewPacerTest {
    @Test fun samplesColorAtMostOncePerIntervalWhileAllowingFirstAndClockResetFrames() {
        val pacer = VrScanPreviewPacer(66L)
        assertTrue(pacer.shouldCapture(100L))
        assertFalse(pacer.shouldCapture(120L))
        assertFalse(pacer.shouldCapture(165L))
        assertTrue(pacer.shouldCapture(166L))
        assertFalse(pacer.shouldCapture(200L))
        assertTrue("A monotonic-clock reset should recover on its next frame", pacer.shouldCapture(10L))
        assertTrue(pacer.shouldCapture(76L))
    }
}
