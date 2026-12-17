package com.limelight.vr

/**
 * Tracks the physical MENU + SHIFT shortcut independently of gamepad focus and
 * Activity key dispatch. MENU is reserved while VR is active so Android cannot
 * turn the press into its system application chooser.
 */
internal class VrMenuShiftShortcut {
    enum class Command { PASS_THROUGH, CONSUMED, ARM, CANCEL, TOGGLE_KEYBOARD }

    private val menuDevices = mutableSetOf<Int>()
    private val shifts = mutableMapOf<Int, MutableSet<Int>>()
    private val shiftDevices get() = shifts.keys
    private var armedDevice: Int? = null
    private var fired = false

    fun onKey(
        keyCode: Int,
        action: Int,
        deviceId: Int,
        isRepeat: Boolean,
        shiftMetaPressed: Boolean,
    ): Command {
        if (keyCode == VrKeys.MENU) {
            if (action == VrKeys.ACTION_DOWN) {
                if (isRepeat) return Command.CONSUMED
                menuDevices.add(deviceId)
                val chordActive = deviceId in shiftDevices || shiftMetaPressed
                if (shiftMetaPressed && !isRepeat) shifts.getOrPut(deviceId) { mutableSetOf() }
                return if (chordActive) arm(deviceId) else Command.CONSUMED
            }
            if (action == VrKeys.ACTION_UP) {
                val wasArmed = armedDevice == deviceId
                menuDevices.remove(deviceId)
                if (shifts[deviceId]?.isEmpty() == true) shifts.remove(deviceId)
                if (wasArmed) {
                    val shortPress = !fired
                    armedDevice = null
                    fired = false
                    return if (shortPress) Command.TOGGLE_KEYBOARD else Command.CANCEL
                }
                return Command.CONSUMED
            }
        }

        if (keyCode == VrKeys.SHIFT_LEFT || keyCode == VrKeys.SHIFT_RIGHT) {
            if (action == VrKeys.ACTION_DOWN && !isRepeat) {
                shifts.getOrPut(deviceId) { mutableSetOf() }.add(keyCode)
                if (deviceId in menuDevices) return arm(deviceId)
            } else if (action == VrKeys.ACTION_UP) {
                shifts[deviceId]?.remove(keyCode)
                if (shifts[deviceId]?.isEmpty() == true) shifts.remove(deviceId)
                if (armedDevice == deviceId && deviceId !in shiftDevices) {
                    val shortPress = !fired
                    armedDevice = null
                    fired = false
                    return if (shortPress) Command.TOGGLE_KEYBOARD else Command.CANCEL
                }
            }
        }
        return Command.PASS_THROUGH
    }

    fun onHoldElapsed(): Boolean {
        val device = armedDevice ?: return false
        if (fired || device !in menuDevices || device !in shiftDevices) return false
        fired = true
        return true
    }

    fun isArmed(): Boolean = armedDevice?.let { it in menuDevices && (it in shiftDevices) } == true

    fun ownsMenu(deviceId: Int) = deviceId in menuDevices

    fun isShiftHeld(deviceId: Int): Boolean = deviceId in shiftDevices

    /** Return true only if this device owns the pending timer. */
    fun disconnect(deviceId: Int): Boolean {
        menuDevices.remove(deviceId)
        shifts.remove(deviceId)
        if (armedDevice != deviceId) return false
        armedDevice = null
        fired = false
        return true
    }

    fun reset() {
        menuDevices.clear()
        shifts.clear()
        armedDevice = null
        fired = false
    }

    private fun arm(deviceId: Int): Command {
        if (armedDevice == deviceId && isArmed()) return Command.CONSUMED
        armedDevice = deviceId
        fired = false
        return Command.ARM
    }
}
