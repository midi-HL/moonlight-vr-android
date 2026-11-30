package com.limelight.grid.assets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class AssetLoadTaskStateTest {
    @Test
    fun finishingCannotReleaseAWorkerWhileCancellationHasCapturedIt() {
        val state = AssetLoadTaskState()
        val interruptEntered = CountDownLatch(1)
        val allowInterrupt = CountDownLatch(1)
        val interruptions = AtomicInteger()
        // A Thread probe makes the precise read/interrupt window controllable without
        // relying on scheduler timing or interrupting the JUnit runner's own thread.
        val worker = object : Thread() {
            override fun interrupt() {
                interruptEntered.countDown()
                if (allowInterrupt.await(5, TimeUnit.SECONDS)) interruptions.incrementAndGet()
            }
        }
        val finished = AtomicBoolean()
        val canceller = Thread { state.cancel(true) }
        val finisher = Thread {
            state.finished()
            finished.set(true)
        }
        state.started(worker)

        try {
            canceller.start()
            assertTrue(interruptEntered.await(5, TimeUnit.SECONDS))
            finisher.start()

            assertTrue("worker release must wait for the in-flight interrupt", waitsOnMonitor(finisher))
            assertFalse(finished.get())

            allowInterrupt.countDown()
            canceller.join(5000)
            finisher.join(5000)
            assertFalse(canceller.isAlive)
            assertFalse(finisher.isAlive)
            assertTrue(finished.get())
            assertEquals(1, interruptions.get())
        } finally {
            allowInterrupt.countDown()
            canceller.join(5000)
            finisher.join(5000)
        }
    }

    @Test
    fun completedTaskCancellationNeverInterruptsTheNextTaskOnTheSameWorker() {
        val interruptions = AtomicInteger()
        val worker = object : Thread() {
            override fun interrupt() {
                interruptions.incrementAndGet()
            }
        }
        val completed = AssetLoadTaskState()
        val next = AssetLoadTaskState()
        completed.started(worker)
        completed.finished()
        next.started(worker)

        completed.cancel(true)
        assertEquals(0, interruptions.get())

        next.cancel(true)
        assertEquals(1, interruptions.get())
        next.finished()
    }

    @Test
    fun queuedCancellationRemainsCanceledWhenItsRunnableStarts() {
        val state = AssetLoadTaskState()
        state.cancel(false)
        state.started()
        try {
            assertTrue(state.isCancelled)
        } finally {
            state.finished()
        }
    }

    private fun waitsOnMonitor(thread: Thread): Boolean {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < deadline) {
            if (thread.state == Thread.State.BLOCKED) return true
            if (thread.state == Thread.State.TERMINATED) return false
            Thread.yield()
        }
        return false
    }
}
