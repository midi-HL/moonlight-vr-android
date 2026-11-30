package com.limelight.grid.assets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class ExecutorQueueDrainTest {
    @Test
    fun discardingQueuedUiTasksMarksTheirOwnersCanceled() {
        val executor = ThreadPoolExecutor(1, 1, 1, TimeUnit.SECONDS, LinkedBlockingQueue())
        val queued = mutableListOf<CancellableTask>()
        repeat(3) { queued += CancellableTask() }
        queued.forEach { executor.queue.add(it) }

        try {
            drainQueuedTasks(executor) { (it as CancellableTask).cancel() }

            assertTrue(executor.queue.isEmpty())
            assertEquals(3, queued.count { it.cancelled })
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun temporaryQueueCancellationLeavesExecutorReusable() {
        val executor = ThreadPoolExecutor(1, 1, 1, TimeUnit.SECONDS, LinkedBlockingQueue())
        val discarded = CancellableTask()
        executor.queue.add(discarded)
        val completed = CountDownLatch(1)
        try {
            drainQueuedTasks(executor) { (it as CancellableTask).cancel() }
            executor.execute { completed.countDown() }

            assertTrue(discarded.cancelled)
            assertTrue(completed.await(5, TimeUnit.SECONDS))
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun terminalDisposalInterruptsAllRunningLanesAndRetiresQueuedWork() {
        val executors = List(3) {
            ThreadPoolExecutor(1, 1, 1, TimeUnit.SECONDS, LinkedBlockingQueue())
        }
        val started = CountDownLatch(executors.size)
        val stopped = CountDownLatch(executors.size)
        val pending = executors.map { CancellableTask() }
        try {
            executors.forEachIndexed { index, executor ->
                executor.execute {
                    started.countDown()
                    try {
                        CountDownLatch(1).await()
                    } catch (_: InterruptedException) {
                        // shutdownNow must reach each running worker.
                    } finally {
                        stopped.countDown()
                    }
                }
                executor.execute(pending[index])
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))

            shutdownAssetExecutors(executors) { (it as CancellableTask).cancel() }

            assertTrue(stopped.await(5, TimeUnit.SECONDS))
            assertTrue(executors.all { it.isShutdown })
            assertTrue(pending.all { it.cancelled })
        } finally {
            executors.forEach { it.shutdownNow() }
        }
    }

    private class CancellableTask : Runnable {
        var cancelled = false
            private set

        fun cancel() {
            cancelled = true
        }

        override fun run() = Unit
    }
}
