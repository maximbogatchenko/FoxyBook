package com.foxybook.app.features.library

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.models.BookCollection
import com.foxybook.app.core.models.BookGroup
import com.foxybook.app.core.models.LibraryBook
import com.foxybook.app.ui.theme.FoxyTheme

@Composable
fun CollectionsContent(
    collections: List<BookCollection>,
    selectedCollectionId: String?,
    books: List<LibraryBook>,
    groups: List<BookGroup> = emptyList(),
    viewMode: LibraryViewMode,
    isSearchActive: Boolean = false,
    selectedBookIds: Set<String> = emptySet(),
    isSelectionMode: Boolean = false,
    onCollectionClick: (String?) -> Unit,
    onRenameCollection: (String) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onBookClick: (String, Int, String) -> Unit,
    onToggleFavorite: (Int, String) -> Unit,
    onMoveBook: (Int, String) -> Unit,
    onDeleteBook: (Int, String) -> Unit,
    onCoverClick: (String) -> Unit,
    onBookDetails: (LibraryBook) -> Unit = {},
    onCreateCollection: () -> Unit = {},
    onSetReadState: (Int, String, String) -> Unit = { _, _, _ -> },
    onLongPressBook: (Int, String) -> Unit = { _, _ -> },
    onToggleSelection: (Int, String) -> Unit = { _, _ -> }
) {
    val foxy = FoxyTheme.colors

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "all_folders") {
                CollectionChipPill(
                    label = stringResource(R.string.library_all_folders),
                    selected = selectedCollectionId == null,
                    onClick = { onCollectionClick(null) }
                )
            }
            items(collections, key = { it.id }) { collection ->
                val count = books.count { collection.id in it.collectionIds }
                CollectionChipPill(
                    label = "${collection.name} · $count",
                    selected = selectedCollectionId == collection.id,
                    showFolderIcon = true,
                    onClick = { onCollectionClick(collection.id) }
                )
            }
            item(key = "add_collection") {
                Surface(
                    onClick = onCreateCollection,
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = foxy.accentSoft,
                    border = BorderStroke(1.dp, foxy.chipBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.collection_create),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (selectedCollectionId != null) {
            BookListContent(
                groups = groups,
                viewMode = viewMode,
                emptyTitle = if (isSearchActive) {
                    stringResource(R.string.library_search_empty_title)
                } else {
                    stringResource(R.string.library_empty_collection_title)
                },
                emptySubtitle = if (isSearchActive) {
                    stringResource(R.string.library_search_empty_subtitle)
                } else {
                    stringResource(R.string.library_empty_collection_subtitle)
                },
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
        } else if (collections.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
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
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(34.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.library_no_collections_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.library_no_collections_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onCreateCollection,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.collection_create), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(collections, key = { it.id }) { collection ->
                    val count = books.count { collection.id in it.collectionIds }
                    var showMenu by remember { mutableStateOf(false) }

                    Surface(
                        onClick = { onCollectionClick(collection.id) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = foxy.cardBackground,
                        border = BorderStroke(1.dp, foxy.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(foxy.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = collection.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.library_books_count_format, count),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showMenu = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = stringResource(R.string.cd_more),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.collection_rename)) },
                                        onClick = {
                                            showMenu = false
                                            onRenameCollection(collection.id)
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(R.string.cd_delete),
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            onDeleteCollection(collection.id)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Delete,
                                                null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionChipPill(
    label: String,
    selected: Boolean,
    showFolderIcon: Boolean = false,
    onClick: () -> Unit
) {
    val foxy = FoxyTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else foxy.chipBackground,
        border = if (selected) null else BorderStroke(1.dp, foxy.chipBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showFolderIcon) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
