package com.limelight.unlock

/** Main-thread ownership of a single biometric prompt and its pending plaintext cleanup. */
internal class HostUnlockPromptOwnership {
    internal class Prompt(internal var onCancel: (() -> Unit)?)
    private var active: Prompt? = null
    var isClosed = false
        private set

    fun begin(onCancel: () -> Unit): Prompt? {
        if (isClosed) {
            onCancel()
            return null
        }
        cancel()
        return Prompt(onCancel).also { active = it }
    }

    fun complete(prompt: Prompt): Boolean {
        if (active !== prompt) return false
        active = null
        prompt.onCancel = null
        return true
    }

    fun cancel(prompt: Prompt): Boolean {
        if (active !== prompt) return false
        active = null
        val cleanup = prompt.onCancel
        prompt.onCancel = null
        cleanup?.invoke()
        return true
    }

    fun cancel() {
        active?.let(::cancel)
    }

    fun close() {
        isClosed = true
        cancel()
    }
}
