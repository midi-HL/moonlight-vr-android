package com.limelight.preferences

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FramegenDllStagerTest {
    @Test
    fun oneShotProviderIsOpenedOnceAfterSuccessfulCopy() = withDestination { directory, destination ->
        var opens = 0
        val bytes = "complete-new-dll".toByteArray()

        stage(destination, openSource = {
            opens++
            check(opens == 1) { "The provider only supports one successful read" }
            ByteArrayInputStream(bytes)
        })

        assertEquals(1, opens)
        assertArrayEquals(bytes, destination.readBytes())
        assertEquals(listOf(destination.name), directory.listFiles().orEmpty().map(File::getName))
    }

    @Test
    fun exhaustedReadFailuresPreserveTheSelectedDll() = withDestination { directory, destination ->
        val original = destination.readBytes()
        var opens = 0

        expectFailure {
            stage(destination, openSource = {
                opens++
                object : InputStream() {
                    override fun read(): Int = throw IOException("provider read failed")
                }
            })
        }

        assertEquals(5, opens)
        assertArrayEquals(original, destination.readBytes())
        assertEquals(listOf(destination.name), directory.listFiles().orEmpty().map(File::getName))
    }

    @Test
    fun emptyReplacementNeverOverwritesTheSelectedDll() = withDestination { _, destination ->
        val original = destination.readBytes()
        expectFailure { stage(destination) { ByteArrayInputStream(byteArrayOf()) } }
        assertArrayEquals(original, destination.readBytes())
    }

    @Test
    fun failedAttemptIsDiscardedBeforeSuccessfulReplacement() = withDestination { directory, destination ->
        var opens = 0
        val bytes = "successful-retry".toByteArray()

        stage(destination, openSource = {
            opens++
            if (opens == 1) throw IOException("provider not ready")
            ByteArrayInputStream(bytes)
        })

        assertEquals(2, opens)
        assertArrayEquals(bytes, destination.readBytes())
        assertEquals(listOf(destination.name), directory.listFiles().orEmpty().map(File::getName))
    }

    private fun stage(destination: File, openSource: () -> InputStream): File = FramegenDllStager.stage(
        destination = destination,
        openSource = openSource,
        replace = { temporary, target ->
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING)
        },
        emptyFileError = { IOException("empty DLL") },
        waitBeforeRetry = {},
    )

    private fun withDestination(test: (File, File) -> Unit) {
        val directory = Files.createTempDirectory("framegen-dll-stager").toFile()
        try {
            val destination = File(directory, "Lossless.dll").apply { writeText("previous-selected-dll") }
            test(directory, destination)
        } finally {
            assertTrue(directory.deleteRecursively())
        }
    }

    private fun expectFailure(operation: () -> Unit) {
        var failed = false
        try {
            operation()
        } catch (_: IOException) {
            failed = true
        }
        assertTrue("The staging attempt must report failure", failed)
    }
}
