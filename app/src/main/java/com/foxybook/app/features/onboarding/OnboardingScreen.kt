package com.foxybook.app.features.onboarding

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ChromeReaderMode
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.datastore.DataStoreManager
import com.foxybook.app.core.models.StartScreen
import com.foxybook.app.core.updater.ReleaseNoteKind
import com.foxybook.app.core.updater.ReleaseNoteSection
import com.foxybook.app.core.updater.ReleaseNotes
import com.foxybook.app.core.updater.UpdateChecker
import com.foxybook.app.core.updater.parseReleaseNotesSections
import com.foxybook.app.core.utils.LocaleHelper
import com.foxybook.app.ui.theme.FoxyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private const val TELEGRAM_URL = "https://t.me/foxybook_app"
private val TelegramBlue = Color(0xFF229ED9)
private const val ONBOARDING_PAGE_COUNT = 4

enum class OnboardingLaunchMode {
    NONE,
    FULL_ONBOARDING,
    WHATS_NEW
}

/**
 * Определяет, нужно ли показать экран первого запуска или список изменений после обновления.
 */
fun resolveOnboardingLaunchMode(
    lastSeenVersionCode: Int,
    currentVersionCode: Int,
    hasExistingPreferences: Boolean
): OnboardingLaunchMode {
    if (currentVersionCode <= 0 || lastSeenVersionCode >= currentVersionCode) {
        return OnboardingLaunchMode.NONE
    }
    return if (lastSeenVersionCode <= 0 && !hasExistingPreferences) {
        OnboardingLaunchMode.FULL_ONBOARDING
    } else {
        OnboardingLaunchMode.WHATS_NEW
    }
}

@Composable
fun OnboardingScreen(
    whatsNewOnly: Boolean,
    appVersion: String,
    appVersionCode: Int,
    fromSettings: Boolean,
    dataStoreManager: DataStoreManager,
    updateChecker: UpdateChecker? = null,
    onFinished: (chosenStartRoute: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val foxy = FoxyTheme.colors

    val themeMode by dataStoreManager.themeMode.collectAsState(initial = "system")
    val appLanguage by dataStoreManager.appLanguage.collectAsState(initial = LocaleHelper.currentLanguage)
    val startScreen by dataStoreManager.startScreen.collectAsState(initial = StartScreen.NEW_BOOKS)
    val defaultFormat by dataStoreManager.defaultFormat.collectAsState(initial = "epub")

    var isFinishing by remember { mutableStateOf(false) }

    fun finishFlow() {
        if (isFinishing) return
        isFinishing = true
        scope.launch {
            val chosenRoute = if (fromSettings) {
                startScreen
            } else {
                runCatching { dataStoreManager.markVersionSeen(appVersionCode) }
                runCatching { dataStoreManager.startScreen.first() }.getOrDefault(startScreen)
            }
            onFinished(chosenRoute)
        }
    }

    if (whatsNewOnly) {
        BackHandler(enabled = fromSettings) { finishFlow() }

        WhatsNewGitHubScreen(
            appVersion = appVersion,
            updateChecker = updateChecker,
            onContinue = { finishFlow() },
            onSubscribeClick = { openTelegramChannel(context) },
            onOpenUrl = { url -> openExternalUrl(context, url) }
        )
        return
    }

    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGE_COUNT })

    BackHandler(enabled = pagerState.currentPage > 0 || fromSettings) {
        if (pagerState.currentPage > 0) {
            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
        } else {
            finishFlow()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // ─── Верхняя панель прогресса и кнопка пропуска ───
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = stringResource(
                            R.string.onboarding_step_of,
                            pagerState.currentPage + 1,
                            ONBOARDING_PAGE_COUNT
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    StepIndicatorRow(
                        totalSteps = ONBOARDING_PAGE_COUNT,
                        currentStep = pagerState.currentPage
                    )
                }

                if (pagerState.currentPage < ONBOARDING_PAGE_COUNT - 1) {
                    TextButton(onClick = { finishFlow() }) {
                        Text(
                            text = stringResource(R.string.onboarding_skip),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else if (fromSettings) {
                    TextButton(onClick = { finishFlow() }) {
                        Text(
                            text = stringResource(R.string.cancel),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // ─── Слайды мастера ───
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                when (page) {
                    0 -> OnboardingSlideOne()
                    1 -> OnboardingSlideTwo()
                    2 -> OnboardingSlideThreeQuickSetup(
                        themeMode = themeMode,
                        language = appLanguage,
                        startScreen = startScreen,
                        defaultFormat = defaultFormat,
                        onSelectTheme = { mode ->
                            scope.launch { dataStoreManager.setThemeMode(mode) }
                        },
                        onSelectLanguage = { lang ->
                            if (lang != appLanguage) {
                                scope.launch {
                                    dataStoreManager.setAppLanguage(lang)
                                    LocaleHelper.currentLanguage = lang
                                    LocaleHelper.applyLocale(context, lang)
                                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                        (context as? Activity)?.recreate()
                                    }
                                }
                            }
                        },
                        onSelectStartScreen = { screen ->
                            scope.launch { dataStoreManager.setStartScreen(screen) }
                        },
                        onSelectDefaultFormat = { fmt ->
                            scope.launch { dataStoreManager.setDefaultFormat(fmt) }
                        }
                    )
                    else -> OnboardingSlideFourTelegram(
                        appVersion = appVersion,
                        onSubscribeClick = { openTelegramChannel(context) }
                    )
                }
            }

            // ─── Нижняя панель навигации ───
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (pagerState.currentPage > 0) {
                    Surface(
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = foxy.cardBackground,
                        border = BorderStroke(1.dp, foxy.cardBorder),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_previous),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                val isLastPage = pagerState.currentPage == ONBOARDING_PAGE_COUNT - 1
                Button(
                    onClick = {
                        if (isLastPage) {
                            finishFlow()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (isLastPage) R.string.onboarding_start_reading else R.string.onboarding_next
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (!isLastPage) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepIndicatorRow(
    totalSteps: Int,
    currentStep: Int
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(totalSteps) { index ->
            val isActive = index == currentStep
            val isCompleted = index < currentStep
            val width by animateDpAsState(
                targetValue = if (isActive) 28.dp else 10.dp,
                animationSpec = tween(220),
                label = "stepWidth"
            )
            val color by animateColorAsState(
                targetValue = when {
                    isActive -> MaterialTheme.colorScheme.primary
                    isCompleted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                animationSpec = tween(220),
                label = "stepColor"
            )
            Box(
                modifier = Modifier
                    .height(6.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun WhatsNewGitHubScreen(
    appVersion: String,
    updateChecker: UpdateChecker?,
    onContinue: () -> Unit,
    onSubscribeClick: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val foxy = FoxyTheme.colors
    var reloadKey by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(updateChecker != null) }
    var releaseNotes by remember { mutableStateOf<ReleaseNotes?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(appVersion, reloadKey, updateChecker) {
        if (updateChecker == null) {
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        loadError = null
        try {
            releaseNotes = updateChecker.fetchReleaseNotes(appVersion)
        } catch (e: Exception) {
            loadError = e.localizedMessage
        } finally {
            isLoading = false
        }
    }

    val displayVersion = releaseNotes?.version?.removePrefix("v")?.removePrefix("V") ?: appVersion
    val publishedLabel = remember(releaseNotes?.publishedAt) {
        formatPublishedDate(releaseNotes?.publishedAt.orEmpty())
    }
    val sections = remember(releaseNotes?.body) {
        parseReleaseNotesSections(releaseNotes?.body.orEmpty())
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            WhatsNewHeader(
                appVersion = displayVersion,
                publishedDate = publishedLabel,
                modifier = Modifier.padding(top = 16.dp, bottom = 14.dp)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    isLoading -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = foxy.cardBackground,
                            border = BorderStroke(1.dp, foxy.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.5.dp
                                )
                                Text(
                                    text = stringResource(R.string.whats_new_loading),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    loadError != null -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = foxy.cardBackground,
                            border = BorderStroke(1.dp, foxy.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.errorContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.whats_new_error),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        loadError?.takeIf { it.isNotBlank() }?.let { err ->
                                            Text(
                                                text = err,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = { reloadKey++ },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.whats_new_retry),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    sections.isNotEmpty() -> {
                        sections.forEach { section ->
                            ReleaseNoteSectionCard(section = section)
                        }
                        releaseNotes?.htmlUrl?.takeIf { it.isNotBlank() }?.let { url ->
                            OutlinedButton(
                                onClick = { onOpenUrl(url) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.whats_new_open_github),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    else -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = foxy.cardBackground,
                            border = BorderStroke(1.dp, foxy.cardBorder)
                        ) {
                            Text(
                                text = stringResource(R.string.whats_new_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                }

                TelegramCommunityCard(onSubscribeClick = onSubscribeClick)

                Spacer(Modifier.height(8.dp))
            }

            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp)
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.onboarding_continue),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ReleaseNoteSectionCard(section: ReleaseNoteSection) {
    val foxy = FoxyTheme.colors
    val (icon, tint) = when (section.kind) {
        ReleaseNoteKind.NEW_FEATURES -> Icons.Default.AutoAwesome to MaterialTheme.colorScheme.primary
        ReleaseNoteKind.FIXES -> Icons.Default.BugReport to Color(0xFFE06C50)
        ReleaseNoteKind.IMPROVEMENTS -> Icons.Default.TrendingUp to Color(0xFF3E9C6F)
        ReleaseNoteKind.DESIGN -> Icons.Default.Palette to MaterialTheme.colorScheme.tertiary
        ReleaseNoteKind.GENERAL -> Icons.Default.NewReleases to MaterialTheme.colorScheme.secondary
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = foxy.cardBackground,
        border = BorderStroke(1.dp, foxy.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = section.title?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.whats_new_general_section),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            section.items.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 7.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(tint)
                    )
                    Text(
                        text = item,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun WhatsNewHeader(
    appVersion: String,
    publishedDate: String = "",
    modifier: Modifier = Modifier
) {
    val foxy = FoxyTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, foxy.cardBorder),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(foxy.heroGradientStart, foxy.heroGradientMid, foxy.heroGradientEnd)
                    )
                )
                .padding(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "v$appVersion",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = foxy.chipBackground,
                    border = BorderStroke(1.dp, foxy.chipBorder)
                ) {
                    Text(
                        text = stringResource(R.string.whats_new_source_github),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.whats_new_title, appVersion),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (publishedDate.isNotBlank()) publishedDate else stringResource(R.string.whats_new_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatPublishedDate(iso: String): String {
    if (iso.isBlank()) return ""
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = parser.parse(iso) ?: return@runCatching ""
        SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(date)
    }.getOrDefault("")
}

@Composable
private fun OnboardingSlideOne() {
    SlideContainer(
        icon = Icons.Default.AutoStories,
        title = stringResource(R.string.onboarding_s1_title),
        subtitle = stringResource(R.string.onboarding_s1_subtitle)
    ) {
        FeatureShowcaseCard(
            icon = Icons.Default.RssFeed,
            iconTint = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.onboarding_s1_f1_title),
            description = stringResource(R.string.onboarding_s1_f1_desc)
        )
        FeatureShowcaseCard(
            icon = Icons.Default.Description,
            iconTint = MaterialTheme.colorScheme.tertiary,
            title = stringResource(R.string.onboarding_s1_f2_title),
            description = stringResource(R.string.onboarding_s1_f2_desc)
        )
        FeatureShowcaseCard(
            icon = Icons.Default.Bookmarks,
            iconTint = MaterialTheme.colorScheme.secondary,
            title = stringResource(R.string.onboarding_s1_f3_title),
            description = stringResource(R.string.onboarding_s1_f3_desc)
        )
    }
}

@Composable
private fun OnboardingSlideTwo() {
    SlideContainer(
        icon = Icons.AutoMirrored.Filled.ChromeReaderMode,
        title = stringResource(R.string.onboarding_s2_title),
        subtitle = stringResource(R.string.onboarding_s2_subtitle),
        headerExtra = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    Color(0xFFFFD54F),
                    Color(0xFF81C784),
                    Color(0xFF64B5F6),
                    Color(0xFFF06292),
                    Color(0xFFBA68C8)
                ).forEach { swatch ->
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(swatch)
                    )
                }
            }
        }
    ) {
        FeatureShowcaseCard(
            icon = Icons.Default.Palette,
            iconTint = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.onboarding_s2_f1_title),
            description = stringResource(R.string.onboarding_s2_f1_desc)
        )
        FeatureShowcaseCard(
            icon = Icons.Default.FormatQuote,
            iconTint = MaterialTheme.colorScheme.tertiary,
            title = stringResource(R.string.onboarding_s2_f2_title),
            description = stringResource(R.string.onboarding_s2_f2_desc)
        )
        FeatureShowcaseCard(
            icon = Icons.Default.RecordVoiceOver,
            iconTint = MaterialTheme.colorScheme.secondary,
            title = stringResource(R.string.onboarding_s2_f3_title),
            description = stringResource(R.string.onboarding_s2_f3_desc)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingSlideThreeQuickSetup(
    themeMode: String,
    language: String,
    startScreen: String,
    defaultFormat: String,
    onSelectTheme: (String) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSelectStartScreen: (String) -> Unit,
    onSelectDefaultFormat: (String) -> Unit
) {
    SlideContainer(
        icon = Icons.Default.Tune,
        title = stringResource(R.string.onboarding_s3_title),
        subtitle = stringResource(R.string.onboarding_s3_subtitle)
    ) {
        SetupSectionCard(
            icon = Icons.Default.Palette,
            title = stringResource(R.string.settings_theme)
        ) {
            val themes = listOf(
                Triple("system", stringResource(R.string.settings_theme_system), Icons.Default.Smartphone),
                Triple("light", stringResource(R.string.settings_theme_light), Icons.Default.LightMode),
                Triple("dark", stringResource(R.string.settings_theme_dark), Icons.Default.DarkMode),
                Triple("amoled", stringResource(R.string.settings_theme_amoled), Icons.Default.Contrast)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                themes.forEach { (key, label, icon) ->
                    SelectableOptionChip(
                        selected = themeMode == key,
                        label = label,
                        icon = icon,
                        onClick = { onSelectTheme(key) }
                    )
                }
            }
        }

        SetupSectionCard(
            icon = Icons.Default.Language,
            title = stringResource(R.string.settings_language)
        ) {
            val langs = listOf(
                "ru" to stringResource(R.string.settings_language_ru),
                "uk" to stringResource(R.string.settings_language_uk),
                "en" to stringResource(R.string.settings_language_en)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                langs.forEach { (code, label) ->
                    SelectableOptionChip(
                        selected = language == code,
                        label = label,
                        onClick = { onSelectLanguage(code) }
                    )
                }
            }
        }

        SetupSectionCard(
            icon = Icons.Default.Home,
            title = stringResource(R.string.settings_start_screen)
        ) {
            val screens = listOf(
                StartScreen.NEW_BOOKS to stringResource(R.string.nav_new_books),
                StartScreen.LIBRARY to stringResource(R.string.nav_library),
                StartScreen.SEARCH to stringResource(R.string.nav_search)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                screens.forEach { (route, label) ->
                    SelectableOptionChip(
                        selected = startScreen == route,
                        label = label,
                        onClick = { onSelectStartScreen(route) }
                    )
                }
            }
        }

        SetupSectionCard(
            icon = Icons.Default.Description,
            title = stringResource(R.string.settings_default_format)
        ) {
            val formats = listOf(
                "epub" to "EPUB",
                "fb2" to "FB2",
                "mobi" to "MOBI"
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                formats.forEach { (fmt, label) ->
                    SelectableOptionChip(
                        selected = defaultFormat == fmt,
                        label = label,
                        onClick = { onSelectDefaultFormat(fmt) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingSlideFourTelegram(
    appVersion: String,
    onSubscribeClick: () -> Unit
) {
    val foxy = FoxyTheme.colors
    SlideContainer(
        icon = Icons.Default.AutoAwesome,
        title = stringResource(R.string.onboarding_s4_title),
        subtitle = stringResource(R.string.onboarding_s4_subtitle),
        headerExtra = {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "${stringResource(R.string.app_name)} v$appVersion",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    ) {
        TelegramCommunityCard(onSubscribeClick = onSubscribeClick)

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = foxy.cardBackground,
            border = BorderStroke(1.dp, foxy.cardBorder)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.onboarding_s3_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SlideContainer(
    icon: ImageVector,
    title: String,
    subtitle: String,
    headerExtra: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val foxy = FoxyTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, foxy.cardBorder),
            color = Color.Transparent
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(foxy.heroGradientStart, foxy.heroGradientMid, foxy.heroGradientEnd)
                        )
                    )
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    headerExtra?.invoke()
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        content()

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun FeatureShowcaseCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    description: String
) {
    val foxy = FoxyTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = foxy.cardBackground,
        border = BorderStroke(1.dp, foxy.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SetupSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val foxy = FoxyTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = foxy.cardBackground,
        border = BorderStroke(1.dp, foxy.cardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SelectableOptionChip(
    selected: Boolean,
    label: String,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val foxy = FoxyTheme.colors
    val bgColor = if (selected) foxy.accentSoft else foxy.chipBackground
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else foxy.chipBorder
    val contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun TelegramCommunityCard(
    onSubscribeClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = TelegramBlue.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, TelegramBlue.copy(alpha = 0.38f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(TelegramBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.onboarding_tg_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.onboarding_tg_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = onSubscribeClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TelegramBlue,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.onboarding_tg_btn),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun openTelegramChannel(context: Context) {
    openExternalUrl(context, TELEGRAM_URL)
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
