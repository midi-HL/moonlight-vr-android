package com.limelight.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeekBarNumberTest {
    @Test fun bitratePreservesKilobitPrecisionIncludingBounds() {
        fun bitrate(text: String) = parseSeekBarNumber(text, 1000, 500, 800000)
        assertEquals(500, bitrate("0.5"))
        assertEquals(10451, bitrate("10,451"))
        assertEquals(800000, bitrate("800"))
        for (invalid in listOf("0.499", "10.4511", "800.001", "NaN", "Infinity", "")) {
            assertNull(invalid, bitrate(invalid))
        }
    }

    @Test fun fecRejectsFractionalPercentages() {
        assertEquals(0, parseSeekBarNumber("0", 1, 0, 100))
        assertEquals(20, parseSeekBarNumber("20", 1, 0, 100))
        for (invalid in listOf("-1", "10.1", "101")) {
            assertNull(invalid, parseSeekBarNumber(invalid, 1, 0, 100))
        }
    }
}
