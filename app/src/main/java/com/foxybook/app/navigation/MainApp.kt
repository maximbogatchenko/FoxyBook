package com.foxybook.app.navigation

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.foxybook.app.R
import com.foxybook.app.core.datastore.DataStoreManager
import com.foxybook.app.core.utils.ConnectivityObserver
import com.foxybook.app.features.onboarding.OnboardingLaunchMode
import com.foxybook.app.features.onboarding.OnboardingScreen
import com.foxybook.app.features.newbooks.AllNewBooksScreen
import com.foxybook.app.features.newbooks.NewBooksScreen
import com.foxybook.app.features.newbooks.NewBooksViewModel
import com.foxybook.app.features.splash.SplashScreen
import com.foxybook.app.features.details.BookDetailsEvent
import com.foxybook.app.features.details.BookDetailsScreen
import com.foxybook.app.features.details.BookDetailsViewModel
import com.foxybook.app.features.library.LibraryScreen
import com.foxybook.app.features.library.LibraryViewModel
import com.foxybook.app.features.library.QuotesScreen
import com.foxybook.app.features.library.QuotesViewModel
import com.foxybook.app.features.reader.ReaderScreen
import com.foxybook.app.features.reader.ReaderViewModel
import com.foxybook.app.features.reader.manager.InitialReaderTarget
import com.foxybook.app.features.author.AuthorBooksScreen
import com.foxybook.app.features.author.AuthorBooksViewModel
import com.foxybook.app.features.search.SearchScreen
import com.foxybook.app.features.search.SearchViewModel
import com.foxybook.app.features.series.SeriesDetailsScreen
import com.foxybook.app.features.series.SeriesDetailsViewModel
import com.foxybook.app.features.settings.OpdsCatalogsScreen
import com.foxybook.app.features.settings.OpdsCatalogsViewModel
import com.foxybook.app.features.settings.SettingsScreen
import com.foxybook.app.features.settings.SettingsViewModel
import com.foxybook.app.core.models.BookCache
import com.foxybook.app.core.models.BookFormat
import com.foxybook.app.core.updater.UpdateChecker
import com.foxybook.app.features.details.openBookExternally
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.net.URLDecoder

@Composable
fun MainApp(
    startRoute: String = Routes.NEW_BOOKS,
    onboardingLaunchMode: OnboardingLaunchMode = OnboardingLaunchMode.NONE
) {
    val navController = rememberNavController()
    val updateChecker: UpdateChecker = koinInject()
    val connectivityObserver: ConnectivityObserver = koinInject()
    val isOnline by connectivityObserver.isOnline.collectAsState()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var activeRootRoute by rememberSaveable(startRoute) { mutableStateOf(startRoute) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in listOf(Routes.NEW_BOOKS, Routes.ALL_NEW_BOOKS, Routes.SEARCH, Routes.LIBRARY, Routes.SETTINGS)

    if (isLandscape) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (showBottomBar) {
                NavigationRailSide(navController, rootRoute = activeRootRoute)
            }
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = Routes.SPLASH,
                        modifier = Modifier.padding(innerPadding),
                    ) {
                        buildNavGraph(
                            navController = navController,
                            updateChecker = updateChecker,
                            startRoute = activeRootRoute,
                            onboardingLaunchMode = onboardingLaunchMode,
                            onRootRouteUpdated = { activeRootRoute = it }
                        )
                    }
                }
                OfflineBanner(isOnline = isOnline, modifier = Modifier.align(Alignment.TopCenter))
            }
        }
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showBottomBar) {
                    BottomNav(navController, rootRoute = activeRootRoute)
                }
            },
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.SPLASH,
                    modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()),
                ) {
                    buildNavGraph(
                        navController = navController,
                        updateChecker = updateChecker,
                        startRoute = activeRootRoute,
                        onboardingLaunchMode = onboardingLaunchMode,
                        onRootRouteUpdated = { activeRootRoute = it }
                    )
                }
                OfflineBanner(isOnline = isOnline, modifier = Modifier.align(Alignment.TopCenter))
            }
        }
    }
}

@Composable
private fun OfflineBanner(isOnline: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = !isOnline,
        enter = expandVertically(tween(300)),
        exit = shrinkVertically(tween(300)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.errorContainer)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.layout.Row(
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.WifiOff,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 4.dp),
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = stringResource(R.string.offline_banner),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

private fun NavGraphBuilder.buildNavGraph(
    navController: androidx.navigation.NavHostController,
    updateChecker: UpdateChecker,
    startRoute: String,
    onboardingLaunchMode: OnboardingLaunchMode,
    onRootRouteUpdated: (String) -> Unit
) {
    composable(
        route = Routes.SPLASH,
        enterTransition = { fadeIn(tween(300)) },
        exitTransition = { fadeOut(tween(300)) }
    ) {
        SplashScreen(
            updateChecker = updateChecker,
            onLoadingComplete = {
                val destination = when (onboardingLaunchMode) {
                    OnboardingLaunchMode.FULL_ONBOARDING -> Routes.onboarding(whatsNew = false, fromSettings = false)
                    OnboardingLaunchMode.WHATS_NEW -> Routes.onboarding(whatsNew = true, fromSettings = false)
                    OnboardingLaunchMode.NONE -> startRoute
                }
                navController.navigate(destination) {
                    popUpTo(Routes.SPLASH) { inclusive = true }
                }
            }
        )
    }

    composable(
        route = Routes.ONBOARDING,
        arguments = listOf(
            navArgument("whatsNew") {
                type = NavType.BoolType
                defaultValue = false
            },
            navArgument("fromSettings") {
                type = NavType.BoolType
                defaultValue = false
            }
        ),
        enterTransition = { fadeIn(tween(240)) },
        exitTransition = { fadeOut(tween(180)) }
    ) { backStackEntry ->
        val whatsNew = backStackEntry.arguments?.getBoolean("whatsNew") ?: false
        val fromSettings = backStackEntry.arguments?.getBoolean("fromSettings") ?: false
        val dataStoreManager: DataStoreManager = koinInject()
        val context = LocalContext.current
        val versionName = remember(context) {
            try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName?.substringBefore("-") ?: "2.0"
            } catch (_: Exception) {
                "2.0"
            }
        }
        val versionCode = remember(context) {
            try {
                context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
            } catch (_: Exception) {
                1
            }
        }
        OnboardingScreen(
            whatsNewOnly = whatsNew,
            appVersion = versionName,
            appVersionCode = versionCode,
            fromSettings = fromSettings,
            dataStoreManager = dataStoreManager,
            updateChecker = updateChecker,
            onFinished = { chosenStartRoute ->
                if (fromSettings) {
                    navController.popBackStack()
                } else {
                    onRootRouteUpdated(chosenStartRoute)
                    navController.navigate(chosenStartRoute) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                }
            }
        )
    }

    composable(
        route = Routes.NEW_BOOKS,
        enterTransition = { fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(140)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { fadeOut(tween(140)) }
    ) {
        val vm: NewBooksViewModel = koinViewModel()
        NewBooksScreen(
            viewModel = vm,
            onBookClick = { book ->
                BookCache.put(book)
                navController.navigate(Routes.bookDetails(book.id))
            },
            onSearchClick = {
                if (startRoute == Routes.SEARCH) {
                    navController.navigate(Routes.SEARCH) {
                        popUpTo(startRoute) { inclusive = true }
                    }
                } else {
                    navController.navigate(Routes.SEARCH) {
                        popUpTo(startRoute)
                    }
                }
            },
            onOpenAllBooks = {
                navController.navigate(Routes.ALL_NEW_BOOKS)
            },
            onOpenCatalogSettings = {
                navController.navigate(Routes.OPDS_CATALOGS)
            }
        )
    }

    composable(
        route = Routes.ALL_NEW_BOOKS,
        enterTransition = { slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)) },
        exitTransition = { slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(180)) },
        popEnterTransition = { slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeIn(tween(200)) },
        popExitTransition = { slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)) }
    ) { backStackEntry ->
        val parentEntry = androidx.compose.runtime.remember(backStackEntry) {
            runCatching { navController.getBackStackEntry(Routes.NEW_BOOKS) }.getOrNull()
        }
        val vm: NewBooksViewModel = if (parentEntry != null) {
            koinViewModel(viewModelStoreOwner = parentEntry)
        } else {
            koinViewModel()
        }
        AllNewBooksScreen(
            viewModel = vm,
            onBackClick = { navController.popBackStack() },
            onBookClick = { book ->
                BookCache.put(book)
                navController.navigate(Routes.bookDetails(book.id))
            },
            onSearchClick = {
                if (startRoute == Routes.SEARCH) {
                    navController.navigate(Routes.SEARCH) {
                        popUpTo(startRoute) { inclusive = true }
                    }
                } else {
                    navController.navigate(Routes.SEARCH) {
                        popUpTo(startRoute)
                    }
                }
            },
            onOpenCatalogSettings = {
                navController.navigate(Routes.OPDS_CATALOGS)
            }
        )
    }

    composable(
        route = Routes.SEARCH,
        enterTransition = { fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(140)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { fadeOut(tween(140)) }
    ) {
        val vm: SearchViewModel = koinViewModel()
        SearchScreen(
            viewModel = vm,
            onBookClick = { book ->
                BookCache.put(book)
                navController.navigate(Routes.bookDetails(book.id))
            },
            onSeriesClick = { seriesId, seriesTitle, authorId ->
                navController.navigate(Routes.seriesDetails(seriesId, seriesTitle, authorId))
            },
            onAuthorClick = { authorId, authorName ->
                navController.navigate(Routes.authorBooks(authorId, authorName))
            },
            onOpenCatalogSettings = {
                navController.navigate(Routes.OPDS_CATALOGS)
            }
        )
    }

    composable(
        route = Routes.LIBRARY,
        enterTransition = { fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(140)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { fadeOut(tween(140)) }
    ) {
        val vm: LibraryViewModel = koinViewModel()
        val context = LocalContext.current
        LibraryScreen(
            viewModel = vm,
            onBookClick = { filePath, bookId, format ->
                val bookFormat = BookFormat.fromExtension(format)
                if (bookFormat != null && bookFormat.isNativelySupported()) {
                    navController.navigate(Routes.reader(bookId, format, filePath))
                } else {
                    openBookExternally(context, filePath, bookFormat?.mimeType ?: "application/octet-stream")
                }
            },
            onOpenQuotes = {
                navController.navigate(Routes.QUOTES)
            }
        )
    }

    composable(
        route = Routes.QUOTES,
        enterTransition = { slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)) },
        exitTransition = { slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(180)) },
        popEnterTransition = { slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeIn(tween(200)) },
        popExitTransition = { slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)) }
    ) {
        val vm: QuotesViewModel = koinViewModel()
        val context = LocalContext.current
        QuotesScreen(
            viewModel = vm,
            onBackClick = { navController.popBackStack() },
            onOpenInReader = { bookId, format, filePath, ch, off, scroll, page ->
                val bookFormat = BookFormat.fromExtension(format)
                if (bookFormat != null && !bookFormat.isNativelySupported()) {
                    openBookExternally(context, filePath, bookFormat.mimeType)
                } else {
                    navController.navigate(
                        Routes.reader(
                            bookId = bookId,
                            bookFormat = format,
                            filePath = filePath,
                            chapterIndex = ch,
                            textOffset = off,
                            scrollPosition = scroll,
                            pageIndex = page
                        )
                    )
                }
            }
        )
    }

    composable(
        route = Routes.SETTINGS,
        enterTransition = { fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(140)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { fadeOut(tween(140)) }
    ) {
        val vm: SettingsViewModel = koinViewModel()
        SettingsScreen(
            viewModel = vm,
            onOpenOpdsCatalogs = {
                navController.navigate(Routes.OPDS_CATALOGS)
            },
            onOpenOnboarding = { whatsNew ->
                navController.navigate(Routes.onboarding(whatsNew = whatsNew, fromSettings = true))
            }
        )
    }

    composable(
        route = Routes.OPDS_CATALOGS,
        enterTransition = { slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)) },
        exitTransition = { slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(180)) },
        popEnterTransition = { slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeIn(tween(200)) },
        popExitTransition = { slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)) }
    ) {
        val vm: OpdsCatalogsViewModel = koinViewModel()
        OpdsCatalogsScreen(
            viewModel = vm,
            onBackClick = { navController.popBackStack() }
        )
    }

    composable(
        route = Routes.BOOK_DETAILS,
        arguments = listOf(
            navArgument("bookId") { type = NavType.IntType }
        ),
        enterTransition = { slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)) },
        exitTransition = { slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(180)) },
        popEnterTransition = { slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeIn(tween(200)) },
        popExitTransition = { slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)) }
    ) { backStackEntry ->
        val bookId = backStackEntry.arguments?.getInt("bookId")
        if (bookId == null) {
            androidx.compose.material3.Text(stringResource(R.string.book_details_loading_error))
            return@composable
        }
        val initialBook = BookCache.get(bookId)

        val vm: BookDetailsViewModel = koinViewModel()
        val context = LocalContext.current
        LaunchedEffect(bookId) {
            vm.onEvent(BookDetailsEvent.LoadBook(bookId, initialBook))
        }

        BookDetailsScreen(
            bookId = bookId,
            viewModel = vm,
            onBackClick = { navController.popBackStack() },
            onReadBook = { filePath, format ->
                val bookFormat = BookFormat.fromExtension(format)
                if (bookFormat != null && !bookFormat.isNativelySupported()) {
                    openBookExternally(context, filePath, bookFormat.mimeType)
                } else {
                    navController.navigate(Routes.reader(bookId, format, filePath))
                }
            },
            onGoToSettings = { navController.navigate(Routes.SETTINGS) },
            onGenreSearch = { genre ->
                com.foxybook.app.core.models.PendingSearchQuery.query = genre
                navController.navigate(Routes.SEARCH) {
                    popUpTo(Routes.SEARCH) { inclusive = true }
                }
            }
        )
    }

    composable(
        route = Routes.SERIES_DETAILS,
        arguments = listOf(
            navArgument("seriesId") { type = NavType.StringType },
            navArgument("seriesTitle") { type = NavType.StringType },
            navArgument("authorId") { type = NavType.StringType; defaultValue = "" }
        ),
        enterTransition = { slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)) },
        exitTransition = { slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(180)) },
        popEnterTransition = { slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeIn(tween(200)) },
        popExitTransition = { slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)) }
    ) { backStackEntry ->
        val seriesId = backStackEntry.arguments?.getString("seriesId") ?: return@composable
        val rawTitle = backStackEntry.arguments?.getString("seriesTitle") ?: return@composable
        val seriesTitle = try { URLDecoder.decode(rawTitle, "UTF-8") } catch (_: Exception) { rawTitle.replace("+", " ") }
        val authorId = backStackEntry.arguments?.getString("authorId") ?: ""

        val vm: SeriesDetailsViewModel = koinViewModel()
        SeriesDetailsScreen(
            seriesId = seriesId,
            seriesTitle = seriesTitle,
            authorId = authorId,
            viewModel = vm,
            onBackClick = { navController.popBackStack() },
            onBookClick = { book ->
                BookCache.put(book)
                navController.navigate(Routes.bookDetails(book.id))
            }
        )
    }

    composable(
        route = Routes.AUTHOR_BOOKS,
        arguments = listOf(
            navArgument("authorId") { type = NavType.StringType },
            navArgument("authorName") { type = NavType.StringType }
        ),
        enterTransition = { slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)) },
        exitTransition = { slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(180)) },
        popEnterTransition = { slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeIn(tween(200)) },
        popExitTransition = { slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)) }
    ) { backStackEntry ->
        val authorId = backStackEntry.arguments?.getString("authorId") ?: return@composable
        val rawName = backStackEntry.arguments?.getString("authorName") ?: return@composable
        val authorName = try { URLDecoder.decode(rawName, "UTF-8") } catch (_: Exception) { rawName.replace("+", " ") }

        val vm: AuthorBooksViewModel = koinViewModel()
        AuthorBooksScreen(
            authorId = authorId,
            authorName = authorName,
            viewModel = vm,
            onBackClick = { navController.popBackStack() },
            onBookClick = { book ->
                BookCache.put(book)
                navController.navigate(Routes.bookDetails(book.id))
            }
        )
    }

    composable(
        route = Routes.READER,
        arguments = listOf(
            navArgument("bookId") { type = NavType.IntType },
            navArgument("bookFormat") { type = NavType.StringType },
            navArgument("filePath") { type = NavType.StringType },
            navArgument("ch") { type = NavType.IntType; defaultValue = -1 },
            navArgument("off") { type = NavType.IntType; defaultValue = 0 },
            navArgument("scroll") { type = NavType.IntType; defaultValue = 0 },
            navArgument("page") { type = NavType.IntType; defaultValue = 0 }
        ),
        enterTransition = { slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(240)) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(200)) }
    ) { backStackEntry ->
        val bookId = backStackEntry.arguments?.getInt("bookId") ?: return@composable
        val bookFormat = backStackEntry.arguments?.getString("bookFormat") ?: return@composable
        val rawFilePath = backStackEntry.arguments?.getString("filePath") ?: return@composable
        val filePath = try {
            String(android.util.Base64.decode(rawFilePath, android.util.Base64.URL_SAFE), Charsets.UTF_8)
        } catch (_: Exception) { rawFilePath }
        val ch = backStackEntry.arguments?.getInt("ch") ?: -1
        val off = backStackEntry.arguments?.getInt("off") ?: 0
        val scroll = backStackEntry.arguments?.getInt("scroll") ?: 0
        val page = backStackEntry.arguments?.getInt("page") ?: 0
        val initialTarget = if (ch >= 0) InitialReaderTarget(ch, off, scroll, page) else null

        val vm: ReaderViewModel = koinViewModel()
        ReaderScreen(
            filePath = filePath,
            bookId = bookId,
            bookFormat = bookFormat,
            initialTarget = initialTarget,
            viewModel = vm,
            onBackClick = { navController.popBackStack() }
        )
    }
}
