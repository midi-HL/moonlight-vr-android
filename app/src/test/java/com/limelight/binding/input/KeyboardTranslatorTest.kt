package com.limelight.binding.input

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardTranslatorTest {
    @Test
    fun numericKeypadEnterUsesWindowsReturnCode() {
        assertEquals(0x0d, keyboardTranslatorEnterCode(KeyEvent.KEYCODE_NUMPAD_ENTER))
    }

    @Test
    fun mainAndNumericEnterShareTheSameProtocolCode() {
        assertEquals(
            keyboardTranslatorEnterCode(KeyEvent.KEYCODE_ENTER),
            keyboardTranslatorEnterCode(KeyEvent.KEYCODE_NUMPAD_ENTER)
        )
    }
}
