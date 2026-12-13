package com.foxybook.app.features.library

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.models.BookGroup
import com.foxybook.app.core.models.LibraryBook
import com.foxybook.app.core.models.ReadStatus
import com.foxybook.app.ui.theme.FoxyTheme

@Composable
fun BookListContent(
    groups: List<BookGroup>,
    viewMode: LibraryViewMode,
    emptyTitle: String,
    emptySubtitle: String,
    selectedBookIds: Set<String> = emptySet(),
    isSelectionMode: Boolean = false,
    onBookClick: (String, Int, String) -> Unit,
    onToggleFavorite: (Int, String) -> Unit,
    onMoveBook: (Int, String) -> Unit,
    onDeleteBook: (Int, String) -> Unit,
    onCoverClick: (String) -> Unit,
    onBookDetails: (LibraryBook) -> Unit = {},
    onSetReadState: (Int, String, String) -> Unit = { _, _, _ -> },
    onLongPressBook: (Int, String) -> Unit = { _, _ -> },
    onToggleSelection: (Int, String) -> Unit = { _, _ -> }
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    if (groups.isEmpty()) {
        EmptyLibraryView(emptyTitle, emptySubtitle)
    } else {
        when (viewMode) {
            LibraryViewMode.LIST -> BookListView(
                groups = groups,
                selectedBookIds = selectedBookIds,
                isSelectionMode = isSelectionMode,
                onBookClick = onBookClick,
                onToggleFavorite = onToggleFavorite,
                onMoveBook = onMoveBook,
                onDeleteBook = onDeleteBook,
                onCoverClick = onCoverClick,
                onBookDetails = onBookDetails,
                onSetReadState = onSetReadState,
                onLongPressBook = onLongPressBook,
                onToggleSelection = onToggleSelection
            )

            LibraryViewMode.COMPACT -> CompactBookListView(
                groups = groups,
                selectedBookIds = selectedBookIds,
                isSelectionMode = isSelectionMode,
                onBookClick = onBookClick,
                onToggleFavorite = onToggleFavorite,
                onMoveBook = onMoveBook,
                onDeleteBook = onDeleteBook,
                onCoverClick = onCoverClick,
                onBookDetails = onBookDetails,
                onSetReadState = onSetReadState,
                onLongPressBook = onLongPressBook,
                onToggleSelection = onToggleSelection
            )

            LibraryViewMode.GRID -> GridBookListView(
                groups = groups,
                selectedBookIds = selectedBookIds,
                isSelectionMode = isSelectionMode,
                onBookClick = onBookClick,
                onToggleFavorite = onToggleFavorite,
                onMoveBook = onMoveBook,
                onDeleteBook = onDeleteBook,
                onCoverClick = onCoverClick,
                onBookDetails = onBookDetails,
                onSetReadState = onSetReadState,
                onLongPressBook = onLongPressBook,
                onToggleSelection = onToggleSelection,
                isLandscape = isLandscape
            )
        }
    }
}

@Composable
private fun ShelfHeader(status: ReadStatus, count: Int) {
    val foxy = FoxyTheme.colors
    val title = stringResource(
        when (status) {
            ReadStatus.READING -> R.string.library_shelf_reading
            ReadStatus.UNREAD -> R.string.library_shelf_unread
            ReadStatus.FINISHED -> R.string.library_shelf_finished
        }
    )
    val icon = when (status) {
        ReadStatus.READING -> Icons.AutoMirrored.Filled.MenuBook
        ReadStatus.UNREAD -> Icons.Default.BookmarkBorder
        ReadStatus.FINISHED -> Icons.Default.CheckCircle
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = foxy.chipBackground,
            border = BorderStroke(1.dp, foxy.chipBorder)
        ) {
            Text(
                text = count.toString(),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EmptyLibraryView(emptyTitle: String, emptySubtitle: String) {
    val foxy = FoxyTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(foxy.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoStories,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = emptyTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = emptySubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookListView(
    groups: List<BookGroup>,
    selectedBookIds: Set<String>,
    isSelectionMode: Boolean,
    onBookClick: (String, Int, String) -> Unit,
    onToggleFavorite: (Int, String) -> Unit,
    onMoveBook: (Int, String) -> Unit,
    onDeleteBook: (Int, String) -> Unit,
    onCoverClick: (String) -> Unit,
    onBookDetails: (LibraryBook) -> Unit = {},
    onSetReadState: (Int, String, String) -> Unit,
    onLongPressBook: (Int, String) -> Unit,
    onToggleSelection: (Int, String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        groups.forEach { group ->
            group.status?.let { status ->
                stickyHeader(key = "shelf-${status.name}") {
                    ShelfHeader(status, group.books.size)
                }
            }
            items(group.books, key = { "${it.id}-${it.format}" }) { book ->
                val key = "${book.id}-${book.format}"
                LibraryBookCard(
                    book = book,
                    isSelected = key in selectedBookIds,
                    onClick = {
                        if (isSelectionMode) onToggleSelection(book.id, book.format)
                        else onBookClick(book.filePath, book.id, book.format)
                    },
                    onLongClick = { onLongPressBook(book.id, book.format) },
                    onToggleFavorite = { onToggleFavorite(book.id, book.format) },
                    onMove = { onMoveBook(book.id, book.format) },
                    onDelete = { onDeleteBook(book.id, book.format) },
                    onCoverClick = { onBookDetails(book) },
                    onSetReadState = { state -> onSetReadState(book.id, book.format, state) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactBookListView(
    groups: List<BookGroup>,
    selectedBookIds: Set<String>,
    isSelectionMode: Boolean,
    onBookClick: (String, Int, String) -> Unit,
    onToggleFavorite: (Int, String) -> Unit,
    onMoveBook: (Int, String) -> Unit,
    onDeleteBook: (Int, String) -> Unit,
    onCoverClick: (String) -> Unit,
    onBookDetails: (LibraryBook) -> Unit = {},
    onSetReadState: (Int, String, String) -> Unit,
    onLongPressBook: (Int, String) -> Unit,
    onToggleSelection: (Int, String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        groups.forEach { group ->
            group.status?.let { status ->
                stickyHeader(key = "shelf-${status.name}") {
                    ShelfHeader(status, group.books.size)
                }
            }
            items(group.books, key = { "${it.id}-${it.format}" }) { book ->
                val key = "${book.id}-${book.format}"
                CompactBookCard(
                    book = book,
                    isSelected = key in selectedBookIds,
                    onClick = {
                        if (isSelectionMode) onToggleSelection(book.id, book.format)
                        else onBookClick(book.filePath, book.id, book.format)
                    },
                    onLongClick = { onLongPressBook(book.id, book.format) },
                    onToggleFavorite = { onToggleFavorite(book.id, book.format) },
                    onMoveToCollection = { onMoveBook(book.id, book.format) },
                    onDeleteBook = { onDeleteBook(book.id, book.format) },
                    onCoverClick = { onBookDetails(book) },
                    onSetReadState = { state -> onSetReadState(book.id, book.format, state) }
                )
            }
        }
    }
}

@Composable
fun GridBookListView(
    groups: List<BookGroup>,
    selectedBookIds: Set<String>,
    isSelectionMode: Boolean,
    onBookClick: (String, Int, String) -> Unit,
    onToggleFavorite: (Int, String) -> Unit,
    onMoveBook: (Int, String) -> Unit,
    onDeleteBook: (Int, String) -> Unit,
    onCoverClick: (String) -> Unit,
    onBookDetails: (LibraryBook) -> Unit = {},
    onSetReadState: (Int, String, String) -> Unit,
    onLongPressBook: (Int, String) -> Unit,
    onToggleSelection: (Int, String) -> Unit,
    isLandscape: Boolean = false
) {
    val columns = if (isLandscape) GridCells.Fixed(4) else GridCells.Fixed(2)

    LazyVerticalGrid(
        columns = columns,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        groups.forEach { group ->
            group.status?.let { status ->
                item(key = "shelf-${status.name}", span = { GridItemSpan(maxLineSpan) }) {
                    ShelfHeader(status, group.books.size)
                }
            }
            gridItems(group.books, key = { "${it.id}-${it.format}" }) { book ->
                val key = "${book.id}-${book.format}"
                GridBookCard(
                    book = book,
                    isSelected = key in selectedBookIds,
                    isSelectionMode = isSelectionMode,
                    onCoverClick = {
                        if (isSelectionMode) onToggleSelection(book.id, book.format)
                        else onBookDetails(book)
                    },
                    onReadClick = {
                        if (isSelectionMode) onToggleSelection(book.id, book.format)
                        else onBookClick(book.filePath, book.id, book.format)
                    },
                    onLongClick = { onLongPressBook(book.id, book.format) },
                    onToggleFavorite = { onToggleFavorite(book.id, book.format) },
                    onMoveToCollection = { onMoveBook(book.id, book.format) },
                    onDeleteBook = { onDeleteBook(book.id, book.format) },
                    onSetReadState = { state -> onSetReadState(book.id, book.format, state) },
                    isLandscape = isLandscape
                )
            }
        }
    }
}
