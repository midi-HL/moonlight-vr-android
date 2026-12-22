package com.limelight.vr

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.limelight.preferences.PreferenceConfiguration
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.PcView
import com.limelight.preferences.AddComputerManually
import com.limelight.preferences.BackgroundSource
import com.limelight.preferences.StreamSettings
import com.limelight.utils.AboutDialogLauncher
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** Real activity callbacks, GL output, a simulated controller and an emulated back camera. */
@RunWith(AndroidJUnit4::class)
class VrSingleEyeJourneyTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context = inst.targetContext

    private fun waitUntil(label: String, success: () -> Boolean) {
        android.util.Log.i("VrJourney", "Waiting for $label")
        val end = SystemClock.elapsedRealtime() + 15000
        do {
            var ready = false
            inst.runOnMainSync { ready = success() }
            if (ready) return
            SystemClock.sleep(120)
        } while (SystemClock.elapsedRealtime() < end)
        fail("Timed out waiting for $label")
    }

    private fun mono(view: View): Boolean = monoView(view) != null

    private fun monoView(view: View): VrMonoView? = when {
        view is VrMonoView -> view
        view is ViewGroup -> (0 until view.childCount).asSequence()
            .mapNotNull { monoView(view.getChildAt(it)) }.firstOrNull()
        else -> null
    }

    private fun awaitPage(type: Class<out Activity>) {
        waitUntil(type.simpleName) {
            val activity = VrSession.focusedActivityForTest() ?: return@waitUntil false
            type.isInstance(activity) && mono(activity.window.decorView) && activity.hasWindowFocus()
        }
    }

    private fun key(code: Int) {
        inst.runOnMainSync {
            val activity = checkNotNull(VrSession.focusedActivityForTest())
            val time = SystemClock.uptimeMillis()
            val down = KeyEvent(time, time, KeyEvent.ACTION_DOWN, code, 0, 0, 70, 0, 0, InputDevice.SOURCE_GAMEPAD)
            val callback = checkNotNull(activity.window.callback)
            assertTrue("Unclaimed DOWN $code", callback.dispatchKeyEvent(down))
            assertTrue("Unclaimed UP $code", callback.dispatchKeyEvent(KeyEvent.changeAction(down, KeyEvent.ACTION_UP)))
        }
        SystemClock.sleep(150)
    }

    private fun stickDown() {
        inst.runOnMainSync {
            val callback = checkNotNull(VrSession.focusedActivityForTest()?.window?.callback)
            val now = SystemClock.uptimeMillis()
            for (y in floatArrayOf(.82f, 0f)) {
                val axis = MotionEvent.obtain(now, now, MotionEvent.ACTION_MOVE, 1,
                    arrayOf(MotionEvent.PointerProperties().apply { id = 0 }),
                    arrayOf(MotionEvent.PointerCoords().apply { setAxisValue(MotionEvent.AXIS_Y, y) }),
                    0, 0, 1f, 1f, 70, 0, InputDevice.SOURCE_JOYSTICK, 0)
                try { assertTrue(callback.dispatchGenericMotionEvent(axis)) } finally { axis.recycle() }
            }
        }
        SystemClock.sleep(150)
    }

    private fun hasCameraDetail(image: Bitmap): Boolean {
        // Sample only the inner finder. Text, sky and the mint scan brackets must
        // never allow a black preview to pass.
        val shades = mutableSetOf<Int>()
        for (y in image.height * 36 / 100 until image.height * 64 / 100 step 3) {
            for (x in image.width * 44 / 100 until image.width * 56 / 100 step 3) {
                val pixel = image.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                if (maxOf(r, g, b) - minOf(r, g, b) <= 3) shades += r
            }
        }
        return shades.size >= 16 && shades.max() - shades.min() >= 32
    }

    private fun assertProjectedPanel(name: String, image: Bitmap) {
        lateinit var palette: VrPalette
        inst.runOnMainSync { palette = VrPalette(checkNotNull(VrSession.focusedActivityForTest())) }
        val surfaces = intArrayOf(palette.surface, palette.raised, palette.selected)
        val foreground = intArrayOf(palette.text, palette.secondary, palette.accent)
        fun near(pixel: Int, reference: Int, tolerance: Int) =
            abs(Color.red(pixel) - Color.red(reference)) <= tolerance &&
                abs(Color.green(pixel) - Color.green(reference)) <= tolerance &&
                abs(Color.blue(pixel) - Color.blue(reference)) <= tolerance

        var samples = 0
        var surfaceCount = 0
        var inkCount = 0
        for (y in image.height / 5 until image.height * 65 / 100 step 4) {
            for (x in image.width / 4 until image.width * 3 / 4 step 4) {
                val pixel = image.getPixel(x, y)
                samples++
                if (surfaces.any { near(pixel, it, 8) }) surfaceCount++
                else if (foreground.any { near(pixel, it, 22) }) inkCount++
            }
        }
        val counts = "surface=$surfaceCount ink=$inkCount samples=$samples"
        android.util.Log.i("VrJourney", "$name $counts")
        assertTrue("Missing or obscured VR panel at $name ($counts)",
            surfaceCount > samples / 4 && inkCount > samples / 250)
    }

    private fun photo(name: String) {
        SystemClock.sleep(1000)
        val image = checkNotNull(inst.uiAutomation.takeScreenshot())
        try {
            val dir = File(context.filesDir, "vr-screens").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            assertTrue("Expected landscape", image.width > image.height)
            if (name == "08-camera") {
                assertTrue("No camera detail in GL output", hasCameraDetail(image))
            } else {
                assertProjectedPanel(name, image)
            }
        } finally { image.recycle() }
    }

    private fun checkAboutProjection() {
        lateinit var host: PcView
        lateinit var projection: VrMonoView
        var dialog: android.app.Dialog? = null
        try {
            inst.runOnMainSync {
                host = VrSession.focusedActivityForTest() as PcView
                projection = checkNotNull(monoView(host.window.decorView))
                val about = host.vrScenePage().cards.single { it.key == "about" }
                checkNotNull(about.activate).invoke()
                dialog = checkNotNull(AboutDialogLauncher.dialogSnapshot()?.main)
                // Same main-loop turn as show(), before Android's first window traversal.
                val attrs = checkNotNull(dialog?.window).attributes
                assertTrue("Native About must be hidden before its first draw", attrs.alpha < .001f)
                assertEquals(0f, attrs.dimAmount, .001f)
            }
            waitUntil("About controls in the existing projection") {
                val root = VrSession.activeDialogDecors(host.window.decorView).lastOrNull()
                    ?: return@waitUntil false
                root === dialog?.window?.decorView && root.isLaidOut &&
                    VrSceneActions(host).content(root, modal = true).cards.any { it.activate != null }
            }
            photo("10-about")
            inst.runOnMainSync {
                assertSame(projection, monoView(host.window.decorView))
                assertTrue(checkNotNull(dialog?.window).attributes.alpha < .001f)
            }
        } finally {
            inst.runOnMainSync { dialog?.dismiss() }
        }
        awaitPage(PcView::class.java)
        inst.runOnMainSync { assertSame(projection, monoView(host.window.decorView)) }
    }

    @Test fun navigateAndCapture() {
        val original = VrSession.settings
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        val adaptive = PreferenceConfiguration.ADAPTIVE_BITRATE_PREF_STRING
        val previous = preferences.all[BackgroundSource.KEY_DIALOG_SHOWN] as? Boolean
        val oldAdaptive = preferences.all[adaptive] as? Boolean
        // The initial 2D wallpaper chooser owns focus before the VR journey starts.
        BackgroundSource.markDialogShown(context)
        try {
            // The host discovery animation may never satisfy ActivityScenario's idle barrier.
            // Start in mono and wait for the attached, focused GL host instead.
            inst.runOnMainSync {
                VrSession.updateSettings(context, original.copy(enabled = true, singleEyeTestMode = true))
                assertTrue(VrSession.enabled)
                context.startActivity(Intent(context, PcView::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            awaitPage(PcView::class.java)
            waitUntil("add computer") { (VrSession.focusedActivityForTest() as? PcView)?.vrScenePage()?.cards?.firstOrNull()?.title == context.getString(com.limelight.R.string.vr_scene_add_computer_title) }
            photo("01-hosts")
            key(VrKeys.BUTTON_Y)
            key(VrKeys.DPAD_RIGHT)
            assertEquals(1, VrSession.homeDockSnapshot.selectedIndex)
            photo("02-dock")
            key(VrKeys.BUTTON_A)
            awaitPage(StreamSettings::class.java)
            waitUntil("settings categories") { (VrSession.focusedActivityForTest() as StreamSettings).vrScenePage().cards.any { it.key == "category_basic_settings" } }
            photo("03-settings")
            key(VrKeys.BUTTON_A)
            waitUntil("settings details") { (VrSession.focusedActivityForTest() as StreamSettings).vrScenePage().id.startsWith("settings/") }
            photo("04-details")
            var bitrateRow = -1
            var row = -1
            var initial = false
            inst.runOnMainSync {
                val page = (VrSession.focusedActivityForTest() as StreamSettings).vrScenePage()
                bitrateRow = page.keys.indexOf(PreferenceConfiguration.BITRATE_PREF_STRING)
                row = page.keys.indexOf(adaptive)
                assertTrue(row > 0)
                initial = checkNotNull(page.cards[row].checked)
            }
            stickDown()
            repeat(row - 1) { key(VrKeys.DPAD_DOWN) }
            key(VrKeys.BUTTON_A)
            waitUntil("adaptive bitrate saved") { preferences.getBoolean(adaptive, initial) != initial }
            key(VrKeys.BUTTON_B)
            key(VrKeys.BUTTON_A)
            waitUntil("adaptive bitrate reopened") {
                (VrSession.focusedActivityForTest() as? StreamSettings)?.vrScenePage()?.cards
                    ?.firstOrNull { it.key == adaptive }?.checked == !initial
            }
            photo("04b-setting-updated")
            key(VrKeys.BUTTON_A)
            waitUntil("adaptive bitrate restored") { preferences.getBoolean(adaptive, !initial) == initial }
            assertTrue("Bitrate before adaptive toggle", bitrateRow in 0 until row)
            repeat(row - bitrateRow) { key(VrKeys.DPAD_UP) }
            key(VrKeys.BUTTON_A)
            fun topDialog() = VrSession.activeDialogDecors(checkNotNull(VrSession.focusedActivityForTest()).window.decorView).lastOrNull()
            waitUntil("exact bitrate controls") {
                val sheet = topDialog()?.getTag(com.limelight.R.id.vr_sheet_model) as? VrSheet
                sheet?.content?.invoke()?.keys?.containsAll(listOf("vr-value", "vr-recommend", "vr-save", "vr-cancel")) == true
            }
            photo("04c-bitrate")
            inst.runOnMainSync {
                val attrs = checkNotNull(topDialog()).layoutParams as WindowManager.LayoutParams
                assertTrue("Native bitrate window must stay hidden and receive input",
                    attrs.alpha > 0f && attrs.alpha < .001f)
                assertEquals(0f, attrs.dimAmount, .001f)
            }
            key(VrKeys.BUTTON_A)
            waitUntil("decimal keyboard in the projected bitrate dialog") {
                val root = topDialog() ?: return@waitUntil false
                val host = checkNotNull(VrSession.focusedActivityForTest())
                val scene = checkNotNull(monoView(host.window.decorView)).scene
                val page = scene.actions.content(root, modal = true)
                page.input && page.keyboardColumns == 4 &&
                    page.cards.any { it.key == "ime-number-decimal" && it.enabled }
            }
            photo("04d-decimal")
            key(VrKeys.BUTTON_B)
            key(VrKeys.BUTTON_B)
            waitUntil("cancel bitrate dialog") { topDialog() == null }
            key(VrKeys.BUTTON_B)
            waitUntil("category return") { (VrSession.focusedActivityForTest() as StreamSettings).vrScenePage().id == "settings" }
            key(VrKeys.BUTTON_B)
            awaitPage(PcView::class.java)
            key(VrKeys.BUTTON_A)
            waitUntil("add dialog") { VrSession.activeDialogDecors(checkNotNull(VrSession.focusedActivityForTest()).window.decorView).isNotEmpty() }
            photo("05-add-choice")
            key(VrKeys.BUTTON_A)
            awaitPage(AddComputerManually::class.java)
            photo("06-address")
            key(VrKeys.BUTTON_A)
            key(VrKeys.BUTTON_A)
            photo("07-editor")
            key(VrKeys.DPAD_DOWN)
            repeat(9) { key(VrKeys.DPAD_RIGHT) }
            key(VrKeys.BUTTON_A)
            photo("07b-editor-symbols")
            repeat(40) { key(VrKeys.DPAD_LEFT) }
            repeat(3) { key(VrKeys.DPAD_DOWN) }
            key(VrKeys.BUTTON_A)
            photo("07c-editor-text")
            inst.runOnMainSync {
                val activity = VrSession.focusedActivityForTest() as AddComputerManually
                val mono = monoView(activity.window.decorView)
                val page = checkNotNull(mono).scene.actions.content(activity.window.decorView, modal = false)
                assertEquals("The ?123 action should return to the text QWERTY layer", "1",
                    page.cards.first().title)
            }
            key(VrKeys.BUTTON_Y)
            inst.runOnMainSync {
                val address = VrSession.focusedActivityForTest() as AddComputerManually
                // The layer switch only changes focus. No character was pressed, so the
                // field retains the value typed before opening the editor.
                assertEquals("a", address.vrScenePage().cards.first().status)
            }
            key(VrKeys.BUTTON_B)
            awaitPage(PcView::class.java)
            key(VrKeys.BUTTON_A)
            waitUntil("scan choice") { VrSession.activeDialogDecors(checkNotNull(VrSession.focusedActivityForTest()).window.decorView).isNotEmpty() }
            key(VrKeys.DPAD_DOWN)
            key(VrKeys.BUTTON_A)
            awaitPage(VrScanActivity::class.java)
            inst.runOnMainSync {
                val scan = VrSession.focusedActivityForTest() as VrScanActivity
                val component = android.content.ComponentName(context, VrScanActivity::class.java)
                val manifest = context.packageManager.getActivityInfo(component, 0)
                assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, manifest.screenOrientation)
                val retainedChanges = ActivityInfo.CONFIG_ORIENTATION or ActivityInfo.CONFIG_SCREEN_SIZE or
                    ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE or ActivityInfo.CONFIG_KEYBOARD or
                    ActivityInfo.CONFIG_KEYBOARD_HIDDEN
                assertEquals(retainedChanges, manifest.configChanges and retainedChanges)
                assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, scan.requestedOrientation)
                assertEquals(android.content.res.Configuration.ORIENTATION_LANDSCAPE,
                    scan.resources.configuration.orientation)
            }
            val sample = Bitmap.createBitmap(720, 480, Bitmap.Config.ARGB_8888)
            try {
                waitUntil("camera frame with visible detail") {
                    val scanner = VrSession.focusedActivityForTest() as? VrScanActivity ?: return@waitUntil false
                    scanner.drawPreview(android.graphics.Canvas(sample), android.graphics.RectF(0f, 0f, 720f, 480f)) &&
                        hasCameraDetail(sample)
                }
            } finally { sample.recycle() }
            photo("08-camera")
            key(VrKeys.BUTTON_B)
            awaitPage(PcView::class.java)
            val now = SystemClock.uptimeMillis()
            fun shortcut(code: Int, action: Int) = inst.runOnMainSync {
                val callback = checkNotNull(VrSession.focusedActivityForTest()?.window?.callback)
                callback.dispatchKeyEvent(KeyEvent(now, SystemClock.uptimeMillis(), action, code, 0, 0,
                    80, 0, 0, InputDevice.SOURCE_KEYBOARD))
            }
            shortcut(VrKeys.MENU, KeyEvent.ACTION_DOWN)
            shortcut(VrKeys.SHIFT_LEFT, KeyEvent.ACTION_DOWN)
            assertFalse(VrSession.panelOpen)
            waitUntil("MENU + Shift hold") { VrSession.panelOpen }
            shortcut(VrKeys.SHIFT_LEFT, KeyEvent.ACTION_UP)
            shortcut(VrKeys.MENU, KeyEvent.ACTION_UP)
            photo("09-quick")
            val openGeneration = VrSession.panelSnapshot.generation
            key(VrKeys.BUTTON_B)
            assertFalse(VrSession.panelOpen)
            assertTrue(VrSession.panelSnapshot.generation > openGeneration)
            checkAboutProjection()
        } finally {
            inst.runOnMainSync {
                VrSession.focusedActivityForTest()?.finishAffinity()
                VrSession.updateSettings(context, original)
            }
            preferences.edit().apply {
                if (oldAdaptive == null) remove(adaptive) else putBoolean(adaptive, oldAdaptive)
                if (previous == null) remove(BackgroundSource.KEY_DIALOG_SHOWN)
                else putBoolean(BackgroundSource.KEY_DIALOG_SHOWN, previous)
            }.apply()
        }
    }
}
