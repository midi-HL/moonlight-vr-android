package com.limelight.utils

import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ConfigurationSnapshotFilesTest {
    @get:Rule val directory = TemporaryFolder()

    @Test fun successfulReplacementPublishesCompleteNewBytes() {
        val target = directory.newFile("latest.json").apply { writeText("old snapshot") }
        ConfigurationSnapshotFiles.replace(target, "new snapshot".toByteArray())
        assertEquals("new snapshot", target.readText())
        assertEquals(listOf(target.name), directory.root.list()!!.toList())
    }

    @Test fun renameFailurePreservesPreviousSnapshotAndCleansStagingFile() {
        val target = directory.newFile("latest.json").apply { writeText("previous") }
        try {
            ConfigurationSnapshotFiles.replace(target, "replacement".toByteArray()) { staged, current ->
                assertEquals("replacement", staged.readText())
                assertEquals("previous", current.readText())
                false
            }
            fail("Expected failed replacement")
        } catch (_: IOException) {
            assertEquals("previous", target.readText())
            assertEquals(listOf(target.name), directory.root.list()!!.toList())
        }
    }

    @Test fun thrownReplaceFailureAlsoPreservesPreviousIdentity() {
        val target = directory.newFile("client.key").apply { writeText("previous key") }
        val failure = IOException("read-only storage")
        try {
            ConfigurationSnapshotFiles.replace(target, byteArrayOf(1, 2, 3)) { _, _ -> throw failure }
            fail("Expected failed replacement")
        } catch (error: IOException) {
            assertSame(failure, error)
            assertEquals("previous key", target.readText())
            assertEquals(listOf(target.name), directory.root.list()!!.toList())
        }
    }

    @Test fun concurrentWritesUseDistinctCompleteStagingFiles() {
        val target = directory.newFile("latest.json").apply { writeText("previous") }
        val bothWritten = CountDownLatch(2)
        val pool = Executors.newFixedThreadPool(2)
        val stagedNames = java.util.Collections.synchronizedSet(mutableSetOf<String>())
        try {
            val tasks = listOf("first", "second").map { content ->
                pool.submit {
                    ConfigurationSnapshotFiles.replace(target, content.toByteArray()) { staged, current ->
                        assertEquals(content, staged.readText())
                        stagedNames.add(staged.name)
                        bothWritten.countDown()
                        assertTrue(bothWritten.await(5, TimeUnit.SECONDS))
                        staged.renameTo(current)
                    }
                }
            }
            tasks.forEach { it.get(10, TimeUnit.SECONDS) }
            assertEquals(2, stagedNames.size)
            assertTrue(target.readText() in setOf("first", "second"))
            assertEquals(listOf(target.name), directory.root.list()!!.toList())
        } finally { pool.shutdownNow() }
    }

    @Test fun confirmedEmptyDirectoryDoesNotReadAnyDocument() {
        val read = ConfigurationSnapshotFiles.readAll(emptyList<String>()) {
            throw AssertionError("Empty directory has no document")
        }
        assertTrue(read.isEmpty())
    }

    @Test fun transientReadFailureAbortsInsteadOfReturningEmptyOrPartialBackups() {
        val failure = IOException("SAF provider unavailable")
        val visited = mutableListOf<String>()
        try {
            ConfigurationSnapshotFiles.readAll(listOf("readable", "failed", "later")) { name ->
                visited += name
                if (name == "failed") throw failure
                "backup for $name"
            }
            fail("Provider failure must abort before initialization or writeback")
        } catch (error: IOException) {
            assertSame(failure, error)
            assertEquals(listOf("readable", "failed"), visited)
        }
    }
}
