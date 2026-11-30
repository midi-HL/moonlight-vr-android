package com.limelight.grid.assets

/** Keeps cancellation and worker ownership atomic across executor thread reuse. */
internal class AssetLoadTaskState {
    private val monitor = Any()

    @Volatile
    var isCancelled = false
        private set

    private var runningThread: Thread? = null

    fun started(thread: Thread = Thread.currentThread()) {
        synchronized(monitor) {
            runningThread = thread
        }
    }

    fun finished() {
        synchronized(monitor) {
            runningThread = null
        }
    }

    fun cancel(mayInterruptIfRunning: Boolean) {
        synchronized(monitor) {
            isCancelled = true
            // Keep the interrupt inside the ownership lock. Otherwise finished() could
            // return and the executor could reuse a locally captured Thread first.
            if (mayInterruptIfRunning) runningThread?.interrupt()
        }
    }
}
