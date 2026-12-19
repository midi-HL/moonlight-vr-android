package com.limelight.vr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import kotlin.math.roundToInt

internal data class VrPanelCaptureFrame(val bitmap: Bitmap, val generation: Long)

/** Captures the application and quick controls separately for the GL thread. */
class VrWindowCapture internal constructor(
    private val source: View,
    private val panel: VrPanelView,
    private val isVideoHost: Boolean,
    private val pageScene: VrPageScene? = null,
    private val showDock: () -> Boolean = { VrSession.enabled },
    private val dialogProvider: () -> View? = { VrSession.activeDialogDecors(source).lastOrNull() },
) {
    internal val hasDock get() = showDock() && (isVideoHost || (pageScene != null && !pageScene.scanner))
    private val handler = Handler(Looper.getMainLooper())
    private val sceneFrames = Frames()
    private val panelFrames = Frames()
    private val sourceLocation = IntArray(2)
    private val dialogLocation = IntArray(2)
    private var stopped = false
    private var paused = false
    private var streamDialog: View? = null
    @Volatile internal var hasStreamDialog: Boolean = false
        private set
    @Volatile internal var hasConnectingScene = false
        private set
    private var lastPanelSettings: VrSettings? = null
    private var lastPanelHeight = 0
    private var lastPanelIndex = -1
    private var lastPanelEditing = false
    private var lastPanelGeneration = -1L
    private var lastPanelStreamDock: Boolean? = null
    private var lastPanelDockSelection: VrDockAction? = null
    private var lastKeyboardLayer: VrKeyboard.Layer? = null
    private var lastDockFocus = -1
    private var reportedDrawFailure = false

    private val tick = object : Runnable {
        override fun run() {
            if (stopped || paused) return
            val width = source.width
            val height = source.height
            if (width > 0 && height > 0) captureScene(width, height)
            capturePanel()
            if (!stopped && !paused) handler.postDelayed(this, FRAME_MS)
        }
    }

    init { markDirty() }

    fun markDirty() {
        if (stopped || paused) return
        lastPanelSettings = null
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    fun stop() {
        stopped = true
        handler.removeCallbacks(tick)
        sceneFrames.close()
        panelFrames.close()
    }

    /** A paused-but-visible Activity keeps its last stereo image, without capturing hidden UI. */
    fun pause() {
        paused = true
        handler.removeCallbacks(tick)
    }

    fun resume() {
        if (stopped) return
        paused = false
        markDirty()
    }

    // Context loss can destroy a GL renderer while this capture remains attached.
    // Drop queued frames, allowing the producer to publish new ones on the next tick.
    fun releasePending() {
        sceneFrames.dropPending()
        panelFrames.dropPending()
        // markDirty is confined to the main thread.
        handler.post {
            lastPanelSettings = null
            markDirty()
        }
    }

    fun consume(): Bitmap? = sceneFrames.consume()
    internal fun consumePanel(): VrPanelCaptureFrame? = panelFrames.consumePanel()
    fun returnScene(bitmap: Bitmap) = sceneFrames.giveBack(bitmap)
    fun returnPanel(bitmap: Bitmap) = panelFrames.giveBack(bitmap)

    /** A transient GL error needs a fresh image even if the selected key did not change.
     * Invalidate on main and leave the normal capture tick in charge of pacing retries. */
    internal fun retryPanel(generation: Long) {
        handler.post {
            if (!stopped && lastPanelGeneration == generation) lastPanelSettings = null
        }
    }

    private fun captureScene(width: Int, height: Int) {
        if (pageScene != null) {
            val top = dialogProvider()?.let { decor ->
                VrSession.captureFloatingWindows(source).lastOrNull()?.takeIf { it.decor === decor }
                    ?: VrSession.CapturedFloatingWindow(decor, 1f, 0f)
            }
            // The foreground stream's modal gets a separate lower tool plane.
            streamDialog = if (isVideoHost) top?.decor else null
            hasStreamDialog = streamDialog != null
            hasConnectingScene = isVideoHost && pageScene.connecting
            val image = if (isVideoHost && !hasConnectingScene) sceneFrames.obtain(480, 800)
                else sceneFrames.obtain(1600, 900)
            image.eraseColor(Color.TRANSPARENT)
            try {
                val target = Canvas(image)
                if (isVideoHost || top == null) pageScene.drawPage(target, source, false)
                else pageScene.drawDialog(target, top.decor, top.dimAmount)
                sceneFrames.publish(image)
                reportedDrawFailure = false
            } catch (e: IllegalArgumentException) {
                sceneFrames.giveBack(image)
                if (!reportedDrawFailure) Log.w(TAG, "VR scene draw failed", e)
                reportedDrawFailure = true
            }
            return
        }
        val scale = minOf(1f, MAX_SCENE_EDGE.toFloat() / maxOf(width, height))
        val bitmap = sceneFrames.obtain((width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1))
        val canvas = Canvas(bitmap)
        canvas.drawColor(0, PorterDuff.Mode.CLEAR)
        try {
            // SurfaceView pixels never enter a software Canvas. Do not change its
            // visibility to exclude it: that can tear down the producer Surface.
            canvas.scale(scale, scale)
            source.draw(canvas)
            source.getLocationOnScreen(sourceLocation)
            VrSession.captureFloatingWindows(source).forEach { floating ->
                val dialog = floating.decor
                dialog.getLocationOnScreen(dialogLocation)
                if (floating.dimAmount > 0f) {
                    canvas.drawColor(Color.argb((floating.dimAmount * 255f).roundToInt(), 0, 0, 0))
                }
                val opacity = (floating.alpha * 255f).roundToInt()
                val checkpoint = if (opacity < 255) {
                    canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), opacity)
                } else canvas.save()
                try {
                    canvas.translate((dialogLocation[0] - sourceLocation[0]).toFloat(),
                        (dialogLocation[1] - sourceLocation[1]).toFloat())
                    dialog.draw(canvas)
                } finally {
                    canvas.restoreToCount(checkpoint)
                }
            }
            sceneFrames.publish(bitmap)
            reportedDrawFailure = false
        } catch (failure: IllegalArgumentException) {
            // Device/profile-specific hardware bitmaps may reject a software canvas.
            sceneFrames.giveBack(bitmap)
            if (!reportedDrawFailure) Log.w(TAG, "Unable to draw a VR window frame", failure)
            reportedDrawFailure = true
        }
    }

    private fun capturePanel() {
        // The bitmap cache can outlive a theme preference change. Refresh the palette
        // before the equality fast path so detached VR controls repaint immediately.
        if (panel.refreshPalette()) lastPanelSettings = null
        val state = VrSession.panelSnapshot
        if (hasConnectingScene && streamDialog == null && !state.open) {
            lastPanelSettings = null
            return
        }
        val dialog = streamDialog
        if (isVideoHost && dialog != null && pageScene != null && !state.open) {
            // Rebuild the foreground dialog below the video. Keep telemetry on the right.
            lastPanelSettings = null
            val bitmap = panelFrames.obtain(1600, 900)
            bitmap.eraseColor(Color.TRANSPARENT)
            pageScene.drawDialog(Canvas(bitmap), dialog, 0f)
            panelFrames.publish(bitmap, state.generation)
            lastPanelHeight = 900
            lastPanelGeneration = state.generation
            lastDockFocus = -1
            return
        }
        val staticStreamDock = !state.open && hasDock
        val home = if (staticStreamDock && !isVideoHost) pageScene else null
        val dockFocus = home?.actions?.dock?.takeIf { it.focused }?.selectedIndex ?: -1
        if (!state.open && !staticStreamDock) {
            lastPanelSettings = null
            return
        }
        val settings = VrSession.settings
        val index = VrSession.selectedIndex
        val editing = VrSession.editing
        val panelTool = state.tool ?: if (staticStreamDock) VrTool.DOCK else if (pageScene != null) VrTool.SETTINGS else null
        val aspect = if (panelTool == null && source.width > source.height && source.height > 0) {
            source.width.toFloat() / source.height
        } else VrScreenGeometry.DEFAULT_ASPECT
        val width = if (panelTool == null) PANEL_WIDTH else VrToolGeometry.WIDTH_PX
        val height = when (panelTool) {
            null -> (PANEL_WIDTH / aspect).roundToInt().coerceAtLeast(1)
            VrTool.DOCK -> VrToolGeometry.DOCK_HEIGHT_PX
            else -> VrToolGeometry.HEIGHT_PX
        }
        val dockSelection = VrSession.streamTools?.dockAction
        val keyboardLayer = VrSession.streamTools?.keyboard?.layer
        if (dockFocus == lastDockFocus && height == lastPanelHeight && settings == lastPanelSettings && index == lastPanelIndex &&
            editing == lastPanelEditing && state.generation == lastPanelGeneration &&
            staticStreamDock == lastPanelStreamDock && dockSelection == lastPanelDockSelection &&
            keyboardLayer == lastKeyboardLayer) return
        val bitmap = panelFrames.obtain(width, height)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0, PorterDuff.Mode.CLEAR)
        when (panelTool) {
            VrTool.DOCK -> if (home != null) home.drawDock(canvas) else panel.drawDock(canvas,
                if (state.open) checkNotNull(VrSession.streamTools).dockAction else null)
            VrTool.KEYBOARD -> panel.drawKeyboard(canvas, checkNotNull(VrSession.streamTools?.keyboard))
            VrTool.SETTINGS -> panel.drawStreamSettings(canvas, settings, index, editing)
            null -> {
                panel.layoutFor(width, height)
                panel.drawInto(canvas, settings, index, editing)
            }
        }
        panelFrames.publish(bitmap, state.generation)
        lastDockFocus = dockFocus
        lastPanelHeight = height
        lastPanelSettings = settings
        lastPanelIndex = index
        lastPanelEditing = editing
        lastPanelGeneration = state.generation
        lastPanelStreamDock = staticStreamDock
        lastPanelDockSelection = dockSelection
        lastKeyboardLayer = keyboardLayer
    }

    // Each bitmap is owned by just one thread. GL returns it after the upload.
    private class Frames {
        private data class PendingFrame(val bitmap: Bitmap, val panelGeneration: Long?)

        private var pending: PendingFrame? = null
        private var reusable: Bitmap? = null
        private var closed = false

        @Synchronized fun obtain(w: Int, h: Int): Bitmap {
            val bitmap = reusable
            reusable = null
            if (bitmap != null) {
                if (bitmap.width == w && bitmap.height == h) return bitmap
                bitmap.recycle()
            }
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }

        @Synchronized fun publish(bitmap: Bitmap, panelGeneration: Long? = null) {
            pending?.let { giveBack(it.bitmap) }
            pending = PendingFrame(bitmap, panelGeneration)
        }

        @Synchronized fun consume(): Bitmap? = pending.also { pending = null }?.bitmap

        @Synchronized fun consumePanel(): VrPanelCaptureFrame? {
            val frame = pending ?: return null
            pending = null
            val generation = checkNotNull(frame.panelGeneration) { "Panel frame is missing its generation" }
            return VrPanelCaptureFrame(frame.bitmap, generation)
        }

        @Synchronized fun giveBack(bitmap: Bitmap) {
            if (closed) bitmap.recycle() else {
                reusable?.recycle()
                reusable = bitmap
            }
        }

        @Synchronized fun dropPending() {
            pending?.let { giveBack(it.bitmap) }
            pending = null
        }

        @Synchronized fun close() {
            closed = true
            pending?.bitmap?.recycle()
            reusable?.recycle()
            pending = null
            reusable = null
        }
    }

    private companion object {
        const val TAG = "VrWindowCapture"
        const val FRAME_MS = 66L
        const val MAX_SCENE_EDGE = 1920
        const val PANEL_WIDTH = 1024
    }
}
