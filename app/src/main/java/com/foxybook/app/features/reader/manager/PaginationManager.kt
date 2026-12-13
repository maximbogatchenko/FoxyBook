package com.foxybook.app.features.reader.manager

import android.util.Log
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import com.foxybook.app.core.models.ReaderSettings
import com.foxybook.app.core.reader.ContentBlock
import com.foxybook.app.core.reader.TextPaginator
import com.foxybook.app.features.reader.ReaderState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PaginationManager {
    private val paginationJobMap = mutableMapOf<Int, Job>()
    /** Версия вёрстки, под которую запущена активная задача главы. */
    private val paginationJobVersion = mutableMapOf<Int, Int>()
    private val paginationMutex = Mutex()
    private var lastPageRefreshTime = 0L

    /** Типографика, под которую последний раз свёрстана текущая книга. */
    private var lastPaginatedTypography: ReaderSettings? = null

    fun updateDimensions(
        width: Int, height: Int, textMeasurer: TextMeasurer, density: Density,
        state: ReaderState
    ): ReaderState {
        // Повторная вёрстка нужна не только при смене размера страницы, но и при
        // изменении типографики: иначе страницы остаются старой вёрстки, а текст
        // рисуется новым шрифтом (обрезается и не лечится пользователем).
        val current = state.settings
        val typographyChanged = lastPaginatedTypography?.let {
            it.fontSize != current.fontSize ||
                it.lineHeight != current.lineHeight ||
                it.margins != current.margins
        } ?: true
        val sizeChanged = state.pageWidth != width || state.pageHeight != height

        if (!sizeChanged && !typographyChanged) return state

        lastPaginatedTypography = current
        cancelAllJobs()
        Log.d("ReaderNav", "updateDimensions: width=$width, height=$height, sizeChanged=$sizeChanged, typographyChanged=$typographyChanged")
        return state.copy(
            pageWidth = width,
            pageHeight = height,
            textMeasurer = textMeasurer,
            density = density,
            paginationVersion = state.paginationVersion + 1
        )
    }

    fun paginateChapter(
        index: Int, state: ReaderState, scope: CoroutineScope,
        getBlocks: suspend (Int) -> List<ContentBlock>,
        stateFlow: MutableStateFlow<ReaderState>? = null
    ) {
        val book = state.book ?: return
        if (index < 0 || index >= book.chapters.size) return
        if (state.pageWidth <= 0 || state.pageHeight <= 0) return

        val targetVersion = state.paginationVersion
        val cachedVersion = state.pageVersions.getOrDefault(index, -1)
        if (state.chapterPages.containsKey(index) && cachedVersion == targetVersion) return

        val tm = state.textMeasurer ?: return
        val den = state.density ?: return
        val settingsSnapshot = state.settings
        val widthSnapshot = state.pageWidth
        val heightSnapshot = state.pageHeight

        // Уже идёт вёрстка этой главы под ту же версию — не перезапускаем её.
        // Раньше каждый повторный запрос отменял задачу, и при частых рекомпозициях
        // глава могла долго не свёрстываться.
        val running = paginationJobMap[index]
        if (running != null && running.isActive && paginationJobVersion[index] == targetVersion) return

        Log.d("ReaderNav", "PAGINATION START: $index (v=$targetVersion)")
        running?.cancel()
        paginationJobVersion[index] = targetVersion
        paginationJobMap[index] = scope.launch(Dispatchers.Default) {
            val blocks = getBlocks(index)

            if (blocks.isEmpty()) {
                Log.d("ReaderNav", "PAGINATION SKIP $index: blocks not loaded yet")
                return@launch
            }

            // TextMeasurer использует внутренний кэш раскладок, не рассчитанный на гонку потоков.
            val pages = paginationMutex.withLock {
                if (stateFlow != null && stateFlow.value.paginationVersion != targetVersion) {
                    return@launch
                }
                TextPaginator.paginate(
                    blocks = blocks,
                    chapterIndex = index,
                    pageWidthPx = widthSnapshot,
                    pageHeightPx = heightSnapshot,
                    settings = settingsSnapshot,
                    textMeasurer = tm,
                    density = den
                )
            }
            Log.d("ReaderNav", "PAGINATION DONE: $index (pages=${pages.size}, v=$targetVersion)")

            if (stateFlow != null) {
                stateFlow.update {
                    if (it.paginationVersion != targetVersion) return@update it
                    val newPages = it.chapterPages + (index to pages)
                    val isCurrentChapter = index == it.currentChapter
                    val newPageCount = pages.size
                    val clampedCurrent = if (isCurrentChapter && newPageCount > 0) {
                        it.pageCurrent.coerceIn(0, newPageCount - 1)
                    } else {
                        it.pageCurrent
                    }
                    it.copy(
                        chapterPages = newPages,
                        pageVersions = it.pageVersions + (index to targetVersion),
                        pageTotal = if (isCurrentChapter && pages.isNotEmpty()) pages.size else it.pageTotal,
                        pageCurrent = clampedCurrent
                    )
                }
                refreshTotalBookPages(stateFlow.value, stateFlow)
            }
        }
    }

    suspend fun paginateChapterSync(
        index: Int, state: ReaderState, stateFlow: MutableStateFlow<ReaderState>,
        getBlocks: suspend (Int) -> List<ContentBlock>
    ) {
        val book = state.book ?: return
        if (index < 0 || index >= book.chapters.size) return
        if (state.pageWidth <= 0 || state.pageHeight <= 0) return
        val targetVersion = state.paginationVersion
        val cachedVersion = state.pageVersions.getOrDefault(index, -1)
        if (state.chapterPages.containsKey(index) && cachedVersion == targetVersion) return

        val tm = state.textMeasurer ?: return
        val den = state.density ?: return

        Log.d("ReaderNav", "PAGINATION SYNC START: $index (v=$targetVersion)")
        val blocks = getBlocks(index)
        if (blocks.isEmpty()) return
        val pages = paginationMutex.withLock {
            if (stateFlow.value.paginationVersion != targetVersion) return
            TextPaginator.paginate(
                blocks = blocks,
                chapterIndex = index,
                pageWidthPx = state.pageWidth,
                pageHeightPx = state.pageHeight,
                settings = state.settings,
                textMeasurer = tm,
                density = den
            )
        }
        Log.d("ReaderNav", "PAGINATION SYNC DONE: $index (pages=${pages.size}, v=$targetVersion)")

        stateFlow.update {
            if (it.paginationVersion != targetVersion) return@update it
            val newPages = it.chapterPages + (index to pages)
            val isCurrentChapter = index == it.currentChapter
            val newPageCount = pages.size
            val clampedCurrent = if (isCurrentChapter && newPageCount > 0) {
                it.pageCurrent.coerceIn(0, newPageCount - 1)
            } else {
                it.pageCurrent
            }
            it.copy(
                chapterPages = newPages,
                pageVersions = it.pageVersions + (index to targetVersion),
                pageTotal = if (isCurrentChapter && pages.isNotEmpty()) pages.size else it.pageTotal,
                pageCurrent = clampedCurrent
            )
        }
    }

    /** Сбрасывает состояние — вызывать при загрузке новой книги. */
    fun resetLock() {
        lastPageRefreshTime = 0L
        lastPaginatedTypography = null
        cancelAllJobs()
    }

    fun ensurePaginated(
        chapterIndex: Int, state: ReaderState, scope: CoroutineScope,
        getBlocks: suspend (Int) -> List<ContentBlock>,
        stateFlow: MutableStateFlow<ReaderState>? = null
    ) {
        val textMeasurer = state.textMeasurer
        val density = state.density
        val cachedVersion = state.pageVersions.getOrDefault(chapterIndex, -1)

        if (textMeasurer != null && density != null &&
            state.pageWidth > 0 && state.pageHeight > 0 &&
            !(state.chapterPages.containsKey(chapterIndex) && cachedVersion == state.paginationVersion)
        ) {
            Log.d("ReaderNav", "ensurePaginated: Requesting pagination for chapter $chapterIndex")
            paginateChapter(chapterIndex, state, scope, getBlocks, stateFlow)
        }
    }

    fun refreshTotalBookPages(state: ReaderState, stateFlow: MutableStateFlow<ReaderState>): ReaderState {
        val now = System.currentTimeMillis()
        if (now - lastPageRefreshTime < 800 && !state.isCalculatingPages) return state
        lastPageRefreshTime = now

        val book = state.book ?: run {
            stateFlow.update { it.copy(isCalculatingPages = false) }
            return state
        }

        if (state.chapterPages.isEmpty()) {
            stateFlow.update { it.copy(isCalculatingPages = false) }
            return state
        }

        var totalChars = 0L
        var totalPages = 0
        var paginatedChapters = 0

        for ((chIndex, pages) in state.chapterPages) {
            totalPages += pages.size
            paginatedChapters++
            if (chIndex < state.chapterLengths.size) {
                totalChars += state.chapterLengths[chIndex]
            }
        }

        if (totalPages == 0) {
            stateFlow.update { it.copy(isCalculatingPages = false) }
            return state
        }

        val bookPages = if (totalChars > 0) {
            if (paginatedChapters >= book.chapters.size) {
                totalPages
            } else {
                val avgCharsPerPage = totalChars.toDouble() / totalPages
                (state.totalContentLength / avgCharsPerPage).toInt().coerceAtLeast(totalPages)
            }
        } else {
            (totalPages.toDouble() * book.chapters.size / paginatedChapters).toInt().coerceAtLeast(totalPages)
        }

        val updated = state.copy(totalBookPages = bookPages, isCalculatingPages = false)
        stateFlow.update { updated }

        return updated
    }

    fun cancelAllJobs() {
        paginationJobMap.values.forEach { it.cancel() }
        paginationJobMap.clear()
        paginationJobVersion.clear()
    }
}
