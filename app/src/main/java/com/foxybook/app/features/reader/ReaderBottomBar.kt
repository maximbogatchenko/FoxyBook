package com.foxybook.app.features.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foxybook.app.R
import com.foxybook.app.core.models.ReaderMode
import com.foxybook.app.core.models.ReaderTheme

@Composable
fun ReaderBottomBar(
    state: ReaderState,
    viewModel: ReaderViewModel,
    colors: ReaderColors,
    darkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val book = state.book ?: return
    val chapter = book.chapters.getOrNull(state.currentChapter)
    val mode = ReaderMode.safeValueOf(state.settings.readerMode)
    val progressFraction = (state.readingPercentage.coerceIn(0, 100) / 100f)

    val counterText = if (mode == ReaderMode.HORIZONTAL) {
        if (state.isCalculatingPages || state.totalBookPages == 0) {
            "…"
        } else {
            val allPrevPaginated = (0 until state.currentChapter).all { state.chapterPages.containsKey(it) }
            val pagesBefore = if (allPrevPaginated) {
                (0 until state.currentChapter).sumOf { ch ->
                    state.chapterPages[ch]?.size ?: 0
                }
            } else {
                val lenBefore = state.chapterLengths.take(state.currentChapter).sumOf { it.toLong() }
                if (state.totalContentLength > 0) {
                    ((lenBefore * state.totalBookPages) / state.totalContentLength).toInt()
                } else 0
            }
            val bookPage = pagesBefore + state.pageCurrent + 1
            val bookTotal = state.totalBookPages.coerceAtLeast(bookPage)
            "$bookPage / $bookTotal"
        }
    } else {
        val blocks = state.chapterBlocks[state.currentChapter]
        val blockProgress = if (blocks != null && blocks.size > 1) {
            (state.scrollY + 1).coerceIn(1, blocks.size)
        } else 1
        "$blockProgress / ${blocks?.size ?: 1}"
    }

    val chapterDisplay = state.chapterTitlesExtracted[state.currentChapter]?.ifBlank { null }
        ?: chapter?.title?.ifBlank { null }
        ?: ""

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 6.dp)
    ) {
        // ─── Progress & chapter navigation ───
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { viewModel.onEvent(ReaderEvent.PreviousChapter) },
                enabled = state.currentChapter > 0,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.cd_previous),
                    modifier = Modifier.size(24.dp),
                    tint = if (state.currentChapter > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        colors.text.copy(alpha = 0.25f)
                    }
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.text.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${state.readingPercentage}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (chapterDisplay.isNotEmpty()) {
                        Text(
                            text = chapterDisplay,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp)
                        )
                    }
                    Text(
                        text = counterText,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }

            IconButton(
                onClick = { viewModel.onEvent(ReaderEvent.NextChapter) },
                enabled = state.currentChapter < book.chapters.size - 1,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.cd_next),
                    modifier = Modifier.size(24.dp),
                    tint = if (state.currentChapter < book.chapters.size - 1) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        colors.text.copy(alpha = 0.25f)
                    }
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = colors.text.copy(alpha = 0.08f))

        // ─── 4 quick actions ───
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            ReaderQuickActionItem(
                icon = if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                label = stringResource(R.string.reader_action_theme),
                colors = colors,
                onClick = {
                    val current = ReaderTheme.safeValueOf(state.settings.readerTheme)
                    val next = when (current) {
                        ReaderTheme.LIGHT -> ReaderTheme.SEPIA
                        ReaderTheme.SEPIA -> ReaderTheme.DARK
                        ReaderTheme.DARK -> ReaderTheme.AMOLED
                        ReaderTheme.AMOLED -> ReaderTheme.LIGHT
                        ReaderTheme.SYSTEM -> if (darkTheme) ReaderTheme.LIGHT else ReaderTheme.DARK
                    }
                    viewModel.onEvent(ReaderEvent.ReaderThemeChanged(next))
                },
                modifier = Modifier.weight(1f)
            )
            ReaderQuickActionItem(
                icon = Icons.Default.FormatSize,
                label = stringResource(R.string.reader_action_font),
                colors = colors,
                onClick = { viewModel.onEvent(ReaderEvent.ToggleSettings) },
                modifier = Modifier.weight(1f)
            )
            ReaderQuickActionItem(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                label = stringResource(R.string.reader_chapters),
                colors = colors,
                onClick = { viewModel.onEvent(ReaderEvent.ToggleChapters) },
                modifier = Modifier.weight(1f)
            )
            ReaderQuickActionItem(
                icon = Icons.Default.Search,
                label = stringResource(R.string.nav_search),
                colors = colors,
                onClick = { viewModel.onEvent(ReaderEvent.ToggleSearch) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ReaderQuickActionItem(
    icon: ImageVector,
    label: String,
    colors: ReaderColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(20.dp),
            tint = colors.text.copy(alpha = 0.85f)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
