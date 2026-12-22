package com.limelight.vr

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VrWorldCenterTest {
    private val home = Any()
    private val settings = Any()
    private val world = VrWorldCenter()
    private val upright = floatArrayOf(0f, 0f, 0f, 1f)
    private val reclined = floatArrayOf(.70710677f, 0f, 0f, .70710677f)
    private val turned = floatArrayOf(0f, .5f, 0f, .8660254f)
    private val out = FloatArray(4)

    @Test fun manualPitchSurvivesHomeSettingsHomeEvenWithLateFrames() {
        world.activate(home)
        world.frame(home, upright, out) { true }
        world.frame(home, reclined, out) { false }
        world.request(home)
        world.activate(settings)
        world.deactivate(home)
        world.frame(home, upright, out) { error("Paused renderer consumed a request") }
        world.request(home)
        world.frame(settings, turned, out) { false }
        assertArrayEquals(reclined, out, 0f)
        out.fill(0f)
        world.activate(home)
        world.frame(home, upright, out) { false }
        assertArrayEquals(reclined, out, 0f)
    }

    @Test fun earlyButtonPressFollowsHandoffButOnlyCentersOnce() {
        world.activate(home)
        world.request(home)
        world.deactivate(home)
        world.activate(settings)
        world.frame(settings, reclined, out) { false }
        world.frame(settings, turned, out) { false }
        assertArrayEquals(reclined, out, 0f)
    }

    @Test fun handoffSeedsTheLastStablePoseAndCenterBeforeTheNewRendererSettles() {
        world.activate(home)
        world.frame(home, upright, out) { true }
        world.frame(home, reclined, out) { false }
        world.deactivate(home)
        world.activate(settings)

        val pose = FloatArray(4)
        val center = FloatArray(4)
        assertTrue(world.seedPose(settings, pose, center))
        assertArrayEquals(reclined, pose, 0f)
        assertArrayEquals(upright, center, 0f)

        world.frame(settings, turned, out) { false }
        assertTrue(world.seedPose(settings, pose, center))
        assertArrayEquals(turned, pose, 0f)
        assertArrayEquals(upright, center, 0f)
    }

    @Test fun recenterDuringHandoffWaitsForTheNewOwnersFirstStableFrame() {
        val pose = FloatArray(4)
        world.activate(home)
        assertFalse(world.seedPose(home, pose, out))
        world.frame(home, upright, out) { true }
        world.frame(home, reclined, out) { false }
        world.activate(settings)
        world.request(settings)
        world.frame(home, upright, out) { error("Late frame consumed the new request") }
        assertFalse(world.seedPose(home, pose, out))
        assertTrue(world.seedPose(settings, pose, out))
        assertArrayEquals(reclined, pose, 0f)
        assertArrayEquals(upright, out, 0f)
        world.frame(settings, turned, out) { false }
        assertArrayEquals(turned, out, 0f)
        world.frame(settings, upright, out) { false }
        assertArrayEquals(turned, out, 0f)
    }
}
