package com.limelight.binding.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class MicrophoneCaptureFailureStateTest {
    @Test
    fun clearsRecordingAndReleasesRouteBeforePublishingFailure() {
        val events = mutableListOf<String>()
        val dispatched = ArrayDeque<() -> Unit>()
        var released: (() -> Unit)? = null

        MicrophoneCaptureFailureState.finish(
            dispatch = { dispatched.addLast(it) },
            isCurrent = { true },
            clearRecording = { events += "recording-cleared" },
            releaseRoute = { released = it; events += "route-release-requested" },
            publishFailure = { events += "failure-published" },
        )

        dispatched.removeFirst().invoke()
        assertEquals(listOf("recording-cleared", "route-release-requested"), events)
        released!!.invoke()
        assertEquals(listOf("recording-cleared", "route-release-requested"), events)
        dispatched.removeFirst().invoke()
        assertEquals(listOf("recording-cleared", "route-release-requested", "failure-published"), events)
    }

    @Test
    fun staleCaptureDoesNotClearRecordingOrReleaseNewSessionRoute() {
        val events = mutableListOf<String>()
        val dispatched = ArrayDeque<() -> Unit>()

        MicrophoneCaptureFailureState.finish(
            dispatch = { dispatched.addLast(it) },
            isCurrent = { false },
            clearRecording = { events += "recording-cleared" },
            releaseRoute = { events += "route-released"; it() },
            publishFailure = { events += "failure-published" },
        )

        dispatched.removeFirst().invoke()
        assertEquals(emptyList<String>(), events)
        assertEquals(0, dispatched.size)
    }

    @Test
    fun captureBecomingStaleWhileRouteReleaseIsPendingDoesNotPublishOverNewSession() {
        val events = mutableListOf<String>()
        val dispatched = ArrayDeque<() -> Unit>()
        var current = true
        var released: (() -> Unit)? = null

        MicrophoneCaptureFailureState.finish(
            dispatch = { dispatched.addLast(it) },
            isCurrent = { current },
            clearRecording = { events += "recording-cleared" },
            releaseRoute = { released = it; events += "route-release-requested" },
            publishFailure = { events += "failure-published" },
        )
        dispatched.removeFirst().invoke()
        current = false
        released!!.invoke()
        dispatched.removeFirst().invoke()

        assertEquals(listOf("recording-cleared", "route-release-requested"), events)
    }
}
