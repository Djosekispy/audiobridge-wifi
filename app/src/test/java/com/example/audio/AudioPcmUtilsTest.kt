package com.example.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioPcmUtilsTest {

    @Test
    fun `audio constants match 44100Hz 16bit stereo 20ms packets`() {
        assertEquals(4, AudioConstants.FRAME_SIZE_BYTES)
        assertEquals(3528, AudioConstants.PAYLOAD_SIZE_BYTES)
        assertEquals(8, AudioConstants.HEADER_SIZE_BYTES)
        assertEquals(3536, AudioConstants.PACKET_SIZE_BYTES)
    }

    @Test
    fun `convertMonoToStereoPcm16 duplicates every 16-bit sample across both channels`() {
        val mono = byteArrayOf(0x34, 0x12, 0xFF.toByte(), 0x80.toByte())
        val stereo = ByteArray(16)

        val written = AudioPcmUtils.convertMonoToStereoPcm16(mono, mono.size, stereo)

        assertEquals(8, written)
        val expected = byteArrayOf(
            0x34, 0x12, 0x34, 0x12,
            0xFF.toByte(), 0x80.toByte(), 0xFF.toByte(), 0x80.toByte()
        )
        assertArrayEquals(expected, stereo.copyOf(written))
    }

    @Test
    fun `convertMonoToStereoPcm16 ignores trailing incomplete mono byte`() {
        val monoWithTrailingByte = byteArrayOf(0x10, 0x20, 0x7F)
        val stereo = ByteArray(16)

        val written = AudioPcmUtils.convertMonoToStereoPcm16(
            monoWithTrailingByte,
            monoWithTrailingByte.size,
            stereo
        )

        assertEquals(4, written)
        assertArrayEquals(byteArrayOf(0x10, 0x20, 0x10, 0x20), stereo.copyOf(written))
    }

    @Test
    fun `alignPcmBufferLength aligns TCP byte stream to 4-byte stereo frame boundaries`() {
        assertEquals(0, AudioPcmUtils.alignPcmBufferLength(0))
        assertEquals(0, AudioPcmUtils.alignPcmBufferLength(3))
        assertEquals(4, AudioPcmUtils.alignPcmBufferLength(4))
        assertEquals(4, AudioPcmUtils.alignPcmBufferLength(7))
        assertEquals(3528, AudioPcmUtils.alignPcmBufferLength(3531))
        assertEquals(0, AudioPcmUtils.alignPcmBufferLength(-5))
    }

    @Test
    fun `calculatePeakAmplitude measures silence, half-scale and full-scale correctly`() {
        val silence = ByteArray(8)
        assertEquals(0f, AudioPcmUtils.calculatePeakAmplitude(silence, silence.size), 0.0001f)

        // +16384 little-endian = 0x00, 0x40 -> ~0.5f
        val halfScale = byteArrayOf(0x00, 0x40, 0x00, 0x00)
        assertEquals(0.5f, AudioPcmUtils.calculatePeakAmplitude(halfScale, halfScale.size), 0.001f)

        // -32768 little-endian = 0x00, 0x80 -> 1.0f
        val fullNegative = byteArrayOf(0x00, 0x80.toByte())
        assertEquals(1.0f, AudioPcmUtils.calculatePeakAmplitude(fullNegative, fullNegative.size), 0.001f)
    }

    @Test
    fun `packet header encode and decode round-trips sequence and timestamp`() {
        val packet = ByteArray(AudioConstants.PACKET_SIZE_BYTES)
        AudioPcmUtils.encodePacketHeader(sequenceNumber = 4219, timestampMs = 987654, packetBuffer = packet)

        val decoded = AudioPcmUtils.decodePacketHeader(packet)
        assertEquals(4219 to 987654, decoded)
        assertNull(AudioPcmUtils.decodePacketHeader(ByteArray(4)))
    }
}
