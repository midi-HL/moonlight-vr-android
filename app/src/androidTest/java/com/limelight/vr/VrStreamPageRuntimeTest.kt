package com.limelight.vr

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.Game
import com.limelight.KeyboardInputHandler
import com.limelight.StreamSessionCoordinator
import com.limelight.binding.input.KeyboardTranslator
import java.io.File
import java.util.concurrent.FutureTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Single-eye 2D test page. No Activity launch, connected host, sensor or global input injection. */
@RunWith(AndroidJUnit4::class)
class VrStreamPageRuntimeTest {
    @Test fun simulatedPadOpensTypesClosesAndReturnsToGame() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val page = Bitmap.createBitmap(1920, 1440, Bitmap.Config.ARGB_8888)
        val task = FutureTask<Unit> {
            val router = VrGamepadRouter().apply { vrEnabled = true }
            val tools = VrStreamTools()
            val typed = mutableListOf<VrKeyboard.Stroke>()
            val view = VrPanelView(context)
            val canvas = Canvas(page)
            val now = SystemClock.uptimeMillis()
            val pad = 17
            fun accept(command: VrGamepadRouter.Command): Boolean {
                when (command) {
                    VrGamepadRouter.Command.PassThrough -> return false
                    VrGamepadRouter.Command.Confirm -> if (tools.confirm({ typed.add(it) }, {})) router.panelOpen = false
                    VrGamepadRouter.Command.ClosePanel -> router.panelOpen = false
                    VrGamepadRouter.Command.TogglePanel -> router.panelOpen = true
                    is VrGamepadRouter.Command.Move -> tools.move(0, command.delta)
                    is VrGamepadRouter.Command.Adjust -> tools.move(command.steps, 0)
                    else -> Unit
                }
                return true
            }
            fun key(code: Int, action: Int): Boolean {
                val event = KeyEvent(now, now, action, code, 0, 0, pad, 0, 0, InputDevice.SOURCE_GAMEPAD)
                return accept(router.onKey(event.keyCode, event.action, VrInputDispatcher.isControllerKey(event),
                    event.deviceId, downTime = event.downTime))
            }
            fun tap(code: Int) {
                assertTrue(key(code, KeyEvent.ACTION_DOWN))
                assertTrue(key(code, KeyEvent.ACTION_UP))
            }
            assertFalse(key(VrKeys.BUTTON_START, KeyEvent.ACTION_DOWN))
            assertTrue(key(VrKeys.BUTTON_SELECT, KeyEvent.ACTION_DOWN))
            assertTrue(accept(requireNotNull(router.onMenuHoldElapsed())))
            assertTrue(key(VrKeys.BUTTON_SELECT, KeyEvent.ACTION_UP))
            assertFalse(key(VrKeys.BUTTON_START, KeyEvent.ACTION_UP))
            assertTrue(router.panelOpen)
            tap(VrKeys.BUTTON_A)
            assertTrue(typed.isEmpty())
            val keys = requireNotNull(tools.keyboard)
            val motion = MotionEvent.obtain(now, now, MotionEvent.ACTION_MOVE, 0f, 1f, 0)
            try {
                motion.source = InputDevice.SOURCE_JOYSTICK
                assertTrue(accept(router.onAxis(motion.getAxisValue(VrKeys.AXIS_X),
                    motion.getAxisValue(VrKeys.AXIS_Y), motion.eventTime)))
            } finally {
                motion.recycle()
            }
            assertEquals(3, keys.row)
            fun goTo(row: Int, col: Int) {
                repeat((row - keys.row).mod(keys.currentRows.size)) { tap(VrKeys.DPAD_DOWN) }
                repeat((col - keys.column).mod(keys.currentRows[row].size)) { tap(VrKeys.DPAD_RIGHT) }
            }
            assertTrue(keys.onFaceButton(VrKeys.BUTTON_Y))
            goTo(4, 0)
            tap(VrKeys.BUTTON_A)
            goTo(1, 2)
            assertEquals("@", keys.label(keys.selected))
            // A high-contrast video placeholder makes the boundary between the two layers explicit.
            canvas.drawColor(Color.rgb(9, 14, 27))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(29, 54, 79) }
            canvas.drawRect(320f, 40f, 1600f, 760f, paint)
            paint.textAlign = Paint.Align.CENTER
            paint.color = Color.WHITE
            paint.textSize = 52f
            canvas.drawText("1280 × 720    /    2D input test", 960f, 410f, paint)
            val save = canvas.save()
            canvas.translate(210f, 800f)
            canvas.clipRect(0, 0, VrToolGeometry.WIDTH_PX, VrToolGeometry.HEIGHT_PX)
            // The production drawing code expects its own texture dimensions.
            val overlay = Bitmap.createBitmap(VrToolGeometry.WIDTH_PX, VrToolGeometry.HEIGHT_PX, Bitmap.Config.ARGB_8888)
            try {
                view.drawKeyboard(Canvas(overlay), keys)
                canvas.drawBitmap(overlay, 0f, 0f, null)
            } finally {
                overlay.recycle()
                canvas.restoreToCount(save)
            }
            tap(VrKeys.BUTTON_A)
            assertEquals(listOf(VrKeyboard.Stroke(KeyEvent.KEYCODE_2, listOf(VrKeyboard.Modifier.SHIFT))), typed)
            tap(VrKeys.BUTTON_B)
            assertFalse(router.panelOpen)
            assertFalse(key(VrKeys.BUTTON_A, KeyEvent.ACTION_DOWN))
            assertFalse(key(VrKeys.BUTTON_A, KeyEvent.ACTION_UP))
            assertEquals(1, typed.size)
        }
        try {
            instrumentation.runOnMainSync(task)
            task.get()
            File(context.cacheDir, "vr-input-page.png").outputStream().use {
                assertTrue(page.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            page.recycle()
        }
    }

    @Test fun dispatcherKeepsHeldStickAndButtonReleasesOutOfGameUntilNeutral() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val task = FutureTask<Unit> {
            val game = Game()
            ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
                .apply { isAccessible = true }.invoke(game, instrumentation.targetContext)
            val stream = Game::class.java.getDeclaredField("streamSession")
                .apply { isAccessible = true }.get(game) as StreamSessionCoordinator
            assertTrue(stream.markConnectionAttempted())
            assertTrue(stream.markConnectionEstablished())
            game.keyboardInputHandler = KeyboardInputHandler(game).apply { keyboardTranslator = KeyboardTranslator() }

            // Exercise the production dispatcher in an idle test process. The detached Game has
            // no Window, so only bind it while routing events that do not refresh Android hosts.
            fun field(name: String) = VrSession::class.java.getDeclaredField(name).apply { isAccessible = true }
            val owner = field("activeActivity")
            val enabled = field("enabled")
            val panel = field("panelState")
            val tools = field("streamTools")
            val router = field("router").get(VrSession) as VrGamepadRouter
            assertNull(owner.get(VrSession))
            assertTrue((field("hosts").get(VrSession) as Map<*, *>).isEmpty())
            assertFalse(VrSession.panelOpen || router.panelOpen || router.isMenuHoldArmed())
            assertNull(VrSession.streamTools)
            assertNull(VrSession.onWindowDirty)
            assertNull(VrSession.onRecenter)
            val originalPanel = VrSession.panelSnapshot
            val originalEnabled = VrSession.enabled
            val originalRouting = router.vrEnabled
            val state = VrInputDispatcher.WindowState(owner = game)
            val forwarded = mutableListOf<Pair<Int, Int>>()
            val pad = 71003
            var time = SystemClock.uptimeMillis()
            fun deliver(event: KeyEvent): Boolean {
                forwarded.add(event.keyCode to event.action)
                return false
            }
            fun tap(code: Int, captured: Boolean = true) {
                val at = time++
                val down = KeyEvent(at, at, KeyEvent.ACTION_DOWN, code, 0, 0, pad, 0, 0, InputDevice.SOURCE_GAMEPAD)
                for (event in listOf(down, KeyEvent.changeAction(down, KeyEvent.ACTION_UP))) {
                    assertEquals(captured, VrInputDispatcher.dispatchKey(game, event, false, state, ::deliver))
                }
            }
            fun dispatch(code: Int, action: Int, device: Int = pad): Boolean {
                val at = time++
                val event = KeyEvent(at, at, action, code, 0, 0, device, 0, 0, InputDevice.SOURCE_GAMEPAD)
                return VrInputDispatcher.dispatchKey(game, event, false, state, ::deliver)
            }
            fun stick(deflection: Float, device: Int = pad, axis: Int = MotionEvent.AXIS_X): Boolean {
                val at = time++
                val event = MotionEvent.obtain(at, at, MotionEvent.ACTION_MOVE, 1,
                    arrayOf(MotionEvent.PointerProperties().apply { id = 0 }),
                    arrayOf(MotionEvent.PointerCoords().apply { setAxisValue(axis, deflection) }),
                    0, 0, 1f, 1f, device, 0, InputDevice.SOURCE_JOYSTICK, 0)
                return try {
                    VrInputDispatcher.dispatchMotion(game, event, false, state, ::deliver)
                } finally {
                    event.recycle()
                }
            }
            try {
                // A legacy gamepad can report Start as KEYCODE_MENU. MENU must be captured
                // before that path reaches Android or the streaming game, even when MENU comes first.
                enabled.setBoolean(VrSession, true)
                router.vrEnabled = true
                tools.set(VrSession, VrStreamTools())
                panel.set(VrSession, VrSession.PanelState(false, originalPanel.generation, null))
                owner.set(VrSession, game)
                val beforeShortcut = forwarded.size
                assertTrue(dispatch(VrKeys.MENU, KeyEvent.ACTION_DOWN))
                assertFalse(dispatch(VrKeys.SHIFT_LEFT, KeyEvent.ACTION_DOWN))
                assertFalse(dispatch(VrKeys.SHIFT_LEFT, KeyEvent.ACTION_UP))
                assertTrue(dispatch(VrKeys.MENU, KeyEvent.ACTION_UP))
                assertEquals(VrTool.KEYBOARD, VrSession.panelSnapshot.tool)
                assertEquals(listOf(VrKeys.SHIFT_LEFT to KeyEvent.ACTION_DOWN,
                    VrKeys.SHIFT_LEFT to KeyEvent.ACTION_UP), forwarded.drop(beforeShortcut))
                forwarded.clear()
                VrSession.setPanelOpen(false)

                // Seed only the open dock. No preference writes, Activity lifecycle or rendering.
                router.vrEnabled = true
                router.panelOpen = true
                tools.set(VrSession, VrStreamTools())
                val dock = VrSession.PanelState(true, originalPanel.generation + 1, VrTool.DOCK)
                panel.set(VrSession, dock)
                owner.set(VrSession, game)
                tap(VrKeys.BUTTON_A)
                assertEquals(VrTool.KEYBOARD, VrSession.panelSnapshot.tool)
                assertTrue(VrSession.panelSnapshot.generation > dock.generation)
                val keyboard = requireNotNull(VrSession.streamTools?.keyboard)
                tap(VrKeys.BUTTON_X)
                assertEquals(VrKeyboard.Layer.SYMBOLS, keyboard.layer)
                tap(VrKeys.BUTTON_Y)
                assertEquals(VrKeyboard.Layer.PC, keyboard.layer)
                tap(VrKeys.BUTTON_Y)
                assertEquals(VrKeyboard.Layer.TEXT, keyboard.layer)
                fun navigateTo(code: Int) {
                    val row = keyboard.currentRows.indexOfFirst { line -> line.any { it.code == code } }
                    require(row >= 0)
                    repeat((row - keyboard.row).mod(keyboard.currentRows.size)) { tap(VrKeys.DPAD_DOWN) }
                    val column = keyboard.currentRows[row].indexOfFirst { it.code == code }
                    repeat((column - keyboard.column).mod(keyboard.currentRows[row].size)) { tap(VrKeys.DPAD_RIGHT) }
                }
                navigateTo(KeyEvent.KEYCODE_SHIFT_LEFT)
                assertEquals(KeyEvent.KEYCODE_SHIFT_LEFT, keyboard.selected.code)
                tap(VrKeys.BUTTON_A)
                assertEquals(VrKeyboard.Mode.ONCE, keyboard.mode(VrKeyboard.Modifier.SHIFT))
                assertTrue(stick(1f))
                assertEquals("Z", keyboard.label(keyboard.selected))
                tap(VrKeys.BUTTON_A)
                assertEquals(VrKeyboard.Mode.OFF, keyboard.mode(VrKeyboard.Modifier.SHIFT))

                // Two other pads have non-navigation controls held when the keyboard closes.
                assertTrue(stick(.8f, pad + 2, MotionEvent.AXIS_Z))
                assertTrue(stick(.9f, pad + 3, MotionEvent.AXIS_GAS))
                owner.set(VrSession, null)
                tap(VrKeys.BUTTON_B)
                assertFalse(VrSession.panelOpen)
                assertNull(VrSession.streamTools)
                assertTrue(forwarded.isEmpty())
                assertTrue(stick(.8f))
                assertTrue(stick(.15f))
                assertTrue(stick(.12f))
                assertFalse(stick(1f, pad + 1))
                assertTrue(stick(.4f, pad + 2, MotionEvent.AXIS_Z))
                assertTrue(stick(.3f, pad + 3, MotionEvent.AXIS_GAS))
                assertTrue(stick(0f, pad + 2))
                assertTrue(stick(0f, pad + 3))
                assertFalse(stick(.6f, pad + 2, MotionEvent.AXIS_Z))
                assertFalse(stick(.6f, pad + 3, MotionEvent.AXIS_GAS))
                assertTrue(stick(0f))
                assertFalse(stick(1f))
                tap(VrKeys.BUTTON_A, captured = false)
                assertEquals(listOf(VrKeys.BUTTON_A to KeyEvent.ACTION_DOWN,
                    VrKeys.BUTTON_A to KeyEvent.ACTION_UP), forwarded)
            } finally {
                owner.set(VrSession, null)
                state.cancel()
                VrSession.setPanelOpen(false)
                VrSession.streamAxes.clear()
                router.reset()
                router.vrEnabled = originalRouting
                enabled.setBoolean(VrSession, originalEnabled)
                panel.set(VrSession, originalPanel)
                game.keyboardInputHandler.releaseForwardedKeys()
            }
        }
        instrumentation.runOnMainSync(task)
        task.get()
    }
}
