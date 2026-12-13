package com.foxybook.app.features.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foxybook.app.core.database.BookDataRepository
import com.foxybook.app.core.models.Bookmark
import com.foxybook.app.core.models.HighlightColor
import com.foxybook.app.core.models.LibraryBook
import com.foxybook.app.core.models.TextHighlight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class QuotesFilter {
    ALL, QUOTES, HIGHLIGHTS, BOOKMARKS
}

data class QuotesUiState(
    val highlights: List<TextHighlight> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val booksById: Map<Int, LibraryBook> = emptyMap(),
    val filter: QuotesFilter = QuotesFilter.ALL,
    val selectedColor: HighlightColor? = null,
    val selectedTag: String? = null,
    val searchQuery: String = "",
    val editingHighlight: TextHighlight? = null
) {
    val availableTags: List<String>
        get() = highlights.mapNotNull { it.tag.trim().takeIf(String::isNotEmpty) }
            .distinct()
            .sorted()

    val filteredHighlights: List<TextHighlight>
        get() {
            if (filter == QuotesFilter.BOOKMARKS) return emptyList()
            val q = searchQuery.trim().lowercase()
            return highlights.filter { h ->
                val matchesType = when (filter) {
                    QuotesFilter.ALL -> true
                    QuotesFilter.QUOTES -> h.isQuoteBookmark || h.note.isNotBlank() || h.tag.isNotBlank()
                    QuotesFilter.HIGHLIGHTS -> h.color != HighlightColor.NONE.key
                    QuotesFilter.BOOKMARKS -> false
                }
                val matchesColor = selectedColor == null ||
                    HighlightColor.safeValueOf(h.color) == selectedColor
                val matchesTag = selectedTag == null ||
                    h.tag.equals(selectedTag, ignoreCase = true)
                val book = booksById[h.bookId]
                val title = h.bookTitle.ifBlank { book?.title.orEmpty() }
                val author = h.bookAuthor.ifBlank { book?.author.orEmpty() }
                val matchesQuery = q.isEmpty() ||
                    h.selectedText.lowercase().contains(q) ||
                    h.note.lowercase().contains(q) ||
                    h.tag.lowercase().contains(q) ||
                    h.chapterTitle.lowercase().contains(q) ||
                    title.lowercase().contains(q) ||
                    author.lowercase().contains(q)
                matchesType && matchesColor && matchesTag && matchesQuery
            }
        }

    val filteredBookmarks: List<Bookmark>
        get() {
            if (filter != QuotesFilter.ALL && filter != QuotesFilter.BOOKMARKS) return emptyList()
            if (selectedColor != null || selectedTag != null) return emptyList()
            val q = searchQuery.trim().lowercase()
            return bookmarks.filter { b ->
                val book = booksById[b.bookId]
                q.isEmpty() ||
                    b.shortTextPreview.lowercase().contains(q) ||
                    b.chapterTitle.lowercase().contains(q) ||
                    (book?.title?.lowercase()?.contains(q) == true) ||
                    (book?.author?.lowercase()?.contains(q) == true)
            }
        }
}

class QuotesViewModel(
    private val bookDataRepository: BookDataRepository
) : ViewModel() {

    private val _state = MutableStateFlow(QuotesUiState())
    val state: StateFlow<QuotesUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                bookDataRepository.getAllHighlights(),
                bookDataRepository.getAllBookmarks(),
                bookDataRepository.getAllBooks()
            ) { highlights, bookmarks, books ->
                Triple(highlights, bookmarks, books.associateBy { it.id })
            }.collect { (highlights, bookmarks, booksMap) ->
                _state.update {
                    it.copy(
                        highlights = highlights,
                        bookmarks = bookmarks,
                        booksById = booksMap
                    )
                }
            }
        }
    }

    fun setFilter(filter: QuotesFilter) {
        _state.update { it.copy(filter = filter) }
    }

    fun toggleColorFilter(color: HighlightColor) {
        _state.update {
            it.copy(selectedColor = if (it.selectedColor == color) null else color)
        }
    }

    fun toggleTagFilter(tag: String) {
        _state.update {
            it.copy(selectedTag = if (it.selectedTag == tag) null else tag)
        }
    }

    fun setSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun startEditing(highlight: TextHighlight) {
        _state.update { it.copy(editingHighlight = highlight) }
    }

    fun dismissEditing() {
        _state.update { it.copy(editingHighlight = null) }
    }

    fun changeHighlightColor(highlight: TextHighlight, color: HighlightColor) {
        viewModelScope.launch {
            bookDataRepository.upsertHighlight(
                highlight.copy(color = color.key, updatedAt = System.currentTimeMillis())
            )
        }
    }

    fun saveEditedHighlight(
        color: HighlightColor,
        note: String,
        tag: String,
        isQuoteBookmark: Boolean
    ) {
        val current = _state.value.editingHighlight ?: return
        _state.update { it.copy(editingHighlight = null) }
        viewModelScope.launch {
            bookDataRepository.upsertHighlight(
                current.copy(
                    color = color.key,
                    note = note.trim(),
                    tag = tag.trim(),
                    isQuoteBookmark = isQuoteBookmark,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteHighlight(highlight: TextHighlight) {
        viewModelScope.launch {
            bookDataRepository.deleteHighlight(highlight.id)
        }
    }

    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch {
            bookDataRepository.removeBookmark(bookmark)
        }
    }
}
