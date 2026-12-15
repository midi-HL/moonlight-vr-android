package com.limelight.nvstream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class NvConnectionCancellationTest {
    private var stopped = false
    private val requests = mutableListOf<String>()
    private val failures = mutableListOf<String>()

    private fun request(verb: String, response: () -> Boolean = { true }) = runHostAppRequest(
        isStopped = { stopped },
        request = {
            requests.add(verb)
            response()
        },
        onFailure = { failures.add(verb) },
    )

    @Test fun cancelledDuringServerInfoNeverStartsAHostAction() {
        stopped = true
        for (verb in listOf("resume", "quit", "launch")) assertFalse(request(verb))
        assertTrue(requests.isEmpty())
        assertTrue(failures.isEmpty())
    }

    @Test fun stopWhileQuitIsInFlightPreventsLaunchEvenWhenQuitSucceeds() {
        val quit = request("quit") {
            stopped = true
            true
        }
        assertFalse(quit)
        assertFalse(request("launch"))
        assertEquals(listOf("quit"), requests)
        assertTrue(failures.isEmpty())
    }

    @Test fun lateResumeFailureDoesNotReportOrQuitTheExistingSession() {
        assertFalse(request("resume") {
            stopped = true
            false
        })
        assertEquals(listOf("resume"), requests)
        assertTrue(failures.isEmpty())
    }

    @Test fun activeRequestsPreserveResultsAndReportEachRefusalOnce() {
        assertTrue(request("resume"))
        assertTrue(request("quit") && request("launch"))
        assertFalse(request("quit") { false } && request("launch"))
        assertEquals(listOf("resume", "quit", "launch", "quit"), requests)
        assertEquals(listOf("quit"), failures)
    }

    @Test fun transportErrorsReachTheExistingStatusHandler() {
        val failure = IOException("unavailable")
        val thrown = runCatching { request("launch") { throw failure } }.exceptionOrNull()
        assertSame(failure, thrown)
        assertTrue(failures.isEmpty())
    }
}
