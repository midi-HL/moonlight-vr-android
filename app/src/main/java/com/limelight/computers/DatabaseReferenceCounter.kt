package com.limelight.computers

import java.util.concurrent.atomic.AtomicInteger

/** A terminal zero count cannot be resurrected by a worker racing the owner's release. */
internal class DatabaseReferenceCounter(private val close: () -> Unit) {
    private val count = AtomicInteger(1)

    fun acquire(): Boolean {
        while (true) {
            val current = count.get()
            if (current == 0) return false
            if (count.compareAndSet(current, current + 1)) return true
        }
    }

    fun release() {
        if (count.decrementAndGet() == 0) close()
    }
}
