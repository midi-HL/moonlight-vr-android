package com.limelight.vr

import com.google.cardboard.proto.CardboardDevice.DeviceParams
import com.google.cardboard.sdk.CardboardView
import com.google.cardboard.sdk.CardboardViewApi
import com.limelight.canDisplayFloatBall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VrViewerProfileTest {
    @Test fun defaultProfileEncodesTheCompleteCardboardV2CalibrationInMeters() {
        val viewer = VrSettings.DEFAULT.viewer
        assertEquals(63.9f, viewer.ipdMm, 0f)
        assertEquals(39.3f, viewer.screenToLensMm, 0f)
        assertEquals(35f, viewer.trayToLensMm, 0f)
        assertFalse(viewer.centered)
        val params = DeviceParams.parseFrom(viewer.toDeviceParams().toByteArray())
        assertEquals(0.0639f, params.interLensDistance, 0.00000001f)
        assertEquals(0.0393f, params.screenToLensDistance, 0.00000001f)
        assertEquals(0.035f, params.trayToLensDistance, 0f)
        assertEquals(DeviceParams.VerticalAlignmentType.BOTTOM, params.verticalAlignment)
        assertEquals(listOf(0.33582564f, 0.55348791f), params.distortionCoefficientsList)
        assertEquals(listOf(50f, 50f, 50f, 50f), params.leftEyeFieldOfViewAnglesList)
        assertEquals(DeviceParams.ButtonType.INDIRECT_TOUCH, params.primaryButton)
        assertEquals(viewer, viewer.copy(k1 = 0.336f, k2 = 0.553f).sanitized())
    }

    @Test fun vendoredViewExposesTheExpectedApiFieldWithoutInitializingNativeCode() {
        val field = CardboardView::class.java.getDeclaredField("cardboardViewApi")
        assertEquals(CardboardViewApi::class.java, field.type)
        assertFalse(java.lang.reflect.Modifier.isFinal(field.modifiers))
    }

    @Test fun centerOverridesOnlyTheEncodedTrayDistance() {
        val custom = VrViewerProfile(64.5f, 41f, 38f, true, 0.17f, 0.22f)
        val params = custom.toDeviceParams()
        assertEquals(DeviceParams.VerticalAlignmentType.CENTER, params.verticalAlignment)
        assertEquals(0.035f, params.trayToLensDistance, 0f)
        assertEquals(0.0645f, params.interLensDistance, 0.00000001f)
        assertEquals(0.041f, params.screenToLensDistance, 0.00000001f)
        assertEquals(listOf(0.17f, 0.22f), params.distortionCoefficientsList)
        assertEquals(0.038f, custom.copy(centered = false).toDeviceParams().trayToLensDistance, 0f)
    }

    @Test fun viewerValuesClampAndInvalidNumbersFallBackToCalibration() {
        assertEquals(VrViewerProfile(55f, 34f, 28f, false, 0f, 0f),
            VrViewerProfile(0f, 1f, 2f, false, -1f, -1f).sanitized())
        assertEquals(VrViewerProfile(72f, 46f, 42f, false, 0.5f, 1f),
            VrViewerProfile(90f, 60f, 50f, false, 1f, 2f).sanitized())
        assertEquals(VrViewerProfile.V2,
            VrViewerProfile(ipdMm = Float.NaN, k2 = Float.POSITIVE_INFINITY).sanitized())
    }

    @Test fun legacyIpdAndZoomMigrateOnceWithoutOverwritingAnExistingCalibration() {
        for ((old, expected) in mapOf(500 to 55000, 1000 to 63900, 1080 to 69012, 1600 to 72000)) {
            val values = mutableMapOf("vr_ipd_scale" to old, "vr_zoom_scale" to 1350,
                "vr_screen_scale" to 2200, "vr_screen_distance" to 800)
            values.putAll(VrSettingsStore.viewerMigration(values::get))
            assertEquals(expected, values[VrSettingsStore.K_IPD])
            assertEquals(1000, values["vr_zoom_scale"])
            assertEquals(1450, values[VrSettingsStore.K_SCALE])
            assertEquals(1600, values[VrSettingsStore.K_DISTANCE])
            values[VrSettingsStore.K_IPD] = 66000
            assertTrue(VrSettingsStore.viewerMigration(values::get).isEmpty())
        }
        val restored = mapOf(VrSettingsStore.K_IPD to 62500, "vr_ipd_scale" to 1600)
        assertFalse(VrSettingsStore.viewerMigration(restored::get).containsKey(VrSettingsStore.K_IPD))
        assertEquals(63900, VrSettingsStore.viewerMigration { null }[VrSettingsStore.K_IPD])
    }

    @Test fun panelStepsAndReversesFromOffGridDefaultsWithoutChangingOtherFields() {
        val base = VrSettings.DEFAULT
        for ((key, next) in mapOf(VrSettingsStore.K_IPD to 64.4f, VrSettingsStore.K_SCREEN_TO_LENS to 39.8f,
            VrSettingsStore.K_TRAY to 35.5f, VrSettingsStore.K_DISTORTION_K1 to 0.346f,
            VrSettingsStore.K_DISTORTION_K2 to 0.563f)) {
            val row = VrQuickPanel.rows.single { it.key == key }
            val adjusted = VrQuickPanel.adjust(row, base, 1)
            assertEquals(next, VrQuickPanel.valueOf(adjusted, key), 0.00001f)
            assertEquals(base, VrQuickPanel.adjust(row, adjusted, -1))
        }
        val center = VrQuickPanel.rows.single { it.key == VrSettingsStore.K_CENTERED }
        assertTrue(VrQuickPanel.toggle(center, base).viewer.centered)
        assertTrue(VrQuickPanel.rows.any {
            it.kind == VrQuickPanel.Kind.ACTION && it.key == VrSettingsStore.RESET_VIEWER
        })
    }

    @Test fun vrSuppressesTheFloatingWindowAndTwoDimensionalModeHonorsItsPreference() {
        assertFalse(canDisplayFloatBall(enabled = true, vrEnabled = true))
        assertFalse(canDisplayFloatBall(enabled = false, vrEnabled = true))
        assertFalse(canDisplayFloatBall(enabled = false, vrEnabled = false))
        assertTrue(canDisplayFloatBall(enabled = true, vrEnabled = false))
    }
}
