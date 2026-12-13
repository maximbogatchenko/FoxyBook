package com.foxybook.app.features.reader

import androidx.compose.ui.graphics.Color
import com.foxybook.app.core.models.HighlightColor
import com.foxybook.app.core.models.ReaderTheme

data class ReaderColors(
    val background: Color,
    val text: Color,
    val textSecondary: Color,
    val quoteBackground: Color,
    val quoteBorder: Color,
    val selectionHighlight: Color,
    val isDark: Boolean = false,
    val isSepia: Boolean = false
)

data class HighlightVisualStyle(
    val background: Color,
    val textColor: Color?,
    val underline: Color? = null
)

fun readerColors(darkTheme: Boolean): ReaderColors = if (darkTheme) {
    ReaderColors(
        background = Color(0xFF141417),
        text = Color(0xFFE6E6EA),
        textSecondary = Color(0xFFA0A0AA),
        quoteBackground = Color(0xFF1E1E24),
        quoteBorder = Color(0xFF44444F),
        selectionHighlight = Color(0x40FF9F5A),
        isDark = true,
        isSepia = false
    )
} else {
    ReaderColors(
        background = Color(0xFFFAF7F4),
        text = Color(0xFF1A1715),
        textSecondary = Color(0xFF6B625C),
        quoteBackground = Color(0xFFF1ECE6),
        quoteBorder = Color(0xFFD5CCC4),
        selectionHighlight = Color(0x40E06D22),
        isDark = false,
        isSepia = false
    )
}

fun sepiaReaderColors(): ReaderColors = ReaderColors(
    background = Color(0xFFF4ECD8),
    text = Color(0xFF3B2F22),
    textSecondary = Color(0xFF786855),
    quoteBackground = Color(0xFFEBE0C8),
    quoteBorder = Color(0xFFCBBBA0),
    selectionHighlight = Color(0x45C96A24),
    isDark = false,
    isSepia = true
)

fun amoledReaderColors(): ReaderColors = ReaderColors(
    background = Color(0xFF000000),
    text = Color(0xFFEEEEEE),
    textSecondary = Color(0xFFA0A0AA),
    quoteBackground = Color(0xFF101012),
    quoteBorder = Color(0xFF33333A),
    selectionHighlight = Color(0x40FF9F5A),
    isDark = true,
    isSepia = false
)

fun resolveReaderColors(theme: ReaderTheme, systemDark: Boolean): ReaderColors = when (theme) {
    ReaderTheme.LIGHT -> readerColors(false)
    ReaderTheme.SEPIA -> sepiaReaderColors()
    ReaderTheme.DARK -> readerColors(true)
    ReaderTheme.AMOLED -> amoledReaderColors()
    ReaderTheme.SYSTEM -> readerColors(systemDark)
}

/**
 * Цвет кружка палитры в UI выбора цвета (панель выделения, редактор цитаты).
 */
fun HighlightColor.swatchColor(): Color = when (this) {
    HighlightColor.NONE -> Color(0xFF9E9E9E)
    HighlightColor.YELLOW -> Color(0xFFFBC02D)
    HighlightColor.GREEN -> Color(0xFF4CAF50)
    HighlightColor.BLUE -> Color(0xFF29B6F6)
    HighlightColor.PINK -> Color(0xFFEC407A)
    HighlightColor.PURPLE -> Color(0xFFAB47BC)
}

/**
 * Возвращает контрастные цвета фона и текста для выделения в зависимости от темы чтения
 * (светлая, сепия/бумажная, тёмная, AMOLED).
 */
fun highlightVisualStyle(color: HighlightColor, readerColors: ReaderColors): HighlightVisualStyle {
    if (color == HighlightColor.NONE) {
        return HighlightVisualStyle(
            background = Color.Transparent,
            textColor = null,
            underline = if (readerColors.isDark) Color(0x99FF9F5A) else Color(0x99E06D22)
        )
    }

    return when {
        readerColors.isDark -> when (color) {
            HighlightColor.YELLOW -> HighlightVisualStyle(Color(0x6BB58900), Color(0xFFFFF8E1))
            HighlightColor.GREEN -> HighlightVisualStyle(Color(0x6B2E7D32), Color(0xFFE8F5E9))
            HighlightColor.BLUE -> HighlightVisualStyle(Color(0x6B1565C0), Color(0xFFE3F2FD))
            HighlightColor.PINK -> HighlightVisualStyle(Color(0x6BAD1457), Color(0xFFFCE4EC))
            HighlightColor.PURPLE -> HighlightVisualStyle(Color(0x6B6A1B9A), Color(0xFFF3E5F5))
            HighlightColor.NONE -> HighlightVisualStyle(Color.Transparent, null)
        }
        readerColors.isSepia -> when (color) {
            HighlightColor.YELLOW -> HighlightVisualStyle(Color(0x99F9D95B), Color(0xFF2D2318))
            HighlightColor.GREEN -> HighlightVisualStyle(Color(0x8893D38C), Color(0xFF1F2B1D))
            HighlightColor.BLUE -> HighlightVisualStyle(Color(0x8884C2EA), Color(0xFF1A2530))
            HighlightColor.PINK -> HighlightVisualStyle(Color(0x88F2A0B8), Color(0xFF331B23))
            HighlightColor.PURPLE -> HighlightVisualStyle(Color(0x88C5A0EE), Color(0xFF281C33))
            HighlightColor.NONE -> HighlightVisualStyle(Color.Transparent, null)
        }
        else -> when (color) {
            HighlightColor.YELLOW -> HighlightVisualStyle(Color(0x99FFE066), Color(0xFF1A1715))
            HighlightColor.GREEN -> HighlightVisualStyle(Color(0x88A3E6A1), Color(0xFF122314))
            HighlightColor.BLUE -> HighlightVisualStyle(Color(0x8894D2FF), Color(0xFF10212E))
            HighlightColor.PINK -> HighlightVisualStyle(Color(0x88FFAEC9), Color(0xFF2B121B))
            HighlightColor.PURPLE -> HighlightVisualStyle(Color(0x88D4B2FF), Color(0xFF221433))
            HighlightColor.NONE -> HighlightVisualStyle(Color.Transparent, null)
        }
    }
}
