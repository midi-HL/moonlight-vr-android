package com.limelight.preferences

/** The diagnostic simulator displays one source at a time; deltas cannot inherit another device. */
internal class ControllerSimulatorButtonState {
    var source: String? = null
        private set
    var pressedFlags: Int = 0
        private set

    fun flagsForSource(incomingSource: String): Int =
        if (source == incomingSource) pressedFlags else 0

    /** Full USB snapshots and already source-isolated Android deltas share this commit point. */
    fun updateSnapshot(incomingSource: String, flags: Int): Boolean {
        val changed = source != incomingSource
        source = incomingSource
        pressedFlags = flags
        return changed
    }

    fun reset() {
        source = null
        pressedFlags = 0
    }
}
