package com.limelight.vr

/** Keeps a BACK release with the destination that received its initial press. */
internal class VrBackKeyOwnership {
    enum class Result { PassThrough, Consumed, InvokeBack, Select }

    private data class Press(val downTime: Long, val owner: Result, val initialDownSeen: Boolean)

    private val presses = HashMap<Int, Press>()

    fun onKey(
        action: Int,
        deviceId: Int,
        downTime: Long,
        isRepeat: Boolean,
        isCanceled: Boolean,
        vrEnabled: Boolean,
        backOwnedByHost: Boolean,
        panelOpen: Boolean,
        startHeldOnDevice: Boolean = false,
        mouseOrSystemBack: Boolean = false,
    ): Result {
        return when (action) {
            VrKeys.ACTION_DOWN -> {
                // Repeats and duplicate deliveries of the same DOWN retain its owner. A new
                // physical press replaces stale state if the previous UP was lost elsewhere.
                val previous = presses[deviceId]
                if (previous != null && previous.downTime != downTime && (isRepeat || downTime < previous.downTime)) {
                    return Result.Consumed
                }
                if (previous != null && previous.downTime == downTime) return previous.owner

                val owner = when {
                    !vrEnabled -> Result.PassThrough
                    panelOpen -> Result.Consumed
                    !isRepeat && !isCanceled && !mouseOrSystemBack && startHeldOnDevice -> Result.Select
                    backOwnedByHost -> Result.PassThrough
                    else -> Result.Consumed
                }
                presses[deviceId] = Press(downTime, owner, !isRepeat && !isCanceled)
                owner
            }
            VrKeys.ACTION_UP -> {
                val press = presses[deviceId]
                // An older release must not erase a newer physical press. A release from
                // an unseen later press retires stale ownership, without invoking Back.
                if (press != null && downTime >= press.downTime) presses.remove(deviceId)
                when {
                    press == null -> if (vrEnabled && (!backOwnedByHost || panelOpen)) {
                        Result.Consumed
                    } else Result.PassThrough
                    press.downTime != downTime -> Result.Consumed
                    press.owner != Result.Consumed -> press.owner
                    vrEnabled && press.initialDownSeen && !isCanceled -> Result.InvokeBack
                    else -> Result.Consumed
                }
            }
            else -> Result.PassThrough
        }
    }

    fun clear() = presses.clear()
}
