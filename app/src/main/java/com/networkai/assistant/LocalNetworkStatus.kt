package com.networkai.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

data class LocalStatus(val summary: String, val wifiAvailable: Boolean, val internetValidated: Boolean)

/** Reads Android's local network state only; it does not contact a cloud service. */
object LocalNetworkStatus {
    fun read(context: Context): LocalStatus {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return LocalStatus("Телефон сейчас не подключён к активной сети.", false, false)
        val caps = cm.getNetworkCapabilities(network)
            ?: return LocalStatus("Состояние сети не удалось определить.", false, false)
        val wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val summary = when {
            wifi && validated -> "Wi-Fi подключён; Android подтверждает доступ к интернету."
            wifi -> "Wi-Fi подключён; доступ к интернету не подтверждён. Локальная работа с роутером доступна."
            validated -> "Есть доступ к интернету, но телефон сейчас не использует Wi-Fi. Для управления локальным роутером подключитесь к его сети."
            else -> "Есть локальное сетевое подключение без подтверждённого интернета. Доступность роутера зависит от маршрута до него."
        }
        return LocalStatus(summary, wifi, validated)
    }
}
