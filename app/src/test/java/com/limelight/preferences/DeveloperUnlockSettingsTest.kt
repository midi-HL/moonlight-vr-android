package com.limelight.preferences

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperUnlockSettingsTest {
    @Test
    fun clearingExpiredMigratedTokenDoesNotRestoreItOnLaterMigration() {
        val values = mutableMapOf<String, Any?>(
            "pref_framegen_star_access_token" to "expired-token",
            "pref_framegen_star_user_login" to "old-user",
            "pref_framegen_star_verified_at_ms" to 123L,
            "pref_framegen_star_unlocked" to true,
            "pref_framegen_star_pending_device_code" to "old-device-code"
        )
        val prefs = preferences(values)

        assertTrue(GitHubDeviceAuthorization.clearCredentials(prefs, "expired-token"))

        assertNull(values[DeveloperUnlockSettings.PREF_ACCESS_TOKEN])
        assertFalse(values.containsKey("pref_framegen_star_access_token"))
        assertFalse(values.containsKey("pref_framegen_star_user_login"))
        assertFalse(values.containsKey("pref_framegen_star_verified_at_ms"))
        assertFalse(values.containsKey("pref_framegen_star_unlocked"))
        assertFalse(values.containsKey("pref_framegen_star_pending_device_code"))
        DeveloperUnlockSettings.migrateLegacyPrefs(prefs)
        assertNull(values[DeveloperUnlockSettings.PREF_ACCESS_TOKEN])
    }

    @Test
    fun mismatchedExpectedTokenKeepsCurrentTokenButConsumesLegacySource() {
        val values = mutableMapOf<String, Any?>(
            DeveloperUnlockSettings.PREF_ACCESS_TOKEN to "current-token",
            "pref_framegen_star_access_token" to "stale-token"
        )
        val prefs = preferences(values)

        assertFalse(GitHubDeviceAuthorization.clearCredentials(prefs, "stale-token"))

        assertEquals("current-token", values[DeveloperUnlockSettings.PREF_ACCESS_TOKEN])
        assertFalse(values.containsKey("pref_framegen_star_access_token"))
        DeveloperUnlockSettings.migrateLegacyPrefs(prefs)
        assertEquals("current-token", values[DeveloperUnlockSettings.PREF_ACCESS_TOKEN])
    }

    private fun preferences(values: MutableMap<String, Any?>): SharedPreferences {
        val staged = mutableMapOf<String, Any?>()
        val editor = Proxy.newProxyInstance(
            SharedPreferences.Editor::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java)
        ) { proxy, method, args ->
            val arguments = args ?: emptyArray()
            val key = arguments.getOrNull(0) as? String
            when (method.name) {
                "putString", "putBoolean", "putLong", "putInt" -> {
                    staged[key!!] = arguments[1]
                    proxy
                }
                "remove" -> {
                    staged[key!!] = null
                    proxy
                }
                "apply", "commit" -> {
                    staged.forEach { (entryKey, value) ->
                        if (value == null) values.remove(entryKey) else values[entryKey] = value
                    }
                    staged.clear()
                    if (method.name == "commit") true else null
                }
                else -> error("Unexpected editor operation: ${method.name}")
            }
        } as SharedPreferences.Editor

        return Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java)
        ) { _, method, args ->
            val arguments = args ?: emptyArray()
            val key = arguments.getOrNull(0) as? String
            when (method.name) {
                "contains" -> values.containsKey(key)
                "getString", "getBoolean", "getLong", "getInt" -> values[key] ?: arguments.getOrNull(1)
                "edit" -> editor
                else -> error("Unexpected preference operation: ${method.name}")
            }
        } as SharedPreferences
    }
}
