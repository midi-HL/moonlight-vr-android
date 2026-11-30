package com.limelight.crash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class CrashReportShareSnapshotTest {
    @Test
    fun snapshotRemainsReadableAfterPromptClearsThePendingReport() {
        val directory = Files.createTempDirectory("crash-share-test").toFile()
        try {
            val report = directory.resolve("last.txt").apply { writeText("first crash") }
            val snapshot = snapshotCrashReportForSharing(report)
            assertEquals(directory, snapshot.parentFile)
            assertTrue(report.delete())
            assertEquals("first crash", snapshot.readText())

            report.writeText("second crash")
            val nextSnapshot = snapshotCrashReportForSharing(report)
            assertNotEquals(snapshot.name, nextSnapshot.name)
            assertEquals("first crash", snapshot.readText())
            assertEquals("second crash", nextSnapshot.readText())
        } finally {
            directory.listFiles()?.forEach { it.delete() }
            directory.delete()
        }
    }
}
