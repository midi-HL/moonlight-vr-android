package com.limelight.vr

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VrRenderingMathTest {
    @Test
    fun scaleCoversComfortableViewingAnglesAtTheDefaultDistance() {
        val distance = VrSettings.DEFAULT.screenDistanceMeters
        fun width(scale: Float) = VrScreenGeometry.angularWidthDegrees(scale, distance)
        assertEquals(65f, width(VrSettings.DEFAULT.screenScale), 0.1f)
        assertEquals(50f, width(VrSettings.MIN_SCALE), 1.1f)
        assertEquals(85f, width(VrSettings.MAX_SCALE), 0.5f)
        assertTrue(VrScreenGeometry.angularWidthDegrees(1f, 3f) < width(1f))
    }

    @Test
    fun sceneAndFittedVideoPreserveTheirOwnAspectAcrossPhonesAndTablets() {
        for (window in listOf(16f / 9, 19.5f / 9, 20f / 9, 21f / 9, 16f / 10)) {
            val distance = VrSettings.DEFAULT.screenDistanceMeters
            val scene = VrScreenGeometry.build(1f, distance, 0f, 0f, window).positions
            val w = scene[6] - scene[0]
            val h = scene[4] - scene[1]
            assertEquals(window, w / h, 0.0001f)
            assertEquals(65.0, Math.toDegrees(2.0 * kotlin.math.atan(w / (2.0 * distance))), 0.1)
            for (aspect in listOf(4f / 3, 16f / 9, 21f / 9, window)) {
                val video = VrScreenGeometry.buildFittedVideo(1f, distance, 0f, window, aspect).positions
                val vw = video[6] - video[0]
                val vh = video[4] - video[1]
                assertEquals(aspect, vw / vh, 0.0001f)
                assertTrue(vw <= w + 0.0001f && vh <= h + 0.0001f)
                assertEquals(1f, maxOf(vw / w, vh / h), 0.0001f)
            }
        }
    }

    @Test
    fun bitmapTopRowStaysAtTopWhenVideoIsFlipped() {
        val mesh = VrScreenGeometry.build(1f, 2f, 0f, 0f, 16f / 9f)
        val bitmapCoords = floatArrayOf(0f, 1f, 0f, 0f, 1f, 1f, 1f, 0f)
        val flippedVideoCoords = floatArrayOf(0f, 0f, 0f, 1f, 1f, 0f, 1f, 1f)

        assertArrayEquals(bitmapCoords, mesh.videoTexCoords(verticalFlip = false), 0f)
        assertArrayEquals(flippedVideoCoords, mesh.videoTexCoords(verticalFlip = true), 0f)
        assertArrayEquals(bitmapCoords, mesh.texCoords, 0f)
    }

    @Test
    fun curvedScreenHasInteriorVerticesBehindBothEdges() {
        val distance = 2f
        val mesh = VrScreenGeometry.build(1f, distance, 0f, 1f, 16f / 9f)
        val leftZ = mesh.positions[2]
        val middleZ = mesh.positions[(mesh.vertexCount / 4) * 6 + 2]
        val rightZ = mesh.positions[(mesh.vertexCount - 1) * 3 + 2]

        assertTrue(mesh.vertexCount > 4)
        assertEquals(-distance, middleZ, 0.001f)
        assertTrue(leftZ > middleZ)
        assertEquals(leftZ, rightZ, 0.001f)
    }

    @Test
    fun narrowerVideoUsesTheSameCurvedSurfaceWithoutStretching() {
        val scene = VrScreenGeometry.build(1f, 2f, 0f, 1f, 2f)
        val video = VrScreenGeometry.buildFittedVideo(1f, 2f, 1f, 2f, 1f)
        val sceneQuarterVertex = (scene.vertexCount / 8) * 2
        val x = scene.positions[sceneQuarterVertex * 3]
        val z = scene.positions[sceneQuarterVertex * 3 + 2]

        assertEquals(x, video.positions[0], 0.001f)
        assertEquals(z, video.positions[2], 0.001f)
        assertEquals(scene.positions[1], video.positions[1], 0.001f)
    }

    @Test
    fun widerVideoFitsWidthAndRetainsItsAspectRatio() {
        val video = VrScreenGeometry.buildFittedVideo(1f, 2f, 0f, 4f / 3f, 16f / 9f)
        val width = video.positions[6] - video.positions[0]
        val height = video.positions[4] - video.positions[1]

        assertEquals(VrScreenGeometry.halfWidth(1f) * 2f, width, 0.001f)
        assertEquals(16f / 9f, width / height, 0.001f)
    }
}
