package com.foxybook.app.features.reader

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foxybook.app.core.database.BookDataRepository
import com.foxybook.app.core.datastore.DataStoreManager
import com.foxybook.app.core.models.Bookmark
import com.foxybook.app.core.models.HighlightColor
import com.foxybook.app.core.models.ReaderMode
import com.foxybook.app.core.models.ReaderSettings
import com.foxybook.app.core.models.TextHighlight
import com.foxybook.app.core.reader.BookParser
import com.foxybook.app.core.reader.ContentBlock
import com.foxybook.app.core.tts.TtsManager
import com.foxybook.app.features.reader.manager.ChapterNavigationManager
import com.foxybook.app.features.reader.manager.PaginationManager
import com.foxybook.app.features.reader.manager.ReadingPositionManager
import com.foxybook.app.features.reader.manager.SearchManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReaderViewModel(
    private val bookParser: BookParser,
    private val dataStoreManager: DataStoreManager,
    private val bookDataRepository: BookDataRepository,
    private val application: Application
) : ViewModel() {

    private val _state = MutableStateFlow(ReaderState())
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    val ttsManager = TtsManager(application)

    // ─── Managers ───
    val positionManager = ReadingPositionManager(bookDataRepository, dataStoreManager)
    val chapterManager = ChapterNavigationManager(bookParser, bookDataRepository)
    val paginationManager = PaginationManager()
    val searchManager = SearchManager()

    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        viewModelScope.launch {
            ttsManager.state.collect { ttsState ->
                _state.update {
                    it.copy(
                        isSpeaking = ttsState.isSpeaking,
                        isPaused = ttsState.isPaused,
                        availableVoices = ttsState.availableVoices,
                        availableLanguages = ttsState.availableLanguages,
                        currentEngine = ttsState.currentEngine,
                        availableEngines = ttsState.availableEngines,
                        sleepTimerRemainingSeconds = ttsState.sleepTimerRemainingSeconds
                    )
                }
            }
        }

        viewModelScope.launch {
            dataStoreManager.readerSettings.collect { settings ->
                val prevEngine = _state.value.settings.ttsEngine
                _state.update { it.copy(settings = settings) }
                if (settings.ttsEngine != null && prevEngine == null) {
                    ttsManager.switchEngine(settings.ttsEngine)
                }
            }
        }

        ttsManager.onBlockCompleted = {
            viewModelScope.launch {
                val s = _state.value
                val nextBlock = s.currentTtsBlockIndex + 1
                speakBlock(s.currentTtsChapter, nextBlock)
            }
        }
        ttsManager.onCommand = { cmd ->
            when (cmd) {
                "RESUME" -> onEvent(ReaderEvent.ResumeTts)
                "PAUSE" -> onEvent(ReaderEvent.PauseTts)
                "STOP" -> onEvent(ReaderEvent.StopTts)
                "NEXT" -> {
                    val s = _state.value
                    speakBlock(s.currentTtsChapter, s.currentTtsBlockIndex + 1)
                }
                "PREV" -> {
                    val s = _state.value
                    speakBlock(s.currentTtsChapter, s.currentTtsBlockIndex - 1)
                }
            }
        }
    }

    override fun onCleared() {
        positionManager.stopSaveJob()

        val bookId = chapterManager.getBookId()
        val format = chapterManager.getFormat()
        if (bookId >= 0 && _state.value.book != null && !_state.value.isLoading && _state.value.positionRestored) {
            positionManager.savePositionNow(bookId, format, _state, saveScope)
        }

        chapterManager.cancelPendingJobs()
        paginationManager.cancelAllJobs()
        searchManager.cancelAllJobs()
        bookParser.clearCaches()
        ttsManager.destroy()
        super.onCleared()
    }

    fun onEvent(event: ReaderEvent) {
        when (event) {
            // ─── Book Loading ───
            is ReaderEvent.LoadBook -> {
                paginationManager.resetLock()
                chapterManager.setBookInfo(event.bookId, event.format)
                viewModelScope.launch(Dispatchers.IO) {
                    chapterManager.loadBook(
                        filePath = event.filePath,
                        bId = event.bookId,
                        fmt = event.format,
                        state = _state.value,
                        stateFlow = _state,
                        scope = viewModelScope,
                        initialTarget = event.initialTarget
                    )
                    _state.update { positionManager.updateReadingPercentage(it) }
                }
            }

            // ─── Chapter Navigation ───
            is ReaderEvent.ChapterChanged -> {
                val newState = chapterManager.goToChapter(event.index, _state.value, _state, event.resetPosition)
                _state.update { newState }
                viewModelScope.launch(Dispatchers.IO) {
                    chapterManager.getBlocksSync(event.index, _state.value, _state)
                    chapterManager.preloadChapter(event.index + 1, _state.value, viewModelScope, _state)
                    chapterManager.preloadChapter(event.index - 1, _state.value, viewModelScope, _state)
                    if (_state.value.pageWidth > 0 && _state.value.pageHeight > 0 &&
                        ReaderMode.safeValueOf(_state.value.settings.readerMode) == ReaderMode.HORIZONTAL
                    ) {
                        val tm = _state.value.textMeasurer
                        val den = _state.value.density
                        if (tm != null && den != null) {
                            withContext(Dispatchers.Default) {
                                paginationManager.paginateChapterSync(event.index, _state.value, _state) { getBlocks(it) }
                                paginationManager.paginateChapterSync(event.index + 1, _state.value, _state) { getBlocks(it) }
                                paginationManager.paginateChapterSync(event.index - 1, _state.value, _state) { getBlocks(it) }
                            }
                        }
                    }
                }
                _state.update { positionManager.updateReadingPercentage(it) }
                if (event.resetPosition) {
                    positionManager.requestSaveImmediate(
                        chapterManager.getBookId(), chapterManager.getFormat(), _state.value, viewModelScope
                    )
                }
            }
            is ReaderEvent.NextChapter -> {
                val next = chapterManager.nextChapter(_state.value)
                if (next >= 0) onEvent(ReaderEvent.ChapterChanged(next))
            }
            is ReaderEvent.PreviousChapter -> {
                val prev = chapterManager.previousChapter(_state.value)
                if (prev >= 0) onEvent(ReaderEvent.ChapterChanged(prev))
            }

            // ─── Scroll / Page ───
            is ReaderEvent.ScrollProgress -> {
                val updated = positionManager.trackScroll(event.percentage, event.blockIndex, event.scrollOffset, event.offset, _state.value)
                _state.update { updated }
                _state.update { positionManager.updateReadingPercentage(it) }
                positionManager.debounceScrollSave(
                    chapterManager.getBookId(), chapterManager.getFormat(), _state, viewModelScope
                )
            }
            is ReaderEvent.PageInfo -> {
                val updated = positionManager.trackPageInfo(event.current, event.total, event.offset, _state.value)
                _state.update { updated }
                _state.update { positionManager.updateReadingPercentage(it) }
                if (!positionManager.isProgrammaticScroll) {
                    positionManager.requestSaveImmediate(
                        chapterManager.getBookId(), chapterManager.getFormat(), _state.value, viewModelScope
                    )
                }
            }

            // ─── Dimensions / Pagination ───
            is ReaderEvent.UpdatePageDimensions -> {
                val updated = paginationManager.updateDimensions(event.width, event.height, event.textMeasurer, event.density, _state.value)
                _state.update { updated }
                val s = _state.value
                if (s.pageWidth > 0 && s.pageHeight > 0) {
                    paginationManager.paginateChapter(s.currentChapter, s, viewModelScope, { getBlocks(it) }, _state)
                    paginationManager.paginateChapter(s.currentChapter + 1, s, viewModelScope, { getBlocks(it) }, _state)
                    paginationManager.paginateChapter(s.currentChapter - 1, s, viewModelScope, { getBlocks(it) }, _state)
                }
            }

            // ─── Settings ───
            is ReaderEvent.FontSizeChanged -> {
                updateSettings { it.copy(fontSize = event.size) }
                requestRepagination(_state.value)
            }
            is ReaderEvent.LineHeightChanged -> {
                updateSettings { it.copy(lineHeight = event.height) }
                requestRepagination(_state.value)
            }
            is ReaderEvent.MarginsChanged -> {
                updateSettings { it.copy(margins = event.margins) }
                requestRepagination(_state.value)
            }
            ReaderEvent.ToggleProgressDisplay -> updateSettings { it.copy(showProgressAsPercentage = !it.showProgressAsPercentage) }
            is ReaderEvent.ReaderModeChanged -> {
                updateSettings { it.copy(readerMode = event.mode.name) }
                _state.update {
                    it.copy(
                        activeSelection = null,
                        activeHighlightForEdit = null,
                        positionRestored = true,
                        lastPositionRestoreTrigger = System.currentTimeMillis()
                    )
                }
                requestRepagination(_state.value)
                savePositionNow()
            }
            is ReaderEvent.ReaderThemeChanged -> updateSettings { it.copy(readerTheme = event.theme.name) }

            // ─── UI Toggles ───
            is ReaderEvent.ToggleSettings -> _state.update {
                it.copy(showSettings = !it.showSettings, showChapters = false, showBookmarks = false, showTtsControls = false)
            }
            is ReaderEvent.ToggleChapters -> _state.update {
                it.copy(showChapters = !it.showChapters, showSettings = false, showBookmarks = false)
            }
            is ReaderEvent.ToggleBookmarks -> _state.update {
                val next = !it.showBookmarks
                it.copy(showBookmarks = next, showChapters = next, showSettings = false)
            }
            is ReaderEvent.ToggleImmersive -> _state.update {
                it.copy(
                    isImmersive = !it.isImmersive,
                    activeSelection = null,
                    activeHighlightForEdit = null
                )
            }

            // ─── Bookmarks ───
            is ReaderEvent.AddBookmark -> addBookmark(event.preview)
            is ReaderEvent.RemoveBookmark -> removeBookmark(event.bookmark)
            is ReaderEvent.GoToBookmark -> goToBookmark(event.bookmark)

            // ─── Text Selection, Highlights & Quotes ───
            is ReaderEvent.SelectTextRange -> selectTextRange(event.chapterIndex, event.blockIndex, event.startChar, event.endChar)
            ReaderEvent.ClearTextSelection -> _state.update {
                it.copy(activeSelection = null, activeHighlightForEdit = null)
            }
            ReaderEvent.ExpandSelectionSentence -> expandSelection { full, start, end ->
                ReaderHighlightHelpers.expandToSentence(full, start, end)
            }
            ReaderEvent.ExpandSelectionParagraph -> expandSelection { full, _, _ ->
                0 to full.length
            }
            ReaderEvent.ExpandSelectionWordLeft -> expandSelection { full, start, end ->
                ReaderHighlightHelpers.expandWordLeft(full, start) to end
            }
            ReaderEvent.ExpandSelectionWordRight -> expandSelection { full, start, end ->
                start to ReaderHighlightHelpers.expandWordRight(full, end)
            }
            is ReaderEvent.ApplyHighlightColor -> applyHighlightColorFromSelection(event.color)
            ReaderEvent.OpenQuoteEditorFromSelection -> openQuoteEditorFromSelection()
            is ReaderEvent.SelectExistingHighlight -> _state.update {
                it.copy(activeSelection = null, activeHighlightForEdit = event.highlight)
            }
            is ReaderEvent.ChangeExistingHighlightColor -> changeExistingHighlightColor(event.highlight, event.color)
            is ReaderEvent.OpenQuoteEditorForHighlight -> openQuoteEditorForHighlight(event.highlight)
            is ReaderEvent.SaveHighlightEditor -> saveHighlightEditor(event.color, event.note, event.tag, event.isQuoteBookmark)
            ReaderEvent.DismissHighlightEditor -> _state.update {
                it.copy(showHighlightEditor = false, highlightEditor = null)
            }
            is ReaderEvent.DeleteHighlight -> deleteHighlight(event.highlight)
            is ReaderEvent.GoToHighlight -> goToHighlight(event.highlight)

            // ─── TTS ───
            ReaderEvent.ToggleTtsControls -> _state.update {
                it.copy(showTtsControls = !it.showTtsControls, isSelectingTtsStartPosition = false)
            }
            ReaderEvent.StartTtsSelection -> viewModelScope.launch {
                _state.update { it.copy(showTtsControls = false, showSettings = false) }
                delay(400)
                _state.update { it.copy(isSelectingTtsStartPosition = true) }
            }
            ReaderEvent.CancelTtsSelection -> _state.update {
                it.copy(isSelectingTtsStartPosition = false, showTtsControls = true)
            }
            is ReaderEvent.StartTts -> {
                val ch = event.chapterIndex ?: _state.value.currentChapter
                val bl = event.blockIndex ?: if (ch == _state.value.currentChapter) {
                    calculateCurrentBlockIndex()
                } else 0
                speakBlock(ch, bl)
                _state.update { it.copy(isSelectingTtsStartPosition = false) }
            }
            ReaderEvent.PauseTts -> ttsManager.pause()
            ReaderEvent.ResumeTts -> {
                val s = _state.value
                speakBlock(s.currentTtsChapter, s.currentTtsBlockIndex)
            }
            ReaderEvent.StopTts -> {
                ttsManager.stop()
                _state.update { it.copy(currentTtsChapter = -1, currentTtsBlockIndex = -1) }
            }
            is ReaderEvent.SetTtsRate -> {
                updateSettings { it.copy(ttsRate = event.rate) }
                restartTtsBlockIfActive()
            }
            is ReaderEvent.SetTtsPitch -> {
                updateSettings { it.copy(ttsPitch = event.pitch) }
                restartTtsBlockIfActive()
            }
            is ReaderEvent.SetTtsLanguage -> {
                updateSettings { it.copy(ttsLanguage = event.language, ttsVoice = null) }
                restartTtsBlockIfActive()
            }
            is ReaderEvent.SetTtsVoice -> {
                updateSettings { it.copy(ttsVoice = event.voiceId) }
                restartTtsBlockIfActive()
            }
            is ReaderEvent.SetTtsEngine -> {
                updateSettings { it.copy(ttsEngine = event.packageName, ttsVoice = null, ttsLanguage = null) }
                ttsManager.switchEngine(event.packageName)
            }

            // ─── Brightness ───
            is ReaderEvent.SetBrightness -> updateSettings { it.copy(brightness = event.brightness) }
            ReaderEvent.ResetBrightness -> updateSettings { it.copy(brightness = -1f) }

            // ─── Sleep Timer ───
            is ReaderEvent.SetSleepTimer -> ttsManager.setSleepTimer(event.minutes)
            ReaderEvent.CancelSleepTimer -> ttsManager.cancelSleepTimer()

            // ─── Search ───
            ReaderEvent.ToggleSearch -> _state.update {
                it.copy(isSearchVisible = !it.isSearchVisible, searchResults = emptyList(), searchQuery = "", searchCurrentIndex = -1)
            }
            is ReaderEvent.SearchQueryChanged -> searchManager.performSearch(
                query = event.query,
                state = _state.value,
                getBlocks = ::getBlocks,
                stateFlow = _state,
                scope = viewModelScope
            )
            is ReaderEvent.SelectSearchResult -> {
                viewModelScope.launch {
                    searchManager.goToSearchResult(event.index, _state.value, _state, ::getBlocks)
                    _state.update { positionManager.updateReadingPercentage(it) }
                }
            }
            ReaderEvent.NextSearchResult -> searchManager.navigateSearchResults(
                direction = 1,
                state = _state.value,
                stateFlow = _state,
                getBlocks = ::getBlocks,
                scope = viewModelScope
            )
            ReaderEvent.PreviousSearchResult -> searchManager.navigateSearchResults(
                direction = -1,
                state = _state.value,
                stateFlow = _state,
                getBlocks = ::getBlocks,
                scope = viewModelScope
            )
        }
    }

    // ─── Content Access ───

    suspend fun getBlocks(chapterIndex: Int): List<ContentBlock> {
        val cached = _state.value.chapterBlocks[chapterIndex]
        if (cached != null) return cached
        return chapterManager.getBlocksSync(chapterIndex, _state.value, _state)
    }

    fun ensurePaginated(chapterIndex: Int) {
        paginationManager.ensurePaginated(chapterIndex, _state.value, viewModelScope, ::getBlocks, _state)
    }

    /**
     * Подгружает (и в режиме страниц — свёрстывает) соседние главы вокруг [center],
     * пропуская пустые. Раньше загружалось фиксированное окно ±3 главы: если подряд
     * шли пустые главы (FB2-секции-обёртки, служебные EPUB-страницы), у пейджера/списка
     * не было следующей страницы, и переход на следующую главу не происходил.
     */
    suspend fun ensureNeighborChapters(
        center: Int,
        forwardNonEmpty: Int = 2,
        backwardNonEmpty: Int = 1,
        maxScan: Int = 64
    ) {
        val book = _state.value.book ?: return
        val size = book.chapters.size
        if (size == 0) return
        val paginate = ReaderMode.safeValueOf(_state.value.settings.readerMode) == ReaderMode.HORIZONTAL

        suspend fun load(index: Int): Boolean {
            val blocks = getBlocks(index)
            if (blocks.isNotEmpty() && paginate) ensurePaginated(index)
            return blocks.isNotEmpty()
        }

        if (center in 0 until size) load(center)

        var found = 0
        var scanned = 0
        var ch = center + 1
        while (ch < size && found < forwardNonEmpty && scanned < maxScan) {
            if (load(ch)) found++
            ch++
            scanned++
        }

        found = 0
        scanned = 0
        ch = center - 1
        while (ch >= 0 && found < backwardNonEmpty && scanned < maxScan) {
            if (load(ch)) found++
            ch--
            scanned++
        }
    }

    // ─── Text Selection & Highlights ───

    private fun selectTextRange(chapterIndex: Int, blockIndex: Int, startChar: Int, endChar: Int) {
        val block = _state.value.chapterBlocks[chapterIndex]?.getOrNull(blockIndex) ?: return
        val fullText = ReaderHighlightHelpers.blockEditableText(block)
        if (fullText.isEmpty()) return

        val safeStart = startChar.coerceIn(0, fullText.length)
        val safeEnd = endChar.coerceIn(0, fullText.length)
        val from = minOf(safeStart, safeEnd)
        val to = maxOf(safeStart, safeEnd)
        if (to <= from) return

        val selectedText = fullText.substring(from, to).trim()
        if (selectedText.isEmpty()) return

        _state.update {
            it.copy(
                activeHighlightForEdit = null,
                activeSelection = ActiveTextSelection(
                    chapterIndex = chapterIndex,
                    blockIndex = blockIndex,
                    startChar = from,
                    endChar = to,
                    selectedText = fullText.substring(from, to),
                    blockFullText = fullText
                )
            )
        }
    }

    private fun expandSelection(transform: (String, Int, Int) -> Pair<Int, Int>) {
        val current = _state.value.activeSelection ?: return
        val (rawStart, rawEnd) = transform(current.blockFullText, current.startChar, current.endChar)
        val start = rawStart.coerceIn(0, current.blockFullText.length)
        val end = rawEnd.coerceIn(start, current.blockFullText.length)
        if (end <= start) return
        _state.update {
            it.copy(
                activeSelection = current.copy(
                    startChar = start,
                    endChar = end,
                    selectedText = current.blockFullText.substring(start, end)
                )
            )
        }
    }

    private fun buildHighlightFromSelection(
        sel: ActiveTextSelection,
        color: HighlightColor,
        note: String,
        tag: String,
        isQuoteBookmark: Boolean
    ): TextHighlight? {
        val s = _state.value
        val book = s.book ?: return null
        val blocks = s.chapterBlocks[sel.chapterIndex] ?: emptyList()
        val offset = ReaderHighlightHelpers.computeChapterTextOffset(blocks, sel.blockIndex, sel.startChar)
        val chapterTitle = resolveChapterTitle(sel.chapterIndex)
        val now = System.currentTimeMillis()
        return TextHighlight(
            bookId = chapterManager.getBookId(),
            bookTitle = book.title,
            bookAuthor = book.author,
            bookFormat = chapterManager.getFormat(),
            bookFilePath = book.filePath,
            chapterIndex = sel.chapterIndex,
            chapterTitle = chapterTitle,
            blockIndex = sel.blockIndex,
            startChar = sel.startChar,
            endChar = sel.endChar,
            selectedText = sel.selectedText.trim(),
            color = color.key,
            note = note.trim(),
            tag = tag.trim(),
            isQuoteBookmark = isQuoteBookmark,
            pageIndex = s.pageCurrent,
            scrollPosition = sel.blockIndex,
            scrollOffset = 0,
            textOffset = offset,
            createdAt = now,
            updatedAt = now
        )
    }

    private fun applyHighlightColorFromSelection(color: HighlightColor) {
        val sel = _state.value.activeSelection ?: return
        val existing = _state.value.highlights.firstOrNull {
            it.chapterIndex == sel.chapterIndex &&
                it.blockIndex == sel.blockIndex &&
                it.startChar == sel.startChar &&
                it.endChar == sel.endChar
        }
        val item = if (existing != null) {
            existing.copy(color = color.key, updatedAt = System.currentTimeMillis())
        } else {
            buildHighlightFromSelection(sel, color, note = "", tag = "", isQuoteBookmark = false) ?: return
        }
        _state.update {
            val merged = (it.highlights.filterNot { h -> h.id == item.id } + item)
                .sortedWith(compareBy({ h -> h.chapterIndex }, { h -> h.blockIndex }, { h -> h.startChar }))
            it.copy(
                highlights = merged,
                activeSelection = null,
                activeHighlightForEdit = null
            )
        }
        viewModelScope.launch {
            bookDataRepository.upsertHighlight(item)
        }
    }

    private fun openQuoteEditorFromSelection() {
        val sel = _state.value.activeSelection ?: return
        val existing = _state.value.highlights.firstOrNull {
            it.chapterIndex == sel.chapterIndex &&
                it.blockIndex == sel.blockIndex &&
                it.startChar == sel.startChar &&
                it.endChar == sel.endChar
        }
        val editorState = if (existing != null) {
            HighlightEditorState(
                existingHighlightId = existing.id,
                chapterIndex = existing.chapterIndex,
                blockIndex = existing.blockIndex,
                startChar = existing.startChar,
                endChar = existing.endChar,
                selectedText = existing.selectedText,
                color = HighlightColor.safeValueOf(existing.color),
                note = existing.note,
                tag = existing.tag,
                isQuoteBookmark = true
            )
        } else {
            HighlightEditorState(
                chapterIndex = sel.chapterIndex,
                blockIndex = sel.blockIndex,
                startChar = sel.startChar,
                endChar = sel.endChar,
                selectedText = sel.selectedText.trim(),
                color = HighlightColor.YELLOW,
                note = "",
                tag = "",
                isQuoteBookmark = true
            )
        }
        _state.update {
            it.copy(
                highlightEditor = editorState,
                showHighlightEditor = true,
                activeSelection = null,
                activeHighlightForEdit = null
            )
        }
    }

    private fun openQuoteEditorForHighlight(highlight: TextHighlight) {
        _state.update {
            it.copy(
                activeSelection = null,
                activeHighlightForEdit = null,
                highlightEditor = HighlightEditorState(
                    existingHighlightId = highlight.id,
                    chapterIndex = highlight.chapterIndex,
                    blockIndex = highlight.blockIndex,
                    startChar = highlight.startChar,
                    endChar = highlight.endChar,
                    selectedText = highlight.selectedText,
                    color = HighlightColor.safeValueOf(highlight.color),
                    note = highlight.note,
                    tag = highlight.tag,
                    isQuoteBookmark = highlight.isQuoteBookmark
                ),
                showHighlightEditor = true
            )
        }
    }

    private fun changeExistingHighlightColor(highlight: TextHighlight, color: HighlightColor) {
        val updated = highlight.copy(color = color.key, updatedAt = System.currentTimeMillis())
        _state.update {
            it.copy(
                highlights = it.highlights.map { h -> if (h.id == updated.id) updated else h },
                activeHighlightForEdit = updated
            )
        }
        viewModelScope.launch {
            bookDataRepository.upsertHighlight(updated)
        }
    }

    private fun saveHighlightEditor(
        color: HighlightColor,
        note: String,
        tag: String,
        isQuoteBookmark: Boolean
    ) {
        val editor = _state.value.highlightEditor ?: return
        val s = _state.value
        val book = s.book ?: return
        val existing = editor.existingHighlightId?.let { id -> s.highlights.firstOrNull { it.id == id } }
        val blocks = s.chapterBlocks[editor.chapterIndex] ?: emptyList()
        val offset = existing?.textOffset ?: ReaderHighlightHelpers.computeChapterTextOffset(
            blocks, editor.blockIndex, editor.startChar
        )
        val now = System.currentTimeMillis()
        val saved = if (existing != null) {
            existing.copy(
                color = color.key,
                note = note.trim(),
                tag = tag.trim(),
                isQuoteBookmark = isQuoteBookmark,
                updatedAt = now
            )
        } else {
            TextHighlight(
                bookId = chapterManager.getBookId(),
                bookTitle = book.title,
                bookAuthor = book.author,
                bookFormat = chapterManager.getFormat(),
                bookFilePath = book.filePath,
                chapterIndex = editor.chapterIndex,
                chapterTitle = resolveChapterTitle(editor.chapterIndex),
                blockIndex = editor.blockIndex,
                startChar = editor.startChar,
                endChar = editor.endChar,
                selectedText = editor.selectedText,
                color = color.key,
                note = note.trim(),
                tag = tag.trim(),
                isQuoteBookmark = isQuoteBookmark,
                pageIndex = s.pageCurrent,
                scrollPosition = editor.blockIndex,
                scrollOffset = 0,
                textOffset = offset,
                createdAt = now,
                updatedAt = now
            )
        }

        _state.update {
            val merged = (it.highlights.filterNot { h -> h.id == saved.id } + saved)
                .sortedWith(compareBy({ h -> h.chapterIndex }, { h -> h.blockIndex }, { h -> h.startChar }))
            it.copy(
                highlights = merged,
                showHighlightEditor = false,
                highlightEditor = null,
                activeSelection = null,
                activeHighlightForEdit = null
            )
        }
        viewModelScope.launch {
            bookDataRepository.upsertHighlight(saved)
        }
    }

    private fun deleteHighlight(highlight: TextHighlight) {
        _state.update {
            it.copy(
                highlights = it.highlights.filterNot { h -> h.id == highlight.id },
                activeHighlightForEdit = if (it.activeHighlightForEdit?.id == highlight.id) null else it.activeHighlightForEdit
            )
        }
        viewModelScope.launch {
            bookDataRepository.deleteHighlight(highlight.id)
        }
    }

    private fun goToHighlight(highlight: TextHighlight) {
        viewModelScope.launch(Dispatchers.IO) {
            val blocks = chapterManager.getBlocksSync(highlight.chapterIndex, _state.value, _state)
            chapterManager.preloadChapter(highlight.chapterIndex + 1, _state.value, viewModelScope, _state)
            chapterManager.preloadChapter(highlight.chapterIndex - 1, _state.value, viewModelScope, _state)

            val exactOffset = if (highlight.textOffset > 0) {
                highlight.textOffset
            } else {
                ReaderHighlightHelpers.computeChapterTextOffset(blocks, highlight.blockIndex, highlight.startChar)
            }

            val s = _state.value
            if (s.pageWidth > 0 && s.pageHeight > 0 &&
                ReaderMode.safeValueOf(s.settings.readerMode) == ReaderMode.HORIZONTAL
            ) {
                val tm = s.textMeasurer
                val den = s.density
                if (tm != null && den != null) {
                    paginationManager.paginateChapterSync(highlight.chapterIndex, s, _state) { getBlocks(it) }
                }
            }

            val pages = _state.value.chapterPages[highlight.chapterIndex]
            val targetPage = if (pages != null) {
                pages.indexOfFirst { exactOffset in it.startOffset until it.endOffset }
                    .takeIf { it >= 0 } ?: highlight.pageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            } else {
                highlight.pageIndex
            }

            _state.update {
                it.copy(
                    currentChapter = highlight.chapterIndex,
                    textOffset = exactOffset,
                    scrollY = highlight.blockIndex.coerceAtLeast(0),
                    scrollOffset = highlight.scrollOffset.coerceAtLeast(0),
                    pageCurrent = targetPage,
                    positionRestored = true,
                    lastPositionRestoreTrigger = System.currentTimeMillis(),
                    showBookmarks = false,
                    showChapters = false,
                    activeSelection = null,
                    activeHighlightForEdit = null
                )
            }
            _state.update { positionManager.updateReadingPercentage(it) }
            positionManager.requestSaveImmediate(
                chapterManager.getBookId(), chapterManager.getFormat(), _state.value, viewModelScope
            )
        }
    }

    private fun resolveChapterTitle(chapterIndex: Int): String {
        val s = _state.value
        val extracted = s.chapterTitlesExtracted[chapterIndex]?.ifBlank { null }
        val original = s.book?.chapters?.getOrNull(chapterIndex)?.title?.ifBlank { null }
        return extracted ?: original ?: "Глава ${chapterIndex + 1}"
    }

    // ─── Private TTS Helpers ───

    private fun calculateCurrentBlockIndex(): Int {
        val s = _state.value
        val mode = ReaderMode.safeValueOf(s.settings.readerMode)
        return if (mode == ReaderMode.HORIZONTAL) {
            val pages = s.chapterPages[s.currentChapter] ?: emptyList()
            val currentPage = pages.getOrNull(s.pageCurrent)
            val blocks = s.chapterBlocks[s.currentChapter] ?: emptyList()
            var offset = 0
            var foundIndex = 0
            for (i in blocks.indices) {
                val blockLen = blocks[i].getTextContent().length
                if (offset + blockLen > (currentPage?.startOffset ?: 0)) {
                    foundIndex = i
                    break
                }
                offset += blockLen
            }
            foundIndex
        } else {
            s.scrollY
        }
    }

    private fun restartTtsBlockIfActive() {
        val s = _state.value
        if (!s.isSpeaking && !s.isPaused) return
        if (s.currentTtsChapter < 0 || s.currentTtsBlockIndex < 0) return
        ttsManager.stop()
        speakBlock(s.currentTtsChapter, s.currentTtsBlockIndex)
    }

    private fun speakBlock(chapterIndex: Int, blockIndex: Int) {
        viewModelScope.launch {
            val s = _state.value
            val chapterCount = s.book?.chapters?.size ?: 0
            if (chapterCount == 0) {
                ttsManager.stop()
                return@launch
            }

            var ch = chapterIndex.coerceIn(0, chapterCount - 1)
            var bl = blockIndex
            var targetText = ""
            var found = false

            // Итеративный поиск следующего непустого блока без рекурсивных корутин
            while (ch in 0 until chapterCount) {
                val blocks = getBlocks(ch)
                if (bl >= blocks.size) {
                    if (ch < chapterCount - 1) {
                        ch++
                        bl = 0
                        continue
                    } else {
                        break
                    }
                } else if (bl < 0) {
                    if (ch > 0) {
                        ch--
                        bl = (getBlocks(ch).size - 1).coerceAtLeast(0)
                        continue
                    } else {
                        bl = 0
                    }
                }

                val candidate = blocks.getOrNull(bl)?.getTextContent().orEmpty()
                if (candidate.isNotBlank()) {
                    targetText = candidate
                    found = true
                    break
                }
                bl++
            }

            if (!found) {
                ttsManager.stop()
                _state.update { it.copy(currentTtsChapter = -1, currentTtsBlockIndex = -1) }
                return@launch
            }

            _state.update { it.copy(currentTtsChapter = ch, currentTtsBlockIndex = bl) }
            updateSettings { it.copy(lastTtsChapter = ch, lastTtsBlockIndex = bl) }

            val isGoogleEngine = s.currentEngine?.contains("google") == true
            ttsManager.speak(
                text = targetText,
                bookTitle = s.book?.title ?: "Книга",
                chapterTitle = resolveChapterTitle(ch),
                rate = s.settings.ttsRate,
                pitch = s.settings.ttsPitch,
                voiceName = if (isGoogleEngine) s.settings.ttsVoice else null
            )
        }
    }

    // ─── Bookmarks ───

    private fun addBookmark(preview: String) {
        val s = _state.value
        s.book ?: return

        val bookmark = Bookmark(
            bookId = chapterManager.getBookId(),
            chapterIndex = s.currentChapter,
            chapterTitle = resolveChapterTitle(s.currentChapter),
            pageIndex = s.pageCurrent,
            scrollPosition = s.scrollY,
            scrollOffset = s.scrollOffset,
            textOffset = s.textOffset,
            shortTextPreview = preview.take(150),
            createdAt = System.currentTimeMillis()
        )
        _state.update {
            it.copy(bookmarks = it.bookmarks + bookmark)
        }
        viewModelScope.launch {
            bookDataRepository.addBookmark(bookmark)
            bookDataRepository.getBookmarksForBook(chapterManager.getBookId()).first()
                .let { list ->
                    _state.update { it.copy(bookmarks = list) }
                }
        }
    }

    private fun removeBookmark(bookmark: Bookmark) {
        _state.update {
            it.copy(bookmarks = it.bookmarks.filter { b -> b.id != bookmark.id })
        }
        viewModelScope.launch {
            bookDataRepository.removeBookmark(bookmark)
            bookDataRepository.getBookmarksForBook(chapterManager.getBookId()).first()
                .let { list ->
                    _state.update { it.copy(bookmarks = list) }
                }
        }
    }

    private fun goToBookmark(bookmark: Bookmark) {
        viewModelScope.launch(Dispatchers.IO) {
            chapterManager.getBlocksSync(bookmark.chapterIndex, _state.value, _state)
            chapterManager.preloadChapter(bookmark.chapterIndex + 1, _state.value, viewModelScope, _state)
            chapterManager.preloadChapter(bookmark.chapterIndex - 1, _state.value, viewModelScope, _state)

            val s = _state.value
            if (s.pageWidth > 0 && s.pageHeight > 0 &&
                ReaderMode.safeValueOf(s.settings.readerMode) == ReaderMode.HORIZONTAL
            ) {
                val tm = s.textMeasurer
                val den = s.density
                if (tm != null && den != null) {
                    paginationManager.paginateChapterSync(bookmark.chapterIndex, s, _state) { getBlocks(it) }
                }
            }

            _state.update {
                it.copy(
                    currentChapter = bookmark.chapterIndex,
                    textOffset = bookmark.textOffset,
                    scrollY = bookmark.scrollPosition,
                    scrollOffset = bookmark.scrollOffset,
                    pageCurrent = bookmark.pageIndex,
                    positionRestored = true,
                    lastPositionRestoreTrigger = System.currentTimeMillis(),
                    showBookmarks = false,
                    showChapters = false,
                    activeSelection = null,
                    activeHighlightForEdit = null
                )
            }
            _state.update { positionManager.updateReadingPercentage(it) }
            positionManager.requestSaveImmediate(
                chapterManager.getBookId(), chapterManager.getFormat(), _state.value, viewModelScope
            )
        }
    }

    // ─── Programmatic scroll guard ───

    fun beginProgrammaticScroll() {
        positionManager.beginProgrammaticScroll()
    }

    fun endProgrammaticScroll() {
        positionManager.endProgrammaticScroll()
    }

    // ─── Settings ───

    fun savePositionNow() {
        positionManager.savePositionNow(chapterManager.getBookId(), chapterManager.getFormat(), _state, saveScope)
    }

    private fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        val new = transform(_state.value.settings)
        _state.update { it.copy(settings = new) }
        viewModelScope.launch { dataStoreManager.saveReaderSettings(new) }
    }

    private fun requestRepagination(state: ReaderState) {
        if (state.pageWidth <= 0 || state.pageHeight <= 0) return
        val tm = state.textMeasurer ?: return
        val den = state.density ?: return
        val updated = state.copy(textMeasurer = tm, density = den)
        viewModelScope.launch(Dispatchers.Default) {
            paginationManager.paginateChapter(updated.currentChapter, updated, viewModelScope, ::getBlocks, _state)
            paginationManager.paginateChapter(updated.currentChapter + 1, updated, viewModelScope, ::getBlocks, _state)
            paginationManager.paginateChapter(updated.currentChapter - 1, updated, viewModelScope, ::getBlocks, _state)
        }
    }
}
