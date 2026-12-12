package com.youssef.sukun.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.sukun.R
import com.youssef.sukun.ui.common.PosterCard
import com.youssef.sukun.ui.common.ScreenHeader
import com.youssef.sukun.ui.components.IosChip
import com.youssef.sukun.ui.components.IosIconButton
import com.youssef.sukun.ui.home.FILTER_SEASONS
import com.youssef.sukun.ui.theme.naghmaColors

/**
 * Huge library ("المكتبة"): every anime, most popular first, paged 30 at
 * a time, with a season + year browser. Full screen, not a 4th tab:
 * opened from Home ("تصفح كل الأنميات") and closed with the back arrow
 * (or the system back button). Tapping a poster opens the details sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowseScreen(
    viewModel: BrowseViewModel,
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onSettingsClick: () -> Unit,
    onBackClick: () -> Unit,
    onAnimeClick: (Int) -> Unit
) {
    val items by viewModel.items.collectAsState()
    val season by viewModel.season.collectAsState()
    val seasonYear by viewModel.seasonYear.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val error by viewModel.error.collectAsState()
    val hasNextPage by viewModel.hasNextPage.collectAsState()

    val colors = naghmaColors()
    val context = LocalContext.current
    val seasonLabels = FILTER_SEASONS.map { (resId, value) -> context.getString(resId) to value }
    val gridState = rememberLazyGridState()

    // Load the next page when the user scrolls near the bottom.
    // (Guarded inside loadMore: no double loads, no load past the end.)
    val lastVisibleIndex by remember {
        derivedStateOf { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
    }
    LaunchedEffect(lastVisibleIndex, items.size) {
        val last = lastVisibleIndex
        if (last != null && items.isNotEmpty() && last >= items.size - 6) {
            viewModel.loadMore()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(R.string.browse_title),
            isDarkTheme = isDarkTheme,
            onThemeToggle = onThemeToggle,
            onSettingsClick = onSettingsClick,
            onBackClick = onBackClick
        )

        // Season picker + year stepper
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                seasonLabels.forEach { (label, value) ->
                    IosChip(
                        text = label,
                        selected = season == value,
                        onClick = { viewModel.selectSeason(value) }
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.filter_year),
                    color = colors.mute,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                IosIconButton(onClick = { viewModel.shiftYear(-1) }) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "−",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Text(
                    text = seasonYear.toString(),
                    color = colors.ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                IosIconButton(onClick = { viewModel.shiftYear(1) }) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        when {
            isLoading -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = colors.acc, modifier = Modifier.size(32.dp))
                    Text(
                        text = stringResource(R.string.loading_dots),
                        color = colors.mute,
                        fontSize = 17.sp,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
            error != null && items.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = stringResource(R.string.connection_error),
                        color = colors.mute,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center
                    )
                    Box(modifier = Modifier.padding(top = 12.dp)) {
                        IosChip(
                            text = stringResource(R.string.retry),
                            selected = false,
                            onClick = { viewModel.refresh() }
                        )
                    }
                }
            }
            items.isEmpty() -> {
                Text(
                    text = stringResource(R.string.no_results),
                    color = colors.mute,
                    fontSize = 17.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 56.dp, horizontal = 20.dp)
                )
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = gridState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(items, key = { it.id }) { anime ->
                        PosterCard(
                            anime = anime,
                            onClick = { onAnimeClick(anime.id) },
                            fillWidth = true
                        )
                    }
                    if (isLoadingMore) {
                        item(span = { GridItemSpan(3) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = colors.acc,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                    if (!hasNextPage) {
                        item(span = { GridItemSpan(3) }) {
                            Text(
                                text = stringResource(R.string.browse_end),
                                color = colors.mute,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
