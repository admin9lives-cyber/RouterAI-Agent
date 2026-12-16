package com.networkai.assistant

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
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
                    var status by remember { mutableStateOf("Готов к поиску роутера в текущей Wi‑Fi сети") }
                    val networkState = remember { LocalNetworkStatus.read(this@MainActivity) }
                    var gateway by remember { mutableStateOf("Не определён") }
                    var endpoints by remember { mutableStateOf(emptyList<String>()) }
                    val formPrefs = remember { getSharedPreferences("router_app_form_drafts", MODE_PRIVATE) }
                    var settings by remember { mutableStateOf(secureSettings.load()) }
                    var apiKey by remember { mutableStateOf(settings.apiKey) }
                    var accountId by remember { mutableStateOf(settings.accountId) }
                    var providerMenu by remember { mutableStateOf(false) }
                    var busy by remember { mutableStateOf(false) }
                    var aiResult by remember { mutableStateOf("") }
                    var symptoms by remember {
                        mutableStateOf(formPrefs.getString("symptoms", "Ozon медленно загружает изображения, через VPN работает быстро. DNS и MTU уже проверялись.") ?: "")
                    }
                    var proposals by remember { mutableStateOf(emptyList<FixProposal>()) }

                    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        item {
                            Text("RouterAI-Agent", style = MaterialTheme.typography.headlineMedium)
                            Text("Помощник по диагностике и настройке сетевого оборудования")
                        }
                        item { RouterSetupWizard() }
                        item { LocalRouterPanel() }
                        item {
                            Card {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Обнаружение роутера", style = MaterialTheme.typography.titleLarge)
                                    Text("Шлюз: $gateway")
                                    Button(onClick = {
                                        status = "Идёт проверка локальной сети…"
                                        scope.launch(Dispatchers.IO) {
                                            val result = RouterDiscovery.scan(this@MainActivity)
                                            launch(Dispatchers.Main) {
                                                gateway = result.gateway; endpoints = result.openEndpoints; status = result.message
                                            }
                                        }
                                    }) { Text("Найти роутер") }
                                    Text(status, style = MaterialTheme.typography.bodySmall)
                                    endpoints.forEach { Text("• $it") }
                                }
                            }
                        }
                        item {
                            Card {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Универсальная совместимость", style = MaterialTheme.typography.titleLarge)
                                    val compatibility = if (gateway != "Не определён") RouterAdapterRegistry.resolve(gateway, endpoints) else null
                                    Text(compatibility?.adapterTitle ?: "Ожидает обнаружения устройства")
                                    Text("Архитектура не привязана к производителю: адаптер выбирается по доступным протоколам управления и возможностям конкретной прошивки.", style = MaterialTheme.typography.bodySmall)
                                    Text("Методы, которые агент сможет использовать при наличии поддержки: HTTP(S), SSH, SNMP, UPnP, REST API, NETCONF и TR-069.", style = MaterialTheme.typography.bodySmall)
                                    Text(compatibility?.note ?: "Сначала найдите шлюз. Затем приложение проверит доступные интерфейсы управления.", style = MaterialTheme.typography.bodySmall)
                                    Text("Сейчас подтверждены только обнаружение шлюза и доступность стандартных HTTP(S)-страниц. Чтение и изменение настроек ещё не реализованы.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        item {
                            Card {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Веб-интерфейс роутера", style = MaterialTheme.typography.titleLarge)
                                    Text("Открывает найденный локальный адрес в браузере телефона. Вход выполняется непосредственно на роутере — пароль администратора не отправляется в AI.", style = MaterialTheme.typography.bodySmall)
                                    val candidates = endpoints.ifEmpty { if (gateway != "Не определён") listOf("http://$gateway") else emptyList() }
                                    candidates.forEach { address ->
                                        OutlinedButton(
                                            onClick = {
                                                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address))) }
                                                    .onFailure { status = "Не удалось открыть $address: ${it.message}" }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text("Открыть $address") }
                                    }
                                    if (gateway == "Не определён") Text("Сначала нажмите «Найти роутер».", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        item {
                            Card {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Автономная работа", style = MaterialTheme.typography.titleLarge)
                                    Text(networkState.summary, style = MaterialTheme.typography.bodyMedium)
                                    Text("Без интернета доступны обнаружение шлюза, локальные сетевые проверки и встроенные правила AutoFix. Облачные AI-модели требуют интернет.", style = MaterialTheme.typography.bodySmall)
                                    Text("Режим: Offline First", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        item {
                            Card {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("AI Provider Manager", style = MaterialTheme.typography.titleLarge)
                                    Text("Бесплатные модели — приоритет по умолчанию. Доступность бесплатного тарифа и лимиты определяет сам провайдер; приложение не гарантирует бесплатность или отсутствие ограничений.", style = MaterialTheme.typography.bodySmall)
                                    Box {
                                        OutlinedButton(onClick = { providerMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Провайдер: ${settings.provider.title}") }
                                        DropdownMenu(expanded = providerMenu, onDismissRequest = { providerMenu = false }) {
                                            AiProvider.entries.forEach { p -> DropdownMenuItem(text = { Text(p.title) }, onClick = {
                                                settings = settings.copy(provider = p, model = p.defaultModel, apiKey = "", accountId = "")
                                                apiKey = ""; accountId = ""; aiResult = ""; providerMenu = false
                                                secureSettings.save(settings)
                                            }) }
                                        }
                                    }
                                    OutlinedTextField(value = settings.model, onValueChange = { settings = settings.copy(model = it); secureSettings.save(settings.copy(apiKey = apiKey, accountId = accountId)) }, label = { Text("Модель") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                    OutlinedTextField(value = apiKey, onValueChange = { apiKey = it; secureSettings.save(settings.copy(apiKey = it, accountId = accountId)) }, label = { Text("API-ключ") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                                    if (settings.provider == AiProvider.CLOUDFLARE) {
                                        OutlinedTextField(value = accountId, onValueChange = { accountId = it; secureSettings.save(settings.copy(apiKey = apiKey, accountId = it)) }, label = { Text("Cloudflare Account ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = {
                                            settings = settings.copy(apiKey = apiKey, accountId = accountId)
                                            secureSettings.save(settings)
                                            aiResult = "Настройки сохранены. API-ключ зашифрован Android Keystore на этом устройстве."
                                        }) { Text("Сохранить") }
                                        OutlinedButton(enabled = !busy, onClick = {
                                            settings = settings.copy(apiKey = apiKey, accountId = accountId)
                                            busy = true; aiResult = "Проверяем соединение…"
                                            scope.launch(Dispatchers.IO) {
                                                val result = runCatching { AiClient.ask(settings, "Ответь кратко по-русски: API-соединение работает. Напиши только: Соединение успешно.") }
                                                launch(Dispatchers.Main) { aiResult = result.getOrElse { "Ошибка: ${it.message}" }; busy = false }
                                            }
                                        }) { Text(if (busy) "Проверка…" else "Проверить API") }
                                    }
                                    if (aiResult.isNotBlank()) Text(aiResult, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        item {
                            Card {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("AI AutoFix — диагностика", style = MaterialTheme.typography.titleLarge)
                                    Text("Локальные правила выполняются на телефоне без интернета. Сейчас модуль диагностирует и предлагает безопасные шаги; прямое изменение параметров роутера появится после реализации адаптеров управления для конкретных моделей.", style = MaterialTheme.typography.bodySmall)
                                    OutlinedTextField(value = symptoms, onValueChange = { symptoms = it; formPrefs.edit().putString("symptoms", it).apply() }, label = { Text("Симптомы сети") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                                    Button(onClick = { proposals = AutoFix.analyze(symptoms) }) { Text("Проанализировать") }
                                    proposals.forEach { p ->
                                        HorizontalDivider()
                                        Text(p.title, style = MaterialTheme.typography.titleMedium)
                                        Text("Основание: ${p.evidence}")
                                        Text("Предлагаемый шаг: ${p.action}")
                                        Text("Риск: ${p.risk}")
                                    }
                                }
                            }
                        }
                        item {
                            Text("Безопасность", style = MaterialTheme.typography.titleMedium)
                            Text("Не вставляйте в запросы пароли администратора роутера, PPPoE, SIP, серийные номера и публичные IP с привязкой к абоненту. В этой версии сетевые изменения автоматически не выполняются.", style = MaterialTheme.typography.bodySmall)
                        }
                        item {
                            Text("Статус прототипа", style = MaterialTheme.typography.titleMedium)
                            Text("Реализованы локальное обнаружение шлюза, офлайн-правила первичной диагностики, выбор облачного AI-провайдера и защищённое хранение API-ключа. Автоматическое изменение настроек роутера, универсальные адаптеры, резервное копирование и откат пока не реализованы.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
