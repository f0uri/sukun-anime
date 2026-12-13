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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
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
import com.youssef.sukun.data.source.SourceEpisode
import com.youssef.sukun.data.source.SourceShow
import com.youssef.sukun.data.source.Sources
import com.youssef.sukun.data.source.Streams
import com.youssef.sukun.data.source.StreamSource
import com.youssef.sukun.ui.theme.naghmaColors
import kotlinx.coroutines.launch

/**
 * The catalogue of whichever source is picked. Everything here is plain HTTP: no browser
 * is involved, and the player only receives the address the source handed back.
 */
@Composable
fun BrowseScreen(onPlay: () -> Unit, onOpenBrowser: (String) -> Unit) {
    val colors = naghmaColors()
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<StreamSource>(Sources.default) }
    var query by remember { mutableStateOf("") }
    var shows by remember { mutableStateOf<List<SourceShow>>(emptyList()) }
    var episodes by remember { mutableStateOf<List<SourceEpisode>>(emptyList()) }
    var openShow by remember { mutableStateOf<SourceShow?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(source) {
        if (source.browserOnly) return@LaunchedEffect
        loading = true
        failed = false
        val list = runCatching { source.catalogue() }.getOrDefault(emptyList())
        shows = list
        loading = false
        failed = list.isEmpty()
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        Spacer(Modifier.statusBarsPadding())
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Sources.all.forEach { candidate ->
                val selected = candidate.id == source.id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) colors.acc else colors.fill)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            source = candidate
                            openShow = null
                            episodes = emptyList()
                            if (candidate.browserOnly) onOpenBrowser(candidate.searchUrl(""))
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = candidate.label,
                        color = if (selected) colors.on else colors.ink,
                        fontSize = 13.sp
                    )
                }
            }
        }

        val show = openShow
        if (show != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "‹",
                    color = colors.acc,
                    fontSize = 22.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { openShow = null }
                        .padding(horizontal = 10.dp)
                )
                Text(
                    text = show.title,
                    color = colors.ink,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
                items(episodes) { episode ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 3.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.card)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                scope.launch {
                                    // The chain decides: anime4up first, snoanime as the
                                    // floor. A source that cannot answer is skipped silently.
                                    val resolved = runCatching {
                                        if (source in Sources.animeSources) {
                                            Streams.forTitle(show.title, episode.number)
                                        } else {
                                            source.stream(show, episode)?.let {
                                                com.youssef.sukun.data.source.ResolvedStream(
                                                    it.url, it.hls, it.quality, source.id, show.title
                                                )
                                            }
                                        }
                                    }.getOrNull()
                                    if (resolved == null) {
                                        failed = true
                                    } else {
                                        Playback.play(
                                            resolved.url,
                                            "${show.title} · ${episode.title}",
                                            resolved.quality
                                        )
                                        onPlay()
                                    }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(text = episode.title, color = colors.ink, fontSize = 15.sp)
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.card)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                if (query.isEmpty()) {
                    Text(text = "ابحث عن أنمي", color = colors.mute, fontSize = 15.sp)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = colors.ink, fontSize = 15.sp),
                    cursorBrush = SolidColor(colors.acc),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {}),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (loading) {
                Text(
                    text = "جارٍ التحميل",
                    color = colors.mute,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }
            val filtered = shows.filter { query.isBlank() || it.title.contains(query, true) }
            LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
                items(filtered) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.card)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                scope.launch {
                                    loading = true
                                    val list = runCatching { source.episodes(entry) }.getOrDefault(emptyList())
                                    episodes = list
                                    openShow = entry
                                    loading = false
                                    failed = list.isEmpty()
                                }
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = entry.cover,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.fill)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                color = colors.ink,
                                fontSize = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = listOfNotNull(
                                entry.year.takeIf { it > 0 }?.toString(),
                                entry.episodes.takeIf { it > 0 }?.let { "$it حلقة" }
                            ).joinToString(" · ")
                            if (meta.isNotEmpty()) {
                                Text(text = meta, color = colors.mute, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        if (failed) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.card)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(text = "لا يوجد شيء هنا", color = colors.ink, fontSize = 13.sp)
            }
        }
    }
}
