package com.foxybook.app.features.newbooks

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foxybook.app.R
import com.foxybook.app.core.models.Book
import com.foxybook.app.core.models.CatalogPresetType
import com.foxybook.app.ui.components.BookCover
import com.foxybook.app.ui.theme.FoxyTheme

@Composable
fun NewBooksScreen(
    viewModel: NewBooksViewModel,
    onBookClick: (Book) -> Unit,
    onSearchClick: () -> Unit = {},
    onOpenAllBooks: () -> Unit = {},
    onOpenCatalogSettings: () -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    val catalogs by viewModel.catalogs.collectAsState()
    val activeCatalog by viewModel.activeCatalog.collectAsState()
    val navStack by viewModel.navStack.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val isGridMode by viewModel.isGridMode.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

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
        // ── Верхняя шапка ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (navStack.isNotEmpty()) 8.dp else 20.dp,
                    end = 20.dp,
                    top = if (isLandscape) 8.dp else 14.dp,
                    bottom = if (isLandscape) 4.dp else 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (navStack.isNotEmpty()) {
                IconButton(onClick = { viewModel.navigateUpFolder() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(Modifier.width(2.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentFolderTitle ?: stringResource(R.string.new_books_title),
                    style = if (isLandscape) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (navStack.isNotEmpty()) {
                        activeCatalog?.name ?: stringResource(R.string.new_books_subtitle)
                    } else {
                        stringResource(R.string.new_books_subtitle)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(12.dp))

            HeaderActionCircleButton(
                onClick = onSearchClick,
                contentDescription = stringResource(R.string.cd_search),
                icon = Icons.Default.Search
            )
            Spacer(Modifier.width(10.dp))
            HeaderActionCircleButton(
                onClick = { showMenuSheet = true },
                contentDescription = stringResource(R.string.cd_filters),
                icon = Icons.Default.Tune
            )
        }

        // ── Переключатель OPDS-источников ──
        CatalogSelectorRow(
            catalogs = catalogs,
            activeCatalog = activeCatalog,
            onSelect = { viewModel.switchCatalog(it) },
            compact = isLandscape,
            modifier = Modifier.padding(top = 2.dp, bottom = if (isLandscape) 6.dp else 10.dp)
        )

        // ── Быстрые разделы для пользовательских OPDS ──
        if (activeCatalog?.presetType == CatalogPresetType.GENERIC_OPDS && folders.isNotEmpty()) {
            val hasBooks = (state as? NewBooksUiState.Success)?.books?.isNotEmpty() == true
            if (hasBooks) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(folders.take(15), key = { it.url }) { folder ->
                        AssistChip(
                            onClick = { viewModel.openFolder(folder) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            label = {
                                Text(folder.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        )
                    }
                }
            }
        }

        // ── Контент витрины ──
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
                    } else if (navStack.isNotEmpty()) {
                        // Внутри выбранной папки OPDS показываем её книги напрямую
                        val isLoadingMore by viewModel.isLoadingMore.collectAsState()
                        NewBooksList(
                            books = s.books,
                            onBookClick = onBookClick,
                            loadMore = { viewModel.loadMore() },
                            isLoadingMore = isLoadingMore,
                            canLoadMore = { viewModel.canLoadMore() }
                        )
                    } else {
                        NewBooksShowcase(
                            books = s.books,
                            isLandscape = isLandscape,
                            onBookClick = onBookClick,
                            onOpenAllBooks = onOpenAllBooks,
                            onSearchClick = onSearchClick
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

@Composable
private fun NewBooksShowcase(
    books: List<Book>,
    isLandscape: Boolean,
    onBookClick: (Book) -> Unit,
    onOpenAllBooks: () -> Unit,
    onSearchClick: () -> Unit
) {
    // Отбираем 3–4 лучшие новинки (приоритетно с обложкой) для hero-карусели
    val heroBooks = remember(books) {
        val withCovers = books.filter { it.coverUrl.isNotBlank() }
        val picked = if (withCovers.isNotEmpty()) withCovers.take(4) else books.take(4)
        picked
    }
    val heroIds = remember(heroBooks) { heroBooks.map { it.id }.toSet() }
    val popularBooks = remember(books, heroIds) {
        val remaining = books.filterNot { it.id in heroIds }
        if (remaining.size >= 3) remaining.take(12) else books.take(12)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. Hero-карусель «Хит недели»
        if (heroBooks.isNotEmpty()) {
            item(key = "hero_carousel") {
                HeroBookCarousel(
                    books = heroBooks,
                    isLandscape = isLandscape,
                    onBookClick = onBookClick
                )
            }
        }

        // 2. Горизонтальная секция «Популярное» + ссылка «Все книги ->»
        if (popularBooks.isNotEmpty()) {
            item(key = "popular_section") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.new_books_popular_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onOpenAllBooks)
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.new_books_all_books_btn),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(popularBooks, key = { "pop_${it.id}" }) { book ->
                            PopularBookItemCard(
                                book = book,
                                onClick = { onBookClick(book) }
                            )
                        }
                    }
                }
            }
        }

        // 3. Промо-баннер «Открывайте больше»
        item(key = "discover_banner") {
            DiscoverMoreBanner(
                onClick = onSearchClick,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
    }
}

@Composable
private fun HeroBookCarousel(
    books: List<Book>,
    isLandscape: Boolean,
    onBookClick: (Book) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { books.size })
    val foxy = FoxyTheme.colors

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, foxy.cardBorder),
        color = foxy.cardBackground
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            foxy.heroGradientStart,
                            foxy.heroGradientMid,
                            foxy.heroGradientEnd
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(900f, 450f)
                    )
                )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                ) { pageIndex ->
                    val book = books[pageIndex]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onBookClick(book) }
                            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.new_books_hero_badge),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Spacer(Modifier.height(10.dp))

                            Text(
                                text = book.title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    lineHeight = 25.sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(Modifier.height(4.dp))

                            Text(
                                text = book.author,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (book.genres.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = book.genres.take(2).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(Modifier.height(14.dp))

                            Button(
                                onClick = { onBookClick(book) },
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                                modifier = Modifier.height(38.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.new_books_read_btn),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(Modifier.width(14.dp))

                        Box(
                            modifier = Modifier
                                .shadow(10.dp, RoundedCornerShape(14.dp), clip = false)
                        ) {
                            BookCover(
                                coverUrl = book.coverUrl,
                                title = book.title,
                                author = book.author,
                                contentDescription = book.title,
                                width = if (isLandscape) 96.dp else 108.dp,
                                height = if (isLandscape) 140.dp else 156.dp
                            )
                        }
                    }
                }

                // Индикатор страниц карусели
                if (books.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(books.size) { index ->
                            val isSelected = pagerState.currentPage == index
                            val dotWidth by animateDpAsState(
                                targetValue = if (isSelected) 16.dp else 6.dp,
                                animationSpec = tween(220),
                                label = "hero_dot"
                            )
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .height(6.dp)
                                    .width(dotWidth)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    )
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun PopularBookItemCard(
    book: Book,
    onClick: () -> Unit
) {
    val foxy = FoxyTheme.colors
    val metaLabel = remember(book) {
        book.genres.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: book.formats.firstOrNull()?.takeIf { it.isNotBlank() }?.uppercase()
            ?: book.downloadLinks.keys.firstOrNull()?.takeIf { it.isNotBlank() }?.uppercase()
    }

    Column(
        modifier = Modifier
            .width(114.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = foxy.cardBackground,
            border = BorderStroke(1.dp, foxy.cardBorder)
        ) {
            BookCover(
                coverUrl = book.coverUrl,
                title = book.title,
                author = book.author,
                contentDescription = book.title,
                width = 114.dp,
                height = 162.dp
            )
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = book.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 13.5.sp,
                lineHeight = 18.sp
            ),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(2.dp))

        Text(
            text = book.author,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (!metaLabel.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = metaLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DiscoverMoreBanner(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val foxy = FoxyTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        color = foxy.cardBackground
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(foxy.bannerGradientStart, foxy.bannerGradientEnd)
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(foxy.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.WorkspacePremium,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.new_books_discover_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.new_books_discover_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
