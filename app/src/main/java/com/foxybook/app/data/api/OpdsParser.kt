package com.foxybook.app.data.api

import com.foxybook.app.core.models.Author
import com.foxybook.app.core.models.Book
import com.foxybook.app.core.models.OpdsNavItem
import com.foxybook.app.core.models.Series
import com.foxybook.app.core.utils.XmlUtils
import org.xmlpull.v1.XmlPullParser
import java.net.URI

/**
 * Общий разбор OPDS/Atom для всех каталогов (Flibusta, CoolLib, Fantasy-worlds).
 *
 * Каждая страница разбирается ровно один раз: [parseFeedPage] за один проход
 * отдаёт и элементы, и ссылку на следующую страницу. Раньше страница сначала
 * целиком разбиралась на книги, а потом ещё раз целиком — ради одного
 * `<link rel="next">`.
 *
 * Thread-safe: методы не хранят состояние, только разбирают вход.
 */
class OpdsParser(
    private val baseUrlProvider: () -> String,
    private val fetchFn: suspend (String) -> String
) {

    private companion object {
        /**
         * Паттерны живут в companion, а не создаются в циле: `Regex("...")`
         * компилирует новый Pattern на каждый вызов, и в исходном коде это
         * давало сотни компиляций на одну страницу фида.
         */
        val RE_BOOK_PATH = Regex("""/b/(\d+)""")
        val RE_LIB_PATH = Regex("""/lib/id(\d+)""")
        val RE_BOOKS_TAG = Regex("""books:(\d+)$""")
        val RE_TAG_BOOK = Regex("""tag:book:(\d+)$""")
        val RE_AUTHOR_PATH = Regex("""/author/(\d+)""")
        val RE_FW_AUTHOR_PATH = Regex("""/opds/author/id(\d+)""")
        val RE_AUTHOR_URI = Regex("""/a/(\d+)""")
        val RE_AUTHOR_URI_ALT = Regex("""/author/id(\d+)""")
        val RE_TAG_AUTHOR = Regex("""tag:author:(\d+)""")
        val RE_TAG_SEQUENCE = Regex("""tag:sequence:(\d+)""")
        val RE_TAG_AUTHOR_SEQUENCE = Regex("""tag:author:(\d+):sequence:(\d+)""")
        val RE_SEQUENCE_PATH = Regex("""/sequence/(\d+)""")
        val RE_SEQUENCE_BOOKS = Regex("""/opds/sequencebooks/(\d+)""")
        val RE_FW_SEQUENCE = Regex("""/opds/series/id(\d+)""")
        val RE_ALL_DIGITS = Regex("""(\d+)""")
        val RE_HTML_TAG = Regex("""<[^>]+>""")
        val RE_WHITESPACE = Regex("""\s+""")
        val RE_PUNCTUATION = Regex("""[.,!?;:'\"«»()\[\]{}–—]""")
        val RE_YEAR_PREFIX = Regex("""^[Гг]од издани[яе].*$""")
        val RE_BOOK_SLASH = Regex("""/book/(\d+)""")
        val RE_EBOOKS_OPDS = Regex("""/(?:ebooks|ebook|books|book)/(\d+)\.(?:opds|xml|atom)(?:\?.*)?$""", RegexOption.IGNORE_CASE)
        val RE_TRAILING_ID = Regex("""[:/](\d{3,})$""")

        val KNOWN_FORMATS = listOf("epub", "fb2", "mobi", "txt", "pdf")
    }

    private val resolvedBaseUrl: String get() = baseUrlProvider().trimEnd('/')
    fun getBaseUrl(): String = resolvedBaseUrl

    /** Каталоги отдают относительные href — приводим их к абсолютным. */
    fun absolute(href: String): String =
        if (href.startsWith("http://") || href.startsWith("https://")) href else "$resolvedBaseUrl$href"

    /**
     * Разрешает [href] с учётом адреса текущего фида [feedUrl] (по RFC 3986):
     * поддерживает полные URL, root-relative `/opds/...` и path-relative `page/2`.
     */
    fun resolveUrl(href: String, feedUrl: String? = null): String {
        val trimmed = href.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("data:", ignoreCase = true)) return trimmed
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (!feedUrl.isNullOrBlank()) {
            try {
                // OpenSearch-шаблоны содержат {searchTerms}, а URI.resolve отвергает фигурные скобки
                val safeHref = trimmed.replace("{", "__LCURL__").replace("}", "__RCURL__")
                val resolved = URI(feedUrl).resolve(safeHref).toString()
                    .replace("__LCURL__", "{")
                    .replace("__RCURL__", "}")
                if (resolved.startsWith("http://") || resolved.startsWith("https://")) {
                    return resolved
                }
            } catch (_: Exception) {
                // Фоллбек на склейку с origin ниже
            }
            if (trimmed.startsWith("/")) {
                val origin = runCatching {
                    val u = URI(feedUrl)
                    if (u.port > 0) "${u.scheme}://${u.host}:${u.port}" else "${u.scheme}://${u.host}"
                }.getOrNull()
                if (!origin.isNullOrBlank()) return "$origin$trimmed"
            }
        }
        if (trimmed.startsWith("/")) return "$resolvedBaseUrl$trimmed"
        return "$resolvedBaseUrl/$trimmed"
    }

    /** Страница фида: элементы + ссылка на следующую страницу. */
    data class FeedPage<T>(val items: List<T>, val nextUrl: String?)

    /** Навигационная запись (жанр, буква алфавитного индекса). */
    data class GenreNavEntry(val name: String, val url: String)

    data class SearchLink(val href: String, val type: String)

    data class NavEntryMeta(val name: String, val url: String, val rel: String)

    data class FeedMetadata(
        val title: String?,
        val searchLinks: List<SearchLink>,
        val sortNewLink: String?,
        val navEntries: List<NavEntryMeta>,
        val hasBooks: Boolean
    )

    data class GenericFeedPage(
        val books: List<Book>,
        val navEntries: List<OpdsNavItem>,
        val nextUrl: String?
    )

    private data class SequenceIds(val id: String, val authorId: String?)

    // ═══════════════════════════════════════════════════════════════
    //  Один общий проход по фиду
    // ═══════════════════════════════════════════════════════════════

    /**
     * Разбирает страницу Atom/OPDS за один проход.
     *
     * Порядок элементов внутри `<entry>` у каталогов произвольный, поэтому всё
     * собирается в «сырые» поля и материализуется на закрытии `</entry>`.
     *
     * id книги берётся из ссылок (`/b/N`, `/lib/idN`) раньше, чем из `<id>`:
     * у флибусты `<id>` — это md5-хеш, и вытаскивание из него «цифр» давало
     * неверный номер книги.
     */
    fun parseFeedPage(
        xml: String,
        limit: Int = Int.MAX_VALUE,
        books: MutableList<Book> = mutableListOf(),
        authorIds: MutableList<String> = mutableListOf(),
        authors: MutableList<Author> = mutableListOf(),
        series: MutableList<Series> = mutableListOf(),
        navEntries: MutableList<GenreNavEntry> = mutableListOf(),
        bookAuthors: MutableList<Pair<String, String>> = mutableListOf(),
        feedUrl: String? = null,
        catalogId: String = "",
        allowGenericIds: Boolean = false
    ): String? {
        val parser = XmlUtils.createParser(xml)
        var eventType = parser.eventType
        var nextUrl: String? = null

        var inEntry = false
        var title: String? = null
        var entryId: String? = null
        var idFromEntryTag: Int? = null
        var idFromLink: Int? = null
        var hasBookId = false
        var description = ""
        var coverUrl: String? = null
        var itemCount = 0
        var authorIdValue: String? = null
        val authorNames = mutableListOf<String>()
        val genres = mutableListOf<String>()
        val formats = mutableListOf<String>()
        val downloadLinks = linkedMapOf<String, String>()
        val downloadLinkPriority = mutableMapOf<String, Int>()
        val bookSeries = linkedMapOf<String, Series>()
        var navHref: String? = null
        var detailsHref: String? = null
        val entryAuthorPairs = mutableListOf<Pair<String, String>>()
        var pendingAuthorName: String? = null

        fun resetEntry() {
            inEntry = true
            title = null
            entryId = null
            idFromEntryTag = null
            idFromLink = null
            hasBookId = false
            description = ""
            coverUrl = null
            itemCount = 0
            authorIdValue = null
            authorNames.clear()
            genres.clear()
            formats.clear()
            downloadLinks.clear()
            downloadLinkPriority.clear()
            bookSeries.clear()
            navHref = null
            detailsHref = null
            entryAuthorPairs.clear()
            pendingAuthorName = null
        }

        fun addFormat(raw: String) {
            val ext = raw.trim().trimEnd('/').substringAfterLast('/').lowercase()
            if (ext in KNOWN_FORMATS && ext !in formats) formats.add(ext)
        }

        fun addAcquisitionLink(href: String, mimeType: String?, rel: String) {
            val ext = detectBookFormat(href, mimeType) ?: return
            if (ext !in formats) formats.add(ext)
            val resolved = resolveUrl(href, feedUrl)
            val priority = when {
                rel.contains("open-access") -> 3
                rel == "http://opds-spec.org/acquisition" -> 2
                else -> 1
            }
            val currentPriority = downloadLinkPriority[ext] ?: 0
            if (priority >= currentPriority) {
                downloadLinks[ext] = resolved
                downloadLinkPriority[ext] = priority
            }
        }

        fun addBookSeries(seriesId: String, href: String, linkTitle: String?) {
            if (bookSeries.containsKey(seriesId)) return
            val rawTitle = (linkTitle ?: "").ifBlank { "" }
            val cleanTitle = rawTitle
                .replace(Regex("""^Все книги серии[ :]+"""), "")
                .trim(' ', '"', '«', '»', '“', '”')
            bookSeries[seriesId] = Series(
                seriesId = seriesId,
                seriesTitle = cleanTitle,
                seriesUrl = resolveUrl(href, feedUrl),
            )
        }

        while (eventType != XmlPullParser.END_DOCUMENT) {
            val name = parser.name
            if (eventType == XmlPullParser.START_TAG) {
                when (name) {
                    "link" -> {
                        val rel = parser.getAttributeValue(null, "rel").orEmpty()
                        val type = parser.getAttributeValue(null, "type")
                        val href = parser.getAttributeValue(null, "href")
                        if (href != null) {
                            when {
                                rel == "next" -> {
                                    if (nextUrl == null) nextUrl = resolveUrl(href, feedUrl)
                                }

                                !inEntry -> Unit

                                rel == "http://opds-spec.org/image" ||
                                    rel == "http://opds-spec.org/image/thumbnail" -> {
                                    if (coverUrl == null) coverUrl = resolveUrl(href, feedUrl)
                                }

                                rel == "http://opds-spec.org/acquisition/open-access" -> {
                                    addFormat(href)
                                    addAcquisitionLink(href, type, rel)
                                }

                                rel.startsWith("http://opds-spec.org/acquisition") -> {
                                    addAcquisitionLink(href, type, rel)
                                }

                                rel == "related" -> {
                                    RE_SEQUENCE_BOOKS.find(href)?.let {
                                        addBookSeries(it.groupValues[1], href, parser.getAttributeValue(null, "title"))
                                    }
                                    if (bookSeries.isEmpty()) {
                                        RE_FW_SEQUENCE.find(href)?.let {
                                            addBookSeries(it.groupValues[1], href, parser.getAttributeValue(null, "title"))
                                        }
                                    }
                                    if (authorIdValue == null) {
                                        authorIdValue = RE_FW_AUTHOR_PATH.find(href)?.groupValues?.get(1)
                                            ?: RE_AUTHOR_PATH.find(href)?.groupValues?.get(1)
                                    }
                                }

                                else -> {
                                    // id книги надёжнее брать из ссылок, а не из <id>
                                    val bookId = RE_LIB_PATH.find(href)?.groupValues?.get(1)
                                        ?: RE_BOOK_PATH.find(href)?.groupValues?.get(1)
                                    if (bookId != null) {
                                        hasBookId = true
                                        if (idFromLink == null) idFromLink = bookId.toIntOrNull()
                                    }
                                    if (authorIdValue == null) {
                                        RE_AUTHOR_PATH.find(href)?.let { authorIdValue = it.groupValues[1] }
                                    }
                                    if (rel == "alternate" && detailsHref == null) {
                                        detailsHref = href
                                    }
                                    if (navHref == null && (rel.isEmpty() || rel == "alternate" || rel == "subsection" || rel == "http://opds-spec.org/sort/new")) {
                                        navHref = href
                                    }
                                }
                            }
                        }
                    }

                    "entry" -> resetEntry()

                    "title" -> if (inEntry) title = parser.nextText().trim()

                    "id" -> if (inEntry) {
                        val text = parser.nextText().trim()
                        entryId = text
                        // Только anchored-паттерны: tag:book:1628fc6dcc… не должен
                        // превращаться в id 1628.
                        val parsed = RE_BOOKS_TAG.find(text)?.groupValues?.get(1)?.toIntOrNull()
                            ?: RE_TAG_BOOK.find(text)?.groupValues?.get(1)?.toIntOrNull()
                            ?: RE_LIB_PATH.find(text)?.groupValues?.get(1)?.toIntOrNull()
                            ?: RE_BOOK_PATH.find(text)?.groupValues?.get(1)?.toIntOrNull()
                        if (parsed != null) {
                            idFromEntryTag = parsed
                            hasBookId = true
                        }
                    }

                    "name" -> if (inEntry) {
                        val nameText = parser.nextText().trim()
                        if (nameText.isNotBlank()) {
                            authorNames.add(nameText)
                            pendingAuthorName = nameText
                        }
                    }

                    "uri" -> if (inEntry) {
                        val uri = parser.nextText().trim()
                        val id = RE_AUTHOR_URI.find(uri)?.groupValues?.get(1)
                            ?: RE_AUTHOR_URI_ALT.find(uri)?.groupValues?.get(1)
                        if (id != null) {
                            if (authorIdValue == null) authorIdValue = id
                            // <name> идёт непосредственно перед своим <uri>,
                            // поэтому имя/id связываются попарно
                            pendingAuthorName?.let { name -> entryAuthorPairs.add(name to id) }
                            pendingAuthorName = null
                        }
                    }

                    "category" -> if (inEntry) {
                        val label = parser.getAttributeValue(null, "label")
                            ?: parser.getAttributeValue(null, "term")
                        if (!label.isNullOrBlank()) genres.add(label)
                    }

                    // dc:format приходит в разборе с включёнными namespace как "format"
                    "format" -> if (inEntry) {
                        when (parser.nextText().trim().lowercase()) {
                            "fb2+zip", "fb2.zip", "fb2" -> addFormat("fb2")
                            "epub" -> addFormat("epub")
                            "mobi", "azw3" -> addFormat("mobi")
                            "txt", "text" -> addFormat("txt")
                            "pdf" -> addFormat("pdf")
                        }
                    }

                    "content", "summary" -> if (inEntry) {
                        val raw = readElementText(parser)
                        itemCount = RE_ALL_DIGITS.find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        description = stripHtmlAndTruncate(raw)
                    }
                }
            } else if (eventType == XmlPullParser.END_TAG && name == "entry") {
                inEntry = false
                val entryTitle = title
                val entryIdText = entryId.orEmpty()
                val numericBookId = idFromLink ?: idFromEntryTag
                val resolvedNavHref = navHref?.let { resolveUrl(it, feedUrl) }.orEmpty()
                val isLinkedBookStub = allowGenericIds && downloadLinks.isEmpty() && (
                    RE_EBOOKS_OPDS.containsMatchIn(resolvedNavHref) ||
                        RE_EBOOKS_OPDS.containsMatchIn(entryIdText)
                    )
                val isGenericBook = allowGenericIds && (downloadLinks.isNotEmpty() || isLinkedBookStub)
                val bookId = numericBookId ?: if (isGenericBook && !entryTitle.isNullOrBlank()) {
                    val seed = "$catalogId|${entryIdText.ifBlank { resolvedNavHref.ifBlank { detailsHref ?: entryTitle } }}"
                    stableBookId(seed)
                } else null
                val effectiveHasBook = hasBookId || isGenericBook

                if (bookId != null && effectiveHasBook && !entryTitle.isNullOrBlank() && books.size < limit) {
                    val resolvedCover = coverUrl?.takeUnless { it.startsWith("data:", ignoreCase = true) }.orEmpty()
                    val resolvedAuthor = authorNames.joinToString(", ").ifBlank {
                        if (isLinkedBookStub && description.isNotBlank() && description.length <= 80 && !description.contains('\n')) {
                            description
                        } else {
                            "Unknown Author"
                        }
                    }
                    val resolvedDetailsUrl = detailsHref?.let { resolveUrl(it, feedUrl) }
                        ?: if (isLinkedBookStub) resolvedNavHref else ""
                    books.add(
                        Book(
                            id = bookId,
                            title = entryTitle,
                            author = resolvedAuthor,
                            link = if (numericBookId != null) "/b/$bookId" else (detailsHref ?: resolvedNavHref),
                            sendLink = "/send/$bookId",
                            coverUrl = resolvedCover,
                            genres = genres.toList(),
                            description = if (isLinkedBookStub && resolvedAuthor == description) "" else description,
                            formats = formats.toList(),
                            downloadLinks = downloadLinks.toMap(),
                            detailsUrl = resolvedDetailsUrl,
                            catalogId = catalogId
                        )
                    )
                    for ((name, authorId) in entryAuthorPairs) {
                        if (bookAuthors.size >= limit) break
                        val pair = name to authorId
                        if (!bookAuthors.contains(pair)) bookAuthors.add(pair)
                    }
                }

                // Каталоги, где в <author> нет <uri> (Fantasy-worlds в ленте
                // новинок): id автора известен из rel="related", подставляем его
                // ко всем именам записи.
                val entryAuthorId = authorIdValue
                if (bookId != null && entryAuthorPairs.isEmpty() && entryAuthorId != null) {
                    for (name in authorNames) {
                        if (bookAuthors.size >= limit) break
                        val pair = name to entryAuthorId
                        if (!bookAuthors.contains(pair)) bookAuthors.add(pair)
                    }
                }

                val resolvedAuthorId = authorIdValue
                    ?: RE_TAG_AUTHOR.find(entryIdText)?.groupValues?.get(1)
                    ?: RE_AUTHOR_PATH.find(entryIdText)?.groupValues?.get(1)
                if (resolvedAuthorId != null && authorIds.size < limit && authorIds.none { it == resolvedAuthorId }) {
                    authorIds.add(resolvedAuthorId)
                }

                // Авторская запись: у неё нет id книги, только id автора
                if (bookId == null && resolvedAuthorId != null &&
                    !entryTitle.isNullOrBlank() && authors.size < limit &&
                    authors.none { it.authorId == resolvedAuthorId }
                ) {
                    authors.add(
                        Author(
                            authorId = resolvedAuthorId,
                            name = entryTitle,
                            bookCount = itemCount,
                            portraitUrl = coverUrl.orEmpty(),
                        )
                    )
                }

                // Серия: tag:sequence:ID (глобальный каталог) либо
                // tag:author:A:sequence:S (серия автора)
                val seq = RE_TAG_AUTHOR_SEQUENCE.find(entryIdText)?.let {
                    SequenceIds(it.groupValues[2], it.groupValues[1])
                } ?: RE_TAG_SEQUENCE.find(entryIdText)?.let {
                    SequenceIds(it.groupValues[1], null)
                } ?: RE_SEQUENCE_PATH.find(entryIdText)?.let {
                    SequenceIds(it.groupValues[1], null)
                }
                if (seq != null && !entryTitle.isNullOrBlank() &&
                    series.size < limit && series.none { it.seriesId == seq.id }
                ) {
                    series.add(
                        Series(
                            seriesId = seq.id,
                            seriesTitle = entryTitle.trim(),
                            seriesUrl = "$resolvedBaseUrl/opds/sequencebooks/${seq.id}",
                            bookCount = itemCount,
                            authorId = seq.authorId.orEmpty(),
                        )
                    )
                }

                // Серии из ссылок rel="related" книжной записи
                for ((seriesId, seriesItem) in bookSeries) {
                    if (series.size >= limit) break
                    if (series.none { it.seriesId == seriesId }) series.add(seriesItem)
                }

                // Навигационная запись: ни книги, ни автора, ни серии
                val href = navHref
                if (href != null && bookId == null && resolvedAuthorId == null &&
                    seq == null && !entryTitle.isNullOrBlank() && navEntries.size < limit
                ) {
                    val absoluteHref = resolveUrl(href, feedUrl)
                    if (navEntries.none { it.url == absoluteHref }) {
                        navEntries.add(GenreNavEntry(entryTitle, absoluteHref))
                    }
                }
            }
            eventType = parser.next()
        }
        return nextUrl
    }

    // ═══════════════════════════════════════════════════════════════
    //  Genre / index navigation entries
    // ═══════════════════════════════════════════════════════════════

    /** Навигационный фид: title + href каждой записи (жанры, буквенный индекс). */
    fun parseNavEntries(xml: String): List<GenreNavEntry> {
        val entries = mutableListOf<GenreNavEntry>()
        parseFeedPage(xml, limit = Int.MAX_VALUE, navEntries = entries)
        return entries
    }

    // ═══════════════════════════════════════════════════════════════
    //  Страницы фидов: сеть + разбор одним проходом
    // ═══════════════════════════════════════════════════════════════

    suspend fun fetchBookPage(url: String, limit: Int): FeedPage<Book> {
        val books = mutableListOf<Book>()
        val next = parseFeedPage(fetchXml(url), limit = limit, books = books)
        return FeedPage(books.distinctBy { it.id }, next)
    }

    /**
     * Страница книг вместе с навигационной пагинацией.
     *
     * Fantasy-worlds не отдаёт `rel="next"`, а кладёт следующую страницу
     * отдельной записью: `<id>tag:root:nextpage</id>` с заголовком
     * «Следующая страница: N» и ссылкой на `/opds/last/N/`. Без такой
     * записи пагинация там строилась бы вслепую по смещению.
     */
    suspend fun fetchBookPageWithNav(url: String, limit: Int): FeedPage<Book> {
        val books = mutableListOf<Book>()
        val nav = mutableListOf<GenreNavEntry>()
        val next = parseFeedPage(fetchXml(url), limit = limit, books = books, navEntries = nav)
        val navNext = nav.firstOrNull {
            it.url.contains("/opds/last/") || it.name.startsWith("Следующая страница", ignoreCase = true)
        }?.url
        return FeedPage(books.distinctBy { it.id }, next ?: navNext)
    }

    suspend fun fetchAuthorPage(url: String, limit: Int): FeedPage<Author> {
        val authors = mutableListOf<Author>()
        val next = parseFeedPage(fetchXml(url), limit = limit, authors = authors)
        return FeedPage(authors.distinctBy { it.authorId }, next)
    }

    suspend fun fetchSeriesPage(url: String, limit: Int): FeedPage<Series> {
        val series = mutableListOf<Series>()
        val next = parseFeedPage(fetchXml(url), limit = limit, series = series)
        return FeedPage(series.distinctBy { it.seriesId }, next)
    }

    /**
     * Книги и серии одной страницы за один проход. Нужен поиску по сериям: у
     * флибусты серия лежит в `rel="related"` той же книжной записи, поэтому
     * второй проход по фиду не требуется.
     */
    suspend fun fetchBooksAndSeries(url: String, limit: Int): BooksAndSeries {
        val books = mutableListOf<Book>()
        val series = mutableListOf<Series>()
        val next = parseFeedPage(fetchXml(url), limit = limit, books = books, series = series)
        return BooksAndSeries(
            books = books.distinctBy { it.id },
            series = series.distinctBy { it.seriesId },
            nextUrl = next,
        )
    }

    data class BooksAndSeries(
        val books: List<Book>,
        val series: List<Series>,
        val nextUrl: String?
    )

    /**
     * Авторы книжной выдачи. У каталогов, где поиск по авторам отдаёт книги
     * (Fantasy-worlds), это единственный способ получить настоящие id авторов:
     * id лежит в `<uri>/author/id{N}</uri>` рядом с именем, а не в `<id>` записи.
     */
    data class AuthorCount(val authorId: String, val name: String, val bookCount: Int)

    suspend fun fetchAuthorsFromBooks(url: String, limit: Int): List<AuthorCount> {
        val pairs = mutableListOf<Pair<String, String>>()
        parseFeedPage(fetchXml(url), limit = limit, bookAuthors = pairs)
        val counts = LinkedHashMap<String, AuthorCount>()
        for ((name, authorId) in pairs) {
            val existing = counts[authorId]
            if (existing == null) {
                counts[authorId] = AuthorCount(authorId, name, 1)
            } else {
                counts[authorId] = existing.copy(bookCount = existing.bookCount + 1)
            }
        }
        return counts.values.take(limit)
    }

    suspend fun fetchAuthorIdsPage(url: String, limit: Int): FeedPage<String> {
        val ids = mutableListOf<String>()
        val next = parseFeedPage(fetchXml(url), limit = limit, authorIds = ids)
        return FeedPage(ids, next)
    }

    /** Навигационная страница каталога: жанры, буквенный индекс серий. */
    suspend fun fetchNavPage(url: String): List<GenreNavEntry> = parseNavEntries(fetchXml(url))

    /** Универсальный разбор страницы произвольного OPDS-каталога (книги + папки + nextUrl). */
    fun parseGenericPage(xml: String, feedUrl: String?, catalogId: String, limit: Int): GenericFeedPage {
        val books = mutableListOf<Book>()
        val nav = mutableListOf<GenreNavEntry>()
        val next = parseFeedPage(
            xml = xml,
            limit = limit,
            books = books,
            navEntries = nav,
            feedUrl = feedUrl,
            catalogId = catalogId,
            allowGenericIds = true
        )
        return GenericFeedPage(
            books = books.distinctBy { it.id },
            navEntries = nav.map { OpdsNavItem(it.name, it.url) },
            nextUrl = next
        )
    }

    /** Извлекает метаданные корневого OPDS/Atom фида для автообнаружения. */
    fun parseFeedMetadata(xml: String, feedUrl: String? = null): FeedMetadata {
        val parser = XmlUtils.createParser(xml)
        var eventType = parser.eventType
        var inEntry = false
        var feedTitle: String? = null
        val searchLinks = mutableListOf<SearchLink>()
        var sortNewLink: String? = null
        val navEntries = mutableListOf<NavEntryMeta>()
        var hasBooks = false

        var entryTitle: String? = null
        var entryNavHref: String? = null
        var entryRel = ""
        var entryHasAcquisition = false

        while (eventType != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name
            when (eventType) {
                XmlPullParser.START_TAG -> when (tag) {
                    "entry" -> {
                        inEntry = true
                        entryTitle = null
                        entryNavHref = null
                        entryRel = ""
                        entryHasAcquisition = false
                    }
                    "title" -> {
                        val text = readElementText(parser).trim()
                        if (inEntry) entryTitle = text
                        else if (feedTitle == null && text.isNotBlank()) feedTitle = text
                    }
                    "link" -> {
                        val rel = parser.getAttributeValue(null, "rel").orEmpty()
                        val type = parser.getAttributeValue(null, "type").orEmpty()
                        val href = parser.getAttributeValue(null, "href").orEmpty()
                        if (href.isNotBlank()) {
                            val resolved = resolveUrl(href, feedUrl)
                            if (!inEntry) {
                                when {
                                    rel == "search" -> searchLinks.add(SearchLink(resolved, type))
                                    rel == "http://opds-spec.org/sort/new" && sortNewLink == null -> sortNewLink = resolved
                                }
                            } else {
                                if (rel.startsWith("http://opds-spec.org/acquisition")) {
                                    entryHasAcquisition = true
                                    hasBooks = true
                                } else if (rel == "http://opds-spec.org/sort/new") {
                                    entryNavHref = resolved
                                    entryRel = rel
                                } else if (entryNavHref == null &&
                                    rel !in listOf("search", "start", "up", "next", "self") &&
                                    !rel.startsWith("http://opds-spec.org/image")
                                ) {
                                    entryNavHref = resolved
                                    entryRel = rel
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> if (tag == "entry") {
                    inEntry = false
                    val t = entryTitle
                    val h = entryNavHref
                    if (!entryHasAcquisition && !t.isNullOrBlank() && !h.isNullOrBlank()) {
                        if (RE_EBOOKS_OPDS.containsMatchIn(h)) {
                            hasBooks = true
                        } else {
                            navEntries.add(NavEntryMeta(t, h, entryRel))
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return FeedMetadata(
            title = feedTitle,
            searchLinks = searchLinks,
            sortNewLink = sortNewLink,
            navEntries = navEntries,
            hasBooks = hasBooks
        )
    }

    /** Извлекает template поиска из OpenSearch XML (`<Url template="..."/>`). */
    fun parseOpenSearchTemplate(xml: String, openSearchUrl: String? = null): String? {
        val parser = XmlUtils.createParser(xml)
        var eventType = parser.eventType
        var fallbackTemplate: String? = null
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG && parser.name == "Url") {
                val template = parser.getAttributeValue(null, "template")
                val type = parser.getAttributeValue(null, "type").orEmpty().lowercase()
                if (!template.isNullOrBlank()) {
                    val resolved = resolveUrl(template, openSearchUrl)
                    if (type.contains("atom") || type.contains("opds")) {
                        return resolved
                    }
                    if (fallbackTemplate == null) fallbackTemplate = resolved
                }
            }
            eventType = parser.next()
        }
        return fallbackTemplate
    }

    fun detectBookFormat(href: String, mimeType: String?): String? {
        val mime = mimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        when {
            mime.contains("epub") -> return "epub"
            mime.contains("fictionbook") || mime.contains("fb2") -> return "fb2"
            mime.contains("mobipocket") || mime.contains("amazon.ebook") -> return "mobi"
            mime == "application/pdf" -> return "pdf"
            mime == "text/plain" -> return "txt"
        }

        val cleanPath = href.substringBefore('?').substringBefore('#').trim().trimEnd('/').lowercase()
        return when {
            cleanPath.endsWith(".fb2.zip") || cleanPath.endsWith(".fb2") || cleanPath.endsWith("/fb2") -> "fb2"
            cleanPath.endsWith(".epub") || cleanPath.endsWith("/epub") -> "epub"
            cleanPath.endsWith(".mobi") || cleanPath.endsWith(".azw3") || cleanPath.endsWith("/mobi") -> "mobi"
            cleanPath.endsWith(".pdf") || cleanPath.endsWith("/pdf") -> "pdf"
            cleanPath.endsWith(".txt") || cleanPath.endsWith("/txt") -> "txt"
            else -> {
                val segments = cleanPath.split('/')
                segments.lastOrNull { it in KNOWN_FORMATS }
            }
        }
    }

    fun stableBookId(seed: String): Int {
        val hash = seed.hashCode() and 0x7fffffff
        return if (hash == 0) 1 else hash
    }

    /**
     * Безопасно читает текст XML-элемента, включая вложенные XHTML-теги
     * (`<content type="xhtml"><div><p>...</p></div></content>`), на которых
     * `XmlPullParser.nextText()` бросает `XmlPullParserException`.
     */
    private fun readElementText(parser: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    depth++
                    val tag = parser.name
                    if (tag == "p" || tag == "br" || tag == "div" || tag == "li") {
                        if (sb.isNotEmpty() && sb.last() != '\n' && sb.last() != ' ') {
                            sb.append(' ')
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    depth--
                    if (depth > 0) {
                        val tag = parser.name
                        if (tag == "p" || tag == "div" || tag == "li") {
                            if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                        }
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    parser.text?.let { sb.append(it) }
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        return sb.toString()
    }

    fun parseNextLink(xml: String): String? {
        val parser = XmlUtils.createParser(xml)
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG && parser.name == "link") {
                if (parser.getAttributeValue(null, "rel") == "next") {
                    val href = parser.getAttributeValue(null, "href")
                    if (href != null) return absolute(href)
                }
            }
            eventType = parser.next()
        }
        return null
    }

    // ═══════════════════════════════════════════════════════════════
    //  Network helpers
    // ═══════════════════════════════════════════════════════════════

    suspend fun fetchHtml(url: String): String = fetchFn(url)

    suspend fun fetchXml(url: String): String = fetchFn(url)

    // ═══════════════════════════════════════════════════════════════
    //  Text helpers
    // ═══════════════════════════════════════════════════════════════

    fun stripHtmlAndTruncate(html: String): String {
        if (html.isBlank()) return ""
        var clean = decodeXml(html)
            .replace(RE_HTML_TAG, " ")
            .replace(RE_WHITESPACE, " ")
            .trim()
            .replace(RE_YEAR_PREFIX, "")
            .trim()
        if (clean.isBlank()) return ""
        return if (clean.length > 600) clean.take(600) + "…" else clean
    }

    fun decodeXml(text: String): String {
        if (text.indexOf('&') < 0) return text
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
    }

    /** Нормализация названия: пунктуация и регистр не влияют на совпадение. */
    fun normalizeTitle(text: String): String =
        text.trim().lowercase()
            .replace(RE_PUNCTUATION, "")
            .replace(RE_WHITESPACE, " ")

    fun parseBookId(idText: String): Int? {
        RE_BOOK_PATH.find(idText)?.let { return it.groupValues[1].toIntOrNull() }
        RE_LIB_PATH.find(idText)?.let { return it.groupValues[1].toIntOrNull() }
        RE_BOOK_SLASH.find(idText)?.let { return it.groupValues[1].toIntOrNull() }
        RE_BOOKS_TAG.find(idText)?.let { return it.groupValues[1].toIntOrNull() }
        RE_TAG_BOOK.find(idText)?.let { return it.groupValues[1].toIntOrNull() }
        RE_TRAILING_ID.find(idText)?.let { return it.groupValues[1].toIntOrNull() }
        return null
    }
}