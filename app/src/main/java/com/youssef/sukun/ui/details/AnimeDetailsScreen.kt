package com.youssef.sukun.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.youssef.sukun.data.api.MediaRichDetails
import com.youssef.sukun.data.api.RelatedAnime
import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.data.repository.AnimeRepository
import com.youssef.sukun.ui.common.SectionTitle
import com.youssef.sukun.ui.components.CoverArt
import com.youssef.sukun.ui.components.glassyPress
import com.youssef.sukun.ui.components.IosRow
import com.youssef.sukun.ui.components.IosIconButton
import com.youssef.sukun.ui.common.displayTitle
import com.youssef.sukun.ui.common.formatFullDate
import com.youssef.sukun.ui.common.formatLabel
import com.youssef.sukun.ui.common.statusLabel
import com.youssef.sukun.ui.common.timeUntilText
import com.youssef.sukun.ui.theme.NaghmaCard
import com.youssef.sukun.ui.theme.IosColors
import com.youssef.sukun.ui.theme.hueGradient
import com.youssef.sukun.ui.theme.naghmaColors
import com.youssef.sukun.ui.theme.tapClickable
import com.youssef.sukun.util.CalendarHelper
import com.youssef.sukun.util.ShareCardGenerator
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import com.youssef.sukun.R

/**
 * Anime details as a bottom sheet, ~92% max height (Claude HTML .sheet / .scrim).
 * Hero 112dp poster, next-episode gradient card, info rows, synopsis, follow CTA.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimeDetailsSheet(
    animeId: Int,
    repository: AnimeRepository,
    onPlay: (com.youssef.sukun.data.source.ResolvedStream) -> Unit,
    onPlayLocal: (java.io.File, String) -> Unit,
    onBrowserFallback: (String) -> Unit,
    onDismiss: () -> Unit,
    onAnimeClick: (Int) -> Unit
) {
    val context = LocalContext.current
    val viewModel: AnimeDetailsViewModel = viewModel(
        key = "details_$animeId",
        factory = viewModelFactory { initializer { AnimeDetailsViewModel(repository, animeId, context) } }
    )
    val anime by viewModel.anime.collectAsState()
    val isFollowed by viewModel.isFollowed.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val translation by viewModel.translation.collectAsState()
    val translationState by viewModel.translationState.collectAsState()
    val richDetails by viewModel.richDetails.collectAsState()
    val episodes by viewModel.episodes.collectAsState()
    val episodesLoading by viewModel.episodesLoading.collectAsState()
    val episodeMessage by viewModel.episodeMessage.collectAsState()
    val episodeNote by viewModel.episodeNote.collectAsState()
    val seasons by viewModel.seasons.collectAsState()
    val switchTo by viewModel.switchTo.collectAsState()
    val playingEpisode by viewModel.playingEpisode.collectAsState()
    val playRequest by viewModel.play.collectAsState()
    val playLocalRequest by viewModel.playLocal.collectAsState()
    val browserFallback by viewModel.browserFallback.collectAsState()
    val downloadingEpisode by viewModel.downloadingEpisode.collectAsState()
    val downloads by com.youssef.sukun.data.download.DownloadStore.records.collectAsState()

    // The rows come from the chain that plays, so the list is asked for once the title is
    // known, and a resolved stream is handed straight to the player.
    LaunchedEffect(anime?.id) {
        anime?.let { viewModel.loadEpisodes(displayTitle(it), it.episodes ?: 0) }
    }
    LaunchedEffect(playRequest) {
        playRequest?.let {
            onPlay(it)
            viewModel.clearPlay()
        }
    }
    // A season chip opens that entry in place: its own details, its own episode list.
    LaunchedEffect(switchTo) {
        switchTo?.let { id ->
            viewModel.clearSwitch()
            onAnimeClick(id)
        }
    }

    LaunchedEffect(browserFallback) {
        browserFallback?.let {
            onBrowserFallback(it)
            viewModel.clearBrowserFallback()
        }
    }
    LaunchedEffect(playLocalRequest) {
        playLocalRequest?.let { (file, name) ->
            onPlayLocal(file, name)
            viewModel.clearPlayLocal()
        }
    }

    val colors = naghmaColors()
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.92f

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.card,
        dragHandle = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Back button: 44dp circle, fill bg, arrow icon — closes the sheet
                IosIconButton(onClick = onDismiss) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                // Grab handle, centered (reference: 38x5, 30% veil)
                Box(
                    modifier = Modifier
                        .size(38.dp, 5.dp)
                        .background(
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            CircleShape
                        )
                )
                // Balance spacer so the grab handle stays centered
                Spacer(modifier = Modifier.size(44.dp))
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 24.dp)
        ) {
            // Read once into a local val: `anime` is a delegated state
            // read, so the compiler cannot smart-cast it and `anime!!`
            // could throw on a stale read. The local val is null-checked
            // by the `when` below, so no `!!` is needed anywhere.
            val currentAnime = anime
            when {
                currentAnime == null && isLoading -> {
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
                currentAnime == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (error != null) stringResource(R.string.connection_error) else stringResource(R.string.anime_not_found),
                            color = colors.mute,
                            fontSize = 17.sp,
                            textAlign = TextAlign.Center
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.fill,
                            modifier = Modifier.tapClickable { viewModel.refresh() }
                        ) {
                            Text(
                                text = stringResource(R.string.retry),
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.ink
                            )
                        }
                    }
                }
                else -> {
                    SheetContent(
                        anime = currentAnime,
                        isFollowed = isFollowed,
                        onToggleFollow = { viewModel.toggleFollow() },
                        translation = translation,
                        translationState = translationState,
                        onTranslateClick = { viewModel.translateSynopsis() },
                        richDetails = richDetails,
                        episodes = episodes,
                        episodesLoading = episodesLoading,
                        episodeMessage = episodeMessage,
                        episodeNote = episodeNote,
                        seasons = seasons,
                        onSeasonClick = { viewModel.selectSeason(it) },
                        playingEpisode = playingEpisode,
                        downloadingEpisode = downloadingEpisode,
                        downloads = downloads,
                        onPlayEpisode = { number ->
                            viewModel.playEpisode(displayTitle(currentAnime), number)
                        },
                        onDownloadEpisode = { number, episodeTitle ->
                            viewModel.downloadEpisode(displayTitle(currentAnime), number, episodeTitle)
                        },
                        onAnimeClick = onAnimeClick
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetContent(
    anime: AnimeEntity,
    isFollowed: Boolean,
    onToggleFollow: () -> Unit,
    translation: String?,
    translationState: TranslationState,
    onTranslateClick: () -> Unit,
    richDetails: MediaRichDetails?,
    episodes: List<com.youssef.sukun.data.source.SourceEpisode>,
    episodesLoading: Boolean,
    episodeMessage: String?,
    episodeNote: String?,
    seasons: List<com.youssef.sukun.data.model.SeasonRow.Chip>,
    onSeasonClick: (Int) -> Unit,
    playingEpisode: Int?,
    downloadingEpisode: Int?,
    downloads: List<com.youssef.sukun.data.download.DownloadRecord>,
    onPlayEpisode: (Int) -> Unit,
    onDownloadEpisode: (Int, String) -> Unit,
    onAnimeClick: (Int) -> Unit
) {
    val colors = naghmaColors()
    var showTrailer by remember { mutableStateOf(false) }
    val shareScope = rememberCoroutineScope()
    var isSharing by remember { mutableStateOf(false) }
    val shareContext = LocalContext.current
    val nextEp = anime.nextAiringEpisode
    val nextAt = anime.nextAiringAt
    val genres = anime.genres.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(4)
    val studio = anime.studios.split(",").map { it.trim() }.firstOrNull { it.isNotEmpty() }
    val synopsis = anime.description?.replace(Regex("<[^>]*>"), "")?.trim().orEmpty()

    // Hero: 112dp poster 2:3, 18dp radius + title + romaji + genre chips (HTML .hero)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(anime.coverImageUrl)
                .crossfade(true)
                .build(),
            contentDescription = displayTitle(anime),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(112.dp, 168.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.fill)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle(anime),
                style = MaterialTheme.typography.headlineLarge,
                color = colors.ink,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = anime.titleRomaji,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mute,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
            if (genres.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 10.dp)
                ) {
                    genres.forEach { genre ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = genre,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = com.youssef.sukun.ui.theme.IosFonts,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }

    // Next episode gradient card (HTML .nx): the design's two-stop hue gradient
    if (nextEp != null && nextAt != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    hueGradient(displayTitle(anime)),
                    RoundedCornerShape(20.dp)
                )
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.episode_badge, nextEp, timeUntilText(nextAt)),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
                Text(
                    text = formatFullDate(nextAt),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 17.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
    }

    // Trailer: thumbnail + play button, opens the native in-app player
    // (TrailerPlayer.kt). AniList trailers live on YouTube or Dailymotion
    // — both play inside the app, never by sending the user out.
    val trailerId = richDetails?.trailerId
    val trailerSite = richDetails?.trailerSite
    if ((trailerSite == "youtube" || trailerSite == "dailymotion") &&
        !trailerId.isNullOrBlank()
    ) {
        val thumbUrl = richDetails.trailerThumbnail
            ?: if (trailerSite == "youtube") {
                "https://i.ytimg.com/vi/$trailerId/hqdefault.jpg"
            } else {
                "https://www.dailymotion.com/thumbnail/video/$trailerId"
            }
        SectionTitle(stringResource(R.string.trailer))
        // Inline player: tapping play swaps the thumbnail for the native
        // Media3 player in the same place — no dialog, never leaves the
        // app. Rounded corners apply to both states (the player renders
        // into a TextureView, which clips cleanly).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black)
                .then(
                    if (!showTrailer) {
                        Modifier.tapClickable { showTrailer = true }
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (showTrailer) {
                TrailerPlayer(
                    videoId = trailerId,
                    site = trailerSite,
                    title = displayTitle(anime),
                    modifier = Modifier.matchParentSize()
                )
            } else {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(thumbUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = stringResource(R.string.trailer),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .background(Color(0x73000000), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.play_trailer),
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }

    // Info rows group (HTML .grp + R()): only rows with a value, in HTML order.
    // Labels/values resolve here (composable scope); buildList's lambda is not one.
    val statusRowLabel = stringResource(R.string.status)
    val formatRowLabel = stringResource(R.string.info_format)
    val episodesRowLabel = stringResource(R.string.info_episodes)
    val durationRowLabel = stringResource(R.string.info_duration)
    val studioRowLabel = stringResource(R.string.info_studio)
    val scoreRowLabel = stringResource(R.string.info_score)
    val statusValue = statusLabel(anime.status)
    val formatValue = formatLabel(anime)
    val durationText = anime.duration?.let { stringResource(R.string.info_duration_min, it) }
    val infoRows = buildList {
        statusValue.takeIf { it.isNotEmpty() }?.let { add(statusRowLabel to it) }
        formatValue.takeIf { it.isNotEmpty() }?.let { add(formatRowLabel to it) }
        anime.episodes?.takeIf { it > 0 }?.let { add(episodesRowLabel to it.toString()) }
        durationText?.let { add(durationRowLabel to it) }
        studio?.let { add(studioRowLabel to it) }
        anime.averageScore?.let { add(scoreRowLabel to "$it%") }
    }
    if (infoRows.isNotEmpty()) {
        NaghmaCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                infoRows.forEachIndexed { index, (label, value) ->
                    IosRow(
                        label = label,
                        value = value,
                        showDivider = index > 0
                    )
                }
            }
        }
    }

    // Episodes: numbered rows from the source that will serve them. Nothing is invented
    // when the chain has none for this title, and a row that fails says so in one line.
    // The seasons and parts of this show, one chip each. The list under it belongs to the
    // selected season only, because a chip opens that entry rather than filtering this one.
    if (seasons.size > 1) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            seasons.forEach { chip ->
                com.youssef.sukun.ui.components.IosChip(
                    text = chip.label,
                    selected = chip.selected,
                    onClick = { if (!chip.selected) onSeasonClick(chip.id) }
                )
            }
        }
    }

    if (anime.status != "NOT_YET_RELEASED") {
        Text(
            text = "الحلقات",
            color = colors.ink,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp)
        )
        // A source that was asked and refused is said out loud. Nine rows that look
        // complete are worse than nine rows with a line saying why there are nine.
        episodeNote?.let { note ->
            Text(
                text = note,
                color = colors.acc,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
            )
        }
        when {
            episodesLoading -> Text(
                text = "جارٍ تحميل الحلقات",
                color = colors.mute,
                fontSize = 14.sp,
                modifier = Modifier.padding(start = 4.dp)
            )
            episodes.isEmpty() -> Text(
                text = episodeMessage ?: "لا توجد حلقات متاحة",
                color = colors.mute,
                fontSize = 14.sp,
                modifier = Modifier.padding(start = 4.dp)
            )
            else -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                episodes.forEach { episode ->
                    val busy = playingEpisode == episode.number
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.bg)
                            .tapClickable(
                                if (playingEpisode == null) {
                                    { onPlayEpisode(episode.number) }
                                } else null
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = if (busy) colors.mute else colors.acc,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = episode.title.ifEmpty { "الحلقة ${episode.number}" },
                            color = colors.ink,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (busy) {
                            CircularProgressIndicator(
                                color = colors.acc,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            val key = com.youssef.sukun.data.download.DownloadRecord
                                .keyFor(displayTitle(anime), episode.number)
                            val saved = downloads.firstOrNull { it.key == key }
                            if (downloadingEpisode == episode.number) {
                                CircularProgressIndicator(
                                    color = colors.mute,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else if (saved == null) {
                                Icon(
                                    Icons.Filled.Download,
                                    contentDescription = null,
                                    tint = colors.mute,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .tapClickable {
                                            onDownloadEpisode(episode.number, episode.title)
                                        }
                                )
                            } else {
                                Text(
                                    text = downloadLabel(saved),
                                    color = colors.mute,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
                episodeMessage?.let {
                    Text(
                        text = it,
                        color = colors.mute,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                }
            }
        }
    }

    // Synopsis (HTML .syn): 15sp, mute, ltr, left-aligned
    if (synopsis.isNotEmpty()) {
        Text(
            text = synopsis,
            color = colors.mute,
            fontSize = 15.sp,
            lineHeight = 26.sp,
            textAlign = TextAlign.Left,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp)
        )

        // One-tap Arabic translation (ML Kit on-device): button + result below
        when (translationState) {
            is TranslationState.DownloadingModel, is TranslationState.Translating -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = colors.acc,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (translationState is TranslationState.DownloadingModel) {
                            stringResource(R.string.translation_downloading)
                        } else {
                            stringResource(R.string.translation_in_progress)
                        },
                        color = colors.mute,
                        fontSize = 14.sp
                    )
                }
            }
            is TranslationState.Error -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.translation_failed),
                        color = colors.acc,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.fill,
                        modifier = Modifier.tapClickable { onTranslateClick() }
                    ) {
                        Text(
                            text = stringResource(R.string.retry),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.ink
                        )
                    }
                }
            }
            else -> {
                if (translation == null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.fill,
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .tapClickable { onTranslateClick() }
                    ) {
                        Text(
                            text = stringResource(R.string.translate_to_arabic),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.acc
                        )
                    }
                }
            }
        }
        if (translation != null) {
            Text(
                text = stringResource(R.string.arabic_translation),
                color = colors.mute,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp)
            )
            Text(
                text = translation,
                color = colors.ink,
                fontSize = 15.sp,
                lineHeight = 26.sp,
                textAlign = TextAlign.Right,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp)
            )
        }
    }

    // Characters: top 8, Arabic voice actor first when available, else Japanese
    if (richDetails != null && richDetails.characters.isNotEmpty()) {
        SectionTitle(stringResource(R.string.characters))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            richDetails.characters.forEach { character ->
                Column(
                    modifier = Modifier.width(72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(character.imageUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = character.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(colors.fill)
                    )
                    Text(
                        text = character.name,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    character.voiceActor?.let { va ->
                        Text(
                            text = va,
                            fontSize = 11.sp,
                            color = colors.mute,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }

    // Related parts: PREQUEL / SEQUEL as tappable rows opening their details
    if (richDetails != null && richDetails.relations.isNotEmpty()) {
        SectionTitle(stringResource(R.string.related_parts))
        NaghmaCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                richDetails.relations.forEachIndexed { index, related ->
                    RelationRow(
                        related = related,
                        isFirst = index == 0,
                        onClick = { onAnimeClick(related.id) }
                    )
                }
            }
        }
    }

    // Similar anime: horizontal carousel, tappable
    if (richDetails != null && richDetails.similar.isNotEmpty()) {
        SectionTitle(stringResource(R.string.similar_anime))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            richDetails.similar.forEach { similar ->
                Column(
                    modifier = Modifier
                        .width(100.dp)
                        .tapClickable { onAnimeClick(similar.id) }
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(similar.coverUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = similar.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(100.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.fill)
                    )
                    Text(
                        text = similar.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
    }

    // Follow CTA: the reference red pill CTA (58dp, 18sp SemiBold);
    // fill background while followed (the CTA's disabled look).
    val followInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
            .height(58.dp)
            .clip(CircleShape)
            .background(
                if (isFollowed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                else IosColors.Accent,
                CircleShape
            )
            .glassyPress(CircleShape, followInteraction) { onToggleFollow() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isFollowed) Icons.Filled.Notifications else Icons.Outlined.Notifications,
            contentDescription = null,
            tint = if (isFollowed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                else Color.White,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (isFollowed) stringResource(R.string.follow_cta_following) else stringResource(R.string.follow_cta_follow),
            color = if (isFollowed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                else Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            fontFamily = com.youssef.sukun.ui.theme.IosFonts
        )
    }


    // Add the next episode to the phone calendar (no permission needed)
    if (nextEp != null && nextAt != null) {
        val calendarContext = LocalContext.current
        val calendarInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .height(58.dp)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), CircleShape)
                .glassyPress(CircleShape, calendarInteraction) {
                    CalendarHelper.addEpisodeToCalendar(
                        calendarContext,
                        displayTitle(anime),
                        nextEp,
                        nextAt,
                        anime.duration
                    )
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.CalendarToday,
                contentDescription = null,
                tint = IosColors.Accent,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.add_to_calendar),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                fontFamily = com.youssef.sukun.ui.theme.IosFonts
            )
        }
    }

    // Share the anime card (cover + title + next episode, Sukun branding)
    val shareInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .height(58.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), CircleShape)
            .glassyPress(CircleShape, shareInteraction) {
                if (!isSharing) {
                    isSharing = true
                    shareScope.launch {
                        try {
                            val file = ShareCardGenerator.generateCard(shareContext, anime)
                            ShareCardGenerator.shareCard(shareContext, file)
                        } catch (e: Exception) {
                        } finally {
                            isSharing = false
                        }
                    }
                }
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSharing) {
            CircularProgressIndicator(
                color = IosColors.Accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(24.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Share,
                contentDescription = null,
                tint = IosColors.Accent,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (isSharing) stringResource(R.string.preparing_card) else stringResource(R.string.share_card),
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            fontFamily = com.youssef.sukun.ui.theme.IosFonts
        )
    }
}

@Composable
private fun RelationRow(related: RelatedAnime, isFirst: Boolean, onClick: () -> Unit) {
    val colors = naghmaColors()
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!isFirst) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .padding(start = 16.dp)
                    .background(colors.sep)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .tapClickable { onClick() }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CoverArt(
                title = related.title,
                thumbnailUrl = related.coverUrl ?: "",
                size = 56.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = related.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 17.sp
                )
                Text(
                    text = when (related.relationType) {
                        "PREQUEL" -> stringResource(R.string.relation_prequel)
                        "SEQUEL" -> stringResource(R.string.relation_sequel)
                        else -> related.relationType
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mute,
                    fontSize = 14.sp
                )
            }
        }
    }
}

/** What the row says about a saved episode: its state in three words or fewer. */
private fun downloadLabel(record: com.youssef.sukun.data.download.DownloadRecord): String =
    when (record.state) {
        com.youssef.sukun.data.download.DownloadState.DONE -> "على الجهاز"
        com.youssef.sukun.data.download.DownloadState.DOWNLOADING ->
            (record.fraction * 100).toInt().toString() + "%"
        com.youssef.sukun.data.download.DownloadState.QUEUED -> "في الانتظار"
        com.youssef.sukun.data.download.DownloadState.FAILED -> "تعذر"
        com.youssef.sukun.data.download.DownloadState.PAUSED -> "متوقف"
    }
