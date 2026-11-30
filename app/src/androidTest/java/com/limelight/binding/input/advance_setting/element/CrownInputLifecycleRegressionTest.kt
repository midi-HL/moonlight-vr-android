package com.limelight.binding.input.advance_setting.element

import android.content.ContentValues
import android.content.Intent
import android.os.SystemClock
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.Game
import com.limelight.binding.input.advance_setting.ControllerManager
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CrownInputLifecycleRegressionTest {
    @get:Rule val activity = ActivityScenarioRule(ComponentActivity::class.java)

    @Test fun trackpadCancelDoesNotClickAndReleasesOnlyAnAlreadyStartedDrag() {
        withElements(DigitalMovableButton.getInitialInfo().apply {
            put(Element.COLUMN_STRING_EXTRA_ATTRIBUTES, """{"isTrackpadMode":true}""")
        }) { _, manager, _ ->
            val button = manager.elementController!!.elements.single() as DigitalMovableButton
            var clicks = 0
            var releases = 0
            field(button, "listener").set(button, object : DigitalMovableButton.DigitalMovableButtonListener {
                override fun onClick() { clicks++ }
                override fun onLongClick() = Unit
                override fun onRelease() { releases++ }
            })
            touch(button, MotionEvent.ACTION_DOWN, 10f, 10f)
            touch(button, MotionEvent.ACTION_CANCEL, 10f, 10f)
            assertEquals(0, clicks)
            assertEquals(0, releases)
            assertFalse(button.isPressed)
            touch(button, MotionEvent.ACTION_DOWN, 10f, 10f)
            (field(button, "dragTimerRunnable").get(button) as Runnable).run()
            touch(button, MotionEvent.ACTION_CANCEL, 10f, 10f)
            assertEquals(1, clicks)
            assertEquals(1, releases)
            assertFalse(field(button, "confirmedDrag").getBoolean(button))
        }
    }

    @Test fun popupWheelCancelRetiresSelectionBeforeTheNextGesture() {
        withElements(WheelPad.getInitialInfo().apply { put(Element.COLUMN_STRING_ELEMENT_TEXT, "Menu") }) { _, manager, _ ->
            val wheel = manager.elementController!!.elements.single() as WheelPad
            wheel.layout(0, 0, 300, 300)
            touch(wheel, MotionEvent.ACTION_DOWN, 150f, 150f)
            touch(wheel, MotionEvent.ACTION_MOVE, 290f, 150f)
            assertTrue(field(wheel, "isWheelActive").getBoolean(wheel))
            assertTrue(field(wheel, "activeIndex").getInt(wheel) >= 0)
            touch(wheel, MotionEvent.ACTION_CANCEL, 290f, 150f)
            assertFalse(field(wheel, "isWheelActive").getBoolean(wheel))
            assertEquals(-1, field(wheel, "activeIndex").getInt(wheel))
            assertNull(field(wheel, "hoveredGroupButton").get(wheel))
            assertFalse(touch(wheel, MotionEvent.ACTION_DOWN, 290f, 150f))
            assertFalse(touch(wheel, MotionEvent.ACTION_UP, 290f, 150f))
        }
    }

    @Test fun importedGroupCycleIsPrunedAndUiAdditionCannotRecreateIt() {
        withElements(
            GroupButton.getInitialInfo().apply { put(Element.COLUMN_STRING_ELEMENT_VALUE, "-1,2") },
            GroupButton.getInitialInfo().apply { put(Element.COLUMN_STRING_ELEMENT_VALUE, "-1,1") }
        ) { _, manager, _ ->
            val groups = manager.elementController!!.elements.map { it as GroupButton }
            val children = GroupButton::class.java.getDeclaredField("childElementList").apply { isAccessible = true }
            val first = groups.first { (children.get(it) as List<*>).isNotEmpty() }
            val second = (children.get(first) as List<*>).single() as GroupButton
            assertTrue((children.get(second) as List<*>).isEmpty())
            GroupButton::class.java.getDeclaredMethod("addChildElement", Element::class.java).apply { isAccessible = true }
                .invoke(second, first)
            assertTrue((children.get(second) as List<*>).isEmpty())
            first.save()
            second.save()
        }
    }

    @Test fun performanceElementDetachAndReloadReleaseItsListenerAndHeartbeat() {
        withElements(SimplifyPerformance.getInitialInfo()) { game, manager, profile ->
            val controller = manager.elementController!!
            val old = controller.elements.single() as SimplifyPerformance
            val listeners = Game::class.java.getDeclaredField("performanceInfoDisplays").apply { isAccessible = true }
            assertEquals(1, (listeners.get(game) as List<*>).size)
            assertTrue(field(old, "isHeartbeatActive").getBoolean(old))
            val parent = old.parent as FrameLayout
            parent.removeView(old)
            assertTrue((listeners.get(game) as List<*>).isEmpty())
            assertFalse(field(old, "isHeartbeatActive").getBoolean(old))
            parent.addView(old)
            assertEquals(1, (listeners.get(game) as List<*>).size)
            controller.loadAllElement(profile)
            assertTrue(field(old, "destroyed").getBoolean(old))
            assertFalse(field(old, "isHeartbeatActive").getBoolean(old))
            assertEquals(1, (listeners.get(game) as List<*>).size)
            assertNotSame(old, controller.elements.single())
        }
    }

    private fun field(target: Any, name: String) = target.javaClass.getDeclaredField(name).apply { isAccessible = true }

    private fun touch(element: Element, action: Int, x: Float, y: Float): Boolean {
        val now = SystemClock.uptimeMillis()
        return MotionEvent.obtain(now, now, action, x, y, 0).let { event ->
            try { element.onElementTouchEvent(event) } finally { event.recycle() }
        }
    }

    @Suppress("DEPRECATION")
    private fun withElements(vararg values: ContentValues, check: (Game, ControllerManager, Long) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val profile = -System.nanoTime()
        var manager: ControllerManager? = null
        lateinit var game: Game
        try {
            activity.scenario.onActivity { host ->
                val intent = Intent(host, Game::class.java)
                game = instrumentation.newActivity(Game::class.java, host, host.window.decorView.windowToken,
                    host.application, intent, host.packageManager.getActivityInfo(intent.component!!, 0),
                    "Crown regression", null, null, null) as Game
                game.setTheme(host.resources.getIdentifier("StreamTheme", "style", host.packageName))
                fun id(name: String) = host.resources.getIdentifier(name, "id", host.packageName)
                val root = FrameLayout(game).apply {
                    this.id = id("advance_setting_view")
                    addView(FrameLayout(game).apply {
                        this.id = id("layer_2_element")
                        addView(android.view.View(game).apply { this.id = id("element_touch_view") })
                    })
                    addView(FrameLayout(game).apply { this.id = id("super_pages_box") })
                }
                host.setContentView(root)
                val controllerManager = ControllerManager(root, game)
                manager = controllerManager
                controllerManager.superConfigDatabaseHelper!!.insertConfig(ContentValues().apply {
                    put("config_id", profile); put("config_name", "Crown regression")
                })
                values.forEachIndexed { index, value ->
                    controllerManager.superConfigDatabaseHelper!!.insertElement(ContentValues(value).apply {
                        put("config_id", profile); put("element_id", index + 1L)
                    })
                }
                controllerManager.elementController!!.loadAllElement(profile)
            }
            instrumentation.waitForIdleSync()
            activity.scenario.onActivity { check(game, manager!!, profile) }
        } finally {
            activity.scenario.onActivity { host ->
                manager?.let {
                    it.superConfigDatabaseHelper!!.deleteConfig(profile)
                    it.elementController!!.loadAllElement(profile)
                    it.superConfigDatabaseHelper!!.close()
                }
                host.setContentView(FrameLayout(host))
            }
        }
    }
}
