package com.limelight.gamemenu

import android.view.KeyEvent
import com.limelight.ui.UiDismissKeyHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameMenuNameEditStateTest {
    @Test
    fun firstControllerDismissLeavesNameEditingAndTheNextDismissClosesTheChild() {
        for (key in listOf(KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE)) {
            var leftEditing = 0
            var canceled = 0
            val state = GameMenuNameEditState { leftEditing++ }
            state.begin()
            fun dispatch(action: Int): Boolean = state.handleDismissKey(action, key) ||
                UiDismissKeyHandler.handle(action, key, { canceled++ })

            assertTrue(dispatch(KeyEvent.ACTION_DOWN))
            assertTrue(state.editing)
            assertTrue(dispatch(KeyEvent.ACTION_UP))
            assertFalse(state.editing)
            assertEquals(1, leftEditing)
            assertEquals(0, canceled)

            assertTrue(dispatch(KeyEvent.ACTION_DOWN))
            assertTrue(dispatch(KeyEvent.ACTION_UP))
            assertEquals(1, leftEditing)
            assertEquals(1, canceled)
        }
    }

    @Test
    fun nonDismissKeysRemainAvailableAndFocusLossEndsEditingOnce() {
        var leftEditing = 0
        val state = GameMenuNameEditState { leftEditing++ }
        state.begin()

        assertFalse(state.handleDismissKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A))
        assertTrue(state.editing)
        state.end()
        state.end()
        assertEquals(1, leftEditing)
    }
}
