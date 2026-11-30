package com.limelight.preferences

import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalImageFileCopyTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun successfulCopyReplacesOldImageOnlyAfterAllBytesAreStaged() {
        val destination = temporaryFolder.newFile("background.png")
        destination.writeBytes(byteArrayOf(1, 2, 3))
        val replacement = byteArrayOf(9, 8, 7, 6)

        val result = LocalImageFileCopy.copyAndReplace(
            ByteArrayInputStream(replacement), destination
        ) { staged, target ->
            assertArrayEquals(replacement, staged.readBytes())
            Files.move(
                staged.toPath(), target.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
            )
        }

        assertEquals(destination, result)
        assertArrayEquals(replacement, destination.readBytes())
        assertEquals(listOf("background.png"), temporaryFolder.root.list()?.sorted())
    }

    @Test
    fun failedProviderReadKeepsOldImageAndSkipsReplacement() {
        val destination = temporaryFolder.newFile("background.png")
        val oldImage = byteArrayOf(4, 5, 6)
        destination.writeBytes(oldImage)
        val source = object : java.io.InputStream() {
            private var emitted = false

            override fun read(): Int {
                if (emitted) throw IOException("provider stream failed")
                emitted = true
                return 42
            }
        }
        var replacementAttempted = false

        val error = runCatching {
            LocalImageFileCopy.copyAndReplace(source, destination) { _, _ -> replacementAttempted = true }
        }.exceptionOrNull()

        assertTrue(error is IOException)
        assertFalse(replacementAttempted)
        assertArrayEquals(oldImage, destination.readBytes())
        assertEquals(listOf("background.png"), temporaryFolder.root.list()?.sorted())
    }

    @Test
    fun failedReplacementKeepsOldImageAndRemovesStagedFile() {
        val destination = temporaryFolder.newFile("background.png")
        val oldImage = byteArrayOf(4, 5, 6)
        destination.writeBytes(oldImage)

        val error = runCatching {
            LocalImageFileCopy.copyAndReplace(
                ByteArrayInputStream(byteArrayOf(7, 8, 9)), destination
            ) { staged, _ ->
                assertTrue(staged.isFile)
                throw IOException("rename failed")
            }
        }.exceptionOrNull()

        assertTrue(error is IOException)
        assertArrayEquals(oldImage, destination.readBytes())
        assertEquals(listOf("background.png"), temporaryFolder.root.list()?.sorted())
    }
}
