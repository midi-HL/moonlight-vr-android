package com.limelight.vr

import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin

/**
 * Geometry for the virtual screen placed in VR space.
 *
 * The video is a single texture mapped onto one quad (optionally bent into a gentle arc).
 * Both eyes draw the SAME quad from slightly different viewpoints — that is ordinary stereo of a
 * virtual cinema screen, NOT stereoscopic 3D video. This matches the user's requirement that the
 * stream stays a flat 2D picture.
 *
 * Vertices are emitted as a GL_TRIANGLE_STRIP: for each column, bottom vertex then top vertex.
 * The camera sits at the origin looking down -Z, so every z is negative.
 */
object VrScreenGeometry {
    // Flat angular width = 2 atan(halfWidth / distance). 1.40 m at 2.20 m gives 64.94°.
    // Keep that width on long phones and tablets, deriving height from the captured aspect.
    private const val BASE_HALF_WIDTH = 1.40f
    const val DEFAULT_ASPECT = 16f / 9f
    const val DEFAULT_SEGMENTS = 24

    /** Maximum wrap angle at curvature = 1.0, in radians (~34 degrees). */
    const val MAX_BEND_RADIANS = 0.60f

    data class Mesh(
        val positions: FloatArray,
        val texCoords: FloatArray,
        val vertexCount: Int,
    ) {
        /** A producer-specific correction applied before SurfaceTexture's transform. */
        fun videoTexCoords(verticalFlip: Boolean): FloatArray {
            if (!verticalFlip) return texCoords
            return texCoords.copyOf().apply {
                for (i in 1 until size step 2) this[i] = 1f - this[i]
            }
        }
    }

    fun halfWidth(scale: Float): Float = BASE_HALF_WIDTH * scale.coerceAtLeast(0.01f)

    fun angularWidthDegrees(scale: Float, distance: Float): Float =
        Math.toDegrees(2.0 * atan(halfWidth(scale).toDouble() / distance.coerceAtLeast(0.1f))).toFloat()

    private fun validAspect(aspect: Float) = aspect.isFinite() && aspect > 0f

    /** Fit a video of a different aspect inside the scene, including along its curvature. */
    fun buildFittedVideo(
        scale: Float,
        distance: Float,
        curvature: Float,
        sceneAspect: Float,
        videoAspect: Float,
    ): Mesh {
        val scene = sceneAspect.takeIf(::validAspect) ?: DEFAULT_ASPECT
        val aspect = videoAspect.takeIf(::validAspect) ?: scene
        val widthFraction = minOf(1f, aspect / scene)
        return build(scale * widthFraction, distance, 0f, curvature * widthFraction, aspect)
    }

    /**
     * @param scale         screenScale from VrSettings (the headline "make it bigger" control)
     * @param distance      distance in metres in front of the camera
     * @param verticalOffset vertical shift in metres
     * @param curvature     0 = perfectly flat plane, 1 = fully wrapped arc
     * @param aspect        stream width / height
     * @param segments      horizontal subdivisions; must be >= 1
     */
    fun build(
        scale: Float,
        distance: Float,
        verticalOffset: Float,
        curvature: Float,
        aspect: Float,
        segments: Int = DEFAULT_SEGMENTS,
    ): Mesh {
        val safeAspect = aspect.takeIf(::validAspect) ?: DEFAULT_ASPECT
        val w = halfWidth(scale)
        val h = w / safeAspect
        val bend = curvature.coerceIn(0f, 1f) * MAX_BEND_RADIANS
        val curved = bend > 1e-5f
        val count = if (curved) segments.coerceAtLeast(2) else 1
        val radius = if (curved) w / bend else 0f
        val d = distance.coerceAtLeast(0.1f)

        val vertexCount = (count + 1) * 2
        val positions = FloatArray(vertexCount * 3)
        val texCoords = FloatArray(vertexCount * 2)

        for (i in 0..count) {
            val u = i.toFloat() / count
            val n = u * 2f - 1f
            val x: Float
            val z: Float
            if (curved) {
                val theta = n * bend
                x = radius * sin(theta)
                // Edges curve towards the viewer (z becomes less negative), wrapping the FOV.
                z = -d + radius * (1f - cos(theta))
            } else {
                x = n * w
                z = -d
            }
            val bottom = i * 2
            val top = bottom + 1

            positions[bottom * 3] = x
            positions[bottom * 3 + 1] = verticalOffset - h
            positions[bottom * 3 + 2] = z
            positions[top * 3] = x
            positions[top * 3 + 1] = verticalOffset + h
            positions[top * 3 + 2] = z

            // Bitmap uploads put their first (top) row at texture V=0.
            texCoords[bottom * 2] = u
            texCoords[bottom * 2 + 1] = 1f
            texCoords[top * 2] = u
            texCoords[top * 2 + 1] = 0f
        }
        return Mesh(positions, texCoords, vertexCount)
    }
}
