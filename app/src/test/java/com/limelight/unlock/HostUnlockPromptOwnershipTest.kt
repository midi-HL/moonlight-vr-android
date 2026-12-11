package com.limelight.unlock

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HostUnlockPromptOwnershipTest {
    @Test
    fun closingWipesPendingPinBeforeQueuedSuccessCanConsumeIt() {
        val state = HostUnlockPromptOwnership()
        val pin = "1234".toCharArray()
        var wipes = 0
        val owner = state.begin { pin.fill(0.toChar()); wipes++ }!!

        state.close()

        assertTrue(pin.all { it == 0.toChar() })
        assertFalse(state.complete(owner))
        assertFalse(state.cancel(owner))
        assertEquals(1, wipes)
    }

    @Test
    fun replacementRetiresOldSuccessErrorAndNegativeCallbacksOnly() {
        val state = HostUnlockPromptOwnership()
        var oldWipes = 0
        var newWipes = 0
        val old = state.begin { oldWipes++ }!!
        val current = state.begin { newWipes++ }!!

        assertEquals(1, oldWipes)
        assertFalse(state.complete(old))
        assertFalse(state.cancel(old))
        assertTrue(state.complete(current))
        assertEquals(0, newWipes)
        assertFalse(state.cancel(current))
        assertFalse(state.complete(current))
    }

    @Test
    fun cancelAndRepeatedTerminalCallbacksWipeExactlyOnce() {
        val state = HostUnlockPromptOwnership()
        var wipes = 0
        val owner = state.begin { wipes++ }!!

        assertTrue(state.cancel(owner))
        assertFalse(state.cancel(owner))
        assertFalse(state.complete(owner))
        state.close()
        assertEquals(1, wipes)
    }

    @Test
    fun successTransfersOwnershipWithoutWipingConsumedPin() {
        val state = HostUnlockPromptOwnership()
        val pin = "1234".toCharArray()
        val owner = state.begin { pin.fill(0.toChar()) }!!

        assertTrue(state.complete(owner))
        state.close()

        assertEquals("1234", String(pin))
        assertFalse(state.complete(owner))
    }

    @Test
    fun closedUiRejectsLateNewPromptAndWipesItsOwnedPin() {
        val state = HostUnlockPromptOwnership()
        val pin = "1234".toCharArray()
        state.close()

        assertNull(state.begin { pin.fill(0.toChar()) })
        assertTrue(pin.all { it == 0.toChar() })
    }

    @Test
    fun biometricProducerConsumesOwnershipBeforeSavingOrSendingPin() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first(File::isDirectory)
        val source = File(root, "com/limelight/unlock/HostUnlockUi.kt").readText().replace("\r\n", "\n")
        val success = source.substringAfter("override fun onAuthenticationSucceeded(")
            .substringBefore("override fun onAuthenticationError(")
        assertTrue(success.contains("if (!promptOwnership.complete(owner)) return"))
        assertTrue(success.indexOf("promptOwnership.complete(owner)") < success.indexOf("onSuccess(authenticated)"))
        val error = source.substringAfter("override fun onAuthenticationError(")
        assertTrue(error.contains("if (!promptOwnership.cancel(owner)) return"))
        val release = source.substringAfter("fun release() {").substringBefore("@RequiresApi")
        assertTrue(release.indexOf("promptOwnership.close()") < release.indexOf("cancelPrompt()"))
        assertTrue(source.contains("onCancel = { Arrays.fill(pin"))
        assertTrue(source.contains("if (promptOwnership.isClosed) {\n                    Arrays.fill(pin"))
        assertTrue(source.contains("if (!promptOwnership.isClosed) onReset()"))
        assertTrue(source.contains("if (promptOwnership.isClosed) {\n                    input.text?.clear()"))
    }
}

