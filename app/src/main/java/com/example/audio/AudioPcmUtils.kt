package com.example.audio

import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Utilitários puros para conversão, alinhamento e empacotamento de áudio PCM 16-bit.
 */
object AudioPcmUtils {

    /**
     * Converte amostras PCM 16-bit Mono (little-endian) para Estéreo duplicando cada amostra
     * nos canais esquerdo e direito. Devolve o número de bytes válidos escritos em [stereoOut].
     */
    fun convertMonoToStereoPcm16(
        monoData: ByteArray,
        readBytes: Int,
        stereoOut: ByteArray
    ): Int {
        val safeRead = readBytes.coerceAtMost(monoData.size)
        var monoIdx = 0
        var stereoIdx = 0
        while (monoIdx < safeRead - 1 && stereoIdx < stereoOut.size - 3) {
            val b1 = monoData[monoIdx]
            val b2 = monoData[monoIdx + 1]

            stereoOut[stereoIdx] = b1
            stereoOut[stereoIdx + 1] = b2
            stereoOut[stereoIdx + 2] = b1
            stereoOut[stereoIdx + 3] = b2

            monoIdx += 2
            stereoIdx += 4
        }
        return stereoIdx
    }

    /**
     * Alinha o comprimento de leitura TCP para múltiplos exactos do tamanho do frame estéreo
     * (4 bytes por amostra PCM 16-bit estéreo), evitando troca de canais ou ruído.
     */
    fun alignPcmBufferLength(
        totalBytes: Int,
        frameSizeBytes: Int = AudioConstants.FRAME_SIZE_BYTES
    ): Int {
        if (totalBytes <= 0 || frameSizeBytes <= 0) return 0
        return totalBytes - (totalBytes % frameSizeBytes)
    }

    /**
     * Calcula o pico normalizado [0f, 1f] das amostras PCM 16-bit little-endian no buffer.
     */
    fun calculatePeakAmplitude(buffer: ByteArray, readSize: Int): Float {
        val safeSize = readSize.coerceAtMost(buffer.size)
        var maxAmplitude = 0
        var i = 0
        while (i < safeSize - 1) {
            val sample = (buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)
            val absSample = abs(sample.toShort().toInt())
            if (absSample > maxAmplitude) {
                maxAmplitude = absSample
            }
            i += 2
        }
        return (maxAmplitude / 32768f).coerceIn(0f, 1f)
    }

    /**
     * Escreve o cabeçalho de 8 bytes (número de sequência + timestamp em ms) no início do pacote UDP.
     */
    fun encodePacketHeader(sequenceNumber: Int, timestampMs: Int, packetBuffer: ByteArray) {
        require(packetBuffer.size >= AudioConstants.HEADER_SIZE_BYTES) {
            "Buffer do pacote inferior a ${AudioConstants.HEADER_SIZE_BYTES} bytes."
        }
        ByteBuffer.wrap(packetBuffer, 0, 4).putInt(sequenceNumber)
        ByteBuffer.wrap(packetBuffer, 4, 4).putInt(timestampMs)
    }

    /**
     * Lê o número de sequência e timestamp (ms) do cabeçalho de 8 bytes de um pacote UDP.
     */
    fun decodePacketHeader(packetBuffer: ByteArray): Pair<Int, Int>? {
        if (packetBuffer.size < AudioConstants.HEADER_SIZE_BYTES) return null
        val seq = ByteBuffer.wrap(packetBuffer, 0, 4).int
        val timestampMs = ByteBuffer.wrap(packetBuffer, 4, 4).int
        return seq to timestampMs
    }
}
