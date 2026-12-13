package com.foxybook.app.features.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foxybook.app.core.datastore.DataStoreManager
import com.foxybook.app.core.models.BookCache
import com.foxybook.app.core.models.CatalogPresetType
import com.foxybook.app.core.models.DefaultOpdsCatalogs
import com.foxybook.app.core.models.OpdsCatalog
import com.foxybook.app.core.network.OkHttpClientProvider
import com.foxybook.app.data.api.OpdsDiscoveryService
import com.foxybook.app.domain.usecases.GetBookInfoUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OpdsCatalogsUiState(
    val catalogs: List<OpdsCatalog> = emptyList(),
    val activeCatalogId: String? = null,
    val isDialogOpen: Boolean = false,
    val editingCatalog: OpdsCatalog? = null,
    val inputName: String = "",
    val inputUrl: String = "",
    val inputMirrors: String = "",
    val inputUsername: String = "",
    val inputPassword: String = "",
    val showAuthFields: Boolean = false,
    val isValidating: Boolean = false,
    val dialogError: String? = null,
    val pendingDeleteCatalog: OpdsCatalog? = null
) {
    val canRestoreDefaults: Boolean
        get() = DefaultOpdsCatalogs.ALL.any { builtin -> catalogs.none { it.id == builtin.id } }
}

class OpdsCatalogsViewModel(
    private val dataStoreManager: DataStoreManager,
    private val networkProvider: OkHttpClientProvider,
    private val discoveryService: OpdsDiscoveryService,
    private val getBookInfoUseCase: GetBookInfoUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(OpdsCatalogsUiState())
    val state: StateFlow<OpdsCatalogsUiState> = _state.asStateFlow()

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
            dataStoreManager.activeCatalogId.collect { id ->
                _state.update { it.copy(activeCatalogId = id) }
            }
        }
    }

    fun selectActiveCatalog(catalog: OpdsCatalog) {
        viewModelScope.launch {
            BookCache.clear()
            getBookInfoUseCase.clear()
            networkProvider.switchCatalog(catalog)
            dataStoreManager.setActiveCatalog(catalog.id)
        }
    }

    fun openAddDialog() {
        _state.update {
            it.copy(
                isDialogOpen = true,
                editingCatalog = null,
                inputName = "",
                inputUrl = "",
                inputMirrors = "",
                inputUsername = "",
                inputPassword = "",
                showAuthFields = false,
                isValidating = false,
                dialogError = null
            )
        }
    }

    fun openEditDialog(catalog: OpdsCatalog) {
        _state.update {
            it.copy(
                isDialogOpen = true,
                editingCatalog = catalog,
                inputName = catalog.name,
                inputUrl = catalog.url,
                inputMirrors = catalog.mirrors.joinToString(", "),
                inputUsername = catalog.username.orEmpty(),
                inputPassword = catalog.password.orEmpty(),
                showAuthFields = !catalog.username.isNullOrBlank(),
                isValidating = false,
                dialogError = null
            )
        }
    }

    fun closeDialog() {
        _state.update { it.copy(isDialogOpen = false, isValidating = false, dialogError = null) }
    }

    fun onNameChanged(value: String) = _state.update { it.copy(inputName = value, dialogError = null) }
    fun onUrlChanged(value: String) = _state.update { it.copy(inputUrl = value, dialogError = null) }
    fun onMirrorsChanged(value: String) = _state.update { it.copy(inputMirrors = value, dialogError = null) }
    fun onUsernameChanged(value: String) = _state.update { it.copy(inputUsername = value, dialogError = null) }
    fun onPasswordChanged(value: String) = _state.update { it.copy(inputPassword = value, dialogError = null) }
    fun toggleAuthFields() = _state.update { it.copy(showAuthFields = !it.showAuthFields) }

    fun saveCatalog() {
        val current = _state.value
        val rawUrl = current.inputUrl.trim()
        if (rawUrl.isBlank()) {
            _state.update { it.copy(dialogError = "Введите ссылку на OPDS-каталог") }
            return
        }

        val editing = current.editingCatalog
        val cleanUser = current.inputUsername.trim().takeIf { it.isNotEmpty() }
        val cleanPass = current.inputPassword.takeIf { cleanUser != null }
        val parsedMirrors = current.inputMirrors
            .split(',', '\n')
            .map { it.trim().trimEnd('/') }
            .filter { it.isNotBlank() }

        // Если редактируется встроенный пресет (FLIBUSTA_ENGINE / FANTASY_WORLDS) и URL не менялся —
        // сохраняем без сброса presetType и без повторного discovery.
        if (editing != null &&
            editing.presetType != CatalogPresetType.GENERIC_OPDS &&
            editing.url.trimEnd('/') == rawUrl.trimEnd('/')
        ) {
            val updated = editing.copy(
                name = current.inputName.trim().ifBlank { editing.name },
                mirrors = parsedMirrors,
                username = cleanUser,
                password = cleanPass
            )
            viewModelScope.launch {
                BookCache.clear()
                getBookInfoUseCase.clear()
                dataStoreManager.updateCatalog(updated)
                if (current.activeCatalogId == updated.id) {
                    networkProvider.switchCatalog(updated)
                }
                _state.update { it.copy(isDialogOpen = false, isValidating = false, dialogError = null) }
            }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isValidating = true, dialogError = null) }
            when (
                val result = discoveryService.discover(
                    rawUrl = rawUrl,
                    customName = current.inputName.trim().takeIf { it.isNotBlank() },
                    username = cleanUser,
                    password = cleanPass,
                    existingId = editing?.id
                )
            ) {
                is OpdsDiscoveryService.DiscoveryResult.Success -> {
                    val discovered = result.catalog.copy(
                        mirrors = parsedMirrors
                    )
                    BookCache.clear()
                    getBookInfoUseCase.clear()
                    if (editing != null) {
                        dataStoreManager.updateCatalog(discovered)
                        if (current.activeCatalogId == discovered.id) {
                            networkProvider.switchCatalog(discovered)
                        }
                    } else {
                        dataStoreManager.addCatalog(discovered, makeActive = true)
                        networkProvider.switchCatalog(discovered)
                    }
                    _state.update { it.copy(isDialogOpen = false, isValidating = false, dialogError = null) }
                }

                is OpdsDiscoveryService.DiscoveryResult.AuthRequired -> {
                    _state.update {
                        it.copy(
                            isValidating = false,
                            showAuthFields = true,
                            inputUrl = result.resolvedUrl,
                            dialogError = "Каталог требует авторизацию: введите логин и пароль"
                        )
                    }
                }

                is OpdsDiscoveryService.DiscoveryResult.Error -> {
                    _state.update {
                        it.copy(
                            isValidating = false,
                            dialogError = result.message
                        )
                    }
                }
            }
        }
    }

    fun requestDeleteCatalog(catalog: OpdsCatalog) {
        _state.update { it.copy(pendingDeleteCatalog = catalog) }
    }

    fun cancelDeleteCatalog() {
        _state.update { it.copy(pendingDeleteCatalog = null) }
    }

    fun confirmDeleteCatalog() {
        val target = _state.value.pendingDeleteCatalog ?: return
        viewModelScope.launch {
            BookCache.clear()
            getBookInfoUseCase.clear()
            dataStoreManager.deleteCatalog(target.id)
            _state.update { it.copy(pendingDeleteCatalog = null) }
        }
    }

    fun restoreDefaultCatalogs() {
        viewModelScope.launch {
            BookCache.clear()
            getBookInfoUseCase.clear()
            dataStoreManager.restoreDefaultCatalogs()
        }
    }
}
