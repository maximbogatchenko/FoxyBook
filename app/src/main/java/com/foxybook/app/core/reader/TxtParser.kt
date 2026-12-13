package com.foxybook.app.core.reader

import android.content.Context
import android.net.Uri
import android.util.Log
import com.foxybook.app.core.models.ParsedBook
import com.foxybook.app.core.models.ParsedChapter

class TxtParser(private val context: Context) {
    companion object {
        private const val TAG = "TXT_PARSER"
        private const val SINGLE_CHAPTER_LIMIT = 60_000
        private const val CHUNK_TARGET_SIZE = 35_000
    }

    fun parse(uri: Uri): ParsedBook? {
        Log.d(TAG, "parse: uri=$uri")
        return try {
            val stream = if (uri.scheme == "file") {
                val path = uri.path ?: return null
                java.io.File(path).inputStream()
            } else {
                context.contentResolver.openInputStream(uri)
            } ?: return null

            val bytes = stream.use { it.readBytes() }
            val text = TextEncodingDetector.decodePlainText(bytes)

            val fileName = com.foxybook.app.core.utils.UriUtils.getFileName(context, uri) ?: "Document.txt"
            val chapters = splitIntoChapters(text)

            ParsedBook(
                title = fileName.substringBeforeLast("."),
                author = "Unknown Author",
                chapters = chapters,
                format = "txt"
            )
        } catch (e: Exception) {
            Log.e(TAG, "parse: error", e)
            null
        }
    }

    private fun splitIntoChapters(text: String): List<ParsedChapter> {
        if (text.length <= SINGLE_CHAPTER_LIMIT) {
            return listOf(ParsedChapter(title = "Начало", htmlContent = textToHtml(text)))
        }

        val lines = text.split("\n")
        val chapters = mutableListOf<ParsedChapter>()
        val sb = StringBuilder()
        var partIndex = 1

        for (line in lines) {
            sb.append(line).append('\n')
            if (sb.length >= CHUNK_TARGET_SIZE && line.isBlank()) {
                chapters.add(
                    ParsedChapter(
                        title = "Часть $partIndex",
                        htmlContent = textToHtml(sb.toString())
                    )
                )
                partIndex++
                sb.clear()
            }
        }
        if (sb.isNotEmpty()) {
            chapters.add(
                ParsedChapter(
                    title = if (chapters.isEmpty()) "Начало" else "Часть $partIndex",
                    htmlContent = textToHtml(sb.toString())
                )
            )
        }
        return chapters
    }

    private fun textToHtml(text: String): String {
        return text.split("\n").joinToString("") { line ->
            if (line.isBlank()) "<br/>" else "<p>${escapeHtml(line)}</p>"
        }
    }

    private fun escapeHtml(text: String): String = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
