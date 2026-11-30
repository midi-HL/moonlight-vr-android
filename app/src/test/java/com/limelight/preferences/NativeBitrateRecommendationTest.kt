package com.limelight.preferences

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test

class NativeBitrateRecommendationTest {
    @Test
    fun native4kUsesTheSelectedDisplayInsteadOfThe1080pFallback() {
        assertEquals(80000, recommend("Native", "60", 3840 to 2160))
        assertEquals(20000, PreferenceConfiguration.getDefaultBitrate("Native", "60"))
    }

    @Test
    fun nativePortraitAndLandscapeHaveTheSameAreaAndBitrate() {
        assertEquals(80000, recommend("Native", "60", 2160 to 3840))
        assertEquals(recommend("Native", "60", 3840 to 2160),
            recommend("Native", "60", 2160 to 3840))
    }

    @Test
    fun nativeRecommendationUsesTheFinalFrameRate() {
        assertEquals(113000, recommend("Native", "120", 3840 to 2160))
    }

    @Test
    fun fixedResolutionDoesNotQueryOrUseTheNativeDisplay() {
        val prefs = preferences("1920x1080", "60")
        assertEquals(20000, PreferenceConfiguration.getDefaultBitrate(prefs) {
            error("Fixed resolution must not query the display")
        })
    }

    @Test
    fun missingSelectionsKeepTheExistingDefaultAndDoNotQueryTheDisplay() {
        assertEquals(20000, PreferenceConfiguration.getDefaultBitrate(preferences(null, null)) {
            error("Default fixed resolution must not query the display")
        })
    }

    @Test
    fun unavailableOrInvalidNativeDimensionsKeepThe1080pFallback() {
        assertEquals(20000, recommend("Native", "60", null))
        assertEquals(20000, recommend("Native", "60", 0 to 2160))
        assertEquals(20000, recommend("Native", "60", 3840 to -1))
    }

    @Test
    fun nativeSizesKeepTheExistingMinimumAndMaximumAreaFactors() {
        assertEquals(2000, recommend("Native", "60", 320 to 240))
        assertEquals(80000, recommend("Native", "60", 7680 to 4320))
    }

    @Test
    fun sessionNativeSizeCanDifferFromThePrimaryDisplay() {
        val prefs = preferences("Native", "60")
        assertEquals(80000, PreferenceConfiguration.getDefaultBitrate(prefs) { 3840 to 2160 })
        assertEquals(10000, PreferenceConfiguration.getDefaultBitrate(prefs) { 1280 to 720 })
    }

    private fun recommend(resolution: String, fps: String, nativeSize: Pair<Int, Int>?): Int =
        PreferenceConfiguration.getDefaultBitrate(preferences(resolution, fps)) { nativeSize }

    private fun preferences(resolution: String?, fps: String?): SharedPreferences {
        val values = mapOf(
            PreferenceConfiguration.RESOLUTION_PREF_STRING to resolution,
            PreferenceConfiguration.FPS_PREF_STRING to fps,
        )
        return Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { _, method, args ->
            check(method.name == "getString") { "Unexpected operation: ${method.name}" }
            values[args!![0] as String] ?: args[1]
        } as SharedPreferences
    }
}
