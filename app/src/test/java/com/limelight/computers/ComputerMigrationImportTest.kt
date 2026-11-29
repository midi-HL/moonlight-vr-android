package com.limelight.computers

import com.limelight.nvstream.http.ComputerDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComputerMigrationImportTest {
    @Test
    fun failedInsertStopsImportAndReportsFailure() {
        val attempted = mutableListOf<String>()
        val result = ComputerMigrationImport.apply(
            listOf(computer("first"), computer("failed"), computer("last")),
            hasComputerUuid = { false }
        ) { details ->
            attempted.add(details.uuid!!)
            details.uuid != "failed"
        }

        assertFalse(result)
        assertEquals(listOf("first", "failed"), attempted)
    }

    @Test
    fun currentRecordsAndFirstImportedSnapshotsWinOverDuplicates() {
        val existing = mutableSetOf("current")
        val importedNames = mutableListOf<String>()
        val result = ComputerMigrationImport.apply(
            listOf(computer("current", "stale"), computer("new", "newest"), computer("new", "older")),
            existing::contains
        ) { details ->
            importedNames.add(details.name!!)
            existing.add(details.uuid!!)
            true
        }

        assertTrue(result)
        assertEquals(listOf("newest"), importedNames)
    }

    @Test
    fun missingUuidFailsWithoutAttemptingWrite() {
        var written = false
        val result = ComputerMigrationImport.apply(
            listOf(computer(null)),
            hasComputerUuid = { false }
        ) {
            written = true
            true
        }

        assertFalse(result)
        assertFalse(written)
    }

    private fun computer(uuid: String?, name: String = uuid ?: "missing") = ComputerDetails().apply {
        this.uuid = uuid
        this.name = name
    }
}
