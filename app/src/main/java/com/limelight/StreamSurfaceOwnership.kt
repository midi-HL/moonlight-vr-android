package com.limelight

import java.util.Collections
import java.util.IdentityHashMap

/** Surface callbacks can arrive after an output has been retired. Uses holder identity. */
internal class StreamSurfaceOwnership<T : Any> {
    private val created = Collections.newSetFromMap(IdentityHashMap<T, Boolean>())
    var selected: T? = null
        private set

    fun select(holder: T): Boolean {
        val changed = selected !== holder
        selected = holder
        return changed
    }

    fun isCreated(holder: T): Boolean = created.contains(holder)

    fun onCreated(holder: T): Boolean {
        created.add(holder)
        return selected === holder
    }

    fun acceptsChange(holder: T): Boolean = selected === holder && created.contains(holder)

    fun onDestroyed(holder: T): Boolean {
        val wasCreated = created.remove(holder)
        return wasCreated && selected === holder
    }
}
