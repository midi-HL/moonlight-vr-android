package com.limelight.vr

import android.content.Context
import android.util.Log
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import com.google.cardboard.sdk.CardboardView

/**
 * Google Cardboard stereo view hosted inside EVERY Activity's decor. Keeping it
 * in the same Activity (rather than a separate VR Activity) is what lets the
 * home page, settings and dialogs stay live and navigable while VR is on.
 *
 * setZOrderOnTop(true) is applied ONCE in init, before the GL surface exists.
 * Re-applying it after surface creation forces a re-creation that can leave a
 * transparent GL layer on some devices (documented failure in OpenNOW-VR).
 * The 2D SurfaceViews are deliberately left alive behind the GL layer.
 */
class VrTheaterView(context: Context, private val decor: View, private val isVideoHost: Boolean) : CardboardView(context) {
    companion object { private const val TAG = "VrTheaterView" }

    private var requestedProfile = VrSession.settings.viewer
    private val viewerApi = VrCardboardViewApi.install(this, requestedProfile)
    val panelView = VrPanelView(context)
    private val pageScene = (context as? android.app.Activity)?.let { activity ->
        VrPageScene(activity, VrSceneActions(activity, VrSession.homeDockSnapshot), isVideoHost)
    }
    private val capture = VrWindowCapture(decor, panelView, isVideoHost, pageScene)
    private val renderer = VrTheaterRenderer(capture, isVideoHost)
    private val worldCenter = VrSession.worldCenter
    private val trackerReadiness = VrTrackerReadiness(context)
    private var resumed = false
    private var released = false
    private var presentationActive = true

    init {
        promoteGlSurface()
        @Suppress("DEPRECATION")
        val trackerDisplay = (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
        renderer.configureTrackerReadiness(trackerReadiness::matches, { trackerDisplay.rotation })
        renderer.shareCenter(worldCenter)
        worldCenter.activate(renderer)
        setRenderer(renderer)
        setKeepScreenOn(true)
        setStereoRenderMode(!VrSession.settings.singleEyeTestMode)
        hideTouchOverlay()
        addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                removeOnAttachStateChangeListener(this)
                Log.i(TAG, "attached: onResume")
                syncViewerProfile()
                onResume()
                trackerReadiness.resume()
                resumed = true
                if (presentationActive) capture.resume() else capture.pause()
            }
            override fun onViewDetachedFromWindow(v: View) = Unit
        })
    }

    private fun promoteGlSurface() {
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child is SurfaceView) {
                child.setZOrderOnTop(true)
                Log.i(TAG, "promoted GL SurfaceView child #$i")
            }
        }
    }

    /** Cardboard's 2D touch overlay is useless with a headset on; keep it hidden. */
    private fun hideTouchOverlay() {
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child !is SurfaceView) child.visibility = View.GONE
        }
    }

    fun markDirty() {
        if (!released && resumed && presentationActive) capture.markDirty()
    }

    fun setSingleEyeTestMode(enabled: Boolean) {
        if (!released) setStereoRenderMode(!enabled)
    }

    internal fun onPageKeyEvent(event: android.view.KeyEvent, modal: Boolean): Boolean {
        if (released || !VrSession.enabled) return false
        val top = VrSession.activeDialogDecors(decor).lastOrNull()
        if (modal && top == null) return false
        return pageScene?.actions?.onKeyEvent(top ?: decor, top != null, event) == true
    }

    /** Keep the visible stereo surface/tracker through onPause; onStop owns final teardown. */
    fun pausePresentation() {
        worldCenter.deactivate(renderer)
        presentationActive = false
        capture.pause()
    }

    private fun syncViewerProfile() {
        val current = VrSession.settings.viewer
        if (requestedProfile == current) return
        requestedProfile = current
        // loadDeviceParams also sets the SDK dirty flag. Its next frame rebuilds
        // the stereo FBO, eye offsets and meshes before either eye is drawn.
        queueEvent {
            viewerApi.profile = current
            loadDeviceParams()
        }
    }

    fun resumePresentation() {
        if (released) return
        worldCenter.activate(renderer)
        presentationActive = true
        syncViewerProfile()
        if (resumed) capture.resume()
    }

    fun recenter() = worldCenter.request(renderer)

    fun release() {
        if (released) return
        released = true
        worldCenter.deactivate(renderer)
        Log.i(TAG, "release: onDestroy")
        trackerReadiness.pause()
        capture.stop()
        shutdownCalled()
        if (resumed) {
            queueEvent { renderer.release() }
            onPause()
            resumed = false
        }
        onDestroy()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        hideTouchOverlay()
    }

    override fun draw(canvas: android.graphics.Canvas) {
        // A bitmap capture must not include Cardboard or punch its SurfaceView
        // hole through the captured Android UI. Keep the real Surface visible.
        if (canvas.isHardwareAccelerated) super.draw(canvas)
    }

    override fun onDetachedFromWindow() {
        trackerReadiness.pause()
        capture.stop()
        super.onDetachedFromWindow()
    }
}
