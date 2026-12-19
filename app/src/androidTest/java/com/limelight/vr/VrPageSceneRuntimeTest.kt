package com.limelight.vr

import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.widget.Button
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VrPageSceneRuntimeTest {
    @Test
    fun pageSceneRebuildsActionCardsInsteadOfDrawingThe2dWidgets() {
        onActivity { activity ->
        val root = FrameLayout(activity)
        val legacyButton = Button(activity).apply {
            text = "Host Alpha"
            setOnClickListener { }
            setBackgroundColor(Color.RED)
            isFocusable = true
        }
        root.addView(legacyButton, FrameLayout.LayoutParams(240, 100))
        root.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1280, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(720, android.view.View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1280, 720)

        val bitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        try {
            VrPageScene(activity).drawPage(Canvas(bitmap), root, modal = false)
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            assertTrue("The headset scene must render its own background and cards",
                pixels.count { Color.alpha(it) > 0 } > pixels.size * .65)
            assertEquals("The red 2D button background must not be projected", 0,
                pixels.count { it == Color.RED })
            val footer = pixels.asList().subList(bitmap.width * 648, bitmap.width * 696)
            for (color in listOf(Color.rgb(94, 207, 135), Color.rgb(255, 115, 112), Color.rgb(255, 204, 79))) {
                assertTrue("Page footer must show A, B and Y glyphs", footer.count { it == color } > 50)
            }
            listOf(0 to 0, bitmap.width - 1 to 0, 0 to bitmap.height - 1,
                bitmap.width - 1 to bitmap.height - 1).forEach { (x, y) ->
                assertEquals("The VR scene should preserve all four transparent rounded corners",
                    Color.TRANSPARENT, bitmap.getPixel(x, y))
            }
            assertTrue("The center of the scene should remain visible", Color.alpha(bitmap.getPixel(640, 360)) > 0)
        } finally {
            bitmap.recycle()
        }
        }
    }

    @Test
    fun streamingActivitySceneRemainsTransparentForTheVideoSurface() {
        onActivity { activity ->
        val root = FrameLayout(activity)
        val bitmap = Bitmap.createBitmap(1250, 500, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.TRANSPARENT)
            VrPageScene(activity, isVideoHost = true).drawPage(Canvas(bitmap), root, modal = false)
            assertEquals(Color.TRANSPARENT, bitmap.getPixel(620, 250))
        } finally {
            bitmap.recycle()
        }
        }
    }

    @Test
    fun modalSceneAddsASeparateVrPanelOverTheUnderlyingScene() {
        onActivity { activity ->
        val root = FrameLayout(activity)
        val bitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.TRANSPARENT)
            VrPageScene(activity).drawDialog(Canvas(bitmap), root, .4f)
            assertTrue(Color.alpha(bitmap.getPixel(640, 360)) > 0)
            listOf(0 to 0, bitmap.width - 1 to 0, 0 to bitmap.height - 1,
                bitmap.width - 1 to bitmap.height - 1).forEach { (x, y) ->
                assertEquals("Dialog dimming should stay inside all four rounded corners",
                    Color.TRANSPARENT, bitmap.getPixel(x, y))
            }
        } finally {
            bitmap.recycle()
        }
        }
    }

    @Test
    fun controllerSelectsOffscreenListItemAndRetainsTheCheckedRow() {
        onActivity { activity ->
            val list = android.widget.ListView(activity)
            val names = Array(18) { "Choice $it" }
            list.adapter = android.widget.ArrayAdapter(activity, android.R.layout.simple_list_item_single_choice, names)
            list.choiceMode = android.widget.ListView.CHOICE_MODE_SINGLE
            list.setItemChecked(10, true)
            var clicked = -1
            list.setOnItemClickListener { _, _, index, _ -> clicked = index }
            val actions = VrSceneActions(activity)
            val page = actions.content(list, modal = true)
            assertEquals(18, page.cards.size)
            assertEquals(10, page.initial)
            fun down(key: Int) = actions.onKeyEvent(list, true, android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, key))
            assertTrue(down(VrKeys.BUTTON_R1))
            assertTrue(down(VrKeys.BUTTON_A))
            assertEquals(15, clicked)
            assertEquals(15, list.checkedItemPosition)
            assertEquals("✓", actions.content(list, modal = true).cards[15].status)
        }
    }

    private fun onActivity(block: (ComponentActivity) -> Unit) {
        val scenario = ActivityScenario.launch(ComponentActivity::class.java)
        try { scenario.onActivity { block(it) } } finally { scenario.close() }
    }
}
