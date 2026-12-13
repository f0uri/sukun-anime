package com.youssef.sukun.ui.downloads

import androidx.compose.foundation.background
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.youssef.sukun.data.download.DownloadRecord
import com.youssef.sukun.data.download.DownloadState
import com.youssef.sukun.data.download.DownloadStore
import com.youssef.sukun.data.download.Downloader
import com.youssef.sukun.ui.theme.naghmaColors
import com.youssef.sukun.ui.theme.tapClickable

/**
 * What is on this device, read from disk so the screen opens in airplane mode.
 *
 * Every row is one file: poster, title, episode, size and state, with the actions that make
 * sense for that state. Nothing here talks to the network.
 */
@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onPlay: (DownloadRecord) -> Unit
) {
    val colors = naghmaColors()
    val context = LocalContext.current
    val records by DownloadStore.records.collectAsState()

    LaunchedEffect(Unit) { DownloadStore.init(context) }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        Spacer(Modifier.statusBarsPadding())
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "‹",
                color = colors.acc,
                fontSize = 26.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .tapClickable { onBack() }
                    .padding(horizontal = 10.dp)
            )
            Text(
                text = "التنزيلات",
                color = colors.ink,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (records.isEmpty()) {
            Text(
                text = "لا توجد تنزيلات",
                color = colors.mute,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
            )
        }

        LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            items(records, key = { it.key }) { record ->
                DownloadRow(
                    record = record,
                    onPlay = { onPlay(record) },
                    onCancel = { Downloader.cancel(context, record.key) },
                    onDelete = { DownloadStore.remove(record.key) },
                    onExport = { Downloader.exportToPublicDownloads(context, record) }
                )
            }
        }
    }
}

@Composable
private fun DownloadRow(
    record: DownloadRecord,
    onPlay: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit
) {
    val colors = naghmaColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(colors.card)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(record.poster.ifEmpty { null })
                    .build(),
                contentDescription = null,
                modifier = Modifier
                    .size(54.dp, 81.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.fill)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.showTitle,
                    color = colors.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = record.episodeTitle.ifEmpty { "الحلقة ${record.episodeNumber}" },
                    color = colors.mute,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stateLine(record),
                    color = if (record.state == DownloadState.FAILED) colors.acc else colors.mute,
                    fontSize = 12.sp
                )
            }
        }

        if (record.state == DownloadState.DOWNLOADING || record.state == DownloadState.QUEUED) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { record.fraction },
                color = colors.acc,
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp))
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            when (record.state) {
                DownloadState.DONE -> {
                    Action("تشغيل", colors.acc, onPlay)
                    if (Downloader.canExport()) Action("حفظ فالتنزيلات", colors.ink, onExport)
                    Action("حذف", colors.acc, onDelete)
                }
                DownloadState.FAILED -> {
                    Action("حذف", colors.acc, onDelete)
                }
                else -> Action("إلغاء", colors.acc, onCancel)
            }
        }
    }
}

@Composable
private fun Action(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Text(
        text = text,
        color = color,
        fontSize = 13.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .tapClickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 4.dp)
    )
}

private fun stateLine(record: DownloadRecord): String = when (record.state) {
    DownloadState.QUEUED -> "في الانتظار"
    DownloadState.DOWNLOADING -> {
        val percent = (record.fraction * 100).toInt()
        val done = megabytes(record.bytesDone)
        val total = if (record.bytesTotal > 0) " / " + megabytes(record.bytesTotal) else ""
        "جارٍ التنزيل " + percent + "% · " + done + total
    }
    DownloadState.PAUSED -> "متوقف"
    DownloadState.FAILED -> record.error.ifEmpty { "تعذر التنزيل" }
    DownloadState.DONE -> megabytes(record.bytesDone) + " · على الجهاز"
}

private fun megabytes(bytes: Long): String =
    if (bytes >= 1024L * 1024L) (bytes / (1024L * 1024L)).toString() + " MB"
    else (bytes / 1024L).toString() + " KB"
