package com.limelight

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UsbPanelConfirmationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val first = FocusRequester()
    private val second = FocusRequester()
    private var firstClicks = 0
    private var secondClicks = 0

    private fun showControls() {
        lateinit var inputMode: InputModeManager
        compose.setContent {
            inputMode = LocalInputModeManager.current
            Column {
                Box(Modifier.size(60.dp).testTag("first").focusRequester(first)
                    .usbPanelConfirmKey { firstClicks++ }.focusable())
                Box(Modifier.size(60.dp).testTag("second").focusRequester(second)
                    .usbPanelConfirmKey { secondClicks++ }.focusable())
            }
        }
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard); first.requestFocus() }
        compose.onNodeWithTag("first").assertIsFocused()
    }

    private fun dispatch(action: Int, downTime: Long, canceled: Boolean = false) {
        compose.runOnIdle {
            compose.activity.dispatchKeyEvent(KeyEvent(downTime, SystemClock.uptimeMillis(), action,
                KeyEvent.KEYCODE_BUTTON_A, 0, 0, 1, 0,
                if (canceled) KeyEvent.FLAG_CANCELED else 0, InputDevice.SOURCE_GAMEPAD))
        }
    }

    @Test fun heldConfirmCannotActivateAnotherFocusedControl() {
        showControls()
        val downTime = SystemClock.uptimeMillis()
        dispatch(KeyEvent.ACTION_DOWN, downTime)
        compose.runOnIdle { second.requestFocus() }
        compose.onNodeWithTag("second").assertIsFocused()
        dispatch(KeyEvent.ACTION_UP, downTime)
        compose.runOnIdle { first.requestFocus() }
        dispatch(KeyEvent.ACTION_UP, downTime)
        compose.runOnIdle { assertEquals(0, firstClicks); assertEquals(0, secondClicks) }
    }

    @Test fun canceledAndUnmatchedReleasesNeverActivate() {
        showControls()
        val downTime = SystemClock.uptimeMillis()
        dispatch(KeyEvent.ACTION_UP, downTime)
        dispatch(KeyEvent.ACTION_DOWN, downTime)
        dispatch(KeyEvent.ACTION_UP, downTime, canceled = true)
        compose.runOnIdle { assertEquals(0, firstClicks); assertEquals(0, secondClicks) }
    }

    @Test fun pairedConfirmActivatesExactlyOnce() {
        showControls()
        val downTime = SystemClock.uptimeMillis()
        dispatch(KeyEvent.ACTION_DOWN, downTime)
        dispatch(KeyEvent.ACTION_UP, downTime)
        dispatch(KeyEvent.ACTION_UP, downTime)
        compose.runOnIdle { assertEquals(1, firstClicks); assertEquals(0, secondClicks) }
    }
}
