package com.foxybook.app.data.api

import com.foxybook.app.core.models.CatalogPresetType
import com.foxybook.app.core.models.OpdsCatalog
import com.foxybook.app.core.network.OkHttpClientProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import java.util.UUID

/**
 * Автообнаружение и проверка произвольного OPDS-каталога по вставленной ссылке.
 *
 * Поддерживает:
 * - ссылки с `https://`, `http://` и без схемы;
 * - прямые OPDS 1.x (Atom XML) и OPDS 2.0 (JSON) фиды;
 * - HTML-страницы с `<link>` на OPDS или типовыми путями (`/opds`, `/catalog.xml` и др.);
 * - автоматический поиск OpenSearch-шаблона (`<link rel="search">`), раздела новинок и жанров;
 * - HTTP Basic Auth (корректно сигнализирует `401`, если сервер требует логин и пароль).
 */
class OpdsDiscoveryService(
    private val probeFn: suspend (url: String, username: String?, password: String?) -> OkHttpClientProvider.ProbeResult
) {
    constructor(networkProvider: OkHttpClientProvider) : this(
        probeFn = { url, user, pass -> networkProvider.probeUrl(url, user, pass) }
    )

    sealed interface DiscoveryResult {
        data class Success(
            val catalog: OpdsCatalog,
            val detectedCapabilities: Capabilities
        ) : DiscoveryResult

        data class AuthRequired(val resolvedUrl: String) : DiscoveryResult
        data class Error(val message: String) : DiscoveryResult
    }

    data class Capabilities(
        val hasNewBooksFeed: Boolean,
        val hasSearch: Boolean,
        val hasGenres: Boolean,
        val isOpds2Json: Boolean
    )

    private val xmlHelper = OpdsParser(
        baseUrlProvider = { "" },
        fetchFn = { "" }
    )
    private val jsonParser = Opds2JsonParser(xmlHelper)

    suspend fun discover(
        rawUrl: String,
        customName: String? = null,
        username: String? = null,
        password: String? = null,
        existingId: String? = null
    ): DiscoveryResult = withContext(Dispatchers.IO) {
        val candidates = buildCandidateUrls(rawUrl)
        if (candidates.isEmpty()) {
            return@withContext DiscoveryResult.Error("Введите корректную ссылку на OPDS-каталог")
        }

        val cleanUser = username?.trim()?.takeIf { it.isNotEmpty() }
        val cleanPass = password?.takeIf { cleanUser != null }

        var lastError: String? = null

        for (candidate in candidates) {
            val probe = try {
                probeFn(candidate, cleanUser, cleanPass)
            } catch (e: Exception) {
                lastError = e.message ?: "Ошибка подключения"
                continue
            }

            if (probe.statusCode == 401) {
                return@withContext DiscoveryResult.AuthRequired(probe.finalUrl)
            }
            if (!probe.isSuccessful) {
                lastError = "HTTP ${probe.statusCode}"
                continue
            }

            // 1. Пробуем разобрать сам ответ как OPDS 1.x XML или OPDS 2.0 JSON
            val direct = tryParseFeed(
                probe = probe,
                customName = customName,
                username = cleanUser,
                password = cleanPass,
                existingId = existingId
            )
            if (direct != null) return@withContext direct

            // 2. Если сервер отдал HTML — ищем ссылку на OPDS внутри <head> или пробуем стандартные пути
            if (looksLikeHtml(probe.body, probe.contentType)) {
                val htmlUrls = extractOpdsLinksFromHtml(probe.body, probe.finalUrl) +
                    commonOpdsPathsFor(probe.finalUrl)
                for (subUrl in htmlUrls.distinct()) {
                    val subProbe = try {
                        probeFn(subUrl, cleanUser, cleanPass)
                    } catch (_: Exception) {
                        continue
                    }
                    if (subProbe.statusCode == 401) {
                        return@withContext DiscoveryResult.AuthRequired(subProbe.finalUrl)
                    }
                    if (!subProbe.isSuccessful) continue

                    val parsed = tryParseFeed(
                        probe = subProbe,
                        customName = customName,
                        username = cleanUser,
                        password = cleanPass,
                        existingId = existingId
                    )
                    if (parsed != null) return@withContext parsed
                }
                lastError = "По этой ссылке найдена веб-страница, но не OPDS-каталог"
            } else {
                lastError = "Ответ сервера не является корректным OPDS-каталогом"
            }
        }

        DiscoveryResult.Error(lastError ?: "Не удалось подключиться к каталогу")
    }

    private suspend fun tryParseFeed(
        probe: OkHttpClientProvider.ProbeResult,
        customName: String?,
        username: String?,
        password: String?,
        existingId: String?
    ): DiscoveryResult.Success? {
        val body = probe.body
        if (body.isBlank()) return null

        val isJson = jsonParser.looksLikeJsonFeed(body, probe.contentType)
        val meta = try {
            if (isJson) {
                jsonParser.parseMetadata(body, probe.finalUrl)
            } else if (looksLikeXmlFeed(body, probe.contentType)) {
                xmlHelper.parseFeedMetadata(body, probe.finalUrl)
            } else {
                return null
            }
        } catch (_: Exception) {
            return null
        }

        val searchTemplate = resolveSearchTemplate(meta.searchLinks, username, password)
            ?: inferFallbackSearchTemplate(probe.finalUrl, meta.navEntries)
        val newBooksUrl = detectNewBooksUrl(meta, probe.finalUrl)
        val genresUrl = detectGenresUrl(meta)

        val fallbackName = probe.finalUrl.toHttpUrlOrNull()?.host ?: "OPDS"
        val resolvedName = customName?.trim()?.takeIf { it.isNotBlank() }
            ?: meta.title?.takeIf { it.isNotBlank() }
            ?: fallbackName

        val catalog = OpdsCatalog(
            id = existingId ?: UUID.randomUUID().toString(),
            name = resolvedName,
            url = probe.finalUrl.trimEnd('/'),
            mirrors = emptyList(),
            presetType = CatalogPresetType.GENERIC_OPDS,
            newBooksUrl = newBooksUrl,
            searchTemplate = searchTemplate,
            genresUrl = genresUrl,
            username = username,
            password = password,
            isBuiltInDefault = false
        )

        return DiscoveryResult.Success(
            catalog = catalog,
            detectedCapabilities = Capabilities(
                hasNewBooksFeed = newBooksUrl.isNotBlank(),
                hasSearch = !searchTemplate.isNullOrBlank(),
                hasGenres = !genresUrl.isNullOrBlank(),
                isOpds2Json = isJson
            )
        )
    }

    private suspend fun resolveSearchTemplate(
        links: List<OpdsParser.SearchLink>,
        username: String?,
        password: String?
    ): String? {
        if (links.isEmpty()) return null

        // 1. Ссылка, где уже есть шаблон поиска ({searchTerms}, {query} или RFC 6570 {?...})
        links.firstOrNull {
            it.href.contains("{searchTerms}") ||
                it.href.contains("{query}") ||
                it.href.contains("{?")
        }?.let { return it.href }

        // 2. Прямая OPDS 2.0 JSON ссылка поиска (не является OpenSearch XML-дескриптором)
        links.firstOrNull {
            it.type.contains("opds+json", ignoreCase = true) ||
                it.type.contains("application/json", ignoreCase = true)
        }?.let { return it.href }

        // 3. OpenSearch descriptor XML
        val descriptor = links.firstOrNull {
            it.type.contains("opensearch", ignoreCase = true) || it.href.endsWith(".xml", ignoreCase = true)
        } ?: links.first()

        return try {
            val probe = probeFn(descriptor.href, username, password)
            if (probe.isSuccessful && probe.body.isNotBlank()) {
                xmlHelper.parseOpenSearchTemplate(probe.body, probe.finalUrl)
            } else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Запасное определение шаблона поиска, если `<link rel="search">` отсутствует
     * или OpenSearch XML возвращает 404 (как у Project Gutenberg: `/catalog/osd-books.xml`).
     */
    private fun inferFallbackSearchTemplate(
        feedUrl: String,
        navEntries: List<OpdsParser.NavEntryMeta>
    ): String? {
        if (feedUrl.contains("search.opds", ignoreCase = true)) {
            val base = feedUrl.substringBefore('?')
            return "$base?query={searchTerms}"
        }
        val searchNav = navEntries.firstOrNull {
            it.url.contains("search.opds", ignoreCase = true)
        }
        if (searchNav != null) {
            val base = searchNav.url.substringBefore('?')
            return "$base?query={searchTerms}"
        }
        val host = feedUrl.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
        if (host.endsWith("gutenberg.org")) {
            return "https://www.gutenberg.org/ebooks/search.opds/?query={searchTerms}"
        }
        return null
    }

    private fun detectNewBooksUrl(meta: OpdsParser.FeedMetadata, rootUrl: String): String {
        meta.sortNewLink?.let { return it }

        meta.navEntries.firstOrNull { it.rel.contains("sort/new", ignoreCase = true) }?.let {
            return it.url
        }

        val keywords = listOf("новинк", "новые поступления", "новые книги", "поступления", "recent", "latest", "new arrivals", "new books", "new")
        for (kw in keywords) {
            meta.navEntries.firstOrNull { it.name.contains(kw, ignoreCase = true) }?.let {
                return it.url
            }
        }

        if (meta.hasBooks) return rootUrl

        val fallbackKeywords = listOf("popular", "популяр", "все книги", "каталог", "all books", "catalog", "publications")
        for (kw in fallbackKeywords) {
            meta.navEntries.firstOrNull { it.name.contains(kw, ignoreCase = true) }?.let {
                return it.url
            }
        }
        return rootUrl
    }

    private fun detectGenresUrl(meta: OpdsParser.FeedMetadata): String? {
        val keywords = listOf("жанр", "категори", "genre", "categor", "subject", "темы", "рубрик")
        for (kw in keywords) {
            meta.navEntries.firstOrNull { it.name.contains(kw, ignoreCase = true) }?.let {
                return it.url
            }
        }
        return null
    }

    internal fun buildCandidateUrls(rawInput: String): List<String> {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return emptyList()
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return if (trimmed.toHttpUrlOrNull() != null) listOf(trimmed) else emptyList()
        }

        // Если пользователь не указал схему (например, 192.168.1.10:8080/opds или example.com/opds):
        // для локальных адресов/портов проверяем и http, и https.
        val isLikelyLocal = trimmed.startsWith("localhost", ignoreCase = true) ||
            Regex("""^\d{1,3}(\.\d{1,3}){3}(:|/|$)""").containsMatchIn(trimmed) ||
            trimmed.contains(':')

        val order = if (isLikelyLocal) listOf("http://$trimmed", "https://$trimmed")
        else listOf("https://$trimmed", "http://$trimmed")
        return order.filter { it.toHttpUrlOrNull() != null }
    }

    private fun looksLikeXmlFeed(body: String, contentType: String): Boolean {
        if (contentType.contains("atom", ignoreCase = true) ||
            contentType.contains("xml", ignoreCase = true)
        ) {
            return body.contains("<feed", ignoreCase = true)
        }
        val head = body.trimStart().take(400).lowercase()
        return head.contains("<feed")
    }

    private fun looksLikeHtml(body: String, contentType: String): Boolean {
        if (contentType.contains("text/html", ignoreCase = true)) return true
        val head = body.trimStart().take(300).lowercase()
        return head.startsWith("<!doctype html") || head.startsWith("<html")
    }

    private fun extractOpdsLinksFromHtml(html: String, baseUrl: String): List<String> {
        return try {
            val doc = Jsoup.parse(html, baseUrl)
            doc.select("link[href]").mapNotNull { el ->
                val rel = el.attr("rel").lowercase()
                val type = el.attr("type").lowercase()
                val href = el.attr("abs:href").ifBlank { el.attr("href") }
                val isOpds = type.contains("opds") ||
                    type.contains("application/atom+xml") ||
                    rel.contains("opds") ||
                    href.contains("/opds", ignoreCase = true)
                if (isOpds && href.isNotBlank()) xmlHelper.resolveUrl(href, baseUrl) else null
            }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun commonOpdsPathsFor(url: String): List<String> {
        val parsed = url.toHttpUrlOrNull() ?: return emptyList()
        val origin = if ((parsed.scheme == "http" && parsed.port == 80) ||
            (parsed.scheme == "https" && parsed.port == 443)
        ) {
            "${parsed.scheme}://${parsed.host}"
        } else {
            "${parsed.scheme}://${parsed.host}:${parsed.port}"
        }
        val base = url.trimEnd('/')
        return listOf(
            "$base/opds",
            "$origin/opds",
            "$origin/opds/",
            "$origin/opds/index.xml",
            "$origin/catalog.xml",
            "$origin/catalog",
            "$origin/feeds/opds"
        )
    }
}
