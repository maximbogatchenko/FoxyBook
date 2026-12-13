package com.foxybook.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.foxybook.app.core.models.DefaultOpdsCatalogs
import com.foxybook.app.core.models.OpdsCatalog
import com.foxybook.app.core.models.ReaderSettings
import com.foxybook.app.core.models.LibrarySortSpec
import com.foxybook.app.core.models.SearchHistory
import com.foxybook.app.core.models.StartScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "foxybook_settings")

class DataStoreManager(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    companion object {
        private val READER_SETTINGS_KEY = stringPreferencesKey("reader_settings_v2")
        private val THEME_KEY = stringPreferencesKey("theme_mode")
        private val DEFAULT_FORMAT_KEY = stringPreferencesKey("default_format")
        private val DOWNLOAD_DIR_KEY = stringPreferencesKey("download_directory")
        private val VIEW_MODE_KEY = stringPreferencesKey("library_view_mode")
        private val NEW_BOOKS_VIEW_MODE_KEY = stringPreferencesKey("new_books_view_mode")
        private val BOOK_SOURCE_KEY = stringPreferencesKey("book_source")
        private val OPDS_CATALOGS_KEY = stringPreferencesKey("opds_catalogs_v1")
        private val ACTIVE_CATALOG_ID_KEY = stringPreferencesKey("active_catalog_id_v1")
        private val CATALOGS_INITIALIZED_KEY = booleanPreferencesKey("opds_catalogs_initialized_v1")
        private val LANGUAGE_KEY = stringPreferencesKey("app_language")
        private val START_SCREEN_KEY = stringPreferencesKey("start_screen")
        private val LIB_SORT_KEY = stringPreferencesKey("library_sort_spec")
        private val SEARCH_HISTORY_KEY = stringPreferencesKey("search_history")
        private val LAST_SEEN_VERSION_CODE_KEY = intPreferencesKey("last_seen_version_code")
    }

    // ─── OPDS Catalogs ───

    private fun decodeCatalogs(prefs: Preferences): List<OpdsCatalog> {
        val initialized = prefs[CATALOGS_INITIALIZED_KEY] == true
        val raw = prefs[OPDS_CATALOGS_KEY]
        if (!initialized && raw.isNullOrBlank()) {
            return DefaultOpdsCatalogs.ALL
        }
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<OpdsCatalog>>(raw)
        } catch (_: Exception) {
            if (!initialized) DefaultOpdsCatalogs.ALL else emptyList()
        }
    }

    private fun resolveActiveId(prefs: Preferences, catalogs: List<OpdsCatalog>): String? {
        if (catalogs.isEmpty()) return null
        val savedId = prefs[ACTIVE_CATALOG_ID_KEY]
        if (savedId != null && catalogs.any { it.id == savedId }) return savedId

        // Миграция со старого enum BookSource при первом обновлении
        if (prefs[CATALOGS_INITIALIZED_KEY] != true) {
            val legacyId = when (prefs[BOOK_SOURCE_KEY]) {
                "COOLLIB" -> DefaultOpdsCatalogs.COOLLIB_ID
                "FANTASY_WORLDS" -> DefaultOpdsCatalogs.FANTASY_WORLDS_ID
                else -> DefaultOpdsCatalogs.FLIBUSTA_ID
            }
            if (catalogs.any { it.id == legacyId }) return legacyId
        }
        return catalogs.first().id
    }

    val opdsCatalogs: Flow<List<OpdsCatalog>> = context.dataStore.data.map { prefs ->
        decodeCatalogs(prefs)
    }

    val activeCatalogId: Flow<String?> = context.dataStore.data.map { prefs ->
        val catalogs = decodeCatalogs(prefs)
        resolveActiveId(prefs, catalogs)
    }

    val activeCatalog: Flow<OpdsCatalog?> = combine(opdsCatalogs, activeCatalogId) { list, id ->
        if (list.isEmpty()) null else list.firstOrNull { it.id == id } ?: list.first()
    }

    suspend fun ensureCatalogsInitialized() {
        context.dataStore.edit { prefs ->
            if (prefs[CATALOGS_INITIALIZED_KEY] != true) {
                val initial = decodeCatalogs(prefs)
                prefs[OPDS_CATALOGS_KEY] = json.encodeToString(initial)
                val activeId = resolveActiveId(prefs, initial)
                if (activeId != null) {
                    prefs[ACTIVE_CATALOG_ID_KEY] = activeId
                } else {
                    prefs.remove(ACTIVE_CATALOG_ID_KEY)
                }
                prefs[CATALOGS_INITIALIZED_KEY] = true
            }
        }
    }

    suspend fun setActiveCatalog(catalogId: String) {
        context.dataStore.edit { prefs ->
            val catalogs = decodeCatalogs(prefs)
            if (prefs[CATALOGS_INITIALIZED_KEY] != true) {
                prefs[OPDS_CATALOGS_KEY] = json.encodeToString(catalogs)
                prefs[CATALOGS_INITIALIZED_KEY] = true
            }
            if (catalogs.any { it.id == catalogId }) {
                prefs[ACTIVE_CATALOG_ID_KEY] = catalogId
            }
        }
    }

    suspend fun addCatalog(catalog: OpdsCatalog, makeActive: Boolean = true) {
        context.dataStore.edit { prefs ->
            val current = decodeCatalogs(prefs).toMutableList()
            val existingIdx = current.indexOfFirst { it.id == catalog.id }
            if (existingIdx >= 0) {
                current[existingIdx] = catalog
            } else {
                current.add(catalog)
            }
            prefs[OPDS_CATALOGS_KEY] = json.encodeToString(current)
            prefs[CATALOGS_INITIALIZED_KEY] = true
            if (makeActive || prefs[ACTIVE_CATALOG_ID_KEY] == null) {
                prefs[ACTIVE_CATALOG_ID_KEY] = catalog.id
            }
        }
    }

    suspend fun updateCatalog(catalog: OpdsCatalog) {
        context.dataStore.edit { prefs ->
            val current = decodeCatalogs(prefs).toMutableList()
            val idx = current.indexOfFirst { it.id == catalog.id }
            if (idx >= 0) {
                current[idx] = catalog
                prefs[OPDS_CATALOGS_KEY] = json.encodeToString(current)
                prefs[CATALOGS_INITIALIZED_KEY] = true
            }
        }
    }

    suspend fun deleteCatalog(catalogId: String) {
        context.dataStore.edit { prefs ->
            val current = decodeCatalogs(prefs).filterNot { it.id == catalogId }
            prefs[OPDS_CATALOGS_KEY] = json.encodeToString(current)
            prefs[CATALOGS_INITIALIZED_KEY] = true
            val currentActive = prefs[ACTIVE_CATALOG_ID_KEY]
            if (currentActive == catalogId || current.none { it.id == currentActive }) {
                val nextId = current.firstOrNull()?.id
                if (nextId != null) {
                    prefs[ACTIVE_CATALOG_ID_KEY] = nextId
                } else {
                    prefs.remove(ACTIVE_CATALOG_ID_KEY)
                }
            }
        }
    }

    suspend fun restoreDefaultCatalogs() {
        context.dataStore.edit { prefs ->
            val current = decodeCatalogs(prefs).toMutableList()
            for (builtin in DefaultOpdsCatalogs.ALL) {
                if (current.none { it.id == builtin.id }) {
                    current.add(builtin)
                }
            }
            prefs[OPDS_CATALOGS_KEY] = json.encodeToString(current)
            prefs[CATALOGS_INITIALIZED_KEY] = true
            val activeId = prefs[ACTIVE_CATALOG_ID_KEY]
            if (activeId == null || current.none { it.id == activeId }) {
                current.firstOrNull()?.let { prefs[ACTIVE_CATALOG_ID_KEY] = it.id }
            }
        }
    }

    // ─── Reader Settings ───

    val readerSettings: Flow<ReaderSettings> = context.dataStore.data.map { prefs ->
        prefs[READER_SETTINGS_KEY]?.let {
            try { json.decodeFromString<ReaderSettings>(it) } catch (_: Exception) { ReaderSettings() }
        } ?: ReaderSettings()
    }

    suspend fun saveReaderSettings(settings: ReaderSettings) {
        context.dataStore.edit { prefs ->
            prefs[READER_SETTINGS_KEY] = json.encodeToString(settings)
        }
    }

    // ─── Theme & Format ───

    val themeMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[THEME_KEY] ?: "system"
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { prefs -> prefs[THEME_KEY] = mode }
    }

    val defaultFormat: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[DEFAULT_FORMAT_KEY] ?: "epub"
    }

    suspend fun setDefaultFormat(format: String) {
        context.dataStore.edit { prefs -> prefs[DEFAULT_FORMAT_KEY] = format }
    }

    val downloadDirectory: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[DOWNLOAD_DIR_KEY]
    }

    // ─── Library View Mode ───

    val libraryViewMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[VIEW_MODE_KEY] ?: "LIST"
    }

    suspend fun setLibraryViewMode(mode: String) {
        context.dataStore.edit { prefs -> prefs[VIEW_MODE_KEY] = mode }
    }

    // ─── Library Sort ───

    val librarySortSpec: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[LIB_SORT_KEY] ?: LibrarySortSpec.DEFAULT.encode()
    }

    suspend fun setLibrarySortSpec(spec: LibrarySortSpec) {
        context.dataStore.edit { prefs -> prefs[LIB_SORT_KEY] = spec.encode() }
    }

    // ─── New Books View Mode ───

    val newBooksViewMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[NEW_BOOKS_VIEW_MODE_KEY] ?: "LIST"
    }

    suspend fun setNewBooksViewMode(mode: String) {
        context.dataStore.edit { prefs -> prefs[NEW_BOOKS_VIEW_MODE_KEY] = mode }
    }

    // ─── Search History ───
    //
    // Хранится JSON-массивом, а не множеством строк: порядок важен —
    // первым идёт самый свежий запрос.

    val searchHistory: Flow<List<String>> = context.dataStore.data.map { prefs ->
        decodeHistory(prefs[SEARCH_HISTORY_KEY])
    }

    /**
     * Добавляет запрос в начало истории. Повтор (в т.ч. другого регистра)
     * не дублируется — он просто переносится наверх, как в браузере.
     */
    suspend fun addSearchHistoryItem(query: String) {
        if (query.isBlank()) return
        context.dataStore.edit { prefs ->
            val updated = SearchHistory.add(decodeHistory(prefs[SEARCH_HISTORY_KEY]), query)
            prefs[SEARCH_HISTORY_KEY] = json.encodeToString(updated)
        }
    }

    suspend fun clearSearchHistory() {
        context.dataStore.edit { prefs -> prefs.remove(SEARCH_HISTORY_KEY) }
    }

    private fun decodeHistory(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            SearchHistory.sanitize(json.decodeFromString<List<String>>(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun setDownloadDirectory(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(DOWNLOAD_DIR_KEY)
            } else {
                prefs[DOWNLOAD_DIR_KEY] = uri
            }
        }
    }

    // ─── Language ───

    val appLanguage: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[LANGUAGE_KEY] ?: "ru"
    }

    suspend fun setAppLanguage(lang: String) {
        context.dataStore.edit { prefs -> prefs[LANGUAGE_KEY] = lang }
    }

    // ─── Start Screen ───

    val startScreen: Flow<String> = context.dataStore.data.map { prefs ->
        StartScreen.normalize(prefs[START_SCREEN_KEY])
    }

    suspend fun setStartScreen(route: String) {
        context.dataStore.edit { prefs ->
            prefs[START_SCREEN_KEY] = StartScreen.normalize(route)
        }
    }

    // ─── Onboarding & Version Tracking ───

    val lastSeenVersionCode: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[LAST_SEEN_VERSION_CODE_KEY] ?: 0
    }

    val hasExistingPreferences: Flow<Boolean> = context.dataStore.data.map { prefs ->
        // НЕ учитываем CATALOGS_INITIALIZED_KEY: его автоматически ставит FoxyBookApp.onCreate()
        // при самом первом запуске до открытия MainActivity, из-за чего новая установка
        // ошибочно определялась как обновление.
        prefs.contains(READER_SETTINGS_KEY) ||
            prefs.contains(THEME_KEY) ||
            prefs.contains(LANGUAGE_KEY) ||
            prefs.contains(START_SCREEN_KEY) ||
            prefs.contains(DEFAULT_FORMAT_KEY) ||
            prefs.contains(DOWNLOAD_DIR_KEY)
    }

    suspend fun markVersionSeen(versionCode: Int) {
        context.dataStore.edit { prefs ->
            prefs[LAST_SEEN_VERSION_CODE_KEY] = versionCode
        }
    }
}
