package com.limelight.preferences

import java.io.File
import java.io.IOException
import java.io.InputStream

/** A complete, nonempty replacement must exist before the previously selected DLL is changed. */
internal object FramegenDllStager {
    fun stage(
        destination: File,
        openSource: () -> InputStream,
        replace: (temporary: File, destination: File) -> Unit,
        emptyFileError: () -> IOException,
        waitBeforeRetry: (Long) -> Unit = { Thread.sleep(it) },
    ): File = RetryOperation.run(
        maxAttempts = 5,
        retryDelayMs = 120L,
        waitBeforeRetry = waitBeforeRetry,
    ) {
        openSource().use { input ->
            LocalImageFileCopy.copyAndReplace(input, destination) { temporary, target ->
                if (temporary.length() <= 0L) throw emptyFileError()
                replace(temporary, target)
            }
        }
    }
}
