package com.foxybook.app.features.settings

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.ChromeReaderMode
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foxybook.app.R
import com.foxybook.app.core.models.ReaderMode
import com.foxybook.app.core.models.StartScreen
import com.foxybook.app.core.utils.StorageHelper
import com.foxybook.app.ui.theme.FoxyTheme
import kotlin.math.roundToInt

private val TelegramBlue = Color(0xFF229ED9)

private data class SheetOption<T>(
    val value: T,
    val title: String,
    val subtitle: String? = null
)

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenOpdsCatalogs: () -> Unit = {},
    onOpenOnboarding: (whatsNewOnly: Boolean) -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val foxy = FoxyTheme.colors
    var showRestartDialog by remember { mutableStateOf(false) }
    var cacheMessage by remember { mutableStateOf<String?>(null) }

    var showLanguageSheet by remember { mutableStateOf(false) }
    var showFormatSheet by remember { mutableStateOf(false) }
    var showStartScreenSheet by remember { mutableStateOf(false) }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val horizontalPad = if (isLandscape) 24.dp else 18.dp

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            context.contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            viewModel.setDownloadDirectory(it.toString())
        }
    }

    val rs = state.readerSettings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = horizontalPad)
    ) {
        // ─── Заголовок ───
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (isLandscape) 8.dp else 14.dp, bottom = 14.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = if (isLandscape) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.settings_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // ─── Hero-карточка FoxyBook ───
        SettingsHeroCard(
            version = state.currentVersion,
            activeCatalogName = state.activeCatalog?.name ?: stringResource(R.string.opds_none_selected),
            updateState = state.updateState,
            downloadProgress = state.downloadProgress,
            onCheckUpdates = { viewModel.checkForUpdate() },
            onDownloadUpdate = { viewModel.downloadUpdate() },
            onInstallUpdate = { viewModel.installUpdate(context) },
            onDismissUpdate = { viewModel.dismissUpdateResult() },
            onOpenFeatureTour = { onOpenOnboarding(false) }
        )

        Spacer(Modifier.height(14.dp))

        // ─── Карточка: Оформление и язык ───
        SettingsGroupCard(
            icon = Icons.Default.Palette,
            title = stringResource(R.string.settings_appearance)
        ) {
            ThemeSwatchGrid(
                currentTheme = state.themeMode,
                onThemeChange = { viewModel.setThemeMode(it) }
            )

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = foxy.cardBorder)

            val langLabel = when (state.language) {
                "uk" -> stringResource(R.string.settings_language_uk)
                "en" -> stringResource(R.string.settings_language_en)
                else -> stringResource(R.string.settings_language_ru)
            }
            SettingsActionRow(
                icon = Icons.Default.Language,
                title = stringResource(R.string.settings_language),
                value = langLabel,
                onClick = { showLanguageSheet = true }
            )
        }

        Spacer(Modifier.height(14.dp))

        // ─── Карточка: Чтение по умолчанию + Живое превью ───
        SettingsGroupCard(
            icon = Icons.AutoMirrored.Filled.ChromeReaderMode,
            title = stringResource(R.string.settings_reading_section)
        ) {
            // Живое превью страницы
            Text(
                text = stringResource(R.string.settings_live_preview_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = foxy.chipBackground,
                border = BorderStroke(1.dp, foxy.chipBorder)
            ) {
                val previewHPad = (rs.margins * 0.65f).coerceIn(6f, 22f).dp
                Text(
                    text = stringResource(R.string.settings_live_preview_sample),
                    fontSize = (rs.fontSize * 0.85f).coerceIn(11f, 24f).sp,
                    lineHeight = ((rs.fontSize * 0.85f) * rs.lineHeight).coerceIn(14f, 44f).sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = previewHPad, vertical = 12.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            // Размер шрифта
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.reader_settings_font_size),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                ValueBadge(text = "Aa · ${rs.fontSize} sp")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        viewModel.updateReaderSettings {
                            it.copy(fontSize = (it.fontSize - 1).coerceAtLeast(12))
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Slider(
                    value = rs.fontSize.toFloat(),
                    onValueChange = { value ->
                        viewModel.updateReaderSettings { it.copy(fontSize = value.roundToInt().coerceIn(12, 32)) }
                    },
                    valueRange = 12f..32f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = foxy.chipBorder
                    )
                )
                IconButton(
                    onClick = {
                        viewModel.updateReaderSettings {
                            it.copy(fontSize = (it.fontSize + 1).coerceAtMost(32))
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(Modifier.height(4.dp))

            // Межстрочный интервал
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.reader_settings_line_height),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                ValueBadge(text = "${"%.1f".format(rs.lineHeight)}x")
            }
            Slider(
                value = rs.lineHeight,
                onValueChange = { value ->
                    val snapped = (value * 10f).roundToInt() / 10f
                    viewModel.updateReaderSettings { it.copy(lineHeight = snapped.coerceIn(1.2f, 2.4f)) }
                },
                valueRange = 1.2f..2.4f,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = foxy.chipBorder
                )
            )

            Spacer(Modifier.height(4.dp))

            // Поля текста
            Text(
                text = stringResource(R.string.reader_settings_margins),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))
            SegmentedOptionRow(
                options = listOf(
                    8 to stringResource(R.string.reader_settings_margins_narrow),
                    16 to stringResource(R.string.reader_settings_margins_medium),
                    28 to stringResource(R.string.reader_settings_margins_wide)
                ),
                selectedValue = when {
                    rs.margins <= 10 -> 8
                    rs.margins >= 24 -> 28
                    else -> 16
                },
                onSelect = { margin -> viewModel.updateReaderSettings { it.copy(margins = margin) } }
            )

            Spacer(Modifier.height(12.dp))

            // Режим чтения
            Text(
                text = stringResource(R.string.reader_settings_reading_mode),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))
            SegmentedOptionRow(
                options = listOf(
                    ReaderMode.HORIZONTAL.name to stringResource(R.string.reader_settings_mode_pages),
                    ReaderMode.VERTICAL.name to stringResource(R.string.reader_settings_mode_scroll)
                ),
                selectedValue = rs.readerMode,
                onSelect = { mode -> viewModel.updateReaderSettings { it.copy(readerMode = mode) } }
            )

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = foxy.cardBorder)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        viewModel.updateReaderSettings {
                            it.copy(showProgressAsPercentage = !it.showProgressAsPercentage)
                        }
                    }
                    .padding(top = 10.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.reader_settings_progress_percentage),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = rs.showProgressAsPercentage,
                    onCheckedChange = { checked ->
                        viewModel.updateReaderSettings { it.copy(showProgressAsPercentage = checked) }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ─── Карточка: Каталоги, файлы и старт ───
        SettingsGroupCard(
            icon = Icons.Default.FolderOpen,
            title = stringResource(R.string.settings_section_files)
        ) {
            SettingsActionRow(
                icon = Icons.Default.RssFeed,
                title = stringResource(R.string.opds_manage_title),
                subtitle = state.activeCatalog?.name ?: stringResource(R.string.opds_none_selected),
                value = if (state.catalogsCount > 0) "${state.catalogsCount}" else null,
                onClick = onOpenOpdsCatalogs
            )
            HorizontalDivider(color = foxy.cardBorder)

            val startLabel = when (state.startScreen) {
                StartScreen.LIBRARY -> stringResource(R.string.nav_library)
                StartScreen.SEARCH -> stringResource(R.string.nav_search)
                else -> stringResource(R.string.nav_new_books)
            }
            SettingsActionRow(
                icon = Icons.Default.Home,
                title = stringResource(R.string.settings_start_screen),
                value = startLabel,
                onClick = { showStartScreenSheet = true }
            )
            HorizontalDivider(color = foxy.cardBorder)

            SettingsActionRow(
                icon = Icons.Default.Description,
                title = stringResource(R.string.settings_default_format),
                value = state.defaultFormat.uppercase(),
                onClick = { showFormatSheet = true }
            )
            HorizontalDivider(color = foxy.cardBorder)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { launcher.launch(null) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_download_folder),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = StorageHelper.getReadablePath(state.downloadDirectory),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.downloadDirectory != null) {
                    IconButton(
                        onClick = { viewModel.setDownloadDirectory(null) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = stringResource(R.string.cd_reset),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            HorizontalDivider(color = foxy.cardBorder)

            SettingsActionRow(
                icon = Icons.Default.DeleteOutline,
                iconTint = MaterialTheme.colorScheme.error,
                title = stringResource(R.string.settings_cache_clear),
                subtitle = cacheMessage ?: stringResource(R.string.settings_cache_desc),
                subtitleColor = if (cacheMessage != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { viewModel.clearCaches { msg -> cacheMessage = msg } }
            )
        }

        Spacer(Modifier.height(14.dp))

        // ─── Карточка: Сообщество и о приложении ───
        SettingsGroupCard(
            icon = Icons.Default.Info,
            title = stringResource(R.string.settings_section_community)
        ) {
            // Заметная карточка Telegram
            Surface(
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/foxybook_app"))
                    )
                },
                shape = RoundedCornerShape(14.dp),
                color = TelegramBlue.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, TelegramBlue.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(TelegramBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_author_telegram),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_telegram_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = TelegramBlue
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            SettingsActionRow(
                icon = Icons.Default.NewReleases,
                title = stringResource(R.string.settings_whats_new),
                subtitle = stringResource(R.string.whats_new_subtitle),
                onClick = { onOpenOnboarding(true) }
            )
            HorizontalDivider(color = foxy.cardBorder)

            SettingsActionRow(
                icon = Icons.Default.Email,
                title = stringResource(R.string.settings_author_contact),
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:foxybooksupport@gmail.com")
                        }
                    )
                }
            )
            HorizontalDivider(color = foxy.cardBorder)

            SettingsActionRow(
                icon = Icons.Default.FavoriteBorder,
                title = stringResource(R.string.settings_author_support),
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://app.lava.top/foxybook"))
                    )
                }
            )
            HorizontalDivider(color = foxy.cardBorder)

            SettingsActionRow(
                icon = Icons.Default.Info,
                title = "4pda profile",
                subtitle = "${stringResource(R.string.app_name)} v${state.currentVersion} · ${stringResource(R.string.settings_author)}",
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://4pda.to/forum/index.php?showuser=6730962"))
                    )
                }
            )
        }

        Spacer(Modifier.height(28.dp))
    }

    // ─── Bottom Sheets выбора ───
    if (showLanguageSheet) {
        OptionPickerSheet(
            title = stringResource(R.string.settings_language),
            options = listOf(
                SheetOption("ru", stringResource(R.string.settings_language_ru), "Russian"),
                SheetOption("uk", stringResource(R.string.settings_language_uk), "Ukrainian"),
                SheetOption("en", stringResource(R.string.settings_language_en), "English")
            ),
            selectedValue = state.language,
            onDismiss = { showLanguageSheet = false },
            onSelect = { lang ->
                showLanguageSheet = false
                if (lang != state.language) {
                    viewModel.setLanguage(lang)
                    showRestartDialog = true
                }
            }
        )
    }

    if (showFormatSheet) {
        OptionPickerSheet(
            title = stringResource(R.string.settings_default_format),
            options = listOf(
                SheetOption("epub", "EPUB", stringResource(R.string.format_description_epub)),
                SheetOption("fb2", "FB2", stringResource(R.string.format_description_fb2)),
                SheetOption("mobi", "MOBI", stringResource(R.string.format_description_mobi))
            ),
            selectedValue = state.defaultFormat,
            onDismiss = { showFormatSheet = false },
            onSelect = { fmt ->
                showFormatSheet = false
                viewModel.setDefaultFormat(fmt)
            }
        )
    }

    if (showStartScreenSheet) {
        OptionPickerSheet(
            title = stringResource(R.string.settings_start_screen),
            options = listOf(
                SheetOption(StartScreen.NEW_BOOKS, stringResource(R.string.nav_new_books)),
                SheetOption(StartScreen.LIBRARY, stringResource(R.string.nav_library)),
                SheetOption(StartScreen.SEARCH, stringResource(R.string.nav_search))
            ),
            selectedValue = state.startScreen,
            onDismiss = { showStartScreenSheet = false },
            onSelect = { screen ->
                showStartScreenSheet = false
                viewModel.setStartScreen(screen)
            }
        )
    }

    if (showRestartDialog) {
        AlertDialog(
            onDismissRequest = { showRestartDialog = false },
            title = {
                Text(
                    stringResource(R.string.settings_language_restart_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = { Text(stringResource(R.string.settings_language_restart_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showRestartDialog = false
                    (context as? android.app.Activity)?.recreate()
                }) {
                    Text(stringResource(R.string.settings_language_restart_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestartDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsHeroCard(
    version: String,
    activeCatalogName: String,
    updateState: UpdateState,
    downloadProgress: Float,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onOpenFeatureTour: () -> Unit
) {
    val foxy = FoxyTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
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
                .padding(16.dp)
                .animateContentSize(tween(200))
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoStories,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "v$version",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = activeCatalogName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onCheckUpdates,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = foxy.cardBackground.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, foxy.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.settings_check_updates),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = onOpenFeatureTour,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.settings_feature_tour),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Состояние проверки/скачивания обновлений прямо внутри hero-карточки
            when (updateState) {
                is UpdateState.Idle -> Unit
                is UpdateState.Checking -> {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_checking), style = MaterialTheme.typography.bodySmall)
                    }
                }
                is UpdateState.NoUpdate -> {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_up_to_date), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                is UpdateState.Available -> {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "${stringResource(R.string.settings_update_available, updateState.info.version)} · ${formatSize(updateState.info.size)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(6.dp))
                    ChangeLogSpoiler(releaseNotes = updateState.info.releaseNotes)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onDownloadUpdate,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CloudDownload, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_download_update))
                    }
                }
                is UpdateState.Downloading -> {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "${stringResource(R.string.settings_downloading)} ${(downloadProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                    )
                }
                is UpdateState.Downloaded -> {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onInstallUpdate, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.InstallMobile, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_update_install))
                        }
                        OutlinedButton(onClick = onDismissUpdate, shape = RoundedCornerShape(12.dp)) {
                            Text(stringResource(R.string.settings_update_later))
                        }
                    }
                }
                is UpdateState.Error -> {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(updateState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    val foxy = FoxyTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = foxy.cardBackground,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, foxy.cardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(foxy.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ThemeSwatchGrid(
    currentTheme: String,
    onThemeChange: (String) -> Unit
) {
    val foxy = FoxyTheme.colors
    val items = listOf(
        Triple("system", stringResource(R.string.settings_theme_system), Icons.Default.Smartphone),
        Triple("light", stringResource(R.string.settings_theme_light), Icons.Default.LightMode),
        Triple("dark", stringResource(R.string.settings_theme_dark), Icons.Default.DarkMode),
        Triple("amoled", stringResource(R.string.settings_theme_amoled), Icons.Default.Contrast)
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                rowItems.forEach { (value, label, icon) ->
                    val selected = currentTheme == value
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) foxy.accentSoft else foxy.chipBackground,
                        animationSpec = tween(200),
                        label = "swatchBg"
                    )
                    val swatchDot = when (value) {
                        "light" -> Color(0xFFFAF7F4)
                        "dark" -> Color(0xFF1E1E24)
                        "amoled" -> Color(0xFF000000)
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        onClick = { onThemeChange(value) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = bgColor,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else foxy.chipBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(swatchDot)
                                    .border(1.dp, foxy.chipBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = if (value == "light") Color(0xFFE06D22) else Color.White
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ValueBadge(text: String) {
    val foxy = FoxyTheme.colors
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = foxy.accentSoft
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun <T> SegmentedOptionRow(
    options: List<Pair<T, String>>,
    selectedValue: T,
    onSelect: (T) -> Unit
) {
    val foxy = FoxyTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        options.forEach { (value, label) ->
            val selected = selectedValue == value
            Surface(
                onClick = { onSelect(value) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) foxy.accentSoft else foxy.chipBackground,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else foxy.chipBorder
                )
            ) {
                Text(
                    text = label,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> OptionPickerSheet(
    title: String,
    options: List<SheetOption<T>>,
    selectedValue: T,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val foxy = FoxyTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            options.forEach { option ->
                val isSelected = option.value == selectedValue
                Surface(
                    onClick = { onSelect(option.value) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) foxy.accentSoft else foxy.cardBackground,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else foxy.cardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            if (option.subtitle != null) {
                                Text(
                                    text = option.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangeLogSpoiler(releaseNotes: String) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(150))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.settings_whats_new),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (expanded) {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = FoxyTheme.colors.cardBorder)
            Spacer(Modifier.height(6.dp))
            if (releaseNotes.isBlank()) {
                Text(
                    text = stringResource(R.string.settings_no_changelog),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    val lines = releaseNotes.replace("\r\n", "\n").split("\n")
                    for (line in lines) {
                        val trimmed = line.trim()
                        when {
                            trimmed.startsWith("## ") || trimmed.startsWith("### ") -> {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = trimmed.removePrefix("##").removePrefix("###").trimStart(' '),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                                Row(Modifier.padding(start = 8.dp)) {
                                    Text("•  ", color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = trimmed.removePrefix("- ").removePrefix("* "),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            trimmed.isNotBlank() -> {
                                Text(
                                    text = trimmed,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000 -> "${"%.1f".format(bytes / 1_000_000f)} MB"
    bytes >= 1_000 -> "${"%.0f".format(bytes / 1_000f)} KB"
    else -> "$bytes B"
}
