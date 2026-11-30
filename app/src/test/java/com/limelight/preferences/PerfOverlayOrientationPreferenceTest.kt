package com.limelight.preferences

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class PerfOverlayOrientationPreferenceTest {
    @Test
    fun persistsOrientationBeforeRefreshingDependentPositionEntries() {
        val source = listOf(
            File("app/src/main/java/com/limelight/preferences/PerfOverlayOrientationPreference.kt"),
            File("src/main/java/com/limelight/preferences/PerfOverlayOrientationPreference.kt")
        ).first(File::isFile).readText()
        val setter = source.substringAfter("override fun setValue(value: String?)")
            .substringBefore("private fun updatePositionPreference")
        val persistence = setter.indexOf("super.setValue(value)")
        val refresh = setter.indexOf("updatePositionPreference()")
        assertTrue(persistence >= 0)
        assertTrue(refresh > persistence)
    }
}
