package com.foxybook.app.features.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.models.Bookmark
import com.foxybook.app.core.models.HighlightColor
import com.foxybook.app.core.models.ParsedBook
import com.foxybook.app.core.models.TextHighlight
import com.foxybook.app.ui.theme.FoxyTheme
import java.text.DateFormat
import java.util.Date

private enum class BookAnnotationsFilter {
    ALL, BOOKMARKS, QUOTES, HIGHLIGHTS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookSheet(
    book: ParsedBook,
    bookmarks: List<Bookmark>,
    highlights: List<TextHighlight>,
    currentChapter: Int,
    initialTab: Int = 0,
    chapterTitlesExtracted: Map<Int, String> = emptyMap(),
    viewModel: ReaderViewModel,
    snackbarHostState: SnackbarHostState,
    onCopyText: (String) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    val tabs = listOf(
        stringResource(R.string.reader_chapters),
        stringResource(R.string.reader_bookmarks_and_quotes)
    )

    ModalBottomSheet(
        onDismissRequest = { viewModel.onEvent(ReaderEvent.ToggleChapters) },
        sheetState = sheetState,
        dragHandle = { },
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        val foxy = FoxyTheme.colors
        Column(modifier = Modifier.fillMaxWidth().height(520.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { index, title ->
                    val isSelected = selectedTab == index
                    val countBadge = if (index == 1) bookmarks.size + highlights.size else book.chapters.size
                    Surface(
                        onClick = { selectedTab = index },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else foxy.chipBackground,
                        border = if (isSelected) null else BorderStroke(1.dp, foxy.chipBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (index == 0) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.Star,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "$title ($countBadge)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = foxy.cardBorder)

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (selectedTab == 0) {
                    ChaptersList(
                        originalTitles = book.chapters.map { it.title },
                        extractedTitles = chapterTitlesExtracted,
                        currentChapter = currentChapter
                    ) { index ->
                        viewModel.onEvent(ReaderEvent.ChapterChanged(index, resetPosition = true))
                        viewModel.onEvent(ReaderEvent.ToggleChapters)
                    }
                } else {
                    BookmarksAndHighlightsList(
                        bookmarks = bookmarks,
                        highlights = highlights,
                        chapterTitles = book.chapters.map { it.title },
                        chapterTitlesExtracted = chapterTitlesExtracted,
                        viewModel = viewModel,
                        onCopyText = onCopyText
                    )
                }
            }
        }
    }
}

@Composable
internal fun ChaptersList(
    originalTitles: List<String>,
    extractedTitles: Map<Int, String> = emptyMap(),
    currentChapter: Int,
    onSelect: (Int) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        itemsIndexed(originalTitles) { index, originalTitle ->
            val fallbackTitle = stringResource(R.string.reader_chapter, index + 1)
            val displayTitle = extractedTitles[index]?.ifBlank { null } ?: originalTitle.ifBlank { null }
                ?: fallbackTitle
            val isCurrent = index == currentChapter
            val foxy = FoxyTheme.colors

            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(index) },
                color = if (isCurrent) foxy.accentSoft else MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isCurrent) {
                        Icon(
                            Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Spacer(Modifier.size(16.dp))
                    }
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f))
        }
    }
}

@Composable
internal fun BookmarksAndHighlightsList(
    bookmarks: List<Bookmark>,
    highlights: List<TextHighlight>,
    chapterTitles: List<String>,
    chapterTitlesExtracted: Map<Int, String>,
    viewModel: ReaderViewModel,
    onCopyText: (String) -> Unit
) {
    var filter by remember { mutableStateOf(BookAnnotationsFilter.ALL) }
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.SHORT) }

    val showBookmarks = filter == BookAnnotationsFilter.ALL || filter == BookAnnotationsFilter.BOOKMARKS
    val filteredHighlights = when (filter) {
        BookAnnotationsFilter.ALL -> highlights
        BookAnnotationsFilter.BOOKMARKS -> emptyList()
        BookAnnotationsFilter.QUOTES -> highlights.filter { it.isQuoteBookmark || it.note.isNotBlank() || it.tag.isNotBlank() }
        BookAnnotationsFilter.HIGHLIGHTS -> highlights.filter { it.color != HighlightColor.NONE.key }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                BookAnnotationsFilter.ALL to stringResource(R.string.search_tab_all),
                BookAnnotationsFilter.QUOTES to stringResource(R.string.reader_filter_quotes),
                BookAnnotationsFilter.HIGHLIGHTS to stringResource(R.string.reader_filter_highlights),
                BookAnnotationsFilter.BOOKMARKS to stringResource(R.string.reader_bookmarks)
            ).forEach { (f, label) ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        val visibleBookmarks = if (showBookmarks) bookmarks else emptyList()
        if (visibleBookmarks.isEmpty() && filteredHighlights.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.FormatQuote,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.reader_no_bookmarks),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredHighlights, key = { "hl_${it.id}" }) { hl ->
                    val foxy = FoxyTheme.colors
                    val fallbackChapter = stringResource(R.string.reader_chapter, hl.chapterIndex + 1)
                    val chTitle = chapterTitles.getOrNull(hl.chapterIndex)?.ifBlank { null }
                        ?: chapterTitlesExtracted[hl.chapterIndex]?.ifBlank { null }
                        ?: hl.chapterTitle.ifBlank { fallbackChapter }
                    val hlColor = HighlightColor.safeValueOf(hl.color)

                    Surface(
                        onClick = { viewModel.onEvent(ReaderEvent.GoToHighlight(hl)) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = foxy.cardBackground,
                        border = BorderStroke(1.dp, foxy.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(hlColor.swatchColor())
                                )
                                Text(
                                    text = chTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = dateFmt.format(Date(hl.createdAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }

                            Spacer(Modifier.height(6.dp))

                            Row(verticalAlignment = Alignment.Top) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(hlColor.swatchColor())
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = hl.selectedText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (hl.note.isNotBlank() || hl.tag.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (hl.tag.isNotBlank()) {
                                        Surface(shape = RoundedCornerShape(8.dp), color = foxy.accentSoft) {
                                            Text(
                                                text = "#${hl.tag}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (hl.note.isNotBlank()) {
                                        Text(
                                            text = hl.note,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontStyle = FontStyle.Italic,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HighlightColor.PALETTE.forEach { paletteColor ->
                                        val selected = paletteColor == hlColor
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(paletteColor.swatchColor())
                                                .border(
                                                    width = if (selected) 2.dp else 0.dp,
                                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    viewModel.onEvent(ReaderEvent.ChangeExistingHighlightColor(hl, paletteColor))
                                                }
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(
                                        onClick = { viewModel.onEvent(ReaderEvent.OpenQuoteEditorForHighlight(hl)) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = stringResource(R.string.reader_hl_edit_note),
                                            modifier = Modifier.size(17.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = { onCopyText(hl.selectedText) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.ContentCopy,
                                            contentDescription = stringResource(R.string.reader_sel_copy),
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.onEvent(ReaderEvent.DeleteHighlight(hl)) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.cd_delete),
                                            modifier = Modifier.size(17.dp),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                items(visibleBookmarks, key = { "bm_${it.id}" }) { bookmark ->
                    val foxy = FoxyTheme.colors
                    val fallbackChapter = stringResource(R.string.reader_chapter, bookmark.chapterIndex + 1)
                    val chTitle = chapterTitles.getOrNull(bookmark.chapterIndex)?.ifBlank { null }
                        ?: chapterTitlesExtracted[bookmark.chapterIndex]?.ifBlank { null }
                        ?: fallbackChapter

                    Surface(
                        onClick = { viewModel.onEvent(ReaderEvent.GoToBookmark(bookmark)) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = foxy.cardBackground,
                        border = BorderStroke(1.dp, foxy.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.Bookmark,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = chTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = dateFmt.format(Date(bookmark.createdAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                                IconButton(
                                    onClick = { viewModel.onEvent(ReaderEvent.RemoveBookmark(bookmark)) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.cd_delete),
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            if (bookmark.shortTextPreview.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = bookmark.shortTextPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
