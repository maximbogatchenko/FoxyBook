package com.foxybook.app.features.details

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.foxybook.app.R
import com.foxybook.app.core.models.BookDetailsUiState
import com.foxybook.app.core.models.Bookmark
import com.foxybook.app.core.models.DownloadStatus
import com.foxybook.app.ui.components.BookCover
import com.foxybook.app.ui.components.CoverViewer
import com.foxybook.app.ui.theme.FoxyTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookDetailsScreen(
    bookId: Int,
    viewModel: BookDetailsViewModel,
    onBackClick: () -> Unit,
    onReadBook: (String, String) -> Unit,
    onGoToSettings: () -> Unit = {},
    onGenreSearch: (String) -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    val foxy = FoxyTheme.colors
    var coverViewerUrl by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when (val uiState = state.uiState) {
            is BookDetailsUiState.Loading -> {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    BookLoadingAnimation()
                    DetailsBackButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 16.dp, top = 10.dp)
                    )
                }
            }

            is BookDetailsUiState.Error -> {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    ErrorView(uiState.message) {
                        viewModel.onEvent(BookDetailsEvent.LoadBook(bookId, null))
                    }
                    DetailsBackButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 16.dp, top = 10.dp)
                    )
                }
            }

            is BookDetailsUiState.Success -> {
                val info = uiState.bookInfo
                var descriptionExpanded by remember(info.id) { mutableStateOf(false) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                ) {
                    // ─── Hero backdrop + centered cover ───
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        foxy.heroGradientStart,
                                        foxy.heroGradientMid,
                                        MaterialTheme.colorScheme.background
                                    )
                                )
                            )
                            .statusBarsPadding()
                            .padding(bottom = 18.dp)
                    ) {
                        if (info.coverUrl.isNotBlank()) {
                            AsyncImage(
                                model = info.coverUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alpha = if (foxy.isDark) 0.22f else 0.16f,
                                modifier = Modifier
                                    .matchParentSize()
                                    .blur(26.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                                                MaterialTheme.colorScheme.background
                                            )
                                        )
                                    )
                            )
                        }

                        DetailsBackButton(
                            onClick = onBackClick,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 16.dp, top = 10.dp)
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, foxy.cardBorder),
                                shadowElevation = 10.dp,
                                modifier = Modifier.clickable(enabled = info.coverUrl.isNotBlank()) {
                                    coverViewerUrl = info.coverUrl
                                }
                            ) {
                                BookCover(
                                    coverUrl = info.coverUrl,
                                    title = info.title,
                                    author = info.author,
                                    contentDescription = info.title,
                                    width = 148.dp,
                                    height = 212.dp
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Text(
                            text = info.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = info.author,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (info.genres.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                info.genres.forEach { genre ->
                                    Surface(
                                        onClick = { onGenreSearch(genre.title) },
                                        shape = RoundedCornerShape(16.dp),
                                        color = foxy.chipBackground,
                                        border = BorderStroke(1.dp, foxy.chipBorder)
                                    ) {
                                        Text(
                                            text = genre.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (info.description.isNotBlank()) {
                            Spacer(Modifier.height(20.dp))
                            SectionTitle(stringResource(R.string.book_details_description))
                            Spacer(Modifier.height(6.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(animationSpec = tween(200))
                            ) {
                                Text(
                                    text = info.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = if (descriptionExpanded) Int.MAX_VALUE else 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (info.description.length > 180) {
                                    TextButton(
                                        onClick = { descriptionExpanded = !descriptionExpanded },
                                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (descriptionExpanded) R.string.book_details_collapse
                                                else R.string.book_details_expand
                                            ),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(20.dp))
                        SectionTitle(stringResource(R.string.book_details_download))
                        Spacer(Modifier.height(10.dp))
                        SingleDownloadButton(
                            state = state,
                            viewModel = viewModel,
                            onReadBook = onReadBook
                        )

                        if (state.bookmarks.isNotEmpty()) {
                            Spacer(Modifier.height(24.dp))
                            SectionTitle(stringResource(R.string.book_details_bookmarks))
                            Spacer(Modifier.height(10.dp))
                            state.bookmarks.forEach { bookmark ->
                                BookmarkItem(
                                    bookmark = bookmark,
                                    onDelete = { viewModel.onEvent(BookDetailsEvent.RemoveBookmark(bookmark)) },
                                    onClick = {
                                        val downloadedFormat = state.downloads.entries.find {
                                            it.value.status == DownloadStatus.DOWNLOADED
                                        }
                                        if (downloadedFormat != null) {
                                            viewModel.onEvent(
                                                BookDetailsEvent.JumpToBookmark(
                                                    bookmark,
                                                    downloadedFormat.key.extension
                                                )
                                            )
                                            onReadBook(
                                                downloadedFormat.value.filePath,
                                                downloadedFormat.key.extension
                                            )
                                        }
                                    }
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                        }

                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }

    if (state.showFolderErrorDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.onEvent(BookDetailsEvent.DismissFolderError) },
            title = { Text(stringResource(R.string.book_details_folder_error_title)) },
            text = { Text(stringResource(R.string.book_details_folder_error_text)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.onEvent(BookDetailsEvent.DismissFolderError)
                    onGoToSettings()
                }) {
                    Text(stringResource(R.string.book_details_go_to_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onEvent(BookDetailsEvent.DismissFolderError) }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (coverViewerUrl != null) {
        CoverViewer(coverUrl = coverViewerUrl!!, onDismiss = { coverViewerUrl = null })
    }
}

@Composable
private fun DetailsBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val foxy = FoxyTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.size(40.dp),
        shape = CircleShape,
        color = foxy.chipBackground.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, foxy.chipBorder)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ErrorView(message: String, onRetry: () -> Unit) {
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
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.book_details_loading_error),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 3
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(stringResource(R.string.retry), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground
    )
}

@Composable
fun BookmarkItem(bookmark: Bookmark, onDelete: () -> Unit, onClick: () -> Unit) {
    val foxy = FoxyTheme.colors
    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()) }

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = foxy.cardBackground,
        border = BorderStroke(1.dp, foxy.cardBorder)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Bookmark,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.bookmark_chapter, bookmark.chapterIndex + 1),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = dateFormat.format(Date(bookmark.createdAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.cd_delete),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = bookmark.shortTextPreview,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
