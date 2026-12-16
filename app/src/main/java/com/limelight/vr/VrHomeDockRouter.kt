package com.limelight.vr

/** Navigation state for the rebuilt non-streaming VR footer. */
internal class VrHomeDockRouter {
    enum class Action { FOCUS_CHANGED, CONSUMED, ACTIVATE_COMPUTERS, ACTIVATE_SETTINGS, BACK, RECENTER, EXIT }

    var focused: Boolean = false
        private set
    var selectedIndex: Int = 0
        private set
    private val ownedUps = mutableSetOf<Int>()

    fun onKey(keyCode: Int, action: Int, repeat: Boolean): Action? {
        if (action == VrKeys.ACTION_UP) {
            return if (ownedUps.remove(keyCode)) Action.CONSUMED else null
        }
        if (action != VrKeys.ACTION_DOWN) return null
        if (keyCode == VrKeys.BUTTON_Y) {
            if (repeat) return if (keyCode in ownedUps) Action.CONSUMED else null
            focused = !focused
            ownedUps.add(keyCode)
            return Action.FOCUS_CHANGED
        }
        if (!focused) return null
        when (keyCode) {
            VrKeys.DPAD_LEFT -> selectedIndex = (selectedIndex - 1).mod(ACTION_COUNT)
            VrKeys.DPAD_RIGHT -> selectedIndex = (selectedIndex + 1).mod(ACTION_COUNT)
            VrKeys.BUTTON_A, VrKeys.DPAD_CENTER, VrKeys.ENTER -> {
                if (repeat) return Action.CONSUMED
                ownedUps.add(keyCode)
                return when (selectedIndex) {
                    0 -> Action.ACTIVATE_COMPUTERS
                    1 -> Action.ACTIVATE_SETTINGS
                    2 -> Action.BACK
                    3 -> Action.RECENTER
                    else -> Action.EXIT
                }
            }
            VrKeys.DPAD_UP, VrKeys.BUTTON_B -> focused = false
            else -> {
                return null
            }
        }
        ownedUps.add(keyCode)
        return if (!focused) Action.FOCUS_CHANGED else Action.CONSUMED
    }

    fun reset() {
        resetFocus()
        ownedUps.clear()
    }

    fun resetFocus() {
        focused = false
        selectedIndex = 0
    }

    fun focus() {
        focused = true
    }

    private companion object { const val ACTION_COUNT = 5 }
}
