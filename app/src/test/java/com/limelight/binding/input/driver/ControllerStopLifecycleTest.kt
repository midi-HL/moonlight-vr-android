package com.limelight.binding.input.driver

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.*
import org.junit.Test

class ControllerStopLifecycleTest {
    @Test fun repeatedStopWaitsForTheFirstTransportClose() {
        val lifecycle = ControllerStopLifecycle()
        val entered = CountDownLatch(1)
        val allowClose = CountDownLatch(1)
        val callbacks = AtomicInteger()
        val teardownCalls = AtomicInteger()
        val failures = CopyOnWriteArrayList<Throwable>()
        val unexpectedTeardowns = AtomicInteger()
        fun stopped(error: Throwable?) {
            if (error != null) failures.add(error)
            callbacks.incrementAndGet()
        }
        val worker = Thread {
            lifecycle.stop(::stopped) {
                teardownCalls.incrementAndGet()
                entered.countDown()
                check(allowClose.await(2, TimeUnit.SECONDS)) { "close gate timed out" }
            }
        }
        try {
            worker.start()
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            lifecycle.stop(::stopped) { unexpectedTeardowns.incrementAndGet() }
            assertEquals(0, callbacks.get())
            allowClose.countDown()
            worker.join(2000)
            assertFalse(worker.isAlive)
            assertEquals(1, teardownCalls.get())
            assertEquals(2, callbacks.get())
            lifecycle.stop(::stopped) { unexpectedTeardowns.incrementAndGet() }
            assertEquals(3, callbacks.get())
            assertTrue(failures.isEmpty())
            assertEquals(0, unexpectedTeardowns.get())
        } finally {
            allowClose.countDown()
            worker.join(2000)
        }
    }

    @Test fun everyWaiterReceivesTheSameFinalFailureIncludingLateWaiters() {
        val lifecycle = ControllerStopLifecycle()
        val failure = IllegalStateException("close failed")
        val received = mutableListOf<Throwable?>()
        lifecycle.stop(received::add) {
            lifecycle.stop(received::add) { fail("Reentrant teardown") }
            throw failure
        }
        lifecycle.stop(received::add) { fail("Late teardown") }
        assertEquals(3, received.size)
        assertTrue(received.all { it === failure })
    }
}
