package com.foxybook.app.features.newbooks

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foxybook.app.core.datastore.DataStoreManager
import com.foxybook.app.core.models.Book
import com.foxybook.app.core.models.BookCache
import com.foxybook.app.core.models.OpdsCatalog
import com.foxybook.app.core.models.OpdsNavItem
import com.foxybook.app.core.network.OkHttpClientProvider
import com.foxybook.app.core.utils.ConnectivityObserver
import com.foxybook.app.domain.usecases.GetNewBooksUseCase
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private const val TAG = "NEWBOOKS_VM"

sealed interface NewBooksUiState {
    data object Loading : NewBooksUiState
    data class Success(val books: List<Book>, val folders: List<OpdsNavItem> = emptyList()) : NewBooksUiState
    data class Error(val message: String) : NewBooksUiState
    data object Empty : NewBooksUiState
    data object NoCatalogs : NewBooksUiState
}

class NewBooksViewModel(
    private val getNewBooksUseCase: GetNewBooksUseCase,
    private val networkProvider: OkHttpClientProvider,
    private val dataStoreManager: DataStoreManager,
    private val application: Application,
    private val connectivityObserver: ConnectivityObserver
) : ViewModel() {

    private val _state = MutableStateFlow<NewBooksUiState>(NewBooksUiState.Loading)
    val state: StateFlow<NewBooksUiState> = _state.asStateFlow()

    private val _catalogs = MutableStateFlow<List<OpdsCatalog>>(emptyList())
    val catalogs: StateFlow<List<OpdsCatalog>> = _catalogs.asStateFlow()

    private val _activeCatalog = MutableStateFlow<OpdsCatalog?>(null)
    val activeCatalog: StateFlow<OpdsCatalog?> = _activeCatalog.asStateFlow()

    private val _navStack = MutableStateFlow<List<OpdsNavItem>>(emptyList())
    val navStack: StateFlow<List<OpdsNavItem>> = _navStack.asStateFlow()

    private val _folders = MutableStateFlow<List<OpdsNavItem>>(emptyList())
    val folders: StateFlow<List<OpdsNavItem>> = _folders.asStateFlow()

    private val _isGridMode = MutableStateFlow(false)
    val isGridMode: StateFlow<Boolean> = _isGridMode.asStateFlow()

    private var nextPageUrl: String? = null

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private var pageCount = 0
    private val allBooks = mutableListOf<Book>()

    @Volatile
    private var loadJob: kotlinx.coroutines.Job? = null

    @Volatile
    private var loadMoreJob: kotlinx.coroutines.Job? = null

    companion object {
        private const val FIRST_PAGE_TIMEOUT_MS = 20_000L
        private const val NEXT_PAGE_TIMEOUT_MS = 25_000L
    }

    private val json = Json { ignoreUnknownKeys = true }

    private fun cacheFileFor(catalogId: String): File {
        val safeId = catalogId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(application.filesDir, "cache/new_books_$safeId.json")
    }

    init {
        viewModelScope.launch {
            dataStoreManager.ensureCatalogsInitialized()
        }
        viewModelScope.launch {
            val saved = dataStoreManager.newBooksViewMode.first()
            _isGridMode.value = saved == "GRID"
        }
        viewModelScope.launch {
            dataStoreManager.opdsCatalogs.collect { list ->
                _catalogs.value = list
                networkProvider.updateCatalogCredentials(list)
                if (list.isEmpty()) {
                    loadJob?.cancel()
                    loadMoreJob?.cancel()
                    _activeCatalog.value = null
                    _folders.value = emptyList()
                    _navStack.value = emptyList()
                    _state.value = NewBooksUiState.NoCatalogs
                }
            }
        }
        viewModelScope.launch {
            dataStoreManager.activeCatalog.collect { catalog ->
                if (catalog == null) {
                    _activeCatalog.value = null
                    if (_catalogs.value.isEmpty()) {
                        _state.value = NewBooksUiState.NoCatalogs
                    }
                    return@collect
                }
                val changed = _activeCatalog.value != catalog
                if (changed) {
                    _activeCatalog.value = catalog
                    _navStack.value = emptyList()
                    _folders.value = emptyList()
                    networkProvider.switchCatalog(catalog)
                    showCacheAndLoad(catalog)
                }
            }
        }
    }

    private fun showCacheAndLoad(catalog: OpdsCatalog) {
        val cached = loadCachedBooks(catalog.id)
        if (!cached.isNullOrEmpty()) {
            allBooks.clear()
            allBooks.addAll(cached)
            cached.forEach { BookCache.put(it) }
            _state.value = NewBooksUiState.Success(cached, _folders.value)
        }
        loadNewBooks(force = true)
    }

    private fun loadCachedBooks(catalogId: String): List<Book>? {
        val file = cacheFileFor(catalogId)
        return try {
            if (!file.exists()) return null
            json.decodeFromString<List<Book>>(file.readText())
        } catch (e: Exception) {
            Log.w(TAG, "loadCachedBooks | error", e)
            null
        }
    }

    private fun saveCachedBooks(catalogId: String, books: List<Book>) {
        try {
            val file = cacheFileFor(catalogId)
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(books))
        } catch (e: Exception) {
            Log.w(TAG, "saveCachedBooks | error", e)
        }
    }

    fun toggleViewMode() {
        setGridMode(!_isGridMode.value)
    }

    fun setGridMode(isGrid: Boolean) {
        if (_isGridMode.value == isGrid) return
        _isGridMode.value = isGrid
        viewModelScope.launch {
            dataStoreManager.setNewBooksViewMode(if (isGrid) "GRID" else "LIST")
        }
    }

    fun resetToRootFolder() {
        if (_navStack.value.isEmpty()) return
        _navStack.value = emptyList()
        loadNewBooks(force = true)
    }

    fun switchCatalog(catalog: OpdsCatalog) {
        if (catalog.id == _activeCatalog.value?.id && _navStack.value.isEmpty()) return
        _activeCatalog.value = catalog
        _navStack.value = emptyList()
        _folders.value = emptyList()
        BookCache.clear()
        networkProvider.switchCatalog(catalog)
        viewModelScope.launch {
            dataStoreManager.setActiveCatalog(catalog.id)
        }
        showCacheAndLoad(catalog)
    }

    fun openFolder(folder: OpdsNavItem) {
        _navStack.value = _navStack.value + folder
        loadNewBooks(force = true)
    }

    fun navigateUpFolder(): Boolean {
        val current = _navStack.value
        if (current.isEmpty()) return false
        _navStack.value = current.dropLast(1)
        loadNewBooks(force = true)
        return true
    }

    fun loadNewBooks(force: Boolean = false) {
        val catalog = _activeCatalog.value
        if (catalog == null) {
            _state.value = if (_catalogs.value.isEmpty()) NewBooksUiState.NoCatalogs else NewBooksUiState.Loading
            return
        }
        if (loadJob?.isActive == true && !force) return
        loadJob?.cancel()
        loadMoreJob?.cancel()
        _isLoadingMore.value = false

        val folderUrl = _navStack.value.lastOrNull()?.url
        val isRootFeed = folderUrl == null

        loadJob = viewModelScope.launch {
            val isOnline = connectivityObserver.isOnline.value
            val hasCache = isRootFeed && cacheFileFor(catalog.id).exists() && allBooks.isNotEmpty()

            if (!hasCache && !isOnline) {
                _isRefreshing.value = false
                _state.value = NewBooksUiState.Error("Нет подключения к интернету")
                return@launch
            }

            if (!hasCache) {
                _state.value = NewBooksUiState.Loading
            }
            allBooks.clear()
            nextPageUrl = null
            pageCount = 0
            try {
                val page = withTimeout(FIRST_PAGE_TIMEOUT_MS) {
                    if (folderUrl != null) {
                        getNewBooksUseCase.browseFeed(folderUrl)
                    } else {
                        getNewBooksUseCase.firstPage()
                    }
                }
                allBooks.addAll(page.books)
                pageCount = 1
                nextPageUrl = page.nextPageUrl
                _folders.value = page.navEntries
                val deduped = allBooks.distinctBy { it.id }
                deduped.forEach { BookCache.put(it) }
                Log.d(TAG, "loadNewBooks | ${deduped.size} books, ${page.navEntries.size} folders, next=$nextPageUrl")

                _state.value = if (deduped.isEmpty() && page.navEntries.isEmpty()) {
                    NewBooksUiState.Empty
                } else {
                    NewBooksUiState.Success(deduped, page.navEntries)
                }
                if (isRootFeed && deduped.isNotEmpty()) {
                    saveCachedBooks(catalog.id, deduped)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "loadNewBooks | timeout")
                if (!hasCache) {
                    _state.value = NewBooksUiState.Error("Сервер не отвечает")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "loadNewBooks | error", e)
                if (!hasCache) {
                    _state.value = NewBooksUiState.Error(e.message ?: "Ошибка загрузки")
                }
            } finally {
                if (isActive) _isRefreshing.value = false
            }
        }
    }

    fun loadMore() {
        val url = nextPageUrl ?: return
        if (_isLoadingMore.value) return
        _isLoadingMore.value = true
        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            try {
                val page = withTimeout(NEXT_PAGE_TIMEOUT_MS) { getNewBooksUseCase.nextPage(url) }
                allBooks.addAll(page.books)
                pageCount++
                nextPageUrl = page.nextPageUrl
                val deduped = allBooks.distinctBy { it.id }
                deduped.forEach { BookCache.put(it) }
                _state.value = NewBooksUiState.Success(deduped, _folders.value)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "loadMore | timeout", e)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "loadMore | error", e)
                nextPageUrl = null
            } finally {
                if (isActive) _isLoadingMore.value = false
            }
        }
    }

    fun canLoadMore(): Boolean = nextPageUrl != null && !_isLoadingMore.value

    fun refresh() {
        _isRefreshing.value = true
        loadNewBooks(force = true)
    }
}
