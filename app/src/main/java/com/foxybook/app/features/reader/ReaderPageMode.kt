package com.foxybook.app.features.reader

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.models.ReaderSettings
import com.foxybook.app.core.reader.TextPaginator
import kotlinx.coroutines.flow.first

private data class GlobalPage(
    val page: TextPaginator.Page,
    val chapterIndex: Int,
    val pageIndexInChapter: Int
)

private fun findRestorePageIndex(
    globalPages: List<GlobalPage>,
    chapterIndex: Int,
    textOffset: Int,
    savedPageIndex: Int,
    chapterKnownEmpty: Boolean = false
): Int {
    if (globalPages.isEmpty()) return -1
    return findRestoreIndexOrNearest(
        items = globalPages.map {
            RestoreAnchor(it.chapterIndex, it.page.startOffset, it.pageIndexInChapter)
        },
        chapterIndex = chapterIndex,
        offset = textOffset,
        savedIndexInChapter = savedPageIndex,
        chapterKnownEmpty = chapterKnownEmpty
    )
}

@Composable
fun PageModeContent(
    viewModel: ReaderViewModel,
    state: ReaderState,
    settings: ReaderSettings,
    colors: ReaderColors,
    contentWidthPx: Int,
    contentHeightPx: Int,
    topInsetDp: Dp,
    bottomInsetDp: Dp,
    startInsetDp: Dp,
    endInsetDp: Dp,
    textMeasurer: TextMeasurer,
    density: Density,
    onToggleImmersive: () -> Unit
) {
    LaunchedEffect(contentWidthPx, contentHeightPx, settings.fontSize, settings.lineHeight, settings.margins) {
        Log.d("ReaderNav", "PageMode: Dimensions changed w=$contentWidthPx h=$contentHeightPx")
        viewModel.onEvent(ReaderEvent.UpdatePageDimensions(contentWidthPx, contentHeightPx, textMeasurer, density))
    }

    val book = state.book ?: return

    val globalPages = remember(state.chapterPages, book.chapters.size) {
        buildList {
            for (chIdx in book.chapters.indices) {
                val pages = state.chapterPages[chIdx] ?: emptyList()
                pages.forEachIndexed { pIdx, page ->
                    add(GlobalPage(page, chIdx, pIdx))
                }
            }
        }
    }

    val chapterPageCounts = remember(state.chapterPages) {
        state.chapterPages.mapValues { it.value.size }
    }

    val highlightsByChapterAndBlock = remember(state.highlights) {
        state.highlights.groupBy { it.chapterIndex to it.blockIndex }
    }

    LaunchedEffect(state.currentChapter, state.paginationVersion) {
        // Текущая глава + несколько непустых соседей (пустые главы пропускаются),
        // чтобы у пейджера всегда была следующая страница в конце главы.
        viewModel.ensureNeighborChapters(
            center = state.currentChapter,
            forwardNonEmpty = 3,
            backwardNonEmpty = 2
        )
    }

    LaunchedEffect(state.chapterBlocks, state.paginationVersion) {
        for ((chIdx, blocks) in state.chapterBlocks) {
            val cachedVer = state.pageVersions.getOrDefault(chIdx, -1)
            if (blocks.isNotEmpty() && (!state.chapterPages.containsKey(chIdx) || cachedVer != state.paginationVersion)) {
                viewModel.ensurePaginated(chIdx)
            }
        }
    }

    val currentChapterBlocks = state.chapterBlocks[state.currentChapter]
    val waitingForCurrentChapter = !state.chapterPages.containsKey(state.currentChapter) &&
        (currentChapterBlocks == null || currentChapterBlocks.isNotEmpty())

    // Все главы загружены, но текста нет ни в одной — не крутим индикатор вечно.
    val bookHasNoContent = book.chapters.isNotEmpty() &&
        book.chapters.indices.all { state.chapterBlocks[it]?.isEmpty() == true }
    if (bookHasNoContent) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.reader_no_content),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary
            )
        }
        return
    }

    if (globalPages.isEmpty() || waitingForCurrentChapter) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val initialPage = remember(state.lastPositionRestoreTrigger) {
        val idx = findRestorePageIndex(
            globalPages = globalPages,
            chapterIndex = state.currentChapter,
            textOffset = state.textOffset,
            savedPageIndex = state.pageCurrent,
            chapterKnownEmpty = currentChapterBlocks?.isEmpty() == true
        )
        if (idx >= 0) idx.coerceIn(0, globalPages.size - 1) else 0
    }

    val currentGlobalPages by rememberUpdatedState(globalPages)
    val currentChapterPageCounts by rememberUpdatedState(chapterPageCounts)
    val currentState by rememberUpdatedState(state)

    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { currentGlobalPages.size.coerceAtLeast(1) }
    )

    var isRestoring by remember { mutableStateOf(true) }
    var lastHandledRestoreTrigger by remember { mutableLongStateOf(-1L) }
    var lastHandledPaginationVersion by remember { mutableIntStateOf(state.paginationVersion) }

    // 1. Восстановление позиции при открытии книги / переходе к главе / закладке / повороте
    LaunchedEffect(state.lastPositionRestoreTrigger, globalPages, state.paginationVersion, state.pageVersions) {
        if (globalPages.isEmpty()) return@LaunchedEffect

        val s = currentState
        if (s.lastPositionRestoreTrigger == lastHandledRestoreTrigger) {
            isRestoring = false
            return@LaunchedEffect
        }

        // При первом открытии или повороте ждём перевёрстки текущей главы под актуальные размеры.
        if (s.pageWidth > 0 && s.pageHeight > 0 &&
            (s.chapterBlocks[s.currentChapter]?.isNotEmpty() == true) &&
            s.pageVersions[s.currentChapter] != s.paginationVersion
        ) {
            isRestoring = true
            return@LaunchedEffect
        }

        val targetIdx = findRestorePageIndex(
            globalPages = globalPages,
            chapterIndex = s.currentChapter,
            textOffset = s.textOffset,
            savedPageIndex = s.pageCurrent,
            chapterKnownEmpty = s.chapterBlocks[s.currentChapter]?.isEmpty() == true
        )

        if (targetIdx < 0) {
            isRestoring = true
            return@LaunchedEffect
        }

        isRestoring = true
        viewModel.beginProgrammaticScroll()
        try {
            if (pagerState.currentPage != targetIdx) {
                pagerState.scrollToPage(targetIdx)
            }
            lastHandledRestoreTrigger = s.lastPositionRestoreTrigger
            lastHandledPaginationVersion = s.paginationVersion
        } finally {
            viewModel.endProgrammaticScroll()
            isRestoring = false
        }

        val restored = globalPages[targetIdx]
        if (restored.chapterIndex != s.currentChapter) {
            // Сохранённая глава оказалась пустой — синхронизируем текущую главу с показанной.
            viewModel.onEvent(ReaderEvent.ChapterChanged(restored.chapterIndex, resetPosition = false))
        }
        val totalInChapter = (currentChapterPageCounts[restored.chapterIndex] ?: 1).coerceAtLeast(1)
        viewModel.onEvent(
            ReaderEvent.PageInfo(
                restored.pageIndexInChapter,
                totalInChapter,
                restored.page.startOffset
            )
        )
    }

    // 2. Коррекция индекса при перевёрстке (смена шрифта/полей/поворот) или добавлении страниц предыдущих глав
    var previousPagesPerChapter by remember { mutableStateOf(chapterPageCounts) }
    LaunchedEffect(globalPages, state.paginationVersion) {
        if (isRestoring || currentState.isLoading || globalPages.isEmpty()) {
            previousPagesPerChapter = currentChapterPageCounts
            return@LaunchedEffect
        }
        if (pagerState.isScrollInProgress) {
            // Не теряем коррекцию: дожидаемся окончания жеста и только потом выравниваем индекс.
            snapshotFlow { pagerState.isScrollInProgress }.first { !it }
        }
        val s = currentState
        val pages = currentGlobalPages
        val currentPagesPerChapter = currentChapterPageCounts
        if (isRestoring || pages.isEmpty()) {
            previousPagesPerChapter = currentPagesPerChapter
            return@LaunchedEffect
        }

        val versionChanged = s.paginationVersion != lastHandledPaginationVersion &&
            s.pageVersions[s.currentChapter] == s.paginationVersion

        val prependedChapterChanged = (0 until s.currentChapter).any { ch ->
            previousPagesPerChapter[ch] != currentPagesPerChapter[ch]
        }
        previousPagesPerChapter = currentPagesPerChapter

        if (!versionChanged && !prependedChapterChanged) return@LaunchedEffect

        val targetIdx = findRestorePageIndex(
            globalPages = pages,
            chapterIndex = s.currentChapter,
            textOffset = s.textOffset,
            savedPageIndex = s.pageCurrent,
            chapterKnownEmpty = s.chapterBlocks[s.currentChapter]?.isEmpty() == true
        )
        if (targetIdx in pages.indices && targetIdx != pagerState.currentPage) {
            viewModel.beginProgrammaticScroll()
            try {
                pagerState.scrollToPage(targetIdx)
            } finally {
                viewModel.endProgrammaticScroll()
            }
        }
        if (versionChanged) {
            lastHandledPaginationVersion = s.paginationVersion
        }
        if (targetIdx in pages.indices) {
            val gp = pages[targetIdx]
            val totalInChapter = (currentPagesPerChapter[gp.chapterIndex] ?: 1).coerceAtLeast(1)
            viewModel.onEvent(
                ReaderEvent.PageInfo(
                    gp.pageIndexInChapter,
                    totalInChapter,
                    gp.page.startOffset
                )
            )
        }
    }

    // 3. Отслеживание пользовательского листования.
    // isRestoring входит в ключ: если пользователь листнул, пока шло восстановление,
    // событие не теряется — после восстановления текущая страница будет обработана.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage to isRestoring }
            .collect { (page, restoring) ->
                if (restoring || viewModel.positionManager.isProgrammaticScroll) return@collect
                val pages = currentGlobalPages
                val s = currentState
                val currentPage = pages.getOrNull(page) ?: return@collect

                if (currentPage.chapterIndex != s.currentChapter) {
                    Log.d("ReaderNav", "PageMode: Chapter changed to ${currentPage.chapterIndex} via swipe")
                    viewModel.onEvent(ReaderEvent.ChapterChanged(currentPage.chapterIndex, resetPosition = false))
                }

                val totalInChapter = (currentChapterPageCounts[currentPage.chapterIndex] ?: 1).coerceAtLeast(1)
                viewModel.onEvent(
                    ReaderEvent.PageInfo(
                        currentPage.pageIndexInChapter,
                        totalInChapter,
                        currentPage.page.startOffset
                    )
                )
            }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        userScrollEnabled = state.activeSelection == null,
        beyondViewportPageCount = 2,
        key = { index ->
            val gp = currentGlobalPages.getOrNull(index)
            if (gp != null) "ch${gp.chapterIndex}_p${gp.pageIndexInChapter}_v${state.paginationVersion}" else "empty_$index"
        }
    ) { index ->
        val gp = currentGlobalPages.getOrNull(index)
        if (gp == null) {
            Box(modifier = Modifier.fillMaxSize())
        } else {
            val chapterIdx = gp.chapterIndex
            val pageIdx = gp.pageIndexInChapter
            val pageBlocks = gp.page.blocks
            Box(modifier = Modifier.fillMaxSize()) {
                val marginsDp = settings.margins.dp
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = marginsDp + startInsetDp,
                            end = marginsDp + endInsetDp,
                            top = marginsDp + topInsetDp,
                            bottom = marginsDp + bottomInsetDp
                        )
                        .clipToBounds(),
                    verticalArrangement = Arrangement.Top
                ) {
                    for (block in pageBlocks) {
                        val blockHls = highlightsByChapterAndBlock[chapterIdx to block.originalIndex].orEmpty()
                        BlockComposable(
                            block = block,
                            chapterIndex = chapterIdx,
                            settings = settings,
                            colors = colors,
                            blockHighlights = blockHls,
                            activeSelection = state.activeSelection,
                            isSelectionMode = state.isSelectingTtsStartPosition,
                            isCurrentTtsBlock = state.currentTtsChapter == chapterIdx && state.currentTtsBlockIndex == block.originalIndex,
                            onTtsClick = {
                                viewModel.onEvent(ReaderEvent.StartTts(chapterIdx, block.originalIndex))
                            },
                            onToggleImmersive = onToggleImmersive,
                            onSelectTextRange = { ch, bl, sChar, eChar ->
                                viewModel.onEvent(ReaderEvent.SelectTextRange(ch, bl, sChar, eChar))
                            },
                            onHighlightTap = { hl ->
                                viewModel.onEvent(ReaderEvent.SelectExistingHighlight(hl))
                            },
                            onClearSelection = {
                                viewModel.onEvent(ReaderEvent.ClearTextSelection)
                            }
                        )
                    }
                }
                val chapterPageCount = (chapterPageCounts[chapterIdx] ?: 1).coerceAtLeast(1)
                Text(
                    text = stringResource(R.string.reader_page_label, chapterIdx + 1, pageIdx + 1, chapterPageCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary.copy(alpha = 0.45f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = (bottomInsetDp - 16.dp).coerceAtLeast(8.dp) + marginsDp * 0.25f)
                )
            }
        }
    }
}
