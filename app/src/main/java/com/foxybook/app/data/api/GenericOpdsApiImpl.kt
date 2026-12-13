package com.foxybook.app.data.api

import android.util.Log
import com.foxybook.app.core.models.Author
import com.foxybook.app.core.models.Book
import com.foxybook.app.core.models.BookCache
import com.foxybook.app.core.models.BookFormat
import com.foxybook.app.core.models.BookGenre
import com.foxybook.app.core.models.BookInfo
import com.foxybook.app.core.models.NewBooksPage
import com.foxybook.app.core.models.OpdsCatalog
import com.foxybook.app.core.models.OpdsNavItem
import com.foxybook.app.core.models.SearchPage
import com.foxybook.app.core.models.Series
import com.foxybook.app.core.network.OkHttpClientProvider
import com.foxybook.app.core.utils.safeLogUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Универсальный движок для любых пользовательских OPDS-каталогов
 * (OPDS 1.x Atom XML и OPDS 2.0 JSON, HTTP и HTTPS, опциональный Basic Auth).
 */
class GenericOpdsApiImpl(
    private val networkClient: OkHttpClientProvider
) : FlibustaApi {

    private companion object {
        const val TAG = "GENERIC_OPDS"
        const val PAGE_LIMIT = 50
        val RE_OPTIONAL_PARAM = Regex("""[&?][^=&?]+=\{[^}]+\?\}""")
        val RE_OPTIONAL_PLACEHOLDER = Regex("""\{[^}]+\?\}""")
        val RE_RFC6570_QUERY = Regex("""\{\?([^}]+)\}""")
        val RE_META_REFRESH = Regex(
            """<meta[^>]*http-equiv\s*=\s*["']?refresh["']?[^>]*content\s*=\s*["'][^"']*url\s*=\s*([^"'\s>]+)""",
            RegexOption.IGNORE_CASE
        )
        val SEARCH_PARAM_CANDIDATES = listOf("query", "q", "searchTerms", "term", "search", "keyword")
    }

    private val cachedBooksById = ConcurrentHashMap<Int, Book>()
    @Volatile
    private var cachedRootNav: Pair<String, List<OpdsNavItem>>? = null

    private fun currentCatalog(): OpdsCatalog? = networkClient.activeCatalog

    private fun parserFor(baseUrl: String): OpdsParser = OpdsParser(
        baseUrlProvider = { baseUrl },
        fetchFn = { url -> networkClient.fetchWithMirrorRetry(url, networkClient.client) }
    )

    private fun cacheBooks(books: List<Book>) {
        books.forEach { book ->
            cachedBooksById[book.id] = book
            BookCache.put(book)
        }
        if (cachedBooksById.size > 500) {
            val keys = cachedBooksById.keys.take(200)
            keys.forEach { cachedBooksById.remove(it) }
        }
    }

    private suspend fun fetchFeedPage(url: String, catalog: OpdsCatalog, limit: Int): OpdsParser.GenericFeedPage {
        val raw = networkClient.fetchWithMirrorRetry(url, networkClient.client)
        val helper = parserFor(catalog.url.trimEnd('/'))
        val jsonParser = Opds2JsonParser(helper)
        val page = if (jsonParser.looksLikeJsonFeed(raw)) {
            jsonParser.parsePage(raw, url, catalog.id, limit)
        } else {
            helper.parseGenericPage(raw, url, catalog.id, limit)
        }
        cacheBooks(page.books)
        return page
    }

    private suspend fun getRootNavItems(catalog: OpdsCatalog): List<OpdsNavItem> {
        val rootUrl = catalog.url.trimEnd('/')
        cachedRootNav?.let { (cachedUrl, items) ->
            if (cachedUrl == rootUrl && items.isNotEmpty()) return items
        }
        return runCatching {
            val page = fetchFeedPage(catalog.url, catalog, PAGE_LIMIT)
            if (page.navEntries.isNotEmpty()) {
                cachedRootNav = rootUrl to page.navEntries
            }
            page.navEntries
        }.getOrDefault(emptyList())
    }

    override suspend fun getNewBooks(limit: Int): List<Book> =
        getNewBooksFirstPage().books.take(limit)

    override suspend fun getNewBooksFirstPage(): NewBooksPage = withContext(Dispatchers.IO) {
        val catalog = currentCatalog() ?: return@withContext NewBooksPage(emptyList(), null)
        val targetUrl = catalog.newBooksUrl?.takeIf { it.isNotBlank() } ?: catalog.url
        Log.d(TAG, "getNewBooksFirstPage | ${catalog.name} -> ${safeLogUrl(targetUrl)}")

        val page = fetchFeedPage(targetUrl, catalog, PAGE_LIMIT)
        val rootNav = if (page.navEntries.isNotEmpty()) {
            page.navEntries
        } else {
            getRootNavItems(catalog)
        }

        if (page.books.isNotEmpty()) {
            return@withContext NewBooksPage(
                books = page.books,
                nextPageUrl = page.nextUrl,
                navEntries = rootNav
            )
        }

        // Если корневой/новый фид содержит только папки без книг — пробуем углубиться
        // до 2 уровней (до 3 папок на уровень), чтобы сразу показать книги пользователю.
        val resolvedNested = findFirstFeedWithBooks(page.navEntries, catalog, maxDepth = 2)
        if (resolvedNested != null) {
            return@withContext NewBooksPage(
                books = resolvedNested.books,
                nextPageUrl = resolvedNested.nextUrl,
                navEntries = rootNav
            )
        }

        NewBooksPage(
            books = page.books,
            nextPageUrl = page.nextUrl,
            navEntries = rootNav
        )
    }

    private suspend fun findFirstFeedWithBooks(
        navEntries: List<OpdsNavItem>,
        catalog: OpdsCatalog,
        maxDepth: Int
    ): OpdsParser.GenericFeedPage? {
        if (maxDepth <= 0 || navEntries.isEmpty()) return null
        val candidates = navEntries.filter { nav ->
            !nav.title.contains("поиск", ignoreCase = true) &&
                !nav.title.contains("search", ignoreCase = true)
        }.take(3)

        for (nav in candidates) {
            val nested = runCatching { fetchFeedPage(nav.url, catalog, PAGE_LIMIT) }.getOrNull() ?: continue
            if (nested.books.isNotEmpty()) return nested
            if (maxDepth > 1 && nested.navEntries.isNotEmpty()) {
                val deeper = findFirstFeedWithBooks(nested.navEntries, catalog, maxDepth - 1)
                if (deeper != null) return deeper
            }
        }
        return null
    }

    override suspend fun getNewBooksNextPage(url: String): NewBooksPage = withContext(Dispatchers.IO) {
        val catalog = currentCatalog() ?: return@withContext NewBooksPage(emptyList(), null)
        Log.d(TAG, "getNewBooksNextPage | ${safeLogUrl(url)}")
        val page = fetchFeedPage(url, catalog, PAGE_LIMIT)
        NewBooksPage(
            books = page.books,
            nextPageUrl = page.nextUrl,
            navEntries = page.navEntries
        )
    }

    override suspend fun browseCatalogFeed(url: String): NewBooksPage = withContext(Dispatchers.IO) {
        val catalog = currentCatalog() ?: return@withContext NewBooksPage(emptyList(), null)
        Log.d(TAG, "browseCatalogFeed | ${safeLogUrl(url)}")
        val page = fetchFeedPage(url, catalog, PAGE_LIMIT)
        NewBooksPage(
            books = page.books,
            nextPageUrl = page.nextUrl,
            navEntries = page.navEntries
        )
    }

    override suspend fun searchBooks(query: String, limit: Int): SearchPage<Book> =
        withContext(Dispatchers.IO) {
            val catalog = currentCatalog() ?: return@withContext SearchPage(emptyList(), null)
            val template = catalog.searchTemplate?.takeIf { it.isNotBlank() }
                ?: inferSearchTemplate(catalog)
                ?: return@withContext SearchPage(emptyList(), null)

            val url = buildSearchUrl(template, query)
            Log.d(TAG, "searchBooks | ${safeLogUrl(url)}")
            val page = fetchFeedPage(url, catalog, limit.coerceAtLeast(PAGE_LIMIT))
            SearchPage(page.books, page.nextUrl)
        }

    internal fun inferSearchTemplate(catalog: OpdsCatalog): String? {
        val urls = listOfNotNull(catalog.newBooksUrl, catalog.url)
        urls.firstOrNull { it.contains("search.opds", ignoreCase = true) }?.let { match ->
            return "${match.substringBefore('?')}?query={searchTerms}"
        }
        if (urls.any { it.contains("gutenberg.org", ignoreCase = true) }) {
            return "https://www.gutenberg.org/ebooks/search.opds/?query={searchTerms}"
        }
        return null
    }

    override suspend fun searchBooksNextPage(url: String, limit: Int): SearchPage<Book> =
        withContext(Dispatchers.IO) {
            val catalog = currentCatalog() ?: return@withContext SearchPage(emptyList(), null)
            val page = fetchFeedPage(url, catalog, limit.coerceAtLeast(PAGE_LIMIT))
            SearchPage(page.books, page.nextUrl)
        }

    internal fun buildSearchUrl(template: String, query: String): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        var url = if (template.contains("{searchTerms}")) {
            template.replace("{searchTerms}", encoded)
        } else if (template.contains("{query}")) {
            template.replace("{query}", encoded)
        } else if (RE_RFC6570_QUERY.containsMatchIn(template)) {
            RE_RFC6570_QUERY.replace(template) { match ->
                val params = match.groupValues[1].split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val key = SEARCH_PARAM_CANDIDATES.firstOrNull { candidate ->
                    params.any { it.equals(candidate, ignoreCase = true) }
                } ?: params.firstOrNull() ?: "query"
                "?$key=$encoded"
            }
        } else {
            val sep = if (template.contains('?')) '&' else '?'
            "${template}${sep}q=$encoded"
        }
        url = url.replace(RE_OPTIONAL_PARAM, "")
        url = url.replace(RE_OPTIONAL_PLACEHOLDER, "")
        return url
    }

    override suspend fun searchByAuthor(query: String, limit: Int): SearchPage<Author> =
        SearchPage(emptyList(), null)

    override suspend fun searchByAuthorNextPage(url: String, limit: Int): SearchPage<Author> =
        SearchPage(emptyList(), null)

    override suspend fun getAuthorBooks(authorId: String, limit: Int): List<Book> = emptyList()

    override suspend fun searchByGenre(query: String, limit: Int): SearchPage<Book> =
        withContext(Dispatchers.IO) {
            val catalog = currentCatalog() ?: return@withContext SearchPage(emptyList(), null)
            val genresUrl = catalog.genresUrl?.takeIf { it.isNotBlank() }
                ?: return@withContext SearchPage(emptyList(), null)

            val genresPage = fetchFeedPage(genresUrl, catalog, PAGE_LIMIT)
            val q = query.trim().lowercase()
            val matched = genresPage.navEntries.firstOrNull { it.title.equals(query.trim(), ignoreCase = true) }
                ?: genresPage.navEntries.firstOrNull { it.title.lowercase().contains(q) }
                ?: return@withContext SearchPage(emptyList(), null)

            val booksPage = fetchFeedPage(matched.url, catalog, limit.coerceAtLeast(PAGE_LIMIT))
            if (booksPage.books.isNotEmpty()) {
                return@withContext SearchPage(booksPage.books, booksPage.nextUrl)
            }
            // Некоторые каталоги делят жанры на поджанры — берём первый непустой поджанр
            val sub = booksPage.navEntries.firstOrNull() ?: return@withContext SearchPage(emptyList(), null)
            val subBooks = fetchFeedPage(sub.url, catalog, limit.coerceAtLeast(PAGE_LIMIT))
            SearchPage(subBooks.books, subBooks.nextUrl)
        }

    override suspend fun searchByGenreNextPage(url: String, limit: Int): SearchPage<Book> =
        searchBooksNextPage(url, limit)

    override suspend fun searchBySeries(query: String, limit: Int): SearchPage<Series> =
        SearchPage(emptyList(), null)

    override suspend fun searchBySeriesNextPage(url: String, limit: Int): SearchPage<Series> =
        SearchPage(emptyList(), null)

    override suspend fun getSeriesBooks(seriesId: String, authorId: String?, limit: Int): List<Book> =
        emptyList()

    /**
     * Для двухшаговых OPDS-каталогов (как Project Gutenberg), где список книг
     * содержит только ссылку на под-фид книги (`/ebooks/1342.opds`) без прямых
     * ссылок на скачивание, подгружает полную карточку книги и выбирает лучшее издание.
     */
    private suspend fun hydrateBookFromDetails(book: Book, catalog: OpdsCatalog): Book {
        if (book.downloadLinks.isNotEmpty() || book.detailsUrl.isBlank()) return book
        val detailsPage = try {
            fetchFeedPage(book.detailsUrl, catalog, PAGE_LIMIT)
        } catch (e: Exception) {
            Log.w(TAG, "hydrateBookFromDetails failed for ${safeLogUrl(book.detailsUrl)}: ${e.message}")
            return book
        }
        val editions = detailsPage.books.filter { it.downloadLinks.isNotEmpty() }
        if (editions.isEmpty()) return book

        val best = editions.maxByOrNull { edition ->
            var score = edition.downloadLinks.size * 10
            if (edition.coverUrl.startsWith("http", ignoreCase = true)) score += 20
            if (edition.description.contains("has images", ignoreCase = true)) score += 15
            if (edition.downloadLinks.values.none { it.contains("noimages", ignoreCase = true) }) score += 5
            if (edition.description.length > 80) score += 5
            score
        } ?: editions.first()

        // Собираем все форматы из всех изданий книги, отдавая приоритет лучшему изданию
        val mergedLinks = linkedMapOf<String, String>()
        mergedLinks.putAll(best.downloadLinks)
        editions.forEach { edition ->
            edition.downloadLinks.forEach { (ext, url) ->
                mergedLinks.putIfAbsent(ext, url)
            }
        }
        val mergedFormats = mergedLinks.keys.toList()

        val merged = book.copy(
            title = book.title.ifBlank { best.title },
            author = if (book.author == "Unknown Author" || book.author.isBlank()) best.author else book.author,
            description = best.description.ifBlank { book.description },
            genres = best.genres.ifEmpty { book.genres },
            coverUrl = best.coverUrl.ifBlank { book.coverUrl },
            formats = mergedFormats.ifEmpty { book.formats },
            downloadLinks = mergedLinks
        )
        cachedBooksById[merged.id] = merged
        BookCache.put(merged)
        return merged
    }

    override suspend fun getBookInfo(id: Int): BookInfo? = withContext(Dispatchers.IO) {
        val rawBook = BookCache.get(id) ?: cachedBooksById[id] ?: return@withContext null
        val catalog = currentCatalog()
        val book = if (catalog != null && rawBook.downloadLinks.isEmpty() && rawBook.detailsUrl.isNotBlank()) {
            hydrateBookFromDetails(rawBook, catalog)
        } else {
            rawBook
        }
        BookInfo(
            id = book.id,
            title = book.title,
            author = book.author,
            description = book.description,
            genres = book.genres.map { BookGenre(id = it, title = it) },
            coverUrl = book.coverUrl,
            availableFormats = book.formats,
            downloadLinks = book.downloadLinks
        )
    }

    override fun getDownloadUrl(id: String, format: BookFormat): String {
        val bookId = id.toIntOrNull() ?: return ""
        val book = BookCache.get(bookId) ?: cachedBooksById[bookId] ?: return ""
        return book.downloadLinks[format.extension].orEmpty()
    }

    override suspend fun downloadBook(
        id: String,
        format: BookFormat,
        onProgress: (Float) -> Unit
    ): ResponseBody? = withContext(Dispatchers.IO) {
        val bookId = id.toIntOrNull()
        val catalog = currentCatalog()
        if (bookId != null && catalog != null) {
            val rawBook = BookCache.get(bookId) ?: cachedBooksById[bookId]
            if (rawBook != null && rawBook.downloadLinks.isEmpty() && rawBook.detailsUrl.isNotBlank()) {
                hydrateBookFromDetails(rawBook, catalog)
            }
        }
        val url = getDownloadUrl(id, format)
        if (url.isBlank()) {
            throw IOException("Эта книга недоступна для прямого скачивания в формате ${format.extension.uppercase()} (возможно, она доступна только по подписке или с DRM)")
        }
        Log.d(TAG, "downloadBook | ${safeLogUrl(url)}")
        var currentUrl = url
        for (redirects in 0..2) {
            val response = networkClient.fetchResponse(
                url = currentUrl,
                client = networkClient.downloadClient,
                maxRetries = 2
            )
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            val isHtml = contentType.startsWith("text/html") || contentType.startsWith("application/xhtml")
            if (!isHtml) {
                return@withContext response.body
            }
            val html = response.body?.string().orEmpty()
            val finalUrl = response.request.url.toString()
            response.close()

            val refreshUrl = if (redirects < 2) extractMetaRefreshUrl(html, finalUrl) else null
            if (refreshUrl != null) {
                Log.d(TAG, "downloadBook | following meta-refresh -> ${safeLogUrl(refreshUrl)}")
                currentUrl = refreshUrl
                continue
            }
            break
        }
        throw IOException("Сервер вернул веб-страницу вместо файла ${format.extension.uppercase()}")
    }

    internal fun extractMetaRefreshUrl(html: String, baseUrl: String): String? {
        val raw = RE_META_REFRESH.find(html)?.groupValues?.get(1)
            ?.trim()
            ?.trim('"', '\'')
            ?.replace("&amp;", "&")
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return parserFor(baseUrl).resolveUrl(raw, baseUrl).takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }
    }
}
