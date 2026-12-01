package com.limelight.binding.input.touch

/** Owns delayed mouse releases; an old callback can never consume a newer release. */
internal class PendingButtonReleaseRegistry(
    private val post: (Runnable) -> Unit,
    private val remove: (Runnable) -> Unit,
    private val release: (Byte) -> Unit
) {
    private val pending = LinkedHashMap<Byte, Runnable>()

    fun schedule(button: Byte) {
        cancel(button)
        lateinit var callback: Runnable
        callback = Runnable {
            if (pending[button] === callback) {
                pending.remove(button)
                release(button)
            }
        }
        pending[button] = callback
        post(callback)
    }

    fun cancel(button: Byte) {
        pending.remove(button)?.let(remove)
    }

    /** Finish the old press before a new gesture can send a new button-down. */
    fun drain() {
        val old = pending.toMap()
        pending.clear()
        old.forEach { (button, callback) ->
            remove(callback)
            release(button)
        }
    }
}
