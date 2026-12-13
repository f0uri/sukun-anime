package com.youssef.sukun.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.youssef.sukun.R
import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.ui.common.ScreenHeader
import com.youssef.sukun.ui.common.displayTitle
import com.youssef.sukun.ui.common.statusLabel
import com.youssef.sukun.ui.components.IosChip
import com.youssef.sukun.ui.components.IosIconButton
import com.youssef.sukun.ui.theme.IosColors
import com.youssef.sukun.ui.theme.naghmaColors
import com.youssef.sukun.ui.theme.tapClickable

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onSettingsClick: () -> Unit,
    onAnimeClick: (Int) -> Unit,
    onBrowseClick: () -> Unit,
    updateVersion: String? = null,
    onUpdateClick: () -> Unit = {},
    onPlayStream: (com.youssef.sukun.data.source.ResolvedStream) -> Unit = {}
) {
    val category by viewModel.category.collectAsState()
    val gridItems by viewModel.gridItems.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val followedIds by viewModel.followedIds.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val filterResults by viewModel.filterResults.collectAsState()
    val isFiltering by viewModel.isFiltering.collectAsState()
    val latestEpisodes by viewModel.latestEpisodes.collectAsState()
    val latestFilms by viewModel.latestFilms.collectAsState()
    val latestPlay by viewModel.latestPlay.collectAsState()
    var showFilterSheet by remember { mutableStateOf(false) }

    val colors = naghmaColors()
    val isSearchMode = searchQuery.isNotBlank()

    LaunchedEffect(latestPlay) {
        latestPlay?.let {
            onPlayStream(it)
            viewModel.clearLatestPlay()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 30.dp)
    ) {
        // Header: title 34sp + gear + theme toggle (reference .top / .tg)
        ScreenHeader(
            title = stringResource(R.string.tab_anime),
            isDarkTheme = isDarkTheme,
            onThemeToggle = onThemeToggle,
            onSettingsClick = onSettingsClick
        )

        // Update banner: shown as soon as the silent check finds a newer
        // release, so nobody has to discover updates in Settings.
        if (updateVersion != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(IosColors.On)
                    .tapClickable { onUpdateClick() }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.update_available_banner, updateVersion),
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.install_tap_hint),
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 13.sp
                    )
                }
                IosChip(
                    text = stringResource(R.string.install),
                    selected = false,
                    onClick = onUpdateClick
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Search pill: 48dp, fill bg, circle (reference HistoryScreen .srch)
        // + filter button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.search),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.size(20.dp)
                )
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.onSearchQueryChange(it) },
                    modifier = Modifier.weight(1f),
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 17.sp,
                        fontFamily = com.youssef.sukun.ui.theme.IosFonts
                    ),
                    singleLine = true,
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_hint),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                fontSize = 17.sp,
                                fontFamily = com.youssef.sukun.ui.theme.IosFonts
                            )
                        }
                        inner()
                    }
                )
                if (searchQuery.isNotEmpty()) {
                    IosIconButton(onClick = { viewModel.clearSearch() }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.clear),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            IosIconButton(onClick = { showFilterSheet = true }) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = stringResource(R.string.filter),
                        tint = if (filter != null) colors.acc
                            else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Category chips: الكل / يُعرض الآن / قريبًا / الأعلى تقييمًا
        if (!isSearchMode && filter == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IosChip(
                    text = stringResource(R.string.category_all),
                    selected = category == HomeCategory.ALL,
                    onClick = { viewModel.selectCategory(HomeCategory.ALL) }
                )
                IosChip(
                    text = stringResource(R.string.section_now),
                    selected = category == HomeCategory.AIRING,
                    onClick = { viewModel.selectCategory(HomeCategory.AIRING) }
                )
                IosChip(
                    text = stringResource(R.string.section_top),
                    selected = category == HomeCategory.TOP,
                    onClick = { viewModel.selectCategory(HomeCategory.TOP) }
                )
            }
        }

        when {
            isSearchMode -> {
                when {
                    isSearching -> LoadingBlock()
                    searchResults.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.no_results),
                            color = colors.mute,
                            fontSize = 17.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 56.dp, horizontal = 20.dp)
                        )
                    }
                    else -> AnimeGrid(
                        items = searchResults,
                        followedIds = followedIds,
                        onToggleFollow = { viewModel.toggleFollow(it) },
                        onAnimeClick = onAnimeClick,
                        onLoadMore = null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            filter != null -> {
                when {
                    isFiltering -> LoadingBlock()
                    filterResults.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 56.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.no_filter_results),
                                color = colors.mute,
                                fontSize = 17.sp,
                                textAlign = TextAlign.Center
                            )
                            IosChip(
                                text = stringResource(R.string.clear_filter),
                                selected = false,
                                onClick = { viewModel.clearFilter() }
                            )
                        }
                    }
                    else -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .padding(top = 16.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.filter_results_title, filterResults.size),
                                color = colors.ink,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 21.sp
                            )
                            IosChip(
                                text = stringResource(R.string.clear_filter),
                                selected = false,
                                onClick = { viewModel.clearFilter() }
                            )
                        }
                        AnimeGrid(
                            items = filterResults,
                            followedIds = followedIds,
                            onToggleFollow = { viewModel.toggleFollow(it) },
                            onAnimeClick = onAnimeClick,
                            onLoadMore = null,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            isLoading && gridItems.isEmpty() -> LoadingBlock()
            error != null && gridItems.isEmpty() -> ErrorBlock(
                onRetry = { viewModel.refresh() }
            )
            else -> Column(modifier = Modifier.weight(1f)) {
                // Newest first: the latest episodes and the latest films lead the screen.
                if (!isSearchMode) {
                    LatestEpisodesRail(
                        episodes = latestEpisodes,
                        onPlay = { viewModel.playLatestEpisode(it) }
                    )
                    LatestFilmsRail(
                        films = latestFilms,
                        onPlay = { viewModel.playLatestFilm(it) }
                    )
                }
                AnimeGrid(
                    items = gridItems,
                    followedIds = followedIds,
                    onToggleFollow = { viewModel.toggleFollow(it) },
                    onAnimeClick = onAnimeClick,
                    onLoadMore = { viewModel.loadMoreGrid() },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showFilterSheet) {
        FilterSheet(
            initialFilter = filter,
            onDismiss = { showFilterSheet = false },
            onApply = { viewModel.applyFilter(it) },
            onSurprise = { viewModel.surpriseMe(onAnimeClick) },
            onClear = { viewModel.clearFilter() }
        )
    }
}

/**
 * Endless 3-column grid of floating anime cards. Every card is the same
 * size: fixed 2:3 poster + one-line title + one-line subtitle.
 */
@Composable
private fun AnimeGrid(
    items: List<AnimeEntity>,
    followedIds: Set<Int>,
    onToggleFollow: (AnimeEntity) -> Unit,
    onAnimeClick: (Int) -> Unit,
    onLoadMore: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()
    if (onLoadMore != null) {
        LaunchedEffect(gridState, items.size) {
            snapshotFlow {
                gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
            }.collect { lastVisible ->
                if (lastVisible != null && items.isNotEmpty() &&
                    lastVisible >= items.size - 9
                ) {
                    onLoadMore()
                }
            }
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = gridState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 140.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items, key = { it.id }) { anime ->
            AnimeGridCard(
                anime = anime,
                followed = followedIds.contains(anime.id),
                onToggleFollow = { onToggleFollow(anime) },
                onClick = { onAnimeClick(anime.id) }
            )
        }
    }
}

/**
 * Floating anime card with visual identity: score chip, follow bell,
 * status/episode chip, title and status · genre subtitle.
 */
@Composable
private fun AnimeGridCard(
    anime: AnimeEntity,
    followed: Boolean,
    onToggleFollow: () -> Unit,
    onClick: () -> Unit
) {
    val colors = naghmaColors()
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(colors.card)
            .tapClickable { onClick() }
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(15.dp))
                .background(colors.fill)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(anime.coverImageUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = displayTitle(anime),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Score chip (top-start)
            anime.averageScore?.let { score ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color(0x8C000000))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "★ " + String.format(
                            java.util.Locale.US, "%.1f", score / 10f
                        ),
                        color = Color(0xFFFFD60A),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            // Follow bell (top-end)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0x8C000000))
                    .tapClickable { onToggleFollow() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = if (followed) colors.acc else Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            // Status / next-episode chip (bottom-start)
            val chipText = when {
                anime.status == "RELEASING" && anime.nextAiringEpisode != null ->
                    stringResource(
                        R.string.episode_badge,
                        anime.nextAiringEpisode,
                        statusLabel(anime.status)
                    ).substringBefore(" ·")
                else -> statusLabel(anime.status)
            }
            if (chipText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (anime.status == "RELEASING") colors.acc
                            else Color(0x99000000)
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = chipText,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        Text(
            text = displayTitle(anime),
            color = colors.ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            // Two lines, not one: "Black Clover: S..." and "Black Clover: T..." are two
            // different shows he cannot tell apart, and the title is the only thing on the
            // card that says which.
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 7.dp)
        )
        val genre = anime.genres.split(",").firstOrNull()?.trim().orEmpty()
        val subtitle = listOf(statusLabel(anime.status), genre)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
        Text(
            text = subtitle,
            color = colors.mute,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 1.dp, bottom = 5.dp)
        )
    }
}

@Composable
private fun LoadingBlock() {
    val colors = naghmaColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(color = colors.acc, modifier = Modifier.size(32.dp))
        Text(text = stringResource(R.string.loading_dots), color = colors.mute, fontSize = 17.sp)
    }
}

@Composable
private fun ErrorBlock(onRetry: () -> Unit) {
    val colors = naghmaColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 56.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.connection_error),
            color = colors.mute,
            fontSize = 17.sp,
            textAlign = TextAlign.Center
        )
        IosChip(
            text = stringResource(R.string.retry),
            selected = false,
            onClick = onRetry
        )
    }
}

/**
 * The newest episodes, in the order the site published them.
 *
 * One row per episode post, with its own number on the poster and the show's own name
 * under it, so the rail says what came out rather than which shows exist.
 */
@Composable
private fun LatestEpisodesRail(
    episodes: List<com.youssef.sukun.data.source.Anime4upSource.LatestEpisode>,
    onPlay: (com.youssef.sukun.data.source.Anime4upSource.LatestEpisode) -> Unit
) {
    if (episodes.isEmpty()) return
    val colors = naghmaColors()
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "أحدث الحلقات",
            color = colors.ink,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 8.dp)
        )
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            episodes.forEach { episode ->
                item {
                    Column(
                        modifier = Modifier
                            .width(112.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.card)
                            .tapClickable { onPlay(episode) }
                            .padding(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.fill)
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(episode.poster)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = episode.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(5.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0xB3000000))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "الحلقة " + episode.episode,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        Text(
                            text = episode.title,
                            color = colors.ink,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(4.dp)
                        )
                    }
                }
            }
        }
    }
}

/** The newest films, in the site's own listing order, which is newest first. */
@Composable
private fun LatestFilmsRail(
    films: List<com.youssef.sukun.data.source.SourceShow>,
    onPlay: (com.youssef.sukun.data.source.SourceShow) -> Unit
) {
    if (films.isEmpty()) return
    val colors = naghmaColors()
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(
            text = "أحدث الأفلام",
            color = colors.ink,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
        )
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            films.forEach { film ->
                item {
                    Column(
                        modifier = Modifier
                            .width(112.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.card)
                            .tapClickable { onPlay(film) }
                            .padding(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.fill)
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(film.cover)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = film.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Text(
                            text = film.title,
                            color = colors.ink,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(4.dp)
                        )
                    }
                }
            }
        }
    }
}
