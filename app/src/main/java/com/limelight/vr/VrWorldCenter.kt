package com.limelight.vr

/** The two GL threads can overlap during navigation. Only the foreground one may place the screen. */
internal class VrWorldCenter {
    private val center = floatArrayOf(0f, 0f, 0f, 1f)
    private val current = FloatArray(4)
    private var owner: Any? = null
    private var sampled = false
    private var pending = false

    @Synchronized fun activate(host: Any) {
        owner = host
    }

    @Synchronized fun seedPose(host: Any, pose: FloatArray, centerPose: FloatArray): Boolean {
        if (owner !== host || !sampled) return false
        current.copyInto(pose)
        center.copyInto(centerPose)
        return true
    }

    @Synchronized fun deactivate(host: Any) {
        if (owner === host) owner = null
    }

    @Synchronized fun request(host: Any) {
        if (owner !== host) return
        // Freeze the pose at button time even if navigation destroys this GL queue immediately.
        if (sampled) current.copyInto(center) else pending = true
    }

    @Synchronized fun frame(host: Any, pose: FloatArray, out: FloatArray, auto: () -> Boolean) {
        if (owner === host) {
            pose.copyInto(current)
            sampled = true
            if (auto() || pending) current.copyInto(center)
            pending = false
        }
        center.copyInto(out)
    }
}
