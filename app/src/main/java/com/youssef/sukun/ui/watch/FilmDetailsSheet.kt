package com.youssef.sukun.ui.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.youssef.sukun.data.source.AkwamSource
import com.youssef.sukun.data.source.SourceEpisode
import com.youssef.sukun.data.source.SourceShow
import com.youssef.sukun.data.source.Sources
import com.youssef.sukun.ui.theme.naghmaColors
import com.youssef.sukun.ui.theme.tapClickable
import kotlinx.coroutines.launch

/**
 * A film's own screen, the way an anime card opens its details: the poster, the title, the
 * synopsis, and one «مشاهدة» button that reveals the episodes.
 *
 * Nothing is invented: the synopsis comes from the film's page, and the episode rows come
 * from the same source that serves the stream.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilmDetailsSheet(
    show: SourceShow,
    onDismiss: () -> Unit,
    onPlay: (String, String) -> Unit
) {
    val colors = naghmaColors()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val akwam = remember { Sources.filmSources.firstOrNull { it.id == "akwam" } as? AkwamSource }

    var synopsis by remember { mutableStateOf("") }
    var poster by remember { mutableStateOf(show.cover) }
    var episodes by remember { mutableStateOf<List<SourceEpisode>>(emptyList()) }
    var loadingEpisodes by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(false) }
    var detailsLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(show.id) {
        val source = akwam ?: return@LaunchedEffect
        runCatching { source.details(show) }.getOrNull()?.let { details ->
            if (details.synopsis.isNotEmpty()) synopsis = details.synopsis
            if (details.cover.isNotEmpty() && poster.isEmpty()) poster = details.cover
        }
        detailsLoaded = true
    }

    fun loadEpisodes() {
        if (loadingEpisodes || episodes.isNotEmpty()) return
        val source = akwam ?: return
        loadingEpisodes = true
        scope.launch {
            // The chain's ceiling applies here too: the sheet knows its show, so it does not
            // search again, but a source that never answers must not leave it loading.
            val found = com.youssef.sukun.data.source.Streams.rowsFor(source, show)
            episodes = found?.episodes.orEmpty()
            loadingEpisodes = false
            if (episodes.isEmpty()) message = "لا توجد حلقات متاحة"
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.card
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.9f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(poster.ifEmpty { null }).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(112.dp, 168.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.fill)
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = show.title,
                        color = colors.ink,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (show.year > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(text = show.year.toString(), color = colors.mute, fontSize = 14.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        onClick = {
                            if (episodes.isEmpty()) loadEpisodes() else episodes.firstOrNull()?.let { first ->
                                if (!playing) {
                                    playing = true
                                    scope.launch {
                                        val stream = runCatching { akwam?.stream(show, first) }.getOrNull()
                                        playing = false
                                        if (stream == null) message = "تعذر التشغيل" else onPlay(stream.url, show.title)
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = colors.acc
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "مشاهدة",
                                color = androidx.compose.ui.graphics.Color.White,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }

            if (synopsis.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = synopsis,
                    color = colors.mute,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Start
                )
            } else if (detailsLoaded) {
                Spacer(Modifier.height(16.dp))
                Text(text = "لا يوجد وصف", color = colors.mute, fontSize = 14.sp)
            }

            if (loadingEpisodes) {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = colors.acc,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "جارٍ تحميل الحلقات", color = colors.mute, fontSize = 14.sp)
                }
            }

            if (episodes.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "الحلقات",
                    color = colors.ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    episodes.forEach { episode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.bg)
                                .tapClickable {
                                    if (playing) return@tapClickable
                                    playing = true
                                    message = null
                                    scope.launch {
                                        val stream = runCatching { akwam?.stream(show, episode) }.getOrNull()
                                        playing = false
                                        if (stream == null) {
                                            message = "تعذر تشغيل الحلقة"
                                        } else {
                                            onPlay(stream.url, show.title)
                                        }
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = colors.acc,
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
                            if (playing) {
                                CircularProgressIndicator(
                                    color = colors.mute,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            message?.let {
                Spacer(Modifier.height(10.dp))
                Text(text = it, color = colors.acc, fontSize = 13.sp)
            }
        }
    }
}
