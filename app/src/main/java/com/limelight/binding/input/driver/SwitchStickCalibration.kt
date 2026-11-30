package com.limelight.binding.input.driver

internal object SwitchStickCalibration {
    fun defaults(calibration: IntArray, extents: FloatArray) {
        calibration[0] = 0x000
        calibration[1] = 0x800
        calibration[2] = 0xFFF
        extents[0] = -0x700.toFloat()
        extents[1] = 0x700.toFloat()
    }

    fun apply(value: Int, center: Int, extents: FloatArray): Float {
        val offset = (if (value < 0) value + 0x1000 else value) - center
        if (offset < extents[0]) {
            extents[0] = offset.toFloat()
            return -1f
        }
        if (offset > extents[1]) {
            extents[1] = offset.toFloat()
            return 1f
        }
        if (offset == 0) return 0f
        val divisor = extents[if (offset > 0) 1 else 0]
        if (kotlin.math.abs(divisor) < 0.0001f) return 0f
        return if (offset > 0) offset / divisor else -offset / divisor
    }
}
