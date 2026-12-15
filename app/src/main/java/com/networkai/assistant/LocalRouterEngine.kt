package com.networkai.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.io.BufferedReader
import java.io.InputStreamReader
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
 * Local-only router inspection.
 *
 * Uses the currently connected Wi-Fi Network's socket factory, so requests are
 * routed over Wi-Fi even when Android has switched its default route to mobile
 * data because the router has no internet access. This module is deliberately
 * read-only: it never submits credentials or changes router configuration.
 */
object LocalRouterEngine {
    private val managementPorts = listOf(80, 443, 8080, 8443)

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
        val gateway = linkProperties?.routes
            ?.firstOrNull { it.isDefaultRoute }
            ?.gateway
            ?.hostAddress
            ?.substringBefore("%")

        if (gateway.isNullOrBlank() || gateway == "0.0.0.0" || gateway == "::") {
            return LocalRouterInspection(
                gateway = null,
                wifiNetworkAvailable = true,
                endpoints = emptyList(),
                message = "Wi-Fi подключён, но шлюз по умолчанию определить не удалось."
            )
        }

        val endpoints = managementPorts.mapNotNull { port ->
            probe(wifiNetwork, gateway, port)
        }
        val message = when {
            endpoints.isEmpty() -> "Локальный Wi-Fi и шлюз обнаружены, но стандартные порты управления не отвечают. Изменения не выполнялись."
            else -> "Найдены доступные локальные интерфейсы. Проверка только read-only: авторизация и изменение настроек ещё не выполняются."
        }
        return LocalRouterInspection(gateway, true, endpoints, message)
    }

    private fun probe(network: Network, host: String, port: Int): LocalRouterEndpoint? {
        val secure = port == 443 || port == 8443
        val url = "${if (secure) "https" else "http"}://$host:$port"
        return try {
            val raw = network.socketFactory.createSocket()
            raw.connect(InetSocketAddress(host, port), 1_200)
            raw.soTimeout = 1_500
            val socket: Socket = if (secure) {
                try {
                    (SSLSocketFactory.getDefault() as SSLSocketFactory)
                        .createSocket(raw, host, port, true).also {
                            (it as SSLSocket).startHandshake()
                            it.soTimeout = 1_500
                        }
                } catch (e: Exception) {
                    raw.close()
                    return LocalRouterEndpoint(url, true, detail = "TCP доступен; TLS-проверка не пройдена: ${e.javaClass.simpleName}. Сертификат не обходился.")
                }
            } else raw

            socket.use {
                val request = "GET / HTTP/1.1\r\nHost: $host\r\nConnection: close\r\nUser-Agent: RouterAI-Agent\r\n\r\n"
                it.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
                it.getOutputStream().flush()
                val reader = BufferedReader(InputStreamReader(it.getInputStream(), Charsets.UTF_8))
                val firstLine = reader.readLine()?.take(200)
                val headers = mutableMapOf<String, String>()
                repeat(40) {
                    val line = reader.readLine() ?: return@repeat
                    if (line.isBlank()) return@repeat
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
