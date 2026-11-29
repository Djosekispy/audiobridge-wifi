package com.example.utils

import android.content.Context
import android.net.wifi.WifiManager
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

/**
 * Utilitários de rede para obter o endereço IP local Wi-Fi, hotspot e endereço de broadcast.
 */
object NetworkUtils {

    /**
     * Obtém o endereço IPv4 da interface Wi-Fi activa ou do hotspot do dispositivo.
     */
    fun getLocalIpAddress(context: Context): String {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wifiManager != null) {
            @Suppress("DEPRECATION")
            val ip = wifiManager.connectionInfo.ipAddress
            if (ip != 0) {
                return String.format(
                    Locale.US,
                    "%d.%d.%d.%d",
                    ip and 0xff,
                    ip shr 8 and 0xff,
                    ip shr 16 and 0xff,
                    ip shr 24 and 0xff
                )
            }
        }

        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "0.0.0.0"
            for (networkInterface in interfaces) {
                if (networkInterface.isLoopback || !networkInterface.isUp) continue

                val addresses = networkInterface.inetAddresses
                for (address in addresses) {
                    if (!address.isLoopbackAddress && address is Inet4Address) {
                        val ip = address.hostAddress
                        if (ip != null && !ip.startsWith("127.")) {
                            return ip
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return "0.0.0.0"
    }

    /**
     * Obtém o endereço de Broadcast da sub-rede Wi-Fi / Hotspot activa (ex: 192.168.1.255)
     * para transmitir para múltiplos receptores ao mesmo tempo.
     */
    fun getBroadcastIpAddress(context: Context): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            if (interfaces != null) {
                for (networkInterface in interfaces) {
                    if (networkInterface.isLoopback || !networkInterface.isUp) continue
                    for (interfaceAddr in networkInterface.interfaceAddresses) {
                        val addr = interfaceAddr.address
                        val broadcast = interfaceAddr.broadcast
                        if (addr is Inet4Address && !addr.isLoopbackAddress && broadcast is Inet4Address) {
                            val bIp = broadcast.hostAddress
                            if (!bIp.isNullOrBlank()) {
                                return bIp
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        val local = getLocalIpAddress(context)
        val parts = local.split(".")
        return if (parts.size == 4 && local != "0.0.0.0") {
            "${parts[0]}.${parts[1]}.${parts[2]}.255"
        } else {
            "255.255.255.255"
        }
    }

    /**
     * Valida se uma string é um endereço IPv4 válido.
     */
    fun isValidIpAddress(ip: String): Boolean {
        val trimmed = ip.trim()
        val parts = trimmed.split(".")
        if (parts.size != 4) return false
        return parts.all { part ->
            part.toIntOrNull()?.let { it in 0..255 } ?: false
        }
    }

    /**
     * Devolve a lista de IPs válidos separados por vírgula ou ponto-e-vírgula.
     */
    fun parseIpList(input: String): List<String> {
        return input.split(",", ";")
            .map { it.trim() }
            .filter { it.isNotEmpty() && isValidIpAddress(it) }
            .distinct()
    }

    /**
     * Valida se a entrada contém pelo menos um endereço IPv4 válido (suporta vários separados por vírgula).
     */
    fun isValidIpList(input: String): Boolean {
        val tokens = input.split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }
        return tokens.isNotEmpty() && tokens.all { isValidIpAddress(it) }
    }
}
