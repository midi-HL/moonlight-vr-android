package com.limelight.preferences

/** Keeps touch repetition separate from the View click dispatched after a short tap. */
internal class SeekBarStepButtonController(
    private val schedule: (Runnable, Long) -> Unit,
    private val unschedule: (Runnable) -> Unit,
    private val step: () -> Unit,
) {
    private var pressed = false
    private var repeated = false
    private val repeat = object : Runnable {
        override fun run() {
            if (!pressed) return
            repeated = true
            step()
            if (pressed) schedule(this, REPEAT_INTERVAL_MS)
        }
    }

    fun onTouchDown() {
        cancel()
        pressed = true
        schedule(repeat, INITIAL_DELAY_MS)
    }

    /** A repeated gesture consumes ACTION_UP so View does not add a trailing click. */
    fun onTouchUp(): Boolean {
        val consumeRelease = repeated
        cancel()
        return consumeRelease
    }

    fun onClick() {
        step()
    }

    fun cancel() {
        pressed = false
        repeated = false
        unschedule(repeat)
    }

    private companion object {
        const val INITIAL_DELAY_MS = 400L
        const val REPEAT_INTERVAL_MS = 80L
    }
}
