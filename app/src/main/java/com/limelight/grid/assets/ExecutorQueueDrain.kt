package com.limelight.grid.assets

import java.util.concurrent.ThreadPoolExecutor

/** Removes queued work while allowing callers to update state held by discarded tasks. */
internal fun drainQueuedTasks(executor: ThreadPoolExecutor, onDiscard: (Runnable) -> Unit = {}) {
    while (true) {
        val task = executor.queue.poll() ?: return
        onDiscard(task)
    }
}

/** Interrupt running work and invalidate queued work when an owner is permanently retired. */
internal fun shutdownAssetExecutors(
    executors: List<ThreadPoolExecutor>,
    onDiscard: (Runnable) -> Unit = {}
) {
    executors.forEach { executor -> executor.shutdownNow().forEach(onDiscard) }
}
