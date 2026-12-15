package com.limelight.vr

import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Angles measured down from the recentered forward ray, in radians. */
internal object VrToolGeometry {
    const val DISTANCE = 1.55f
    const val WIDTH_PX = 1500
    const val HEIGHT_PX = 600
    const val DOCK_HEIGHT_PX = 300
    private val halfWidth = DISTANCE * tan(Math.toRadians(26.0)).toFloat()
    private val gap = Math.toRadians(3.0).toFloat()

    data class Layout(val positions: FloatArray, val pitch: Float, val halfHeightAngle: Float) {
        // Without a pose, rotate the entire scene up just enough to reach the controls.
        val lift = liftFor(0f)

        // At low sensitivity, even a full head tilt may never bring the bottom row into view.
        fun liftFor(sensitivity: Float): Float {
            val target = 17.0 + 18.0 * sensitivity.coerceIn(0f, 1f)
            return (pitch - Math.toRadians(target).toFloat()).coerceAtLeast(0f)
        }
    }

    fun build(screen: VrScreenGeometry.Mesh, dock: Boolean): Layout {
        val points = screen.positions
        var bottom = 0f
        // Includes the closest edges of a curved screen. Fitted video lies inside this mesh.
        for (i in points.indices step 6) bottom = maxOf(bottom, atan2(-points[i + 1], -points[i + 2]))
        val halfHeight = halfWidth * (if (dock) DOCK_HEIGHT_PX else HEIGHT_PX) / WIDTH_PX
        val angle = atan(halfHeight / DISTANCE)
        val pitch = bottom + gap + angle
        val c = cos(pitch)
        val s = sin(pitch)
        val vertices = FloatArray(12)
        for (i in 0..3) {
            val y = if (i % 2 == 0) -halfHeight else halfHeight
            vertices[i * 3] = if (i < 2) -halfWidth else halfWidth
            vertices[i * 3 + 1] = -DISTANCE * s + y * c
            vertices[i * 3 + 2] = -DISTANCE * c - y * s
        }
        return Layout(vertices, pitch, angle)
    }
}
