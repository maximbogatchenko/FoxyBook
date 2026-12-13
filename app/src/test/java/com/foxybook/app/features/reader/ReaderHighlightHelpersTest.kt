package com.foxybook.app.features.reader

import com.foxybook.app.core.models.HighlightColor
import com.foxybook.app.core.models.ReaderTheme
import com.foxybook.app.core.reader.ContentBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderHighlightHelpersTest {

    @Test
    fun `expandToSentence selects full sentence around cursor`() {
        val text = "Первое предложение. Второе важное предложение! Третье предложение?"
        val idx = text.indexOf("важное")
        val (s, e) = ReaderHighlightHelpers.expandToSentence(text, idx, idx + 6)
        assertEquals("Второе важное предложение!", text.substring(s, e))
    }

    @Test
    fun `expandWordLeft and expandWordRight extend selection by word`() {
        val text = "Один два три четыре"
        val start = text.indexOf("два")
        val end = start + 3
        val left = ReaderHighlightHelpers.expandWordLeft(text, start)
        val right = ReaderHighlightHelpers.expandWordRight(text, end)
        assertEquals("Один два три", text.substring(left, right))
    }

    @Test
    fun `computeChapterTextOffset sums preceding block lengths`() {
        val blocks = listOf(
            ContentBlock.Heading("Глава 1", 1),
            ContentBlock.Paragraph("Десятьсимв"),
            ContentBlock.Paragraph("Третий блок текста")
        )
        val offset = ReaderHighlightHelpers.computeChapterTextOffset(blocks, blockIndex = 2, charOffsetInBlock = 7)
        assertEquals("Глава 1".length + "Десятьсимв".length + 7, offset)
    }

    @Test
    fun `sepia and dark themes produce distinct high contrast highlight styles`() {
        val light = resolveReaderColors(ReaderTheme.LIGHT, systemDark = false)
        val sepia = resolveReaderColors(ReaderTheme.SEPIA, systemDark = false)
        val dark = resolveReaderColors(ReaderTheme.DARK, systemDark = true)

        assertTrue(sepia.isSepia)
        assertNotEquals(light.background, sepia.background)
        for (color in HighlightColor.PALETTE) {
            val lStyle = highlightVisualStyle(color, light)
            val sStyle = highlightVisualStyle(color, sepia)
            val dStyle = highlightVisualStyle(color, dark)
            assertNotEquals(lStyle.background, dStyle.background)
            assertNotEquals(sStyle.textColor, dStyle.textColor)
        }
    }
}
