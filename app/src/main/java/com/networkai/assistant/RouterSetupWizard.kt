package com.networkai.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RouterSetupWizard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("router_setup_v2", Context.MODE_PRIVATE) }
    var manufacturer by remember { mutableStateOf(prefs.getString("manufacturer", "") ?: "") }
    var model by remember { mutableStateOf(prefs.getString("model", "") ?: "") }
    var hardware by remember { mutableStateOf(prefs.getString("hardware", "") ?: "") }
    var firmware by remember { mutableStateOf(prefs.getString("firmware", "") ?: "") }
    var wanType by remember { mutableStateOf(prefs.getString("wan_type", "DHCP / Динамический IP") ?: "DHCP / Динамический IP") }
    var wanVlanEnabled by remember { mutableStateOf(prefs.getBoolean("wan_vlan_enabled", false)) }
    var wanVlan by remember { mutableStateOf(prefs.getString("wan_vlan", "") ?: "") }
    var wanPriority by remember { mutableStateOf(prefs.getString("wan_priority", "") ?: "") }
    var iptvEnabled by remember { mutableStateOf(prefs.getBoolean("iptv_enabled", false)) }
    var iptvVlanEnabled by remember { mutableStateOf(prefs.getBoolean("iptv_vlan_enabled", false)) }
    var iptvVlan by remember { mutableStateOf(prefs.getString("iptv_vlan", "") ?: "") }
    var iptvPriority by remember { mutableStateOf(prefs.getString("iptv_priority", "") ?: "") }
    var sipEnabled by remember { mutableStateOf(prefs.getBoolean("sip_enabled", false)) }
    var sipServer by remember { mutableStateOf(prefs.getString("sip_server", "") ?: "") }
    var sipPort by remember { mutableStateOf(prefs.getString("sip_port", "5060") ?: "5060") }
    var sipUsername by remember { mutableStateOf(prefs.getString("sip_username", "") ?: "") }
    var sipDomain by remember { mutableStateOf(prefs.getString("sip_domain", "") ?: "") }
    var status by remember { mutableStateOf("Заполните сведения о роутере и параметрах провайдера.") }
    var researchBusy by remember { mutableStateOf(false) }
    var research by remember { mutableStateOf("") }
    var gateway by remember { mutableStateOf("") }
    var connectionStatus by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun saveDraft() {
        prefs.edit()
            .putString("manufacturer", manufacturer).putString("model", model)
            .putString("hardware", hardware).putString("firmware", firmware)
            .putString("wan_type", wanType).putBoolean("wan_vlan_enabled", wanVlanEnabled)
            .putString("wan_vlan", wanVlan).putString("wan_priority", wanPriority)
            .putBoolean("iptv_enabled", iptvEnabled).putBoolean("iptv_vlan_enabled", iptvVlanEnabled)
            .putString("iptv_vlan", iptvVlan).putString("iptv_priority", iptvPriority)
            .putBoolean("sip_enabled", sipEnabled).putString("sip_server", sipServer)
            .putString("sip_port", sipPort).putString("sip_username", sipUsername)
            .putString("sip_domain", sipDomain).apply()
    }

    val config = remember(manufacturer, model, hardware, firmware, wanType, wanVlanEnabled, wanVlan, wanPriority, iptvEnabled, iptvVlanEnabled, iptvVlan, iptvPriority, sipEnabled, sipServer, sipPort, sipUsername, sipDomain, research) {
        JSONObject().apply {
            put("schema_version", 1)
            put("device", JSONObject().put("manufacturer", manufacturer).put("model", model).put("hardware_revision", hardware).put("firmware", firmware))
            put("internet", JSONObject().put("connection_type", wanType).put("vlan_enabled", wanVlanEnabled)
                .put("vlan_id", if (wanVlanEnabled) wanVlan else "").put("vlan_priority", if (wanVlanEnabled) wanPriority else ""))
            put("iptv", JSONObject().put("enabled", iptvEnabled).put("vlan_enabled", iptvEnabled && iptvVlanEnabled)
                .put("vlan_id", if (iptvEnabled && iptvVlanEnabled) iptvVlan else "")
                .put("vlan_priority", if (iptvEnabled && iptvVlanEnabled) iptvPriority else ""))
            put("sip", JSONObject().put("enabled", sipEnabled).put("registrar", sipServer)
                .put("port", sipPort).put("username", sipUsername).put("domain", sipDomain)
                .put("password_required_during_apply", sipEnabled))
            put("device_research", research)
            put("apply_status", "not_applied")
        }.toString(2)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(config) } }
                .onSuccess { status = "Конфигурационный файл сохранён." }
                .onFailure { status = "Не удалось сохранить конфигурацию: ${it.message}" }
        }
    }

    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("RouterAI-Agent — мастер настройки", style = MaterialTheme.typography.titleLarge)
            Text("Этап 1. Сведения об устройстве", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(manufacturer, { manufacturer = it; saveDraft() }, label = { Text("Производитель") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(model, { model = it; saveDraft() }, label = { Text("Модель роутера") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(hardware, { hardware = it; saveDraft() }, label = { Text("Аппаратная ревизия (если известна)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(firmware, { firmware = it; saveDraft() }, label = { Text("Версия прошивки (если известна)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(enabled = manufacturer.isNotBlank() && model.isNotBlank() && !researchBusy, onClick = {
                researchBusy = true
                status = "Собираем документацию и сведения о способах управления…"
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { RouterKnowledgeResearch.build(context, manufacturer.trim(), model.trim(), firmware.trim()) }
                    }
                    result.fold(
                        onSuccess = { research = it.analysis; status = "Собрано материалов: ${it.sourceCount}. База знаний сохранена." },
                        onFailure = { status = "Ошибка сбора информации: ${it.message}" }
                    )
                    researchBusy = false
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (researchBusy) "Идёт сбор информации…" else "Собрать информацию о модели") }
            if (research.isNotBlank()) Text("База знаний модели подготовлена.", color = MaterialTheme.colorScheme.primary)

            HorizontalDivider()
            Text("Этап 2. Интернет / WAN", style = MaterialTheme.typography.titleMedium)
            Text("Тип подключения")
            listOf("DHCP / Динамический IP", "PPPoE", "Статический IP", "L2TP", "PPTP").forEach { option ->
                Row {
                    RadioButton(wanType == option, { wanType = option; saveDraft() })
                    Text(option, modifier = Modifier.padding(top = 12.dp))
                }
            }
            Row {
                Checkbox(wanVlanEnabled, { wanVlanEnabled = it; saveDraft() })
                Text("Провайдер требует VLAN для интернета", modifier = Modifier.padding(top = 12.dp))
            }
            if (wanVlanEnabled) {
                OutlinedTextField(wanVlan, { wanVlan = it.filter(Char::isDigit).take(4); saveDraft() }, label = { Text("VLAN ID интернета") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(wanPriority, { wanPriority = it.filter(Char::isDigit).take(1).filter { ch -> ch in '0'..'7' }; saveDraft() }, label = { Text("Приоритет 802.1p (0–7)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            }

            HorizontalDivider()
            Text("Этап 3. IPTV / телевидение", style = MaterialTheme.typography.titleMedium)
            Row {
                Checkbox(iptvEnabled, { iptvEnabled = it; saveDraft() })
                Text("Настроить IPTV", modifier = Modifier.padding(top = 12.dp))
            }
            if (iptvEnabled) {
                Row {
                    Checkbox(iptvVlanEnabled, { iptvVlanEnabled = it; saveDraft() })
                    Text("Для IPTV требуется VLAN", modifier = Modifier.padding(top = 12.dp))
                }
                if (iptvVlanEnabled) {
                    OutlinedTextField(iptvVlan, { iptvVlan = it.filter(Char::isDigit).take(4); saveDraft() }, label = { Text("VLAN ID телевидения") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(iptvPriority, { iptvPriority = it.filter(Char::isDigit).take(1).filter { ch -> ch in '0'..'7' }; saveDraft() }, label = { Text("Приоритет 802.1p (0–7)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
            }

            HorizontalDivider()
            Text("Этап 4. SIP / телефония", style = MaterialTheme.typography.titleMedium)
            Row {
                Checkbox(sipEnabled, { sipEnabled = it; saveDraft() })
                Text("Настроить SIP-телефонию", modifier = Modifier.padding(top = 12.dp))
            }
            if (sipEnabled) {
                OutlinedTextField(sipServer, { sipServer = it; saveDraft() }, label = { Text("SIP-сервер / Registrar") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(sipPort, { sipPort = it.filter(Char::isDigit).take(5); saveDraft() }, label = { Text("Порт SIP (обычно 5060)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(sipUsername, { sipUsername = it; saveDraft() }, label = { Text("SIP-логин") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(sipDomain, { sipDomain = it; saveDraft() }, label = { Text("SIP-домен (если отличается от сервера)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text("Пароль SIP будет запрошен отдельно при применении конфигурации и не попадёт в открытый JSON-файл.", style = MaterialTheme.typography.bodySmall)
            }

            HorizontalDivider()
            Text("Этап 5. Конфигурационный файл", style = MaterialTheme.typography.titleMedium)
            Text("В файл попадут выбранные параметры и собранная информация о модели. Пароли и секреты провайдера в файл не записываются.", style = MaterialTheme.typography.bodySmall)
            Button(enabled = manufacturer.isNotBlank() && model.isNotBlank() && research.isNotBlank(), onClick = {
                saveDraft()
                exportLauncher.launch("router-config-${model.replace(Regex("[^A-Za-z0-9_-]"), "_")}.json")
            }, modifier = Modifier.fillMaxWidth()) { Text("Создать и сохранить конфигурацию JSON") }
            Text(status, style = MaterialTheme.typography.bodySmall)

            HorizontalDivider()
            Text("Этап 6. Подключение к роутеру", style = MaterialTheme.typography.titleMedium)
            Text("После сохранения файла подключите телефон к Wi-Fi роутера и выполните локальную проверку. Данные администратора запрашиваются только на устройстве и не отправляются в AI.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = {
                scope.launch {
                    connectionStatus = "Проверяем локальную сеть…"
                    val result = withContext(Dispatchers.IO) { LocalRouterEngine.inspect(context) }
                    gateway = result.gateway ?: ""
                    connectionStatus = result.message + if (result.endpoints.isNotEmpty()) "\n" + result.endpoints.joinToString("\n") { "${it.url}: ${it.httpStatus ?: it.detail ?: "доступен"}" } else ""
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Подключиться и обнаружить интерфейс роутера") }
            if (gateway.isNotBlank()) Text("Шлюз: $gateway", color = MaterialTheme.colorScheme.primary)
            if (connectionStatus.isNotBlank()) Text(connectionStatus, style = MaterialTheme.typography.bodySmall)
            Text("Важно: текущая версия выполняет поиск документации, создаёт конфигурационный файл и обнаруживает локальный интерфейс. Универсальная авторизация и применение конфигурации ещё не включены: для записи нужны проверенный адаптер управления конкретной моделью и подтверждение совместимости. Не выдаём обнаружение роутера за успешную настройку.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
    }
}
