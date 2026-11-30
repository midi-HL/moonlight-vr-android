package com.limelight.preferences

import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.view.ContextThemeWrapper
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.R
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real AndroidX preferences without an Activity or external display. */
@RunWith(AndroidJUnit4::class)
@SuppressLint("RestrictedApi")
class DisplayPreferenceBehaviorTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val application = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var preferences: SharedPreferences
    private lateinit var original: Map<String, Any?>
    private val keys = setOf(ORIENTATION_KEY, POSITION_KEY, EXTERNAL_KEY)

    @Before
    fun rememberPreferenceValues() {
        preferences = PreferenceManager.getDefaultSharedPreferences(application)
        original = preferences.all.filterKeys { it in keys }
    }

    @After
    fun restorePreferenceValues() {
        val editor = preferences.edit()
        keys.forEach { editor.remove(it) }
        original.forEach { (key, value) ->
            when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    editor.putStringSet(key, value as Set<String>)
                }
            }
        }
        assertTrue(editor.commit())
    }

    @Test
    fun selectingOrientationRefreshesPositionsFromTheNewPersistedValue() {
        assertTrue(preferences.edit()
            .putString(ORIENTATION_KEY, "horizontal")
            .putString(POSITION_KEY, "top")
            .commit())
        instrumentation.runOnMainSync {
            val context = ContextThemeWrapper(application, R.style.SettingsThemeCompat)
            val manager = PreferenceManager(context)
            val screen = manager.createPreferenceScreen(context)
            manager.setPreferences(screen)
            val position = DynamicPerfOverlayPositionPreference(context).apply { key = POSITION_KEY }
            val orientation = PerfOverlayOrientationPreference(context).apply { key = ORIENTATION_KEY }
            screen.addPreference(position)
            screen.addPreference(orientation)

            // The platform dialog calls the listener, then assigns the accepted value.
            assertTrue(orientation.callChangeListener("vertical"))
            orientation.value = "vertical"
            assertEquals("vertical", preferences.getString(ORIENTATION_KEY, null))
            assertArrayEquals(context.resources.getTextArray(R.array.perf_overlay_position_vertical_names), position.entries)
            assertArrayEquals(context.resources.getTextArray(R.array.perf_overlay_position_vertical_values), position.entryValues)
            assertEquals("top_left", position.value)

            assertTrue(orientation.callChangeListener("horizontal"))
            orientation.value = "horizontal"
            assertEquals("horizontal", preferences.getString(ORIENTATION_KEY, null))
            assertArrayEquals(context.resources.getTextArray(R.array.perf_overlay_position_horizontal_names), position.entries)
            assertArrayEquals(context.resources.getTextArray(R.array.perf_overlay_position_horizontal_values), position.entryValues)
            assertEquals("top", position.value)
        }
    }

    @Test
    fun temporarilyMissingDisplayKeepsTheSavedOptIn() {
        assertExternalOptInSurvivesDetection(failDetection = false)
    }

    @Test
    fun failedDisplayDetectionKeepsTheSavedOptIn() {
        assertExternalOptInSurvivesDetection(failDetection = true)
    }

    private fun assertExternalOptInSurvivesDetection(failDetection: Boolean) {
        assertTrue(preferences.edit().putBoolean(EXTERNAL_KEY, true).commit())
        instrumentation.runOnMainSync {
            val themed = ContextThemeWrapper(application, R.style.SettingsThemeCompat)
            val context = object : ContextWrapper(themed) {
                override fun getSystemService(name: String): Any? {
                    if (name == Context.DISPLAY_SERVICE) {
                        if (failDetection) throw IllegalStateException("Display service unavailable")
                        return null
                    }
                    return super.getSystemService(name)
                }
            }
            val manager = PreferenceManager(context)
            val screen = manager.createPreferenceScreen(context)
            manager.setPreferences(screen)
            val preference = ExternalDisplayPreference(context).apply { key = EXTERNAL_KEY }
            screen.addPreference(preference)

            assertFalse(preference.isEnabled)
            assertTrue(preference.isChecked)
            assertTrue(preferences.getBoolean(EXTERNAL_KEY, false))
            assertEquals(context.getString(if (failDetection) {
                R.string.summary_external_display_detection_failed
            } else {
                R.string.summary_external_display_not_detected
            }), preference.summary.toString())
        }
    }

    companion object {
        private const val ORIENTATION_KEY = "list_perf_overlay_orientation"
        private const val POSITION_KEY = "list_perf_overlay_position"
        private const val EXTERNAL_KEY = "use_external_display"
    }
}
