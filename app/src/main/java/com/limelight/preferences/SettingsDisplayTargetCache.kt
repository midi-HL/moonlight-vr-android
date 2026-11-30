package com.limelight.preferences

/** Re-resolves live output selection while retaining expensive capabilities for the same display. */
internal class SettingsDisplayTargetCache<D : Any, L : Any>(
    private val resolve: () -> D,
    private val identity: (D) -> Int,
    private val collectLimits: (D) -> L,
) {
    private var cachedId: Int? = null
    private var cachedLimits: L? = null

    fun target(): D = resolve()

    fun clear() {
        cachedId = null
        cachedLimits = null
    }

    fun limits(): L {
        val display = target()
        val id = identity(display)
        val existing = cachedLimits
        if (cachedId == id && existing != null) return existing
        // Publish the identity only after capability collection succeeds.
        val limits = collectLimits(display)
        cachedId = id
        cachedLimits = limits
        return limits
    }
}
