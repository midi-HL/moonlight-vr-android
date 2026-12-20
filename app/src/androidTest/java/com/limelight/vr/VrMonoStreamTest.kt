package com.limelight.vr

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.Surface
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.binding.video.PerformanceInfo
import java.io.File
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** A generated edge chart goes through SurfaceTexture, OES and the actual mono renderer. */
@RunWith(AndroidJUnit4::class)
class VrMonoStreamTest {
    private fun checkRectangle(frame: Bitmap, aspect: Float): Int {
        val rows = (0 until frame.height).mapNotNull { y ->
            val x = (0 until frame.width).filter { column ->
                val p = frame.getPixel(column, y)
                Color.red(p) > 190 && Color.green(p) < 115 && Color.blue(p) < 65
            }
            if (x.size < 4 || x.last() - x.first() < frame.width / 3) null
            else Triple(y, x.first(), x.last())
        }
        val top = rows.first()
        val bottom = rows.last()
        assertTrue("Clipped video", top.first > 0 && bottom.first < frame.height - 1)
        assertEquals("Left edge", top.second.toDouble(), bottom.second.toDouble(), 2.0)
        assertEquals("Right edge", top.third.toDouble(), bottom.third.toDouble(), 2.0)
        assertEquals("Video width/height", aspect,
            (top.third - top.second + 1).toFloat() / (bottom.first - top.first + 1), .035f)
        return bottom.first
    }

    private fun focusTop(frame: Bitmap, palette: VrPalette): Int? {
        // This single-column sheet has no text in the middle of the row. Require both
        // horizontal strokes and the selected fill, even if the video matches the accent.
        val center = frame.width / 2
        val halfSpan = frame.width / 12
        fun stripe(y: Int, expected: Int): Boolean =
            (center - halfSpan until center + halfSpan).all { x ->
                val pixel = frame.getPixel(x, y)
                abs(Color.red(pixel) - Color.red(expected)) <= 16 &&
                    abs(Color.green(pixel) - Color.green(expected)) <= 16 &&
                    abs(Color.blue(pixel) - Color.blue(expected)) <= 16
            }

        // Scan the whole frame so an overlapping dialog still fails the position check.
        // Anti-aliasing can make one border occupy several adjacent rows. Group each
        // border first, then return the first row of the upper group rather than the
        // last row of it. This keeps the position assertion anchored to the real edge.
        val strokes = (0 until frame.height).filter { stripe(it, palette.accent) }
        val runs = buildList<IntRange> {
            for (row in strokes) {
                val previous = lastOrNull()
                if (previous != null && row == previous.last + 1) {
                    removeAt(lastIndex)
                    add(previous.first..row)
                } else {
                    add(row..row)
                }
            }
        }
        val inset = maxOf(2, frame.height / 180) // Skip the filtered edge pixels.
        return runs.zipWithNext().firstOrNull { (top, bottom) ->
            bottom.first - top.last > 2 * inset &&
                (top.last + 1 until bottom.first).all { stripe(it, palette.selected) }
        }?.first?.first
    }

    @Test fun fullWidthAtBothSourceRatios() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val scenario = ActivityScenario.launch(ComponentActivity::class.java)
        var mono: VrMonoView? = null
        var dialog: android.view.View? = null
        val info = PerformanceInfo().apply {
            initialWidth = 1600
            initialHeight = 900
            renderedFps = 60f
            receivedFps = 60f
            bandWidth = "20 Mbps"
            rttInfo = (8L shl 32) or 2L
            decodeTimeMs = 4.5f
        }
        val width = java.util.concurrent.atomic.AtomicInteger(1600)
        try {
            scenario.onActivity { host ->
                @Suppress("DEPRECATION")
                host.window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
                    android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                val page = VrPageScene(host, isVideoHost = true, performance = { info })
                mono = VrMonoView(host, host.window.decorView, true, page,
                    aspect = { width.get() / 900f }, showDock = { true }, dialog = { dialog }).also { host.setContentView(it) }
            }
            val limit = SystemClock.elapsedRealtime() + 15000
            while (VrVideoSurfaceRegistry.currentTexture() == null && SystemClock.elapsedRealtime() < limit) {
                SystemClock.sleep(80)
            }
            val texture = checkNotNull(VrVideoSurfaceRegistry.currentTexture())
            var previousWidth = 0
            for (w in listOf(1600, 2100)) {
                width.set(w)
                scenario.onActivity { info.initialWidth = w }
                texture.setDefaultBufferSize(w, 900)
                val surface = Surface(texture)
                try {
                    val c = surface.lockCanvas(null)
                    try {
                        c.drawColor(Color.rgb(36, 98, 176))
                        val brush = Paint().apply { color = Color.rgb(255, 68, 16) }
                        c.drawRect(0f, 0f, 60f, 900f, brush)
                        c.drawRect(w-60f, 0f, w.toFloat(), 900f, brush)
                        brush.color = Color.WHITE
                        brush.textSize = 64f
                        brush.textAlign = Paint.Align.CENTER
                        c.drawText("TEST   ${w/100}:9", w/2f, 434f, brush)
                    } finally { surface.unlockCanvasAndPost(c) }
                } finally { surface.release() }
                SystemClock.sleep(1600)
                val frame = checkNotNull(inst.uiAutomation.takeScreenshot())
                try {
                    val dir = File(inst.targetContext.filesDir, "vr-screens").apply { mkdirs() }
                    File(dir, "stream-test-${w/100}x9.png").outputStream().use {
                        assertTrue(frame.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                    checkRectangle(frame, w / 900f)
                    val cy = frame.height / 2
                    val edges = (0 until frame.width).filter { x ->
                        val p = frame.getPixel(x, cy)
                        Color.red(p) > 190 && Color.green(p) < 115 && Color.blue(p) < 65
                    }
                    assertTrue("Missing left/right edge markers", edges.isNotEmpty() &&
                        edges.first() < frame.width / 3 && edges.last() > 2 * frame.width / 3)
                    val span = edges.last() - edges.first() + 1
                    val height = (0 until frame.height).count { y ->
                        val p = frame.getPixel(frame.width * 2 / 5, y)
                        Color.blue(p) > 135 && Color.red(p) < 85 && Color.green(p) in 65..135
                    }
                    assertEquals("Source aspect", w / 900f, span.toFloat() / height, .17f)
                    if (previousWidth != 0) assertEquals("Same width", previousWidth.toDouble(), span.toDouble(), 15.0)
                    previousWidth = span
                } finally { frame.recycle() }
                lateinit var palette: VrPalette
                scenario.onActivity { host ->
                    palette = VrPalette(host)
                    dialog = android.widget.FrameLayout(host).apply {
                        setTag(com.limelight.R.id.vr_sheet_model, VrSheet {
                            VrScenePage("test-menu", "Streaming", listOf(
                                VrSceneCard("rate", "Bitrate", status = "20 Mbps"),
                                VrSceneCard("resolution", "Resolution", status = "$w × 900"),
                                VrSceneCard("frames", "Frame rate", status = "60 FPS")
                            ))
                        })
                    }
                    mono?.capture?.markDirty()
                }
                SystemClock.sleep(1100)
                val menu = checkNotNull(inst.uiAutomation.takeScreenshot())
                try {
                    val dir = File(inst.targetContext.filesDir, "vr-screens")
                    File(dir, "stream-menu-${w/100}x9.png").outputStream().use {
                        assertTrue(menu.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                    val bottom = checkRectangle(menu, w / 900f)
                    val focus = checkNotNull(focusTop(menu, palette)) {
                        "Missing focus outline at ${w}x900, accent=${palette.accent.toUInt().toString(16)}"
                    }
                    assertTrue("Dialog focus must be below the stream, bottom=$bottom focus=$focus",
                        focus > bottom + 3)
                } finally { menu.recycle() }
                scenario.onActivity { dialog = null; mono?.capture?.markDirty() }
            }
        } finally {
            scenario.onActivity {
                mono?.let { view -> view.release(); (view.parent as? ViewGroup)?.removeView(view) }
            }
            scenario.close()
        }
    }
}
