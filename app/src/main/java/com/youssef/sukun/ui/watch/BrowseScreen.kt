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
import com.youssef.sukun.ui.theme.NaghmaImageCard
import com.youssef.sukun.ui.theme.naghmaColors
import kotlinx.coroutines.launch

/**
 * The catalogue, as posters. The app picks the source itself: no picker, no source name
 * anywhere, and a source that cannot answer is replaced by the next one without a word.
 */
@Composable
fun BrowseScreen(
    onPlay: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onBrowserFallback: (String) -> Unit
) {
    val colors = naghmaColors()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var section by remember { mutableStateOf(0) }
    var entries by remember { mutableStateOf<List<Pair<StreamSource, SourceShow>>>(emptyList()) }
    var episodes by remember { mutableStateOf<List<SourceEpisode>>(emptyList()) }
    var openShow by remember { mutableStateOf<Pair<StreamSource, SourceShow>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }

    LaunchedEffect(section, retry) {
        loading = true
        message = null
        openShow = null
        episodes = emptyList()
        val loaded = ArrayList<Pair<StreamSource, SourceShow>>()
        var failed = false
        val wanted = if (section == 0) Sources.animeSources else Sources.filmSources
        try {
            for (source in wanted) {
                if (source.browserOnly) continue
                // Every source call is bounded and cannot throw past this point, so the
                // loading state always resolves, whatever the site answers.
                val shows = runCatching {
                    kotlinx.coroutines.withTimeout(20000L) { source.catalogue() }
                }.getOrNull()
                if (shows == null) {
                    failed = true
                    continue
                }
                // A title with no released episode yet is not shown at all.
                shows.filter { it.episodes > 0 }.forEach { loaded.add(source to it) }
            }
            entries = com.youssef.sukun.data.source.Catalogue.merge(loaded)
        } catch (t: Throwable) {
            entries = emptyList()
            failed = true
        } finally {
            loading = false
            message = when {
                loaded.isNotEmpty() -> null
                failed && section == 1 -> "تعذر تحميل الأفلام"
                failed -> "تعذر تحميل الأنمي"
                else -> "لا يوجد شيء هنا"
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        Spacer(Modifier.statusBarsPadding())
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("أنمي", "أفلام ومسلسلات").forEachIndexed { index, label ->
                val selected = index == section
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) colors.acc else colors.card)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { section = index }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) colors.on else colors.ink,
                        fontSize = 14.sp
                    )
                }
            }
        }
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
                                        if (show.first in Sources.animeSources) {
                                            Streams.forTitle(show.second.title, episode.number)
                                        } else {
                                            show.first.stream(show.second, episode)?.let {
                                                ResolvedStream(it.url, it.hls, it.quality, show.first.id, show.second.title)
                                            }
                                        }
                                    }.getOrNull()
                                    if (resolved == null) {
                                        // Last resort: the browser path, silently. Only
                                        // if that fails too does the failure text show.
                                        message = "جارٍ تجهيز الحلقة"
                                        onBrowserFallback(show.second.title)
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
                    Column {
                        NaghmaImageCard(
                            imageUrl = entry.second.cover,
                            title = entry.second.title,
                            onClick = {
                                message = null
                                openShow = entry
                                episodes = emptyList()
                                scope.launch {
                                    val list = runCatching { entry.first.episodes(entry.second) }
                                        .getOrDefault(emptyList())
                                    episodes = list
                                    if (list.isEmpty()) message = "لا توجد حلقات متاحة"
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = entry.second.title,
                            color = colors.ink,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
