package com.networkai.assistant

import android.content.Context
import android.net.wifi.WifiManager
import java.net.InetSocketAddress
import java.net.Socket

data class ScanResult(val gateway: String, val openEndpoints: List<String>, val message: String)

object RouterDiscovery {
    fun scan(context: Context): ScanResult {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        val dhcp = wifi.dhcpInfo
        val gatewayInt = dhcp.gateway
        if (gatewayInt == 0) return ScanResult("Не определён", emptyList(), "Не удалось получить шлюз Wi‑Fi. Проверьте подключение к сети.")
        val gateway = listOf(0, 8, 16, 24).joinToString(".") { ((gatewayInt shr it) and 0xff).toString() }
        val ports = listOf(80, 443, 8080, 8443)
        val open = ports.filter { port ->
            try {
                Socket().use { it.connect(InetSocketAddress(gateway, port), 900); true }
            } catch (_: Exception) { false }
        }.map { "http${if (it == 443 || it == 8443) "s" else ""}://$gateway:$it" }
        return ScanResult(gateway, open, if (open.isEmpty()) "Шлюз найден, но стандартные веб-порты не ответили." else "Шлюз найден. Проверены стандартные порты управления.")
    }
}
