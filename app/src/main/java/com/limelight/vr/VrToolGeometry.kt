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
    private const val REST_PITCH_DEGREES = 17.0
    private val halfWidth = DISTANCE * tan(Math.toRadians(26.0)).toFloat()
    private val gap = Math.toRadians(3.0).toFloat()
    // Leave the central portion of the screen visible in the V2's nominal 40° half field.
    // Use the taller tool for the entire session so switching to the keyboard never resizes video.
    private val maxBottomSlope = tan(Math.toRadians(30.0 + REST_PITCH_DEGREES).toFloat() -
        gap - atan(halfWidth * HEIGHT_PX / WIDTH_PX / DISTANCE))

    /** Temporary scene scale while a tool is open. The saved screen size is untouched. */
    fun scaleForTools(settings: VrSettings, aspect: Float, tracking: Boolean): Float {
        if (tracking) return settings.screenScale
        val ratio = aspect.takeIf { it.isFinite() && it > 0f } ?: VrScreenGeometry.DEFAULT_ASPECT
        val bend = settings.curvature.coerceIn(0f, 1f) * VrScreenGeometry.MAX_BEND_RADIANS
        // The closest corners on the curved screen advance by halfWidth * advance.
        // Solve (halfWidth / ratio) / (distance - halfWidth * advance) <= maxBottomSlope.
        val advance = if (bend > 1e-5f) (1f - cos(bend)) / bend else 0f
        val maxHalfWidth = settings.screenDistanceMeters / (1f / (ratio * maxBottomSlope) + advance)
        return minOf(settings.screenScale, maxHalfWidth / VrScreenGeometry.halfWidth(1f))
    }

    data class Layout(val positions: FloatArray, val pitch: Float, val halfHeightAngle: Float) {
        // Without a pose, rotate the entire scene up just enough to reach the controls.
        val lift = liftFor(0f)

        // At low sensitivity, even a full head tilt may never bring the bottom row into view.
        fun liftFor(sensitivity: Float): Float {
            val target = REST_PITCH_DEGREES + 18.0 * sensitivity.coerceIn(0f, 1f)
            return (pitch - Math.toRadians(target).toFloat()).coerceAtLeast(0f)
        }
    }

    fun uprightOffset(halfHeight: Float, distance: Float, lift: Float): Float =
        halfHeight + distance * tan(lift - atan2(halfHeight, distance))

    fun build(screen: VrScreenGeometry.Mesh, dock: Boolean, dialog: Boolean = false): Layout {
        val points = screen.positions
        var bottom = 0f
        var left = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        for (i in points.indices step 3) {
            left = minOf(left, points[i])
            right = maxOf(right, points[i])
        }
        val centerX = (left + right) * .5f
        // Includes the closest edges of a curved screen. Fitted video lies inside this mesh.
        for (i in points.indices step 6) bottom = maxOf(bottom, atan2(-points[i + 1], -points[i + 2]))
        val halfHeight = if (dialog) halfWidth / VrScreenGeometry.DEFAULT_ASPECT
            else halfWidth * (if (dock) DOCK_HEIGHT_PX else HEIGHT_PX) / WIDTH_PX
        val angle = atan(halfHeight / DISTANCE)
        val pitch = bottom + gap + angle
        val c = cos(pitch)
        val s = sin(pitch)
        val vertices = FloatArray(12)
        for (i in 0..3) {
            val y = if (i % 2 == 0) -halfHeight else halfHeight
            vertices[i * 3] = centerX + if (i < 2) -halfWidth else halfWidth
            vertices[i * 3 + 1] = -DISTANCE * s + y * c
            vertices[i * 3 + 2] = -DISTANCE * c - y * s
        }
        return Layout(vertices, pitch, angle)
    }
}
