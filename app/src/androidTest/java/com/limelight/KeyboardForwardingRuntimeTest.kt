package com.limelight

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.SystemClock
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.Game
import com.limelight.HelpActivity
import com.limelight.TouchInputHandler
import com.limelight.KeyboardInputHandler
import com.limelight.binding.input.KeyboardTranslator
import com.limelight.binding.input.ControllerHandler
import com.limelight.nvstream.NvConnection
import com.limelight.nvstream.StreamConfiguration
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.LimelightCryptoProvider
import com.limelight.nvstream.input.KeyboardPacket
import com.limelight.nvstream.input.ControllerPacket
import com.limelight.nvstream.input.MouseButtonPacket
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.ui.StreamView
import java.security.PrivateKey
import java.security.cert.X509Certificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Production handler regression tests: no network session or physical keyboard is required. */
@RunWith(AndroidJUnit4::class)
class KeyboardForwardingRuntimeTest {
    @Test
    fun sameHostKeyFromTwoDevicesWaitsForFinalRelease() = withFixture { handler, connection ->
        dispatch(handler, KeyEvent.ACTION_DOWN, device = 20001, time = 1000L)
        dispatch(handler, KeyEvent.ACTION_DOWN, device = 20002, time = 1001L)
        assertEquals(listOf(KeyboardPacket.KEY_DOWN), connection.keyboardPackets.map { it.direction })
        dispatch(handler, KeyEvent.ACTION_UP, device = 20001, time = 1000L)
        assertEquals(1, connection.keyboardPackets.size)
        dispatch(handler, KeyEvent.ACTION_UP, device = 20002, time = 1001L)
        assertEquals(listOf(KeyboardPacket.KEY_DOWN, KeyboardPacket.KEY_UP),
            connection.keyboardPackets.map { it.direction })
        assertEquals(connection.keyboardPackets.first().keyMap, connection.keyboardPackets.last().keyMap)
    }

    @Test
    fun duplicateDownAndLateOldUpPreserveFreshPress() = withFixture { handler, connection ->
        dispatch(handler, KeyEvent.ACTION_DOWN, device = 20003, time = 1100L)
        dispatch(handler, KeyEvent.ACTION_DOWN, device = 20003, time = 1100L, repeat = 1)
        assertEquals(1, connection.keyboardPackets.size)
        dispatch(handler, KeyEvent.ACTION_DOWN, device = 20003, time = 1200L)
        assertEquals(listOf(KeyboardPacket.KEY_DOWN, KeyboardPacket.KEY_UP, KeyboardPacket.KEY_DOWN),
            connection.keyboardPackets.map { it.direction })
        dispatch(handler, KeyEvent.ACTION_UP, device = 20003, time = 1100L)
        assertEquals(3, connection.keyboardPackets.size)
        dispatch(handler, KeyEvent.ACTION_UP, device = 20003, time = 1200L)
        assertEquals(listOf(KeyboardPacket.KEY_DOWN, KeyboardPacket.KEY_UP,
            KeyboardPacket.KEY_DOWN, KeyboardPacket.KEY_UP), connection.keyboardPackets.map { it.direction })
    }

    @Test
    fun releaseAllEmitsOneUpForSharedHostKey() = withFixture { handler, connection ->
        dispatch(handler, KeyEvent.ACTION_DOWN, device = 20004, time = 1300L)
        dispatch(handler, KeyEvent.ACTION_DOWN, device = 20005, time = 1301L)
        handler.releaseForwardedKeys()
        assertEquals(listOf(KeyboardPacket.KEY_DOWN, KeyboardPacket.KEY_UP),
            connection.keyboardPackets.map { it.direction })
        dispatch(handler, KeyEvent.ACTION_UP, device = 20004, time = 1300L)
        dispatch(handler, KeyEvent.ACTION_UP, device = 20005, time = 1301L)
        assertEquals(2, connection.keyboardPackets.size)
    }

    private fun dispatch(handler: KeyboardInputHandler, action: Int, device: Int,
                         time: Long, repeat: Int = 0) {
        val event = KeyEvent(time, time + 1L, action, KeyEvent.KEYCODE_A, repeat, 0,
            device, 0, 0, InputDevice.SOURCE_KEYBOARD)
        assertTrue(if (action == KeyEvent.ACTION_DOWN) handler.handleKeyDown(event)
            else handler.handleKeyUp(event))
    }

    private fun withFixture(action: (KeyboardInputHandler, RecordingConnection) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val scenario = ActivityScenario.launch<HelpActivity>(
            Intent(context, HelpActivity::class.java).setData(Uri.parse("about:blank")))
        try {
            scenario.onActivity { activity ->
                val (handler, connection) = keyboardPacketFixture(activity)
                try { action(handler, connection) }
                finally { handler.releaseForwardedKeys() }
            }
        } finally { scenario.close() }
    }

    private fun keyboardPacketFixture(activity: Activity): Pair<KeyboardInputHandler, RecordingConnection> {
        val game = Game()
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
            .apply { isAccessible = true }.invoke(game, activity)
        game.prefConfig = PreferenceConfiguration() // mouseNavButtons defaults to false.
        game.grabbedInput = true
        game.touchInputHandler = TouchInputHandler(game)
        val display = requireNotNull(activity.getSystemService(DisplayManager::class.java))
            .getDisplay(Display.DEFAULT_DISPLAY)!!
        val connection = RecordingConnection(activity.applicationContext, display)
        Game::class.java.declaredFields.single { NvConnection::class.java.isAssignableFrom(it.type) }
            .apply { isAccessible = true }.set(game, connection)
        val handler = KeyboardInputHandler(game).apply { keyboardTranslator = KeyboardTranslator() }
        return handler to connection
    }

    private class RecordingConnection(context: Context, display: Display) : NvConnection(
        context,
        ComputerDetails.AddressTuple("127.0.0.1", 47989),
        47984,
        "vr-host-input-test",
        "",
        StreamConfiguration.Builder().build(),
        object : LimelightCryptoProvider {
            override fun getClientCertificate(): X509Certificate = error("unused in input test")
            override fun getClientPrivateKey(): PrivateKey = error("unused in input test")
            override fun getPemEncodedClientCertificate(): ByteArray = error("unused in input test")
            override fun encodeBase64String(data: ByteArray): String = error("unused in input test")
        },
        null,
        display,
        null,
        false,
    ) {
        val packets = mutableListOf<String>()
        val keyboardPackets = mutableListOf<KeyboardPacketRecord>()
        val controllerPackets = mutableListOf<ControllerPacketRecord>()
        val controllerEvents = mutableListOf<String>()

        override fun sendMousePosition(x: Short, y: Short, referenceWidth: Short, referenceHeight: Short) {
            packets += "position:$x,$y,$referenceWidth,$referenceHeight"
        }

        override fun sendMouseButtonDown(mouseButton: Byte) { packets += "down:$mouseButton" }
        override fun sendMouseButtonUp(mouseButton: Byte) { packets += "up:$mouseButton" }
        override fun sendKeyboardInput(keyMap: Short, keyDirection: Byte, modifier: Byte, flags: Byte) {
            keyboardPackets += KeyboardPacketRecord(keyMap, keyDirection)
        }
        override fun sendControllerArrivalEvent(controllerNumber: Byte, activeGamepadMask: Short,
            type: Byte, supportedButtonFlags: Int, capabilities: Short): Int {
            controllerEvents += "arrival"
            return 0
        }
        override fun sendControllerBatteryEvent(controllerNumber: Byte, batteryState: Byte,
            batteryPercentage: Byte): Int = 0
        override fun sendControllerInputChecked(controllerNumber: Short, activeGamepadMask: Short,
            buttonFlags: Int, leftTrigger: Byte, rightTrigger: Byte, leftStickX: Short,
            leftStickY: Short, rightStickX: Short, rightStickY: Short): Int {
            controllerEvents += "state"
            controllerPackets += ControllerPacketRecord(controllerNumber, activeGamepadMask, buttonFlags, leftStickX)
            return 0
        }
    }

    private data class KeyboardPacketRecord(val keyMap: Short, val direction: Byte)
    private data class ControllerPacketRecord(val number: Short, val mask: Short, val buttons: Int, val leftX: Short)
}
