package com.limelight.preferences

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDisplayTargetCacheTest {
    private data class Output(val id: Int, val width: Int, val height: Int)

    @Test
    fun enablingAndDisablingExternalOutputReResolvesTheTargetAndItsLimits() {
        val primary = Output(0, 1920, 1080)
        val external = Output(2, 3840, 2160)
        var enabled = false
        val collected = mutableListOf<Int>()
        val cache = SettingsDisplayTargetCache(
            resolve = { if (enabled) external else primary },
            identity = { it.id },
            collectLimits = { collected += it.id; it.width to it.height },
        )
        assertEquals(primary, cache.target())
        assertEquals(1920 to 1080, cache.limits())
        enabled = true
        assertEquals(external, cache.target())
        assertEquals(3840 to 2160, cache.limits())
        enabled = false
        assertEquals(primary, cache.target())
        assertEquals(1920 to 1080, cache.limits())
        assertEquals(listOf(0, 2, 0), collected)
    }

    @Test
    fun repeatedChoiceBuildingForTheSameDisplayReusesCollectedLimits() {
        var collections = 0
        val cache = SettingsDisplayTargetCache(
            resolve = { Output(2, 3840, 2160) },
            identity = { it.id },
            collectLimits = { collections++; it.width },
        )
        repeat(4) { assertEquals(3840, cache.limits()) }
        assertEquals(1, collections)
    }

    @Test
    fun disconnectFallbackInvalidatesTheExternalLimitsWithoutChangingThePreference() {
        var connected = true
        val cache = SettingsDisplayTargetCache(
            resolve = { if (connected) Output(2, 3840, 2160) else Output(0, 1920, 1080) },
            identity = { it.id },
            collectLimits = { it.width },
        )
        assertEquals(3840, cache.limits())
        connected = false
        assertEquals(0, cache.target().id)
        assertEquals(1920, cache.limits())
    }

    @Test
    fun failedCollectionDoesNotPublishTheNewIdentityOrReplaceTheLastLimits() {
        var selected = Output(0, 1920, 1080)
        var fail = false
        var collections = 0
        val cache = SettingsDisplayTargetCache(
            resolve = { selected },
            identity = { it.id },
            collectLimits = {
                collections++
                check(!fail)
                it.width
            },
        )
        assertEquals(1920, cache.limits())
        selected = Output(2, 3840, 2160)
        fail = true
        assertTrue(runCatching { cache.limits() }.isFailure)
        selected = Output(0, 1920, 1080)
        assertEquals(1920, cache.limits())
        assertEquals(2, collections)
        selected = Output(2, 3840, 2160)
        fail = false
        assertEquals(3840, cache.limits())
        assertEquals(3, collections)
    }

    @Test
    fun clearingAViewRecollectsEvenWhenTheSameDisplayRemainsSelected() {
        var collections = 0
        val cache = SettingsDisplayTargetCache(
            resolve = { Output(0, 1920, 1080) },
            identity = { it.id },
            collectLimits = { collections++; it.width },
        )
        assertEquals(1920, cache.limits())
        cache.clear()
        assertEquals(1920, cache.limits())
        assertEquals(2, collections)
    }

    @Test
    fun settingsIntegrationReadsTheLiveFlagInsteadOfTheOpeningPresentationSnapshot() {
        val source = listOf(
            File("app/src/main/java/com/limelight/preferences/StreamSettings.kt"),
            File("src/main/java/com/limelight/preferences/StreamSettings.kt"),
        ).first(File::isFile).readText()
        val target = source.substringAfter("private val displayTargets by lazy")
            .substringBefore("private fun appDialogBuilder(")
        assertTrue(target.contains("PreferenceConfiguration.isExternalDisplayEnabled(requireContext())"))
        assertTrue(target.contains("return displayTargets.target()"))
        assertTrue(source.contains("return displayTargets.limits()"))
        val sheet = source.substringAfter("private fun showListChoiceSheet(")
            .substringBefore("val entries = pref.entries")
        assertTrue(sheet.contains("PreferenceConfiguration.RESOLUTION_PREF_STRING -> replaceSavedResolutionEntries()"))
        assertTrue(sheet.contains("PreferenceConfiguration.FPS_PREF_STRING -> replaceSavedFrameRateEntries()"))
        assertTrue(source.contains("displayTargets.clear()"))
    }
}
