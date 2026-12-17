package com.limelight.vr

/** One focus owner throughout a stream menu session. Discard on dismissal or disconnection. */
internal class VrStreamTools {
    var dockAction = VrDockAction.KEYBOARD
        private set
    var tool = VrTool.DOCK
        private set
    var keyboard: VrKeyboard? = null
        private set

    fun openSettings() {
        keyboard = null
        dockAction = VrDockAction.SETTINGS
        tool = VrTool.SETTINGS
    }

    fun openKeyboard() {
        keyboard = VrKeyboard()
        dockAction = VrDockAction.KEYBOARD
        tool = VrTool.KEYBOARD
    }

    fun onKeyboardFaceButton(buttonCode: Int): Boolean =
        keyboard?.takeIf { tool == VrTool.KEYBOARD }?.onFaceButton(buttonCode) == true

    fun move(dx: Int, dy: Int) {
        when (tool) {
            VrTool.DOCK -> {
                val actions = VrDockAction.entries
                dockAction = actions[(dockAction.ordinal + dx + dy).mod(actions.size)]
            }
            VrTool.KEYBOARD -> keyboard?.move(dx, dy)
            VrTool.SETTINGS -> error("Settings have their own selection")
        }
    }

    /** True closes the whole panel, without a pass-through frame between tools. */
    fun confirm(type: (VrKeyboard.Stroke) -> Unit, recenter: () -> Unit): Boolean {
        val keys = keyboard
        if (keys != null) {
            if (keys.selected.code == VrKeyboard.CLOSE) return true
            keys.confirm()?.let(type)
            return false
        }
        check(tool == VrTool.DOCK)
        when (dockAction) {
            VrDockAction.RESUME -> return true
            VrDockAction.RECENTER -> {
                recenter()
                return true
            }
            VrDockAction.KEYBOARD -> {
                openKeyboard()
            }
            VrDockAction.SETTINGS -> tool = VrTool.SETTINGS
        }
        return false
    }
}

/** Describe the calibrated input a host would see, independently of the menu's repeat threshold. */
internal enum class VrAxisPosition {
    NEUTRAL, DRIFT, ACTIVE;

    companion object {
        fun of(
            leftX: Float, leftY: Float, rightX: Float, rightY: Float,
            leftTrigger: Float, rightTrigger: Float,
            leftRadius: Float, rightRadius: Float, triggerDeadzone: Float,
            hatX: Float = 0f, hatY: Float = 0f,
        ): VrAxisPosition {
            if (kotlin.math.abs(hatX) > .5f || kotlin.math.abs(hatY) > .5f ||
                leftTrigger > triggerDeadzone || rightTrigger > triggerDeadzone) return ACTIVE
            val left = leftX.toDouble() * leftX + leftY.toDouble() * leftY
            val right = rightX.toDouble() * rightX + rightY.toDouble() * rightY
            if (left <= leftRadius.toDouble() * leftRadius && right <= rightRadius.toDouble() * rightRadius) {
                return NEUTRAL
            }
            // A zero deadzone can leave a controller reporting tiny offsets forever.
            return if (maxOf(left, right) <= 0.04 * 0.04) DRIFT else ACTIVE
        }
    }
}

internal class VrAxisRelease {
    private var driftSince: Long? = null

    // Edge-only devices can go silent at a small offset. Their next fresh push must work.
    fun settled(timeMs: Long) = driftSince?.let { timeMs - it >= 250L } == true
    fun reset() { driftSince = null }

    fun centered(position: VrAxisPosition, timeMs: Long): Boolean {
        if (position != VrAxisPosition.DRIFT) {
            driftSince = null
            return position == VrAxisPosition.NEUTRAL
        }
        if (driftSince == null) driftSince = timeMs
        return settled(timeMs)
    }
}

/** Consume the return to center as well as the tail, scoped to the pad that navigated. */
internal class VrAxisOwnership {
    private val held = mutableMapOf<Int, VrAxisRelease>()

    fun owns(deviceId: Int) = deviceId in held

    fun consumeTail(deviceId: Int, position: VrAxisPosition, capturing: Boolean, timeMs: Long): Boolean {
        val release = held[deviceId] ?: run {
            if (!capturing || position != VrAxisPosition.ACTIVE) return false
            VrAxisRelease().also { held[deviceId] = it }
        }
        if (!capturing && release.settled(timeMs) && position == VrAxisPosition.ACTIVE) {
            held.remove(deviceId)
            return false
        }
        if (release.centered(position, timeMs)) held.remove(deviceId)
        return !capturing
    }

    fun forget(deviceId: Int) { held.remove(deviceId) }
    fun clear() = held.clear()
}
