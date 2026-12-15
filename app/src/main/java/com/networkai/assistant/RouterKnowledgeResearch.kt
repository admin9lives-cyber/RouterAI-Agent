package com.networkai.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class RouterKnowledgeReport(
    val device: String,
    val firmware: String,
    val sourceCount: Int,
    val analysis: String,
    val createdAt: Long,
    val diagnostics: List<String> = emptyList()
)

/**
 * Builds and caches model-specific knowledge. Cache is local to this Android device.
 * Search output is untrusted evidence; the model must cite URLs and label uncertainty.
 */
object RouterKnowledgeResearch {
    fun build(context: Context, manufacturer: String, model: String, firmware: String): RouterKnowledgeReport {
        require(manufacturer.isNotBlank() && model.isNotBlank()) { "Укажите производителя и модель роутера." }
        val cacheKey = "knowledge_${manufacturer.trim()}_${model.trim()}_${firmware.trim()}".replace(Regex("[^A-Za-z0-9_А-Яа-я-]"), "_")
        val preferences = context.getSharedPreferences("router_knowledge_base", Context.MODE_PRIVATE)
        val logPreferences = context.getSharedPreferences("router_research_diagnostics", Context.MODE_PRIVATE)
        val cached = preferences.getString(cacheKey, null)
        if (!cached.isNullOrBlank()) {
            val saved = runCatching { JSONObject(cached) }.getOrNull()
            if (saved != null && System.currentTimeMillis() - saved.optLong("createdAt", 0L) < 30L * 24 * 60 * 60 * 1000) {
                val diagnostics = saved.optJSONArray("diagnostics").toStringList()
                return RouterKnowledgeReport(
                    saved.optString("device"), saved.optString("firmware"),
                    saved.optInt("sourceCount"), saved.optString("analysis"),
                    saved.optLong("createdAt"), diagnostics
                )
            }
        }

        val settings = SecureAiSettings(context).load()
        require(settings.apiKey.isNotBlank()) {
            "Для анализа документации добавьте API-ключ в разделе AI Provider Manager."
        }

        val searchReport = RouterModelResearch.search(manufacturer, model, firmware)
        logPreferences.edit().putString("last_log", searchReport.diagnostics.joinToString("\n")).putLong("updated_at", System.currentTimeMillis()).apply()
        require(searchReport.results.isNotEmpty()) {
            "Не удалось получить материалы. Подробности диагностики сохранены. Проверьте доступ к поисковым сайтам и повторите попытку."
        }

        val evidence = searchReport.results.take(8).joinToString("\n\n") { source ->
            "TITLE: ${source.title}\nURL: ${source.url}\nOFFICIAL_DOMAIN: ${source.official}\nSEARCH_SNIPPET: ${source.snippet}\nPAGE_TEXT: ${source.content}"
        }.take(8_500)

        val prompt = """
Ты — внутренний технический исследователь RouterAI-Agent. Подготовь базу знаний для последующей настройки устройства.
Не выполняй настройки и не выдумывай характеристики, URL, API, команды или пункты меню.

Устройство: $manufacturer $model
Прошивка пользователя: ${firmware.ifBlank { "не указана" }}

ПРИОРИТЕТ И ДОКАЗАТЕЛЬНОСТЬ:
- Официальная документация производителя имеет наивысший приоритет.
- Затем используй официальные release notes и страницы поддержки.
- Сторонние форумы и обзоры — только как неподтверждённые подсказки.
- Помечай каждый вывод VERIFIED_FROM_SOURCE, LIKELY или UNKNOWN.
- Не считай поисковый сниппет достаточным подтверждением.
- Если источники противоречат друг другу, покажи противоречие и не выбирай вариант без основания.
- Учитывай аппаратные ревизии и региональные версии.

ИЗВЛЕЧЁННЫЕ МАТЕРИАЛЫ:
$evidence

Сформируй внутренний отчёт на русском:
1. Идентификация модели, аппаратных ревизий и региональных вариантов.
2. Поддерживаемые прошивки и различия между ними.
3. Подтверждённые способы локального управления (HTTP(S), SSH, API, SNMP и конкретные API).
4. Возможности настройки WAN, Wi-Fi, IPTV, SIP, DNS, Firewall, NAT и QoS.
5. IPTV: LAN-порт, VLAN ID, 802.1p, IGMP Proxy и IGMP Snooping.
6. Риски, ограничения, несовместимости и неизвестные параметры.
7. Что проверить на реальном роутере при локальном подключении.
8. Список URL и конкретно какие выводы подтверждает каждый источник.

Перед любым изменением конфигурации потребуются идентификация прошивки, проверка метода управления, резервная копия и проверяемый откат.
""".trimIndent()

        val analysis = AiClient.ask(settings, prompt)
        val report = RouterKnowledgeReport(
            device = "$manufacturer $model",
            firmware = firmware,
            sourceCount = searchReport.results.size,
            analysis = analysis,
            createdAt = System.currentTimeMillis(),
            diagnostics = searchReport.diagnostics
        )
        val stored = JSONObject()
            .put("device", report.device)
            .put("firmware", report.firmware)
            .put("sourceCount", report.sourceCount)
            .put("analysis", report.analysis)
            .put("createdAt", report.createdAt)
            .put("diagnostics", JSONArray(report.diagnostics))
        preferences.edit().putString(cacheKey, stored.toString()).apply()
        return report
    }

    fun lastDiagnostics(context: Context): List<String> =
        context.getSharedPreferences("router_research_diagnostics", Context.MODE_PRIVATE)
            .getString("last_log", "").orEmpty().lines().filter { it.isNotBlank() }

    private fun JSONArray?.toStringList(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
}
