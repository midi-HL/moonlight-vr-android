package com.limelight.binding.audio

/** Owns the renderer's pause flag and serializes track release with replacement. */
internal class AudioRendererResumeGate {
    @Volatile
    var isPaused = false
        private set

    @Synchronized
    fun pause(releaseTrack: () -> Unit) {
        isPaused = true
        releaseTrack()
    }

    @Synchronized
    fun resume(createTrack: () -> Boolean): Boolean {
        if (!isPaused) return false
        if (!createTrack()) return false
        isPaused = false
        return true
    }
}
