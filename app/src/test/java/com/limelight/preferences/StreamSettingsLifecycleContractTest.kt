package com.limelight.preferences

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamSettingsLifecycleContractTest {
    @Test
    fun dllPickerUsesTheNonemptyAtomicStager() {
        val staging = streamSettingsSource().substringAfter("private fun stageFramegenLosslessDll(")
            .substringBefore("private fun computeBackgroundDecodeSize(")
        assertTrue(staging.contains("FramegenDllStager.stage("))
        assertTrue(staging.contains("android.system.Os.rename("))
        assertFalse(staging.contains("targetFile.outputStream()"))
        assertFalse(staging.contains("return@repeat"))
    }

    @Test
    fun developerAuthorizationDialogIsDisposedWithItsPreferenceView() {
        val source = streamSettingsSource()
        val destroyView = source.substringAfter("override fun onDestroyView()")
            .substringBefore("private val shizukuAuthorizationListener")

        assertTrue(destroyView.contains("developerDeviceCodeDialog?.dismiss()"))
        assertTrue(destroyView.contains("developerDeviceCodeDialog = null"))
        assertTrue(destroyView.indexOf("developerDeviceCodeDialog?.dismiss()") < destroyView.indexOf("super.onDestroyView()"))
    }

    @Test
    fun queuedAuthorizationUiEffectsRequireTheCurrentPreferenceView() {
        val source = streamSettingsSource()
        val activeAttempt = source.substringAfter("private fun runIfDeveloperAttemptActive(")
            .substringBefore("private fun showDeveloperUnlockToastIfActive(")
        val newDeviceCode = source.substringAfter("val deviceCode = GitHubDeviceAuthorization.pendingDeviceCode(ctx, scope)")
            .substringBefore("developerUnlockVerificationRunning = false")
        val completion = source.substringAfter("private fun completeDeveloperUnlockVerification(")
            .substringBefore("private fun failDeveloperUnlockVerification(")
        val failure = source.substringAfter("private fun failDeveloperUnlockVerification(")
            .substringBefore("private fun openDeveloperProjectPage(")
        val dialog = source.substringAfter("private fun showDeveloperDeviceCodeDialog(")
            .substringBefore("private fun completeDeveloperUnlockVerification(")

        assertTrue(activeAttempt.contains("!settingsChoiceViewDestroyed"))
        assertTrue(newDeviceCode.contains("!settingsChoiceViewDestroyed"))
        assertTrue(completion.contains("settingsChoiceViewDestroyed"))
        assertTrue(failure.contains("!settingsChoiceViewDestroyed"))
        assertTrue(dialog.contains("if (!isAdded || settingsChoiceViewDestroyed) return"))
        assertTrue(dialog.contains("clearDeveloperPendingDeviceCode(appContext)"))
        assertFalse(dialog.contains("clearDeveloperPendingDeviceCode(requireContext()"))
    }

    private fun streamSettingsSource(): String = listOf(
        File("app/src/main/java/com/limelight/preferences/StreamSettings.kt"),
        File("src/main/java/com/limelight/preferences/StreamSettings.kt"),
    ).first(File::isFile).readText()
}
