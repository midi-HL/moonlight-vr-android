package com.easytier.jni

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class VpnSetupStateTest {
    @Test(timeout = 10_000)
    fun stopBeforeEstablishReturnsClosesTheLateInterfaceWithoutAttachingIt() {
        val closed = Collections.synchronizedList(mutableListOf<String>())
        val attached = Collections.synchronizedList(mutableListOf<String>())
        val state = VpnSetupState<String> { closed += it }
        val attempt = state.begin()
        val establishing = CountDownLatch(1)
        val established = CountDownLatch(1)
        val pool = Executors.newSingleThreadExecutor()
        try {
            val worker = pool.submit {
                establishing.countDown()
                assertTrue(established.await(5, TimeUnit.SECONDS))
                assertFalse(state.publish(attempt, "late-interface") { attached += it })
            }
            assertTrue(establishing.await(5, TimeUnit.SECONDS))
            state.stop()
            established.countDown()
            worker.get(5, TimeUnit.SECONDS)
            assertEquals(listOf("late-interface"), closed)
            assertTrue(attached.isEmpty())
        } finally {
            established.countDown()
            pool.shutdownNow()
        }
    }

    @Test
    fun replacedWorkerCompletionCannotCloseOrInterruptItsReplacement() {
        val closed = mutableListOf<String>()
        val state = VpnSetupState<String> { closed += it }
        val old = state.begin()
        assertTrue(state.publish(old, "old-interface") {})
        val current = state.begin()
        val currentWorker = Thread()
        assertTrue(state.attachWorker(current, currentWorker))
        assertTrue(state.publish(current, "new-interface") {})

        assertFalse(state.finish(old))
        assertTrue(state.isCurrent(current))
        assertFalse(currentWorker.isInterrupted)
        assertEquals(listOf("old-interface"), closed)
        state.stop()
        assertEquals(listOf("old-interface", "new-interface"), closed)
    }

    @Test
    fun olderEstablishResultCannotOverwriteAnAlreadyPublishedReplacement() {
        val closed = mutableListOf<String>()
        val attached = mutableListOf<String>()
        val state = VpnSetupState<String> { closed += it }
        val old = state.begin()
        val current = state.begin()
        assertTrue(state.publish(current, "new-interface") { attached += it })

        assertFalse(state.publish(old, "old-interface") { attached += it })
        assertEquals(listOf("new-interface"), attached)
        assertEquals(listOf("old-interface"), closed)
        assertTrue(state.isCurrent(current))
        state.stop()
    }

    @Test
    fun stopIsIdempotentAndPreventsWorkerAttachmentBeforeStartup() {
        val closed = mutableListOf<String>()
        val state = VpnSetupState<String> { closed += it }
        val attempt = state.begin()
        assertTrue(state.publish(attempt, "interface") {})
        state.stop()
        state.stop()
        assertFalse(state.attachWorker(attempt, Thread()))
        assertFalse(state.finish(attempt))
        assertEquals(listOf("interface"), closed)
    }
}
