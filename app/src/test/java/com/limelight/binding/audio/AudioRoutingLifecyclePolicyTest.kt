package com.limelight.binding.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class AudioRoutingLifecyclePolicyTest {
    @Test
    fun resumeOnlyRecreatesTrackAfterPause() {
        val gate = AudioRendererResumeGate()
        var trackCreations = 1
        assertFalse(gate.resume { trackCreations++; true })
        assertEquals(1, trackCreations)
        gate.pause { assertTrue(gate.isPaused) }
        assertTrue(gate.resume { trackCreations++; true })
        assertFalse(gate.isPaused)
        assertFalse(gate.resume { trackCreations++; true })
        assertEquals(2, trackCreations)
    }

    @Test
    fun concurrentResumeCallsCannotBothRecreateTheTrack() {
        val gate = AudioRendererResumeGate()
        gate.pause {}
        val workers = Executors.newFixedThreadPool(2)
        val start = CountDownLatch(1)
        try {
            val results = (1..2).map {
                workers.submit<Boolean> {
                    assertTrue(start.await(5, TimeUnit.SECONDS))
                    gate.resume { true }
                }
            }
            start.countDown()
            assertEquals(1, results.count { it.get(5, TimeUnit.SECONDS) })
        } finally {
            workers.shutdownNow()
        }
    }

    @Test
    fun resumeWaitsUntilPauseHasReleasedThePreviousTrack() {
        val gate = AudioRendererResumeGate()
        val workers = Executors.newFixedThreadPool(2)
        val releaseStarted = CountDownLatch(1)
        val finishRelease = CountDownLatch(1)
        val resumeStarted = CountDownLatch(1)
        val trackCreationStarted = CountDownLatch(1)
        val resumeThread = AtomicReference<Thread>()
        try {
            val pause = workers.submit {
                gate.pause {
                    releaseStarted.countDown()
                    assertTrue(finishRelease.await(5, TimeUnit.SECONDS))
                }
            }
            assertTrue(releaseStarted.await(5, TimeUnit.SECONDS))
            val resume = workers.submit<Boolean> {
                resumeThread.set(Thread.currentThread())
                resumeStarted.countDown()
                gate.resume {
                    trackCreationStarted.countDown()
                    true
                }
            }
            assertTrue(resumeStarted.await(5, TimeUnit.SECONDS))
            val blockedDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (resumeThread.get().state != Thread.State.BLOCKED && System.nanoTime() < blockedDeadline) {
                Thread.yield()
            }
            assertEquals(Thread.State.BLOCKED, resumeThread.get().state)
            assertEquals(1L, trackCreationStarted.count)
            finishRelease.countDown()
            pause.get(5, TimeUnit.SECONDS)
            assertTrue(trackCreationStarted.await(5, TimeUnit.SECONDS))
            assertTrue(resume.get(5, TimeUnit.SECONDS))
        } finally {
            finishRelease.countDown()
            workers.shutdownNow()
        }
    }

    @Test
    fun failedTrackRecreationKeepsPausedStateForRetry() {
        val gate = AudioRendererResumeGate()
        gate.pause {}
        assertFalse(gate.resume { false })
        assertTrue(gate.isPaused)
        var creations = 0
        assertTrue(gate.resume { creations++; true })
        assertEquals(1, creations)
    }

    @Test
    fun communicationSessionKeyIsNeverUsedAsRecordingInput() {
        val communication = MicrophoneInputDevice(
            key = "communication-session:26:42", id = 42, type = 26,
            name = "headset output", persistentKey = null, communication = true
        )
        val recording = MicrophoneInputDevice(
            key = "session:26:9", id = 9, type = 26,
            name = "headset microphone", persistentKey = null, communication = false
        )
        assertEquals(DEFAULT_MICROPHONE_INPUT, recordingInputKey(communication, null))
        assertEquals(recording.key, recordingInputKey(communication, recording))
        assertEquals(recording.key, recordingInputKey(recording, null))
        assertEquals(DEFAULT_MICROPHONE_INPUT, recordingInputKey(null, null))
        assertTrue(requiresBluetoothRecordingBinding(7))
        assertFalse(requiresBluetoothRecordingBinding(26))
    }
}
