package com.foxybook.app.data.api

import com.foxybook.app.core.models.Book
import com.foxybook.app.core.models.OpdsNavItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * Универсальный парсер OPDS 2.0 (JSON: application/opds+json и application/opds-publication+json).
 * Поддерживает:
 * - плоские ленты (`publications`);
 * - групповые ленты (`groups[].publications`, `groups[].navigation`, например Open Library);
 * - двухшаговые публикации со ссылкой на `application/opds-publication+json`;
 * - одиночный документ публикации (`metadata` + `links` + `images`);
 * - RFC 6570 шаблоны поиска (`{?query,...}`).
 */
class Opds2JsonParser(
    private val xmlHelper: OpdsParser
) {
    fun looksLikeJsonFeed(text: String, contentType: String = ""): Boolean {
        val trimmed = text.trimStart()
        if (contentType.contains("opds+json", ignoreCase = true) ||
            contentType.contains("opds-publication+json", ignoreCase = true) ||
            contentType.contains("application/json", ignoreCase = true)
        ) {
            return trimmed.startsWith("{")
        }
        return trimmed.startsWith("{")
    }

    fun parseMetadata(jsonText: String, feedUrl: String): OpdsParser.FeedMetadata {
        val root = JSONObject(jsonText)
        val metadata = root.optJSONObject("metadata")
        val title = metadata?.optString("title")?.takeIf { it.isNotBlank() }

        val links = root.optJSONArray("links")
        val searchLinks = mutableListOf<OpdsParser.SearchLink>()
        var sortNewLink: String? = null
        if (links != null) {
            for (i in 0 until links.length()) {
                val link = links.optJSONObject(i) ?: continue
                val href = link.optString("href").takeIf { it.isNotBlank() } ?: continue
                val type = link.optString("type")
                val rels = readRels(link)
                val resolved = xmlHelper.resolveUrl(href, feedUrl)
                if ("search" in rels) {
                    searchLinks.add(OpdsParser.SearchLink(resolved, type))
                }
                if (rels.any { it.contains("sort/new") } && sortNewLink == null) {
                    sortNewLink = resolved
                }
            }
        }

        val navEntries = mutableListOf<OpdsParser.NavEntryMeta>()
        collectNavMeta(root.optJSONArray("navigation"), feedUrl, navEntries)

        var groupsHaveBooks = false
        val groups = root.optJSONArray("groups")
        if (groups != null) {
            for (i in 0 until groups.length()) {
                val g = groups.optJSONObject(i) ?: continue
                val gPubs = g.optJSONArray("publications")
                if (gPubs != null && gPubs.length() > 0) {
                    groupsHaveBooks = true
                }
                collectNavMeta(g.optJSONArray("navigation"), feedUrl, navEntries)
                val gLinks = g.optJSONArray("links")
                if (gLinks != null) {
                    val gTitle = g.optJSONObject("metadata")?.optString("title").orEmpty()
                    for (j in 0 until gLinks.length()) {
                        val l = gLinks.optJSONObject(j) ?: continue
                        val rels = readRels(l)
                        if ("self" in rels && gTitle.isNotBlank()) {
                            val href = l.optString("href").takeIf { it.isNotBlank() } ?: continue
                            navEntries.add(
                                OpdsParser.NavEntryMeta(
                                    name = gTitle,
                                    url = xmlHelper.resolveUrl(href, feedUrl),
                                    rel = rels.firstOrNull().orEmpty()
                                )
                            )
                        }
                    }
                }
            }
        }

        val publications = root.optJSONArray("publications")
        val hasBooks = (publications != null && publications.length() > 0) || groupsHaveBooks

        return OpdsParser.FeedMetadata(
            title = title,
            searchLinks = searchLinks,
            sortNewLink = sortNewLink,
            navEntries = navEntries,
            hasBooks = hasBooks
        )
    }

    fun parsePage(
        jsonText: String,
        feedUrl: String,
        catalogId: String,
        limit: Int
    ): OpdsParser.GenericFeedPage {
        val root = JSONObject(jsonText)
        val books = mutableListOf<Book>()
        val nav = mutableListOf<OpdsNavItem>()

        var nextUrl: String? = null
        val links = root.optJSONArray("links")
        if (links != null) {
            for (i in 0 until links.length()) {
                val link = links.optJSONObject(i) ?: continue
                val rels = readRels(link)
                val href = link.optString("href").takeIf { it.isNotBlank() } ?: continue
                if ("next" in rels && nextUrl == null) {
                    nextUrl = xmlHelper.resolveUrl(href, feedUrl)
                }
            }
        }

        collectNavItems(root.optJSONArray("navigation"), feedUrl, nav)

        parsePublications(root.optJSONArray("publications"), feedUrl, catalogId, limit, books)

        val groups = root.optJSONArray("groups")
        if (groups != null) {
            for (i in 0 until groups.length()) {
                val g = groups.optJSONObject(i) ?: continue
                collectNavItems(g.optJSONArray("navigation"), feedUrl, nav)
                if (books.size < limit) {
                    parsePublications(g.optJSONArray("publications"), feedUrl, catalogId, limit, books)
                }
                // Также добавляем ссылки на саму группу (если есть rel="self" и title),
                // чтобы пользователь мог открыть полную ленту Trending / Classics / Romance.
                val gTitle = g.optJSONObject("metadata")?.optString("title").orEmpty().trim()
                val gLinks = g.optJSONArray("links")
                if (gTitle.isNotBlank() && gLinks != null) {
                    for (j in 0 until gLinks.length()) {
                        val l = gLinks.optJSONObject(j) ?: continue
                        val rels = readRels(l)
                        if ("self" in rels) {
                            val href = l.optString("href").takeIf { it.isNotBlank() } ?: continue
                            nav.add(OpdsNavItem(gTitle, xmlHelper.resolveUrl(href, feedUrl)))
                            break
                        }
                    }
                }
            }
        }

        // Одиночный документ публикации (application/opds-publication+json),
        // например https://openlibrary.org/opds/books/OL37044510M
        if (books.isEmpty() && root.optJSONObject("metadata") != null && links != null) {
            parseSinglePublication(root, feedUrl, catalogId)?.let { books.add(it) }
        }

        return OpdsParser.GenericFeedPage(
            books = books.distinctBy { it.id },
            navEntries = nav.distinctBy { it.url },
            nextUrl = nextUrl
        )
    }

    private fun parsePublications(
        arr: JSONArray?,
        feedUrl: String,
        catalogId: String,
        limit: Int,
        out: MutableList<Book>
    ) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            if (out.size >= limit) break
            val pub = arr.optJSONObject(i) ?: continue
            parseSinglePublication(pub, feedUrl, catalogId)?.let { out.add(it) }
        }
    }

    private fun parseSinglePublication(
        pub: JSONObject,
        feedUrl: String,
        catalogId: String
    ): Book? {
        val meta = pub.optJSONObject("metadata") ?: return null
        val title = meta.optString("title").trim()
        if (title.isBlank()) return null

        val identifier = meta.optString("identifier").trim()
        val authors = readPeople(meta.opt("author"))
        val description = xmlHelper.stripHtmlAndTruncate(meta.optString("description"))
        val genres = readSubjects(meta.opt("subject"))

        val coverUrl = pickBestCoverUrl(pub.optJSONArray("images"), feedUrl)

        val downloadLinks = linkedMapOf<String, String>()
        val formats = mutableListOf<String>()
        var detailsUrl = ""
        var detailsPriority = 0
        var fallbackAlternateUrl = ""

        val pubLinks = pub.optJSONArray("links")
        if (pubLinks != null) {
            for (j in 0 until pubLinks.length()) {
                val l = pubLinks.optJSONObject(j) ?: continue
                val href = l.optString("href").takeIf { it.isNotBlank() } ?: continue
                val type = l.optString("type")
                val rels = readRels(l)
                val resolved = xmlHelper.resolveUrl(href, feedUrl)

                val detectedFmt = xmlHelper.detectBookFormat(href, type)
                val isBorrow = rels.any { it.contains("borrow", ignoreCase = true) }
                val isAcquisition = rels.any { it.contains("acquisition") } && !isBorrow
                if (detectedFmt != null && (isAcquisition || (!isBorrow && !type.contains("json", ignoreCase = true)))) {
                    if (detectedFmt !in formats) formats.add(detectedFmt)
                    if (detectedFmt !in downloadLinks) {
                        downloadLinks[detectedFmt] = resolved
                    } else if (rels.any { it.contains("open-access") }) {
                        downloadLinks[detectedFmt] = resolved
                    }
                    continue
                }

                // Двухшаговые публикации OPDS 2.0 (например Open Library):
                // предпочитаем открытые публикации (`open-access`) и пропускаем DRM borrow-ссылки.
                if (type.contains("opds-publication+json", ignoreCase = true) && !isBorrow) {
                    val offerRel = l.optJSONObject("properties")
                        ?.optJSONObject("edition")
                        ?.optJSONObject("offer")
                        ?.optString("rel")
                        .orEmpty()
                    val isOfferBorrow = offerRel.contains("borrow", ignoreCase = true)
                    val isOpenAccess = offerRel.contains("open-access", ignoreCase = true)
                    val isSelf = "self" in rels
                    val isArchiveWebPub = resolved.contains("archive.org/services/loans/loan/", ignoreCase = true)
                    if (isOfferBorrow && isArchiveWebPub) continue
                    val priority = when {
                        isOpenAccess && !isArchiveWebPub -> 4
                        !isSelf && !isArchiveWebPub -> 3
                        isOpenAccess -> 2
                        isSelf -> 1
                        else -> 0
                    }
                    if (priority > detailsPriority || detailsUrl.isBlank()) {
                        detailsUrl = resolved
                        detailsPriority = priority
                    }
                } else if ("alternate" in rels && fallbackAlternateUrl.isBlank() && !type.contains("text/html", ignoreCase = true)) {
                    fallbackAlternateUrl = resolved
                }
            }
        }

        val resolvedDetailsUrl = detailsUrl.ifBlank { fallbackAlternateUrl }
        // Пропускаем запись только если у неё нет ни ссылок на скачивание, ни под-фида публикации.
        if (downloadLinks.isEmpty() && resolvedDetailsUrl.isBlank()) return null

        val seed = "$catalogId|${identifier.ifBlank { resolvedDetailsUrl.ifBlank { title } }}"
        val id = xmlHelper.stableBookId(seed)
        return Book(
            id = id,
            title = title,
            author = authors.joinToString(", ").ifBlank { "Unknown Author" },
            link = resolvedDetailsUrl,
            sendLink = "",
            coverUrl = coverUrl,
            genres = genres,
            description = description,
            formats = formats,
            downloadLinks = downloadLinks,
            detailsUrl = resolvedDetailsUrl,
            catalogId = catalogId
        )
    }

    private fun pickBestCoverUrl(images: JSONArray?, feedUrl: String): String {
        if (images == null || images.length() == 0) return ""
        var fallback = ""
        for (i in 0 until images.length()) {
            val img = images.optJSONObject(i) ?: continue
            val href = img.optString("href").trim()
            if (href.isBlank() || href.startsWith("data:", ignoreCase = true)) continue
            val resolved = xmlHelper.resolveUrl(href, feedUrl)
            // Некоторые фиды (например Open Library) ставят первой ссылку внутрь .zip архива —
            // предпочитаем прямой URL изображения.
            if (!resolved.contains(".zip/", ignoreCase = true)) {
                return resolved
            }
            if (fallback.isBlank()) fallback = resolved
        }
        return fallback
    }

    private fun collectNavItems(arr: JSONArray?, feedUrl: String, out: MutableList<OpdsNavItem>) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            val href = item.optString("href").takeIf { it.isNotBlank() } ?: continue
            if (title.isNotBlank()) {
                out.add(OpdsNavItem(title, xmlHelper.resolveUrl(href, feedUrl)))
            }
        }
    }

    private fun collectNavMeta(arr: JSONArray?, feedUrl: String, out: MutableList<OpdsParser.NavEntryMeta>) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            val href = item.optString("href").takeIf { it.isNotBlank() } ?: continue
            val rels = readRels(item)
            if (title.isNotBlank()) {
                out.add(OpdsParser.NavEntryMeta(title, xmlHelper.resolveUrl(href, feedUrl), rels.firstOrNull().orEmpty()))
            }
        }
    }

    private fun readRels(obj: JSONObject): List<String> {
        val raw = obj.opt("rel") ?: return emptyList()
        return when (raw) {
            is String -> listOf(raw)
            is JSONArray -> (0 until raw.length()).mapNotNull { raw.optString(it).takeIf { s -> s.isNotBlank() } }
            else -> emptyList()
        }
    }

    private fun readPeople(raw: Any?): List<String> = when (raw) {
        is String -> listOf(raw).filter { it.isNotBlank() }
        is JSONObject -> listOfNotNull(raw.optString("name").takeIf { it.isNotBlank() })
        is JSONArray -> (0 until raw.length()).flatMap { readPeople(raw.opt(it)) }
        else -> emptyList()
    }

    private fun readSubjects(raw: Any?): List<String> = when (raw) {
        is String -> listOf(raw).filter { it.isNotBlank() }
        is JSONObject -> listOfNotNull(raw.optString("name").ifBlank { raw.optString("code") }.takeIf { it.isNotBlank() })
        is JSONArray -> (0 until raw.length()).flatMap { readSubjects(raw.opt(it)) }
        else -> emptyList()
    }
}
