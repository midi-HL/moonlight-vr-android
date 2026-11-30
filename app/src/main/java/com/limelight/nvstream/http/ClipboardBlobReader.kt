package com.limelight.nvstream.http

import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Bounds both declared and unknown-length clipboard responses before materializing their bytes. */
internal fun readClipboardBlob(body: ResponseBody, maxBytes: Int): ByteArray {
    require(maxBytes >= 0)
    if (body.contentLength() > maxBytes.toLong()) {
        throw IOException("Clipboard blob exceeds $maxBytes byte cap")
    }
    val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
    val buffer = ByteArray(8192)
    return body.byteStream().use { input ->
        var total = 0
        while (true) {
            // Read one sentinel byte beyond the cap without allocating the oversized body.
            val allowed = minOf(buffer.size.toLong(), maxBytes.toLong() - total + 1L).toInt()
            val count = input.read(buffer, 0, allowed)
            if (count == -1) break
            if (count > maxBytes - total) {
                throw IOException("Clipboard blob exceeds $maxBytes byte cap")
            }
            output.write(buffer, 0, count)
            total += count
        }
        output.toByteArray()
    }
}
