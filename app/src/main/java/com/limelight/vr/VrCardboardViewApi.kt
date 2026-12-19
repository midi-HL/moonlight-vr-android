package com.limelight.vr

import android.content.Context
import com.google.cardboard.sdk.CardboardView
import com.google.cardboard.sdk.CardboardViewApi
import com.google.cardboard.sdk.LensDistortion

/**
 * The vendored CardboardView.updateDeviceParams() is private and takes no arguments.
 * It calls loadDeviceParams() before recreating both Eyes and uploading both meshes.
 * Supply the profile at that point, without overwriting the SDK's shared QR profile.
 */
internal class VrCardboardViewApi private constructor(context: Context, var profile: VrViewerProfile) :
    CardboardViewApi(context) {

    companion object {
        // Each SDK view owns a separate EKF with its own yaw origin. Keep only the pose
        // source session-wide. Lens distortion and GL resources stay on the owning view.
        private var tracking: CardboardViewApi? = null
        private val readers = mutableSetOf<VrCardboardViewApi>()

        fun endTrackingSession() = synchronized(readers) {
            readers.clear()
            tracking?.close()
            tracking = null
        }

        fun install(view: CardboardView, profile: VrViewerProfile): VrCardboardViewApi {
            // This AAR has no API setter. Replace it once before setRenderer starts GL.
            // app/proguard-rules.pro keeps the SDK classes and fields in both builds.
            val field = CardboardView::class.java.getDeclaredField("cardboardViewApi").apply {
                isAccessible = true
            }
            val original = field.get(view) as CardboardViewApi
            val api = VrCardboardViewApi(view.context, profile)
            field.set(view, api)
            original.close()
            return api
        }
    }

    private var lens: LensDistortion? = null
    private var applied: VrViewerProfile? = null
    private val application = context.applicationContext

    override fun resumeHeadTracker() {
        synchronized(readers) {
            val source = tracking ?: CardboardViewApi(application).also { tracking = it }
            if (readers.add(this) && readers.size == 1) source.resumeHeadTracker()
        }
    }

    override fun pauseHeadTracker() {
        synchronized(readers) {
            if (readers.remove(this) && readers.isEmpty()) tracking?.pauseHeadTracker()
        }
    }

    override fun getPose(position: FloatArray, orientation: FloatArray) {
        synchronized(readers) { tracking?.getPose(position, orientation) }
    }

    override fun setScreenParams(width: Int, height: Int) {
        super.setScreenParams(width, height)
        applied = null
    }

    // GL thread only. Cardboard supplies the full surface pixel extent, and its native
    // screenparams/ScreenParamsUtils reads DisplayMetrics.xdpi/ydpi from this display.
    override fun loadDeviceParams() {
        if (applied == profile || screenParamsWidth <= 0 || screenParamsHeight <= 0) return
        val replacement = LensDistortion(profile.toDeviceParams().toByteArray(),
            screenParamsWidth, screenParamsHeight)
        lens?.close()
        lens = replacement
        applied = profile
    }

    override fun getDistortionMesh(eye: Int) = checkNotNull(lens).getDistortionMesh(eye)

    override fun getEyeFromHeadMatrix(eye: Int, matrix: FloatArray) {
        checkNotNull(lens).getEyeFromHeadMatrix(eye, matrix)
    }

    override fun getEyeProjectionMatrix(eye: Int, near: Float, far: Float, matrix: FloatArray) {
        checkNotNull(lens).getEyeProjectionMatrix(eye, near, far, matrix)
    }

    override fun getFieldOfViewParamsLeft() = VrViewerProfile.FOV_CAP
    override fun getFieldOfViewParamsRight() = VrViewerProfile.FOV_CAP
    override fun getFieldOfViewParamsBottom() = VrViewerProfile.FOV_CAP
    override fun getFieldOfViewParamsTop() = VrViewerProfile.FOV_CAP

    override fun close() {
        pauseHeadTracker()
        lens?.close()
        lens = null
        applied = null
        super.close()
    }
}
