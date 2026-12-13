package com.foxybook.app.features.search

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foxybook.app.core.datastore.DataStoreManager
import com.foxybook.app.core.models.Author
import com.foxybook.app.core.models.Book
import com.foxybook.app.core.models.BookCache
import com.foxybook.app.core.models.OpdsCatalog
import com.foxybook.app.core.models.SearchPage
import com.foxybook.app.core.models.SearchTab
import com.foxybook.app.core.models.Series
import com.foxybook.app.core.network.OkHttpClientProvider
import com.foxybook.app.domain.usecases.SearchBooksUseCase
import com.foxybook.app.domain.usecases.SearchByAuthorUseCase
import com.foxybook.app.domain.usecases.SearchByGenreUseCase
import com.foxybook.app.domain.usecases.SearchBySeriesUseCase
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchState(
    val query: String = "",
    val selectedTab: SearchTab = SearchTab.ALL,
    val books: List<Book> = emptyList(),
    val authors: List<Author> = emptyList(),
    val series: List<Series> = emptyList(),
    val genreBooks: List<Book> = emptyList(),
    val isSearching: Boolean = false,
    val isSearchingAuthors: Boolean = false,
    val isSearchingSeries: Boolean = false,
    val isSearchingGenres: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val catalogs: List<OpdsCatalog> = emptyList(),
    val activeCatalog: OpdsCatalog? = null,
    /** История запросов, новые сверху. */
    val searchHistory: List<String> = emptyList()
) {
    val hasQuery: Boolean get() = query.isNotBlank()
    val hasNoCatalogs: Boolean get() = catalogs.isEmpty() && activeCatalog == null
    val searchUnsupported: Boolean get() = activeCatalog != null && !activeCatalog.supportsBookSearch
    val isEmpty: Boolean get() = isSearching.not() && hasQuery && !searchUnsupported && !hasNoCatalogs &&
        books.isEmpty() && authors.isEmpty() && series.isEmpty() && genreBooks.isEmpty() &&
        !isSearchingAuthors && !isSearchingSeries && !isSearchingGenres
}

sealed interface SearchEvent {
    data class QueryChanged(val query: String) : SearchEvent
    data object SearchRequested : SearchEvent
    data class TabSelected(val tab: SearchTab) : SearchEvent
    data class LoadMore(val tab: SearchTab) : SearchEvent
    data class CatalogChanged(val catalog: OpdsCatalog) : SearchEvent

    /** Повторный запрос из истории: подставляем в поле и сразу ищем. */
    data class HistorySelected(val query: String) : SearchEvent
    data object ClearHistory : SearchEvent
}

class SearchViewModel(
    private val searchBooksUseCase: SearchBooksUseCase,
    private val searchByAuthorUseCase: SearchByAuthorUseCase,
    private val searchBySeriesUseCase: SearchBySeriesUseCase,
    private val searchByGenreUseCase: SearchByGenreUseCase,
    private val dataStoreManager: DataStoreManager,
    private val networkProvider: OkHttpClientProvider,
    private val application: Application
) : ViewModel() {

    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    data class SearchCacheEntry(
        val books: List<Book> = emptyList(),
        val authors: List<Author> = emptyList(),
        val series: List<Series> = emptyList(),
        val genreBooks: List<Book> = emptyList(),
        val cachedAt: Long = System.currentTimeMillis()
    )

    private val cacheFile: File get() = File(application.filesDir, "cache/searches.json")

    /** Время сохранения каждого запроса: без него кеш не стареет никогда. */
    private val savedAtFile: File get() = File(application.filesDir, "cache/searches_saved_at.json")

    private val savedAtStore: MutableMap<String, Long> = mutableMapOf<String, Long>().apply {
        runCatching {
            if (savedAtFile.exists()) {
                json.decodeFromString<Map<String, Long>>(savedAtFile.readText())
                    .forEach { (k, v) -> put(k, v) }
            }
        }
    }

    private fun loadSearchCache(query: String, catalogId: String): SearchCacheEntry? {
        val key = "${query.lowercase().trim()}|$catalogId"
        return try {
            if (!cacheFile.exists()) return null
            @Suppress("UNCHECKED_CAST")
            val map = json.decodeFromString<Map<String, SearchCacheEntry>>(cacheFile.readText())
            val entry = map[key] ?: return null
            // Кеш без срока годности отдавал один и тот же ответ на вечные
            // запросы: новые книги в выдаче так и не появлялись.
            if (isExpired(key)) {
                pruneExpired(map)
                return null
            }
            entry
        } catch (e: Exception) {
            null
        }
    }

    private fun isExpired(key: String): Boolean {
        val savedAt = savedAtStore[key] ?: return true
        return System.currentTimeMillis() - savedAt > SEARCH_CACHE_TTL_MS
    }

    private fun pruneExpired(map: Map<String, SearchCacheEntry>) {
        val now = System.currentTimeMillis()
        val kept = map.filterKeys { key ->
            val savedAt = savedAtStore[key]
            savedAt != null && now - savedAt <= SEARCH_CACHE_TTL_MS
        }
        runCatching {
            cacheFile.parentFile?.mkdirs()
            cacheFile.writeText(json.encodeToString(kept))
            savedAtStore.keys.retainAll(kept.keys)
            if (savedAtStore.isEmpty() && savedAtFile.exists()) savedAtFile.delete()
            else savedAtFile.writeText(json.encodeToString(savedAtStore))
        }
    }

    private fun saveSearchCache(query: String, catalogId: String, entry: SearchCacheEntry) {
        val key = "${query.lowercase().trim()}|$catalogId"
        try {
            cacheFile.parentFile?.mkdirs()
            val map = if (cacheFile.exists()) {
                try { json.decodeFromString<MutableMap<String, SearchCacheEntry>>(cacheFile.readText()) }
                catch (_: Exception) { mutableMapOf() }
            } else mutableMapOf()
            map[key] = entry
            cacheFile.writeText(json.encodeToString(map))
            savedAtStore[key] = System.currentTimeMillis()
            savedAtFile.writeText(json.encodeToString(savedAtStore))
        } catch (e: Exception) { /* ignore cache errors */ }
    }

    init {
        viewModelScope.launch {
            dataStoreManager.ensureCatalogsInitialized()
        }
        viewModelScope.launch {
            dataStoreManager.opdsCatalogs.collect { list ->
                _state.update { it.copy(catalogs = list) }
                networkProvider.updateCatalogCredentials(list)
            }
        }
        viewModelScope.launch {
            dataStoreManager.activeCatalog.collect { catalog ->
                if (catalog != _state.value.activeCatalog) {
                    val safeTab = sanitizeTab(_state.value.selectedTab, catalog)
                    _state.update { it.copy(activeCatalog = catalog, selectedTab = safeTab) }
                    networkProvider.switchCatalog(catalog)
                    resetPagination()
                    if (_state.value.query.isNotBlank()) performSearch()
                }
            }
        }
        viewModelScope.launch {
            dataStoreManager.searchHistory.collect { history ->
                _state.update { it.copy(searchHistory = history) }
            }
        }
    }

    private fun sanitizeTab(tab: SearchTab, catalog: OpdsCatalog?): SearchTab {
        if (catalog == null) return SearchTab.ALL
        return when (tab) {
            SearchTab.AUTHORS if !catalog.supportsAuthorsSearch -> SearchTab.ALL
            SearchTab.SERIES if !catalog.supportsSeriesSearch -> SearchTab.ALL
            SearchTab.GENRES if !catalog.supportsGenresSearch -> SearchTab.ALL
            else -> tab
        }
    }

    private var debounceJob: Job? = null
    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null

    // Per-type pagination state
    private var booksNextUrl: String? = null
    private var authorsNextUrl: String? = null
    private var seriesNextUrl: String? = null
    private var genreNextUrl: String? = null
    private var isLoadingBooks = false
    private var isLoadingAuthors = false
    private var isLoadingSeries = false
    private var isLoadingGenres = false
    private var genreExhausted = false  // true, когда все загрузили и отфильтровали

    fun onEvent(event: SearchEvent) {
        when (event) {
            is SearchEvent.QueryChanged -> onQueryChanged(event.query)
            is SearchEvent.SearchRequested -> {
                _state.update { it.copy(isRefreshing = true) }
                performSearch(recordHistory = true)
            }
            is SearchEvent.TabSelected -> _state.update { it.copy(selectedTab = event.tab) }
            is SearchEvent.LoadMore -> loadMore(event.tab)
            is SearchEvent.CatalogChanged -> switchCatalog(event.catalog)
            is SearchEvent.HistorySelected -> {
                _state.update { it.copy(query = event.query) }
                performSearch(recordHistory = true)
            }
            is SearchEvent.ClearHistory -> viewModelScope.launch {
                dataStoreManager.clearSearchHistory()
            }
        }
    }

    private fun switchCatalog(catalog: OpdsCatalog) {
        viewModelScope.launch {
            BookCache.clear()
            val safeTab = sanitizeTab(_state.value.selectedTab, catalog)
            _state.update {
                it.copy(
                    activeCatalog = catalog,
                    selectedTab = safeTab,
                    books = emptyList(),
                    authors = emptyList(),
                    series = emptyList(),
                    genreBooks = emptyList(),
                    isSearching = false,
                    isSearchingAuthors = false,
                    isSearchingSeries = false,
                    isSearchingGenres = false,
                    error = null
                )
            }
            genreNextUrl = null
            genreExhausted = false
            networkProvider.switchCatalog(catalog)
            dataStoreManager.setActiveCatalog(catalog.id)
            resetPagination()
            val q = _state.value.query
            if (q.isNotBlank()) performSearch()
        }
    }

    private fun onQueryChanged(query: String) {
        _state.update { it.copy(query = query, error = null) }
        debounceJob?.cancel()
        if (query.isBlank()) {
            searchJob?.cancel()
            // Сбрасываем результаты, но сохраняем историю и источник —
            // иначе очистка поля стирала бы её, и блок исчезал из UI.
            _state.update {
                SearchState(
                    searchHistory = it.searchHistory,
                    catalogs = it.catalogs,
                    activeCatalog = it.activeCatalog,
                    selectedTab = it.selectedTab
                )
            }
            return
        }
        debounceJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            performSearch()
        }
    }

    /**
     * @param recordHistory записывать запрос в историю. Только для явного
     *   подтверждения поиска (Enter/свайп), иначе в историю попадут все
     *   промежуточные запросы при автопоиске по мере набора.
     */
    private fun performSearch(recordHistory: Boolean = false) {
        val query = _state.value.query.trim()
        if (query.isBlank()) return

        if (recordHistory) {
            viewModelScope.launch { dataStoreManager.addSearchHistoryItem(query) }
        }

        searchJob?.cancel()
        resetPagination()

        searchJob = viewModelScope.launch {
            val catalog = _state.value.activeCatalog
            if (catalog == null) {
                _state.update {
                    it.copy(
                        isSearching = false,
                        isSearchingAuthors = false,
                        isSearchingSeries = false,
                        isSearchingGenres = false,
                        isRefreshing = false
                    )
                }
                return@launch
            }
            if (!catalog.supportsBookSearch) {
                _state.update {
                    it.copy(
                        isSearching = false,
                        isSearchingAuthors = false,
                        isSearchingSeries = false,
                        isSearchingGenres = false,
                        isRefreshing = false,
                        books = emptyList(),
                        authors = emptyList(),
                        series = emptyList(),
                        genreBooks = emptyList()
                    )
                }
                return@launch
            }

            // Try cache first
            val cached = loadSearchCache(query, catalog.id)
            val hasCache = cached != null

            _state.update { it.copy(
                isSearching = !hasCache,
                isSearchingAuthors = !hasCache && catalog.supportsAuthorsSearch,
                isSearchingSeries = !hasCache && catalog.supportsSeriesSearch,
                isSearchingGenres = !hasCache && catalog.supportsGenresSearch,
                error = null,
                books = cached?.books ?: emptyList(),
                authors = cached?.authors ?: emptyList(),
                series = cached?.series ?: emptyList(),
                genreBooks = cached?.genreBooks ?: emptyList()
            ) }

            // Books — fast
            val booksDeferred = async {
                try {
                    val bookPage = searchBooksUseCase(query, limit = SEARCH_PAGE_LIMIT)
                    booksNextUrl = bookPage.nextPageUrl
                    bookPage.items.forEach { BookCache.put(it) }
                    _state.update { it.copy(books = bookPage.items, isSearching = false, isRefreshing = false) }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    _state.update { it.copy(isSearching = false, isRefreshing = false) }
                }
            }

            // Authors — fast (only if catalog supports it)
            val authorsDeferred = async {
                if (!catalog.supportsAuthorsSearch) return@async
                try {
                    val authorPage = searchByAuthorUseCase(query, limit = SEARCH_PAGE_LIMIT)
                    authorsNextUrl = authorPage.nextPageUrl
                    _state.update { it.copy(authors = authorPage.items, isSearchingAuthors = false) }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    _state.update { it.copy(isSearchingAuthors = false) }
                }
            }

            // Series — slow, background (only if catalog supports it)
            val seriesDeferred = async {
                if (!catalog.supportsSeriesSearch) return@async
                try {
                    val seriesPage = searchBySeriesUseCase(query, limit = SEARCH_PAGE_LIMIT)
                    seriesNextUrl = seriesPage.nextPageUrl
                    _state.update { it.copy(series = seriesPage.items, isSearchingSeries = false) }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    _state.update { it.copy(isSearchingSeries = false) }
                }
            }

            // Genres — background (only if catalog supports it)
            val genreDeferred = async {
                if (!catalog.supportsGenresSearch) return@async
                try {
                    val genrePage = searchByGenreUseCase(query, limit = SEARCH_PAGE_LIMIT)
                    genreNextUrl = genrePage.nextPageUrl
                    genrePage.items.forEach { BookCache.put(it) }
                    android.util.Log.d("SearchGenre", "first page: ${genrePage.items.size} items, nextUrl=${genrePage.nextPageUrl}")
                    _state.update { it.copy(genreBooks = genrePage.items, isSearchingGenres = false) }
                } catch (e: Exception) {
                    android.util.Log.e("SearchGenre", "first page error", e)
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    _state.update { it.copy(isSearchingGenres = false) }
                }
            }

            // Wait for books + authors (показываем результаты сразу)
            booksDeferred.await()
            authorsDeferred.await()

            // Дожидаемся серии и жанры перед сохранением кеша,
            // чтобы кеш содержал полные результаты всех типов
            seriesDeferred.await()
            genreDeferred.await()

            // Save to cache on success
            val s = _state.value
            if (s.error == null) {
                val anyResults = s.books.isNotEmpty() || s.authors.isNotEmpty() || s.series.isNotEmpty() || s.genreBooks.isNotEmpty()
                if (anyResults) {
                    saveSearchCache(query, catalog.id, SearchCacheEntry(
                        books = s.books,
                        authors = s.authors,
                        series = s.series,
                        genreBooks = s.genreBooks
                    ))
                }
            }
        }
    }

    private fun loadMore(tab: SearchTab) {
        if (_state.value.isLoadingMore) return
        val url = when (tab) {
            SearchTab.BOOKS -> booksNextUrl
            SearchTab.AUTHORS -> authorsNextUrl
            SearchTab.SERIES -> seriesNextUrl
            SearchTab.GENRES -> genreNextUrl
            SearchTab.ALL -> return
        } ?: return

        // Guard: already loading this type
        if (tab == SearchTab.BOOKS && isLoadingBooks) return
        if (tab == SearchTab.AUTHORS && isLoadingAuthors) return
        if (tab == SearchTab.SERIES && isLoadingSeries) return
        if (tab == SearchTab.GENRES && isLoadingGenres) return

        _state.update { it.copy(isLoadingMore = true) }
        when (tab) {
            SearchTab.BOOKS -> isLoadingBooks = true
            SearchTab.AUTHORS -> isLoadingAuthors = true
            SearchTab.SERIES -> isLoadingSeries = true
            SearchTab.GENRES -> isLoadingGenres = true
            else -> {}
        }

        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            try {
                when (tab) {
                    SearchTab.BOOKS -> {
                        val page = searchBooksUseCase.nextPage(url, limit = SEARCH_PAGE_LIMIT)
                        booksNextUrl = page.nextPageUrl
                        val existingIds = _state.value.books.map { it.id }.toSet()
                        val newItems = page.items.filter { it.id !in existingIds }
                        if (newItems.isNotEmpty()) {
                            _state.update { it.copy(books = it.books + newItems) }
                        } else {
                            booksNextUrl = null
                        }
                    }
                    SearchTab.AUTHORS -> {
                        val page = searchByAuthorUseCase.nextPage(url, limit = SEARCH_PAGE_LIMIT)
                        authorsNextUrl = page.nextPageUrl
                        val existingIds = _state.value.authors.map { it.authorId }.toSet()
                        val newItems = page.items.filter { it.authorId !in existingIds }
                        _state.update { it.copy(authors = it.authors + newItems) }
                    }
                    SearchTab.SERIES -> {
                        val page = searchBySeriesUseCase.nextPage(url, limit = SEARCH_PAGE_LIMIT)
                        seriesNextUrl = page.nextPageUrl
                        val existingIds = _state.value.series.map { it.seriesId }.toSet()
                        val newItems = page.items.filter { it.seriesId !in existingIds }
                        _state.update { it.copy(series = it.series + newItems) }
                    }
                    SearchTab.GENRES -> {
                        var currentUrl: String? = url
                        var skipCount = 0
                        while (currentUrl != null && skipCount < MAX_EMPTY_GENRE_PAGES) {
                            val page = searchByGenreUseCase.nextPage(currentUrl, limit = SEARCH_PAGE_LIMIT)
                            currentUrl = page.nextPageUrl
                            if (page.items.isNotEmpty()) {
                                genreNextUrl = currentUrl
                                _state.update { it.copy(genreBooks = it.genreBooks + page.items) }
                                break
                            }
                            // На странице нет книг нужного жанра — пробуем следующую
                            skipCount++
                        }
                        if (currentUrl == null) {
                            // Все страницы исчерпаны
                            genreExhausted = true
                            genreNextUrl = null
                        } else if (skipCount >= 5) {
                            // Пропустили 5 страниц подряд без совпадений
                            genreNextUrl = currentUrl
                        }
                    }
                    else -> {}
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                _state.update { it.copy(isLoadingMore = false) }
                when (tab) {
                    SearchTab.BOOKS -> isLoadingBooks = false
                    SearchTab.AUTHORS -> isLoadingAuthors = false
                    SearchTab.SERIES -> isLoadingSeries = false
                    SearchTab.GENRES -> isLoadingGenres = false
                    else -> {}
                }
            }
        }
    }

    private fun resetPagination() {
        booksNextUrl = null
        authorsNextUrl = null
        seriesNextUrl = null
        // Не сбрасываем genreNextUrl — жанровый поиск асинхронный и часто отменяется
        // при повторном debounce. Если сбросить, старый nextUrl теряется навсегда.
        isLoadingBooks = false
        isLoadingAuthors = false
        isLoadingSeries = false
        isLoadingGenres = false
        genreExhausted = false
    }

    fun canLoadMore(tab: SearchTab): Boolean = when (tab) {
        SearchTab.BOOKS -> booksNextUrl != null && !isLoadingBooks
        SearchTab.AUTHORS -> authorsNextUrl != null && !isLoadingAuthors
        SearchTab.SERIES -> seriesNextUrl != null && !isLoadingSeries
        SearchTab.GENRES -> (genreNextUrl != null || isLoadingGenres) && !genreExhausted
        SearchTab.ALL -> false
    }

    override fun onCleared() {
        super.onCleared()
        debounceJob?.cancel()
        searchJob?.cancel()
        loadMoreJob?.cancel()
    }

    companion object {
        /**
         * Задержка debounce перед поиском (мс). Запрос на каждый введённый
         * символ перезапускал четыре параллельных поиска, поэтому ждём чуть
         * дольше — на живой сети это незаметно, а лишних запросов заметно
         * меньше.
         */
        const val SEARCH_DEBOUNCE_MS = 350L
        /** Сколько живёт кеш поиска (мс) */
        const val SEARCH_CACHE_TTL_MS = 15L * 60L * 1000L
        /** Количество элементов на страницу поиска */
        const val SEARCH_PAGE_LIMIT = 15
        /** Сколько пустых страниц жанров пропускать перед остановкой */
        const val MAX_EMPTY_GENRE_PAGES = 5
    }
}
