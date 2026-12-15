package com.networkai.assistant

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class SetupField(
    val key: String,
    val label: String,
    val options: List<String> = emptyList(),
    val manual: Boolean = false,
    val singleChoice: Boolean = true
)

private data class SetupTask(
    val id: String,
    val title: String,
    val fields: List<SetupField>
)

@Composable
fun RouterSetupWizard() {
    val tasks = remember {
        listOf(
            SetupTask("wifi", "Оптимизация Wi-Fi", listOf(
                SetupField("wifi_bands", "Диапазоны", listOf("2.4 ГГц", "5 ГГц", "6 ГГц", "Автоматически"), singleChoice = false),
                SetupField("wifi_goal", "Приоритет", listOf("Максимальная скорость", "Максимальное покрытие", "Низкая задержка", "Сбалансированная настройка")),
                SetupField("wifi_ssid", "Имя сети", listOf("Оставить текущее", "Единое имя для диапазонов", "Раздельные имена диапазонов"))
            )),
            SetupTask("wan", "Интернет / WAN", listOf(
                SetupField("wan_type", "Тип подключения", listOf("DHCP / Динамический IP", "PPPoE", "Статический IP", "L2TP", "PPTP")),
                SetupField("wan_vlan", "VLAN ID (только если требует провайдер)", manual = true),
                SetupField("wan_provider", "Дополнительные требования", listOf("Без дополнительных требований", "Клонирование MAC-адреса", "MTU по требованиям провайдера", "Параметры уточнить автоматически"), singleChoice = false)
            )),
            SetupTask("iptv", "IPTV", listOf(
                SetupField("iptv_provider", "Подключение IPTV", listOf("Через отдельный LAN-порт", "Через общую локальную сеть", "Через приставку провайдера", "Не используется")),
                SetupField("iptv_port", "Порт роутера для IPTV-приставки", listOf("LAN 1", "LAN 2", "LAN 3", "LAN 4", "Определить автоматически", "Не назначать отдельный порт")),
                SetupField("iptv_vlan", "VLAN ID IPTV (если требуется)", manual = true),
                SetupField("iptv_vlan_priority", "Приоритет VLAN IPTV (802.1p, 0–7)", manual = true),
                SetupField("iptv_mode", "Multicast / IGMP", listOf("IGMP Proxy", "IGMP Snooping", "Оба механизма", "Автоматически", "Не требуется"), singleChoice = false)
            )),
            SetupTask("sip", "SIP / телефония", listOf(
                SetupField("sip_provider", "Тип телефонии", listOf("SIP от интернет-провайдера", "Сторонний SIP-провайдер", "Корпоративная IP-телефония", "Не используется")),
                SetupField("sip_devices", "Оборудование", listOf("IP-телефон", "Аналоговый телефон через ATA", "Телефонный порт роутера", "Программный SIP-клиент"), singleChoice = false),
                SetupField("sip_notes", "Особенности подключения", listOf("Работает напрямую", "Требуется NAT / SIP ALG проверка", "Требуется отдельная VLAN", "Определить автоматически"), singleChoice = false)
            )),
            SetupTask("dns", "DNS и доступ к сайтам", listOf(
                SetupField("dns_issue", "Проблема доступа", listOf("Сайты долго открываются", "Не загружаются изображения", "Некоторые сайты не открываются", "Проблемы только в отдельных приложениях", "Ошибки DNS", "Проблем нет"), singleChoice = false),
                SetupField("dns_preference", "Режим DNS", listOf("Автоматически от провайдера", "Публичный DNS", "Защищённый DNS (DoH / DoT)", "Раздельные DNS для разных доменов"))
            )),
            SetupTask("quic", "QUIC / HTTP3", listOf(
                SetupField("quic_scope", "Область проверки", listOf("Весь трафик сети", "Отдельные устройства", "Отдельные приложения", "Только UDP-порт 443")),
                SetupField("quic_action", "Предпочтительное действие", listOf("Только диагностика", "Проверить доступность QUIC", "Временно проверить блокировку UDP/443"))
            )),
            SetupTask("gaming", "Игры / QoS", listOf(
                SetupField("gaming_devices", "Игровые устройства", listOf("Телефон / планшет", "Игровой ПК", "Консоль", "Несколько устройств"), singleChoice = false),
                SetupField("gaming_apps", "Тип игр", listOf("Онлайн-шутеры", "MMORPG / RPG", "Гонки", "Облачный гейминг", "Все игры"), singleChoice = false),
                SetupField("gaming_goal", "Цель оптимизации", listOf("Снизить задержку", "Снизить потери пакетов", "Снизить джиттер", "Сбалансировать нагрузку"), singleChoice = false)
            )),
            SetupTask("security", "Безопасность / Firewall", listOf(
                SetupField("security_goal", "Что проверить", listOf("Пароль администратора", "Защита Wi-Fi", "WPS", "Удалённое управление", "UPnP", "Правила Firewall", "Обновление прошивки"), singleChoice = false)
            )),
            SetupTask("nat", "NAT / порты / маршрутизация", listOf(
                SetupField("nat_need", "Тип настройки", listOf("Переадресация портов", "UPnP", "DMZ", "Статический маршрут", "Проверка двойного NAT", "IPv6"), singleChoice = false)
            ))
        )
    }

    var manufacturer by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var firmware by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf("wifi", "wan", "iptv", "quic")) }
    val selections = remember { mutableStateMapOf<String, Set<String>>() }
    val manualValues = remember { mutableStateMapOf<String, String>() }
    var report by remember { mutableStateOf("") }
    var stage by remember { mutableStateOf("Ожидает заполнения") }
    var researchBusy by remember { mutableStateOf(false) }
    var researchMessage by remember { mutableStateOf("") }
    var researchResults by remember { mutableStateOf(emptyList<RouterResearchResult>()) }
    val researchScope = rememberCoroutineScope()
    val context = LocalContext.current

    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Мастер настройки роутера", style = MaterialTheme.typography.titleLarge)
            Text("1. Укажите устройство. Версию прошивки можно оставить пустой — агент попробует определить её при подключении.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(manufacturer, { manufacturer = it; report = "" }, label = { Text("Производитель") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(model, { model = it; report = "" }, label = { Text("Модель роутера") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(firmware, { firmware = it; report = "" }, label = { Text("Версия прошивки (необязательно)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(
                enabled = !researchBusy && manufacturer.isNotBlank() && model.isNotBlank(),
                onClick = {
                    researchBusy = true
                    researchMessage = "Ищем документацию, прошивки и способы управления…"
                    researchResults = emptyList()
                    researchScope.launch {
                        val outcome = withContext(Dispatchers.IO) {
                            runCatching { RouterModelResearch.search(manufacturer.trim(), model.trim(), firmware.trim()) }
                        }
                        outcome.fold(
                            onSuccess = { results ->
                                researchResults = results
                                researchMessage = if (results.isEmpty()) {
                                    "Поиск завершился, но поисковая система не вернула читаемые результаты. Откройте веб-поиск и проверьте модель вручную."
                                } else {
                                    "Найдено источников: ${results.size}. Это результаты поиска, а не подтверждённые характеристики устройства."
                                }
                            },
                            onFailure = { error ->
                                researchMessage = "Не удалось выполнить поиск: ${error.message ?: "ошибка сети"}"
                            }
                        )
                        researchBusy = false
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (researchBusy) "Идёт поиск…" else "Найти информацию о роутере") }
            if (researchMessage.isNotBlank()) {
                Text(researchMessage, style = MaterialTheme.typography.bodySmall)
                if (researchResults.isEmpty() && !researchBusy) {
                    OutlinedButton(
                        onClick = {
                            val query = Uri.encode("$manufacturer $model router official manual firmware")
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$query"))) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Открыть поиск в браузере") }
                }
            }
            researchResults.forEach { result ->
                Column(
                    Modifier.fillMaxWidth().clickable {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(result.url))) }
                    }.padding(vertical = 4.dp)
                ) {
                    Text(result.title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                    if (result.snippet.isNotBlank()) Text(result.snippet, style = MaterialTheme.typography.bodySmall)
                    Text(result.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
                HorizontalDivider()
            }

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
                Text("Один вариант выбирается переключателем, совместимые параметры — флажками. Обязательные значения, например VLAN ID, вводятся отдельно.", style = MaterialTheme.typography.bodySmall)
                tasks.filter { it.id in selected }.forEach { task ->
                    Text(task.title, style = MaterialTheme.typography.titleSmall)
                    task.fields.forEach { field ->
                        if (field.manual) {
                            OutlinedTextField(
                                value = manualValues[field.key] ?: "",
                                onValueChange = { value ->
                                    val digits = value.filter(Char::isDigit).take(if (field.key.endsWith("_priority")) 1 else 4)
                                    if (!field.key.endsWith("_priority") || digits.isEmpty() || digits[0] in '0'..'7') {
                                        manualValues[field.key] = digits
                                    }
                                    report = ""
                                },
                                label = { Text(field.label) },
                                placeholder = { Text(if (field.key.endsWith("_priority")) "0–7" else "Например, 35") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        } else {
                            Text(field.label, style = MaterialTheme.typography.bodyMedium)
                            field.options.forEach { option ->
                                val checked = option in (selections[field.key] ?: emptySet())
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                    if (field.singleChoice) {
                                        RadioButton(
                                            selected = checked,
                                            onClick = {
                                                selections[field.key] = setOf(option)
                                                report = ""
                                            }
                                        )
                                    } else {
                                        Checkbox(checked = checked, onCheckedChange = { enabled ->
                                            val old = selections[field.key] ?: emptySet()
                                            selections[field.key] = if (enabled) old + option else old - option
                                            report = ""
                                        })
                                    }
                                    Text(option, modifier = Modifier.padding(top = 12.dp))
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val lines = mutableListOf<String>()
                    if (manufacturer.isBlank()) lines += "• Производитель не указан: потребуется определить его автоматически."
                    if (model.isBlank()) lines += "• Модель не указана: точную документацию подобрать пока нельзя."
                    lines += "• Выбрано задач: ${selected.size}."
                    tasks.filter { it.id in selected }.forEach { task ->
                        task.fields.forEach { field ->
                            if (field.manual) {
                                val vlan = manualValues[field.key].orEmpty()
                                if (vlan.isNotBlank()) lines += "• ${field.label}: ${vlan}."
                                else lines += "• ${field.label}: не указан; агент проверит, требуется ли VLAN."
                            } else {
                                val chosen = selections[field.key].orEmpty()
                                if (chosen.isEmpty()) lines += "• ${task.title} — ${field.label}: не выбрано; агент должен определить автоматически или уточнить."
                                else lines += "• ${field.label}: ${chosen.joinToString()}."
                            }
                        }
                    }
                    lines += "• Следующий этап: собрать документацию для модели и прошивки, затем проверить доступные интерфейсы управления."
                    lines += "• До проверки совместимости и резервного копирования конфигурация не изменяется."
                    report = lines.joinToString("\\n")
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
            Text("Важно: сейчас мастер собирает параметры и формирует план. Подключение к роутеру и применение настроек будут реализованы отдельными этапами; изменения на устройство пока не отправляются.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
    }
}
