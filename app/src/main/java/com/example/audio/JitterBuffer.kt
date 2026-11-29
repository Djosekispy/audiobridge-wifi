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
    private var lastOfferTimestampMs = -1
    private var lastRejectedSeq = -1
    private var consecutiveRestartSeqCount = 0
    private var isBuffering = true

    val totalReceivedCount = AtomicInteger(0)
    val totalLostCount = AtomicInteger(0)
    val currentLatencyMs = AtomicLong(0)

    val silencePayload = ByteArray(AudioConstants.PAYLOAD_SIZE_BYTES)

    @Synchronized
    fun reset() {
        packets.clear()
        expectedSeqNumber = -1
        lastOfferTimestampMs = -1
        lastRejectedSeq = -1
        consecutiveRestartSeqCount = 0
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

        val isLargeBackwardJump = expectedSeqNumber != -1 && seq < expectedSeqNumber - 50
        val isNewStreamTimestampJump = expectedSeqNumber != -1 &&
            seq < expectedSeqNumber &&
            seq <= 10 &&
            lastOfferTimestampMs != -1 &&
            (timestampMs - lastOfferTimestampMs) > 1500

        // Detecta reinício rápido (ex: sessão anterior terminou com poucos pacotes < 50 e recomeçou do 0)
        val isSequentialLowRestart = if (expectedSeqNumber != -1 && seq < expectedSeqNumber && packets.isEmpty()) {
            if (lastRejectedSeq != -1 && seq == lastRejectedSeq + 1) {
                consecutiveRestartSeqCount++
            } else {
                consecutiveRestartSeqCount = 1
            }
            lastRejectedSeq = seq
            consecutiveRestartSeqCount >= 3
        } else {
            consecutiveRestartSeqCount = 0
            lastRejectedSeq = -1
            false
        }

        // Se for o primeiro pacote ou houver um reinício de transmissão
        if (expectedSeqNumber == -1 || isLargeBackwardJump || isNewStreamTimestampJump || isSequentialLowRestart) {
            packets.clear()
            expectedSeqNumber = seq
            consecutiveRestartSeqCount = 0
            lastRejectedSeq = -1
            isBuffering = true
        }

        lastOfferTimestampMs = timestampMs

        // Descarta pacotes ligeiramente atrasados em relação ao que já foi reproduzido
        if (seq < expectedSeqNumber) {
            return
        }

        consecutiveRestartSeqCount = 0
        lastRejectedSeq = -1

        if (!packets.containsKey(seq)) {
            if (packets.size >= AudioConstants.MAX_BUFFER_PACKETS) {
                val removed = packets.pollFirstEntry()
                if (removed != null && removed.key >= expectedSeqNumber) {
                    expectedSeqNumber = removed.key + 1
                }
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
