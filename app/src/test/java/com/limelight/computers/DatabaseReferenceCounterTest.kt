package com.limelight.computers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class DatabaseReferenceCounterTest {
    @Test
    fun finalReleaseWaitsForAnExistingWorkerAndZeroRemainsClosed() {
        val closeCount = AtomicInteger()
        val references = DatabaseReferenceCounter { closeCount.incrementAndGet() }
        assertTrue(references.acquire())
        references.release()
        assertEquals(0, closeCount.get())
        references.release()
        assertEquals(1, closeCount.get())
        assertFalse(references.acquire())
    }

    @Test(timeout = 15_000)
    fun ownerCloseRacingWorkerAcquisitionNeverClosesAResourceInUse() {
        val pool = Executors.newFixedThreadPool(2)
        try {
            repeat(1000) {
                val closed = AtomicBoolean()
                val closeCount = AtomicInteger()
                val references = DatabaseReferenceCounter {
                    closed.set(true)
                    closeCount.incrementAndGet()
                }
                val start = CyclicBarrier(3)
                val owner = pool.submit {
                    start.await(5, TimeUnit.SECONDS)
                    references.release()
                }
                val worker = pool.submit {
                    start.await(5, TimeUnit.SECONDS)
                    if (references.acquire()) {
                        try {
                            assertFalse("A successful acquisition must keep the database open", closed.get())
                        } finally {
                            references.release()
                        }
                    }
                }
                start.await(5, TimeUnit.SECONDS)
                owner.get(5, TimeUnit.SECONDS)
                worker.get(5, TimeUnit.SECONDS)
                assertTrue(closed.get())
                assertEquals(1, closeCount.get())
                assertFalse(references.acquire())
            }
        } finally {
            pool.shutdownNow()
        }
    }

    @Test(timeout = 10_000)
    fun workerReleasesTheLastReferenceAfterOwnerCloses() {
        val closed = AtomicBoolean()
        val references = DatabaseReferenceCounter { closed.set(true) }
        val acquired = CountDownLatch(1)
        val ownerReleased = CountDownLatch(1)
        val pool = Executors.newSingleThreadExecutor()
        try {
            val worker = pool.submit {
                assertTrue(references.acquire())
                acquired.countDown()
                assertTrue(ownerReleased.await(5, TimeUnit.SECONDS))
                assertFalse(closed.get())
                references.release()
            }
            assertTrue(acquired.await(5, TimeUnit.SECONDS))
            references.release()
            ownerReleased.countDown()
            worker.get(5, TimeUnit.SECONDS)
            assertTrue(closed.get())
            assertFalse(references.acquire())
        } finally {
            ownerReleased.countDown()
            pool.shutdownNow()
        }
    }
}
