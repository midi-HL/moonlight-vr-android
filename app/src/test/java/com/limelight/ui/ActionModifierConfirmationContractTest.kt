package com.limelight.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Couples the shared press reducer to the two action modifiers that used to accept bare UP. */
class ActionModifierConfirmationContractTest {
    @Test
    fun actionSheetAndEasyTierWirePressIdentityAndFocusRetirement() {
        val sourceRoot = listOf(File("src/main/java"), File("app/src/main/java")).first(File::isDirectory)
        val modifiers = listOf(
            "com/limelight/utils/AppActionSheet.kt" to "private fun Modifier.actionSheetPressFeedback(",
            "com/limelight/utils/easytier/EasyTierController.kt" to "private fun Modifier.handleGamepadConfirm(",
        )
        modifiers.forEach { (path, declaration) ->
            val source = File(sourceRoot, path).readText()
            val start = source.indexOf(declaration)
            assertTrue("$path must retain the actual action modifier", start >= 0)
            val end = source.indexOf("\n    @Composable", start).takeIf { it >= 0 } ?: source.length
            val modifier = source.substring(start, end)
            listOf(
                "ConfirmKeyOwnership()", "onFocusChanged", "ownership.clear()",
                "KeyEvent.ACTION_DOWN", "ownership.down(nativeEvent.deviceId, nativeEvent.keyCode, nativeEvent.downTime, nativeEvent.repeatCount)",
                "KeyEvent.ACTION_UP", "ownership.up(", "nativeEvent.isCanceled",
            ).forEach { contract -> assertTrue("$path lacks $contract", modifier.contains(contract)) }
            assertFalse("$path must not activate an unmatched release",
                modifier.contains("if (nativeEvent.action == KeyEvent.ACTION_UP) onClick()"))
        }
    }

    @Test
    fun movingFocusDuringAHeldButtonDoesNotActivateEitherAction() {
        val previousAction = ConfirmKeyOwnership()
        val nextAction = ConfirmKeyOwnership()
        previousAction.down(1, 96, 100L, 0)
        previousAction.clear() // onFocusChanged(false)
        nextAction.down(1, 96, 100L, 1) // a held-key repeat can reach the new target
        assertFalse(nextAction.up(1, 96, 100L, canceled = false))
        assertFalse(previousAction.up(1, 96, 100L, canceled = false))
        nextAction.down(1, 96, 200L, 0)
        assertTrue(nextAction.up(1, 96, 200L, canceled = false))
    }

    @Test
    fun canceledServiceToggleAndOtherControllerReleaseDoNotConfirm() {
        val serviceToggle = ConfirmKeyOwnership()
        serviceToggle.down(1, 96, 100L, 0)
        assertFalse(serviceToggle.up(2, 96, 100L, canceled = false))
        assertFalse(serviceToggle.up(1, 96, 100L, canceled = true))
        assertFalse(serviceToggle.up(1, 96, 100L, canceled = false))
    }
}
