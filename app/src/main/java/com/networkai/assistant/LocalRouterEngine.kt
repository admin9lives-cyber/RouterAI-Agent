package com.networkai.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class LocalRouterEndpoint(
    val url: String,
    val reachable: Boolean,
    val httpStatus: String? = null,
    val server: String? = null,
    val pageTitle: String? = null,
    val detail: String? = null
)

data class LocalRouterInspection(
    val gateway: String?,
    val wifiNetworkAvailable: Boolean,
    val endpoints: List<LocalRouterEndpoint>,
    val message: String
)

/**
 * Read-only local router discovery.
 *
 * The gateway is resolved from Android LinkProperties first and from the
 * Wi-Fi DHCP lease as a fallback. Probes use the selected Wi-Fi Network's
 * socket factory so they stay on the local Wi-Fi network.
 */
object LocalRouterEngine {
    private val managementPorts = listOf(80, 443, 8080, 8443)

    @Suppress("DEPRECATION")
    fun inspect(context: Context): LocalRouterInspection {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val wifiNetwork = cm.allNetworks.firstOrNull { network ->
            cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: return LocalRouterInspection(
            gateway = null,
            wifiNetworkAvailable = false,
            endpoints = emptyList(),
            message = "Wi-Fi-соединение не найдено. Подключитесь к сети роутера и повторите проверку."
        )

        val linkProperties = cm.getLinkProperties(wifiNetwork)
        val routes = linkProperties?.routes.orEmpty()
        val routeGateway = routes
            .filter { it.isDefaultRoute }
            .mapNotNull { it.gateway }
            .firstOrNull { !it.isAnyLocalAddress && (it is Inet4Address || it.address.size == 16) }
            ?.hostAddress
            ?.substringBefore("%")

        // On some Android builds the default route is present but its gateway
        // is omitted from LinkProperties. The Wi-Fi DHCP lease often has it.
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val dhcpInfo = runCatching { wifiManager?.dhcpInfo }.getOrNull()
        val dhcpGateway = dhcpInfo?.gateway
            ?.takeIf { it != 0 }
            ?.let { value ->
                val bytes = ByteArray(4) { index -> ((value ushr (index * 8)) and 0xff).toByte() }
                runCatching { InetAddress.getByAddress(bytes).hostAddress }.getOrNull()
            }

        val gateway = routeGateway ?: dhcpGateway
        if (gateway.isNullOrBlank() || gateway == "0.0.0.0" || gateway == "::") {
            val routeSummary = routes.filter { it.isDefaultRoute }
                .joinToString { route -> "${route.destination} via ${route.gateway ?: "без указанного шлюза"}" }
                .ifBlank { "маршрут по умолчанию отсутствует" }
            val interfaceName = linkProperties?.interfaceName ?: "неизвестен"
            return LocalRouterInspection(
                gateway = null,
                wifiNetworkAvailable = true,
                endpoints = emptyList(),
                message = "Wi-Fi подключён, но Android не предоставил адрес шлюза. Интерфейс: $interfaceName. Маршруты: $routeSummary. DHCP-шлюз: ${dhcpGateway ?: "не получен"}. Проверьте, что сеть выдала телефону IP-адрес и шлюз."
            )
        }

        val endpoints = managementPorts.mapNotNull { port -> probe(wifiNetwork, gateway, port) }
        val message = when {
            endpoints.isEmpty() -> "Шлюз $gateway обнаружен, но стандартные порты управления не отвечают. Возможно, панель использует другой порт или доступ ограничен. Изменения не выполнялись."
            else -> "Найдены доступные локальные интерфейсы. Проверка только read-only: авторизация и изменение настроек ещё не выполняются."
        }
        return LocalRouterInspection(gateway, true, endpoints, message)
    }

    private fun probe(network: Network, host: String, port: Int): LocalRouterEndpoint? {
        val secure = port == 443 || port == 8443
        val url = "${if (secure) "https" else "http"}://$host:$port"
        return try {
            val raw = network.socketFactory.createSocket()
            raw.connect(InetSocketAddress(host, port), 1_800)
            raw.soTimeout = 2_000
            val socket: Socket = if (secure) {
                try {
                    (SSLSocketFactory.getDefault() as SSLSocketFactory)
                        .createSocket(raw, host, port, true).also {
                            (it as SSLSocket).startHandshake()
                            it.soTimeout = 2_000
                        }
                } catch (e: Exception) {
                    raw.close()
                    return LocalRouterEndpoint(url, true, detail = "TCP доступен; TLS-проверка не пройдена: ${e.javaClass.simpleName}. Сертификат не обходился.")
                }
            } else raw

            socket.use {
                val request = "GET / HTTP/1.1\\r\\nHost: $host\\r\\nConnection: close\\r\\nUser-Agent: RouterAI-Agent\\r\\n\\r\\n"
                it.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
                it.getOutputStream().flush()
                val reader = BufferedReader(InputStreamReader(it.getInputStream(), Charsets.UTF_8))
                val firstLine = reader.readLine()?.take(200)
                val headers = mutableMapOf<String, String>()
                for (index in 0 until 40) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) break
                    val split = line.indexOf(':')
                    if (split > 0) headers[line.substring(0, split).trim().lowercase()] = line.substring(split + 1).trim().take(300)
                }
                val title = runCatching {
                    val body = CharArray(8_192)
                    val count = reader.read(body)
                    if (count > 0) Regex("(?is)<title[^>]*>(.*?)</title>")
                        .find(String(body, 0, count))?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.take(120)
                    else null
                }.getOrNull()
                LocalRouterEndpoint(url, true, firstLine, headers["server"], title)
            }
        } catch (_: Exception) {
            null
        }
    }
}
