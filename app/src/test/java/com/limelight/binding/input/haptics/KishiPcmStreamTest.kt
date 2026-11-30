package com.limelight.binding.input.haptics

import com.limelight.nvstream.Ds5HapticsPcmFrame
import org.junit.Assert.*
import org.junit.Test

class KishiPcmStreamTest {
    private fun frame(sequence: Int, flags: Int, count: Int, sample: Int = 12000, rate: Int = 4000) =
        Ds5HapticsPcmFrame(0, flags.toByte(), sequence, 0, rate, count, 2, 16, ByteArray(count * 4).also { pcm ->
            for (i in 0 until count * 2) { pcm[i * 2] = sample.toByte(); pcm[i * 2 + 1] = (sample shr 8).toByte() }
        })

    private fun samples(packets: List<ByteArray>) = packets.flatMap { packet ->
        (0 until 12).map { i ->
            val offset = 10 + i * 4
            ((packet[offset].toInt() and 255) or (packet[offset + 1].toInt() shl 8)).toShort().toInt()
        }
    }

    @Test fun shortStartEndRetainsSamplesAndPadsOneFinalPacket() {
        val stream = KishiPcmStream(KishiPcmEncoder(1f))
        val packets = mutableListOf<ByteArray>()
        var resets = 0
        assertTrue(stream.submit(frame(1, 3, 5), 100, { resets++; packets.clear() }, packets::add))
        assertTrue(stream.ended)
        assertEquals(1, resets)
        assertEquals(List(5) { 12000 } + List(7) { 0 }, samples(packets))
        assertFalse(stream.submit(frame(1, 2, 5), 101, { resets++ }, packets::add))
        assertEquals(1, packets.size)
    }

    @Test fun emptyEndDrainsQueuedPacketsAndPartialPcmWithoutReplay() {
        val stream = KishiPcmStream(KishiPcmEncoder(1f))
        val packets = mutableListOf<ByteArray>()
        var resets = 0
        stream.submit(frame(1, 1, 17), 100, { resets++; packets.clear() }, packets::add)
        assertEquals(1, packets.size)
        val first = packets.first().copyOf()
        stream.submit(frame(2, 2, 0), 101, { resets++; packets.clear() }, packets::add)
        assertEquals(1, resets)
        assertEquals(2, packets.size)
        assertArrayEquals(first, packets.first())
        assertEquals(List(17) { 12000 } + List(7) { 0 }, samples(packets))
        stream.submit(frame(3, 2, 0), 102, { resets++ }, packets::add)
        assertEquals(2, packets.size)
    }

    @Test fun finishPreservesDownsamplingFilterTail() {
        val stream = KishiPcmStream(KishiPcmEncoder(1f))
        val packets = mutableListOf<ByteArray>()
        stream.submit(frame(1, 3, 1, rate = 48000), 100, packets::clear, packets::add)
        assertTrue(samples(packets).any { it != 0 })
        assertTrue(stream.ended)
    }
}
