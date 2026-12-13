package com.foxybook.app.core.reader

/**
 * Parsed content block for native Compose rendering.
 * Each block is one visual unit (paragraph, heading, quote, etc.).
 *
 * [sliceStart] tracks the character offset of this chunk within the original
 * unsplit block when [TextPaginator] splits a block across pages.
 */
sealed class ContentBlock(
    val isSplitAtBottom: Boolean = false,
    val sliceStart: Int = 0,
    @Volatile var originalIndex: Int = -1
) {
    data class Heading(
        val text: String,
        val level: Int,
        val isSplit: Boolean = false,
        val blockSliceStart: Int = 0
    ) : ContentBlock(isSplitAtBottom = isSplit, sliceStart = blockSliceStart)

    data class Paragraph(
        val text: String,
        val isSplit: Boolean = false,
        val blockSliceStart: Int = 0
    ) : ContentBlock(isSplitAtBottom = isSplit, sliceStart = blockSliceStart)

    data class Quote(
        val text: String,
        val author: String? = null,
        val isSplit: Boolean = false,
        val blockSliceStart: Int = 0
    ) : ContentBlock(isSplitAtBottom = isSplit, sliceStart = blockSliceStart)

    data class Poem(
        val lines: List<String>,
        val title: String? = null,
        val author: String? = null,
        val isSplit: Boolean = false,
        val blockSliceStart: Int = 0
    ) : ContentBlock(isSplitAtBottom = isSplit, sliceStart = blockSliceStart)

    data class EmptyLine(val height: Int = 8) : ContentBlock()

    data class Image(val src: String, val alt: String = "") : ContentBlock()

    fun getTextContent(): String = when (this) {
        is Heading -> text
        is Paragraph -> text
        is Quote -> text + (author ?: "")
        is Poem -> (title ?: "") + lines.joinToString(" ") + (author ?: "")
        else -> ""
    }
}
