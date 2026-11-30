package com.limelight.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class RetryOperationTest {
    @Test
    fun successfulFirstAttemptDoesNotProbeTheSourceAgain() {
        var attempts = 0
        val waits = mutableListOf<Long>()

        val result = RetryOperation.run(
            maxAttempts = 5,
            retryDelayMs = 120L,
            waitBeforeRetry = { waits.add(it) },
        ) {
            attempts++
            "copied"
        }

        assertEquals("copied", result)
        assertEquals(1, attempts)
        assertEquals(emptyList<Long>(), waits)
    }

    @Test
    fun retriesFailuresUntilOneAttemptSucceeds() {
        var attempts = 0
        val waits = mutableListOf<Long>()

        val result = RetryOperation.run(
            maxAttempts = 5,
            retryDelayMs = 120L,
            waitBeforeRetry = { waits.add(it) },
        ) {
            attempts++
            if (attempts < 3) throw IllegalStateException("transient provider failure")
            "copied"
        }

        assertEquals("copied", result)
        assertEquals(3, attempts)
        assertEquals(listOf(120L, 120L), waits)
    }

    @Test
    fun throwsTheLastFailureAfterAllAttemptsFail() {
        var attempts = 0
        val failure = IllegalStateException("provider unavailable")

        val thrown = try {
            RetryOperation.run(
                maxAttempts = 3,
                retryDelayMs = 0L,
                waitBeforeRetry = {},
            ) {
                attempts++
                throw failure
            }
        } catch (error: Exception) {
            error
        }

        assertSame(failure, thrown)
        assertEquals(3, attempts)
    }

    @Test
    fun interruptionStopsRetriesImmediately() {
        var attempts = 0
        val interruption = InterruptedException("cancelled")
        val thrown = try {
            RetryOperation.run(maxAttempts = 5, retryDelayMs = 0L, waitBeforeRetry = {}) {
                attempts++
                throw interruption
            }
        } catch (error: Exception) {
            error
        }

        assertSame(interruption, thrown)
        assertEquals(1, attempts)
    }
}
