package com.foxybook.app.features.reader.manager

import android.util.Log
import com.foxybook.app.core.database.BookDataRepository
import com.foxybook.app.core.reader.BookParser
import com.foxybook.app.core.reader.ContentBlock
import com.foxybook.app.core.reader.HtmlBlockParser
import com.foxybook.app.features.reader.ReaderState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InitialReaderTarget(
    val chapterIndex: Int = -1,
    val textOffset: Int = 0,
    val scrollPosition: Int = 0,
    val pageIndex: Int = 0
)

/**
 * Ищет ближайшую непустую главу: сначала [start] и дальше по книге,
 * затем — назад от [start]. Возвращает -1, если непустых глав нет вовсе.
 */
internal suspend fun findNearestNonEmptyChapter(
    start: Int,
    chapterCount: Int,
    hasContent: suspend (Int) -> Boolean
): Int {
    if (chapterCount <= 0) return -1
    val from = start.coerceIn(0, chapterCount - 1)
    for (i in from until chapterCount) {
        if (hasContent(i)) return i
    }
    for (i in from - 1 downTo 0) {
        if (hasContent(i)) return i
    }
    return -1
}

class ChapterNavigationManager(
    private val bookParser: BookParser,
    private val bookDataRepository: BookDataRepository
) {
    private var bookId: Int = -1
    private var format: String = ""
    private var lastAppliedTarget: InitialReaderTarget? = null
    private var bookmarksJob: Job? = null
    private var highlightsJob: Job? = null
    private var preloadJob: Job? = null

    fun setBookInfo(bookId: Int, format: String) {
        this.bookId = bookId
        this.format = format
    }

    fun getBookId() = bookId
    fun getFormat() = format

    /**
     * Загружает книгу, возвращает обновлённый state.
     */
    suspend fun loadBook(
        filePath: String,
        bId: Int,
        fmt: String,
        state: ReaderState,
        stateFlow: MutableStateFlow<ReaderState>,
        scope: CoroutineScope,
        initialTarget: InitialReaderTarget? = null
    ): ReaderState {
        Log.d("ReaderNav", "loadBook: path=$filePath, id=$bId, format=$fmt")
        if (state.book?.filePath == filePath && !state.isLoading) {
            if (initialTarget != null && initialTarget.chapterIndex >= 0 && initialTarget != lastAppliedTarget) {
                lastAppliedTarget = initialTarget
                stateFlow.update {
                    it.copy(
                        currentChapter = initialTarget.chapterIndex.coerceIn(0, (state.book.chapters.size - 1).coerceAtLeast(0)),
                        textOffset = initialTarget.textOffset.coerceAtLeast(0),
                        scrollY = initialTarget.scrollPosition.coerceAtLeast(0),
                        scrollOffset = 0,
                        pageCurrent = initialTarget.pageIndex.coerceAtLeast(0),
                        positionRestored = true,
                        lastPositionRestoreTrigger = System.currentTimeMillis()
                    )
                }
            }
            Log.d("ReaderNav", "loadBook: Book already loaded, skipping")
            return stateFlow.value
        }

        bookId = bId
        format = fmt
        lastAppliedTarget = initialTarget
        cancelPendingJobs()

        stateFlow.update {
            it.copy(
                book = null,
                chapterBlocks = emptyMap(),
                chapterPages = emptyMap(),
                pageVersions = emptyMap(),
                chapterTitlesExtracted = emptyMap(),
                bookmarks = emptyList(),
                highlights = emptyList(),
                activeSelection = null,
                activeHighlightForEdit = null,
                showHighlightEditor = false,
                isLoading = true,
                positionRestored = false,
                error = null
            )
        }

        Log.d("ReaderNav", "loadBook: STEP 1 - parsing book")
        val book = try {
            bookParser.parse(filePath, fmt, bId)
        } catch (e: Exception) {
            Log.e("ReaderNav", "loadBook: parse failed", e)
            stateFlow.update {
                it.copy(
                    isLoading = false,
                    error = "Ошибка открытия книги: ${e.localizedMessage ?: "неизвестная ошибка"}"
                )
            }
            return stateFlow.value
        }

        if (book == null) {
            stateFlow.update { it.copy(isLoading = false, error = "Не удалось открыть файл книги") }
            return stateFlow.value
        }
        Log.d("ReaderNav", "loadBook: STEP 2 - parsed OK, chapters=${book.chapters.size}")

        stateFlow.update { it.copy(book = book) }

        val chapterLengths = book.chapters.map { chapter ->
            chapter.htmlContent.replace(Regex("<[^>]*>"), "").replace(Regex("\\s+"), " ").trim().length
        }
        val totalContentLength = chapterLengths.sumOf { it.toLong() }
        val initialPageEstimate = if (totalContentLength > 0)
            (totalContentLength / 600).toInt().coerceAtLeast(1) else 0
        stateFlow.update {
            it.copy(
                chapterLengths = chapterLengths,
                totalContentLength = totalContentLength,
                totalBookPages = initialPageEstimate
            )
        }

        // Load bookmarks
        bookmarksJob = scope.launch(Dispatchers.IO) {
            try {
                bookDataRepository.getBookmarksForBook(bId).collect { list ->
                    stateFlow.update { it.copy(bookmarks = list) }
                }
            } catch (e: Exception) {
                Log.e("ReaderNav", "loadBook: bookmarks flow failed", e)
            }
        }

        // Load highlights & quotes
        highlightsJob = scope.launch(Dispatchers.IO) {
            try {
                bookDataRepository.getHighlightsForBook(bId).collect { list ->
                    stateFlow.update { it.copy(highlights = list) }
                }
            } catch (e: Exception) {
                Log.e("ReaderNav", "loadBook: highlights flow failed", e)
            }
        }

        Log.d("ReaderNav", "loadBook: STEP 3 - restoring position")
        if (initialTarget != null && initialTarget.chapterIndex in book.chapters.indices) {
            stateFlow.update {
                it.copy(
                    currentChapter = initialTarget.chapterIndex,
                    textOffset = initialTarget.textOffset.coerceAtLeast(0),
                    scrollY = initialTarget.scrollPosition.coerceAtLeast(0),
                    scrollOffset = 0,
                    pageCurrent = initialTarget.pageIndex.coerceAtLeast(0),
                    positionRestored = true,
                    lastPositionRestoreTrigger = System.currentTimeMillis()
                )
            }
            val blocks = getBlocksSync(initialTarget.chapterIndex, stateFlow.value, stateFlow)
            if (blocks.isEmpty()) {
                skipPastEmptyChapters(initialTarget.chapterIndex, stateFlow)
            }
        } else {
            val pos = bookDataRepository.getReadingPosition(bId, fmt).first()
            if (pos != null && pos.chapterIndex in book.chapters.indices) {
                stateFlow.update {
                    it.copy(
                        currentChapter = pos.chapterIndex,
                        textOffset = pos.textOffset.coerceAtLeast(0),
                        scrollY = pos.scrollPosition.coerceAtLeast(0),
                        scrollOffset = pos.scrollOffset.coerceAtLeast(0),
                        pageCurrent = pos.pageIndex.coerceAtLeast(0),
                        positionRestored = true,
                        lastPositionRestoreTrigger = System.currentTimeMillis()
                    )
                }
                Log.d("ReaderNav", "loadBook: STEP 4 - loading chapter ${pos.chapterIndex}")
                val blocks = getBlocksSync(pos.chapterIndex, stateFlow.value, stateFlow)
                if (blocks.isEmpty()) {
                    skipPastEmptyChapters(pos.chapterIndex, stateFlow)
                }
            } else {
                stateFlow.update {
                    it.copy(
                        currentChapter = 0,
                        textOffset = 0,
                        scrollY = 0,
                        scrollOffset = 0,
                        pageCurrent = 0,
                        positionRestored = true,
                        lastPositionRestoreTrigger = System.currentTimeMillis()
                    )
                }
                Log.d("ReaderNav", "loadBook: STEP 4 - loading chapter 0")
                val blocks = getBlocksSync(0, stateFlow.value, stateFlow)
                if (blocks.isEmpty()) {
                    skipPastEmptyChapters(0, stateFlow)
                }
            }
        }

        Log.d("ReaderNav", "loadBook: STEP 5 - setting isLoading=false")
        stateFlow.update { it.copy(isLoading = false) }

        // Preload adjacent chapters in background (current ± 2)
        preloadJob = scope.launch(Dispatchers.IO) {
            try {
                val currentCh = stateFlow.value.currentChapter
                val from = (currentCh - 2).coerceAtLeast(0)
                val to = (currentCh + 2).coerceAtMost(book.chapters.size - 1)
                val jobs = mutableListOf<Job>()
                for (i in from..to) {
                    if (i == currentCh) continue
                    jobs.add(launch {
                        getBlocksSync(i, stateFlow.value, stateFlow)
                    })
                }
                jobs.joinAll()
            } catch (e: Exception) {
                Log.e("ReaderNav", "loadBook: preload background failed", e)
            }
        }

        return stateFlow.value
    }

    fun goToChapter(index: Int, state: ReaderState, stateFlow: MutableStateFlow<ReaderState>, resetPosition: Boolean = true): ReaderState {
        val book = state.book ?: return state
        if (index < 0 || index >= book.chapters.size) return state

        stateFlow.update {
            it.copy(
                currentChapter = index,
                scrollY = if (resetPosition) 0 else state.scrollY,
                pageCurrent = if (resetPosition) 0 else state.pageCurrent,
                textOffset = if (resetPosition) 0 else state.textOffset,
                scrollOffset = if (resetPosition) 0 else state.scrollOffset,
                lastPositionRestoreTrigger = if (resetPosition) System.currentTimeMillis() else state.lastPositionRestoreTrigger,
                positionRestored = true,
                activeSelection = null,
                activeHighlightForEdit = null
            )
        }
        return stateFlow.value
    }

    fun nextChapter(state: ReaderState): Int {
        val next = state.currentChapter + 1
        val book = state.book ?: return -1
        return if (next < book.chapters.size) next else -1
    }

    fun previousChapter(state: ReaderState): Int {
        val prev = state.currentChapter - 1
        return if (prev >= 0) prev else -1
    }

    /**
     * Если стартовая глава пуста (FB2-секция-обёртка без текста, EPUB-страница
     * только с обложкой и т.п.), переходит к ближайшей непустой главе.
     *
     * Раньше функция смотрела только в уже загруженные блоки, а при открытии
     * книги загружена лишь одна глава — поэтому пропуска не происходило,
     * и читалка «застревала» на пустой главе.
     */
    suspend fun skipPastEmptyChapters(startChapter: Int, stateFlow: MutableStateFlow<ReaderState>): Int {
        val book = stateFlow.value.book ?: return startChapter
        val target = findNearestNonEmptyChapter(startChapter, book.chapters.size) { index ->
            getBlocksSync(index, stateFlow.value, stateFlow).isNotEmpty()
        }
        if (target != startChapter && target >= 0) {
            Log.d("ReaderNav", "Skipped empty chapter $startChapter, moving to chapter $target")
            val movedBackward = target < startChapter
            stateFlow.update {
                it.copy(
                    currentChapter = target,
                    // Если вперёд непустых глав нет, встаём в конец предыдущей непустой главы.
                    textOffset = if (movedBackward) Int.MAX_VALUE / 2 else 0,
                    scrollY = 0, pageCurrent = 0, scrollOffset = 0,
                    positionRestored = true,
                    lastPositionRestoreTrigger = System.currentTimeMillis()
                )
            }
        }
        return if (target >= 0) target else startChapter
    }

    fun preloadChapter(index: Int, state: ReaderState, scope: CoroutineScope, stateFlow: MutableStateFlow<ReaderState>? = null) {
        val book = state.book ?: return
        if (index < 0 || index >= book.chapters.size) return
        if (state.chapterBlocks.containsKey(index)) return

        scope.launch(Dispatchers.IO) {
            getBlocksSync(index, state, stateFlow)
        }
    }

    suspend fun getBlocksSync(
        chapterIndex: Int,
        state: ReaderState,
        stateFlow: MutableStateFlow<ReaderState>?
    ): List<ContentBlock> {
        val cached = stateFlow?.value?.chapterBlocks?.get(chapterIndex) ?: state.chapterBlocks[chapterIndex]
        if (cached != null) return cached

        val book = stateFlow?.value?.book ?: state.book ?: return emptyList()
        val chapter = book.chapters.getOrNull(chapterIndex) ?: return emptyList()

        Log.d("ReaderNav", "START LOAD CHAPTER: $chapterIndex")
        return withContext(Dispatchers.IO) {
            val html = if (chapter.htmlContent.isBlank() && chapter.contentId.isNotBlank()) {
                bookParser.loadChapterContent(book.filePath, chapter, bookId, format)
            } else {
                chapter.htmlContent
            }

            val blocks = HtmlBlockParser.parse(html)
            Log.d("ReaderNav", "LOAD CHAPTER SUCCESS: $chapterIndex, blocks count: ${blocks.size}")

            val extractedTitle = HtmlBlockParser.extractFirstTitle(blocks)

            stateFlow?.update {
                val titles = it.chapterTitlesExtracted.toMutableMap()
                if (extractedTitle != null) {
                    titles[chapterIndex] = extractedTitle
                } else if (blocks.isEmpty()) {
                    titles[chapterIndex] = ""
                }
                it.copy(
                    chapterBlocks = it.chapterBlocks + (chapterIndex to blocks),
                    chapterPages = it.chapterPages,
                    chapterTitlesExtracted = titles
                )
            }
            blocks
        }
    }

    fun cancelPendingJobs() {
        bookmarksJob?.cancel()
        bookmarksJob = null
        highlightsJob?.cancel()
        highlightsJob = null
        preloadJob?.cancel()
        preloadJob = null
    }
}
