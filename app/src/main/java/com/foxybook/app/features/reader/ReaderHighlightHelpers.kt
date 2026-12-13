package com.foxybook.app.features.reader

import com.foxybook.app.core.reader.ContentBlock

/**
 * Утилиты работы с выделением текста и позиционированием цитат внутри блоков.
 */
object ReaderHighlightHelpers {

    fun blockEditableText(block: ContentBlock): String = when (block) {
        is ContentBlock.Heading -> block.text
        is ContentBlock.Paragraph -> block.text
        is ContentBlock.Quote -> block.text
        is ContentBlock.Poem -> block.lines.joinToString("\n")
        is ContentBlock.EmptyLine, is ContentBlock.Image -> ""
    }

    fun computeChapterTextOffset(
        blocks: List<ContentBlock>,
        blockIndex: Int,
        charOffsetInBlock: Int
    ): Int {
        if (blocks.isEmpty() || blockIndex < 0) return charOffsetInBlock.coerceAtLeast(0)
        var offset = 0
        val limit = blockIndex.coerceAtMost(blocks.size)
        for (i in 0 until limit) {
            offset += blocks[i].getTextContent().length
        }
        return offset + charOffsetInBlock.coerceAtLeast(0)
    }

    fun expandToSentence(fullText: String, start: Int, end: Int): Pair<Int, Int> {
        if (fullText.isEmpty()) return 0 to 0
        val s = start.coerceIn(0, fullText.length)
        val e = end.coerceIn(s, fullText.length)
        val terminators = charArrayOf('.', '!', '?', '…', '\n')

        var newStart = s
        while (newStart > 0 && fullText[newStart - 1] !in terminators) {
            newStart--
        }
        while (newStart < e && fullText[newStart].isWhitespace()) {
            newStart++
        }

        var newEnd = e
        while (newEnd < fullText.length && fullText[newEnd - 1] !in terminators) {
            newEnd++
        }
        while (newEnd > newStart && fullText[newEnd - 1].isWhitespace()) {
            newEnd--
        }
        return newStart to newEnd.coerceAtLeast(newStart)
    }

    fun expandWordLeft(fullText: String, start: Int): Int {
        if (fullText.isEmpty() || start <= 0) return 0
        var i = (start - 1).coerceIn(0, fullText.lastIndex)
        while (i > 0 && fullText[i].isWhitespace()) i--
        while (i > 0 && !fullText[i - 1].isWhitespace()) i--
        return i
    }

    fun expandWordRight(fullText: String, end: Int): Int {
        if (fullText.isEmpty() || end >= fullText.length) return fullText.length
        var i = end.coerceIn(0, fullText.length)
        while (i < fullText.length && fullText[i].isWhitespace()) i++
        while (i < fullText.length && !fullText[i].isWhitespace()) i++
        return i
    }
}
