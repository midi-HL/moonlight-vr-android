package com.limelight.vr

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import kotlin.math.roundToInt

/**
 * Single owner of VR preferences. Uses PreferenceManager's default file so the
 * PreferenceScreen entries in res/xml/preferences.xml and the in-VR quick panel
 * read/write exactly the same values with no mirroring.
 *
 * Storage contract: floating-point settings are persisted as integer milli-units
 * because SeekBarPreference only writes Int. Boolean settings
 * are plain Boolean. [load] and [save] are the ONLY access points; no other class
 * may touch these keys directly.
 */
object VrSettingsStore {
    const val K_ENABLED = "vr_enabled"
    const val K_SCALE = "vr_screen_scale"
    const val K_DISTANCE = "vr_screen_distance"
    const val K_BRIGHTNESS = "vr_brightness"
    const val K_CURVATURE = "vr_curvature"
    const val K_HEAD = "vr_head_tracking"
    const val K_HEAD_SENS = "vr_head_sensitivity"
    const val K_DEAD_ZONE = "vr_gamepad_dead_zone"
    const val K_REPEAT = "vr_menu_repeat_ms"
    const val K_IPD = "vr_ipd_mm"
    const val K_SCREEN_TO_LENS = "vr_screen_to_lens_mm"
    const val K_TRAY = "vr_tray_to_lens_mm"
    const val K_CENTERED = "vr_vertical_centered"
    const val K_DISTORTION_K1 = "vr_distortion_k1"
    const val K_DISTORTION_K2 = "vr_distortion_k2"
    const val RESET_VIEWER = "vr_reset_viewer"
    const val K_RECENTER = "vr_recenter_on_enter"
    const val K_V_FLIP = "vr_vertical_flip"
    const val K_ALIGN_LINE = "vr_center_alignment_line"
    const val K_ENVIRONMENT = "vr_environment"
    const val K_ENVIRONMENT_STYLE = "vr_environment_style"
    const val K_SINGLE_EYE_TEST = "vr_single_eye_test_mode"

    private const val M = 1000
    private const val VIEWER_VERSION = "vr_viewer_version"
    private const val LEGACY_IPD = "vr_ipd_scale"
    private const val LEGACY_ZOOM = "vr_zoom_scale"

    internal fun viewerMigration(read: (String) -> Int?): Map<String, Int> {
        if ((read(VIEWER_VERSION) ?: 0) >= 1) return emptyMap()
        val changes = mutableMapOf(LEGACY_ZOOM to M, VIEWER_VERSION to 1)
        if (read(K_IPD) == null) {
            val scaleMilli = read(LEGACY_IPD) ?: M
            changes[K_IPD] = (scaleMilli * VrViewerProfile.V2.ipdMm).roundToInt().coerceIn(
                (VrViewerProfile.MIN_IPD * M).roundToInt(), (VrViewerProfile.MAX_IPD * M).roundToInt())
        }
        fun clamp(key: String, min: Float, max: Float) {
            val value = read(key) ?: return
            changes[key] = value.coerceIn((min * M).roundToInt(), (max * M).roundToInt())
        }
        clamp(K_SCALE, VrSettings.MIN_SCALE, VrSettings.MAX_SCALE)
        clamp(K_DISTANCE, VrSettings.MIN_DISTANCE, VrSettings.MAX_DISTANCE)
        return changes
    }

    // Write the marker and all migrated values in one edit, before either UI reads the store.
    @Synchronized
    private fun migrate(p: SharedPreferences) {
        val changes = viewerMigration { key -> if (p.contains(key)) p.getInt(key, 0) else null }
        if (changes.isEmpty()) return
        val editor = p.edit()
        for ((key, value) in changes) editor.putInt(key, value)
        editor.apply()
    }

    fun load(context: Context): VrSettings {
        val p = prefs(context)
        val v2 = VrViewerProfile.V2
        return VrSettings(
            enabled = p.getBoolean(K_ENABLED, VrSettings.DEFAULT.enabled),
            screenScale = milli(p, K_SCALE, VrSettings.DEFAULT.screenScale),
            screenDistanceMeters = milli(p, K_DISTANCE, VrSettings.DEFAULT.screenDistanceMeters),
            brightness = milli(p, K_BRIGHTNESS, VrSettings.DEFAULT.brightness),
            curvature = milli(p, K_CURVATURE, VrSettings.DEFAULT.curvature),
            headTrackingEnabled = p.getBoolean(K_HEAD, VrSettings.DEFAULT.headTrackingEnabled),
            headTrackingSensitivity = milli(p, K_HEAD_SENS, VrSettings.DEFAULT.headTrackingSensitivity),
            gamepadDeadZone = milli(p, K_DEAD_ZONE, VrSettings.DEFAULT.gamepadDeadZone),
            menuRepeatMs = p.getInt(K_REPEAT, VrSettings.DEFAULT.menuRepeatMs.toInt()).toLong(),
            viewer = VrViewerProfile(
                ipdMm = milli(p, K_IPD, v2.ipdMm),
                screenToLensMm = milli(p, K_SCREEN_TO_LENS, v2.screenToLensMm),
                trayToLensMm = milli(p, K_TRAY, v2.trayToLensMm),
                centered = p.getBoolean(K_CENTERED, v2.centered),
                k1 = milli(p, K_DISTORTION_K1, v2.k1),
                k2 = milli(p, K_DISTORTION_K2, v2.k2),
            ),
            recenterOnEnter = p.getBoolean(K_RECENTER, VrSettings.DEFAULT.recenterOnEnter),
            verticalFlip = p.getBoolean(K_V_FLIP, VrSettings.DEFAULT.verticalFlip),
            showCenterAlignmentLine = p.getBoolean(K_ALIGN_LINE, VrSettings.DEFAULT.showCenterAlignmentLine),
            environmentEnabled = p.getBoolean(K_ENVIRONMENT, VrSettings.DEFAULT.environmentEnabled),
            environmentStyle = p.getInt(K_ENVIRONMENT_STYLE, VrSettings.DEFAULT.environmentStyle),
            singleEyeTestMode = p.getBoolean(K_SINGLE_EYE_TEST, false),
        ).sanitized()
    }

    fun save(context: Context, value: VrSettings) {
        val s = value.sanitized()
        prefs(context).edit()
            .putBoolean(K_ENABLED, s.enabled)
            .putInt(K_SCALE, (s.screenScale * M).roundToInt())
            .putInt(K_DISTANCE, (s.screenDistanceMeters * M).roundToInt())
            .putInt(K_BRIGHTNESS, (s.brightness * M).roundToInt())
            .putInt(K_CURVATURE, (s.curvature * M).roundToInt())
            .putBoolean(K_HEAD, s.headTrackingEnabled)
            .putInt(K_HEAD_SENS, (s.headTrackingSensitivity * M).roundToInt())
            .putInt(K_DEAD_ZONE, (s.gamepadDeadZone * M).roundToInt())
            .putInt(K_REPEAT, s.menuRepeatMs.toInt())
            .putInt(K_IPD, (s.viewer.ipdMm * M).roundToInt())
            .putInt(K_SCREEN_TO_LENS, (s.viewer.screenToLensMm * M).roundToInt())
            .putInt(K_TRAY, (s.viewer.trayToLensMm * M).roundToInt())
            .putBoolean(K_CENTERED, s.viewer.centered)
            .putInt(K_DISTORTION_K1, (s.viewer.k1 * M).roundToInt())
            .putInt(K_DISTORTION_K2, (s.viewer.k2 * M).roundToInt())
            .putBoolean(K_RECENTER, s.recenterOnEnter)
            .putBoolean(K_V_FLIP, s.verticalFlip)
            .putBoolean(K_ALIGN_LINE, s.showCenterAlignmentLine)
            .putBoolean(K_ENVIRONMENT, s.environmentEnabled)
            .putInt(K_ENVIRONMENT_STYLE, s.environmentStyle)
            .putBoolean(K_SINGLE_EYE_TEST, s.singleEyeTestMode)
            .apply()
    }

    /** Applies one PreferenceScreen key change (all VR keys funnel through here). */
    fun onPreferenceChanged(context: Context, key: String) {
        if (!isVrKey(key)) return
        VrSession.reloadFromStore(context)
    }

    fun isViewerRange(key: String?): Boolean = when (key) {
        K_IPD, K_SCREEN_TO_LENS, K_TRAY, K_DISTORTION_K1, K_DISTORTION_K2 -> true
        else -> false
    }

    fun isVrKey(key: String?): Boolean = when (key) {
        K_ENABLED, K_SCALE, K_DISTANCE, K_BRIGHTNESS, K_CURVATURE,
        K_HEAD, K_HEAD_SENS, K_DEAD_ZONE, K_REPEAT, K_IPD, K_RECENTER,
        K_SCREEN_TO_LENS, K_TRAY, K_CENTERED, K_DISTORTION_K1, K_DISTORTION_K2,
        K_V_FLIP, K_ALIGN_LINE, K_ENVIRONMENT, K_ENVIRONMENT_STYLE, K_SINGLE_EYE_TEST -> true
        else -> false
    }

    private fun prefs(context: Context): SharedPreferences =
        PreferenceManager.getDefaultSharedPreferences(context.applicationContext).also(::migrate)

    private fun milli(p: SharedPreferences, key: String, fallback: Float): Float =
        p.getInt(key, (fallback * M).roundToInt()).toFloat() / M
}

/** Keys referenced by res/xml/preferences.xml; kept in one place for both UIs. */
object VrPreferenceKeys {
    const val ENABLED = VrSettingsStore.K_ENABLED
    const val SCALE = VrSettingsStore.K_SCALE
    const val DISTANCE = VrSettingsStore.K_DISTANCE
    const val BRIGHTNESS = VrSettingsStore.K_BRIGHTNESS
    const val CURVATURE = VrSettingsStore.K_CURVATURE
    const val HEAD_TRACKING = VrSettingsStore.K_HEAD
    const val HEAD_SENSITIVITY = VrSettingsStore.K_HEAD_SENS
    const val DEAD_ZONE = VrSettingsStore.K_DEAD_ZONE
    const val REPEAT = VrSettingsStore.K_REPEAT
    const val IPD = VrSettingsStore.K_IPD
    const val RECENTER = VrSettingsStore.K_RECENTER
    const val SCREEN_TO_LENS = VrSettingsStore.K_SCREEN_TO_LENS
    const val TRAY = VrSettingsStore.K_TRAY
    const val CENTERED = VrSettingsStore.K_CENTERED
    const val K1 = VrSettingsStore.K_DISTORTION_K1
    const val K2 = VrSettingsStore.K_DISTORTION_K2
    const val VERTICAL_FLIP = VrSettingsStore.K_V_FLIP
    const val ALIGN_LINE = VrSettingsStore.K_ALIGN_LINE
    const val ENVIRONMENT = VrSettingsStore.K_ENVIRONMENT
    const val ENVIRONMENT_STYLE = VrSettingsStore.K_ENVIRONMENT_STYLE
}
