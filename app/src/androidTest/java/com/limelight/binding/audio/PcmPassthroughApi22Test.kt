package com.limelight.binding.audio

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.nvstream.jni.MoonBridge
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real API 22 constructor and byte[] write overload, not a platform stub. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 22, maxSdkVersion = 22)
class PcmPassthroughApi22Test {
    @Test
    fun stereoPcmCanSetupWriteAndCleanUpOnTheMinimumSupportedApi() {
        val renderer = PcmPassthroughRenderer(
            InstrumentationRegistry.getInstrumentation().targetContext,
        )
        try {
            assertEquals(0, renderer.setup(MoonBridge.AUDIO_CONFIGURATION_STEREO, 48000, 240,
                MoonBridge.AUDIO_CODEC_PCM_S16, 0))
            renderer.start()
            val silence = ByteArray(240 * 2 * 2)
            renderer.playEncodedAudio(silence, silence.size)
            renderer.stop()
        } finally {
            renderer.cleanup()
        }
    }
}
