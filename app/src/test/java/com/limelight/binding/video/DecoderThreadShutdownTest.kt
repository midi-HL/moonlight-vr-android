package com.limelight.binding.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class DecoderThreadShutdownTest {
    @Test
    fun replacementCannotStartUntilTheOldWorkerHasRetired() {
        val entered = CountDownLatch(1)
        val leaveWorker = CountDownLatch(1)
        val replacementStarted = CountDownLatch(1)
        val worker = Thread { entered.countDown(); leaveWorker.await() }.apply { start() }
        assertTrue(entered.await(2, TimeUnit.SECONDS))
        val shutdown = Thread {
            assertTrue(DecoderThreadShutdown.awaitTermination(worker))
            replacementStarted.countDown()
        }.apply { start() }
        try {
            assertFalse(replacementStarted.await(50L, TimeUnit.MILLISECONDS))
        } finally {
            leaveWorker.countDown()
            shutdown.join(2_000L)
            worker.join(2_000L)
        }
        assertFalse(shutdown.isAlive)
        assertTrue(replacementStarted.await(2L, TimeUnit.SECONDS))
    }

    @Test
    fun interruptedShutdownStillDrainsWorkerAndRestoresInterruptStatus() {
        val leaveWorker = CountDownLatch(1)
        val interruptedAfterDrain = AtomicBoolean(false)
        val worker = Thread { leaveWorker.await() }.apply { start() }
        val shutdown = Thread {
            Thread.currentThread().interrupt()
            assertTrue(DecoderThreadShutdown.awaitTermination(worker))
            interruptedAfterDrain.set(Thread.currentThread().isInterrupted)
        }.apply { start() }
        leaveWorker.countDown()
        shutdown.join(2_000L)
        worker.join(2_000L)
        assertFalse(shutdown.isAlive)
        assertTrue(interruptedAfterDrain.get())
    }

    @Test
    fun boundedActivityShutdownReportsAStillRunningWorker() {
        val entered = CountDownLatch(1)
        val leaveWorker = CountDownLatch(1)
        val worker = Thread { entered.countDown(); leaveWorker.await() }.apply { start() }
        assertTrue(entered.await(2, TimeUnit.SECONDS))
        try {
            assertFalse(DecoderThreadShutdown.awaitTermination(worker, 1L))
            assertTrue(worker.isAlive)
        } finally {
            leaveWorker.countDown()
            worker.join(2_000L)
        }
        assertTrue(DecoderThreadShutdown.awaitTermination(worker, 1L))
    }

    @Test
    fun currentWorkerCannotClaimThatItsOwnThreadHasRetired() {
        assertFalse(DecoderThreadShutdown.awaitTermination(Thread.currentThread(), 1L))
        assertTrue(DecoderThreadShutdown.awaitTermination(null, 1L))
    }

    @Test
    fun submissionGateDrainsBeforeCodecReleaseAndRejectsNewInput() {
        val gate = DecoderSubmissionGate()
        val entered = CountDownLatch(1)
        val leave = CountDownLatch(1)
        val oldSubmission = Thread {
            assertTrue(gate.beginSubmission())
            try {
                entered.countDown()
                leave.await()
            } finally {
                gate.endSubmission()
            }
        }.apply { start() }
        assertTrue(entered.await(2, TimeUnit.SECONDS))

        val pauseCompleted = CountDownLatch(1)
        val pause = Thread {
            assertTrue(gate.stopAccepting(2_000L))
            pauseCompleted.countDown()
        }.apply { start() }
        try {
            assertFalse(pauseCompleted.await(50L, TimeUnit.MILLISECONDS))
            assertFalse(gate.beginSubmission())
        } finally {
            leave.countDown()
            oldSubmission.join(2_000L)
            pause.join(2_000L)
        }
        assertTrue(pauseCompleted.await(2L, TimeUnit.SECONDS))
        assertEquals(0, gate.inFlightSubmissions)
        gate.resume()
        assertTrue(gate.beginSubmission())
        gate.endSubmission()
    }

    @Test
    fun deferredReleaseRunsAfterTheFinalSubmissionLeavesItsCallback() {
        val gate = DecoderSubmissionGate()
        assertTrue(gate.beginSubmission())
        val released = AtomicBoolean(false)
        assertFalse(gate.stopAccepting(1L))
        gate.whenDrained { released.set(true) }
        assertFalse(released.get())
        gate.endSubmission()
        assertTrue(released.get())
        assertEquals(0, gate.inFlightSubmissions)
    }
}
