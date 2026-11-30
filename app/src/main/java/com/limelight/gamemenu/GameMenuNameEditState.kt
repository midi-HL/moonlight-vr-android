package com.limelight.gamemenu

import com.limelight.ui.UiDismissKeyHandler

/** Shared by native Window events and raw-controller menu delivery. */
internal class GameMenuNameEditState(private val onLeaveEditing: () -> Unit) {
    var editing = false
        private set

    fun begin() {
        editing = true
    }

    fun end() {
        if (!editing) return
        editing = false
        onLeaveEditing()
    }

    fun handleDismissKey(action: Int, keyCode: Int): Boolean =
        editing && UiDismissKeyHandler.handle(action, keyCode, ::end)
}
