package com.foxybook.app.core.reader

import android.util.Log
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foxybook.app.core.models.ReaderSettings
import kotlin.math.max

/**
 * Разбивает [ContentBlock] на экранные страницы для Page Mode.
 * Использует те же [TextStyle] и отступы, что и [BlockComposable],
 * чтобы измерения вёрстки на 100% совпадали с отрисовкой.
 */
object TextPaginator {

    data class Page(
        val blocks: List<ContentBlock>,
        val chapterIndex: Int,
        val pageIndexInChapter: Int,
        val startOffset: Int = 0,
        val endOffset: Int = 0
    )

    // ─── Shared Typography (используется и в TextPaginator, и в BlockComposable) ───

    private data class LayoutStyles(
        val headingStyles: Map<Int, TextStyle>,
        val defaultHeadingStyle: TextStyle,
        val paragraphStyle: TextStyle,
        val quoteTextStyle: TextStyle,
        val quoteAuthorStyle: TextStyle,
        val poemLineStyle: TextStyle,
        val poemTitleStyle: TextStyle,
        val poemAuthorStyle: TextStyle
    )

    private data class Paddings(
        val headingTopPadding: Float,
        val headingBottomPadding: Float,
        val paragraphBottomPadding: Float,
        val quoteOuterVerticalPadding: Float,
        val quoteHorizontalPadding: Int,
        val quoteInnerTopPadding: Float,
        val quoteInnerBottomPadding: Float,
        val quoteAuthorTopPadding: Float,
        val poemStartPadding: Int,
        val poemTopPadding: Float,
        val poemBottomPadding: Float,
        val poemTitleBottomPadding: Float,
        val poemAuthorTopPadding: Float,
        val imageBlockHeight: Float,
        val lineHeightPx: Float,
        val bottomSafetyBuffer: Float
    )

    private data class StyleKey(val fontSize: Int, val lineHeight: Float)
    private data class PaddingKey(val fontSize: Int, val lineHeight: Float, val density: Float, val fontScale: Float)

    private val cacheLock = Any()
    private var lastStyleKey: StyleKey? = null
    private var lastPaddingKey: PaddingKey? = null
    private var lastStyles: LayoutStyles? = null
    private var lastPaddings: Paddings? = null

    private fun headingLineHeight(sizeSp: Int, lineHeight: Float) =
        (sizeSp * max(1.1f, lineHeight * 0.85f)).sp

    private fun getStyles(settings: ReaderSettings): LayoutStyles {
        val key = StyleKey(settings.fontSize, settings.lineHeight)
        return synchronized(cacheLock) {
            if (lastStyles != null && key == lastStyleKey) return@synchronized lastStyles!!
            lastStyleKey = key
            val baseFamily = FontFamily.Default
            val s = LayoutStyles(
                headingStyles = mapOf(
                    1 to TextStyle(fontFamily = baseFamily, fontSize = 28.sp, lineHeight = headingLineHeight(28, settings.lineHeight), fontWeight = FontWeight.Bold),
                    2 to TextStyle(fontFamily = baseFamily, fontSize = 24.sp, lineHeight = headingLineHeight(24, settings.lineHeight), fontWeight = FontWeight.Bold),
                    3 to TextStyle(fontFamily = baseFamily, fontSize = 21.sp, lineHeight = headingLineHeight(21, settings.lineHeight), fontWeight = FontWeight.Bold),
                    4 to TextStyle(fontFamily = baseFamily, fontSize = 19.sp, lineHeight = headingLineHeight(19, settings.lineHeight), fontWeight = FontWeight.Bold),
                    5 to TextStyle(fontFamily = baseFamily, fontSize = 17.sp, lineHeight = headingLineHeight(17, settings.lineHeight), fontWeight = FontWeight.Bold),
                    6 to TextStyle(fontFamily = baseFamily, fontSize = 15.sp, lineHeight = headingLineHeight(15, settings.lineHeight), fontWeight = FontWeight.Bold)
                ),
                defaultHeadingStyle = TextStyle(fontFamily = baseFamily, fontSize = 18.sp, lineHeight = headingLineHeight(18, settings.lineHeight), fontWeight = FontWeight.Bold),
                paragraphStyle = TextStyle(fontFamily = baseFamily, fontSize = settings.fontSize.sp, lineHeight = (settings.fontSize * settings.lineHeight).sp, textAlign = TextAlign.Start),
                quoteTextStyle = TextStyle(fontFamily = baseFamily, fontSize = (settings.fontSize - 1).sp, lineHeight = (settings.fontSize * settings.lineHeight).sp, fontStyle = FontStyle.Italic, textAlign = TextAlign.Justify),
                quoteAuthorStyle = TextStyle(fontFamily = baseFamily, fontSize = (settings.fontSize - 2).sp, lineHeight = ((settings.fontSize - 2) * settings.lineHeight).sp),
                poemLineStyle = TextStyle(fontFamily = baseFamily, fontSize = (settings.fontSize - 1).sp, lineHeight = (settings.fontSize * settings.lineHeight * 0.9).sp),
                poemTitleStyle = TextStyle(fontFamily = baseFamily, fontSize = (settings.fontSize - 1).sp, lineHeight = (settings.fontSize * settings.lineHeight * 0.9).sp, fontWeight = FontWeight.SemiBold),
                poemAuthorStyle = TextStyle(fontFamily = baseFamily, fontSize = (settings.fontSize - 2).sp, lineHeight = ((settings.fontSize - 2) * settings.lineHeight).sp)
            )
            lastStyles = s
            s
        }
    }

    fun headingStyle(level: Int, settings: ReaderSettings): TextStyle {
        val styles = getStyles(settings)
        return styles.headingStyles[level] ?: styles.defaultHeadingStyle
    }

    fun paragraphStyle(settings: ReaderSettings): TextStyle = getStyles(settings).paragraphStyle
    fun quoteTextStyle(settings: ReaderSettings): TextStyle = getStyles(settings).quoteTextStyle
    fun quoteAuthorStyle(settings: ReaderSettings): TextStyle = getStyles(settings).quoteAuthorStyle
    fun poemTitleStyle(settings: ReaderSettings): TextStyle = getStyles(settings).poemTitleStyle
    fun poemLineStyle(settings: ReaderSettings): TextStyle = getStyles(settings).poemLineStyle
    fun poemAuthorStyle(settings: ReaderSettings): TextStyle = getStyles(settings).poemAuthorStyle

    private fun getPaddings(settings: ReaderSettings, density: Density): Paddings {
        val key = PaddingKey(settings.fontSize, settings.lineHeight, density.density, density.fontScale)
        return synchronized(cacheLock) {
            if (lastPaddings != null && key == lastPaddingKey) return@synchronized lastPaddings!!
            lastPaddingKey = key
            val lineHeightPx = with(density) { (settings.fontSize * settings.lineHeight).sp.toPx() }
            val labelReservePx = with(density) { 40.dp.roundToPx() }.toFloat()
            val bottomSafetyBuffer = max(lineHeightPx * 2.0f, labelReservePx)
            val p = Paddings(
                headingTopPadding = with(density) { 16.dp.roundToPx() }.toFloat(),
                headingBottomPadding = with(density) { 8.dp.roundToPx() }.toFloat(),
                paragraphBottomPadding = with(density) { (settings.fontSize * 0.4).dp.roundToPx() }.toFloat(),
                quoteOuterVerticalPadding = with(density) { 6.dp.roundToPx() }.toFloat(),
                quoteHorizontalPadding = with(density) { (12 + 4).dp.roundToPx() },
                quoteInnerTopPadding = with(density) { 8.dp.roundToPx() }.toFloat(),
                quoteInnerBottomPadding = with(density) { 8.dp.roundToPx() }.toFloat(),
                quoteAuthorTopPadding = with(density) { 4.dp.roundToPx() }.toFloat(),
                poemStartPadding = with(density) { 24.dp.roundToPx() },
                poemTopPadding = with(density) { 8.dp.roundToPx() }.toFloat(),
                poemBottomPadding = with(density) { 8.dp.roundToPx() }.toFloat(),
                poemTitleBottomPadding = with(density) { 6.dp.roundToPx() }.toFloat(),
                poemAuthorTopPadding = with(density) { 6.dp.roundToPx() }.toFloat(),
                imageBlockHeight = with(density) { 200.dp.roundToPx() }.toFloat(),
                lineHeightPx = lineHeightPx,
                bottomSafetyBuffer = bottomSafetyBuffer
            )
            lastPaddings = p
            p
        }
    }

    fun paginate(
        blocks: List<ContentBlock>,
        chapterIndex: Int,
        pageWidthPx: Int,
        pageHeightPx: Int,
        settings: ReaderSettings,
        textMeasurer: TextMeasurer,
        density: Density
    ): List<Page> {
        if (blocks.isEmpty()) return listOf(Page(emptyList(), chapterIndex, 0))

        val ls = getStyles(settings)
        val pad = getPaddings(settings, density)

        val pages = mutableListOf<Page>()
        var currentPageBlocks = mutableListOf<ContentBlock>()
        var currentHeight = 0f
        var cumulativeOffsetInChapter = 0

        val minUsableHeight = max(pad.lineHeightPx * 2f, pad.bottomSafetyBuffer * 0.5f)
        val usableHeightPx = (pageHeightPx - pad.bottomSafetyBuffer).coerceAtLeast(minUsableHeight)
        val safePageWidthPx = pageWidthPx.coerceAtLeast(1)

        val remainingBlocks = ArrayDeque(blocks)

        fun flushPage() {
            if (currentPageBlocks.isEmpty()) return
            val page = createPage(currentPageBlocks, chapterIndex, pages.size, cumulativeOffsetInChapter)
            pages.add(page)
            cumulativeOffsetInChapter = page.endOffset
            currentPageBlocks = mutableListOf()
            currentHeight = 0f
        }

        while (remainingBlocks.isNotEmpty()) {
            val block = remainingBlocks.removeFirst()
            var remainingHeight = (usableHeightPx - currentHeight).coerceAtLeast(0f)

            if (remainingHeight < pad.lineHeightPx && currentPageBlocks.isNotEmpty()) {
                flushPage()
                remainingHeight = usableHeightPx
            }

            when (block) {
                is ContentBlock.Heading -> {
                    val style = ls.headingStyles[block.level] ?: ls.defaultHeadingStyle
                    val textLayout = textMeasurer.measure(
                        text = block.text,
                        style = style,
                        constraints = Constraints(maxWidth = safePageWidthPx)
                    )
                    val bottomPad = if (block.isSplitAtBottom) 0f else pad.headingBottomPadding
                    val blockHeight = textLayout.size.height + pad.headingTopPadding + bottomPad
                    if (blockHeight <= remainingHeight) {
                        currentPageBlocks.add(block)
                        currentHeight += blockHeight
                    } else {
                        val availForText = remainingHeight - pad.headingTopPadding
                        var lastFittingLine = -1
                        if (availForText > 0f) {
                            for (i in 0 until textLayout.lineCount) {
                                if (textLayout.getLineBottom(i) <= availForText) {
                                    lastFittingLine = i
                                } else {
                                    break
                                }
                            }
                        }

                        if (lastFittingLine >= 0) {
                            val splitIndex = textLayout.getLineEnd(lastFittingLine)
                            if (splitIndex > 0 && splitIndex < block.text.length) {
                                val firstPart = block.text.substring(0, splitIndex).trimEnd()
                                val rawSecond = block.text.substring(splitIndex)
                                val secondPart = rawSecond.trimStart()
                                val leadingTrim = rawSecond.length - secondPart.length
                                if (firstPart.isNotEmpty()) {
                                    currentPageBlocks.add(
                                        ContentBlock.Heading(
                                            text = firstPart,
                                            level = block.level,
                                            isSplit = true,
                                            blockSliceStart = block.sliceStart
                                        ).apply { originalIndex = block.originalIndex }
                                    )
                                }
                                flushPage()
                                if (secondPart.isNotEmpty()) {
                                    remainingBlocks.addFirst(
                                        ContentBlock.Heading(
                                            text = secondPart,
                                            level = block.level,
                                            isSplit = block.isSplit,
                                            blockSliceStart = block.sliceStart + splitIndex + leadingTrim
                                        ).apply { originalIndex = block.originalIndex }
                                    )
                                }
                                continue
                            }
                        }

                        if (currentPageBlocks.isEmpty()) {
                            val maxTextHeight = (usableHeightPx - pad.headingTopPadding).coerceAtLeast(pad.lineHeightPx)
                            val splitIndex = findMaxFittingCharIndex(
                                text = block.text,
                                style = style,
                                maxWidth = safePageWidthPx,
                                maxHeight = maxTextHeight,
                                textMeasurer = textMeasurer
                            )
                            if (splitIndex < block.text.length) {
                                val firstPart = block.text.substring(0, splitIndex).trimEnd().ifEmpty { block.text.substring(0, splitIndex) }
                                val rawSecond = block.text.substring(splitIndex)
                                val secondPart = rawSecond.trimStart()
                                val leadingTrim = rawSecond.length - secondPart.length
                                currentPageBlocks.add(
                                    ContentBlock.Heading(
                                        text = firstPart,
                                        level = block.level,
                                        isSplit = true,
                                        blockSliceStart = block.sliceStart
                                    ).apply { originalIndex = block.originalIndex }
                                )
                                flushPage()
                                if (secondPart.isNotEmpty()) {
                                    remainingBlocks.addFirst(
                                        ContentBlock.Heading(
                                            text = secondPart,
                                            level = block.level,
                                            isSplit = block.isSplit,
                                            blockSliceStart = block.sliceStart + splitIndex + leadingTrim
                                        ).apply { originalIndex = block.originalIndex }
                                    )
                                }
                                continue
                            }
                            currentPageBlocks.add(block)
                            currentHeight += blockHeight
                        } else {
                            remainingBlocks.addFirst(block)
                            flushPage()
                        }
                    }
                }

                is ContentBlock.Paragraph -> {
                    val textLayout = textMeasurer.measure(
                        text = block.text,
                        style = ls.paragraphStyle,
                        constraints = Constraints(maxWidth = safePageWidthPx)
                    )
                    val needsBottomPadding = !block.isSplitAtBottom
                    val blockHeight = textLayout.size.height + (if (needsBottomPadding) pad.paragraphBottomPadding else 0f)

                    if (blockHeight <= remainingHeight) {
                        currentPageBlocks.add(block)
                        currentHeight += blockHeight
                    } else {
                        var lastFittingLine = -1
                        for (i in 0 until textLayout.lineCount) {
                            if (textLayout.getLineBottom(i) <= remainingHeight) {
                                lastFittingLine = i
                            } else {
                                break
                            }
                        }

                        if (lastFittingLine >= 0) {
                            val splitIndex = textLayout.getLineEnd(lastFittingLine)
                            if (splitIndex > 0 && splitIndex < block.text.length) {
                                val firstPart = block.text.substring(0, splitIndex).trimEnd()
                                val rawSecond = block.text.substring(splitIndex)
                                val secondPart = rawSecond.trimStart()
                                val leadingTrim = rawSecond.length - secondPart.length
                                if (firstPart.isNotEmpty()) {
                                    currentPageBlocks.add(
                                        ContentBlock.Paragraph(
                                            text = firstPart,
                                            isSplit = true,
                                            blockSliceStart = block.sliceStart
                                        ).apply { originalIndex = block.originalIndex }
                                    )
                                }
                                flushPage()
                                if (secondPart.isNotEmpty()) {
                                    remainingBlocks.addFirst(
                                        ContentBlock.Paragraph(
                                            text = secondPart,
                                            isSplit = block.isSplit,
                                            blockSliceStart = block.sliceStart + splitIndex + leadingTrim
                                        ).apply { originalIndex = block.originalIndex }
                                    )
                                }
                                continue
                            } else if (splitIndex > 0) {
                                // Все строки влезли, не влез только нижний отступ — кладём без него и закрываем страницу
                                currentPageBlocks.add(
                                    ContentBlock.Paragraph(
                                        text = block.text,
                                        isSplit = true,
                                        blockSliceStart = block.sliceStart
                                    ).apply { originalIndex = block.originalIndex }
                                )
                                flushPage()
                                continue
                            }
                        }

                        if (currentPageBlocks.isEmpty()) {
                            val splitIndex = findMaxFittingCharIndex(
                                text = block.text,
                                style = ls.paragraphStyle,
                                maxWidth = safePageWidthPx,
                                maxHeight = usableHeightPx,
                                textMeasurer = textMeasurer
                            )
                            if (splitIndex < block.text.length) {
                                val firstPart = block.text.substring(0, splitIndex).trimEnd().ifEmpty { block.text.substring(0, splitIndex) }
                                val rawSecond = block.text.substring(splitIndex)
                                val secondPart = rawSecond.trimStart()
                                val leadingTrim = rawSecond.length - secondPart.length
                                currentPageBlocks.add(
                                    ContentBlock.Paragraph(
                                        text = firstPart,
                                        isSplit = true,
                                        blockSliceStart = block.sliceStart
                                    ).apply { originalIndex = block.originalIndex }
                                )
                                flushPage()
                                if (secondPart.isNotEmpty()) {
                                    remainingBlocks.addFirst(
                                        ContentBlock.Paragraph(
                                            text = secondPart,
                                            isSplit = block.isSplit,
                                            blockSliceStart = block.sliceStart + splitIndex + leadingTrim
                                        ).apply { originalIndex = block.originalIndex }
                                    )
                                }
                                continue
                            }
                            currentPageBlocks.add(block)
                            currentHeight += blockHeight
                        } else {
                            remainingBlocks.addFirst(block)
                            flushPage()
                        }
                    }
                }

                is ContentBlock.Quote -> {
                    val quoteWidth = (safePageWidthPx - pad.quoteHorizontalPadding).coerceAtLeast(1)
                    val quoteLayout = textMeasurer.measure(
                        text = block.text,
                        style = ls.quoteTextStyle,
                        constraints = Constraints(maxWidth = quoteWidth)
                    )
                    var authorHeight = 0f
                    if (block.author != null) {
                        val authorLayout = textMeasurer.measure(
                            text = block.author,
                            style = ls.quoteAuthorStyle,
                            constraints = Constraints(maxWidth = quoteWidth)
                        )
                        authorHeight = authorLayout.size.height + pad.quoteAuthorTopPadding
                    }
                    val bottomInner = if (block.isSplitAtBottom) 0f else pad.quoteInnerBottomPadding
                    val chromeVertical = (pad.quoteOuterVerticalPadding * 2) + pad.quoteInnerTopPadding + bottomInner
                    val blockHeight = quoteLayout.size.height + authorHeight + chromeVertical

                    if (blockHeight <= remainingHeight) {
                        currentPageBlocks.add(block)
                        currentHeight += blockHeight
                    } else {
                        // При переносе первой части цитаты author остаётся только на финальной части,
                        // а нижний inner padding обнуляется через isSplit = true.
                        val splitChrome = (pad.quoteOuterVerticalPadding * 2) + pad.quoteInnerTopPadding
                        val spaceForText = remainingHeight - splitChrome
                        var lastFittingLine = -1
                        if (spaceForText > 0f) {
                            for (i in 0 until quoteLayout.lineCount) {
                                if (quoteLayout.getLineBottom(i) <= spaceForText) {
                                    lastFittingLine = i
                                } else {
                                    break
                                }
                            }
                        }

                        if (lastFittingLine >= 0) {
                            // Если все строки текста влезли, но не влез author — отступаем на 1 строку,
                            // чтобы автор не отрывался от цитаты и не выходил за нижнюю границу.
                            val lineIdx = if (lastFittingLine == quoteLayout.lineCount - 1 &&
                                block.author != null &&
                                lastFittingLine > 0
                            ) {
                                lastFittingLine - 1
                            } else {
                                lastFittingLine
                            }
                            val splitIndex = quoteLayout.getLineEnd(lineIdx)
                            if (splitIndex > 0 && splitIndex < block.text.length) {
                                val firstPart = block.text.substring(0, splitIndex).trimEnd()
                                val rawSecond = block.text.substring(splitIndex)
                                val secondPart = rawSecond.trimStart()
                                val leadingTrim = rawSecond.length - secondPart.length
                                if (firstPart.isNotEmpty()) {
                                    currentPageBlocks.add(
                                        ContentBlock.Quote(
                                            text = firstPart,
                                            author = null,
                                            isSplit = true,
                                            blockSliceStart = block.sliceStart
                                        ).apply { originalIndex = block.originalIndex }
                                    )
                                }
                                flushPage()
                                if (secondPart.isNotEmpty()) {
                                    remainingBlocks.addFirst(
                                        ContentBlock.Quote(
                                            text = secondPart,
                                            author = block.author,
                                            isSplit = block.isSplit,
                                            blockSliceStart = block.sliceStart + splitIndex + leadingTrim
                                        ).apply { originalIndex = block.originalIndex }
                                    )
                                }
                                continue
                            } else if (splitIndex > 0 && block.author == null) {
                                currentPageBlocks.add(
                                    ContentBlock.Quote(
                                        text = block.text,
                                        author = null,
                                        isSplit = true,
                                        blockSliceStart = block.sliceStart
                                    ).apply { originalIndex = block.originalIndex }
                                )
                                flushPage()
                                continue
                            }
                        }

                        if (currentPageBlocks.isEmpty()) {
                            val maxTextHeight = (usableHeightPx - splitChrome).coerceAtLeast(pad.lineHeightPx)
                            val splitIndex = findMaxFittingCharIndex(
                                text = block.text,
                                style = ls.quoteTextStyle,
                                maxWidth = quoteWidth,
                                maxHeight = maxTextHeight,
                                textMeasurer = textMeasurer
                            )
                            if (splitIndex < block.text.length) {
                                val firstPart = block.text.substring(0, splitIndex).trimEnd().ifEmpty { block.text.substring(0, splitIndex) }
                                val rawSecond = block.text.substring(splitIndex)
                                val secondPart = rawSecond.trimStart()
                                val leadingTrim = rawSecond.length - secondPart.length
                                currentPageBlocks.add(
                                    ContentBlock.Quote(
                                        text = firstPart,
                                        author = null,
                                        isSplit = true,
                                        blockSliceStart = block.sliceStart
                                    ).apply { originalIndex = block.originalIndex }
                                )
                                flushPage()
                                if (secondPart.isNotEmpty()) {
                                    remainingBlocks.addFirst(
                                        ContentBlock.Quote(
                                            text = secondPart,
                                            author = block.author,
                                            isSplit = block.isSplit,
                                            blockSliceStart = block.sliceStart + splitIndex + leadingTrim
                                        ).apply { originalIndex = block.originalIndex }
                                    )
                                }
                                continue
                            }
                            currentPageBlocks.add(block)
                            currentHeight += blockHeight
                        } else {
                            remainingBlocks.addFirst(block)
                            flushPage()
                        }
                    }
                }

                is ContentBlock.Poem -> {
                    val poemWidth = (safePageWidthPx - pad.poemStartPadding).coerceAtLeast(1)
                    var titleHeight = 0f
                    if (block.title != null) {
                        val titleLayout = textMeasurer.measure(
                            text = block.title,
                            style = ls.poemTitleStyle,
                            constraints = Constraints(maxWidth = poemWidth)
                        )
                        titleHeight = titleLayout.size.height + pad.poemTitleBottomPadding
                    }
                    var authorHeight = 0f
                    if (block.author != null) {
                        val authorLayout = textMeasurer.measure(
                            text = block.author,
                            style = ls.poemAuthorStyle,
                            constraints = Constraints(maxWidth = poemWidth)
                        )
                        authorHeight = authorLayout.size.height + pad.poemAuthorTopPadding
                    }

                    val lineLayouts: List<TextLayoutResult> = block.lines.map {
                        textMeasurer.measure(it, ls.poemLineStyle, constraints = Constraints(maxWidth = poemWidth))
                    }
                    val bottomPad = if (block.isSplitAtBottom) 0f else pad.poemBottomPadding
                    val poemContentHeight = titleHeight + lineLayouts.sumOf { it.size.height.toDouble() }.toFloat() + authorHeight
                    val blockHeight = poemContentHeight + pad.poemTopPadding + bottomPad

                    if (blockHeight <= remainingHeight) {
                        currentPageBlocks.add(block)
                        currentHeight += blockHeight
                    } else {
                        var linesFitted = 0
                        var currentPoemHeight = pad.poemTopPadding + titleHeight
                        for (layout in lineLayouts) {
                            if (currentPoemHeight + layout.size.height <= remainingHeight) {
                                currentPoemHeight += layout.size.height
                                linesFitted++
                            } else {
                                break
                            }
                        }

                        // Если все строки влезли, но не влез author — последнюю строку переносим вместе с author
                        if (linesFitted == block.lines.size && block.author != null && linesFitted > 1) {
                            linesFitted--
                        }

                        if (linesFitted > 0 && linesFitted < block.lines.size) {
                            val firstPartLines = block.lines.take(linesFitted)
                            val secondPartLines = block.lines.drop(linesFitted)
                            val consumedChars = firstPartLines.sumOf { it.length + 1 }

                            currentPageBlocks.add(
                                ContentBlock.Poem(
                                    lines = firstPartLines,
                                    title = block.title,
                                    author = null,
                                    isSplit = true,
                                    blockSliceStart = block.sliceStart
                                ).apply { originalIndex = block.originalIndex }
                            )
                            flushPage()

                            remainingBlocks.addFirst(
                                ContentBlock.Poem(
                                    lines = secondPartLines,
                                    title = null,
                                    author = block.author,
                                    isSplit = block.isSplit,
                                    blockSliceStart = block.sliceStart + consumedChars
                                ).apply { originalIndex = block.originalIndex }
                            )
                        } else if (currentPageBlocks.isEmpty()) {
                            // На пустой странице не влезла даже первая строка (например, гигантская строка без переносов)
                            if (block.lines.size > 1) {
                                val firstLineLen = block.lines.first().length + 1
                                currentPageBlocks.add(
                                    ContentBlock.Poem(
                                        lines = listOf(block.lines.first()),
                                        title = block.title,
                                        author = null,
                                        isSplit = true,
                                        blockSliceStart = block.sliceStart
                                    ).apply { originalIndex = block.originalIndex }
                                )
                                flushPage()
                                remainingBlocks.addFirst(
                                    ContentBlock.Poem(
                                        lines = block.lines.drop(1),
                                        title = null,
                                        author = block.author,
                                        isSplit = block.isSplit,
                                        blockSliceStart = block.sliceStart + firstLineLen
                                    ).apply { originalIndex = block.originalIndex }
                                )
                            } else {
                                val singleLine = block.lines.firstOrNull().orEmpty()
                                val maxLineHeight = (usableHeightPx - pad.poemTopPadding - titleHeight).coerceAtLeast(pad.lineHeightPx)
                                val splitIdx = if (singleLine.isNotEmpty()) {
                                    findMaxFittingCharIndex(singleLine, ls.poemLineStyle, poemWidth, maxLineHeight, textMeasurer)
                                } else 0
                                if (splitIdx > 0 && splitIdx < singleLine.length) {
                                    val firstLine = singleLine.substring(0, splitIdx).trimEnd().ifEmpty { singleLine.substring(0, splitIdx) }
                                    val rawSecond = singleLine.substring(splitIdx)
                                    val secondLine = rawSecond.trimStart()
                                    val leadingTrim = rawSecond.length - secondLine.length
                                    currentPageBlocks.add(
                                        ContentBlock.Poem(
                                            lines = listOf(firstLine),
                                            title = block.title,
                                            author = null,
                                            isSplit = true,
                                            blockSliceStart = block.sliceStart
                                        ).apply { originalIndex = block.originalIndex }
                                    )
                                    flushPage()
                                    if (secondLine.isNotEmpty() || block.author != null) {
                                        remainingBlocks.addFirst(
                                            ContentBlock.Poem(
                                                lines = if (secondLine.isNotEmpty()) listOf(secondLine) else emptyList(),
                                                title = null,
                                                author = block.author,
                                                isSplit = block.isSplit,
                                                blockSliceStart = block.sliceStart + splitIdx + leadingTrim
                                            ).apply { originalIndex = block.originalIndex }
                                        )
                                    }
                                } else {
                                    currentPageBlocks.add(block)
                                    currentHeight += blockHeight
                                }
                            }
                        } else {
                            remainingBlocks.addFirst(block)
                            flushPage()
                        }
                    }
                }

                is ContentBlock.EmptyLine -> {
                    val h = with(density) { block.height.dp.roundToPx() }.toFloat()
                    if (h <= remainingHeight) {
                        currentPageBlocks.add(block)
                        currentHeight += h
                    } else if (currentPageBlocks.isEmpty()) {
                        continue
                    } else {
                        remainingBlocks.addFirst(block)
                        flushPage()
                    }
                }

                is ContentBlock.Image -> {
                    if (pad.imageBlockHeight <= remainingHeight || currentPageBlocks.isEmpty()) {
                        currentPageBlocks.add(block)
                        currentHeight += pad.imageBlockHeight
                    } else {
                        remainingBlocks.addFirst(block)
                        flushPage()
                    }
                }
            }
        }

        if (currentPageBlocks.isNotEmpty()) {
            flushPage()
        }

        return pages.ifEmpty { listOf(Page(emptyList(), chapterIndex, 0)) }
    }

    /** Бинарный поиск максимального индекса символа, который помещается в [maxHeight]. */
    private fun findMaxFittingCharIndex(
        text: String,
        style: TextStyle,
        maxWidth: Int,
        maxHeight: Float,
        textMeasurer: TextMeasurer
    ): Int {
        if (text.length <= 1) return text.length
        val budget = maxHeight.coerceAtLeast(1f)
        var low = 1
        var high = text.length
        var best = 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val layout = textMeasurer.measure(
                text = text.substring(0, mid),
                style = style,
                constraints = Constraints(maxWidth = maxWidth)
            )
            if (layout.size.height <= budget) {
                best = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        // По возможности сдвигаемся к ближайшему пробелу назад, чтобы не рвать слово посередине
        if (best < text.length) {
            val spaceIdx = text.lastIndexOf(' ', startIndex = best - 1)
            if (spaceIdx > best / 2) {
                return spaceIdx + 1
            }
        }
        return best.coerceAtLeast(1)
    }

    private fun createPage(blocks: List<ContentBlock>, chapterIndex: Int, pageIndex: Int, startOffset: Int): Page {
        val charsCount = blocks.sumOf { it.getTextContent().length }
        val endOffset = startOffset + charsCount
        Log.d("TextPaginator", "chapterIndex: $chapterIndex, pageIndex: $pageIndex, startOffset: $startOffset, endOffset: $endOffset, charsCount: $charsCount")
        return Page(blocks.toList(), chapterIndex, pageIndex, startOffset, endOffset)
    }
}
