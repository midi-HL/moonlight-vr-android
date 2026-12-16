package com.limelight.vr

import com.limelight.BuildConfig
import kotlin.math.roundToInt

/**
 * Selection and settings shared by the detached VR controls and stream tools.
 */
object VrQuickPanel {
    const val VISIBLE_ROWS = 8

    enum class Kind { TOGGLE, RANGE, ACTION }

    data class Row(
        val key: String,
        val label: String,
        val kind: Kind,
        val min: Float = 0f,
        val max: Float = 1f,
        val step: Float = 0.05f,
        val format: (Float) -> String = { "%.2f".format(it) },
    )

    private val baseRows: List<Row> = listOf(
        Row(VrSettingsStore.K_ENABLED, "VR 视图", Kind.TOGGLE),
        Row(VrSettingsStore.K_SCALE, "幕布大小", Kind.RANGE, VrSettings.MIN_SCALE, VrSettings.MAX_SCALE, 0.05f) { "%.2fx".format(it) },
        Row(VrSettingsStore.K_DISTANCE, "幕布距离", Kind.RANGE, VrSettings.MIN_DISTANCE, VrSettings.MAX_DISTANCE, 0.1f) { "%.2fm".format(it) },
        Row(VrSettingsStore.K_BRIGHTNESS, "画面亮度", Kind.RANGE, 0.3f, 1f, 0.05f) { "%.2f".format(it) },
        Row(VrSettingsStore.K_CURVATURE, "幕布弧度", Kind.RANGE, 0f, 1f, 0.05f) { "%.2f".format(it) },
        Row(VrSettingsStore.K_HEAD, "头部追踪", Kind.TOGGLE),
        Row(VrSettingsStore.K_HEAD_SENS, "追踪灵敏度", Kind.RANGE, 0.25f, 2f, 0.05f) { "%.2fx".format(it) },
        Row(VrSettingsStore.K_IPD, "镜距 IPD", Kind.RANGE,
            VrViewerProfile.MIN_IPD, VrViewerProfile.MAX_IPD, VrViewerProfile.MM_STEP) { "%.1f mm".format(it) },
        Row(VrSettingsStore.K_SCREEN_TO_LENS, "屏镜距离", Kind.RANGE,
            VrViewerProfile.MIN_SCREEN_TO_LENS, VrViewerProfile.MAX_SCREEN_TO_LENS,
            VrViewerProfile.MM_STEP) { "%.1f mm".format(it) },
        Row(VrSettingsStore.K_CENTERED, "垂直居中", Kind.TOGGLE),
        Row(VrSettingsStore.K_TRAY, "托盘到镜心", Kind.RANGE,
            VrViewerProfile.MIN_TRAY, VrViewerProfile.MAX_TRAY, VrViewerProfile.MM_STEP) { "%.1f mm".format(it) },
        Row(VrSettingsStore.K_DEAD_ZONE, "手柄死区", Kind.RANGE, 0.05f, 0.5f, 0.01f) { "%.2f".format(it) },
        Row(VrSettingsStore.K_REPEAT, "按键重复", Kind.RANGE, 60f, 400f, 20f) { "%.0fms".format(it) },
        Row(VrSettingsStore.K_RECENTER, "进入时重置中心", Kind.TOGGLE),
        Row(VrSettingsStore.K_V_FLIP, "串流上下翻转", Kind.TOGGLE),
        Row(VrSettingsStore.K_ALIGN_LINE, "中心辅助线", Kind.TOGGLE),
        Row(VrSettingsStore.K_ENVIRONMENT, "VR 背景环境", Kind.TOGGLE),
        Row(VrSettingsStore.K_ENVIRONMENT_STYLE, "背景样式", Kind.RANGE, 0f, 2f, 1f) {
            when (it.roundToInt()) { 1 -> "深空"; 2 -> "极简网格"; else -> "黄昏地平线" }
        },
        Row(VrSettingsStore.K_DISTORTION_K1, "高级畸变 k1", Kind.RANGE,
            0f, 0.5f, VrViewerProfile.COEFFICIENT_STEP) { "%.3f".format(it) },
        Row(VrSettingsStore.K_DISTORTION_K2, "高级畸变 k2", Kind.RANGE,
            0f, 1f, VrViewerProfile.COEFFICIENT_STEP) { "%.3f".format(it) },
        Row(VrSettingsStore.RESET_VIEWER, "恢复 Cardboard V2", Kind.ACTION),
        Row("vr_recenter_now", "立即重置中心点", Kind.ACTION),
        Row("vr_exit", "退出 VR", Kind.ACTION),
    )

    val rows: List<Row> = if (BuildConfig.DEBUG) baseRows + Row(
        VrSettingsStore.K_SINGLE_EYE_TEST, "单眼视角测试", Kind.TOGGLE,
    ) else baseRows

    fun valueOf(settings: VrSettings, key: String): Float = when (key) {
        VrSettingsStore.K_ENABLED -> if (settings.enabled) 1f else 0f
        VrSettingsStore.K_SCALE -> settings.screenScale
        VrSettingsStore.K_DISTANCE -> settings.screenDistanceMeters
        VrSettingsStore.K_BRIGHTNESS -> settings.brightness
        VrSettingsStore.K_CURVATURE -> settings.curvature
        VrSettingsStore.K_HEAD -> if (settings.headTrackingEnabled) 1f else 0f
        VrSettingsStore.K_HEAD_SENS -> settings.headTrackingSensitivity
        VrSettingsStore.K_IPD -> settings.viewer.ipdMm
        VrSettingsStore.K_SCREEN_TO_LENS -> settings.viewer.screenToLensMm
        VrSettingsStore.K_TRAY -> settings.viewer.trayToLensMm
        VrSettingsStore.K_CENTERED -> if (settings.viewer.centered) 1f else 0f
        VrSettingsStore.K_DISTORTION_K1 -> settings.viewer.k1
        VrSettingsStore.K_DISTORTION_K2 -> settings.viewer.k2
        VrSettingsStore.K_DEAD_ZONE -> settings.gamepadDeadZone
        VrSettingsStore.K_REPEAT -> settings.menuRepeatMs.toFloat()
        VrSettingsStore.K_RECENTER -> if (settings.recenterOnEnter) 1f else 0f
        VrSettingsStore.K_V_FLIP -> if (settings.verticalFlip) 1f else 0f
        VrSettingsStore.K_ALIGN_LINE -> if (settings.showCenterAlignmentLine) 1f else 0f
        VrSettingsStore.K_ENVIRONMENT -> if (settings.environmentEnabled) 1f else 0f
        VrSettingsStore.K_ENVIRONMENT_STYLE -> settings.environmentStyle.toFloat()
        VrSettingsStore.K_SINGLE_EYE_TEST -> if (settings.singleEyeTestMode) 1f else 0f
        else -> 0f
    }

    fun withValue(settings: VrSettings, key: String, value: Float): VrSettings {
        // Each row has its own unit and range (metres, milliseconds, ratios).
        // A single global clamp would silently truncate distance/repeat values.
        val row = rows.firstOrNull { it.key == key }
        val v = if (row != null && row.kind == Kind.RANGE) {
            value.coerceIn(row.min, row.max)
        } else {
            value
        }
        return when (key) {
            VrSettingsStore.K_ENABLED -> settings.copy(enabled = v >= 0.5f)
            VrSettingsStore.K_SCALE -> settings.copy(screenScale = v)
            VrSettingsStore.K_DISTANCE -> settings.copy(screenDistanceMeters = v)
            VrSettingsStore.K_BRIGHTNESS -> settings.copy(brightness = v)
            VrSettingsStore.K_CURVATURE -> settings.copy(curvature = v)
            VrSettingsStore.K_HEAD -> settings.copy(headTrackingEnabled = v >= 0.5f)
            VrSettingsStore.K_HEAD_SENS -> settings.copy(headTrackingSensitivity = v)
            VrSettingsStore.K_IPD -> settings.copy(viewer = settings.viewer.copy(ipdMm = v))
            VrSettingsStore.K_SCREEN_TO_LENS -> settings.copy(viewer = settings.viewer.copy(screenToLensMm = v))
            VrSettingsStore.K_TRAY -> settings.copy(viewer = settings.viewer.copy(trayToLensMm = v))
            VrSettingsStore.K_CENTERED -> settings.copy(viewer = settings.viewer.copy(centered = v >= 0.5f))
            VrSettingsStore.K_DISTORTION_K1 -> settings.copy(viewer = settings.viewer.copy(k1 = v))
            VrSettingsStore.K_DISTORTION_K2 -> settings.copy(viewer = settings.viewer.copy(k2 = v))
            VrSettingsStore.K_DEAD_ZONE -> settings.copy(gamepadDeadZone = v)
            VrSettingsStore.K_REPEAT -> settings.copy(menuRepeatMs = v.toLong())
            VrSettingsStore.K_RECENTER -> settings.copy(recenterOnEnter = v >= 0.5f)
            VrSettingsStore.K_V_FLIP -> settings.copy(verticalFlip = v >= 0.5f)
            VrSettingsStore.K_ALIGN_LINE -> settings.copy(showCenterAlignmentLine = v >= 0.5f)
            VrSettingsStore.K_ENVIRONMENT -> settings.copy(environmentEnabled = v >= 0.5f)
            VrSettingsStore.K_ENVIRONMENT_STYLE -> settings.copy(environmentStyle = v.roundToInt())
            VrSettingsStore.K_SINGLE_EYE_TEST -> settings.copy(singleEyeTestMode = v >= 0.5f)
            else -> settings
        }.sanitized()
    }

    fun labelOf(row: Row, settings: VrSettings): String = when (row.kind) {
        Kind.ACTION -> ""
        Kind.TOGGLE -> if (valueOf(settings, row.key) >= 0.5f) "开" else "关"
        Kind.RANGE -> row.format(valueOf(settings, row.key))
    }

    /**
     * Stateless scroll window (OpenNOW-VR P-F1). The selected row is always
     * inside, and the window only slides once the selection passes its edge.
     * No persisted scroll offset, so page changes / process restarts cannot
     * leave the menu pointing at the wrong block of rows.
     */
    fun visibleWindowFor(selected: Int, visibleRows: Int = VISIBLE_ROWS): IntRange {
        require(visibleRows > 0) { "visibleRows must be positive" }
        val rowsShown = visibleRows.coerceIn(1, rows.size)
        val selectedRow = selected.coerceIn(0, rows.lastIndex)
        val maxStart = (rows.size - rowsShown).coerceAtLeast(0)
        val start = (selectedRow - (rowsShown - 1)).coerceIn(0, maxStart)
        return start until start + rowsShown
    }

    fun adjust(row: Row, settings: VrSettings, steps: Int): VrSettings {
        if (row.kind != Kind.RANGE) return settings
        val current = valueOf(settings, row.key)
        // A 0.5 mm step from the V2 calibration (63.9) must land at 64.4, not 64.5.
        val snapped = if (VrSettingsStore.isViewerRange(row.key)) {
            ((current * 1000).roundToInt() + steps * (row.step * 1000).roundToInt()) / 1000f
        } else ((current + steps * row.step) / row.step).roundToInt() * row.step
        return withValue(settings, row.key, snapped.coerceIn(row.min, row.max))
    }

    fun toggle(row: Row, settings: VrSettings): VrSettings = when (row.kind) {
        Kind.TOGGLE -> withValue(settings, row.key, if (valueOf(settings, row.key) >= 0.5f) 0f else 1f)
        else -> settings
    }
}
