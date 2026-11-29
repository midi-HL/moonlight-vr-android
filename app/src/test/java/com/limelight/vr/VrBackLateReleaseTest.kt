package com.limelight.vr

import org.junit.Assert.assertEquals
import org.junit.Test

class VrBackLateReleaseTest {
    @Test
    fun lateReleasePreservesNewCapturedPress() {
        val ownership = VrBackKeyOwnership()
        assertEquals(VrBackKeyOwnership.Result.Consumed, key(ownership, VrKeys.ACTION_DOWN, 100L))
        assertEquals(VrBackKeyOwnership.Result.Consumed, key(ownership, VrKeys.ACTION_DOWN, 200L))
        assertEquals(VrBackKeyOwnership.Result.Consumed, key(ownership, VrKeys.ACTION_UP, 100L))
        assertEquals(VrBackKeyOwnership.Result.InvokeBack, key(ownership, VrKeys.ACTION_UP, 200L))
    }

    @Test
    fun lateCapturedReleaseDoesNotReleaseNewHostPress() {
        val ownership = VrBackKeyOwnership()
        key(ownership, VrKeys.ACTION_DOWN, 100L)
        assertEquals(VrBackKeyOwnership.Result.PassThrough,
            key(ownership, VrKeys.ACTION_DOWN, 200L, host = true))
        assertEquals(VrBackKeyOwnership.Result.Consumed,
            key(ownership, VrKeys.ACTION_UP, 100L, host = true))
        assertEquals(VrBackKeyOwnership.Result.PassThrough,
            key(ownership, VrKeys.ACTION_UP, 200L, host = true))
    }

    private fun key(ownership: VrBackKeyOwnership, action: Int, time: Long, host: Boolean = false) =
        ownership.onKey(action, 7, time, isRepeat = false, isCanceled = false,
            vrEnabled = true, backOwnedByHost = host, panelOpen = false)
}
