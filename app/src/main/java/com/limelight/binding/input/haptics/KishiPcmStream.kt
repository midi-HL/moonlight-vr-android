package com.limelight.binding.input.haptics

import com.limelight.nvstream.Ds5HapticsPcmFrame

/** Submission state shared by the USB sink and deterministic transport regressions. */
internal class KishiPcmStream(private val encoder: KishiPcmEncoder = KishiPcmEncoder()) {
    private var sequence: Int? = null
    private var lastInputAt = 0L
    var ended = false
        private set

    fun reset() {
        sequence = null
        lastInputAt = 0L
        ended = false
        encoder.reset()
    }

    fun submit(frame: Ds5HapticsPcmFrame, now: Long, discardQueued: () -> Unit,
               emit: (ByteArray) -> Unit): Boolean {
        if (!encoder.accepts(frame)) return false
        val flags = frame.flags.toInt()
        val restart = flags and (Ds5HapticsPcmFrame.FLAG_STREAM_START.toInt() or
            Ds5HapticsPcmFrame.FLAG_DISCONTINUITY.toInt()) != 0
        if (!restart && sequence?.let { frame.sequenceNumber - it <= 0 } == true) return false
        if (restart || sequence?.let { frame.sequenceNumber != it + 1 } == true ||
            now - lastInputAt > 30) {
            discardQueued()
            encoder.reset()
        }
        sequence = frame.sequenceNumber
        lastInputAt = now
        ended = flags and Ds5HapticsPcmFrame.FLAG_STREAM_END.toInt() != 0
        encoder.encode(frame, emit)
        if (ended) encoder.finish(emit)
        return true
    }
}
