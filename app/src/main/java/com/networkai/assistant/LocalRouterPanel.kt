package com.networkai.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun LocalRouterPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inspection by remember { mutableStateOf<LocalRouterInspection?>(null) }
    var running by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Локальное подключение (без интернета)", style = MaterialTheme.typography.titleLarge)
            Text(
                "Проверка использует именно Wi-Fi-сеть роутера, даже если Android предпочёл мобильный интернет из-за отсутствия доступа в интернет.",
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                enabled = !running,
                onClick = {
                    running = true
                    error = null
                    scope.launch {
                        try {
                            inspection = kotlinx.coroutines.withContext(Dispatchers.IO) {
                                LocalRouterEngine.inspect(context)
                            }
                        } catch (e: Exception) {
                            error = e.message ?: e.javaClass.simpleName
                        } finally {
                            running = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (running) "Проверяем локальную сеть…" else "Подключиться и проверить роутер")
            }
            inspection?.let { result ->
                Text("Wi-Fi: ${if (result.wifiNetworkAvailable) "обнаружен" else "не обнаружен"}")
                Text("Шлюз: ${result.gateway ?: "не определён"}")
                Text(result.message, style = MaterialTheme.typography.bodySmall)
                result.endpoints.forEach { endpoint ->
                    Text(endpoint.url, style = MaterialTheme.typography.labelLarge)
                    endpoint.httpStatus?.let { Text("Ответ: $it", style = MaterialTheme.typography.bodySmall) }
                    endpoint.server?.let { Text("Server: $it", style = MaterialTheme.typography.bodySmall) }
                    endpoint.pageTitle?.let { Text("Заголовок: $it", style = MaterialTheme.typography.bodySmall) }
                    endpoint.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
            error?.let { Text("Ошибка проверки: $it", color = MaterialTheme.colorScheme.error) }
            Text(
                "Безопасность: этот этап только обнаруживает локальную панель и читает её HTTP-ответ. Пароли не запрашиваются, вход и изменение WAN/Wi-Fi/IPTV/SIP пока не выполняются.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}
