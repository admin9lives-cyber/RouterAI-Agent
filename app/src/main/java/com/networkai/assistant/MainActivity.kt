package com.networkai.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val secureSettings = SecureAiSettings(this)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    val scope = rememberCoroutineScope()
                    var settings by remember { mutableStateOf(secureSettings.load()) }
                    var apiKey by remember { mutableStateOf(settings.apiKey) }
                    var accountId by remember { mutableStateOf(settings.accountId) }
                    var providerMenu by remember { mutableStateOf(false) }
                    var busy by remember { mutableStateOf(false) }
                    var result by remember { mutableStateOf("") }

                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        Text("RouterAI-Agent", style = MaterialTheme.typography.headlineMedium)
                        Text("Сбор технической информации и подготовка конфигурации роутера")
                        Spacer(Modifier.height(12.dp))
                        androidx.compose.foundation.lazy.LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item { RouterSetupWizard() }
                            item {
                                Card {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Подключение AI", style = MaterialTheme.typography.titleLarge)
                                        Text("AI используется для анализа документации и подготовки рекомендаций. Пароли администратора роутера и PPPoE не передавайте нейросети.", style = MaterialTheme.typography.bodySmall)
                                        Box {
                                            OutlinedButton(onClick = { providerMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Провайдер: ${settings.provider.title}") }
                                            DropdownMenu(expanded = providerMenu, onDismissRequest = { providerMenu = false }) {
                                                AiProvider.entries.forEach { p ->
                                                    DropdownMenuItem(text = { Text(p.title) }, onClick = {
                                                        settings = settings.copy(provider = p, model = p.defaultModel, apiKey = "", accountId = "")
                                                        apiKey = ""; accountId = ""; result = ""; providerMenu = false
                                                        secureSettings.save(settings)
                                                    })
                                                }
                                            }
                                        }
                                        OutlinedTextField(settings.model, { settings = settings.copy(model = it); secureSettings.save(settings.copy(apiKey = apiKey, accountId = accountId)) }, label = { Text("Модель") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                        OutlinedTextField(apiKey, { apiKey = it; secureSettings.save(settings.copy(apiKey = it, accountId = accountId)) }, label = { Text("API-ключ") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
                                        if (settings.provider == AiProvider.CLOUDFLARE) {
                                            OutlinedTextField(accountId, { accountId = it; secureSettings.save(settings.copy(apiKey = apiKey, accountId = it)) }, label = { Text("Cloudflare Account ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = {
                                                settings = settings.copy(apiKey = apiKey, accountId = accountId)
                                                secureSettings.save(settings)
                                                result = "Настройки AI сохранены в защищённом хранилище."
                                            }) { Text("Сохранить") }
                                            OutlinedButton(enabled = !busy, onClick = {
                                                settings = settings.copy(apiKey = apiKey, accountId = accountId)
                                                secureSettings.save(settings)
                                                busy = true; result = "Проверяем подключение…"
                                                scope.launch(Dispatchers.IO) {
                                                    val check = runCatching { AiClient.ask(settings, "Ответь одним предложением: соединение работает.") }
                                                    launch(Dispatchers.Main) { result = check.getOrElse { "Ошибка: ${it.message}" }; busy = false }
                                                }
                                            }) { Text(if (busy) "Проверка…" else "Проверить API") }
                                        }
                                        if (result.isNotBlank()) Text(result, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
