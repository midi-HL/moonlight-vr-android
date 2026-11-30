package com.limelight.binding.input.driver

/** All waiters observe completion of the same transport teardown. */
internal class ControllerStopLifecycle {
    private var started = false
    private var completed = false
    private var completionFailure: Throwable? = null
    private val callbacks = mutableListOf<(Throwable?) -> Unit>()

    fun stop(onStopped: (Throwable?) -> Unit, teardown: () -> Unit) {
        var immediate = false
        val runTeardown = synchronized(this) {
            if (completed) {
                immediate = true
                false
            } else {
                callbacks += onStopped
                if (started) false else {
                    started = true
                    true
                }
            }
        }
        if (immediate) {
            onStopped(completionFailure)
        } else if (runTeardown) {
            var failure: Throwable? = null
            try {
                teardown()
            } catch (error: Throwable) {
                failure = error
            } finally {
                val waiting = synchronized(this) {
                    completionFailure = failure
                    completed = true
                    callbacks.toList().also { callbacks.clear() }
                }
                waiting.forEach { callback -> runCatching { callback(failure) } }
            }
        }
    }
}
