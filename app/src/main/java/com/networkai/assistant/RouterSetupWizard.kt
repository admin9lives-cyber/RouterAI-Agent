package com.networkai.assistant

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private data class SetupTask(val id: String, val title: String, val fields: List<Pair<String, String>>)

@Composable
fun RouterSetupWizard() {
    val tasks = remember {
        listOf(
            SetupTask("wifi", "Оптимизация Wi-Fi", listOf("wifi_bands" to "Какие диапазоны использовать (авто или 2.4/5/6 ГГц)", "wifi_goal" to "Приоритет: покрытие, скорость или баланс", "wifi_ssid" to "SSID (оставить текущий или изменить)")),
            SetupTask("wan", "Интернет / WAN", listOf("wan_type" to "Тип подключения: DHCP, PPPoE или статический IP", "wan_vlan" to "VLAN ID (если требуется провайдером)", "wan_provider" to "Провайдер / дополнительные требования")),
            SetupTask("iptv", "IPTV", listOf("iptv_provider" to "Провайдер IPTV", "iptv_vlan" to "VLAN ID (если требуется)", "iptv_mode" to "Режим: приставка, multicast/IGMP или неизвестно")),
            SetupTask("sip", "SIP / телефония", listOf("sip_provider" to "Провайдер телефонии", "sip_devices" to "Подключаемые устройства / ATA / телефон", "sip_notes" to "Особые требования (если известны)")),
            SetupTask("dns", "DNS и доступ к сайтам", listOf("dns_issue" to "Какие сайты или сервисы работают неправильно", "dns_preference" to "Предпочтительный DNS (или автоматически)")),
            SetupTask("quic", "QUIC / HTTP3", listOf("quic_scope" to "Для каких устройств или сервисов нужна проверка")),
            SetupTask("gaming", "Игры / QoS", listOf("gaming_devices" to "Игровые устройства", "gaming_apps" to "Игры / сервисы", "gaming_goal" to "Цель: снизить задержку, потери или джиттер")),
            SetupTask("security", "Безопасность / Firewall", listOf("security_goal" to "Что требуется проверить или усилить")),
            SetupTask("nat", "NAT / порты / маршрутизация", listOf("nat_need" to "Какие порты, устройства или маршруты нужны"))
        )
    }
    var manufacturer by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var firmware by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf("wifi", "wan", "iptv", "quic")) }
    val values = remember { mutableStateMapOf<String, String>() }
    var report by remember { mutableStateOf("") }
    var stage by remember { mutableStateOf("Ожидает заполнения") }

    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Мастер настройки роутера", style = MaterialTheme.typography.titleLarge)
            Text("1. Укажите устройство. Если прошивка неизвестна, оставьте поле пустым — её нужно будет определить при подключении.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(manufacturer, { manufacturer = it; report = "" }, label = { Text("Производитель") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(model, { model = it; report = "" }, label = { Text("Модель роутера") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(firmware, { firmware = it; report = "" }, label = { Text("Версия прошивки (необязательно)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            HorizontalDivider()
            Text("2. Выберите необходимые задачи", style = MaterialTheme.typography.titleMedium)
            tasks.forEach { task ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                    Checkbox(checked = task.id in selected, onCheckedChange = { checked ->
                        selected = if (checked) selected + task.id else selected - task.id
                        report = ""
                    })
                    Text(task.title, modifier = Modifier.padding(top = 12.dp))
                }
            }
            if (selected.isNotEmpty()) {
                HorizontalDivider()
                Text("3. Параметры выбранных задач", style = MaterialTheme.typography.titleMedium)
                tasks.filter { it.id in selected }.forEach { task ->
                    Text(task.title, style = MaterialTheme.typography.titleSmall)
                    task.fields.forEach { (key, label) ->
                        OutlinedTextField(
                            value = values[key] ?: "",
                            onValueChange = { values[key] = it; report = "" },
                            label = { Text(label) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                }
            }
            Button(
                onClick = {
                    val lines = mutableListOf<String>()
                    if (manufacturer.isBlank()) lines += "• Производитель не указан: потребуется определить его по ответам роутера."
                    if (model.isBlank()) lines += "• Модель не указана: точную документацию подобрать пока нельзя."
                    lines += "• Выбрано задач: ${selected.size}."
                    tasks.filter { it.id in selected }.forEach { task ->
                        val missing = task.fields.filter { (key, _) -> values[key].isNullOrBlank() }
                        if (missing.isNotEmpty()) {
                            lines += "• ${task.title}: не заполнено — ${missing.joinToString { it.second }}. Агент должен уточнить это или определить автоматически."
                        } else {
                            lines += "• ${task.title}: исходные параметры заполнены; требуется сверка с возможностями прошивки."
                        }
                    }
                    lines += "• Следующий этап: собрать документацию для указанной модели и версии прошивки, затем подключиться к локальному адресу роутера."
                    lines += "• До проверки совместимости и резервного копирования конфигурация не изменяется."
                    report = lines.joinToString("\n")
                    stage = "План предварительной подготовки сформирован"
                },
                enabled = selected.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Сформировать план настройки") }
            Text("Этап: $stage", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            if (report.isNotBlank()) {
                HorizontalDivider()
                Text("Предварительный отчёт", style = MaterialTheme.typography.titleMedium)
                Text(report, style = MaterialTheme.typography.bodySmall)
            }
            Text("Важно: этот мастер собирает параметры и формирует предварительный план. Поиск документации, вход в панель, чтение конфигурации и автоматическое применение настроек будут подключаться отдельными этапами. Сейчас изменения на роутер не отправляются.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
    }
}
