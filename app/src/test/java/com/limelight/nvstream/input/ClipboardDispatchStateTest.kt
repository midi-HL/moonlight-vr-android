package com.limelight.nvstream.input

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardDispatchStateTest {
    @Test
    fun failedInlineSendCanRetryIdenticalContentAndSuccessSuppressesDuplicates() {
        val state = ClipboardDispatchState()
        val first = state.begin(1)!!
        assertFalse(state.dispatchIfCurrent(first) { false })
        val retry = state.begin(1)!!
        assertTrue(state.dispatchIfCurrent(retry) { true })
        assertNull(state.begin(1))
    }

    @Test
    fun failedBlobUploadReleasesItsInflightFingerprint() {
        val state = ClipboardDispatchState()
        val upload = state.begin(1)!!
        assertNull(state.begin(1))
        state.failed(upload)
        assertNotNull(state.begin(1))
    }

    @Test
    fun olderUploadCannotSendOrReplaceANewerSuccessfulClipboard() {
        val state = ClipboardDispatchState()
        val older = state.begin(1)!!
        val newer = state.begin(2)!!
        assertTrue(state.dispatchIfCurrent(newer) { true })
        assertFalse(state.dispatchIfCurrent(older) { error("Stale upload must not send") })
        state.failed(older)
        assertNull(state.begin(2))
        assertNotNull(state.begin(1))
    }

    @Test
    fun returningToPreviouslySentContentSupersedesADifferentPendingUpload() {
        val state = ClipboardDispatchState()
        assertTrue(state.dispatchIfCurrent(state.begin(1)!!) { true })
        val upload = state.begin(2)!!
        val latest = state.begin(1)!!
        assertFalse(state.isCurrent(upload))
        assertTrue(state.dispatchIfCurrent(latest) { true })
    }

    @Test
    fun throwingSendAndStopDoNotRetainDeduplicationOrOldUploadOwnership() {
        val state = ClipboardDispatchState()
        val attempt = state.begin(1)!!
        assertThrows(IllegalStateException::class.java) {
            state.dispatchIfCurrent(attempt) { error("transport failed") }
        }
        val retry = state.begin(1)!!
        state.clear()
        assertFalse(state.dispatchIfCurrent(retry) { error("Stopped upload must not send") })
        assertNotNull(state.begin(1))
    }
}
