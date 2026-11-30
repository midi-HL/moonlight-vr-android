package com.limelight.nvstream.http

import okhttp3.MediaType
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class ClipboardBlobReaderTest {
    @Test
    fun rejectsDeclaredOversizeBeforeOpeningTheBody() {
        val body = object : ResponseBody() {
            override fun contentType(): MediaType? = null
            override fun contentLength(): Long = 9
            override fun source(): BufferedSource = error("The oversized body must not be read")
        }

        assertThrows(IOException::class.java) { readClipboardBlob(body, 8) }
    }

    @Test
    fun rejectsUnknownLengthAndIncorrectlyDeclaredOversize() {
        for (declaredSize in listOf(-1L, 4L)) {
            assertThrows(IOException::class.java) {
                readClipboardBlob(body(ByteArray(9), declaredSize), 8)
            }
        }
    }

    @Test
    fun acceptsExactLimitSmallerBodiesAndEmptyResponses() {
        for (bytes in listOf(byteArrayOf(), byteArrayOf(1), ByteArray(8) { it.toByte() })) {
            for (declaredSize in listOf(-1L, bytes.size.toLong())) {
                assertArrayEquals(bytes, readClipboardBlob(body(bytes, declaredSize), 8))
            }
        }
        assertArrayEquals(byteArrayOf(), readClipboardBlob(body(byteArrayOf(), -1), 0))
    }

    private fun body(bytes: ByteArray, declaredSize: Long): ResponseBody = object : ResponseBody() {
        private val buffer = Buffer().write(bytes)
        override fun contentType(): MediaType? = null
        override fun contentLength(): Long = declaredSize
        override fun source(): BufferedSource = buffer
    }
}
