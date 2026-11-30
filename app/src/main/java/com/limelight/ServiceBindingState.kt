package com.limelight

/** Tracks Context's service registration independently from connection/Binder availability. */
internal class ServiceBindingState {
    private var needsUnbind = false

    fun bind(bindCall: () -> Boolean): Boolean {
        val connected = bindCall()
        // Context keeps the ServiceConnection registration even when bindService returns false.
        // A normally returned call must be paired with unbindService, not just successful binds.
        needsUnbind = true
        return connected
    }

    /** Consume a completed bind call exactly once, including one whose Binder never arrived. */
    fun consumeForUnbind(): Boolean {
        if (!needsUnbind) return false
        needsUnbind = false
        return true
    }
}
