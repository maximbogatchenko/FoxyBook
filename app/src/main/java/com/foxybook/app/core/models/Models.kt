package com.foxybook.app.core.models

import kotlinx.serialization.Serializable

// ─── Pagination ───

data class NewBooksPage(
    val books: List<Book>,
    val nextPageUrl: String?,
    val navEntries: List<OpdsNavItem> = emptyList()
)

@Serializable
data class OpdsNavItem(
    val title: String,
    val url: String
)

// ─── Network Models ───

@Serializable
data class Book(
    val id: Int,
    val title: String,
    val author: String,
    val link: String,
    val sendLink: String,
    val coverUrl: String = "",
    val genres: List<String> = emptyList(),
    val sequenceNumber: Int = 0,
    val description: String = "",
    val formats: List<String> = emptyList(),
    val downloadLinks: Map<String, String> = emptyMap(),
    val detailsUrl: String = "",
    val catalogId: String = ""
)

@Serializable
data class BookGenre(
    val id: String,
    val title: String
)

@Serializable
data class BookInfo(
    val id: Int,
    val title: String,
    val author: String,
    val description: String,
    val genres: List<BookGenre>,
    val coverUrl: String = "",
    val availableFormats: List<String> = emptyList(),
    val downloadLinks: Map<String, String> = emptyMap()
)

enum class BookFormat(val extension: String, val mimeType: String) {
    EPUB("epub", "application/epub+zip"),
    FB2("fb2", "application/x-fictionbook+xml"),
    MOBI("mobi", "application/x-mobipocket-ebook"),
    TXT("txt", "text/plain"),
    PDF("pdf", "application/pdf");

    fun isNativelySupported(): Boolean = this in listOf(EPUB, FB2, TXT)

    companion object {
        fun fromExtension(ext: String?): BookFormat? {
            val normalized = ext?.lowercase() ?: return null
            return entries.find { it.extension == normalized || normalized.contains(it.extension) }
        }
    }
}

// ─── Series Model ───

@Serializable
data class Series(
    val seriesId: String,
    val seriesTitle: String,
    val seriesUrl: String,
    val bookCount: Int = 0,
    val coverUrl: String = "",
    val authorId: String = ""
)

// ─── Author Model ───

@Serializable
data class Author(
    val authorId: String,
    val name: String,
    val bookCount: Int = 0,
    val portraitUrl: String = ""
)

// ─── Library Models ───

@Serializable
data class LibraryBook(
    val id: Int,
    val title: String,
    val author: String,
    val format: String,
    val filePath: String,
    val coverUrl: String = "",
    val downloadDate: Long,
    val isFavorite: Boolean = false,
    val lastReadDate: Long = 0L,
    val collectionIds: List<String> = emptyList(),
    val readingProgress: Int = 0,
    /** Ручная отметка чтения: см. [BookReadState]. */
    val readState: String = BookReadState.AUTO
)

@Serializable
data class BookCollection(
    val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class ReadingPosition(
    val bookId: Int,
    val format: String,
    val chapterIndex: Int = 0,
    val pageIndex: Int = 0,
    val scrollPosition: Int = 0,
    val scrollOffset: Int = 0,
    val textOffset: Int = 0,
    val lastUpdated: Long = System.currentTimeMillis()
)

@Serializable
data class Bookmark(
    val id: String = java.util.UUID.randomUUID().toString(),
    val bookId: Int,
    val chapterIndex: Int,
    val chapterTitle: String = "",
    val pageIndex: Int = 0,
    val scrollPosition: Int = 0,
    val scrollOffset: Int = 0,
    val textOffset: Int = 0,
    val shortTextPreview: String,
    val createdAt: Long = System.currentTimeMillis()
)

enum class HighlightColor(val key: String) {
    NONE("NONE"),
    YELLOW("YELLOW"),
    GREEN("GREEN"),
    BLUE("BLUE"),
    PINK("PINK"),
    PURPLE("PURPLE");

    companion object {
        val PALETTE = listOf(YELLOW, GREEN, BLUE, PINK, PURPLE)

        fun safeValueOf(key: String?): HighlightColor =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: YELLOW
    }
}

@Serializable
data class TextHighlight(
    val id: String = java.util.UUID.randomUUID().toString(),
    val bookId: Int,
    val bookTitle: String = "",
    val bookAuthor: String = "",
    val bookFormat: String = "",
    val bookFilePath: String = "",
    val chapterIndex: Int,
    val chapterTitle: String = "",
    val blockIndex: Int,
    val startChar: Int,
    val endChar: Int,
    val selectedText: String,
    val color: String = HighlightColor.YELLOW.key,
    val note: String = "",
    val tag: String = "",
    val isQuoteBookmark: Boolean = false,
    val pageIndex: Int = 0,
    val scrollPosition: Int = 0,
    val scrollOffset: Int = 0,
    val textOffset: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

// ─── Reader Models ───

enum class ReaderMode { HORIZONTAL, VERTICAL;

    companion object {
        fun safeValueOf(name: String): ReaderMode {
            return entries.firstOrNull { it.name == name } ?: HORIZONTAL
        }
    }
}

enum class ReaderTheme { LIGHT, SEPIA, DARK, SYSTEM, AMOLED;

    companion object {
        fun safeValueOf(name: String): ReaderTheme {
            return entries.firstOrNull { it.name == name } ?: SYSTEM
        }
    }
}

@Serializable
data class ReaderSettings(
    val fontSize: Int = 18,
    val lineHeight: Float = 1.8f,
    val margins: Int = 16,
    val readerMode: String = ReaderMode.HORIZONTAL.name,
    val readerTheme: String = ReaderTheme.SYSTEM.name,
    val ttsRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val ttsVoice: String? = null,
    val ttsLanguage: String? = null,
    val lastTtsChapter: Int = -1,
    val lastTtsBlockIndex: Int = -1,
    val brightness: Float = -1f, // -1 = system default, 0.0..1.0 = custom
    val ttsEngine: String? = null,
    val showProgressAsPercentage: Boolean = false
)

@Serializable
data class EpubChapter(
    val title: String,
    val htmlContent: String,
    val href: String = ""
)

@Serializable
data class EpubBook(
    val title: String,
    val author: String,
    val chapters: List<EpubChapter>
)

@Serializable
data class Fb2Chapter(
    val title: String,
    val htmlContent: String,
    val sectionId: Int = -1
)

@Serializable
data class Fb2Book(
    val title: String,
    val author: String,
    val description: String = "",
    val chapters: List<Fb2Chapter> = emptyList()
)

@Serializable
data class MobiChapter(
    val title: String,
    val htmlContent: String
)

@Serializable
data class MobiBook(
    val title: String,
    val author: String,
    val chapters: List<MobiChapter> = emptyList()
)

// ─── Parsed Book (unified) ───

@Serializable
data class ParsedChapter(
    val title: String,
    val htmlContent: String = "",
    val contentId: String = "" // Can be href (EPUB) or section index (FB2)
)

@Serializable
data class ParsedBook(
    val title: String,
    val author: String,
    val chapters: List<ParsedChapter>,
    val format: String,
    val filePath: String = ""
)

// ─── OPDS Catalogs ───

@Serializable
enum class CatalogPresetType {
    FLIBUSTA_ENGINE,
    FANTASY_WORLDS,
    GENERIC_OPDS
}

@Serializable
data class OpdsCatalog(
    val id: String,
    val name: String,
    val url: String,
    val mirrors: List<String> = emptyList(),
    val presetType: CatalogPresetType = CatalogPresetType.GENERIC_OPDS,
    val newBooksUrl: String? = null,
    val searchTemplate: String? = null,
    val genresUrl: String? = null,
    val username: String? = null,
    val password: String? = null,
    val isBuiltInDefault: Boolean = false
) {
    /** Базовые URL каталога (основной + зеркала) без завершающего слэша. */
    fun allBaseUrls(): List<String> = (listOf(url) + mirrors)
        .map { it.trim().trimEnd('/') }
        .filter { it.isNotBlank() }
        .distinct()

    val supportsBookSearch: Boolean
        get() = presetType != CatalogPresetType.GENERIC_OPDS || !searchTemplate.isNullOrBlank()

    val supportsAuthorsSearch: Boolean
        get() = presetType != CatalogPresetType.GENERIC_OPDS

    val supportsSeriesSearch: Boolean
        get() = presetType != CatalogPresetType.GENERIC_OPDS

    val supportsGenresSearch: Boolean
        get() = presetType != CatalogPresetType.GENERIC_OPDS || !genresUrl.isNullOrBlank()
}

object DefaultOpdsCatalogs {
    const val FLIBUSTA_ID = "builtin_flibusta"
    const val COOLLIB_ID = "builtin_coollib"
    const val FANTASY_WORLDS_ID = "builtin_fantasy_worlds"

    val FLIBUSTA = OpdsCatalog(
        id = FLIBUSTA_ID,
        name = "Flibusta",
        url = "https://flibusta.site",
        mirrors = listOf("https://flibusta.is"),
        presetType = CatalogPresetType.FLIBUSTA_ENGINE,
        isBuiltInDefault = true
    )

    val COOLLIB = OpdsCatalog(
        id = COOLLIB_ID,
        name = "CoolLib",
        url = "https://coollib.net",
        mirrors = listOf("https://coollib.cc"),
        presetType = CatalogPresetType.FLIBUSTA_ENGINE,
        isBuiltInDefault = true
    )

    val FANTASY_WORLDS = OpdsCatalog(
        id = FANTASY_WORLDS_ID,
        name = "Fantasy-Worlds",
        url = "https://fantasy-worlds.org",
        mirrors = emptyList(),
        presetType = CatalogPresetType.FANTASY_WORLDS,
        isBuiltInDefault = true
    )

    val ALL = listOf(FLIBUSTA, COOLLIB, FANTASY_WORLDS)
}

// ─── Start Screen ───

object StartScreen {
    const val NEW_BOOKS = "new_books"
    const val LIBRARY = "library"
    const val SEARCH = "search"

    val ALL = listOf(NEW_BOOKS, LIBRARY, SEARCH)

    fun normalize(value: String?): String = if (value != null && value in ALL) value else NEW_BOOKS
}

// ─── Search ───

data class SearchPage<T>(
    val items: List<T>,
    val nextPageUrl: String? = null
)

enum class SearchTab(val label: String) {
    ALL("Все"),
    BOOKS("Книги"),
    AUTHORS("Авторы"),
    SERIES("Серии"),
    GENRES("Жанры")
}

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data class BookSuccess(val books: List<Book>) : SearchUiState
    data class AuthorSuccess(val authors: List<Author>) : SearchUiState
    data class SeriesSuccess(val series: List<Series>) : SearchUiState
    data class Error(val message: String) : SearchUiState
    data object Empty : SearchUiState
}

// ─── Book Details ───

sealed interface BookDetailsUiState {
    data object Loading : BookDetailsUiState
    data class Success(val bookInfo: BookInfo) : BookDetailsUiState
    data class Error(val message: String) : BookDetailsUiState
}

enum class DownloadStatus { IDLE, DOWNLOADING, DOWNLOADED, ERROR }

@Serializable
data class DownloadProgress(
    val status: DownloadStatus = DownloadStatus.IDLE,
    val percent: Int = 0,
    val error: String? = null,
    val filePath: String = ""
)

// ─── Library Tabs ───

enum class LibraryTab(val label: String) {
    ALL("Все книги"),
    FAVORITES("Избранное"),
    HISTORY("История"),
    COLLECTIONS("Коллекции")
}

// ─── Series Details ───

sealed interface SeriesDetailsUiState {
    data object Loading : SeriesDetailsUiState
    data class Success(val series: Series, val books: List<Book>) : SeriesDetailsUiState
    data class Error(val message: String) : SeriesDetailsUiState
}
