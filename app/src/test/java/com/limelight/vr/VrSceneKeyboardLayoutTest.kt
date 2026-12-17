package com.limelight.vr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VrSceneKeyboardLayoutTest {
    @Test fun textRowsMatchTheTenColumnGridAndHaveUniqueFocusKeys() {
        val rows = VrSceneKeyboardLayout.textRows(shifted = false, symbolsPage = false)
        assertEquals(listOf("1234567890", "qwertyuiop", "asdfghjkl⌫"),
            rows.take(3).map { it.joinToString("") { key -> key.label } })
        assertEquals(listOf(10, 10, 10, 10), rows.map { it.size })
        assertEquals(rows.flatten().size, rows.flatten().map { it.id }.toSet().size)
        assertTrue(rows.last().any { it.action == VrSceneKeyboardLayout.Action.SHIFT })
        assertTrue(rows.last().any { it.action == VrSceneKeyboardLayout.Action.SPACE })
        assertTrue(rows.last().any { it.action == VrSceneKeyboardLayout.Action.SYMBOLS })
    }

    @Test fun symbolRowsRemainAlignedAndEveryControlHasStableFocusIdentity() {
        val rows = VrSceneKeyboardLayout.textRows(shifted = false, symbolsPage = true)
        assertEquals(listOf(10, 10, 10, 10), rows.map { it.size })
        assertEquals(rows.flatten().size, rows.flatten().map { it.id }.toSet().size)
        assertEquals("!@#$%^&*()", rows.first().joinToString("") { it.label })
        assertTrue(rows.flatten().any { it.action == VrSceneKeyboardLayout.Action.TEXT })
        assertTrue(rows.flatten().any { it.action == VrSceneKeyboardLayout.Action.DONE })
    }

    @Test fun numberPadHonorsInputTypeAndKeepsItsFourByFourFootprint() {
        val decimalSigned = VrSceneKeyboardLayout.numericRows(allowDecimal = true, allowSigned = true)
        val integer = VrSceneKeyboardLayout.numericRows(allowDecimal = false, allowSigned = false)
        assertEquals(listOf(4, 4, 4, 4), decimalSigned.map { it.size })
        assertEquals(listOf(4, 4, 4, 4), integer.map { it.size })
        assertEquals(".", decimalSigned[1][3].insert)
        assertEquals("-", decimalSigned[2][3].insert)
        assertFalse(integer[1][3].label.isNotEmpty())
        assertFalse(integer[2][3].label.isNotEmpty())
    }
}
