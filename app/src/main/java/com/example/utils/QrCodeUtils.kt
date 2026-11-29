package com.example.utils

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.camera.core.ImageProxy
import com.example.audio.AudioConstants
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter

data class ParsedQrTarget(
    val ip: String,
    val port: Int = AudioConstants.DEFAULT_PORT,
    val channelName: String? = null
)

/**
 * Utilitários para gerar e ler QR Codes de ligação rápida do AudioBridge.
 */
object QrCodeUtils {

    fun encodeQrPayload(ip: String, port: Int = AudioConstants.DEFAULT_PORT, channelName: String): String {
        val builder = Uri.Builder()
            .scheme("audiobridge")
            .authority("connect")
            .appendQueryParameter("ip", ip.trim())
            .appendQueryParameter("port", port.toString())
        if (channelName.isNotBlank()) {
            builder.appendQueryParameter("name", channelName.trim())
        }
        return builder.build().toString()
    }

    fun parseQrPayload(rawText: String): ParsedQrTarget? {
        val text = rawText.trim()
        if (text.isEmpty()) return null

        if (text.startsWith("audiobridge://", ignoreCase = true)) {
            return try {
                val uri = Uri.parse(text)
                val ip = uri.getQueryParameter("ip")?.trim().orEmpty()
                if (!NetworkUtils.isValidIpAddress(ip)) return null
                val port = uri.getQueryParameter("port")?.toIntOrNull() ?: AudioConstants.DEFAULT_PORT
                val name = uri.getQueryParameter("name")?.trim()?.takeIf { it.isNotEmpty() }
                ParsedQrTarget(ip = ip, port = port, channelName = name)
            } catch (_: Exception) {
                null
            }
        }

        if (NetworkUtils.isValidIpAddress(text)) {
            return ParsedQrTarget(ip = text)
        }

        // Suporta formato simples "ip:porta"
        val parts = text.split(":")
        if (parts.size == 2 && NetworkUtils.isValidIpAddress(parts[0])) {
            val port = parts[1].toIntOrNull() ?: AudioConstants.DEFAULT_PORT
            return ParsedQrTarget(ip = parts[0].trim(), port = port)
        }

        return null
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val bitMatrix = QRCodeWriter().encode(
                content,
                BarcodeFormat.QR_CODE,
                sizePx,
                sizePx,
                hints
            )
            val width = bitMatrix.width
            val height = bitMatrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (bitMatrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeQrFromImageProxy(imageProxy: ImageProxy): String? {
        val plane = imageProxy.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val data = ByteArray(buffer.remaining())
        buffer.get(data)

        val width = imageProxy.width
        val height = imageProxy.height
        val rowStride = plane.rowStride

        if (width <= 0 || height <= 0 || data.size < rowStride * (height - 1) + width) {
            return null
        }

        val reader = QRCodeReader()
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)

        return try {
            val source = PlanarYUVLuminanceSource(
                data,
                rowStride,
                height,
                0,
                0,
                width,
                height,
                false
            )
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            reader.decode(bitmap, hints).text
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }
}
