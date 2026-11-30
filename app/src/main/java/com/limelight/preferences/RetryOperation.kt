package com.limelight.preferences

/** Retries a failing operation and returns as soon as one attempt succeeds. */
internal object RetryOperation {
    fun <T> run(
        maxAttempts: Int,
        retryDelayMs: Long,
        waitBeforeRetry: (Long) -> Unit = { Thread.sleep(it) },
        operation: () -> T,
    ): T {
        require(maxAttempts > 0) { "maxAttempts must be positive" }
        require(retryDelayMs >= 0L) { "retryDelayMs must not be negative" }

        var lastError: Exception? = null
        for (attempt in 0 until maxAttempts) {
            try {
                return operation()
            } catch (interrupted: InterruptedException) {
                throw interrupted
            } catch (error: Exception) {
                lastError = error
            }

            if (attempt + 1 < maxAttempts) {
                waitBeforeRetry(retryDelayMs)
            }
        }

        throw lastError ?: IllegalStateException("operation did not run")
    }
}
