package com.limelight.vr

/** The same grid describes the drawn page, page boundaries and the controller cursor. */
internal class VrPageNavigation {
    private val selections = mutableMapOf<String, String>()
    fun selected(page: String, keys: List<String>, initial: Int = 0): Int =
        selections[page]?.let { keys.indexOf(it) }?.takeIf { it >= 0 } ?: initial.coerceIn(0, keys.lastIndex.coerceAtLeast(0))

    /** Select a deterministic key after changing a page's layout or layer. */
    fun selectFirst(page: String, keys: List<String>) {
        keys.firstOrNull()?.let { selections[page] = it }
    }

    fun move(page: String, keys: List<String>, columns: Int, capacity: Int, key: Int, initial: Int = 0): Int {
        if (keys.isEmpty()) return 0
        val current = selected(page, keys, initial)
        val target = when (key) {
            VrKeys.DPAD_UP -> if (current < columns) current else current - columns
            VrKeys.DPAD_DOWN -> if ((current / columns + 1) * columns >= keys.size) current else current + columns
            VrKeys.DPAD_LEFT -> current - 1
            VrKeys.DPAD_RIGHT -> current + 1
            VrKeys.BUTTON_L1 -> current - capacity
            VrKeys.BUTTON_R1 -> current + capacity
            else -> current
        }.coerceIn(keys.indices)
        selections[page] = keys[target]
        return target
    }
}
