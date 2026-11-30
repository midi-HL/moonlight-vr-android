package com.limelight.nvstream.input

/** Commits deduplication only after successful delivery and retires superseded uploads. */
internal class ClipboardDispatchState {
    class Attempt internal constructor(val fingerprint: Long)

    private var lastDispatchedFingerprint: Long? = null
    private var pending: Attempt? = null

    @Synchronized
    fun begin(fingerprint: Long): Attempt? {
        if (pending?.fingerprint == fingerprint ||
            (pending == null && lastDispatchedFingerprint == fingerprint)) return null
        return Attempt(fingerprint).also { pending = it }
    }

    @Synchronized
    fun isCurrent(attempt: Attempt): Boolean = pending === attempt

    /** The short native send and commit share the lock with new clipboard observations. */
    @Synchronized
    fun dispatchIfCurrent(attempt: Attempt, send: () -> Boolean): Boolean {
        if (pending !== attempt) return false
        try {
            val success = send()
            if (success && pending === attempt) lastDispatchedFingerprint = attempt.fingerprint
            return success
        } finally {
            if (pending === attempt) pending = null
        }
    }

    @Synchronized
    fun failed(attempt: Attempt) {
        if (pending === attempt) pending = null
    }

    @Synchronized
    fun clear() {
        pending = null
        lastDispatchedFingerprint = null
    }
}
