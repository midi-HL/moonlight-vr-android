package com.limelight.vr

import org.junit.Assert.assertEquals
import org.junit.Test

class VrPageNavigationTest {
    @Test fun focusSurvivesHostReorderingAndReturningFromAnotherPage() {
        val cursor = VrPageNavigation()
        val hosts = List(8) { "host$it" }
        assertEquals(6, cursor.move("hosts", hosts, 3, 6, VrKeys.BUTTON_R1))
        assertEquals(7, cursor.move("hosts", hosts, 3, 6, VrKeys.DPAD_RIGHT))
        assertEquals(1, cursor.move("settings", hosts, 1, 5, VrKeys.DPAD_DOWN))
        assertEquals(0, cursor.selected("hosts", hosts.reversed()))
        assertEquals(7, cursor.selected("hosts", hosts))
        assertEquals(1, cursor.move("hosts", hosts, 3, 6, VrKeys.BUTTON_L1))
    }

    @Test fun shortLastRowAndMissingSelectionStayInBounds() {
        val cursor = VrPageNavigation()
        val keys = listOf("a","b","c","d")
        assertEquals(3, cursor.move("hosts", keys, 3, 6, VrKeys.DPAD_DOWN, 2))
        assertEquals(0, cursor.selected("hosts", keys.take(2)))
        assertEquals(0, cursor.move("hosts", emptyList(), 3, 6, VrKeys.DPAD_DOWN))
    }
}
