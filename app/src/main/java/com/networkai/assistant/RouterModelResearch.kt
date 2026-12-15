package com.networkai.assistant

import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class RouterResearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    val content: String = "",
    val official: Boolean = false,
    val forum: Boolean = false,
    val referenceGuide: Boolean = false
)

data class RouterSearchReport(
    val results: List<RouterResearchResult>,
    val diagnostics: List<String>
)

/**
 * Multi-source research. Search engines are fallbacks, not sources of truth:
 * pages are fetched and their readable text is extracted before AI analysis.
 */
object RouterModelResearch {
    private const val CONNECT_TIMEOUT = 10_000
    private const val READ_TIMEOUT = 12_000
    private const val MAX_PAGE_CHARS = 7_000

    // Independent practical setup guides (not manufacturer documentation).
    private val referenceGuideDomains = listOf("nastroisam.ru")

    // Community sources are searched separately from vendor documentation.
    private val forumDomains = listOf(
        "4pda.to/forum",
        "forum.ixbt.com",
        "snbforums.com",
        "forum.openwrt.org",
        "forum.dd-wrt.com",
        "forum.mikrotik.com",
        "forum.keenetic.ru",
        "forum.rostelecom.ru"
    )

    private val officialDomains = mapOf(
        "tp-link" to listOf("tp-link.com"),
        "tplink" to listOf("tp-link.com"),
        "asus" to listOf("asus.com"),
        "xiaomi" to listOf("mi.com", "xiaomi.com"),
        "keenetic" to listOf("keenetic.com", "keenetic.ru"),
        "mikrotik" to listOf("mikrotik.com"),
        "huawei" to listOf("huawei.com"),
        "zte" to listOf("zte.com.cn", "zte.com"),
        "d-link" to listOf("dlink.com"),
        "dlink" to listOf("dlink.com"),
        "tenda" to listOf("tendacn.com", "tenda.com"),
        "netis" to listOf("netis-systems.com"),
        "rostelecom" to listOf("rt.ru", "rostelecom.ru"),
        "ro te k" to listOf("rotek.ru", "ro-tec.ru")
    )

    fun search(manufacturer: String, model: String, firmware: String): RouterSearchReport {
        require(manufacturer.isNotBlank() && model.isNotBlank()) {
            "Укажите производителя и модель роутера."
        }
        val diagnostics = mutableListOf<String>()
        val device = "$manufacturer $model".trim()
        val fw = firmware.trim()
        val officialHosts = officialDomains.entries
            .firstOrNull { manufacturer.lowercase().replace(" ", "").contains(it.key.replace(" ", "")) }
            ?.value.orEmpty()

        val queries = buildList {
            // Vendor documentation and firmware information.
            if (officialHosts.isNotEmpty()) {
                officialHosts.forEach { host ->
                    add("$device site:$host manual support firmware")
                }
            }
            add("$device official support manual specifications")
            add("$device site:nastroisam.ru")
            add("$device ${if (fw.isNotBlank()) "firmware $fw " else ""}firmware release notes")
            add("$device web interface management API SSH SNMP")

            // Real-world user reports and troubleshooting discussions.
            add("$device форум отзывы настройка проблема решение")
            add("$device site:4pda.to/forum OR site:forum.ixbt.com")
            add("$device site:snbforums.com OR site:forum.openwrt.org")
            add("$device site:forum.dd-wrt.com OR site:forum.mikrotik.com")
            add("$device site:forum.keenetic.ru OR site:forum.rostelecom.ru")
            add("$device firmware bug issue workaround forum")
        }.distinct().take(14)

        val candidates = linkedMapOf<String, RouterResearchResult>()
        for ((index, query) in queries.withIndex()) {
            val encoded = URLEncoder.encode(query, "UTF-8")
            var querySucceeded = false
            val engines = listOf(
                "Bing RSS" to "https://www.bing.com/search?format=rss&q=$encoded",
                "Bing HTML" to "https://www.bing.com/search?q=$encoded",
                "DuckDuckGo HTML" to "https://html.duckduckgo.com/html/?q=$encoded",
                "DuckDuckGo Lite" to "https://lite.duckduckgo.com/lite/?q=$encoded"
            )
            for ((engine, endpoint) in engines) {
                try {
                    val html = requestText(endpoint)
                    val found = when (engine) {
                        "Bing RSS" -> parseBingRss(html)
                        "Bing HTML" -> parseBingHtml(html)
                        "DuckDuckGo HTML" -> parseDuckDuckGo(html)
                        else -> parseDuckDuckGoLite(html)
                    }
                    found.forEach { item ->
                        val normalized = normalizeUrl(item.url)
                        if (normalized.startsWith("https://") || normalized.startsWith("http://")) {
                            val official = isOfficial(normalized, officialHosts)
                            val forum = isForum(normalized)
                            val referenceGuide = isReferenceGuide(normalized)
                            val previous = candidates[normalized]
                            candidates[normalized] = item.copy(
                                url = normalized,
                                official = official || previous?.official == true,
                                forum = forum || previous?.forum == true,
                                referenceGuide = referenceGuide || previous?.referenceGuide == true
                            )
                        }
                    }
                    val pageHint = if (found.isEmpty()) {
                        val pageTitle = Jsoup.parse(html).title().take(80)
                        "; страница $pageTitle, ${html.length} знаков"
                    } else ""
                    diagnostics += "Запрос ${index + 1}: $engine — найдено ${found.size} результатов$pageHint."
                    querySucceeded = true
                    if (found.isNotEmpty()) break
                } catch (e: Exception) {
                    diagnostics += "Запрос ${index + 1}: $engine — ошибка: ${shortError(e)}"
                }
            }
            if (!querySucceeded) diagnostics += "Запрос ${index + 1}: оба поисковых источника не ответили."
        }

        val ranked = candidates.values.sortedWith(
            compareByDescending<RouterResearchResult> { it.official }
                .thenByDescending { it.referenceGuide }
                .thenByDescending { it.forum }
                .thenByDescending { looksLikeDocumentation(it.url, it.title) }
        ).take(18)

        val enriched = ranked.map { candidate ->
            try {
                val pageText = fetchPageText(candidate.url)
                if (pageText.isBlank()) {
                    diagnostics += "Страница без извлекаемого текста: ${candidate.url}"
                    candidate
                } else {
                    diagnostics += "Материал загружен: ${candidate.title} (${pageText.length} знаков)."
                    candidate.copy(content = pageText.take(MAX_PAGE_CHARS))
                }
            } catch (e: Exception) {
                diagnostics += "Не удалось загрузить страницу ${candidate.url}: ${shortError(e)}"
                candidate
            }
        }

        val usable = enriched.filter { it.snippet.isNotBlank() || it.content.isNotBlank() }
        diagnostics += "Итого: кандидатов ${candidates.size}, пригодных материалов ${usable.size}; официальных доменов ${usable.count { it.official }}, практических инструкций nastroisam.ru ${usable.count { it.referenceGuide }}, материалов с форумов ${usable.count { it.forum }}."
        return RouterSearchReport(usable, diagnostics)
    }

    private fun requestText(address: String): String {
        var last: Exception? = null
        repeat(2) { attempt ->
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(address).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT
                    readTimeout = READ_TIMEOUT
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124 Mobile Safari/537.36")
                    setRequestProperty("Accept", "text/html,application/rss+xml,application/xml;q=0.9,*/*;q=0.8")
                    setRequestProperty("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.7,en;q=0.6")
                }
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(1_500_000) }
            } catch (e: Exception) {
                last = e
                if (attempt == 0) TimeUnit.MILLISECONDS.sleep(350)
            } finally {
                connection?.disconnect()
            }
        }
        throw last ?: IllegalStateException("Неизвестная ошибка сети")
    }

    private fun parseBingRss(xml: String): List<RouterResearchResult> {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        val entries = doc.select("item, entry")
        return entries.mapNotNull { item ->
            val title = item.selectFirst("title")?.text()?.trim().orEmpty()
            val linkElement = item.selectFirst("link")
            val link = linkElement?.attr("href")?.takeIf(String::isNotBlank)
                ?: linkElement?.text()?.trim().orEmpty()
            val snippet = (item.selectFirst("description") ?: item.selectFirst("summary") ?: item.selectFirst("content"))?.text()?.trim().orEmpty()
            if (title.isBlank() || link.isBlank()) null else RouterResearchResult(title, link, snippet)
        }
    }

    private fun parseBingHtml(html: String): List<RouterResearchResult> {
        val doc = Jsoup.parse(html)
        return doc.select("li.b_algo").mapNotNull { block ->
            val anchor = block.selectFirst("h2 a") ?: return@mapNotNull null
            val title = anchor.text().trim()
            val link = anchor.absUrl("href").ifBlank { anchor.attr("href") }
            val snippet = block.selectFirst(".b_caption p, p")?.text()?.trim().orEmpty()
            if (title.isBlank() || link.isBlank()) null else RouterResearchResult(title, link, snippet)
        }
    }

    private fun parseDuckDuckGo(html: String): List<RouterResearchResult> {
        val doc = Jsoup.parse(html)
        val blocks = doc.select(".result, .web-result, .results_links")
        return blocks.mapNotNull { block ->
            val anchor = block.selectFirst("a.result__a, a.result-link, a[data-testid=result-title-a]")
                ?: return@mapNotNull null
            val href = anchor.absUrl("href").ifBlank { anchor.attr("href") }
            val title = anchor.text().trim()
            val snippet = block.selectFirst(".result__snippet, .result-snippet, [data-result=snippet]")?.text()?.trim().orEmpty()
            val target = unwrapSearchUrl(href)
            if (title.isBlank() || target.isBlank()) null else RouterResearchResult(title, target, snippet)
        }
    }

    private fun parseDuckDuckGoLite(html: String): List<RouterResearchResult> {
        val doc = Jsoup.parse(html)
        return doc.select("a.result-link, a.result__a").mapNotNull { anchor ->
            val title = anchor.text().trim()
            val href = anchor.absUrl("href").ifBlank { anchor.attr("href") }
            val block = anchor.parent()?.parent()
            val snippet = block?.text().orEmpty().removePrefix(title).trim()
            val target = unwrapSearchUrl(href)
            if (title.isBlank() || target.isBlank()) null else RouterResearchResult(title, target, snippet)
        }
    }

    private fun unwrapSearchUrl(href: String): String = runCatching {
        val uri = java.net.URI(href)
        val query = uri.rawQuery.orEmpty()
        val encoded = query.split("&").firstOrNull {
            it.startsWith("uddg=") || it.startsWith("url=")
        }?.substringAfter("=")
        val unwrapped = if (encoded != null) java.net.URLDecoder.decode(encoded, "UTF-8") else href
        when {
            unwrapped.startsWith("//") -> "https:$unwrapped"
            unwrapped.startsWith("/") -> "https://duckduckgo.com$unwrapped"
            else -> unwrapped
        }
    }.getOrDefault(href)

    private fun fetchPageText(address: String): String {
        val html = requestText(address)
        val doc = Jsoup.parse(html, address)
        doc.select("script,style,noscript,svg,nav,footer,header,form,iframe").remove()
        val title = doc.title().take(250)
        val description = doc.selectFirst("meta[name=description]")?.attr("content").orEmpty()
        val body = doc.body()?.text().orEmpty()
        return listOf("TITLE: $title", "DESCRIPTION: $description", body)
            .filter { it.isNotBlank() }.joinToString("\n").replace(Regex("\\s+"), " ").trim()
    }

    private fun isReferenceGuide(address: String): Boolean {
        val host = runCatching { URL(address).host.lowercase() }.getOrDefault("")
        return referenceGuideDomains.any { host == it || host.endsWith(".$it") }
    }

    private fun isForum(address: String): Boolean {
        val host = runCatching { URL(address).host.lowercase() }.getOrDefault("")
        return forumDomains.any { domain ->
            val normalized = domain.substringBefore("/")
            host == normalized || host.endsWith(".$normalized")
        }
    }

    private fun isOfficial(address: String, hosts: List<String>): Boolean {
        val host = runCatching { URL(address).host.lowercase() }.getOrDefault("")
        return hosts.any { host == it || host.endsWith(".$it") }
    }

    private fun looksLikeDocumentation(url: String, title: String): Boolean {
        val text = "$url $title".lowercase()
        return listOf("support", "download", "manual", "user-guide", "firmware", "documentation", "faq").any { it in text }
    }

    private fun normalizeUrl(value: String): String = value.trim().replace("&amp;", "&")
        .takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()

    private fun shortError(error: Exception): String =
        (error.message ?: error.javaClass.simpleName).replace(Regex("\\s+"), " ").take(180)
}
