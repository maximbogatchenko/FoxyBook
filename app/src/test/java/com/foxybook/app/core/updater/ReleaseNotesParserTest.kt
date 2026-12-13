package com.foxybook.app.core.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesParserTest {

    @Test
    fun `parses markdown sections and classifies kinds`() {
        val md = """
            ## Новые возможности
            - Добавлены **цветные выделения** текста
            - Поддержка [GitHub Releases](https://github.com/maximbogatchenko/FoxyBook)

            ### Исправления ошибок
            * Починен переход к `следующей главе`
            1. Исправлена адаптивная иконка
        """.trimIndent()

        val sections = parseReleaseNotesSections(md)
        assertEquals(2, sections.size)

        assertEquals("Новые возможности", sections[0].title)
        assertEquals(ReleaseNoteKind.NEW_FEATURES, sections[0].kind)
        assertEquals(
            listOf("Добавлены цветные выделения текста", "Поддержка GitHub Releases"),
            sections[0].items
        )

        assertEquals("Исправления ошибок", sections[1].title)
        assertEquals(ReleaseNoteKind.FIXES, sections[1].kind)
        assertEquals(
            listOf("Починен переход к следующей главе", "Исправлена адаптивная иконка"),
            sections[1].items
        )
    }

    @Test
    fun `handles blank markdown and plain bullet list`() {
        assertTrue(parseReleaseNotesSections("   \n  ").isEmpty())

        val plain = parseReleaseNotesSections("- Улучшена скорость\n- Обновлён интерфейс")
        assertEquals(1, plain.size)
        assertEquals(null, plain[0].title)
        assertEquals(ReleaseNoteKind.GENERAL, plain[0].kind)
        assertEquals(2, plain[0].items.size)
    }
}
