package com.limelight.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VrToastPolicyTest {
    @Test
    fun watchdogCoversQueueAndAccessibilityExtension() {
        assertEquals(42_000L, VrToastPolicy.trackingTimeoutMs(2_000, 2_000))
        assertEquals(51_000L, VrToastPolicy.trackingTimeoutMs(3_500, 0))
        // Do not cap tracking before an accessibility-extended Toast can finish.
        assertEquals(390_000L, VrToastPolicy.trackingTimeoutMs(2_000, 60_000))
    }

    @Test
    fun watchdogUsesLongArithmeticForLargestAccessibilityTimeout() {
        assertEquals(12_884_931_882L, VrToastPolicy.trackingTimeoutMs(2_000, Int.MAX_VALUE))
    }

    @Test fun transientSystemHintsAreSuppressedOnlyWhileVrIsActive() {
        assertFalse(VrToastPolicy.shouldShow(vrEnabled = true))
        assertTrue(VrToastPolicy.shouldShow(vrEnabled = false))
    }
}
