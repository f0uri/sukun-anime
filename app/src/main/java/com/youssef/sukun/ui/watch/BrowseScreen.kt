package com.youssef.sukun.ui.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.youssef.sukun.data.source.ResolvedStream
import com.youssef.sukun.data.source.SourceEpisode
import com.youssef.sukun.data.source.SourceShow
import com.youssef.sukun.data.source.Sources
import com.youssef.sukun.data.source.StreamSource
import com.youssef.sukun.data.source.Streams
import com.youssef.sukun.ui.common.MediaGridCard
import com.youssef.sukun.ui.theme.naghmaColors
import kotlinx.coroutines.launch

/**
 * The catalogue, as posters. The app picks the source itself: no picker, no source name
 * anywhere, and a source that cannot answer is replaced by the next one without a word.
 */
@Composable
fun BrowseScreen(
    films: Boolean = false,
    onPlay: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onBrowserFallback: (String) -> Unit
) {
    val colors = naghmaColors()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<Pair<StreamSource, SourceShow>>>(emptyList()) }
    var episodes by remember { mutableStateOf<List<SourceEpisode>>(emptyList()) }
    var openShow by remember { mutableStateOf<Pair<StreamSource, SourceShow>?>(null) }
    // The listing behind the rows on screen, so a tap plays the row it came from instead of
    // searching for the show by title a second time.
    var heldListing by remember { mutableStateOf<Streams.EpisodeListing?>(null) }
    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }

    LaunchedEffect(films, retry) {
        loading = true
        message = null
        openShow = null
        episodes = emptyList()
        heldListing = null
        // The load itself lives in CatalogueLoad, so the rule it keeps - the screen always
        // leaves the loading state with a message - is covered by a test.
        val outcome = CatalogueLoad.run(if (films) Sources.filmSources else Sources.animeSources)
        entries = outcome.entries
        loading = false
        message = outcome.message
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        Spacer(Modifier.statusBarsPadding())
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.card)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (query.isEmpty()) {
                Text(text = "ابحث عن أنمي أو فيلم", color = colors.mute, fontSize = 15.sp)
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = colors.ink, fontSize = 15.sp),
                cursorBrush = SolidColor(colors.acc),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth()
            )
        }

        val show = openShow
        if (show != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "‹",
                    color = colors.acc,
                    fontSize = 24.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { openShow = null }
                        .padding(horizontal = 10.dp)
                )
                Text(
                    text = show.second.title,
                    color = colors.ink,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (episodes.isEmpty()) {
                Text(
                    text = "جارٍ تحميل الحلقات",
                    color = colors.mute,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
                items(episodes, key = { it.key }) { episode ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(colors.card)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                message = "جارٍ تجهيز الحلقة"
                                scope.launch {
                                    val resolved = runCatching {
                                        // The row's own key first: it came from this source and
                                        // carries what that source needs, so nothing has to be
                                        // searched for again on a tap.
                                        val held = heldListing
                                        if (held != null && held.sourceId == show.first.id) {
                                            Streams.playFrom(held, episode.number)
                                        } else if (show.first in Sources.streamSources) {
                                            Streams.forTitle(show.second.title, episode.number)
                                        } else {
                                            show.first.stream(show.second, episode)?.let {
                                                ResolvedStream(it.url, it.hls, it.quality, show.first.id, show.second.title)
                                            }
                                        }
                                    }.getOrNull()
                                    if (resolved == null) {
                                        // No page is ever opened for him: the site on screen
                                        // is the one thing he ruled out. The failure is a
                                        // line of our own text and nothing else.
                                        message = "تعذر تشغيل هذه الحلقة"
                                    } else {
                                        Playback.play(
                                            resolved.url,
                                            "${show.second.title} · ${episode.title}",
                                            resolved.quality
                                        )
                                        onPlay()
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(text = episode.title, color = colors.ink, fontSize = 15.sp)
                    }
                }
            }
        }
        else {
            if (loading) {
                Text(
                    text = "جارٍ التحميل",
                    color = colors.mute,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
            val filtered = entries.filter {
                query.isBlank() || it.second.title.contains(query, ignoreCase = true)
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 130.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                gridItems(filtered, key = { it.first.id + "|" + it.second.id }) { entry ->
                    MediaGridCard(
                        poster = entry.second.cover.ifEmpty { null },
                        title = entry.second.title,
                        subtitle = if (entry.second.year > 0) entry.second.year.toString() else null,
                        onClick = {
                            message = null
                            openShow = entry
                            episodes = emptyList()
                            heldListing = null
                            scope.launch {
                                // Through the chain's ceiling, not straight at the source: a
                                // read that never answers used to leave the panel waiting with
                                // no way to end.
                                val found = Streams.rowsFor(entry.first, entry.second)
                                heldListing = found
                                episodes = found?.episodes.orEmpty()
                                if (episodes.isEmpty()) message = "لا توجد حلقات متاحة"
                            }
                        }
                    )
                }
            }
        }

        val notice = message
        if (notice != null) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.card)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = notice, color = colors.ink, fontSize = 13.sp)
                    if (notice.startsWith("تعذر")) {
                        Text(
                            text = "إعادة المحاولة",
                            color = colors.acc,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { retry += 1 }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
