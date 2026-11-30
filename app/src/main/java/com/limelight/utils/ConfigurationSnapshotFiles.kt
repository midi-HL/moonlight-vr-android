package com.limelight.utils

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Failed reads never turn an existing backup into an empty-directory result. */
internal object ConfigurationSnapshotFiles {
    fun <T> readAll(candidates: List<T>, read: (T) -> String): List<Pair<T, String>> =
        candidates.map { candidate -> candidate to read(candidate) }

    /** Android's same-directory rename replaces atomically; never delete the previous file first. */
    fun replace(
        target: File,
        bytes: ByteArray,
        rename: (File, File) -> Boolean = { from, to -> from.renameTo(to) },
    ) {
        val directory = target.absoluteFile.parentFile ?: throw IOException("Missing snapshot directory")
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IOException("Unable to create snapshot directory")
        }
        val temporary = File.createTempFile("${target.name}.", ".tmp", directory)
        try {
            FileOutputStream(temporary).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            if (!rename(temporary, target)) {
                throw IOException("Unable to replace snapshot: ${target.name}")
            }
        } finally {
            temporary.delete()
        }
    }
}
