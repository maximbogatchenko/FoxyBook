package com.foxybook.app.features.reader.manager

import com.foxybook.app.core.models.ReaderMode
import com.foxybook.app.core.reader.ContentBlock
import com.foxybook.app.features.reader.ReaderState
import com.foxybook.app.features.reader.SearchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SearchManager {

    private var searchJob: Job? = null
    private var navJob: Job? = null

    fun performSearch(
        query: String,
        state: ReaderState,
        getBlocks: suspend (Int) -> List<ContentBlock>,
        stateFlow: MutableStateFlow<ReaderState>,
        scope: CoroutineScope
    ) {
        searchJob?.cancel()

        stateFlow.update {
            it.copy(
                searchQuery = query,
                searchResults = emptyList(),
                searchCurrentIndex = -1,
                searchIsSearching = true
            )
        }
        if (query.isBlank()) {
            stateFlow.update { it.copy(searchIsSearching = false) }
            return
        }

        searchJob = scope.launch(Dispatchers.IO) {
            try {
                val book = state.book ?: return@launch
                val results = mutableListOf<SearchResult>()

                for (chapterIndex in book.chapters.indices) {
                    if (!isActive) return@launch

                    val blocks = try {
                        getBlocks(chapterIndex)
                    } catch (e: Exception) {
                        android.util.Log.e("SearchManager", "getBlocks error chapter $chapterIndex", e)
                        continue
                    }
                    val chapterTitle = book.chapters[chapterIndex].title.ifBlank {
                        stateFlow.value.chapterTitlesExtracted[chapterIndex] ?: "Глава ${chapterIndex + 1}"
                    }

                    for (blockIndex in blocks.indices) {
                        val text = blocks[blockIndex].getTextContent()
                        var startIndex = text.indexOf(query, ignoreCase = true)
                        while (startIndex >= 0) {
                            val endIndex = startIndex + query.length
                            results.add(
                                SearchResult(
                                    text = text,
                                    chapterIndex = chapterIndex,
                                    blockIndex = blockIndex,
                                    matchStart = startIndex,
                                    matchEnd = endIndex,
                                    chapterTitle = chapterTitle
                                )
                            )
                            startIndex = text.indexOf(query, startIndex + 1, ignoreCase = true)
                        }
                    }
                }

                if (!isActive) return@launch

                stateFlow.update {
                    it.copy(
                        searchResults = results,
                        searchCurrentIndex = -1,
                        searchIsSearching = false
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("SearchManager", "search error", e)
                stateFlow.update { it.copy(searchIsSearching = false) }
            }
        }
    }

    suspend fun goToSearchResult(
        index: Int,
        state: ReaderState,
        stateFlow: MutableStateFlow<ReaderState>,
        getBlocks: suspend (Int) -> List<ContentBlock>
    ) {
        val results = state.searchResults
        if (index < 0 || index >= results.size) return

        stateFlow.update { it.copy(searchCurrentIndex = index) }
        val result = results[index]

        try {
            withContext(Dispatchers.IO) {
                val blocks = try { getBlocks(result.chapterIndex) } catch (_: Exception) { emptyList() }
                var offset = 0
                for (i in blocks.indices) {
                    if (i == result.blockIndex) break
                    offset += blocks[i].getTextContent().length
                }
                val targetOffset = offset + result.matchStart

                val mode = ReaderMode.safeValueOf(stateFlow.value.settings.readerMode)
                if (mode == ReaderMode.HORIZONTAL) {
                    val pages = stateFlow.value.chapterPages[result.chapterIndex]
                    val pageIndex = if (pages != null) {
                        pages.indexOfFirst { targetOffset in it.startOffset until it.endOffset }
                            .takeIf { it >= 0 } ?: 0
                    } else {
                        0
                    }

                    withContext(Dispatchers.Main) {
                        stateFlow.update {
                            it.copy(
                                currentChapter = result.chapterIndex,
                                pageCurrent = pageIndex,
                                textOffset = targetOffset,
                                positionRestored = true,
                                lastPositionRestoreTrigger = System.currentTimeMillis()
                            )
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        stateFlow.update {
                            it.copy(
                                currentChapter = result.chapterIndex,
                                scrollY = result.blockIndex,
                                scrollOffset = 0,
                                textOffset = targetOffset,
                                positionRestored = true,
                                lastPositionRestoreTrigger = System.currentTimeMillis()
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("SearchManager", "goToSearchResult error", e)
        }
    }

    fun navigateSearchResults(
        direction: Int,
        state: ReaderState,
        stateFlow: MutableStateFlow<ReaderState>,
        getBlocks: suspend (Int) -> List<ContentBlock>,
        scope: CoroutineScope
    ) {
        val results = state.searchResults
        if (results.isEmpty()) return
        val newIndex = (state.searchCurrentIndex + direction).coerceIn(0, results.size - 1)
        navJob?.cancel()
        navJob = scope.launch(Dispatchers.Main) {
            try {
                goToSearchResult(newIndex, state, stateFlow, getBlocks)
            } catch (e: Exception) {
                android.util.Log.e("SearchManager", "navigateSearchResults error", e)
            }
        }
    }

    fun cancelAllJobs() {
        searchJob?.cancel()
        searchJob = null
        navJob?.cancel()
        navJob = null
    }
}
