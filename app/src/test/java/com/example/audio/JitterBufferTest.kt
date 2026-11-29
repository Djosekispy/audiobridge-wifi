package com.example.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

class JitterBufferTest {

    private lateinit var jitterBuffer: JitterBuffer

    @Before
    fun setup() {
        jitterBuffer = JitterBuffer()
    }

    private fun payloadWithMarker(marker: Byte): ByteArray {
        return ByteArray(AudioConstants.PAYLOAD_SIZE_BYTES) { marker }
    }

    @Test
    fun `poll returns silence until initial buffer threshold is reached`() {
        assertSame(jitterBuffer.silencePayload, jitterBuffer.pollNextPayload())

        jitterBuffer.offer(0, 1000, payloadWithMarker(1))
        jitterBuffer.offer(1, 1020, payloadWithMarker(2))
        jitterBuffer.offer(2, 1040, payloadWithMarker(3))

        // Ainda abaixo de INITIAL_BUFFER_PACKETS (4)
        assertSame(jitterBuffer.silencePayload, jitterBuffer.pollNextPayload())

        jitterBuffer.offer(3, 1060, payloadWithMarker(4))

        assertArrayEquals(payloadWithMarker(1), jitterBuffer.pollNextPayload())
        assertArrayEquals(payloadWithMarker(2), jitterBuffer.pollNextPayload())
        assertArrayEquals(payloadWithMarker(3), jitterBuffer.pollNextPayload())
        assertArrayEquals(payloadWithMarker(4), jitterBuffer.pollNextPayload())
    }

    @Test
    fun `reorders out of order udp packets into sequential playback`() {
        jitterBuffer.offer(0, 1000, payloadWithMarker(10))
        jitterBuffer.offer(2, 1040, payloadWithMarker(12))
        jitterBuffer.offer(3, 1060, payloadWithMarker(13))
        jitterBuffer.offer(1, 1020, payloadWithMarker(11))

        assertEquals(10.toByte(), jitterBuffer.pollNextPayload()[0])
        assertEquals(11.toByte(), jitterBuffer.pollNextPayload()[0])
        assertEquals(12.toByte(), jitterBuffer.pollNextPayload()[0])
        assertEquals(13.toByte(), jitterBuffer.pollNextPayload()[0])
        assertEquals(0, jitterBuffer.totalLostCount.get())
    }

    @Test
    fun `discards duplicate and late packets`() {
        jitterBuffer.offer(10, 1000, payloadWithMarker(20))
        jitterBuffer.offer(10, 1005, payloadWithMarker(99)) // duplicado
        jitterBuffer.offer(11, 1020, payloadWithMarker(21))
        jitterBuffer.offer(12, 1040, payloadWithMarker(22))
        jitterBuffer.offer(13, 1060, payloadWithMarker(23))

        assertEquals(20.toByte(), jitterBuffer.pollNextPayload()[0])
        assertEquals(21.toByte(), jitterBuffer.pollNextPayload()[0])

        // Pacote atrasado (seq < expectedSeqNumber=12) deve ser ignorado
        jitterBuffer.offer(9, 980, payloadWithMarker(77))
        assertEquals(22.toByte(), jitterBuffer.pollNextPayload()[0])
        assertEquals(23.toByte(), jitterBuffer.pollNextPayload()[0])
    }

    @Test
    fun `fills missing packet gap with silence and increments lost count`() {
        jitterBuffer.offer(0, 1000, payloadWithMarker(1))
        jitterBuffer.offer(1, 1020, payloadWithMarker(2))
        // Pacote 2 perdido
        jitterBuffer.offer(3, 1060, payloadWithMarker(4))
        jitterBuffer.offer(4, 1080, payloadWithMarker(5))

        assertEquals(1.toByte(), jitterBuffer.pollNextPayload()[0])
        assertEquals(2.toByte(), jitterBuffer.pollNextPayload()[0])

        // Deve devolver silêncio no lugar do pacote 2 e contar 1 perda
        assertSame(jitterBuffer.silencePayload, jitterBuffer.pollNextPayload())
        assertEquals(1, jitterBuffer.totalLostCount.get())

        // Continua normalmente no pacote 3
        assertEquals(4.toByte(), jitterBuffer.pollNextPayload()[0])
    }

    @Test
    fun `resets sequence cleanly when sender restarts stream`() {
        jitterBuffer.offer(100, 1000, payloadWithMarker(1))
        jitterBuffer.offer(101, 1020, payloadWithMarker(2))
        jitterBuffer.offer(102, 1040, payloadWithMarker(3))
        jitterBuffer.offer(103, 1060, payloadWithMarker(4))
        assertEquals(1.toByte(), jitterBuffer.pollNextPayload()[0])

        // Salto grande para trás (> 50) indica reinício do emissor
        jitterBuffer.offer(0, 2000, payloadWithMarker(50))
        jitterBuffer.offer(1, 2020, payloadWithMarker(51))
        jitterBuffer.offer(2, 2040, payloadWithMarker(52))
        jitterBuffer.offer(3, 2060, payloadWithMarker(53))

        assertEquals(50.toByte(), jitterBuffer.pollNextPayload()[0])
    }

    @Test
    fun `caps buffer at MAX_BUFFER_PACKETS and reset clears all counters`() {
        for (i in 0 until AudioConstants.MAX_BUFFER_PACKETS + 5) {
            jitterBuffer.offer(i, 1000 + i * 20, payloadWithMarker((i + 1).toByte()))
        }
        assertEquals(AudioConstants.MAX_BUFFER_PACKETS + 5, jitterBuffer.totalReceivedCount.get())

        jitterBuffer.reset()
        assertEquals(0, jitterBuffer.totalReceivedCount.get())
        assertEquals(0, jitterBuffer.totalLostCount.get())
        assertEquals(0L, jitterBuffer.currentLatencyMs.get())
        assertSame(jitterBuffer.silencePayload, jitterBuffer.pollNextPayload())
    }

    @Test
    fun `resets sequence cleanly after short session restart below 50 packets`() {
        jitterBuffer.offer(5, 1000, payloadWithMarker(1))
        jitterBuffer.offer(6, 1020, payloadWithMarker(2))
        jitterBuffer.offer(7, 1040, payloadWithMarker(3))
        jitterBuffer.offer(8, 1060, payloadWithMarker(4))
        assertEquals(1.toByte(), jitterBuffer.pollNextPayload()[0])
        assertEquals(2.toByte(), jitterBuffer.pollNextPayload()[0])
        assertEquals(3.toByte(), jitterBuffer.pollNextPayload()[0])
        assertEquals(4.toByte(), jitterBuffer.pollNextPayload()[0])

        // Sessão curta terminou em seq=8 (<50) e reiniciou em seq=0
        jitterBuffer.offer(0, 4000, payloadWithMarker(60))
        jitterBuffer.offer(1, 4020, payloadWithMarker(61))
        jitterBuffer.offer(2, 4040, payloadWithMarker(62))
        jitterBuffer.offer(3, 4060, payloadWithMarker(63))

        assertEquals(60.toByte(), jitterBuffer.pollNextPayload()[0])
    }
}
