package com.foxybook.app.core.reader

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.foxybook.app.core.models.ReaderSettings
import io.mockk.every
import io.mockk.mockk
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPaginatorTest {

    private val density = Density(density = 2f, fontScale = 1f)
    private val settings = ReaderSettings(fontSize = 18, lineHeight = 1.4f, margins = 20)

    private fun extractMaxWidth(raw: Any?): Int = when (raw) {
        is Constraints -> raw.maxWidth
        is Long -> {
            val boxMethod = Constraints::class.java.getDeclaredMethod("box-impl", Long::class.java)
            (boxMethod.invoke(null, raw) as Constraints).maxWidth
        }
        else -> error("Unexpected constraints argument: $raw")
    }

    /**
     * Создаёт детерминированный [TextMeasurer]: разбивает текст на строки фиксированной
     * ширины (уменьшенной при меньшем [Constraints.maxWidth]) и высоты 40px на строку.
     */
    private fun fakeTextMeasurer(charsPerFullWidthLine: Int = 40, baseWidthPx: Int = 800, lineHeightPx: Int = 40): TextMeasurer {
        val measurer = mockk<TextMeasurer>()
        every {
            measurer.measure(
                text = any<String>(),
                style = any(),
                overflow = any(),
                softWrap = any(),
                maxLines = any(),
                constraints = any(),
                layoutDirection = any(),
                density = any(),
                fontFamilyResolver = any(),
                skipCache = any()
            )
        } answers {
            val text = firstArg<String>()
            val style = secondArg<TextStyle>()
            val maxWidth = extractMaxWidth(invocation.args[5])
            val widthRatio = (maxWidth.toFloat() / baseWidthPx).coerceIn(0.2f, 1.5f)
            val effectiveCharsPerLine = (charsPerFullWidthLine * widthRatio).toInt().coerceAtLeast(4)
            val lineCount = if (text.isEmpty()) 1 else ceil(text.length.toDouble() / effectiveCharsPerLine).toInt().coerceAtLeast(1)
            val scale = if (style.fontSize.value > 22f) 1.5f else 1f
            val hPerLine = (lineHeightPx * scale).toInt()
            val totalHeight = lineCount * hPerLine

            val layout = mockk<TextLayoutResult>()
            every { layout.size } returns IntSize(maxWidth, totalHeight)
            every { layout.lineCount } returns lineCount
            every { layout.getLineBottom(any()) } answers {
                val lineIdx = firstArg<Int>()
                ((lineIdx + 1) * hPerLine).toFloat()
            }
            every { layout.getLineEnd(any(), any()) } answers {
                val lineIdx = firstArg<Int>()
                ((lineIdx + 1) * effectiveCharsPerLine).coerceAtMost(text.length)
            }
            layout
        }
        return measurer
    }

    @Test
    fun `poem after full first page splits across pages instead of overflowing bottom`() {
        val measurer = fakeTextMeasurer()
        // Заполняем почти всю первую страницу параграфом (~15 строк = 600px при usableHeight ~ 720px),
        // затем идёт стихотворение из 20 строк (800px).
        val filler = "А".repeat(40 * 17)
        val poemLines = (1..20).map { "Строка стихотворения номер $it" }
        val blocks = listOf(
            ContentBlock.Paragraph(filler).apply { originalIndex = 0 },
            ContentBlock.Poem(lines = poemLines, title = "Заголовок", author = "Поэт").apply { originalIndex = 1 }
        )

        val pages = TextPaginator.paginate(
            blocks = blocks,
            chapterIndex = 0,
            pageWidthPx = 800,
            pageHeightPx = 820,
            settings = settings,
            textMeasurer = measurer,
            density = density
        )

        // После сброса первой страницы remainingHeight должен обновиться на usableHeightPx,
        // поэтому стихотворение разбивается на несколько страниц, а не целиком кладётся на одну.
        assertTrue("Expected at least 3 pages, got ${pages.size}", pages.size >= 3)

        val poemBlocks = pages.flatMap { it.blocks }.filterIsInstance<ContentBlock.Poem>()
        assertTrue(poemBlocks.size >= 2)
        // Автор должен быть только на последней части стихотворения, не дублируясь на промежуточных.
        for (i in 0 until poemBlocks.lastIndex) {
            assertNull("Split part $i must not carry author", poemBlocks[i].author)
            assertTrue("Split part $i must mark isSplit = true", poemBlocks[i].isSplit)
        }
        assertEquals("Поэт", poemBlocks.last().author)
    }

    @Test
    fun `poem accounts for 24dp start padding when wrapping lines`() {
        val capturedWidths = mutableListOf<Int>()
        val measurer = mockk<TextMeasurer>()
        every {
            measurer.measure(
                text = any<String>(),
                style = any(),
                overflow = any(),
                softWrap = any(),
                maxLines = any(),
                constraints = any(),
                layoutDirection = any(),
                density = any(),
                fontFamilyResolver = any(),
                skipCache = any()
            )
        } answers {
            val maxWidth = extractMaxWidth(invocation.args[5])
            capturedWidths.add(maxWidth)
            mockk<TextLayoutResult>().apply {
                every { size } returns IntSize(maxWidth, 40)
                every { lineCount } returns 1
                every { getLineBottom(any()) } returns 40f
                every { getLineEnd(any(), any()) } returns firstArg<String>().length
            }
        }

        val poem = ContentBlock.Poem(lines = listOf("Короткая строка"), title = null, author = null)
        TextPaginator.paginate(
            blocks = listOf(poem),
            chapterIndex = 0,
            pageWidthPx = 800,
            pageHeightPx = 1000,
            settings = settings,
            textMeasurer = measurer,
            density = density
        )

        // density = 2f -> 24.dp = 48px -> maxWidth для Poem = 800 - 48 = 752
        assertEquals(listOf(752), capturedWidths)
    }

    @Test
    fun `quote split keeps author only on final page`() {
        val measurer = fakeTextMeasurer()
        val longQuoteText = "Длинная цитата, ".repeat(120) // ~1920 символов, не влезет на одну страницу
        val quote = ContentBlock.Quote(text = longQuoteText, author = "— Мудрец").apply { originalIndex = 0 }

        val pages = TextPaginator.paginate(
            blocks = listOf(quote),
            chapterIndex = 0,
            pageWidthPx = 800,
            pageHeightPx = 700,
            settings = settings,
            textMeasurer = measurer,
            density = density
        )

        assertTrue("Long quote should split across pages", pages.size >= 2)
        val quotes = pages.flatMap { it.blocks }.filterIsInstance<ContentBlock.Quote>()
        for (i in 0 until quotes.lastIndex) {
            assertNull("Intermediate quote chunk must not duplicate author", quotes[i].author)
            assertTrue(quotes[i].isSplitAtBottom)
        }
        assertEquals("— Мудрец", quotes.last().author)
        assertFalse(quotes.last().isSplitAtBottom)
    }

    @Test
    fun `shared typography styles ensure heading lineHeight is not smaller than fontSize`() {
        val compactSettings = ReaderSettings(fontSize = 18, lineHeight = 1.0f, margins = 16)
        val h1 = TextPaginator.headingStyle(1, compactSettings)
        assertTrue("Heading h1 lineHeight (${h1.lineHeight.value}) must be >= fontSize (${h1.fontSize.value})",
            h1.lineHeight.value >= h1.fontSize.value)
        assertEquals(compactSettings.fontSize.toFloat(), TextPaginator.paragraphStyle(compactSettings).fontSize.value, 0.01f)
    }

    @Test
    fun `split paragraph preserves exact sliceStart offsets across pages`() {
        val measurer = fakeTextMeasurer(charsPerFullWidthLine = 40, baseWidthPx = 800, lineHeightPx = 40)
        val longText = (1..80).joinToString(" ") { "слово$it" }
        val paragraph = ContentBlock.Paragraph(longText).apply { originalIndex = 0 }

        val pages = TextPaginator.paginate(
            blocks = listOf(paragraph),
            chapterIndex = 0,
            pageWidthPx = 800,
            pageHeightPx = 400,
            settings = settings,
            textMeasurer = measurer,
            density = density
        )

        assertTrue("Expected at least 2 pages, got ${pages.size}", pages.size >= 2)
        val chunks = pages.flatMap { it.blocks }.filterIsInstance<ContentBlock.Paragraph>()
        assertEquals(0, chunks.first().sliceStart)
        for (chunk in chunks) {
            val expected = longText.substring(chunk.sliceStart, chunk.sliceStart + chunk.text.length)
            assertEquals(expected, chunk.text)
        }
    }
}
