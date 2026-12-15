package com.networkai.assistant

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
    var planBusy by remember { mutableStateOf(false) }
    var researchMessage by remember { mutableStateOf("") }
    var knowledgeReport by remember { mutableStateOf("") }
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
                    knowledgeReport = ""
                    researchScope.launch {
                        val outcome = withContext(Dispatchers.IO) {
                            runCatching {
                                RouterKnowledgeResearch.build(context, manufacturer.trim(), model.trim(), firmware.trim())
                            }
                        }
                        outcome.fold(
                            onSuccess = { report ->
                                knowledgeReport = report.analysis
                                researchMessage = "Внутренний анализ завершён. Собрано материалов: ${report.sourceCount}. Заметка сохранена локально для этой модели."
                            },
                            onFailure = { error ->
                                researchMessage = "Не удалось собрать базу знаний: ${error.message ?: "ошибка"}"
                            }
                        )
                        researchBusy = false
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (researchBusy) "Идёт поиск…" else "Найти информацию о роутере") }
            if (researchMessage.isNotBlank()) {
                Text(researchMessage, style = MaterialTheme.typography.bodySmall)
            }
            if (knowledgeReport.isNotBlank()) {
                Text("Внутренняя база знаний устройства сформирована и сохранена. Она будет использоваться при подготовке плана настройки.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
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
                    if (knowledgeReport.isBlank()) {
                        report = "Сначала укажите производителя и модель, затем нажмите «Найти информацию о роутере». Агенту нужна внутренняя база знаний устройства."
                    } else {
                        val taskDetails = buildString {
                            appendLine("Устройство: $manufacturer $model")
                            appendLine("Прошивка: ${firmware.ifBlank { "не указана" }}")
                            tasks.filter { it.id in selected }.forEach { task ->
                                appendLine("Задача: ${task.title}")
                                task.fields.forEach { field ->
                                    if (field.manual) appendLine("${field.label}: ${manualValues[field.key].orEmpty().ifBlank { "не задано" }}")
                                    else appendLine("${field.label}: ${selections[field.key].orEmpty().joinToString().ifBlank { "не выбрано — определить или уточнить" }}")
                                }
                            }
                        }
                        val prompt = """
Ты — RouterAI-Agent, инженер настройки сетевого оборудования.
Используй только внутреннюю базу знаний и параметры пользователя ниже.
Составь пошаговый план настройки именно этой модели и прошивки. Для каждой операции укажи:
- подтверждённую возможность или UNKNOWN;
- нужный интерфейс/адаптер управления и точный параметр;
- зависимости и обязательные значения;
- способ проверки результата;
- возможность резервного копирования и отката.
Не выдумывай API, URL, команды, названия меню или поддерживаемые функции.
Если сведений недостаточно, сформулируй конкретные вопросы или проверки при локальном подключении.
Не меняй конфигурацию и не запрашивай пароли в этом плане.

ВНУТРЕННЯЯ БАЗА ЗНАНИЙ:
$knowledgeReport

ПАРАМЕТРЫ ПОЛЬЗОВАТЕЛЯ:
$taskDetails
""".trimIndent()
                        planBusy = true
                        report = "AI формирует план на основании базы знаний устройства…"
                        stage = "Анализ совместимости и подготовка плана"
                        researchScope.launch {
                            val outcome = withContext(Dispatchers.IO) {
                                runCatching { AiClient.ask(SecureAiSettings(context).load(), prompt) }
                            }
                            outcome.fold(
                                onSuccess = {
                                    report = it
                                    stage = "План подготовлен; изменения роутера не выполнялись"
                                },
                                onFailure = {
                                    report = "Не удалось сформировать план: ${it.message ?: "ошибка AI"}"
                                    stage = "Ожидает повторной попытки"
                                }
                            )
                            planBusy = false
                        }
                    }
                },
                enabled = selected.isNotEmpty() && !planBusy && !researchBusy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (planBusy) "Формируем план…" else "Сформировать план настройки") }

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
