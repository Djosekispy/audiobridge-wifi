package com.example.audio

import java.util.concurrent.ConcurrentSkipListMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Representa um pacote de áudio individual com o seu cabeçalho e dados PCM.
 */
data class AudioPacket(
    val sequenceNumber: Int,
    val timestampMs: Int,
    val payload: ByteArray
)

/**
 * Jitter Buffer para ordenar pacotes UDP, suavizar a variação de latência (jitter),
 * descartar duplicados/atrasados e preencher lacunas com silêncio para evitar estalidos.
 */
class JitterBuffer {

    private val packets = ConcurrentSkipListMap<Int, AudioPacket>()

    private var expectedSeqNumber = -1
    private var isBuffering = true

    val totalReceivedCount = AtomicInteger(0)
    val totalLostCount = AtomicInteger(0)
    val currentLatencyMs = AtomicLong(0)

    val silencePayload = ByteArray(AudioConstants.PAYLOAD_SIZE_BYTES)

    @Synchronized
    fun reset() {
        packets.clear()
        expectedSeqNumber = -1
        isBuffering = true
        totalReceivedCount.set(0)
        totalLostCount.set(0)
        currentLatencyMs.set(0)
    }

    @Synchronized
    fun offer(seq: Int, timestampMs: Int, payload: ByteArray) {
        totalReceivedCount.incrementAndGet()

        val nowMs = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
        val lat = (nowMs - timestampMs).coerceAtLeast(0)
        currentLatencyMs.set(lat.toLong())

        // Se for o primeiro pacote ou houver um reinício de transmissão (salto grande para trás na sequência)
        if (expectedSeqNumber == -1 || seq < expectedSeqNumber - 50) {
            packets.clear()
            expectedSeqNumber = seq
            isBuffering = true
        }

        // Descarta pacotes ligeiramente atrasados em relação ao que já foi reproduzido
        if (seq < expectedSeqNumber) {
            return
        }

        if (!packets.containsKey(seq)) {
            if (packets.size >= AudioConstants.MAX_BUFFER_PACKETS) {
                packets.pollFirstEntry()
            }
            packets[seq] = AudioPacket(seq, timestampMs, payload)
        }

        if (isBuffering && packets.size >= AudioConstants.INITIAL_BUFFER_PACKETS) {
            isBuffering = false
        }
    }

    @Synchronized
    fun pollNextPayload(): ByteArray {
        if (isBuffering && packets.size < AudioConstants.INITIAL_BUFFER_PACKETS) {
            return silencePayload
        }

        if (expectedSeqNumber == -1) {
            return silencePayload
        }

        val packet = packets.remove(expectedSeqNumber)
        if (packet != null) {
            expectedSeqNumber++
            return packet.payload
        }

        val highestKey = packets.keys.maxOrNull()
        if (highestKey != null && highestKey > expectedSeqNumber) {
            totalLostCount.incrementAndGet()
            expectedSeqNumber++
            return silencePayload
        }

        if (packets.isEmpty()) {
            isBuffering = true
        }

        return silencePayload
    }
}
