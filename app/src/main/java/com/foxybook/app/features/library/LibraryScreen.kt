package com.foxybook.app.features.library

import android.content.res.Configuration
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.models.LibraryBook
import com.foxybook.app.core.models.LibrarySortSpec
import com.foxybook.app.core.models.LibraryTab
import com.foxybook.app.ui.components.CoverViewer
import com.foxybook.app.ui.theme.FoxyTheme

private data class ContentKey(
    val tab: LibraryTab,
    val collectionId: String?,
    val sortSpec: LibrarySortSpec,
    val searchQuery: String
)

private fun ContentKey(state: LibraryState) = ContentKey(
    tab = state.currentTab,
    collectionId = state.selectedCollectionId,
    sortSpec = state.sortSpec,
    searchQuery = state.searchQuery
)

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onBookClick: (String, Int, String) -> Unit,
    onOpenQuotes: () -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    var coverViewerUrl by remember { mutableStateOf<String?>(null) }
    var selectedBookForDetails by remember { mutableStateOf<LibraryBook?>(null) }
    var isSearchOpen by remember { mutableStateOf(false) }
    var showMenuSheet by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            Log.d("LibraryScreen", "Importing ${uris.size} books: $uris")
            uris.forEach { uri -> viewModel.importBook(uri, context) }
        }
    }

    LaunchedEffect(state.importError) {
        state.importError?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissImportError()
        }
    }

    val favoritesCount = remember(state.allBooks) { state.allBooks.count { it.isFavorite } }
    val historyCount = remember(state.allBooks) { state.allBooks.count { it.lastReadDate > 0 } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (state.isImporting) ImportingOverlay()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            if (state.isSelectionMode) {
                LibrarySelectionTopBar(
                    selectedCount = state.selectedBookIds.size,
                    onClearSelection = { viewModel.onEvent(LibraryEvent.ClearSelection) },
                    onSelectAll = { viewModel.onEvent(LibraryEvent.SelectAll) },
                    onBatchFavorite = { viewModel.onEvent(LibraryEvent.BatchToggleFavorite) },
                    onBatchCollection = { viewModel.onEvent(LibraryEvent.BatchShowCollectionDialog) },
                    onBatchDelete = { viewModel.onEvent(LibraryEvent.BatchDeleteSelected) }
                )
            } else {
                LibraryHeader(
                    isLandscape = isLandscape,
                    isSearchOpen = isSearchOpen || state.searchQuery.isNotEmpty(),
                    hasActiveFilter = state.sortSpec.groupByStatus ||
                        state.sortSpec.field != LibrarySortSpec.DEFAULT.field ||
                        state.viewMode != LibraryViewMode.LIST,
                    onToggleSearch = {
                        if (isSearchOpen) {
                            isSearchOpen = false
                            viewModel.onEvent(LibraryEvent.SearchQueryChanged(""))
                        } else {
                            isSearchOpen = true
                        }
                    },
                    onOpenQuotes = onOpenQuotes,
                    onImportBook = {
                        importLauncher.launch(
                            arrayOf(
                                "application/epub+zip",
                                "application/x-fictionbook+xml",
                                "application/x-mobipocket-ebook",
                                "application/octet-stream",
                                "text/plain"
                            )
                        )
                    },
                    onOpenMenu = { showMenuSheet = true }
                )
            }

            AnimatedVisibility(
                visible = isSearchOpen && !state.isSelectionMode,
                enter = expandVertically(tween(200)) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
            ) {
                LibrarySearchField(
                    query = state.searchQuery,
                    onQueryChanged = { viewModel.onEvent(LibraryEvent.SearchQueryChanged(it)) },
                    onClose = {
                        isSearchOpen = false
                        viewModel.onEvent(LibraryEvent.SearchQueryChanged(""))
                    }
                )
            }

            LibraryTileTabsRow(
                selectedTab = state.currentTab,
                allCount = state.allBooks.size,
                favoritesCount = favoritesCount,
                historyCount = historyCount,
                collectionsCount = state.collections.size,
                isLandscape = isLandscape,
                onTabSelected = { viewModel.onEvent(LibraryEvent.TabSelected(it)) }
            )

            var swipeOffset by remember { mutableStateOf(0f) }
            val swipeThreshold = with(LocalDensity.current) { 80.dp.toPx() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(state.currentTab) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (swipeOffset < -swipeThreshold) {
                                    val next = (state.currentTab.ordinal + 1).coerceAtMost(LibraryTab.entries.size - 1)
                                    viewModel.onEvent(LibraryEvent.TabSelected(LibraryTab.entries[next]))
                                } else if (swipeOffset > swipeThreshold) {
                                    val prev = (state.currentTab.ordinal - 1).coerceAtLeast(0)
                                    viewModel.onEvent(LibraryEvent.TabSelected(LibraryTab.entries[prev]))
                                }
                                swipeOffset = 0f
                            },
                            onHorizontalDrag = { _, dragAmount -> swipeOffset += dragAmount }
                        )
                    }
            ) {
                AnimatedContent(
                    targetState = ContentKey(state),
                    transitionSpec = {
                        if (initialState.tab == targetState.tab) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val dir = if (targetState.tab.ordinal > initialState.tab.ordinal) 1 else -1
                            (slideInHorizontally(tween(240)) { it * dir } + fadeIn(tween(220)))
                                .togetherWith(slideOutHorizontally(tween(240)) { -it * dir } + fadeOut(tween(180)))
                        }
                    },
                    label = "library_content"
                ) { key ->
                    val isQueryActive = key.searchQuery.isNotBlank()
                    val emptyTitle = when {
                        isQueryActive -> stringResource(R.string.library_search_empty_title)
                        key.tab == LibraryTab.FAVORITES -> stringResource(R.string.library_empty_favorites_title)
                        key.tab == LibraryTab.HISTORY -> stringResource(R.string.library_empty_history_title)
                        else -> stringResource(R.string.library_empty_title)
                    }
                    val emptySubtitle = when {
                        isQueryActive -> stringResource(R.string.library_search_empty_subtitle)
                        key.tab == LibraryTab.FAVORITES -> stringResource(R.string.library_empty_favorites_subtitle)
                        key.tab == LibraryTab.HISTORY -> stringResource(R.string.library_empty_history_subtitle)
                        else -> stringResource(R.string.library_empty_subtitle)
                    }

                    when (key.tab) {
                        LibraryTab.ALL, LibraryTab.FAVORITES, LibraryTab.HISTORY -> BookListContent(
                            groups = state.groupsForTab(key.tab),
                            viewMode = state.viewMode,
                            emptyTitle = emptyTitle,
                            emptySubtitle = emptySubtitle,
                            selectedBookIds = state.selectedBookIds,
                            isSelectionMode = state.isSelectionMode,
                            onBookClick = onBookClick,
                            onToggleFavorite = { id, fmt -> viewModel.onEvent(LibraryEvent.ToggleFavorite(id, fmt)) },
                            onMoveBook = { id, fmt -> viewModel.onEvent(LibraryEvent.MoveBookClicked(id, fmt)) },
                            onDeleteBook = { id, fmt -> viewModel.onEvent(LibraryEvent.DeleteBook(id, fmt)) },
                            onCoverClick = { url -> coverViewerUrl = url },
                            onBookDetails = { book -> selectedBookForDetails = book },
                            onSetReadState = { id, fmt, readState ->
                                viewModel.onEvent(LibraryEvent.SetReadState(id, fmt, readState))
                            },
                            onLongPressBook = { id, fmt -> viewModel.onEvent(LibraryEvent.LongPressBook(id, fmt)) },
                            onToggleSelection = { id, fmt -> viewModel.onEvent(LibraryEvent.ToggleBookSelection(id, fmt)) }
                        )

                        LibraryTab.COLLECTIONS -> CollectionsContent(
                            collections = state.collections,
                            selectedCollectionId = state.selectedCollectionId,
                            books = state.allBooks,
                            groups = state.groupsForCollection(key.collectionId),
                            viewMode = state.viewMode,
                            isSearchActive = isQueryActive,
                            selectedBookIds = state.selectedBookIds,
                            isSelectionMode = state.isSelectionMode,
                            onCollectionClick = { viewModel.onEvent(LibraryEvent.CollectionSelected(it)) },
                            onRenameCollection = { viewModel.onEvent(LibraryEvent.RenameCollectionClicked(it)) },
                            onDeleteCollection = { viewModel.onEvent(LibraryEvent.DeleteCollection(it)) },
                            onBookClick = onBookClick,
                            onToggleFavorite = { id, fmt -> viewModel.onEvent(LibraryEvent.ToggleFavorite(id, fmt)) },
                            onMoveBook = { id, fmt -> viewModel.onEvent(LibraryEvent.MoveBookClicked(id, fmt)) },
                            onDeleteBook = { id, fmt -> viewModel.onEvent(LibraryEvent.DeleteBook(id, fmt)) },
                            onCoverClick = { url -> coverViewerUrl = url },
                            onBookDetails = { book -> selectedBookForDetails = book },
                            onCreateCollection = { viewModel.onEvent(LibraryEvent.CreateCollectionClicked) },
                            onSetReadState = { id, fmt, readState ->
                                viewModel.onEvent(LibraryEvent.SetReadState(id, fmt, readState))
                            },
                            onLongPressBook = { id, fmt -> viewModel.onEvent(LibraryEvent.LongPressBook(id, fmt)) },
                            onToggleSelection = { id, fmt -> viewModel.onEvent(LibraryEvent.ToggleBookSelection(id, fmt)) }
                        )
                    }
                }
            }
        }

        selectedBookForDetails?.let { book ->
            BookDetailsDialog(
                book = book,
                onDismiss = { selectedBookForDetails = null },
                onOpenCover = { url -> coverViewerUrl = url; selectedBookForDetails = null },
                onRead = { onBookClick(book.filePath, book.id, book.format) }
            )
        }
        LibraryDialogsHost(state = state, viewModel = viewModel)
        if (coverViewerUrl != null) {
            CoverViewer(coverUrl = coverViewerUrl!!, onDismiss = { coverViewerUrl = null })
        }
        if (showMenuSheet) {
            LibraryMenuBottomSheet(
                viewMode = state.viewMode,
                sortSpec = state.sortSpec,
                onDismiss = { showMenuSheet = false },
                onChangeViewMode = { viewModel.onEvent(LibraryEvent.ChangeViewMode(it)) },
                onChangeSortField = { viewModel.onEvent(LibraryEvent.ChangeSort(it)) },
                onToggleSortDirection = { viewModel.onEvent(LibraryEvent.ToggleSortDirection) },
                onToggleGroupByStatus = { viewModel.onEvent(LibraryEvent.ToggleGroupByStatus) },
                onCreateCollection = { viewModel.onEvent(LibraryEvent.CreateCollectionClicked) }
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun ImportingOverlay() {
    val foxy = FoxyTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = foxy.cardBackground,
            border = BorderStroke(1.dp, foxy.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(40.dp),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.library_import_book),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
