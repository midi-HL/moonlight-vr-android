package com.limelight.binding.audio

/** Finishes a failed capture on the UI thread without letting an old capture touch a new one. */
internal object MicrophoneCaptureFailureState {
    fun finish(
        dispatch: (() -> Unit) -> Unit,
        isCurrent: () -> Boolean,
        clearRecording: () -> Unit,
        releaseRoute: (onReleased: () -> Unit) -> Unit,
        publishFailure: () -> Unit,
    ) {
        dispatch {
            if (!isCurrent()) return@dispatch
            clearRecording()
            releaseRoute {
                dispatch {
                    if (isCurrent()) publishFailure()
                }
            }
        }
    }
}
