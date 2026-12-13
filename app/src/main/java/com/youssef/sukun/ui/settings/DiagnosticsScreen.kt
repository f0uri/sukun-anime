package com.youssef.sukun.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.sukun.data.net.NetLog
import com.youssef.sukun.ui.theme.IosFonts
import com.youssef.sukun.ui.theme.naghmaColors

/**
 * The last thirty network operations, with what each one answered. This is the page that
 * turns a report into data: URL, status, time, size, and the exception when there was one.
 */
@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    val colors = naghmaColors()
    val context = LocalContext.current
    val entries = remember { NetLog.snapshot() }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "التشخيص", color = colors.ink, fontSize = 20.sp, fontFamily = IosFonts)
            Text(
                text = "نسخ",
                color = colors.acc,
                fontSize = 14.sp,
                fontFamily = IosFonts,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.card)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        val clipboard =
                            context.getSystemService(android.content.ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(
                            android.content.ClipData.newPlainText("diagnostics", NetLog.asText())
                        )
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        if (entries.isEmpty()) {
            Text(
                text = "لا توجد عمليات بعد",
                color = colors.mute,
                fontSize = 14.sp,
                fontFamily = IosFonts,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp)) {
            items(entries) { entry ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.card)
                        .padding(12.dp)
                ) {
                    Column {
                        Text(
                            text = entry.url,
                            color = colors.ink,
                            fontSize = 12.sp,
                            fontFamily = IosFonts,
                            maxLines = 2
                        )
                        val line = buildString {
                            append(if (entry.status == 0) "—" else entry.status.toString())
                            append(" · ").append(entry.elapsedMs).append(" ms")
                            append(" · ").append(entry.bytes).append(" B")
                            append(" · ").append(entry.client)
                            if (entry.error.isNotEmpty()) append(" · ").append(entry.error)
                        }
                        Text(text = line, color = colors.mute, fontSize = 11.sp, fontFamily = IosFonts)
                    }
                }
            }
        }
        Text(
            text = "رجوع",
            color = colors.acc,
            fontSize = 14.sp,
            fontFamily = IosFonts,
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.card)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onBack() }
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}
