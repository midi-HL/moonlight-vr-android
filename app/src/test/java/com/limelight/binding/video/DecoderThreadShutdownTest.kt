package com.limelight.binding.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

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

    @Test
    fun pausedInputWaitWakesAndReleasesItsLeaseBeforeResume() {
        val gate = DecoderSubmissionGate()
        val buffers = ArrayBlockingQueue<Int>(1)
        val enteredPoll = CountDownLatch(1)
        val exited = CountDownLatch(1)
        val stopping = AtomicBoolean(false)
        val receivedIndex = AtomicInteger(Int.MIN_VALUE)
        val consumedCodecBuffer = AtomicBoolean(false)
        val workerFailure = AtomicReference<Throwable?>(null)
        val input = Thread {
            val admitted = gate.beginSubmission()
            try {
                check(admitted)
                while (!stopping.get()) {
                    enteredPoll.countDown()
                    // Deliberately exceeds the 250ms pause drain. Only the stop
                    // signal can complete this empty-queue wait in that window.
                    val index = buffers.poll(30L, TimeUnit.SECONDS) ?: continue
                    receivedIndex.set(index)
                    if (index >= 0) consumedCodecBuffer.set(true)
                }
            } catch (failure: Throwable) {
                workerFailure.set(failure)
            } finally {
                if (admitted) gate.endSubmission()
                exited.countDown()
            }
        }.apply { start() }
        try {
            assertTrue(enteredPoll.await(2L, TimeUnit.SECONDS))
            stopping.set(true)
            DecoderThreadShutdown.wakeInputWaiter(buffers)

            assertTrue(gate.stopAccepting(250L))
            assertTrue(exited.await(2L, TimeUnit.SECONDS))
            assertEquals(null, workerFailure.get())
            assertEquals(-1, receivedIndex.get())
            assertFalse(consumedCodecBuffer.get())
            assertEquals(0, gate.inFlightSubmissions)
            assertFalse(gate.beginSubmission())

            gate.resume()
            assertTrue(gate.beginSubmission())
            gate.endSubmission()
        } finally {
            stopping.set(true)
            buffers.offer(-1)
            input.join(2_000L)
        }
        assertFalse(input.isAlive)
    }
}
