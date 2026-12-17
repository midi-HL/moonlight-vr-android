package com.limelight.gamemenu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VrStreamCardsTest {
    private fun cards(vararg items: GameMenu.MenuOption) = vrMenuOptionCards(
        items.toList(),
        onOption = { it.runnable!!.run() },
        onToggle = { it.toggleAction!!.run() },
        onSegment = { it.runnable.run() }
    )

    private fun option(
        title: String,
        control: GameMenu.InlineControl,
        open: Runnable? = null
    ) = GameMenu.MenuOption(title, false, open, null, false, true,
        showChevron = open != null, inlineControl = control)

    @Test
    fun touchModeHasAnIndependentDetailsEntryAlongsideItsPresets() {
        val calls = mutableListOf<String>()
        val segment = GameMenu.SegmentOption("Trackpad", false, { calls += "preset" })
        val touch = option("Touch", GameMenu.InlineControl.Segmented(listOf(segment))) { calls += "details" }
        val rows = cards(touch)
        assertEquals(listOf("Touch", "Trackpad"), rows.map { it.title })
        assertEquals("›", rows.first().status)
        rows.first().activate!!.invoke()
        assertEquals(listOf("details"), calls)
        rows.last().activate!!.invoke()
        assertEquals(listOf("details", "preset"), calls)
    }

    @Test
    fun enabledCrownOpensDetailsWithoutTurningItOff() {
        var enabled = true
        var opened = 0
        val crown = option("Crown", GameMenu.InlineControl.Toggle(true) { enabled = false }) { opened++ }
        val rows = cards(crown)
        assertEquals(2, rows.map { it.key }.distinct().size)
        rows.single { it.status == "›" }.activate!!.invoke()
        assertTrue(enabled)
        rows.single { it.checked == true }.activate!!.invoke()
        assertEquals(false, enabled)
        assertEquals(1, opened)
    }

    @Test
    fun disabledCrownAndPerformancePresetsHaveNoDeadSubmenuEntry() {
        var changes = 0
        val toggle = option("Crown", GameMenu.InlineControl.Toggle(false) { changes++ })
        val segment = GameMenu.SegmentOption("Off", true, { changes++ })
        val presets = option("Performance", GameMenu.InlineControl.Segmented(listOf(segment)))
        val rows = cards(toggle, presets)
        assertEquals(listOf("Crown", "Off"), rows.map { it.title })
        assertEquals("✓", rows.last().status)
        rows.first().activate!!.invoke()
        assertEquals(1, changes)
    }

    @Test
    fun opacityFollowsTheSharedStopsAndBoundsOfTheGameMenu() {
        assertEquals(.4f, vrMenuOpacity(0), .0001f)
        assertEquals(.9f, vrMenuOpacity(90), .0001f)
        assertEquals(1f, vrMenuOpacity(120), .0001f)
        assertEquals(40, GameMenuOpacityEditor.step(40, -1))
        assertEquals(87, GameMenuOpacityEditor.step(90, -1))
        assertEquals(93, GameMenuOpacityEditor.step(90, 1))
        assertEquals(100, GameMenuOpacityEditor.step(99, 1))
        assertEquals(100, GameMenuOpacityEditor.step(100, 1))
    }
}
