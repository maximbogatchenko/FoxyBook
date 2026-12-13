package com.foxybook.app.features.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.foxybook.app.core.models.HighlightColor
import com.foxybook.app.core.models.ReaderSettings
import com.foxybook.app.core.models.TextHighlight
import com.foxybook.app.core.reader.ContentBlock
import com.foxybook.app.core.reader.TextPaginator
import kotlin.math.roundToInt

@Composable
fun BlockComposable(
    block: ContentBlock,
    chapterIndex: Int,
    settings: ReaderSettings,
    colors: ReaderColors,
    blockHighlights: List<TextHighlight> = emptyList(),
    activeSelection: ActiveTextSelection? = null,
    isSelectionMode: Boolean = false,
    isCurrentTtsBlock: Boolean = false,
    onTtsClick: () -> Unit = {},
    onToggleImmersive: () -> Unit = {},
    onSelectTextRange: (chapterIndex: Int, blockIndex: Int, startChar: Int, endChar: Int) -> Unit = { _, _, _, _ -> },
    onHighlightTap: (TextHighlight) -> Unit = {},
    onClearSelection: () -> Unit = {}
) {
    val bottomPadding = if (block.isSplitAtBottom) 0.dp else (settings.fontSize * 0.4).dp
    val highlightColor = if (isCurrentTtsBlock) colors.selectionHighlight else Color.Transparent
    val blockIdx = block.originalIndex

    Box(modifier = Modifier.background(highlightColor)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            when (block) {
                is ContentBlock.Heading -> {
                    SelectableReaderText(
                        text = block.text,
                        style = TextPaginator.headingStyle(block.level, settings),
                        baseColor = colors.text,
                        readerColors = colors,
                        chapterIndex = chapterIndex,
                        blockIndex = blockIdx,
                        sliceStart = block.sliceStart,
                        blockHighlights = blockHighlights,
                        activeSelection = activeSelection,
                        isTtsSelectionMode = isSelectionMode,
                        onTtsClick = onTtsClick,
                        onToggleImmersive = onToggleImmersive,
                        onSelectRange = { s, e -> onSelectTextRange(chapterIndex, blockIdx, s, e) },
                        onHighlightTap = onHighlightTap,
                        onClearSelection = onClearSelection,
                        modifier = Modifier.padding(
                            top = 16.dp,
                            bottom = if (block.isSplitAtBottom) 0.dp else 8.dp
                        )
                    )
                }

                is ContentBlock.Paragraph -> {
                    SelectableReaderText(
                        text = block.text,
                        style = TextPaginator.paragraphStyle(settings),
                        baseColor = colors.text,
                        readerColors = colors,
                        chapterIndex = chapterIndex,
                        blockIndex = blockIdx,
                        sliceStart = block.sliceStart,
                        blockHighlights = blockHighlights,
                        activeSelection = activeSelection,
                        isTtsSelectionMode = isSelectionMode,
                        onTtsClick = onTtsClick,
                        onToggleImmersive = onToggleImmersive,
                        onSelectRange = { s, e -> onSelectTextRange(chapterIndex, blockIdx, s, e) },
                        onHighlightTap = onHighlightTap,
                        onClearSelection = onClearSelection,
                        modifier = Modifier.padding(bottom = bottomPadding)
                    )
                }

                is ContentBlock.Quote -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.quoteBackground, RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                            .padding(vertical = 6.dp)
                            .drawWithContent {
                                drawContent()
                                drawRect(color = colors.quoteBorder, topLeft = Offset(0f, 0f), size = Size(3f, size.height))
                            }
                            .padding(
                                start = 12.dp,
                                end = 4.dp,
                                top = 8.dp,
                                bottom = if (block.isSplitAtBottom) 0.dp else 8.dp
                            )
                    ) {
                        Column {
                            SelectableReaderText(
                                text = block.text,
                                style = TextPaginator.quoteTextStyle(settings),
                                baseColor = colors.text.copy(alpha = 0.85f),
                                readerColors = colors,
                                chapterIndex = chapterIndex,
                                blockIndex = blockIdx,
                                sliceStart = block.sliceStart,
                                blockHighlights = blockHighlights,
                                activeSelection = activeSelection,
                                isTtsSelectionMode = isSelectionMode,
                                onTtsClick = onTtsClick,
                                onToggleImmersive = onToggleImmersive,
                                onSelectRange = { s, e -> onSelectTextRange(chapterIndex, blockIdx, s, e) },
                                onHighlightTap = onHighlightTap,
                                onClearSelection = onClearSelection
                            )
                            if (block.author != null) {
                                Text(
                                    text = block.author,
                                    style = TextPaginator.quoteAuthorStyle(settings),
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(top = 4.dp).align(Alignment.End)
                                )
                            }
                        }
                    }
                }

                is ContentBlock.Poem -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                top = 8.dp,
                                bottom = if (block.isSplitAtBottom) 0.dp else 8.dp,
                                start = 24.dp
                            )
                    ) {
                        if (block.title != null) {
                            Text(
                                text = block.title,
                                style = TextPaginator.poemTitleStyle(settings),
                                color = colors.text,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                        var lineOffset = block.sliceStart
                        block.lines.forEach { line ->
                            val currentLineStart = lineOffset
                            SelectableReaderText(
                                text = line,
                                style = TextPaginator.poemLineStyle(settings),
                                baseColor = colors.text,
                                readerColors = colors,
                                chapterIndex = chapterIndex,
                                blockIndex = blockIdx,
                                sliceStart = currentLineStart,
                                blockHighlights = blockHighlights,
                                activeSelection = activeSelection,
                                isTtsSelectionMode = isSelectionMode,
                                onTtsClick = onTtsClick,
                                onToggleImmersive = onToggleImmersive,
                                onSelectRange = { s, e -> onSelectTextRange(chapterIndex, blockIdx, s, e) },
                                onHighlightTap = onHighlightTap,
                                onClearSelection = onClearSelection
                            )
                            lineOffset += line.length + 1
                        }
                        if (block.author != null) {
                            Text(
                                text = block.author,
                                style = TextPaginator.poemAuthorStyle(settings),
                                color = colors.textSecondary,
                                modifier = Modifier.padding(top = 6.dp).align(Alignment.End)
                            )
                        }
                    }
                }

                is ContentBlock.EmptyLine -> Spacer(modifier = Modifier.height(block.height.dp))

                is ContentBlock.Image -> {
                    val imgModel: Any? = remember(block.src) {
                        when {
                            block.src.isBlank() -> null
                            block.src.startsWith("file://") -> java.io.File(block.src.removePrefix("file://"))
                            else -> block.src
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(isSelectionMode) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val up = waitForTapUp(down.id, viewConfiguration.touchSlop)
                                    if (up != null) {
                                        up.consume()
                                        if (isSelectionMode) onTtsClick() else onToggleImmersive()
                                    }
                                }
                            }
                    ) {
                        SubcomposeAsyncImage(
                            model = imgModel,
                            contentDescription = block.alt,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
                            loading = {
                                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                }
                            },
                            error = {
                                Box(modifier = Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.MenuBook,
                                        contentDescription = null,
                                        modifier = Modifier.size(48.dp),
                                        tint = colors.text.copy(alpha = 0.2f)
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableReaderText(
    text: String,
    style: TextStyle,
    baseColor: Color,
    readerColors: ReaderColors,
    chapterIndex: Int,
    blockIndex: Int,
    sliceStart: Int,
    blockHighlights: List<TextHighlight>,
    activeSelection: ActiveTextSelection?,
    isTtsSelectionMode: Boolean,
    onTtsClick: () -> Unit,
    onToggleImmersive: () -> Unit,
    onSelectRange: (Int, Int) -> Unit,
    onHighlightTap: (TextHighlight) -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    val isSelectionInThisSlice = activeSelection != null &&
        activeSelection.chapterIndex == chapterIndex &&
        activeSelection.blockIndex == blockIndex &&
        activeSelection.endChar > sliceStart &&
        activeSelection.startChar < sliceStart + text.length

    val latestHighlights by rememberUpdatedState(blockHighlights)
    val latestActiveSelection by rememberUpdatedState(activeSelection)
    val latestIsTts by rememberUpdatedState(isTtsSelectionMode)
    val latestOnTtsClick by rememberUpdatedState(onTtsClick)
    val latestOnToggleImmersive by rememberUpdatedState(onToggleImmersive)
    val latestOnSelectRange by rememberUpdatedState(onSelectRange)
    val latestOnHighlightTap by rememberUpdatedState(onHighlightTap)
    val latestOnClearSelection by rememberUpdatedState(onClearSelection)

    val annotated = remember(text, sliceStart, blockHighlights, activeSelection, readerColors, baseColor) {
        buildAnnotatedString {
            append(text)
            val sliceEnd = sliceStart + text.length
            for (h in blockHighlights) {
                if (h.endChar <= sliceStart || h.startChar >= sliceEnd) continue
                val localStart = (h.startChar - sliceStart).coerceIn(0, text.length)
                val localEnd = (h.endChar - sliceStart).coerceIn(localStart, text.length)
                if (localEnd > localStart) {
                    val vis = highlightVisualStyle(HighlightColor.safeValueOf(h.color), readerColors)
                    addStyle(
                        style = SpanStyle(
                            background = vis.background,
                            color = vis.textColor ?: baseColor,
                            textDecoration = if (vis.underline != null) TextDecoration.Underline else null
                        ),
                        start = localStart,
                        end = localEnd
                    )
                }
            }
            if (isSelectionInThisSlice) {
                val sel = activeSelection
                val localStart = (sel.startChar - sliceStart).coerceIn(0, text.length)
                val localEnd = (sel.endChar - sliceStart).coerceIn(localStart, text.length)
                if (localEnd > localStart) {
                    addStyle(
                        style = SpanStyle(
                            background = readerColors.selectionHighlight.copy(alpha = 0.65f),
                            color = baseColor
                        ),
                        start = localStart,
                        end = localEnd
                    )
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Text(
            text = annotated,
            style = style,
            color = baseColor,
            onTextLayout = { textLayout = it },
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(chapterIndex, blockIndex, sliceStart, text) {
                    if (blockIndex < 0 || text.isEmpty()) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val touchSlop = viewConfiguration.touchSlop
                        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                        val startTime = System.currentTimeMillis()
                        var liftedEarly = false
                        var cancelledByMove = false

                        while (true) {
                            val elapsed = System.currentTimeMillis() - startTime
                            val remaining = (longPressTimeout - elapsed).coerceAtLeast(1L)
                            val event = withTimeoutOrNull(remaining) {
                                awaitPointerEvent(PointerEventPass.Main)
                            }
                            if (event == null) {
                                // Long-press timeout reached!
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                            if (change.isConsumed) {
                                cancelledByMove = true
                                break
                            }
                            if (!change.pressed) {
                                liftedEarly = true
                                change.consume()
                                break
                            }
                            if (change.positionChanged() && (change.position - down.position).getDistance() > touchSlop) {
                                cancelledByMove = true
                                break
                            }
                        }

                        if (cancelledByMove) return@awaitEachGesture

                        val layout = textLayout
                        if (liftedEarly) {
                            // Clean tap
                            if (latestIsTts) {
                                latestOnTtsClick()
                                return@awaitEachGesture
                            }
                            if (latestActiveSelection != null) {
                                latestOnClearSelection()
                                return@awaitEachGesture
                            }
                            if (layout != null) {
                                val charIdx = layout.getOffsetForPosition(down.position).coerceIn(0, text.length)
                                val absOffset = sliceStart + charIdx
                                val tappedHighlight = latestHighlights.firstOrNull {
                                    absOffset in it.startChar until it.endChar
                                }
                                if (tappedHighlight != null) {
                                    latestOnHighlightTap(tappedHighlight)
                                    return@awaitEachGesture
                                }
                            }
                            latestOnToggleImmersive()
                            return@awaitEachGesture
                        }

                        // Long-press triggered: select initial word & track drag
                        if (latestIsTts || layout == null) return@awaitEachGesture
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                        val initialLocalOffset = layout.getOffsetForPosition(down.position)
                            .coerceIn(0, (text.length - 1).coerceAtLeast(0))
                        val wordRange = layout.getWordBoundary(initialLocalOffset)
                        var anchorStart = sliceStart + wordRange.start.coerceIn(0, text.length)
                        var anchorEnd = sliceStart + wordRange.end.coerceIn(0, text.length)
                        if (anchorEnd <= anchorStart && text.isNotEmpty()) {
                            anchorStart = (sliceStart + initialLocalOffset)
                            anchorEnd = (anchorStart + 1).coerceAtMost(sliceStart + text.length)
                        }
                        latestOnSelectRange(anchorStart, anchorEnd)

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val dragLocal = layout.getOffsetForPosition(change.position).coerceIn(0, text.length)
                            val dragAbs = sliceStart + dragLocal
                            val selStart: Int
                            val selEnd: Int
                            if (dragAbs < anchorStart) {
                                val dragWord = layout.getWordBoundary(dragLocal.coerceAtMost((text.length - 1).coerceAtLeast(0)))
                                selStart = (sliceStart + dragWord.start).coerceAtMost(anchorEnd)
                                selEnd = anchorEnd
                            } else if (dragAbs > anchorEnd) {
                                val dragWord = layout.getWordBoundary(dragLocal.coerceAtMost((text.length - 1).coerceAtLeast(0)))
                                selStart = anchorStart
                                selEnd = (sliceStart + dragWord.end).coerceAtLeast(anchorStart)
                            } else {
                                selStart = anchorStart
                                selEnd = anchorEnd
                            }
                            latestOnSelectRange(selStart, selEnd)
                        }
                    }
                }
        )

        // Draggable selection handles
        val layout = textLayout
        if (isSelectionInThisSlice && layout != null) {
            val sel = activeSelection
            val localStart = (sel.startChar - sliceStart).coerceIn(0, text.length)
            val localEnd = (sel.endChar - sliceStart).coerceIn(localStart, text.length)
            if (localEnd > localStart) {
                val handleRadiusPx = with(density) { 12.dp.toPx() }
                val startRect = layout.getCursorRect(localStart)
                val endRect = layout.getCursorRect(localEnd)

                // Start handle (left/bottom of start)
                if (sel.startChar >= sliceStart) {
                    var dragStartPos by remember(localStart) { mutableStateOf(Offset(startRect.left, startRect.bottom)) }
                    SelectionHandleDot(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (startRect.left - handleRadiusPx).roundToInt(),
                                    (startRect.bottom - handleRadiusPx * 0.4f).roundToInt()
                                )
                            }
                            .pointerInput(chapterIndex, blockIndex, sliceStart, text, sel.endChar) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragStartPos = Offset(startRect.left, (startRect.top + startRect.bottom) / 2f)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragStartPos += dragAmount
                                        val newLocal = layout.getOffsetForPosition(dragStartPos).coerceIn(0, text.length)
                                        val newAbs = (sliceStart + newLocal).coerceAtMost(sel.endChar - 1)
                                        if (newAbs >= sliceStart && newAbs < sel.endChar) {
                                            latestOnSelectRange(newAbs, sel.endChar)
                                        }
                                    }
                                )
                            }
                    )
                }

                // End handle (right/bottom of end)
                if (sel.endChar <= sliceStart + text.length) {
                    var dragEndPos by remember(localEnd) { mutableStateOf(Offset(endRect.left, endRect.bottom)) }
                    SelectionHandleDot(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (endRect.left - handleRadiusPx).roundToInt(),
                                    (endRect.bottom - handleRadiusPx * 0.4f).roundToInt()
                                )
                            }
                            .pointerInput(chapterIndex, blockIndex, sliceStart, text, sel.startChar) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragEndPos = Offset(endRect.left, (endRect.top + endRect.bottom) / 2f)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragEndPos += dragAmount
                                        val newLocal = layout.getOffsetForPosition(dragEndPos).coerceIn(0, text.length)
                                        val newAbs = (sliceStart + newLocal).coerceAtLeast(sel.startChar + 1)
                                        if (newAbs <= sliceStart + text.length && newAbs > sel.startChar) {
                                            latestOnSelectRange(sel.startChar, newAbs)
                                        }
                                    }
                                )
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionHandleDot(
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.waitForTapUp(
    pointerId: androidx.compose.ui.input.pointer.PointerId,
    touchSlop: Float
): androidx.compose.ui.input.pointer.PointerInputChange? {
    var startPos: Offset? = null
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Main)
        val change = event.changes.firstOrNull { it.id == pointerId } ?: return null
        if (startPos == null) startPos = change.position
        if (!change.pressed) return if (!change.isConsumed) change else null
        if (change.positionChanged() && (change.position - startPos).getDistance() > touchSlop) {
            return null
        }
    }
}
