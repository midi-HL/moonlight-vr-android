package com.limelight.binding.input.advance_setting

/** Pair a confirmation release with the target that received its physical press. */
internal class KeyActivationOwnership<T : Any> {
    private data class Press<T>(val downTime: Long, val target: T)
    private val presses = mutableMapOf<Pair<Int, Int>, Press<T>>()

    fun down(deviceId: Int, keyCode: Int, downTime: Long, target: T, repeatCount: Int) {
        if (repeatCount == 0) presses[deviceId to keyCode] = Press(downTime, target)
    }

    fun up(deviceId: Int, keyCode: Int, downTime: Long, target: T, canceled: Boolean): Boolean {
        val key = deviceId to keyCode
        val press = presses[key] ?: return false
        if (downTime < press.downTime) return false
        presses.remove(key)
        return !canceled && downTime == press.downTime && press.target === target
    }

    fun clear() = presses.clear()
}
