package com.youssef.naghma.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.naghma.NaghmaViewModel
import com.youssef.naghma.data.HistoryItem
import com.youssef.naghma.ui.components.CoverArt
import com.youssef.naghma.ui.components.IosChip
import com.youssef.naghma.ui.components.IosIconButton
import com.youssef.naghma.ui.components.glassyPress
import com.youssef.naghma.ui.theme.IosColors
import com.youssef.naghma.ui.theme.IosFonts
import com.youssef.naghma.util.formatDate

/** Library tab, copied from the user's HTML design: search pill, filter chips, rows. */
@Composable
fun LibraryScreen(viewModel: NaghmaViewModel) {
    val history by viewModel.history.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val favOnly by viewModel.favOnly.collectAsState()
    val sortMode by viewModel.sortMode.collectAsState()
    val playingItem by viewModel.playingItem.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val error by viewModel.error.collectAsState()
    val errorInteraction = remember { MutableInteractionSource() }

    val sortLabels = listOf("الأحدث", "الاسم", "الأقدم")
    val filtered = remember(history, query, favOnly, sortMode) {
        var list = history
        if (favOnly) list = list.filter { it.favorite }
        val q = query.trim()
        if (q.isNotEmpty()) {
            list = list.filter { it.title.contains(q, ignoreCase = true) }
        }
        when (sortMode) {
            1 -> list.sortedBy { it.title }
            2 -> list.sortedBy { it.dateMillis }
            else -> list.sortedByDescending { it.dateMillis }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = 34.dp, bottom = 230.dp)
    ) {
        // Title, mirroring the home tab: with it, the rows start below
        // the search + chips, level with the home tab's artwork card
        // instead of crowding the top of the screen.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "المكتبة",
                fontSize = 34.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = IosFonts,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Search pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = viewModel::setSearchQuery,
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 17.sp,
                    fontFamily = IosFonts
                ),
                singleLine = true,
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            text = "ابحث في المكتبة",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontSize = 17.sp,
                            fontFamily = IosFonts
                        )
                    }
                    inner()
                }
            )
        }

        // Chips
        Row(modifier = Modifier.padding(top = 12.dp, bottom = 16.dp)) {
            IosChip(
                text = "المفضلة",
                selected = favOnly,
                onClick = { viewModel.setFavOnly(!favOnly) }
            )
            Spacer(modifier = Modifier.width(8.dp))
            IosChip(
                text = "الترتيب: ${sortLabels[sortMode]}",
                selected = false,
                onClick = { viewModel.setSortMode((sortMode + 1) % 3) }
            )
        }

        // With the title above, the rows now start at ~235dp, inside the
        // home tab's artwork-card band (169-399dp) — level with the home
        // screen's boxes instead of crowding the top under the chips.
        Spacer(modifier = Modifier.height(28.dp))

        // Playback / file errors must be visible here too (the home screen
        // is the only other place that shows them).
        if (error.isNotEmpty()) {
            Text(
                text = error,
                color = IosColors.Accent,
                fontSize = 15.sp,
                fontFamily = IosFonts,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .glassyPress(RoundedCornerShape(8.dp), errorInteraction) {
                        viewModel.clearError()
                    }
            )
        }

        if (filtered.isEmpty()) {
            Text(
                text = if (history.isEmpty())
                    "لا توجد ملفات بعد.\nابدأ بلصق رابط في صفحة التنزيل."
                else "لا توجد نتائج.",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                fontSize = 17.sp,
                fontFamily = IosFonts,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 60.dp)
            )
        } else {
            LazyColumn {
                items(filtered, key = { it.id }) { item ->
                    LibraryRow(
                        item = item,
                        isPlaying = playingItem?.id == item.id && isPlaying,
                        onPlay = { viewModel.playItem(item) },
                        onToggleFavorite = { viewModel.toggleFavorite(item.id) },
                        onDelete = { viewModel.deleteHistory(item.id) }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(
    item: HistoryItem,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoverArt(title = item.title, thumbnailUrl = "", size = 56.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = IosFonts,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${formatDate(item.dateMillis)} · M4A",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                fontFamily = IosFonts,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // The three actions sit in one aligned group: equal 40dp targets,
        // equal gaps, vertically centred — not scattered at odd positions.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center
            ) {
                IosIconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (item.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = "مفضلة",
                        tint = if (item.favorite) IosColors.Accent
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center
            ) {
                IosIconButton(onClick = onPlay) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(IosColors.Accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "تشغيل",
                            tint = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center
            ) {
                IosIconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "حذف",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
