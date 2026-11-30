package com.limelight.gamemenu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AbrModeMenuOptionsTest {
    private val values = listOf("quality", "balanced", "lowLatency")
    private val names = listOf("Quality", "Balanced", "Low latency")

    @Test
    fun confirmationAppliesTheChosenModeBeforeReturningWithoutClosingTheMenu() {
        val actions = mutableListOf<String>()
        val options = createAbrModeMenuOptions(
            names, values, "balanced", "Cancel",
            onSelect = { actions += it },
            onBack = { actions += "back" }
        )

        assertEquals(listOf(false, true, false, false), options.map { it.selected })
        assertTrue(options.all { it.isKeepDialog })
        assertTrue(options.all { !it.isWithGameFocus })
        options[2].runnable!!.run()
        assertEquals(listOf("lowLatency", "back"), actions)
    }

    @Test
    fun cancelReturnsToTheParentPageWithoutChangingTheMode() {
        var backCount = 0
        val options = createAbrModeMenuOptions(
            names, values, "quality", "Cancel",
            onSelect = { error("Cancel must not persist a mode") },
            onBack = { backCount++ }
        )

        assertEquals("Cancel", options.last().label)
        assertFalse(options.last().selected)
        options.last().runnable!!.run()
        assertEquals(1, backCount)
    }

    @Test
    fun missingLocalizedNamesKeepTheUnderlyingModeAvailable() {
        val options = createAbrModeMenuOptions(
            names.take(1), values, "unknown", "Cancel", {}, {}
        )

        assertEquals(listOf("Quality", "balanced", "lowLatency", "Cancel"), options.map { it.label })
        assertTrue(options.none { it.selected })
    }
}
