package com.youssef.naghma.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextDirection
import com.youssef.naghma.NaghmaViewModel
import com.youssef.naghma.ui.components.CoverArt
import com.youssef.naghma.ui.components.IosCtaButton
import com.youssef.naghma.ui.components.IosIconButton
import com.youssef.naghma.ui.components.IosRow
import com.youssef.naghma.ui.components.IosSectionHeader
import com.youssef.naghma.ui.components.glassyPress
import com.youssef.naghma.ui.theme.IosColors
import com.youssef.naghma.ui.theme.IosFonts
import com.youssef.naghma.ui.theme.hueGradient
import com.youssef.naghma.util.isYouTubeUrl
import kotlinx.coroutines.delay

/** Formats seconds as m:ss, like the HTML's tm(). */
fun formatDuration(seconds: Long): String {
    if (seconds <= 0) return "—"
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

/**
 * Home tab, copied from the user's HTML design: big title + theme toggle,
 * pill paste bar, artwork, meta, info group, red pill CTA.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: NaghmaViewModel,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val urlInput by viewModel.urlInput.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val currentVideo by viewModel.currentVideo.collectAsState()
    val error by viewModel.error.collectAsState()
    val downloading by viewModel.downloading.collectAsState()
    val progress by viewModel.progress.collectAsState()
    val downloadStarted by viewModel.downloadStarted.collectAsState()
    val autoDownload by viewModel.autoDownload.collectAsState()
    val previewPlaying by viewModel.previewPlaying.collectAsState()
    val previewTitle by viewModel.previewTitle.collectAsState()
    var showFormatSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()
    val pasteInteraction = remember { MutableInteractionSource() }
    // Local copy: `currentVideo` is a delegated property (collectAsState) and
    // cannot be smart-cast, so capture it once and use `video` everywhere.
    val video = currentVideo

    // Auto-fetch info when a valid URL appears (HTML debounces input by 350ms).
    var lastAutoLoadedUrl by remember { mutableStateOf("") }
    LaunchedEffect(urlInput) {
        delay(350)
        val url = urlInput.trim()
        if (url.isNotEmpty() && url != lastAutoLoadedUrl && isYouTubeUrl(url)) {
            lastAutoLoadedUrl = url
            viewModel.loadVideo()
        }
    }
    // Auto-download after the info arrives, when the setting is on.
    LaunchedEffect(currentVideo, autoDownload) {
        if (currentVideo != null && autoDownload && !downloading && !downloadStarted) {
            viewModel.startDownload()
        }
    }

    val artScale by animateFloatAsState(
        targetValue = if (currentVideo != null) 1.02f else 1f,
        animationSpec = spring(stiffness = 300f, dampingRatio = 0.7f),
        label = "artScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 34.dp, bottom = 230.dp)
    ) {
        // Top: title + theme toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "تنزيل الصوت",
                fontSize = 34.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = IosFonts,
                modifier = Modifier.weight(1f)
            )
            IosIconButton(onClick = onToggleTheme) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (darkTheme) Icons.Filled.WbSunny else Icons.Filled.DarkMode,
                        contentDescription = "تغيير المظهر",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Pill paste bar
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
                imageVector = Icons.Filled.Link,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            BasicTextField(
                value = urlInput,
                onValueChange = viewModel::setUrl,
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 17.sp,
                    fontFamily = IosFonts,
                    textDirection = TextDirection.Ltr
                ),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                decorationBox = { inner ->
                    if (urlInput.isEmpty()) {
                        Text(
                            text = "الصق رابط يوتيوب",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontSize = 17.sp,
                            fontFamily = IosFonts
                        )
                    }
                    inner()
                }
            )
            Text(
                text = if (urlInput.isEmpty()) "لصق" else "مسح",
                color = IosColors.Accent,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = IosFonts,
                modifier = Modifier
                    .glassyPress(RoundedCornerShape(8.dp), pasteInteraction) {
                        if (urlInput.isEmpty()) viewModel.pasteFromClipboard()
                        else viewModel.clearInput()
                    }
                    .padding(start = 6.dp, top = 6.dp, bottom = 6.dp)
            )
        }
        if (error.isNotEmpty()) {
            Text(
                text = error,
                color = IosColors.Accent,
                fontSize = 14.sp,
                fontFamily = IosFonts,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp)
            )
        }

        // Artwork
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 26.dp, bottom = 22.dp),
            contentAlignment = Alignment.Center
        ) {
            val artSize = minOf(maxWidth * 0.72f, 290.dp)
            Box(
                modifier = Modifier
                    .size(artSize)
                    .graphicsLayer(scaleX = artScale, scaleY = artScale)
                    .clip(RoundedCornerShape(30.dp))
                    .then(
                        if (video != null) Modifier.background(hueGradient(video.title))
                        else Modifier.background(
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (video != null && video.thumbnailUrl.isNotEmpty()) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(artSize)
                            .clip(RoundedCornerShape(30.dp)),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(64.dp)
                    )
                }
                // Preview: play / listen before downloading.
                if (video != null) {
                    val previewing = previewPlaying && previewTitle == video.title
                    IosIconButton(onClick = viewModel::playPreview) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .shadow(8.dp, CircleShape)
                                .clip(CircleShape)
                                .background(IosColors.Accent.copy(alpha = 0.92f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (previewing) Icons.Filled.Pause
                                    else Icons.Filled.PlayArrow,
                                contentDescription = "استمع قبل التنزيل",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            }
        }

        // Meta
        Text(
            text = currentVideo?.title ?: "لم يتم اختيار مقطع",
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = IosFonts,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = when {
                loading -> "جارٍ جلب المعلومات…"
                currentVideo != null -> "جاهز للتنزيل"
                else -> "الصق رابط فيديو للبدء"
            },
            fontSize = 17.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            fontFamily = IosFonts,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 22.dp)
        )

        // Info group
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            IosRow(
                label = "الصيغة",
                value = "M4A · AAC",
                onClick = { showFormatSheet = true },
                trailing = {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
            IosRow(
                label = "المدة",
                value = currentVideo?.let { formatDuration(it.durationSeconds) } ?: "—",
                showDivider = true
            )
            IosRow(
                label = "الحجم التقريبي",
                value = "—",
                showDivider = true
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // CTA
        IosCtaButton(
            text = when {
                downloading -> "جارٍ التنزيل $progress%"
                downloadStarted -> "تم الحفظ في المكتبة"
                loading -> "جارٍ جلب المعلومات…"
                else -> "تنزيل الصوت"
            },
            enabled = !loading && (currentVideo != null || urlInput.isNotBlank()),
            progress = if (downloading) progress / 100f else -1f,
            onClick = {
                when {
                    downloadStarted -> {
                        viewModel.dismissDownloaded()
                        viewModel.clearInput()
                    }
                    currentVideo != null -> viewModel.startDownload()
                    else -> viewModel.loadVideo()
                }
            }
        )

        // Queue (current download)
        if (downloading && video != null) {
            IosSectionHeader("قيد التنزيل")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CoverArt(
                        title = video.title,
                        thumbnailUrl = video.thumbnailUrl,
                        size = 56.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video.title,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = IosFonts,
                            maxLines = 1
                        )
                        Text(
                            text = "$progress%",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontFamily = IosFonts
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((progress / 100f).coerceIn(0f, 1f))
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(IosColors.Accent)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IosIconButton(onClick = viewModel::cancelDownload) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "إلغاء",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }

    // Format sheet
    if (showFormatSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFormatSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(width = 38.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
                )
            }
        ) {
            Text(
                text = "الصيغة",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = IosFonts,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                FormatOption(
                    name = "MP3 · 320",
                    desc = "أعلى جودة · 8.4 MB",
                    selected = false,
                    enabled = false,
                    onClick = {}
                )
                FormatOption(
                    name = "MP3 · 128",
                    desc = "حجم أصغر · 3.4 MB",
                    selected = false,
                    enabled = false,
                    onClick = {},
                    showDivider = true
                )
                FormatOption(
                    name = "M4A · AAC",
                    desc = "جودة عالية بحجم صغير · 4.1 MB",
                    selected = true,
                    enabled = true,
                    onClick = { showFormatSheet = false },
                    showDivider = true
                )
            }
        }
    }
}

@Composable
private fun FormatOption(
    name: String,
    desc: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    showDivider: Boolean = false
) {
    val optionInteraction = remember { MutableInteractionSource() }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp)
                    .height(0.5.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (enabled) Modifier.glassyPress(
                        RoundedCornerShape(12.dp),
                        optionInteraction,
                        onClick = onClick
                    ) else Modifier
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = IosFonts,
                        color = if (enabled) Color.Unspecified
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    )
                    if (!enabled) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "قريباً",
                            fontSize = 12.sp,
                            color = IosColors.Accent,
                            fontFamily = IosFonts
                        )
                    }
                }
                Text(
                    text = desc,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    fontFamily = IosFonts
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = IosColors.Accent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
