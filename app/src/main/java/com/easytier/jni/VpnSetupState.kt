package com.easytier.jni

/** Own each setup thread and interface independently, including a late establish() result. */
internal class VpnSetupState<T>(private val close: (T) -> Unit) {
    class Attempt<T> internal constructor() {
        internal var worker: Thread? = null
        internal var resource: T? = null
        internal var retired = false
    }

    private val lock = Any()
    private var current: Attempt<T>? = null

    fun begin(): Attempt<T> {
        val next = Attempt<T>()
        val previous = synchronized(lock) { current.also { current = next } }
        previous?.let(::finish)
        return next
    }

    fun attachWorker(attempt: Attempt<T>, worker: Thread): Boolean = synchronized(lock) {
        if (current !== attempt || attempt.retired) return@synchronized false
        attempt.worker = worker
        true
    }

    fun isCurrent(attempt: Attempt<T>): Boolean = synchronized(lock) {
        current === attempt && !attempt.retired
    }

    /** Publishing and native attachment cannot interleave with retiring this attempt. */
    fun publish(attempt: Attempt<T>, resource: T, attach: (T) -> Unit): Boolean {
        synchronized(lock) {
            if (current === attempt && !attempt.retired) {
                attempt.resource = resource
                attach(resource)
                return true
            }
        }
        close(resource)
        return false
    }

    /** Retire only this attempt; an old worker's finally never tears down its replacement. */
    fun finish(attempt: Attempt<T>): Boolean {
        val worker: Thread?
        val resource: T?
        val wasCurrent: Boolean
        synchronized(lock) {
            wasCurrent = current === attempt
            if (wasCurrent) current = null
            if (attempt.retired) return wasCurrent
            attempt.retired = true
            worker = attempt.worker
            resource = attempt.resource
            attempt.worker = null
            attempt.resource = null
        }
        worker?.interrupt()
        resource?.let(close)
        return wasCurrent
    }

    fun stop() {
        val attempt = synchronized(lock) { current } ?: return
        finish(attempt)
    }
}
