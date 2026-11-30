package com.limelight.utils

/** Removes lowest-priority dynamic entries until there is room for one new shortcut. */
internal object DynamicShortcutReaper {
    fun <T> reap(
        shortcuts: List<T>,
        maximum: Int,
        rank: (T) -> Int,
        remove: (T) -> Unit,
    ) {
        val remaining = shortcuts.toMutableList()
        while (remaining.isNotEmpty() && remaining.size >= maximum) {
            val candidate = remaining.maxByOrNull(rank) ?: break
            remove(candidate)
            // ShortcutManager mutates its own state, not the snapshot returned to this caller.
            remaining.remove(candidate)
        }
    }
}
