package com.limelight.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class DynamicShortcutReaperTest {
    private data class Shortcut(val id: String, val rank: Int)

    @Test(timeout = 1000)
    fun fullSnapshotRemovesOnceAndReturnsWithRoomForTheNewShortcut() {
        val snapshot = listOf(Shortcut("first", 0), Shortcut("last", 1))
        val removed = mutableListOf<String>()

        DynamicShortcutReaper.reap(snapshot, 2, { it.rank }) { removed += it.id }

        assertEquals(listOf("last"), removed)
        assertEquals(2, snapshot.size)
    }

    @Test(timeout = 1000)
    fun overfullSnapshotRemovesEachLowestPriorityEntryOnlyOnce() {
        val snapshot = listOf(Shortcut("keep", 0), Shortcut("middle", 1), Shortcut("last", 2))
        val removed = mutableListOf<String>()

        DynamicShortcutReaper.reap(snapshot, 2, { it.rank }) { removed += it.id }

        assertEquals(listOf("last", "middle"), removed)
    }

    @Test
    fun belowCapacityDoesNotRemoveExistingEntries() {
        val removed = mutableListOf<String>()
        DynamicShortcutReaper.reap(listOf(Shortcut("keep", 0)), 2, { it.rank }) { removed += it.id }
        assertEquals(emptyList<String>(), removed)
    }

    @Test(timeout = 1000)
    fun zeroCapacityAndEmptySnapshotAlwaysTerminate() {
        val removed = mutableListOf<String>()
        DynamicShortcutReaper.reap(emptyList<Shortcut>(), 0, { it.rank }) { removed += it.id }
        DynamicShortcutReaper.reap(listOf(Shortcut("only", 0)), 0, { it.rank }) { removed += it.id }
        assertEquals(listOf("only"), removed)
    }
}
