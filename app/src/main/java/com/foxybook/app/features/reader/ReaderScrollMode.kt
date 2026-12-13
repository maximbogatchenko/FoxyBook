package com.foxybook.app.features.reader

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.models.ReaderSettings
import com.foxybook.app.core.reader.ContentBlock
import kotlinx.coroutines.delay

private data class GlobalBlock(
    val block: ContentBlock,
    val chapterIndex: Int,
    val blockIndexInChapter: Int,
    val offsetInChapter: Int
)

@Composable
fun ScrollModeContent(
    viewModel: ReaderViewModel,
    state: ReaderState,
    settings: ReaderSettings,
    colors: ReaderColors,
    topInsetDp: Dp,
    bottomInsetDp: Dp,
    startInsetDp: Dp,
    endInsetDp: Dp,
    onToggleImmersive: () -> Unit
) {
    val lazyListState = rememberLazyListState()
    val book = state.book ?: return

    val globalBlocks = remember(state.chapterBlocks, book.chapters.size) {
        buildList {
            for (chIdx in book.chapters.indices) {
                val blocks = state.chapterBlocks[chIdx] ?: continue
                var currentOffset = 0
                blocks.forEachIndexed { bIdx, block ->
                    add(GlobalBlock(block, chIdx, bIdx, currentOffset))
                    currentOffset += block.getTextContent().length
                }
            }
        }
    }

    val chapterTotalChars = remember(globalBlocks) {
        val map = mutableMapOf<Int, Int>()
        for (gb in globalBlocks) {
            map[gb.chapterIndex] = (map[gb.chapterIndex] ?: 0) + gb.block.getTextContent().length
        }
        map
    }

    val highlightsByChapterAndBlock = remember(state.highlights) {
        state.highlights.groupBy { it.chapterIndex to it.blockIndex }
    }

    val currentGlobalBlocks by rememberUpdatedState(globalBlocks)
    val currentChapterTotalChars by rememberUpdatedState(chapterTotalChars)
    val currentState by rememberUpdatedState(state)

    LaunchedEffect(state.currentChapter) {
        viewModel.ensureNeighborChapters(
            center = state.currentChapter,
            forwardNonEmpty = 3,
            backwardNonEmpty = 2
        )
    }

    val currentChapterBlocks = state.chapterBlocks[state.currentChapter]
    val waitingForCurrentChapter = currentChapterBlocks == null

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

    if (globalBlocks.isEmpty() || waitingForCurrentChapter) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    var isRestoring by remember { mutableStateOf(true) }
    var lastHandledRestoreTrigger by remember { mutableLongStateOf(-1L) }

    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.firstVisibleItemIndex }
            .collect { index ->
                val blocks = currentGlobalBlocks
                val currentBlock = blocks.getOrNull(index) ?: return@collect
                val chIdx = currentBlock.chapterIndex
                // Подгружаем следующие непустые главы, пропуская пустые, чтобы список не «обрывался».
                viewModel.ensureNeighborChapters(
                    center = chIdx,
                    forwardNonEmpty = 2,
                    backwardNonEmpty = 1
                )
            }
    }

    LaunchedEffect(state.lastPositionRestoreTrigger, globalBlocks) {
        if (globalBlocks.isEmpty()) return@LaunchedEffect

        if (state.lastPositionRestoreTrigger == lastHandledRestoreTrigger) {
            isRestoring = false
            return@LaunchedEffect
        }

        val s = currentState
        val targetIdx = findRestoreIndexOrNearest(
            items = globalBlocks.map {
                RestoreAnchor(it.chapterIndex, it.offsetInChapter, it.blockIndexInChapter)
            },
            chapterIndex = s.currentChapter,
            offset = s.textOffset,
            savedIndexInChapter = s.scrollY,
            chapterKnownEmpty = s.chapterBlocks[s.currentChapter]?.isEmpty() == true
        )

        if (targetIdx < 0) {
            isRestoring = true
            return@LaunchedEffect
        }

        Log.d("ReaderNav", "ScrollMode: Restoring to index $targetIdx (ch=${s.currentChapter}, block=${s.scrollY}, offset=${s.scrollOffset})")
        isRestoring = true
        try {
            lazyListState.scrollToItem(targetIdx)
            delay(50)
            lazyListState.scrollToItem(targetIdx, s.scrollOffset)
            lastHandledRestoreTrigger = s.lastPositionRestoreTrigger
        } finally {
            isRestoring = false
        }

        val block = globalBlocks[targetIdx]
        if (block.chapterIndex != s.currentChapter) {
            viewModel.onEvent(ReaderEvent.ChapterChanged(block.chapterIndex, resetPosition = false))
        }
        val totalChars = currentChapterTotalChars[block.chapterIndex] ?: 0
        val charPct = if (totalChars > 0) (block.offsetInChapter * 100 / totalChars).coerceIn(0, 100) else 0
        viewModel.onEvent(
            ReaderEvent.ScrollProgress(
                charPct,
                block.blockIndexInChapter,
                lazyListState.firstVisibleItemScrollOffset,
                block.offsetInChapter
            )
        )
    }

    var previousBlockCount by remember { mutableStateOf(globalBlocks.size) }
    var previousFirstChapter by remember { mutableStateOf(globalBlocks.firstOrNull()?.chapterIndex ?: 0) }
    LaunchedEffect(globalBlocks) {
        val firstCh = globalBlocks.firstOrNull()?.chapterIndex ?: 0
        val addedAbove = firstCh < previousFirstChapter
        val diff = globalBlocks.size - previousBlockCount
        if (!isRestoring && addedAbove && diff > 0 && !lazyListState.isScrollInProgress) {
            val s = currentState
            val anchoredIdx = findRestoreIndex(
                items = globalBlocks.map {
                    RestoreAnchor(it.chapterIndex, it.offsetInChapter, it.blockIndexInChapter)
                },
                chapterIndex = s.currentChapter,
                offset = s.textOffset,
                savedIndexInChapter = s.scrollY
            )
            if (anchoredIdx >= 0 && anchoredIdx != lazyListState.firstVisibleItemIndex) {
                isRestoring = true
                try {
                    lazyListState.scrollToItem(anchoredIdx, s.scrollOffset)
                } finally {
                    isRestoring = false
                }
            }
        }
        previousBlockCount = globalBlocks.size
        previousFirstChapter = firstCh
    }

    LaunchedEffect(lazyListState) {
        snapshotFlow {
            Triple(lazyListState.firstVisibleItemIndex, lazyListState.firstVisibleItemScrollOffset, isRestoring)
        }.collect { (index, scrollOffsetPx, restoring) ->
            if (restoring) return@collect
            val blocks = currentGlobalBlocks
            val s = currentState
            val block = blocks.getOrNull(index) ?: return@collect

            if (block.chapterIndex != s.currentChapter) {
                Log.d("ReaderNav", "ScrollMode: Chapter changed to ${block.chapterIndex} via scroll")
                viewModel.onEvent(ReaderEvent.ChapterChanged(block.chapterIndex, resetPosition = false))
            }

            val totalChars = currentChapterTotalChars[block.chapterIndex] ?: 0
            val charPct = if (totalChars > 0) (block.offsetInChapter * 100 / totalChars).coerceIn(0, 100) else 0
            viewModel.onEvent(
                ReaderEvent.ScrollProgress(
                    charPct,
                    block.blockIndexInChapter,
                    scrollOffsetPx,
                    block.offsetInChapter
                )
            )
        }
    }

    LazyColumn(
        state = lazyListState,
        contentPadding = PaddingValues(
            start = settings.margins.dp + startInsetDp,
            end = settings.margins.dp + endInsetDp,
            top = settings.margins.dp + topInsetDp,
            bottom = settings.margins.dp + bottomInsetDp + 64.dp
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(
            count = globalBlocks.size,
            key = { index ->
                val gb = globalBlocks[index]
                "ch${gb.chapterIndex}_b${gb.blockIndexInChapter}"
            }
        ) { index ->
            val gb = globalBlocks[index]
            val blockHls = highlightsByChapterAndBlock[gb.chapterIndex to gb.blockIndexInChapter].orEmpty()
            BlockComposable(
                block = gb.block,
                chapterIndex = gb.chapterIndex,
                settings = settings,
                colors = colors,
                blockHighlights = blockHls,
                activeSelection = state.activeSelection,
                isSelectionMode = state.isSelectingTtsStartPosition,
                isCurrentTtsBlock = state.currentTtsChapter == gb.chapterIndex && state.currentTtsBlockIndex == gb.blockIndexInChapter,
                onTtsClick = { viewModel.onEvent(ReaderEvent.StartTts(gb.chapterIndex, gb.blockIndexInChapter)) },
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

        if (globalBlocks.isNotEmpty()) {
            val lastChapter = globalBlocks.last().chapterIndex
            if (lastChapter == book.chapters.size - 1) {
                item {
                    Spacer(modifier = Modifier.height(100.dp))
                    Text(
                        stringResource(R.string.reader_end),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(100.dp))
                }
            }
        }
    }
}
