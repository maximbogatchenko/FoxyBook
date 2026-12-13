package com.foxybook.app.navigation

import com.foxybook.app.core.models.StartScreen

object Routes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding?whatsNew={whatsNew}&fromSettings={fromSettings}"
    const val NEW_BOOKS = StartScreen.NEW_BOOKS
    const val ALL_NEW_BOOKS = "all_new_books"
    const val SEARCH = StartScreen.SEARCH
    const val LIBRARY = StartScreen.LIBRARY
    const val QUOTES = "quotes"
    const val SETTINGS = "settings"
    const val OPDS_CATALOGS = "opds_catalogs"
    const val BOOK_DETAILS = "book_details/{bookId}"
    const val AUTHOR_BOOKS = "author_books/{authorId}/{authorName}"
    const val SERIES_DETAILS = "series_details/{seriesId}/{seriesTitle}/{authorId}"
    const val READER = "reader/{bookId}/{bookFormat}/{filePath}?ch={ch}&off={off}&scroll={scroll}&page={page}"

    fun bookDetails(bookId: Int): String = "book_details/$bookId"
    fun seriesDetails(seriesId: String, seriesTitle: String, authorId: String = "") =
        "series_details/${java.net.URLEncoder.encode(seriesId, "UTF-8")}/${java.net.URLEncoder.encode(seriesTitle, "UTF-8")}/${java.net.URLEncoder.encode(authorId, "UTF-8")}"
    fun authorBooks(authorId: String, authorName: String) =
        "author_books/${java.net.URLEncoder.encode(authorId, "UTF-8")}/${java.net.URLEncoder.encode(authorName, "UTF-8")}"

    // Use Base64 to safely pass file paths through navigation (avoids / and % issues)
    fun reader(
        bookId: Int,
        bookFormat: String,
        filePath: String,
        chapterIndex: Int = -1,
        textOffset: Int = 0,
        scrollPosition: Int = 0,
        pageIndex: Int = 0
    ): String {
        val encoded = android.util.Base64.encodeToString(
            filePath.toByteArray(Charsets.UTF_8),
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP
        )
        return "reader/$bookId/$bookFormat/$encoded?ch=$chapterIndex&off=$textOffset&scroll=$scrollPosition&page=$pageIndex"
    }

    fun onboarding(whatsNew: Boolean = false, fromSettings: Boolean = false): String =
        "onboarding?whatsNew=$whatsNew&fromSettings=$fromSettings"
}
