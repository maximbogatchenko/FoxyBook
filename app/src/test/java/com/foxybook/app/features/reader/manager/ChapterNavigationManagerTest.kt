package com.foxybook.app.features.reader.manager

import com.foxybook.app.core.database.BookDataRepository
import com.foxybook.app.core.models.ParsedBook
import com.foxybook.app.core.models.ParsedChapter
import com.foxybook.app.core.models.ReadingPosition
import com.foxybook.app.core.reader.BookParser
import com.foxybook.app.features.reader.ReaderState
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterNavigationManagerTest {

    private fun parsedBook(): ParsedBook = ParsedBook(
        title = "Тест",
        author = "Автор",
        format = "fb2",
        filePath = "/tmp/book.fb2",
        chapters = listOf(
            ParsedChapter(title = "Глава 1", htmlContent = "<p>Первый абзац первой главы</p>"),
            ParsedChapter(title = "Глава 2", htmlContent = "<p>Первый абзац второй главы</p>"),
            ParsedChapter(title = "Глава 3", htmlContent = "<p>Первый абзац третьей главы</p>")
        )
    )

    @Test
    fun `loadBook restores saved chapter page and offset from repository`() = runBlocking {
        val bookParser = mockk<BookParser>()
        val repo = mockk<BookDataRepository>(relaxed = true)
        coEvery { bookParser.parse("/tmp/book.fb2", "fb2", 10) } returns parsedBook()
        every { repo.getBookmarksForBook(10) } returns flowOf(emptyList())
        every { repo.getHighlightsForBook(10) } returns flowOf(emptyList())
        every { repo.getReadingPosition(10, "fb2") } returns flowOf(
            ReadingPosition(
                bookId = 10,
                format = "fb2",
                chapterIndex = 2,
                pageIndex = 4,
                scrollPosition = 1,
                scrollOffset = 35,
                textOffset = 820
            )
        )

        val manager = ChapterNavigationManager(bookParser, repo)
        val flow = MutableStateFlow(ReaderState())

        val result = manager.loadBook("/tmp/book.fb2", 10, "fb2", flow.value, flow, this)
        manager.cancelPendingJobs()

        assertFalse(result.isLoading)
        assertTrue(result.positionRestored)
        assertEquals(2, result.currentChapter)
        assertEquals(4, result.pageCurrent)
        assertEquals(1, result.scrollY)
        assertEquals(35, result.scrollOffset)
        assertEquals(820, result.textOffset)
        assertTrue(result.lastPositionRestoreTrigger > 0L)
    }

    @Test
    fun `loadBook resets offsets to start when repository has no saved position`() = runBlocking {
        val bookParser = mockk<BookParser>()
        val repo = mockk<BookDataRepository>(relaxed = true)
        coEvery { bookParser.parse("/tmp/book.fb2", "fb2", 11) } returns parsedBook()
        every { repo.getBookmarksForBook(11) } returns flowOf(emptyList())
        every { repo.getHighlightsForBook(11) } returns flowOf(emptyList())
        every { repo.getReadingPosition(11, "fb2") } returns flowOf(null)

        val manager = ChapterNavigationManager(bookParser, repo)
        val initial = ReaderState(
            currentChapter = 2,
            pageCurrent = 5,
            scrollY = 3,
            scrollOffset = 20,
            textOffset = 900
        )
        val flow = MutableStateFlow(initial)

        val result = manager.loadBook("/tmp/book.fb2", 11, "fb2", flow.value, flow, this)
        manager.cancelPendingJobs()

        assertFalse(result.isLoading)
        assertTrue(result.positionRestored)
        assertEquals(0, result.currentChapter)
        assertEquals(0, result.pageCurrent)
        assertEquals(0, result.scrollY)
        assertEquals(0, result.scrollOffset)
        assertEquals(0, result.textOffset)
        assertTrue(result.lastPositionRestoreTrigger > 0L)
    }

    @Test
    fun `loadBook uses initialTarget when opening directly to a quote`() = runBlocking {
        val bookParser = mockk<BookParser>()
        val repo = mockk<BookDataRepository>(relaxed = true)
        coEvery { bookParser.parse("/tmp/book.fb2", "fb2", 12) } returns parsedBook()
        every { repo.getBookmarksForBook(12) } returns flowOf(emptyList())
        every { repo.getHighlightsForBook(12) } returns flowOf(emptyList())
        every { repo.getReadingPosition(12, "fb2") } returns flowOf(
            ReadingPosition(bookId = 12, format = "fb2", chapterIndex = 0, pageIndex = 1, textOffset = 50)
        )

        val manager = ChapterNavigationManager(bookParser, repo)
        val flow = MutableStateFlow(ReaderState())
        val target = InitialReaderTarget(chapterIndex = 1, textOffset = 12, scrollPosition = 0, pageIndex = 0)

        val result = manager.loadBook("/tmp/book.fb2", 12, "fb2", flow.value, flow, this, target)
        manager.cancelPendingJobs()

        assertFalse(result.isLoading)
        assertEquals(1, result.currentChapter)
        assertEquals(12, result.textOffset)
    }

    @Test
    fun `findNearestNonEmptyChapter skips empty chapters forward then falls back backward`() = runBlocking {
        val nonEmpty = setOf(2, 4)
        assertEquals(2, findNearestNonEmptyChapter(start = 0, chapterCount = 5) { it in nonEmpty })
        assertEquals(4, findNearestNonEmptyChapter(start = 3, chapterCount = 5) { it in nonEmpty })

        val onlyEarly = setOf(1)
        assertEquals(1, findNearestNonEmptyChapter(start = 3, chapterCount = 5) { it in onlyEarly })
        assertEquals(-1, findNearestNonEmptyChapter(start = 0, chapterCount = 5) { false })
    }

    @Test
    fun `loadBook skips chain of empty leading chapters automatically`() = runBlocking {
        val bookWithEmptyIntro = ParsedBook(
            title = "Книга",
            author = "Автор",
            format = "fb2",
            filePath = "/tmp/empty_intro.fb2",
            chapters = listOf(
                ParsedChapter(title = "Обложка", htmlContent = ""),
                ParsedChapter(title = "Разделитель", htmlContent = "   "),
                ParsedChapter(title = "Глава 1", htmlContent = "<p>Текст первой главы</p>")
            )
        )
        val bookParser = mockk<BookParser>()
        val repo = mockk<BookDataRepository>(relaxed = true)
        coEvery { bookParser.parse("/tmp/empty_intro.fb2", "fb2", 13) } returns bookWithEmptyIntro
        every { repo.getBookmarksForBook(13) } returns flowOf(emptyList())
        every { repo.getHighlightsForBook(13) } returns flowOf(emptyList())
        every { repo.getReadingPosition(13, "fb2") } returns flowOf(null)

        val manager = ChapterNavigationManager(bookParser, repo)
        val flow = MutableStateFlow(ReaderState())

        val result = manager.loadBook("/tmp/empty_intro.fb2", 13, "fb2", flow.value, flow, this)
        manager.cancelPendingJobs()

        assertFalse(result.isLoading)
        assertTrue(result.positionRestored)
        assertEquals(2, result.currentChapter)
    }
}
