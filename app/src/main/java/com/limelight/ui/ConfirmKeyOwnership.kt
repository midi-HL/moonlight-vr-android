package com.limelight.ui

/** Ensures a Compose confirmation is completed by the same physical press that started it. */
internal class ConfirmKeyOwnership {
    private data class Press(val downTime: Long)
    private val presses = mutableMapOf<Pair<Int, Int>, Press>()

    fun down(deviceId: Int, keyCode: Int, downTime: Long, repeatCount: Int) {
        if (repeatCount == 0) {
            presses[deviceId to keyCode] = Press(downTime)
        }
    }

    fun up(deviceId: Int, keyCode: Int, downTime: Long, canceled: Boolean): Boolean {
        val key = deviceId to keyCode
        val press = presses[key] ?: return false
        if (downTime < press.downTime) return false
        presses.remove(key)
        return !canceled && downTime == press.downTime
    }

    fun cancel(deviceId: Int, keyCode: Int) {
        presses.remove(deviceId to keyCode)
    }

    fun clear() {
        presses.clear()
    }
}
