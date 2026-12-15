package com.networkai.assistant

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class RouterResearchResult(
    val title: String,
    val url: String,
    val snippet: String
)

object RouterModelResearch {
    fun search(manufacturer: String, model: String, firmware: String): List<RouterResearchResult> {
        require(manufacturer.isNotBlank() && model.isNotBlank()) {
            "Укажите производителя и модель роутера."
        }
        val device = "$manufacturer $model".trim()
        val firmwarePart = firmware.trim().takeIf { it.isNotBlank() }?.let { " firmware $it" }.orEmpty()
        val queries = listOf(
            "$device official support manual specifications",
            "$device$firmwarePart firmware release notes official",
            "$device web interface management API SSH SNMP"
        )
        val results = linkedMapOf<String, RouterResearchResult>()
        for (query in queries) {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val connection = (URL("https://html.duckduckgo.com/html/?q=$encoded").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12000
                readTimeout = 15000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android 14; Mobile) AppleWebKit/537.36 Chrome/120 Safari/537.36")
                setRequestProperty("Accept-Language", "en-US,en;q=0.8")
            }
            try {
                val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val blocks = Regex("(?s)<div[^>]*class=\"result[^\"]*\"[^>]*>(.*?)</div>\\s*</div>").findAll(html)
                for (block in blocks) {
                    val part = block.value
                    val anchor = Regex("(?is)<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>").find(part)
                        ?: Regex("(?is)<a[^>]*href=\"([^\"]+)\"[^>]*class=\"result__a\"[^>]*>(.*?)</a>").find(part)
                        ?: continue
                    val rawUrl = decodeHtml(anchor.groupValues[1])
                    val target = Regex("[?&]uddg=([^&]+)").find(rawUrl)?.groupValues?.get(1)
                        ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() } ?: rawUrl
                    if (!target.startsWith("http")) continue
                    val title = clean(anchor.groupValues[2])
                    val snippet = Regex("(?is)<(?:a|div)[^>]*class=\"result__snippet\"[^>]*>(.*?)</(?:a|div)>")
                        .find(part)?.groupValues?.get(1)?.let(::clean).orEmpty()
                    if (title.isNotBlank()) results.putIfAbsent(target, RouterResearchResult(title, target, snippet))
                }
            } finally {
                connection.disconnect()
            }
        }
        return results.values.take(15)
    }

    private fun clean(value: String): String = decodeHtml(value.replace(Regex("(?is)<[^>]+>"), " "))
        .replace(Regex("\\s+"), " ").trim()

    private fun decodeHtml(value: String): String = value
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'")
        .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
}
