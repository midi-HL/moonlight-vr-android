package com.limelight.vr

import android.app.Activity
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.View
import com.limelight.Game
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** A full-window camera for the same GL scene, without constructing the arm64 Cardboard SDK. */
// Created only by VrOverlayHost with a live decor and a scene. XML inflation cannot supply them.
@android.annotation.SuppressLint("ViewConstructor")
internal class VrMonoView(
    activity: Activity,
    decor: View,
    isVideoHost: Boolean = activity is Game,
    val scene: VrPageScene = VrPageScene(activity, VrSceneActions(activity, VrSession.homeDockSnapshot), isVideoHost),
    aspect: () -> Float = VrVideoSurfaceRegistry::videoAspect,
    showDock: () -> Boolean = { VrSession.enabled },
    dialog: () -> View? = { VrSession.activeDialogDecors(decor).lastOrNull() },
) : GLSurfaceView(activity) {
    val capture = VrWindowCapture(decor, VrPanelView(activity), isVideoHost, scene, showDock, dialog)
    private val theater = VrTheaterRenderer(capture, isVideoHost, aspect)

    init {
        setEGLContextClientVersion(2)
        setZOrderOnTop(true)
        keepScreenOn = true
        setRenderer(object : GLSurfaceView.Renderer {
            private val projection = FloatArray(16)
            private val center = VrMatrix4.identity()

            override fun onSurfaceCreated(gl: GL10, config: EGLConfig) = theater.onSurfaceCreated(config)

            override fun onSurfaceChanged(gl: GL10, width: Int, height: Int) {
                GLES20.glViewport(0, 0, width, height)
                val ratio = width.coerceAtLeast(1).toFloat() / height.coerceAtLeast(1)
                val y = maxOf(if (isVideoHost) .079f else .071f, .088f / ratio)
                Matrix.frustumM(projection, 0, -ratio * y, ratio * y, -y + .010f, y + .010f, .1f, 100f)
            }

            override fun onDrawFrame(gl: GL10) {
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                theater.beginFrame(null)
                theater.drawView(center, projection)
            }
        })
    }

    fun release() {
        capture.stop()
        queueEvent { theater.release() }
        onPause()
    }
}
