package com.limelight.binding.video

import kotlin.concurrent.withLock

/** A paused decoder must retire every old worker before a replacement is started. */
internal object DecoderThreadShutdown {
    /** Wake the native input consumer without interrupting its reusable thread. */
    fun wakeInputWaiter(queue: java.util.concurrent.BlockingQueue<Int>?) {
        // Buffer indices are non-negative. If the queue is full, the consumer
        // already has an available item and will observe stopping without waiting.
        queue?.offer(-1)
    }

    fun awaitTermination(thread: Thread?, timeoutMs: Long = 0L): Boolean {
        if (thread == null) return true
        if (thread === Thread.currentThread()) return false
        val deadline = if (timeoutMs > 0L) System.nanoTime() + timeoutMs * 1_000_000L else 0L
        var interrupted = false
        try {
            while (thread.isAlive) {
                try {
                    if (deadline == 0L) {
                        thread.join()
                    } else {
                        val remainingNs = deadline - System.nanoTime()
                        if (remainingNs <= 0L) return false
                        thread.join(remainingNs / 1_000_000L, (remainingNs % 1_000_000L).toInt())
                    }
                } catch (_: InterruptedException) {
                    // Releasing the codec while a worker still uses it is not a
                    // valid interrupted exit. Finish draining, then restore the flag.
                    interrupted = true
                }
            }
        } finally {
            if (interrupted) Thread.currentThread().interrupt()
        }
        return true
    }
}

/** Prevents pause/cleanup from releasing a codec while an input callback owns it. */
internal class DecoderSubmissionGate {
    private val lock = java.util.concurrent.locks.ReentrantLock()
    private val lockCondition = lock.newCondition()
    private var accepting = true
    private var inFlight = 0
    private val pendingDrainActions = mutableListOf<() -> Unit>()

    val inFlightSubmissions: Int
        get() = lock.withLock { inFlight }

    fun beginSubmission(): Boolean = lock.withLock {
        if (!accepting) return false
        inFlight++
        true
    }

    fun endSubmission() {
        lock.withLock {
            check(inFlight > 0)
            inFlight--
            if (inFlight == 0) {
                // Complete pending release before either a waiter or resume()
                // can observe a drained decoder. Release may reenter this lock.
                val actions = pendingDrainActions.toList()
                pendingDrainActions.clear()
                actions.forEach { it() }
                lockCondition.signalAll()
            }
        }
    }

    fun whenDrained(action: () -> Unit) {
        lock.withLock {
            if (inFlight == 0) action() else pendingDrainActions += action
        }
    }

    fun closeAdmission() = lock.withLock { accepting = false }

    fun <T> withLock(action: () -> T): T = lock.withLock(action)

    fun stopAccepting(timeoutMs: Long = 0L): Boolean = lock.withLock {
        accepting = false
        val deadline = if (timeoutMs > 0L) System.nanoTime() + timeoutMs * 1_000_000L else 0L
        while (inFlight > 0) {
            if (deadline == 0L) {
                lockCondition.awaitUninterruptibly()
            } else {
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0L) return false
                try {
                    lockCondition.awaitNanos(remaining)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return false
                }
            }
        }
        true
    }

    fun resume() = lock.withLock {
        check(inFlight == 0) { "Cannot resume while an old decoder submission is active" }
        accepting = true
    }

}
