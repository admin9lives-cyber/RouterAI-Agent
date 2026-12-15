package com.networkai.assistant

import android.content.Context
import org.json.JSONObject

data class RouterKnowledgeReport(
    val device: String,
    val firmware: String,
    val sourceCount: Int,
    val analysis: String,
    val createdAt: Long
)

/**
 * Builds an internal, model-specific knowledge note for the setup agent.
 * Search results are evidence candidates only; the AI must distinguish verified
 * facts from assumptions and must not invent device capabilities.
 */
object RouterKnowledgeResearch {
    fun build(context: Context, manufacturer: String, model: String, firmware: String): RouterKnowledgeReport {
        require(manufacturer.isNotBlank() && model.isNotBlank()) { "Укажите производителя и модель роутера." }
        val cacheKey = "knowledge_${manufacturer.trim()}_${model.trim()}_${firmware.trim()}"
        val preferences = context.getSharedPreferences("router_knowledge_base", Context.MODE_PRIVATE)
        val cached = preferences.getString(cacheKey, null)
        if (!cached.isNullOrBlank()) {
            val saved = runCatching { JSONObject(cached) }.getOrNull()
            if (saved != null && System.currentTimeMillis() - saved.optLong("createdAt", 0L) < 30L * 24 * 60 * 60 * 1000) {
                return RouterKnowledgeReport(
                    device = saved.optString("device"),
                    firmware = saved.optString("firmware"),
                    sourceCount = saved.optInt("sourceCount"),
                    analysis = saved.optString("analysis"),
                    createdAt = saved.optLong("createdAt")
                )
            }
        }

        val settings = SecureAiSettings(context).load()
        require(settings.apiKey.isNotBlank()) {
            "Для анализа документации добавьте API-ключ в разделе AI Provider Manager."
        }

        val sources = RouterModelResearch.search(manufacturer, model, firmware)
        require(sources.isNotEmpty()) {
            "Не удалось получить материалы для анализа. Проверьте подключение к интернету и повторите поиск."
        }

        val evidence = sources.take(12).joinToString("\n\n") { source ->
            "TITLE: ${source.title}\nURL: ${source.url}\nEXTRACT: ${source.snippet}"
        }.take(8500)

        val prompt = """
Ты — внутренний исследователь RouterAI-Agent. Пользователь не должен получать поисковую выдачу.
Собери структурированную базу знаний, которая будет использована следующим этапом для настройки роутера.

Устройство: $manufacturer $model
Прошивка, указанная пользователем: ${firmware.ifBlank { "не указана" }}

Ниже — найденные поисковые материалы. Считай их только кандидатами на источники, а не доказательством.
Не выдумывай характеристики. Для каждого вывода помечай статус: VERIFIED_FROM_SOURCE, LIKELY или UNKNOWN.
Если сниппета недостаточно, явно пиши UNKNOWN и перечисляй, что нужно проверить на самом устройстве.

Материалы:
$evidence

Верни внутренний отчёт на русском языке со следующими разделами:
1. Идентификация модели и аппаратных ревизий.
2. Поддерживаемые прошивки и важные различия между ними.
3. Способы локального управления (HTTPS/HTTP, SSH, API, SNMP и конкретные API, если подтверждены).
4. Какие настройки доступны для WAN, Wi-Fi, IPTV, SIP, DNS, Firewall, NAT и QoS.
5. Для IPTV отдельно проверь назначение LAN-порта, VLAN ID, приоритет 802.1p, IGMP Proxy и IGMP Snooping.
6. Риски, ограничения и несовместимости.
7. Что необходимо обнаружить или подтвердить при подключении к реальному роутеру.
8. Источники, на которых основаны подтверждённые выводы (названия и URL внутри внутренней заметки).

Не предлагай применять команды или менять конфигурацию без подтверждения прошивки, способа управления, резервной копии и проверки возможности отката.
""".trimIndent()

        val analysis = AiClient.ask(settings, prompt)
        val report = RouterKnowledgeReport(
            device = "$manufacturer $model",
            firmware = firmware,
            sourceCount = sources.size,
            analysis = analysis,
            createdAt = System.currentTimeMillis()
        )
        val stored = JSONObject()
            .put("device", report.device)
            .put("firmware", report.firmware)
            .put("sourceCount", report.sourceCount)
            .put("analysis", report.analysis)
            .put("createdAt", report.createdAt)
        preferences.edit().putString(cacheKey, stored.toString()).apply()
        return report
    }
}
