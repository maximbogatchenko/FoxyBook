package com.foxybook.app.features.reader

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.foxybook.app.R
import com.foxybook.app.core.models.ReaderMode
import com.foxybook.app.core.models.ReaderTheme
import com.foxybook.app.features.reader.manager.InitialReaderTarget
import kotlinx.coroutines.launch

private fun applySystemBars(
    controller: WindowInsetsControllerCompat,
    hide: Boolean
) {
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (hide) {
        controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    filePath: String,
    bookId: Int,
    bookFormat: String,
    initialTarget: InitialReaderTarget? = null,
    viewModel: ReaderViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val settings = state.settings

    val resolvedReaderTheme = ReaderTheme.safeValueOf(settings.readerTheme)
    val systemDark = isSystemInDarkTheme()
    val targetColors = resolveReaderColors(resolvedReaderTheme, systemDark)
    val darkTheme = targetColors.isDark

    val animBg by animateColorAsState(targetColors.background, tween(250), label = "readerBg")
    val animText by animateColorAsState(targetColors.text, tween(250), label = "readerText")
    val animSecondary by animateColorAsState(targetColors.textSecondary, tween(250), label = "readerSec")
    val animQuoteBg by animateColorAsState(targetColors.quoteBackground, tween(250), label = "readerQuoteBg")
    val animQuoteBorder by animateColorAsState(targetColors.quoteBorder, tween(250), label = "readerQuoteBorder")
    val animSel by animateColorAsState(targetColors.selectionHighlight, tween(250), label = "readerSel")

    val colors = targetColors.copy(
        background = animBg,
        text = animText,
        textSecondary = animSecondary,
        quoteBackground = animQuoteBg,
        quoteBorder = animQuoteBorder,
        selectionHighlight = animSel
    )

    LaunchedEffect(filePath, initialTarget) {
        Log.d("ReaderScreen", "LaunchedEffect: filePath=$filePath, bookId=$bookId, target=$initialTarget")
        viewModel.onEvent(ReaderEvent.LoadBook(filePath, bookId, bookFormat, initialTarget))
    }

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val textMeasurer = rememberTextMeasurer()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val view = LocalView.current
    val context = LocalContext.current

    // Используем вырез дисплея (displayCutout), который постоянен в рамках текущей ориентации,
    // чтобы переключение полноэкранного режима не меняло размеры страницы и не вызывало перевёрстку.
    val cutoutInsets = WindowInsets.displayCutout
    val statusTopFallbackPx = with(density) { WindowInsets.statusBars.getTop(this) }
    val minTopPx = with(density) { 24.dp.roundToPx() }
    val minBottomPx = with(density) { 28.dp.roundToPx() }

    val rawCutoutTopPx = with(density) { cutoutInsets.getTop(this) }
    val rawCutoutBottomPx = with(density) { cutoutInsets.getBottom(this) }
    val rawCutoutLeftPx = with(density) { cutoutInsets.getLeft(this, layoutDirection) }
    val rawCutoutRightPx = with(density) { cutoutInsets.getRight(this, layoutDirection) }

    val effectiveTopInsetPx = remember(rawCutoutTopPx, minTopPx, statusTopFallbackPx) {
        maxOf(rawCutoutTopPx, minTopPx)
    }
    val effectiveBottomInsetPx = remember(rawCutoutBottomPx, minBottomPx) {
        maxOf(rawCutoutBottomPx, minBottomPx)
    }
    val effectiveStartInsetDp = with(density) { rawCutoutLeftPx.toDp() }
    val effectiveEndInsetDp = with(density) { rawCutoutRightPx.toDp() }
    val effectiveTopInsetDp = with(density) { effectiveTopInsetPx.toDp() }
    val effectiveBottomInsetDp = with(density) { effectiveBottomInsetPx.toDp() }

    DisposableEffect(darkTheme) {
        val w = (context as? Activity)?.window
        if (w != null) {
            val controller = WindowCompat.getInsetsController(w, view)
            val prevStatusLight = controller.isAppearanceLightStatusBars
            val prevNavLight = controller.isAppearanceLightNavigationBars
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            onDispose {
                controller.isAppearanceLightStatusBars = prevStatusLight
                controller.isAppearanceLightNavigationBars = prevNavLight
            }
        } else {
            onDispose {}
        }
    }

    val shouldHideSystemBars = (state.isImmersive || state.isSelectingTtsStartPosition) &&
        !state.showSettings && !state.showChapters && !state.isSearchVisible && !state.showHighlightEditor

    DisposableEffect(shouldHideSystemBars) {
        val window = (context as? Activity)?.window
        if (window == null) {
            onDispose {}
        } else {
            val controller = WindowCompat.getInsetsController(window, view)
            applySystemBars(controller, hide = shouldHideSystemBars)
            onDispose {}
        }
    }

    // Возвращаем системные панели и сбрасываем яркость окна при выходе с экрана чтения.
    DisposableEffect(Unit) {
        onDispose {
            val window = (context as? Activity)?.window ?: return@onDispose
            WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            val lp = window.attributes
            if (lp.screenBrightness >= 0f) {
                lp.screenBrightness = -1f
                window.attributes = lp
            }
        }
    }

    LaunchedEffect(settings.brightness) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        val lp = window.attributes
        lp.screenBrightness = if (settings.brightness < 0f) -1f else settings.brightness
        window.attributes = lp
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, shouldHideSystemBars) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val window = (context as? Activity)?.window ?: return@LifecycleEventObserver
                    val controller = WindowCompat.getInsetsController(window, view)
                    applySystemBars(controller, hide = shouldHideSystemBars)
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    viewModel.savePositionNow()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.savePositionNow()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val hasSelectionUi = state.activeSelection != null || state.activeHighlightForEdit != null

    BackHandler(enabled = hasSelectionUi) {
        viewModel.onEvent(ReaderEvent.ClearTextSelection)
    }

    val copiedStr = stringResource(R.string.reader_sel_copied)
    val copyToClipboard: (String) -> Unit = { txt ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("FoxyBook Quote", txt))
        scope.launch { snackbarHostState.showSnackbar(copiedStr) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenHeightPx = constraints.maxHeight
        val screenWidthPx = constraints.maxWidth
        val marginsPx = with(density) { settings.margins.dp.roundToPx() }
        val availableHeightPx = remember(screenHeightPx, marginsPx, effectiveTopInsetPx, effectiveBottomInsetPx) {
            (screenHeightPx - marginsPx * 2 - effectiveTopInsetPx - effectiveBottomInsetPx).coerceAtLeast(1)
        }
        val availableWidthPx = remember(screenWidthPx, marginsPx, rawCutoutLeftPx, rawCutoutRightPx) {
            (screenWidthPx - marginsPx * 2 - rawCutoutLeftPx - rawCutoutRightPx).coerceAtLeast(1)
        }

        Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) {
                        when {
                            state.isLoading || state.error != null -> Unit
                            hasSelectionUi -> viewModel.onEvent(ReaderEvent.ClearTextSelection)
                            !state.isSelectingTtsStartPosition -> viewModel.onEvent(ReaderEvent.ToggleImmersive)
                        }
                    }
            ) {
                when {
                    state.isLoading -> {
                        val bookTitle = state.book?.title ?: ""
                        val bookAuthor = state.book?.author ?: ""
                        val infiniteTransition = rememberInfiniteTransition(label = "reader_loading")
                        val pulseScale by infiniteTransition.animateFloat(
                            0.9f, 1.1f,
                            infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                            label = "pulse"
                        )
                        val rotation by infiniteTransition.animateFloat(
                            0f, 360f,
                            infiniteRepeatable(tween(2500, easing = LinearEasing), RepeatMode.Restart),
                            label = "rotation"
                        )

                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(130.dp)
                                        .rotate(rotation)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.sweepGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0f)
                                                )
                                            )
                                        )
                                )
                                Surface(
                                    modifier = Modifier.size(100.dp).scale(pulseScale),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                                    tonalElevation = 4.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.MenuBook,
                                            contentDescription = null,
                                            modifier = Modifier.size(48.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            if (bookTitle.isNotBlank()) {
                                Text(
                                    bookTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.text,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (bookAuthor.isNotBlank()) {
                                Text(
                                    bookAuthor,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                )
                                Text(
                                    stringResource(R.string.loading),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }

                    state.error != null -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                state.error ?: stringResource(R.string.reader_error),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = onBackClick) {
                                Text(stringResource(R.string.back))
                            }
                        }
                    }

                    state.book != null -> {
                        val mode = ReaderMode.safeValueOf(settings.readerMode)
                        if (mode == ReaderMode.HORIZONTAL) {
                            PageModeContent(
                                viewModel = viewModel,
                                state = state,
                                settings = settings,
                                colors = colors,
                                contentWidthPx = availableWidthPx,
                                contentHeightPx = availableHeightPx,
                                topInsetDp = effectiveTopInsetDp,
                                bottomInsetDp = effectiveBottomInsetDp,
                                startInsetDp = effectiveStartInsetDp,
                                endInsetDp = effectiveEndInsetDp,
                                textMeasurer = textMeasurer,
                                density = density,
                                onToggleImmersive = { viewModel.onEvent(ReaderEvent.ToggleImmersive) }
                            )
                        } else {
                            ScrollModeContent(
                                viewModel = viewModel,
                                state = state,
                                settings = settings,
                                colors = colors,
                                topInsetDp = effectiveTopInsetDp,
                                bottomInsetDp = effectiveBottomInsetDp,
                                startInsetDp = effectiveStartInsetDp,
                                endInsetDp = effectiveEndInsetDp,
                                onToggleImmersive = { viewModel.onEvent(ReaderEvent.ToggleImmersive) }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !state.isImmersive && !state.isSelectingTtsStartPosition && !hasSelectionUi,
                enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { -it },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { -it },
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TopAppBar(
                        title = {
                            Text(
                                text = state.book?.title ?: stringResource(R.string.reader_title),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.text
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onBackClick) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = colors.text
                                )
                            }
                        },
                        actions = {
                            val bookmarkRemovedStr = stringResource(R.string.reader_bookmark_removed)
                            val bookmarkAddedStr = stringResource(R.string.reader_bookmark_added)
                            val isBookmarked = if (ReaderMode.safeValueOf(settings.readerMode) == ReaderMode.HORIZONTAL) {
                                state.bookmarks.any { it.chapterIndex == state.currentChapter && it.pageIndex == state.pageCurrent }
                            } else {
                                state.bookmarks.any { it.chapterIndex == state.currentChapter && it.scrollPosition == state.scrollY }
                            }

                            IconButton(onClick = {
                                if (isBookmarked) {
                                    val b = if (ReaderMode.safeValueOf(settings.readerMode) == ReaderMode.HORIZONTAL) {
                                        state.bookmarks.find { it.chapterIndex == state.currentChapter && it.pageIndex == state.pageCurrent }
                                    } else {
                                        state.bookmarks.find { it.chapterIndex == state.currentChapter && it.scrollPosition == state.scrollY }
                                    }
                                    if (b != null) {
                                        viewModel.onEvent(ReaderEvent.RemoveBookmark(b))
                                        scope.launch { snackbarHostState.showSnackbar(bookmarkRemovedStr) }
                                    }
                                } else {
                                    val preview = if (ReaderMode.safeValueOf(settings.readerMode) == ReaderMode.HORIZONTAL) {
                                        state.chapterPages[state.currentChapter]?.getOrNull(state.pageCurrent)?.blocks
                                            ?.firstOrNull { it.getTextContent().isNotBlank() }?.getTextContent() ?: ""
                                    } else {
                                        state.chapterBlocks[state.currentChapter]?.getOrNull(state.scrollY)?.getTextContent() ?: ""
                                    }
                                    viewModel.onEvent(ReaderEvent.AddBookmark(preview))
                                    scope.launch { snackbarHostState.showSnackbar(bookmarkAddedStr) }
                                }
                            }) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = stringResource(R.string.cd_bookmark),
                                    tint = if (isBookmarked) MaterialTheme.colorScheme.primary else colors.text
                                )
                            }

                            IconButton(onClick = { viewModel.onEvent(ReaderEvent.ToggleSettings) }) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = stringResource(R.string.cd_settings),
                                    tint = colors.text
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = colors.background.copy(alpha = 0.95f),
                            titleContentColor = colors.text,
                            navigationIconContentColor = colors.text,
                            actionIconContentColor = colors.text
                        ),
                        windowInsets = TopAppBarDefaults.windowInsets
                    )
                    HorizontalDivider(color = colors.text.copy(alpha = 0.08f))
                }
            }

            AnimatedVisibility(
                visible = !state.isImmersive && !state.isSelectingTtsStartPosition && state.book != null && !hasSelectionUi,
                enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it },
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.background.copy(alpha = 0.96f))
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(color = colors.text.copy(alpha = 0.08f))
                    ReaderBottomBar(
                        state = state,
                        viewModel = viewModel,
                        colors = colors,
                        darkTheme = darkTheme
                    )
                }
            }

            // Панель действий для нового выделения текста
            val activeSelection = state.activeSelection
            if (activeSelection != null) {
                val hlAddedStr = stringResource(R.string.reader_hl_added)
                ReaderSelectionToolbar(
                    selection = activeSelection,
                    onSelectColor = { hlColor ->
                        viewModel.onEvent(ReaderEvent.ApplyHighlightColor(hlColor))
                        scope.launch { snackbarHostState.showSnackbar(hlAddedStr) }
                    },
                    onSaveQuote = { viewModel.onEvent(ReaderEvent.OpenQuoteEditorFromSelection) },
                    onCopy = {
                        copyToClipboard(activeSelection.selectedText)
                        viewModel.onEvent(ReaderEvent.ClearTextSelection)
                    },
                    onExpandWordLeft = { viewModel.onEvent(ReaderEvent.ExpandSelectionWordLeft) },
                    onExpandWordRight = { viewModel.onEvent(ReaderEvent.ExpandSelectionWordRight) },
                    onExpandSentence = { viewModel.onEvent(ReaderEvent.ExpandSelectionSentence) },
                    onExpandParagraph = { viewModel.onEvent(ReaderEvent.ExpandSelectionParagraph) },
                    onDismiss = { viewModel.onEvent(ReaderEvent.ClearTextSelection) },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            // Панель действий для уже сохранённого выделения (при нажатии на выделенный фрагмент)
            val editingHighlight = state.activeHighlightForEdit
            if (editingHighlight != null && activeSelection == null) {
                val hlDeletedStr = stringResource(R.string.reader_hl_deleted)
                ReaderHighlightActionToolbar(
                    highlight = editingHighlight,
                    onChangeColor = { hlColor ->
                        viewModel.onEvent(ReaderEvent.ChangeExistingHighlightColor(editingHighlight, hlColor))
                    },
                    onEditNote = { viewModel.onEvent(ReaderEvent.OpenQuoteEditorForHighlight(editingHighlight)) },
                    onCopy = {
                        copyToClipboard(editingHighlight.selectedText)
                        viewModel.onEvent(ReaderEvent.ClearTextSelection)
                    },
                    onDelete = {
                        viewModel.onEvent(ReaderEvent.DeleteHighlight(editingHighlight))
                        scope.launch { snackbarHostState.showSnackbar(hlDeletedStr) }
                    },
                    onDismiss = { viewModel.onEvent(ReaderEvent.ClearTextSelection) },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = if (state.isImmersive || state.isSelectingTtsStartPosition) 0.dp else 100.dp)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.BottomCenter
            ) {
                SnackbarHost(snackbarHostState)
            }

            if (state.isSelectingTtsStartPosition) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                        .statusBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.reader_tts_select_paragraph),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            color = colors.text
                        )
                        TextButton(
                            onClick = { viewModel.onEvent(ReaderEvent.CancelTtsSelection) },
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Text(
                                stringResource(R.string.cd_cancel),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.showHighlightEditor) {
        state.highlightEditor?.let { editor ->
            val quoteSavedStr = stringResource(R.string.reader_hl_quote_saved)
            HighlightEditorDialog(
                selectedText = editor.selectedText,
                initialColor = editor.color,
                initialNote = editor.note,
                initialTag = editor.tag,
                initialIsQuoteBookmark = editor.isQuoteBookmark,
                onDismiss = { viewModel.onEvent(ReaderEvent.DismissHighlightEditor) },
                onSave = { hlColor, note, tag, isQuoteBookmark ->
                    viewModel.onEvent(ReaderEvent.SaveHighlightEditor(hlColor, note, tag, isQuoteBookmark))
                    scope.launch { snackbarHostState.showSnackbar(quoteSavedStr) }
                }
            )
        }
    }

    if (state.showSettings) {
        SettingsSheet(settings, viewModel)
    }
    if (state.showChapters) {
        state.book?.let { loadedBook ->
            BookSheet(
                book = loadedBook,
                bookmarks = state.bookmarks,
                highlights = state.highlights,
                currentChapter = state.currentChapter,
                initialTab = if (state.showBookmarks) 1 else 0,
                chapterTitlesExtracted = state.chapterTitlesExtracted,
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onCopyText = copyToClipboard
            )
        }
    }
    if (state.isSearchVisible) {
        ReaderSearchSheet(
            query = state.searchQuery,
            results = state.searchResults,
            currentIndex = state.searchCurrentIndex,
            isSearching = state.searchIsSearching,
            viewModel = viewModel
        )
    }
}
