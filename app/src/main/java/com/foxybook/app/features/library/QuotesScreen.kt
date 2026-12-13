package com.foxybook.app.features.library

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.models.Bookmark
import com.foxybook.app.core.models.HighlightColor
import com.foxybook.app.core.models.TextHighlight
import com.foxybook.app.features.reader.HighlightEditorDialog
import com.foxybook.app.features.reader.swatchColor
import com.foxybook.app.ui.theme.FoxyTheme
import kotlinx.coroutines.launch
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuotesScreen(
    viewModel: QuotesViewModel,
    onBackClick: () -> Unit,
    onOpenInReader: (
        bookId: Int,
        format: String,
        filePath: String,
        chapterIndex: Int,
        textOffset: Int,
        scrollPosition: Int,
        pageIndex: Int
    ) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val foxy = FoxyTheme.colors
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val copiedStr = stringResource(R.string.reader_sel_copied)
    val fileMissingStr = stringResource(R.string.reader_open_error)
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }

    val copyText: (String) -> Unit = { txt ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("FoxyBook Quote", txt))
        scope.launch { snackbarHostState.showSnackbar(copiedStr) }
    }

    val openTarget: (Int, String, String, Int, Int, Int, Int) -> Unit =
        { bookId, fmt, path, ch, off, scroll, page ->
            val exists = path.isNotBlank() && (path.startsWith("content://") || File(path).exists())
            if (exists && fmt.isNotBlank()) {
                onOpenInReader(bookId, fmt, path, ch, off, scroll, page)
            } else {
                scope.launch { snackbarHostState.showSnackbar(fileMissingStr) }
            }
        }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.quotes_collection_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                modifier = Modifier.statusBarsPadding()
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.navigationBarsPadding()) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = { Text(stringResource(R.string.quotes_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.cd_clear))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            // Type filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    QuotesFilter.ALL to stringResource(R.string.search_tab_all),
                    QuotesFilter.QUOTES to stringResource(R.string.reader_filter_quotes),
                    QuotesFilter.HIGHLIGHTS to stringResource(R.string.reader_filter_highlights),
                    QuotesFilter.BOOKMARKS to stringResource(R.string.reader_bookmarks)
                ).forEach { (f, label) ->
                    FilterChip(
                        selected = state.filter == f,
                        onClick = { viewModel.setFilter(f) },
                        label = { Text(label) }
                    )
                }

                Spacer(Modifier.width(4.dp))
                HighlightColor.PALETTE.forEach { hlColor ->
                    val selected = state.selectedColor == hlColor
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(hlColor.swatchColor())
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else foxy.chipBorder,
                                shape = CircleShape
                            )
                            .clickable { viewModel.toggleColorFilter(hlColor) }
                    )
                }
            }

            if (state.availableTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.availableTags.forEach { tag ->
                        FilterChip(
                            selected = state.selectedTag.equals(tag, ignoreCase = true),
                            onClick = { viewModel.toggleTagFilter(tag) },
                            label = { Text("#$tag", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            val itemsHighlights = state.filteredHighlights
            val itemsBookmarks = state.filteredBookmarks

            if (itemsHighlights.isEmpty() && itemsBookmarks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(foxy.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FormatQuote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.quotes_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.quotes_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(itemsHighlights, key = { "hl_${it.id}" }) { hl ->
                        val book = state.booksById[hl.bookId]
                        val title = hl.bookTitle.ifBlank { book?.title.orEmpty() }
                        val format = hl.bookFormat.ifBlank { book?.format.orEmpty() }
                        val filePath = hl.bookFilePath.ifBlank { book?.filePath.orEmpty() }
                        GlobalHighlightCard(
                            highlight = hl,
                            bookTitle = title,
                            dateText = dateFmt.format(Date(hl.createdAt)),
                            onClick = {
                                openTarget(hl.bookId, format, filePath, hl.chapterIndex, hl.textOffset, hl.blockIndex, hl.pageIndex)
                            },
                            onChangeColor = { color -> viewModel.changeHighlightColor(hl, color) },
                            onEdit = { viewModel.startEditing(hl) },
                            onCopy = { copyText(hl.selectedText) },
                            onDelete = { viewModel.deleteHighlight(hl) }
                        )
                    }

                    items(itemsBookmarks, key = { "bm_${it.id}" }) { bm ->
                        val book = state.booksById[bm.bookId]
                        GlobalBookmarkCard(
                            bookmark = bm,
                            bookTitle = book?.title.orEmpty(),
                            dateText = dateFmt.format(Date(bm.createdAt)),
                            onClick = {
                                openTarget(
                                    bm.bookId,
                                    book?.format.orEmpty(),
                                    book?.filePath.orEmpty(),
                                    bm.chapterIndex,
                                    bm.textOffset,
                                    bm.scrollPosition,
                                    bm.pageIndex
                                )
                            },
                            onDelete = { viewModel.deleteBookmark(bm) }
                        )
                    }
                }
            }
        }
    }

    val editing = state.editingHighlight
    if (editing != null) {
        HighlightEditorDialog(
            selectedText = editing.selectedText,
            initialColor = HighlightColor.safeValueOf(editing.color),
            initialNote = editing.note,
            initialTag = editing.tag,
            initialIsQuoteBookmark = editing.isQuoteBookmark,
            onDismiss = { viewModel.dismissEditing() },
            onSave = { hlColor, note, tag, isQuote ->
                viewModel.saveEditedHighlight(hlColor, note, tag, isQuote)
            }
        )
    }
}

@Composable
private fun GlobalHighlightCard(
    highlight: TextHighlight,
    bookTitle: String,
    dateText: String,
    onClick: () -> Unit,
    onChangeColor: (HighlightColor) -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    val foxy = FoxyTheme.colors
    val hlColor = HighlightColor.safeValueOf(highlight.color)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = foxy.cardBackground,
        border = BorderStroke(1.dp, foxy.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(hlColor.swatchColor())
                )
                Column(modifier = Modifier.weight(1f)) {
                    if (bookTitle.isNotBlank()) {
                        Text(
                            text = bookTitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = highlight.chapterTitle.ifBlank {
                            stringResource(R.string.reader_chapter, highlight.chapterIndex + 1)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(40.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(hlColor.swatchColor())
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = highlight.selectedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (highlight.note.isNotBlank() || highlight.tag.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (highlight.tag.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(8.dp), color = foxy.accentSoft) {
                            Text(
                                text = "#${highlight.tag}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (highlight.note.isNotBlank()) {
                        Text(
                            text = highlight.note,
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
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
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(paletteColor.swatchColor())
                                .border(
                                    width = if (selected) 2.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { onChangeColor(paletteColor) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = stringResource(R.string.reader_hl_edit_note),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = stringResource(R.string.reader_sel_copy),
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.cd_delete),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlobalBookmarkCard(
    bookmark: Bookmark,
    bookTitle: String,
    dateText: String,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val foxy = FoxyTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = foxy.cardBackground,
        border = BorderStroke(1.dp, foxy.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Bookmark,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    if (bookTitle.isNotBlank()) {
                        Text(
                            text = bookTitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = bookmark.chapterTitle.ifBlank {
                            stringResource(R.string.reader_chapter, bookmark.chapterIndex + 1)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
