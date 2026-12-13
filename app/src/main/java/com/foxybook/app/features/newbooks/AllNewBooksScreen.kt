package com.foxybook.app.features.newbooks

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.models.Book
import com.foxybook.app.core.models.CatalogPresetType

@Composable
fun AllNewBooksScreen(
    viewModel: NewBooksViewModel,
    onBackClick: () -> Unit,
    onBookClick: (Book) -> Unit,
    onSearchClick: () -> Unit,
    onOpenCatalogSettings: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val catalogs by viewModel.catalogs.collectAsState()
    val activeCatalog by viewModel.activeCatalog.collectAsState()
    val navStack by viewModel.navStack.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val isGridMode by viewModel.isGridMode.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    var showMenuSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = navStack.isNotEmpty()) {
        viewModel.navigateUpFolder()
    }

    val currentFolderTitle = navStack.lastOrNull()?.title

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Шапка экрана
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 20.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (navStack.isNotEmpty()) {
                        viewModel.navigateUpFolder()
                    } else {
                        onBackClick()
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentFolderTitle ?: stringResource(R.string.new_books_all_books_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = activeCatalog?.name ?: stringResource(R.string.new_books_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            HeaderActionCircleButton(
                onClick = { viewModel.toggleViewMode() },
                contentDescription = if (isGridMode) stringResource(R.string.new_books_list) else stringResource(R.string.new_books_grid),
                icon = if (isGridMode) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView
            )
            Spacer(Modifier.width(8.dp))
            HeaderActionCircleButton(
                onClick = onSearchClick,
                contentDescription = stringResource(R.string.cd_search),
                icon = Icons.Default.Search
            )
            Spacer(Modifier.width(8.dp))
            HeaderActionCircleButton(
                onClick = { showMenuSheet = true },
                contentDescription = stringResource(R.string.cd_filters),
                icon = Icons.Default.Tune
            )
        }

        CatalogSelectorRow(
            catalogs = catalogs,
            activeCatalog = activeCatalog,
            onSelect = { viewModel.switchCatalog(it) },
            compact = true,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
        )

        if (activeCatalog?.presetType == CatalogPresetType.GENERIC_OPDS && folders.isNotEmpty()) {
            val hasBooks = (state as? NewBooksUiState.Success)?.books?.isNotEmpty() == true
            if (hasBooks) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(folders.take(15), key = { it.url }) { folder ->
                        AssistChip(
                            onClick = { viewModel.openFolder(folder) },
                            leadingIcon = {
                                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(folder.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        )
                    }
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            when (val s = state) {
                is NewBooksUiState.Loading -> CatalogStateLoading()
                is NewBooksUiState.Empty -> CatalogStateEmpty()
                is NewBooksUiState.Error -> CatalogStateError(s.message) { viewModel.refresh() }
                is NewBooksUiState.NoCatalogs -> CatalogStateNoCatalogs(onOpenCatalogSettings)
                is NewBooksUiState.Success -> {
                    if (s.books.isEmpty() && s.folders.isNotEmpty()) {
                        OpdsFolderList(
                            folders = s.folders,
                            onFolderClick = { viewModel.openFolder(it) }
                        )
                    } else if (isGridMode) {
                        NewBooksGrid(
                            books = s.books,
                            onBookClick = onBookClick,
                            loadMore = { viewModel.loadMore() },
                            isLoadingMore = isLoadingMore,
                            canLoadMore = { viewModel.canLoadMore() },
                            gridState = gridState,
                            isLandscape = isLandscape
                        )
                    } else {
                        NewBooksList(
                            books = s.books,
                            onBookClick = onBookClick,
                            loadMore = { viewModel.loadMore() },
                            isLoadingMore = isLoadingMore,
                            canLoadMore = { viewModel.canLoadMore() },
                            listState = listState
                        )
                    }
                }
            }
        }
    }

    if (showMenuSheet) {
        CatalogMenuBottomSheet(
            isGridMode = isGridMode,
            folders = folders,
            isInsideFolder = navStack.isNotEmpty(),
            onDismiss = { showMenuSheet = false },
            onSetGridMode = { viewModel.setGridMode(it) },
            onOpenCatalogSettings = onOpenCatalogSettings,
            onRefresh = { viewModel.refresh() },
            onOpenFolder = { viewModel.openFolder(it) },
            onBackToRoot = { viewModel.resetToRootFolder() }
        )
    }
}
