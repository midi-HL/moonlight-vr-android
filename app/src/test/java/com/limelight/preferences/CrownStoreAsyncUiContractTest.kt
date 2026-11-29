package com.limelight.preferences

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrownStoreAsyncUiContractTest {
    @Test
    fun queuedAndLateCompletionsAreDroppedAfterOwnerDestruction() {
        val lifetime = CrownStoreUiLifetime()
        var shown = 0
        val queuedCompletion = { lifetime.runIfActive(false, false) { shown++ } }

        lifetime.runIfActive(false, false) { shown++ }
        assertEquals(1, shown)
        lifetime.close()
        queuedCompletion()
        lifetime.runIfActive(false, false) { shown++ }
        assertEquals(1, shown)
    }

    @Test
    fun finishingAndDestroyedOwnersAreRejectedBeforeUiEffects() {
        val lifetime = CrownStoreUiLifetime()
        var shown = 0
        lifetime.runIfActive(true, false) { shown++ }
        lifetime.runIfActive(false, true) { shown++ }
        assertEquals(0, shown)
        // An external browser can pause this live instance without retiring its callbacks.
        lifetime.runIfActive(false, false) { shown++ }
        assertEquals(1, shown)
    }

    @Test
    fun asynchronousUiPostsShareTheOwnerGateAndDestroyCleanup() {
        val source = activitySource()
        assertEquals(1, Regex("""mainHandler\.post\s*\{""").findAll(source).count())
        val callback = source.substringAfter("private fun postActivityUi(")
            .substringBefore("private fun selectTab(")
        assertTrue(callback.contains("uiLifetime.runIfActive(isFinishing, isDestroyed, action)"))
        val destruction = source.substringAfter("override fun onDestroy()")
            .substringBefore("private fun postActivityUi(")
        assertTrue(destruction.contains("uiLifetime.close()"))
        assertTrue(destruction.contains("mainHandler.removeCallbacksAndMessages(null)"))
        assertTrue(destruction.contains("developerDeviceCodeDialog?.dismiss()"))
    }

    @Test
    fun eachImportPreviewRetainsItsOwnProfileForInstallAndMerge() {
        val source = activitySource()
        assertFalse(source.contains("pendingCrownShareImport"))
        val preview = source.substringAfter("private fun showCrownShareImportPreview(")
            .substringBefore("private fun importCrownShareAsNew(")
        assertTrue(preview.contains("importCrownShareAsNew(profile)"))
        assertTrue(preview.contains("showCrownShareMergeTargetDialog(profile)"))
        val install = source.substringAfter("private fun importCrownShareAsNew(")
            .substringBefore("private fun showCrownShareMergeTargetDialog(")
        assertTrue(install.contains("profile: CrownProfileShareManager.ImportedProfile"))
        assertTrue(install.contains("CrownProfileShareManager.payloadForInstallAsNew(profile)"))
        val merge = source.substringAfter("private fun showCrownShareMergeTargetDialog(")
            .substringBefore("override fun onActivityResult(")
        assertTrue(merge.contains("profile: CrownProfileShareManager.ImportedProfile"))
        assertTrue(merge.contains("helper.mergeConfig(profile.payload, ids[which].toLong())"))
    }

    private fun activitySource(): String = listOf(
        File("app/src/main/java/com/limelight/preferences/CrownStoreActivity.kt"),
        File("src/main/java/com/limelight/preferences/CrownStoreActivity.kt")
    ).first(File::isFile).readText()
}
