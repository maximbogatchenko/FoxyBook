package com.foxybook.app.features.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.models.OpdsCatalog
import com.foxybook.app.ui.theme.FoxyTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpdsCatalogsScreen(
    viewModel: OpdsCatalogsViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.state.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.opds_manage_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    if (state.canRestoreDefaults) {
                        IconButton(onClick = { viewModel.restoreDefaultCatalogs() }) {
                            Icon(
                                Icons.Default.RestartAlt,
                                contentDescription = stringResource(R.string.opds_restore_defaults)
                            )
                        }
                    }
                },
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.openAddDialog() },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.opds_add_catalog), fontWeight = FontWeight.SemiBold) }
            )
        }
    ) { innerPadding ->
        if (state.catalogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.RssFeed,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.opds_no_catalogs_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.opds_no_catalogs_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = { viewModel.openAddDialog() }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.opds_add_catalog))
                    }
                    if (state.canRestoreDefaults) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = { viewModel.restoreDefaultCatalogs() }) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.opds_restore_defaults))
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        stringResource(R.string.opds_manage_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }

                items(state.catalogs, key = { it.id }) { catalog ->
                    val isActive = catalog.id == state.activeCatalogId
                    OpdsCatalogCard(
                        catalog = catalog,
                        isActive = isActive,
                        onSelect = { viewModel.selectActiveCatalog(catalog) },
                        onEdit = { viewModel.openEditDialog(catalog) },
                        onDelete = { viewModel.requestDeleteCatalog(catalog) }
                    )
                }

                if (state.canRestoreDefaults) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = { viewModel.restoreDefaultCatalogs() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.opds_restore_defaults))
                        }
                    }
                }
            }
        }
    }

    if (state.isDialogOpen) {
        OpdsCatalogEditDialog(
            state = state,
            onDismiss = { viewModel.closeDialog() },
            onNameChanged = { viewModel.onNameChanged(it) },
            onUrlChanged = { viewModel.onUrlChanged(it) },
            onMirrorsChanged = { viewModel.onMirrorsChanged(it) },
            onUsernameChanged = { viewModel.onUsernameChanged(it) },
            onPasswordChanged = { viewModel.onPasswordChanged(it) },
            onToggleAuth = { viewModel.toggleAuthFields() },
            onSave = { viewModel.saveCatalog() }
        )
    }

    state.pendingDeleteCatalog?.let { target ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelDeleteCatalog() },
            title = { Text(stringResource(R.string.opds_delete_title)) },
            text = { Text(stringResource(R.string.opds_delete_confirm, target.name)) },
            confirmButton = {
                Button(onClick = { viewModel.confirmDeleteCatalog() }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelDeleteCatalog() }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpdsCatalogCard(
    catalog: OpdsCatalog,
    isActive: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val foxy = FoxyTheme.colors
    Surface(
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isActive) foxy.accentSoft else foxy.cardBackground,
        border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        else BorderStroke(1.dp, foxy.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isActive) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = catalog.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isActive) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = stringResource(R.string.opds_primary_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (!catalog.username.isNullOrBlank()) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = catalog.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (catalog.supportsBookSearch) {
                        CapabilityBadge(stringResource(R.string.opds_cap_search))
                    }
                    if (catalog.supportsGenresSearch) {
                        CapabilityBadge(stringResource(R.string.opds_cap_genres))
                    }
                    if (catalog.url.startsWith("http://", ignoreCase = true)) {
                        CapabilityBadge("HTTP")
                    }
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = stringResource(R.string.opds_edit_catalog),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(R.string.delete),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun CapabilityBadge(text: String) {
    val foxy = FoxyTheme.colors
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = foxy.chipBackground,
        border = BorderStroke(1.dp, foxy.chipBorder)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun OpdsCatalogEditDialog(
    state: OpdsCatalogsUiState,
    onDismiss: () -> Unit,
    onNameChanged: (String) -> Unit,
    onUrlChanged: (String) -> Unit,
    onMirrorsChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onToggleAuth: () -> Unit,
    onSave: () -> Unit
) {
    val isEditing = state.editingCatalog != null
    AlertDialog(
        onDismissRequest = { if (!state.isValidating) onDismiss() },
        title = {
            Text(
                if (isEditing) stringResource(R.string.opds_edit_catalog)
                else stringResource(R.string.opds_add_catalog)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = state.inputUrl,
                    onValueChange = onUrlChanged,
                    label = { Text(stringResource(R.string.opds_url_label)) },
                    placeholder = { Text("https://example.org/opds") },
                    singleLine = true,
                    enabled = !state.isValidating,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = state.inputName,
                    onValueChange = onNameChanged,
                    label = { Text(stringResource(R.string.opds_name_label)) },
                    placeholder = { Text(stringResource(R.string.opds_name_placeholder)) },
                    singleLine = true,
                    enabled = !state.isValidating,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isEditing) {
                    OutlinedTextField(
                        value = state.inputMirrors,
                        onValueChange = onMirrorsChanged,
                        label = { Text(stringResource(R.string.opds_mirrors_label)) },
                        placeholder = { Text("https://mirror1.org, https://mirror2.org") },
                        singleLine = true,
                        enabled = !state.isValidating,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                TextButton(
                    onClick = onToggleAuth,
                    enabled = !state.isValidating,
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (state.showAuthFields) stringResource(R.string.opds_hide_auth)
                        else stringResource(R.string.opds_show_auth)
                    )
                }

                AnimatedVisibility(visible = state.showAuthFields) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.inputUsername,
                            onValueChange = onUsernameChanged,
                            label = { Text(stringResource(R.string.opds_username_label)) },
                            singleLine = true,
                            enabled = !state.isValidating,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = state.inputPassword,
                            onValueChange = onPasswordChanged,
                            label = { Text(stringResource(R.string.opds_password_label)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            enabled = !state.isValidating,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (state.isValidating) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            stringResource(R.string.opds_validating),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                state.dialogError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
                enabled = !state.isValidating
            ) {
                Text(
                    if (isEditing) stringResource(R.string.collection_save)
                    else stringResource(R.string.opds_check_and_add)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !state.isValidating
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
