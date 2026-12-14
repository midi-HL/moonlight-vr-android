package com.limelight.vr

import com.google.cardboard.proto.CardboardDevice.DeviceParams
import kotlin.math.roundToInt

/** Cardboard V2 (I/O 2015). UI lengths are millimetres, protobuf lengths are metres. */
data class VrViewerProfile(
    val ipdMm: Float = 63.9f,
    val screenToLensMm: Float = 39.3f,
    val trayToLensMm: Float = 35f,
    val centered: Boolean = false,
    val k1: Float = 0.33582564f,
    val k2: Float = 0.55348791f,
) {
    companion object {
        val V2 = VrViewerProfile()
        const val FOV_CAP = 50f
        const val MIN_IPD = 55f
        const val MAX_IPD = 72f
        const val MIN_SCREEN_TO_LENS = 34f
        const val MAX_SCREEN_TO_LENS = 46f
        const val MIN_TRAY = 28f
        const val MAX_TRAY = 42f
        const val MM_STEP = 0.5f
        const val COEFFICIENT_STEP = 0.01f

        /** Preserve off-grid calibrations and allow both end stops in the 2D editor. */
        internal fun snapMilli(value: Int, anchor: Int, step: Int, min: Int, max: Int): Int {
            if (value <= min) return min
            if (value >= max) return max
            val steps = ((value - anchor).toFloat() / step).roundToInt()
            return (anchor + steps * step).coerceIn(min, max)
        }
    }

    fun sanitized() = copy(
        ipdMm = ipdMm.bounded(MIN_IPD, MAX_IPD, V2.ipdMm),
        screenToLensMm = screenToLensMm.bounded(MIN_SCREEN_TO_LENS, MAX_SCREEN_TO_LENS, V2.screenToLensMm),
        trayToLensMm = trayToLensMm.bounded(MIN_TRAY, MAX_TRAY, V2.trayToLensMm),
        k1 = k1.bounded(0f, 0.5f, V2.k1),
        k2 = k2.bounded(0f, 1f, V2.k2),
    )

    // The integer sliders cannot represent the calibrated coefficients exactly.
    // Reserve their rounded milli values for V2 so unrelated saves never degrade the profile.
    private fun Float.bounded(min: Float, max: Float, default: Float): Float {
        if (!isFinite()) return default
        val milli = (coerceIn(min, max) * 1000).roundToInt()
        return if (milli == (default * 1000).roundToInt()) default else milli / 1000f
    }

    internal fun toDeviceParams(): DeviceParams {
        val profile = sanitized()
        return DeviceParams.newBuilder()
            .setVendor("Google")
            .setModel("Cardboard V2")
            .setPrimaryButton(DeviceParams.ButtonType.INDIRECT_TOUCH)
            .setInterLensDistance(profile.ipdMm / 1000f)
            .setScreenToLensDistance(profile.screenToLensMm / 1000f)
            .setVerticalAlignment(if (profile.centered) DeviceParams.VerticalAlignmentType.CENTER
                else DeviceParams.VerticalAlignmentType.BOTTOM)
            // Older SDKs also require 0.035 m for CENTER. Retain the user's BOTTOM calibration.
            .setTrayToLensDistance(if (profile.centered) 0.035f else profile.trayToLensMm / 1000f)
            .addDistortionCoefficients(profile.k1)
            .addDistortionCoefficients(profile.k2)
            .apply { repeat(4) { addLeftEyeFieldOfViewAngles(FOV_CAP) } }
            .build()
    }
}
