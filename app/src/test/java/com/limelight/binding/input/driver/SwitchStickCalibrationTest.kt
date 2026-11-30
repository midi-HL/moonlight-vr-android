package com.limelight.binding.input.driver

import org.junit.Assert.*
import org.junit.Test

class SwitchStickCalibrationTest {
    @Test fun defaultCalibrationPreservesCenterAndBothFullTravelDirections() {
        val calibration = IntArray(3)
        val extents = FloatArray(2)
        SwitchStickCalibration.defaults(calibration, extents)
        assertArrayEquals(intArrayOf(0, 0x800, 0xFFF), calibration)
        assertArrayEquals(floatArrayOf(-1792f, 1792f), extents, 0f)
        assertEquals(0f, SwitchStickCalibration.apply(0x800, calibration[1], extents), 0f)
        assertEquals(-1f, SwitchStickCalibration.apply(0, calibration[1], extents), 0f)
        assertEquals(1f, SwitchStickCalibration.apply(0xFFF, calibration[1], extents), 0f)
        assertArrayEquals(floatArrayOf(-2048f, 2047f), extents, 0f)
        assertEquals(-0.5f, SwitchStickCalibration.apply(0x400, calibration[1], extents), 0f)
        assertEquals(1024f / 2047f, SwitchStickCalibration.apply(0xC00, calibration[1], extents), 0.0001f)
    }
}
