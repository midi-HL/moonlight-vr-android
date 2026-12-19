package com.limelight.vr

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.Game
import com.limelight.KeyboardInputHandler
import com.limelight.TouchInputHandler
import com.limelight.binding.input.ControllerHandler
import com.limelight.binding.input.KeyboardTranslator
import com.limelight.nvstream.NvConnection
import com.limelight.nvstream.StreamConfiguration
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.LimelightCryptoProvider
import com.limelight.nvstream.input.KeyboardPacket
import com.limelight.preferences.PreferenceConfiguration
import java.io.File
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.concurrent.FutureTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith

/** Detached production views and packet handlers only. No Activity launch, global input or network. */
@RunWith(AndroidJUnit4::class)
class VrStreamToolsRuntimeTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    private fun onMain(block: () -> Unit) {
        val task = FutureTask<Unit> { block() }
        instrumentation.runOnMainSync(task)
        task.get()
    }

    private fun VrKeyboard.focus(code: Int) {
        val rows = currentRows
        val targetRow = rows.indexOfFirst { keys -> keys.any { it.code == code } }
        require(targetRow >= 0)
        move(0, targetRow - row)
        val targetColumn = currentRows[row].indexOfFirst { it.code == code }
        move(targetColumn - column, 0)
        assertEquals(code, selected.code)
    }

    private fun keyCenter(keys: VrKeyboard): Pair<Int, Int> {
        val row = keys.row
        val column = keys.column
        val bounds = keys.currentBoundaries[row]
        val x = (44f + 1412f * (bounds[column] + bounds[column + 1]) * .5f).toInt()
        val top = (if (keys.currentRows.size > 5) 126f else 96f) + row *
            (if (keys.currentRows.size > 5) 66f else 84f)
        val y = (top + (if (keys.currentRows.size > 5) 56f else 68f) * .5f).toInt()
        return x to y
    }

    @Test fun detachedToolsShowFocusAndModifierState() {
        val dock = Bitmap.createBitmap(VrToolGeometry.WIDTH_PX, VrToolGeometry.DOCK_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val panel = Bitmap.createBitmap(VrToolGeometry.WIDTH_PX, VrToolGeometry.HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val palette = VrPalette(context)
        try {
            onMain {
                val view = VrPanelView(context)
                val canvas = Canvas(panel)
                view.drawDock(Canvas(dock), VrDockAction.KEYBOARD)
                assertEquals(0, Color.alpha(dock.getPixel(0, 0)))
                assertEquals(palette.accent, dock.getPixel(570, 25))
                view.drawStreamSettings(canvas, VrSettings.DEFAULT, 1, false)
                assertEquals(palette.accent, panel.getPixel(750, 198))

                panel.eraseColor(Color.TRANSPARENT)
                val keys = VrKeyboard()
                keys.focus(KeyEvent.KEYCODE_SHIFT_LEFT)
                keys.confirm()
                keys.confirm()
                view.drawKeyboard(canvas, keys)
                val (shiftX, shiftY) = keyCenter(keys)
                assertEquals(Color.rgb(255, 166, 72), panel.getPixel(shiftX, shiftY))
                val colors = IntArray(panel.width * panel.height)
                panel.getPixels(colors, 0, panel.width, 0, 0, panel.width, panel.height)
                assertTrue("Focused key has a visible outline", colors.any { it == palette.accent })
                keys.confirm()
                keys.confirm()
                keys.focus(KeyEvent.KEYCODE_2)
                view.drawKeyboard(canvas, keys)
                assertEquals("@", keys.label(keys.selected))
                val (digitX, digitY) = keyCenter(keys)
                assertEquals("The focused digit keeps the keyboard focus fill",
                    palette.selected, panel.getPixel(digitX, digitY))
                assertEquals(0, Color.alpha(panel.getPixel(0, 0)))
            }
            File(context.cacheDir, "vr-keyboard.png").outputStream().use { stream ->
                assertTrue(panel.compress(Bitmap.CompressFormat.PNG, 100, stream))
            }
        } finally {
            dock.recycle()
            panel.recycle()
        }
    }

    @Test fun everyHostKeyMapsAndShiftTwoSendsABalancedChord() = withHandler { handler, packets ->
        VrKeyboard.Layer.entries.forEach { layer ->
            VrKeyboard(layer).currentRows.flatten()
                .filter { it.code != VrKeyboard.CLOSE && it.action == null }
                .forEach { key ->
                    assertTrue("No host mapping for ${layer} key ${key.label}",
                        handler.keyboardTranslator.translate(key.code, -1).toInt() != 0)
                }
        }
        val keys = VrKeyboard()
        keys.focus(KeyEvent.KEYCODE_SHIFT_LEFT)
        assertNull(keys.confirm())
        assertTrue(packets.isEmpty())
        keys.focus(KeyEvent.KEYCODE_2)
        handler.typeVrStroke(requireNotNull(keys.confirm()))
        handler.typeVrStroke(requireNotNull(keys.confirm()))
        handler.releaseForwardedKeys()
        val shift = KeyboardPacket.MODIFIER_SHIFT
        assertEquals(listOf(
            Packet(0x80a0, KeyboardPacket.KEY_DOWN, shift),
            Packet(0x8032, KeyboardPacket.KEY_DOWN, shift),
            Packet(0x8032, KeyboardPacket.KEY_UP, shift),
            Packet(0x80a0, KeyboardPacket.KEY_UP, 0),
            Packet(0x8032, KeyboardPacket.KEY_DOWN, 0),
            Packet(0x8032, KeyboardPacket.KEY_UP, 0),
        ), packets)
    }

    @Test fun vrTapCannotReleaseAnAlreadyHeldKeyboardKey() {
        // Android routes unknown device IDs through ControllerHandler. Use an existing keyboard
        // (including the virtual one) without sending any events to the device's focused window.
        val device = InputDevice.getDeviceIds().asSequence().mapNotNull { InputDevice.getDevice(it) }
            .firstOrNull { it.supportsSource(InputDevice.SOURCE_KEYBOARD) && !ControllerHandler.isGameControllerDevice(it) }
        assumeNotNull(device)
        val deviceId = requireNotNull(device).id
        withHandler { handler, packets ->
            val now = SystemClock.uptimeMillis()
            val code = KeyEvent.KEYCODE_SHIFT_LEFT
            val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, 0, deviceId, 0, 0, InputDevice.SOURCE_KEYBOARD)
            assertTrue(handler.handleKeyDown(down))
            handler.typeVrStroke(VrKeyboard.Stroke(KeyEvent.KEYCODE_2, listOf(VrKeyboard.Modifier.SHIFT)))
            val shift = KeyboardPacket.MODIFIER_SHIFT
            assertEquals(listOf(
                Packet(0x80a0, KeyboardPacket.KEY_DOWN, shift),
                Packet(0x8032, KeyboardPacket.KEY_DOWN, shift),
                Packet(0x8032, KeyboardPacket.KEY_UP, shift),
            ), packets)
            assertTrue(handler.handleKeyUp(KeyEvent.changeAction(down, KeyEvent.ACTION_UP)))
            handler.releaseForwardedKeys()
            assertEquals(4, packets.size)
            assertEquals(Packet(0x80a0, KeyboardPacket.KEY_UP, 0), packets.last())
        }
    }

    private fun withHandler(block: (KeyboardInputHandler, List<Packet>) -> Unit) = onMain {
        val game = Game()
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
            .apply { isAccessible = true }.invoke(game, context)
        game.prefConfig = PreferenceConfiguration()
        game.touchInputHandler = TouchInputHandler(game)
        val display = requireNotNull(context.getSystemService(DisplayManager::class.java))
            .getDisplay(Display.DEFAULT_DISPLAY)!!
        val connection = RecordingConnection(context, display)
        Game::class.java.declaredFields.single { NvConnection::class.java.isAssignableFrom(it.type) }
            .apply { isAccessible = true }.set(game, connection)
        val handler = KeyboardInputHandler(game).apply { keyboardTranslator = KeyboardTranslator() }
        try {
            block(handler, connection.packets)
        } finally {
            handler.releaseForwardedKeys()
        }
    }

    private data class Packet(val key: Int, val direction: Byte, val mask: Byte)

    private class RecordingConnection(context: Context, display: Display) : NvConnection(
        context, ComputerDetails.AddressTuple("127.0.0.1", 47989), 47984, "vr-test", "vr-test",
        StreamConfiguration.Builder().build(),
        object : LimelightCryptoProvider {
            override fun getClientCertificate(): X509Certificate = error("unused")
            override fun getClientPrivateKey(): PrivateKey = error("unused")
            override fun getPemEncodedClientCertificate(): ByteArray = error("unused")
            override fun encodeBase64String(data: ByteArray): String = error("unused")
        }, null, display,
    ) {
        val packets = mutableListOf<Packet>()
        override fun sendKeyboardInput(keyMap: Short, keyDirection: Byte, modifier: Byte, flags: Byte) {
            packets += Packet(keyMap.toInt() and 0xffff, keyDirection, modifier)
        }
    }
}
