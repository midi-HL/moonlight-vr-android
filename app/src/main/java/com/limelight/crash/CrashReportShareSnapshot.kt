package com.limelight.crash

import java.io.File

/** Keep the granted file alive after clearing the rolling pending report. */
internal fun snapshotCrashReportForSharing(report: File): File {
    val snapshot = File.createTempFile("shared-", ".txt", report.parentFile)
    try {
        report.copyTo(snapshot, overwrite = true)
        return snapshot
    } catch (error: Exception) {
        snapshot.delete()
        throw error
    }
}
