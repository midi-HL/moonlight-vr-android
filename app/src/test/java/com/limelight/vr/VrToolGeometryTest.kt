package com.limelight.vr

import kotlin.math.atan2
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VrToolGeometryTest {
    private val scales = listOf(VrSettings.MIN_SCALE, 1f, 1.2f, VrSettings.MAX_SCALE)
    private val distances = listOf(VrSettings.MIN_DISTANCE, 2.2f, VrSettings.MAX_DISTANCE)
    private val aspects = listOf(1.01f, 4f / 3, 16f / 9, 21f / 9)

    private fun degrees(radians: Float) = Math.toDegrees(radians.toDouble())

    // Measure the emitted vertices, not the layout's pitch or halfHeightAngle.
    private fun pitches(points: FloatArray, rotation: FloatArray = VrMatrix4.identity()) =
        (points.indices step 3).map { i ->
            val y = points[i + 1]
            val z = points[i + 2]
            val ry = rotation[5] * y + rotation[9] * z
            val rz = rotation[6] * y + rotation[10] * z
            degrees(atan2(-ry, -rz))
        }

    @Test
    fun bothToolsMoveOutwardAndClearEveryScreenColumnAndFittedVideo() {
        for (aspect in aspects) for (distance in distances) for (curve in listOf(0f, .5f, 1f)) {
            for (dock in listOf(false, true)) {
                var previousTop = 0.0
                for (scale in scales) {
                    val screen = VrScreenGeometry.build(scale, distance, 0f, curve, aspect)
                    val tool = VrToolGeometry.build(screen, dock)
                    val top = pitches(tool.positions).min()
                    assertTrue("Increasing scale must move the tool below its old position", top > previousTop)
                    previousTop = top
                    assertEquals(3.0, top - pitches(screen.positions).max(), 0.001)
                    for (videoAspect in listOf(9f / 16, 16f / 9, 32f / 9)) {
                        val video = VrScreenGeometry.buildFittedVideo(scale, distance, curve, aspect, videoAspect)
                        assertTrue("Fitted video must stay above the gap", top - pitches(video.positions).max() >= 2.999)
                    }
                }
            }
        }
    }

    @Test
    fun physicalSizeAndAngularWidthRemainConstantFromBothEyes() {
        for (dock in listOf(false, true)) for (scale in scales) for (distance in distances) {
            for (curve in listOf(0f, 1f)) {
                val screen = VrScreenGeometry.build(scale, distance, 0f, curve, 4f / 3)
                val p = VrToolGeometry.build(screen, dock).positions
                assertEquals(12, p.size)
                // GL triangle strip order is bottom-left, top-left, bottom-right, top-right.
                assertEquals(p[0], p[3], 0f)
                assertEquals(p[6], p[9], 0f)
                assertEquals(-p[0], p[6], 0f)
                val radius = hypot((p[1] + p[4]) / 2, (p[2] + p[5]) / 2)
                val height = hypot(p[4] - p[1], p[5] - p[2])
                assertEquals(1.55f, radius, 0.00001f)
                assertEquals(if (dock) 5f else 2.5f, (p[6] - p[0]) / height, 0.0001f)
                assertEquals(52.0, degrees(atan2(p[6], radius) - atan2(p[0], radius)), 0.001)
                for (ipd in listOf(VrViewerProfile.MIN_IPD, VrViewerProfile.MAX_IPD)) {
                    val offset = ipd / 2000f
                    fun eyeWidth(x: Float) = degrees(atan2(p[6] - x, radius) - atan2(p[0] - x, radius))
                    assertEquals(eyeWidth(-offset), eyeWidth(offset), 0.0001)
                    // An eye offset narrows the visual angle slightly compared with the midpoint.
                    assertEquals(52.0, eyeWidth(offset), 0.03)
                }
            }
        }
    }

    @Test
    fun sharedLiftPreservesGapAndKeepsLargeCurvedScreenControlsReachable() {
        val screen = VrScreenGeometry.build(VrSettings.MAX_SCALE, VrSettings.MIN_DISTANCE, 0f, 1f, 4f / 3)
        for (dock in listOf(false, true)) {
            val layout = VrToolGeometry.build(screen, dock)
            assertEquals(layout.lift, layout.liftFor(0f), 0.00001f)
            for ((sensitivity, expectedPitch) in listOf(0f to 17.0, .25f to 21.5, 1f to 35.0, 2f to 35.0)) {
                val lift = VrMatrix4.rotation(1f, 0f, 0f, layout.liftFor(sensitivity))
                val visible = pitches(layout.positions, lift)
                assertEquals(expectedPitch, visible.average(), 0.001)
                assertTrue(visible.min() > 0.0)
                assertTrue(visible.max() < 50.0)
                val lookDown = VrMatrix4.rotation(1f, 0f, 0f, .25f * sensitivity)
                val view = VrMatrix4.multiply(lookDown, lift)
                val top = pitches(layout.positions, view).min()
                assertEquals(3.0, top - pitches(screen.positions, view).max(), 0.001)
            }
        }
    }

    @Test
    fun normalHeadTrackingDoesNotShiftAnAlreadyReachableScreen() {
        val screen = VrScreenGeometry.build(1f, 2.2f, 0f, 0f, 16f / 9)
        for (dock in listOf(false, true)) {
            assertEquals(0f, VrToolGeometry.build(screen, dock).liftFor(1f), 0.00001f)
        }
    }
}
