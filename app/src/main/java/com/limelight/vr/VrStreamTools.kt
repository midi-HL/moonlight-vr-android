package com.limelight.vr

/** One focus owner throughout a stream menu session. Discard on dismissal or disconnection. */
internal class VrStreamTools {
    var dockAction = VrDockAction.KEYBOARD
        private set
    var tool = VrTool.DOCK
        private set
    var keyboard: VrKeyboard? = null
        private set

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
                keyboard = VrKeyboard()
                tool = VrTool.KEYBOARD
            }
            VrDockAction.SETTINGS -> tool = VrTool.SETTINGS
        }
        return false
    }
}

/** A partially released Android stick must not become the first host input after closing. */
internal class VrAxisOwnership {
    private val held = HashSet<Int>()

    fun consumeTail(deviceId: Int, active: Boolean, capturing: Boolean): Boolean {
        val owned = deviceId in held
        if (!active) held.remove(deviceId) else if (capturing) held.add(deviceId)
        return !capturing && owned
    }

    fun clear() = held.clear()
}
