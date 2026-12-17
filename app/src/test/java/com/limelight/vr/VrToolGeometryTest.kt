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
    fun streamDockFollowsTheFittedUltrawideVideoInsteadOfThePhoneWindow() {
        val scale = 1f
        val distance = 2.2f
        val curvature = .5f
        val window = VrScreenGeometry.build(scale, distance, 0f, curvature, 16f / 9)
        val wideVideo = VrScreenGeometry.buildFittedVideo(scale, distance, curvature, 16f / 9, 21f / 9)
        val windowDock = VrToolGeometry.build(window, dock = true)
        val streamDock = VrToolGeometry.build(wideVideo, dock = true)

        val windowGap = pitches(windowDock.positions).min() - pitches(window.positions).max()
        val streamGap = pitches(streamDock.positions).min() - pitches(wideVideo.positions).max()
        assertEquals(3.0, windowGap, 0.001)
        assertEquals(3.0, streamGap, 0.001)
        assertTrue("21:9 video must have a shorter vertical extent than the 16:9 window",
            pitches(wideVideo.positions).max() - pitches(wideVideo.positions).min() <
                pitches(window.positions).max() - pitches(window.positions).min())
    }

    @Test
    fun streamVideoKeepsItsSourceRatioAndLeavesSpaceForTelemetryAndControls() {
        for (ratio in listOf(16f / 9, 21f / 9, 32f / 9)) {
            val mesh = VrScreenGeometry.buildStreamVideo(1f, 2.2f, ratio)
            val p = mesh.positions
            assertEquals(4, mesh.vertexCount)
            assertEquals(-VrScreenGeometry.halfWidth(1f), p[0], .0001f)
            assertEquals(-p[0], p[6], .0001f)
            assertEquals(ratio, (p[6] - p[0]) / (p[4] - p[1]), .0001f)
            assertEquals(p[2], p[11], .0001f)
            val stats = VrScreenGeometry.telemetry(mesh).positions
            assertTrue(stats[0] > p[6])
            assertEquals(p[2], stats[2], .0001f)
            val dock = VrToolGeometry.build(mesh, dock = true)
            assertEquals(3.0, pitches(dock.positions).min() - pitches(p).max(), .001)
        }
    }

    @Test
    fun modalToolsKeepAWideDialogShapeBelowTheStream() {
        for (ratio in listOf(16f / 9, 21f / 9)) {
            val video = VrScreenGeometry.buildStreamVideo(1f, 2.2f, ratio)
            val dialog = VrToolGeometry.build(video, dock = false, dialog = true)
            val p = dialog.positions
            val width = p[6] - p[0]
            val height = hypot(p[4] - p[1], p[5] - p[2])
            assertEquals(VrScreenGeometry.DEFAULT_ASPECT, width / height, .0001f)
            assertEquals(3.0, pitches(p).min() - pitches(video.positions).max(), .001)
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
    fun withoutHeadTrackingTheScreenCenterAndAllToolCornersFitTheNominalV2Field() {
        for (aspect in aspects) for (distance in distances) for (curve in listOf(0f, .5f, 1f)) {
            for (scale in scales) {
                val settings = VrSettings.DEFAULT.copy(screenScale = scale, screenDistanceMeters = distance,
                    curvature = curve, headTrackingEnabled = false)
                val fitted = VrToolGeometry.scaleForTools(settings, aspect, tracking = false)
                assertTrue(fitted > 0f && fitted <= scale)
                val screen = VrScreenGeometry.build(fitted, distance, 0f, curve, aspect)
                for (dock in listOf(false, true)) {
                    val layout = VrToolGeometry.build(screen, dock)
                    val view = VrMatrix4.rotation(1f, 0f, 0f, layout.lift)
                    val screenCenter = floatArrayOf(0f, 0f, -distance)
                    val elevation = -pitches(screenCenter, view).single()
                    assertTrue(elevation <= 30.001)
                    if (fitted < scale && !dock) assertEquals(30.0, elevation, 0.001)
                    val tool = pitches(layout.positions, view)
                    assertTrue(tool.min() > 0.0)
                    assertEquals(3.0, tool.min() - pitches(screen.positions, view).max(), 0.001)
                    // Check the radial angle at each corner, including both eye offsets. The
                    // SDK's 50° projection cap alone does not guarantee optical visibility.
                    val offset = VrViewerProfile.MAX_IPD / 2000f
                    for (eye in listOf(-offset, offset)) for (i in layout.positions.indices step 3) {
                        val point = layout.positions
                        val y = view[5] * point[i + 1] + view[9] * point[i + 2]
                        val z = view[6] * point[i + 1] + view[10] * point[i + 2]
                        assertTrue(degrees(atan2(hypot(point[i] - eye, y), -z)) < 40.0)
                    }
                }
            }
        }
    }

    @Test
    fun toolFittingLeavesNormalScreensAndTrackedStreamsAtTheRequestedScale() {
        val defaults = VrSettings.DEFAULT
        assertEquals(defaults.screenScale,
            VrToolGeometry.scaleForTools(defaults, 16f / 9, tracking = false), 0f)
        val largest = defaults.copy(screenScale = VrSettings.MAX_SCALE,
            screenDistanceMeters = VrSettings.MIN_DISTANCE, curvature = 1f)
        assertTrue(VrToolGeometry.scaleForTools(largest, 4f / 3, tracking = false) < largest.screenScale)
        assertEquals(VrSettings.MAX_SCALE, VrToolGeometry.scaleForTools(largest, 4f / 3, tracking = true), 0f)
    }

    @Test
    fun normalHeadTrackingDoesNotShiftAnAlreadyReachableScreen() {
        val screen = VrScreenGeometry.build(1f, 2.2f, 0f, 0f, 16f / 9)
        for (dock in listOf(false, true)) {
            assertEquals(0f, VrToolGeometry.build(screen, dock).liftFor(1f), 0.00001f)
        }
    }
}
