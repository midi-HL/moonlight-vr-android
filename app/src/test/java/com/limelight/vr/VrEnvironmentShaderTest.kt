package com.limelight.vr

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VrEnvironmentShaderTest {
    @Test fun duskGroundFadeUsesMonotonicSmoothstepEdges() {
        val shader = VrTheaterRenderer.ENV_FRAGMENT_SHADER
        assertTrue(shader.contains("1.0 - smoothstep(-0.45, -0.02, h)"))
        assertFalse(shader.contains("smoothstep(-0.02, -0.45, h)"))
    }
}
