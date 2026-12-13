package com.foxybook.app.features.search

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.models.Author
import com.foxybook.app.core.models.Book
import com.foxybook.app.core.models.PendingSearchQuery
import com.foxybook.app.core.models.SearchTab
import com.foxybook.app.core.models.Series

private val allTabs = listOf(
    SearchTabInfo(SearchTab.ALL, Icons.Default.Search, R.string.search_tab_all),
    SearchTabInfo(SearchTab.BOOKS, Icons.AutoMirrored.Filled.MenuBook, R.string.search_tab_books),
    SearchTabInfo(SearchTab.AUTHORS, Icons.Default.PersonSearch, R.string.search_tab_authors),
    SearchTabInfo(SearchTab.SERIES, Icons.Default.AutoStories, R.string.search_tab_series),
    SearchTabInfo(SearchTab.GENRES, Icons.Default.Style, R.string.search_tab_genres)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onBookClick: (Book) -> Unit,
    onSeriesClick: (String, String, String) -> Unit,
    onAuthorClick: (String, String) -> Unit,
    onOpenCatalogSettings: () -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var showFilterSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val wasAtTop = remember { mutableStateOf(true) }
    val showChrome by remember {
        derivedStateOf {
            val atTop = listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset == 0
            if (atTop) true else wasAtTop.value
        }
    }
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        wasAtTop.value = listState.firstVisibleItemIndex == 0 &&
            listState.firstVisibleItemScrollOffset == 0
    }

    LaunchedEffect(Unit) {
        val pending = PendingSearchQuery.query
        if (pending != null) {
            PendingSearchQuery.query = null
            viewModel.onEvent(SearchEvent.QueryChanged(pending))
        }
    }

    val visibleTabs = remember(state.activeCatalog) {
        val catalog = state.activeCatalog
        if (catalog == null) allTabs
        else allTabs.filter { info ->
            when (info.tab) {
                SearchTab.ALL, SearchTab.BOOKS -> true
                SearchTab.AUTHORS -> catalog.supportsAuthorsSearch
                SearchTab.SERIES -> catalog.supportsSeriesSearch
                SearchTab.GENRES -> catalog.supportsGenresSearch
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        AnimatedVisibility(
            visible = !isLandscape || showChrome || !state.hasQuery,
            enter = expandVertically(tween(200)),
            exit = shrinkVertically(tween(200))
        ) {
            SearchHeader(
                activeCatalog = state.activeCatalog,
                isLandscape = isLandscape,
                onCatalogBadgeClick = { showFilterSheet = true }
            )
        }

        SearchInputRow(
            query = state.query,
            hasActiveFilter = state.selectedTab != SearchTab.ALL,
            isLandscape = isLandscape,
            onQueryChanged = { viewModel.onEvent(SearchEvent.QueryChanged(it)) },
            onSearch = { viewModel.onEvent(SearchEvent.SearchRequested) },
            onOpenFilters = { showFilterSheet = true }
        )

        if (state.hasQuery && !state.searchUnsupported && visibleTabs.size > 1) {
            AnimatedVisibility(
                visible = showChrome || !isLandscape,
                enter = expandVertically(tween(200)),
                exit = shrinkVertically(tween(200))
            ) {
                SearchTabPillsRow(
                    tabs = visibleTabs,
                    selectedTab = state.selectedTab,
                    onTabSelected = { viewModel.onEvent(SearchEvent.TabSelected(it)) }
                )
            }
        }

        val contentModifier = Modifier
            .weight(1f)
            .fillMaxWidth()

        when {
            state.hasNoCatalogs -> Box(contentModifier) {
                NoCatalogsSearchContent(onOpenCatalogSettings = onOpenCatalogSettings)
            }

            !state.hasQuery -> Box(contentModifier) {
                SearchIdleContent(
                    history = state.searchHistory,
                    onHistoryClick = { viewModel.onEvent(SearchEvent.HistorySelected(it)) },
                    onClearHistory = { viewModel.onEvent(SearchEvent.ClearHistory) }
                )
            }

            else -> PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { viewModel.onEvent(SearchEvent.SearchRequested) },
                modifier = contentModifier
            ) {
                when {
                    state.searchUnsupported -> SearchUnsupportedContent(
                        catalogName = state.activeCatalog?.name.orEmpty(),
                        hasMultipleCatalogs = state.catalogs.size > 1,
                        onSwitchCatalogClick = { showFilterSheet = true }
                    )

                    state.isSearching &&
                        state.books.isEmpty() &&
                        state.authors.isEmpty() &&
                        state.series.isEmpty() &&
                        state.genreBooks.isEmpty() -> SearchLoadingContent()

                    state.error != null -> SearchErrorContent(
                        message = state.error!!,
                        onRetry = { viewModel.onEvent(SearchEvent.SearchRequested) }
                    )

                    state.isEmpty -> SearchEmptyContent()

                    else -> SearchContent(
                        state = state,
                        listState = listState,
                        onBookClick = onBookClick,
                        onAuthorClick = onAuthorClick,
                        onSeriesClick = onSeriesClick,
                        onTabClick = { viewModel.onEvent(SearchEvent.TabSelected(it)) },
                        onLoadMore = { viewModel.onEvent(SearchEvent.LoadMore(it)) },
                        canLoadMore = { viewModel.canLoadMore(it) },
                        onOpenFilters = { showFilterSheet = true }
                    )
                }
            }
        }
    }

    if (showFilterSheet) {
        SearchFilterBottomSheet(
            catalogs = state.catalogs,
            activeCatalog = state.activeCatalog,
            visibleTabs = visibleTabs,
            selectedTab = state.selectedTab,
            onDismiss = { showFilterSheet = false },
            onCatalogSelected = { viewModel.onEvent(SearchEvent.CatalogChanged(it)) },
            onTabSelected = { viewModel.onEvent(SearchEvent.TabSelected(it)) },
            onOpenCatalogSettings = onOpenCatalogSettings
        )
    }
}

@Composable
private fun SearchContent(
    state: SearchState,
    listState: LazyListState,
    onBookClick: (Book) -> Unit,
    onAuthorClick: (String, String) -> Unit,
    onSeriesClick: (String, String, String) -> Unit,
    onTabClick: (SearchTab) -> Unit,
    onLoadMore: (SearchTab) -> Unit,
    canLoadMore: (SearchTab) -> Boolean,
    onOpenFilters: () -> Unit
) {
    when (state.selectedTab) {
        SearchTab.ALL -> AllTab(
            state = state,
            listState = listState,
            onBookClick = onBookClick,
            onAuthorClick = onAuthorClick,
            onSeriesClick = onSeriesClick,
            onTabClick = onTabClick,
            onOpenFilters = onOpenFilters
        )

        SearchTab.BOOKS -> SearchTabResultsList(
            items = state.books,
            keyPrefix = "b",
            itemKey = { it.id },
            listState = listState,
            isLoading = state.isSearching,
            isLoadingMore = state.isLoadingMore,
            emptyIcon = Icons.AutoMirrored.Filled.MenuBook,
            emptyMessage = stringResource(R.string.search_no_books),
            onLoadMore = { onLoadMore(SearchTab.BOOKS) },
            canLoadMore = { canLoadMore(SearchTab.BOOKS) },
            onOpenFilters = onOpenFilters
        ) { book ->
            SearchBookCard(book = book, onClick = { onBookClick(book) })
        }

        SearchTab.AUTHORS -> SearchTabResultsList(
            items = state.authors,
            keyPrefix = "a",
            itemKey = { it.authorId },
            listState = listState,
            isLoading = state.isSearchingAuthors,
            isLoadingMore = state.isLoadingMore,
            emptyIcon = Icons.Default.PersonSearch,
            emptyMessage = stringResource(R.string.search_no_authors),
            onLoadMore = { onLoadMore(SearchTab.AUTHORS) },
            canLoadMore = { canLoadMore(SearchTab.AUTHORS) },
            onOpenFilters = onOpenFilters
        ) { author ->
            SearchAuthorCard(
                author = author,
                onClick = { onAuthorClick(author.authorId, author.name) }
            )
        }

        SearchTab.SERIES -> SearchTabResultsList(
            items = state.series,
            keyPrefix = "s",
            itemKey = { it.seriesId },
            listState = listState,
            isLoading = state.isSearchingSeries,
            isLoadingMore = state.isLoadingMore,
            emptyIcon = Icons.Default.AutoStories,
            emptyMessage = stringResource(R.string.search_no_series),
            onLoadMore = { onLoadMore(SearchTab.SERIES) },
            canLoadMore = { canLoadMore(SearchTab.SERIES) },
            onOpenFilters = onOpenFilters
        ) { item ->
            SearchSeriesCard(
                series = item,
                onClick = { onSeriesClick(item.seriesId, item.seriesTitle, item.authorId) }
            )
        }

        SearchTab.GENRES -> SearchTabResultsList(
            items = state.genreBooks,
            keyPrefix = "g",
            itemKey = { it.id },
            listState = listState,
            isLoading = state.isSearchingGenres,
            isLoadingMore = state.isLoadingMore,
            emptyIcon = Icons.Default.Style,
            emptyMessage = stringResource(R.string.search_no_genres),
            onLoadMore = { onLoadMore(SearchTab.GENRES) },
            canLoadMore = { canLoadMore(SearchTab.GENRES) },
            onOpenFilters = onOpenFilters
        ) { book ->
            SearchBookCard(book = book, onClick = { onBookClick(book) })
        }
    }
}

@Composable
private fun AllTab(
    state: SearchState,
    listState: LazyListState,
    onBookClick: (Book) -> Unit,
    onAuthorClick: (String, String) -> Unit,
    onSeriesClick: (String, String, String) -> Unit,
    onTabClick: (SearchTab) -> Unit,
    onOpenFilters: () -> Unit
) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "results_header") {
            SearchResultsHeaderRow(onOpenFilters = onOpenFilters)
        }

        if (state.books.isNotEmpty()) {
            item(key = "books_header") {
                SearchSectionHeader(
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    title = stringResource(R.string.search_section_books),
                    count = state.books.size
                )
            }
            items(state.books.take(5), key = { "ab_${it.id}" }) { book ->
                SearchBookCard(book = book, onClick = { onBookClick(book) })
            }
            if (state.books.size > 5) {
                item(key = "books_all") {
                    SearchViewAllButton(stringResource(R.string.search_all_books)) {
                        onTabClick(SearchTab.BOOKS)
                    }
                }
            }
        }

        if (state.authors.isNotEmpty()) {
            item(key = "authors_header") {
                SearchSectionHeader(
                    icon = Icons.Default.PersonSearch,
                    title = stringResource(R.string.search_section_authors),
                    count = state.authors.size
                )
            }
            items(state.authors.take(5), key = { "aa_${it.authorId}" }) { author ->
                SearchAuthorCard(
                    author = author,
                    onClick = { onAuthorClick(author.authorId, author.name) }
                )
            }
            if (state.authors.size > 5) {
                item(key = "authors_all") {
                    SearchViewAllButton(stringResource(R.string.search_all_authors)) {
                        onTabClick(SearchTab.AUTHORS)
                    }
                }
            }
        } else if (state.isSearchingAuthors) {
            item(key = "authors_loading") {
                SearchSectionLoadingIndicator(text = stringResource(R.string.search_authors))
            }
        }

        if (state.series.isNotEmpty()) {
            item(key = "series_header") {
                SearchSectionHeader(
                    icon = Icons.Default.AutoStories,
                    title = stringResource(R.string.search_section_series),
                    count = state.series.size
                )
            }
            items(state.series.take(5), key = { "as_${it.seriesId}" }) { seriesItem ->
                SearchSeriesCard(
                    series = seriesItem,
                    onClick = {
                        onSeriesClick(seriesItem.seriesId, seriesItem.seriesTitle, seriesItem.authorId)
                    }
                )
            }
            if (state.series.size > 5) {
                item(key = "series_all") {
                    SearchViewAllButton(stringResource(R.string.search_all_series)) {
                        onTabClick(SearchTab.SERIES)
                    }
                }
            }
        } else if (state.isSearchingSeries) {
            item(key = "series_loading") {
                SearchSectionLoadingIndicator(text = stringResource(R.string.search_series))
            }
        }

        if (state.books.isEmpty() && state.genreBooks.isNotEmpty()) {
            item(key = "genres_header") {
                SearchSectionHeader(
                    icon = Icons.Default.Style,
                    title = stringResource(R.string.search_section_genres),
                    count = state.genreBooks.size
                )
            }
            items(state.genreBooks.take(5), key = { "ag_${it.id}" }) { book ->
                SearchBookCard(book = book, onClick = { onBookClick(book) })
            }
            if (state.genreBooks.size > 5) {
                item(key = "genres_all") {
                    SearchViewAllButton(stringResource(R.string.search_all_genres)) {
                        onTabClick(SearchTab.GENRES)
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> SearchTabResultsList(
    items: List<T>,
    keyPrefix: String,
    itemKey: (T) -> Any,
    listState: LazyListState,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    emptyMessage: String,
    onLoadMore: () -> Unit,
    canLoadMore: () -> Boolean,
    onOpenFilters: () -> Unit,
    itemContent: @Composable (T) -> Unit
) {
    if (isLoading && items.isEmpty()) {
        SearchLoadingContent()
    } else if (items.isEmpty()) {
        SearchEmptyTabContent(
            icon = emptyIcon,
            message = emptyMessage
        )
    } else {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "results_header") {
                SearchResultsHeaderRow(onOpenFilters = onOpenFilters)
            }
            items(items, key = { "${keyPrefix}_${itemKey(it)}" }) { item ->
                itemContent(item)
            }
            item(key = "${keyPrefix}_footer") {
                SearchLoadingFooter(
                    isLoading = isLoadingMore,
                    canLoadMore = canLoadMore,
                    onLoadMore = onLoadMore
                )
            }
        }
    }
}
