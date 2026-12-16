package com.limelight.vr

/**
 * All VR preferences in one immutable snapshot. Every field maps to a real
 * [android.content.SharedPreferences] key owned by VrSettingsStore, so the 2D
 * StreamSettings screen and the in-VR panel always read the same values.
 */
data class VrSettings(
    val enabled: Boolean = DEFAULT.enabled,
    val screenScale: Float = DEFAULT.screenScale,
    val screenDistanceMeters: Float = DEFAULT.screenDistanceMeters,
    val brightness: Float = DEFAULT.brightness,
    val curvature: Float = DEFAULT.curvature,
    val headTrackingEnabled: Boolean = DEFAULT.headTrackingEnabled,
    val headTrackingSensitivity: Float = DEFAULT.headTrackingSensitivity,
    val gamepadDeadZone: Float = DEFAULT.gamepadDeadZone,
    val menuRepeatMs: Long = DEFAULT.menuRepeatMs,
    val viewer: VrViewerProfile = VrViewerProfile.V2,
    val recenterOnEnter: Boolean = DEFAULT.recenterOnEnter,
    /** P-C1: MediaCodec->OES is natively V-inverted; default ON = upright stream. */
    val verticalFlip: Boolean = DEFAULT.verticalFlip,
    /** P-D7: fixed screen-space centre alignment line. */
    val showCenterAlignmentLine: Boolean = DEFAULT.showCenterAlignmentLine,
    /** SteamVR-style environment drawn behind the panel on every screen. */
    val environmentEnabled: Boolean = DEFAULT.environmentEnabled,
    /** 0 = dusk horizon + grid floor, 1 = deep space, 2 = minimal dark grid. */
    val environmentStyle: Int = DEFAULT.environmentStyle,
    /** Debug-only flat-eye presentation for desktop simulator screenshots. */
    val singleEyeTestMode: Boolean = DEFAULT.singleEyeTestMode,
) {
    /** Compatibility value only. Magnification is entirely in the scene geometry. */
    val zoomScale: Float get() = 1f

    fun sanitized(): VrSettings = copy(
        screenScale = screenScale.coerceIn(MIN_SCALE, MAX_SCALE),
        screenDistanceMeters = screenDistanceMeters.coerceIn(MIN_DISTANCE, MAX_DISTANCE),
        brightness = brightness.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS),
        curvature = curvature.coerceIn(0f, 1f),
        headTrackingSensitivity = headTrackingSensitivity.coerceIn(0.25f, 2f),
        gamepadDeadZone = gamepadDeadZone.coerceIn(0.05f, 0.5f),
        menuRepeatMs = menuRepeatMs.coerceIn(60L, 400L),
        viewer = viewer.sanitized(),
        environmentStyle = environmentStyle.coerceIn(0, 2),
    )

    companion object {
        val DEFAULT = VrSettings(
            enabled = false,
            screenScale = 1f,
            screenDistanceMeters = 2.2f,
            brightness = 1f,
            curvature = 0f,
            headTrackingEnabled = true,
            headTrackingSensitivity = 1f,
            gamepadDeadZone = 0.18f,
            menuRepeatMs = 140L,
            viewer = VrViewerProfile.V2,
            recenterOnEnter = true,
            verticalFlip = true,
            showCenterAlignmentLine = false,
            environmentEnabled = true,
            environmentStyle = 0,
            singleEyeTestMode = false,
        )
        // At 2.2 m the size slider alone spans about 51°–85°.
        const val MIN_SCALE = 0.75f
        const val MAX_SCALE = 1.45f
        const val MIN_DISTANCE = 1.6f
        const val MAX_DISTANCE = 3f
        const val MIN_BRIGHTNESS = 0.3f
        const val MAX_BRIGHTNESS = 1f
    }
}
