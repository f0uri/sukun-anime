package com.youssef.sukun.ui.watch

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.youssef.sukun.data.net.NetLog
import com.youssef.sukun.ui.theme.naghmaColors
import com.youssef.sukun.ui.theme.tapClickable
import kotlinx.coroutines.delay

/**
 * The player, built to the approved mockups.
 *
 * Landscape, video behind everything with 20dp gutters. Resting: nothing but the frame and a
 * 2dp progress capsule 8dp above the bottom edge, filling from the right. One tap brings the
 * controls: the exit circle and the fullscreen toggle at the top start (the right in RTL),
 * the title pill beside them, the play button dead centre, the two ten-second circles 92dp
 * either side with the advance on the LEFT because the transport is mirrored, the scrubber
 * 46dp up, the total at the left end and the elapsed at the right, and the pills at the
 * bottom start.
 *
 * Portrait keeps the 16:9 frame at the top on black with the exit button over it and the
 * controls in a floating card below it, as the mockup shows.
 */
private enum class Panel { SPEED, QUALITY }

@Composable
fun PlayerScreen(onClose: () -> Unit) {
    val colors = naghmaColors()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val configuration = LocalConfiguration.current
    val landscape = configuration.screenWidthDp > configuration.screenHeightDp

    val playing by Playback.playing.collectAsState()
    val position by Playback.position.collectAsState()
    val duration by Playback.duration.collectAsState()
    val buffering by Playback.buffering.collectAsState()
    val failed by Playback.failed.collectAsState()
    val title by Playback.title.collectAsState()
    val speed by Playback.speed.collectAsState()
    val maxHeight by Playback.maxHeight.collectAsState()
    val videoHeight by Playback.videoHeight.collectAsState()
    val videoWidth by Playback.videoWidth.collectAsState()
    val episodeNumber by Playback.episodeNumber.collectAsState()
    val showTitle by Playback.showTitle.collectAsState()

    var controls by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf<Panel?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var dragStartFraction by remember { mutableStateOf(0f) }
    var barWidth by remember { mutableStateOf(1f) }
    var skipAccum by remember { mutableStateOf(0) }
    var skipLeft by remember { mutableStateOf(false) }

    // The controls are transparent for the first 120ms after the frame appears, then fade
    // in, so no half-drawn control is ever seen over the first picture.
    LaunchedEffect(Unit) {
        delay(120)
        controls = true
    }

    // Landscape by itself when playback starts; back to the device's own choice on the way out.
    DisposableEffect(Unit) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }

    LaunchedEffect(Unit) {
        while (true) {
            Playback.tick()
            delay(400)
        }
    }

    // Hide four seconds after the last touch, never while paused, dragging or a panel is open.
    LaunchedEffect(controls, playing, dragging, panel, skipAccum) {
        if (controls && playing && !dragging && panel == null && skipAccum == 0) {
            delay(4000)
            controls = false
        }
    }

    // The skip confirmation: +10 on the first tap, +20 and +30 while the taps keep coming,
    // then it commits as one seek of that many seconds.
    LaunchedEffect(skipAccum, skipLeft) {
        if (skipAccum == 0) return@LaunchedEffect
        delay(800)
        Playback.seekBy(if (skipLeft) -skipAccum else skipAccum)
        skipAccum = 0
    }

    val controlsAlpha by animateFloatAsState(
        targetValue = if (controls || dragging || panel != null) 1f else 0f,
        animationSpec = tween(durationMillis = if (controls) 160 else 200),
        label = "controls"
    )

    val panelWidth = 300.dp
    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Row(modifier = Modifier.fillMaxSize()) {
            // The frame reflows to the remaining width while a panel is open, and keeps playing.
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(1f)
            ) {
                VideoSurface(
                    videoWidth = videoWidth,
                    videoHeight = videoHeight,
                    modifier = Modifier.fillMaxSize()
                )
                // Loading is a circle in the middle of the frame, and nothing else.
                if (buffering && !failed) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center).size(44.dp),
                        color = colors.acc,
                        strokeWidth = 3.dp
                    )
                }
                // Resting progress: 2dp capsule, 20dp gutters, 8dp above the bottom edge,
                // filling from the right.
                if (duration > 0) {
                    val fraction = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .fillMaxWidth(fraction)
                                .background(colors.acc)
                        )
                    }
                }
            }
            if (panel != null && landscape) {
                PanelColumn(
                    panel = panel!!,
                    speed = speed,
                    maxHeight = maxHeight,
                    videoHeight = videoHeight,
                    onSpeed = {
                        Playback.setSpeed(it)
                        panel = null
                    },
                    onQuality = {
                        Playback.setMaxHeight(it)
                        panel = null
                    },
                    width = panelWidth
                )
            }
        }

        // Tap anywhere on the frame to bring the controls, tap again to send them away.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(end = if (panel != null && landscape) panelWidth else 0.dp)
                .pointerInputToggle { controls = !controls }
        )

        if (controlsAlpha > 0f) {
            ControlsOverlay(
                alpha = controlsAlpha,
                landscape = landscape,
                title = title,
                showTitle = showTitle,
                episodeNumber = episodeNumber,
                playing = playing,
                buffering = buffering,
                failed = failed,
                position = position,
                duration = duration,
                speed = speed,
                maxHeight = maxHeight,
                videoHeight = videoHeight,
                dragging = dragging,
                dragFraction = dragFraction,
                dragStartFraction = dragStartFraction,
                skipAccum = skipAccum,
                skipLeft = skipLeft,
                onClose = {
                    Playback.close()
                    onClose()
                },
                onTogglePlay = { Playback.toggle() },
                onSkip = { seconds ->
                    val left = seconds > 0
                    skipLeft = left
                    skipAccum = if (skipAccum == 0) 10 else (skipAccum + 10).coerceAtMost(30)
                },
                onToggleFullscreen = {
                    val goingPortrait = landscape
                    activity?.requestedOrientation = if (goingPortrait) {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                },
                onOpenSpeed = { panel = if (panel == Panel.SPEED) null else Panel.SPEED },
                onOpenQuality = { panel = if (panel == Panel.QUALITY) null else Panel.QUALITY },
                onBarWidth = { barWidth = it },
                onDragStart = { fraction ->
                    dragging = true
                    dragStartFraction = fraction
                    dragFraction = fraction
                },
                onDrag = { fraction -> dragFraction = fraction },
                onDragEnd = {
                    dragFraction?.let { Playback.seekTo(it) }
                    dragging = false
                    dragFraction = null
                },
                barWidthPx = barWidth
            )
        }
    }
}

/** The frame itself: the engine writes into this TextureView and nothing sits in between. */
@Composable
private fun VideoSurface(videoWidth: Int, videoHeight: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val ratio = if (videoWidth > 0 && videoHeight > 0) {
            videoWidth.toFloat() / videoHeight.toFloat()
        } else {
            16f / 9f
        }
        val maxRatio = constraints.maxWidth.toFloat() / constraints.maxHeight.toFloat()
        val fitted = if (ratio >= maxRatio) Modifier.fillMaxWidth() else Modifier.fillMaxHeight()
        val texture = remember {
            android.view.TextureView(context).apply {
                surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(
                        surface: android.graphics.SurfaceTexture,
                        width: Int,
                        height: Int
                    ) {
                        NetLog.note("player: texture available " + width + "x" + height)
                        Playback.attachSurface(this@apply)
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surface: android.graphics.SurfaceTexture,
                        width: Int,
                        height: Int
                    ) {
                        NetLog.note("player: texture sized " + width + "x" + height)
                    }

                    override fun onSurfaceTextureDestroyed(
                        surface: android.graphics.SurfaceTexture
                    ): Boolean {
                        Playback.detachSurface()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: android.graphics.SurfaceTexture) = Unit
                }
            }
        }
        DisposableEffect(texture) {
            onDispose { Playback.detachSurface() }
        }
        AndroidView(factory = { texture }, modifier = fitted.aspectRatio(ratio))
    }
}

@Composable
private fun ControlsOverlay(
    alpha: Float,
    landscape: Boolean,
    title: String,
    showTitle: String,
    episodeNumber: Int,
    playing: Boolean,
    buffering: Boolean,
    failed: Boolean,
    position: Long,
    duration: Long,
    speed: Float,
    maxHeight: Int,
    videoHeight: Int,
    dragging: Boolean,
    dragFraction: Float?,
    dragStartFraction: Float,
    skipAccum: Int,
    skipLeft: Boolean,
    onClose: () -> Unit,
    onTogglePlay: () -> Unit,
    onSkip: (Int) -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenQuality: () -> Unit,
    onBarWidth: (Float) -> Unit,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    barWidthPx: Float
) {
    val colors = naghmaColors()
    val shownPosition = if (dragging && dragFraction != null) {
        (dragFraction * duration).toLong()
    } else {
        position
    }
    Box(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        // Top start: exit, fullscreen, title pill.
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircleControl(size = 44, alpha = alpha, onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            CircleControl(size = 44, alpha = alpha, onClick = onToggleFullscreen) {
                FullscreenGlyph(leaving = landscape)
            }
            val label = when {
                showTitle.isBlank() -> title
                episodeNumber > 0 -> showTitle + " · الحلقة " + episodeNumber
                else -> showTitle
            }
            if (label.isNotBlank()) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Centre: play, with the mirrored ten-second circles 92dp either side.
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The transport is mirrored: forward is the LEFT circle, back is the right one.
            SkipControl(left = true, accumulated = if (skipLeft) skipAccum else 0, alpha = alpha) {
                onSkip(10)
            }
            Spacer(Modifier.width(28.dp))
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(colors.acc.copy(alpha = alpha))
                    .tapClickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                if (buffering && !failed) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(30.dp),
                        color = Color.White,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Spacer(Modifier.width(28.dp))
            SkipControl(left = false, accumulated = if (!skipLeft) skipAccum else 0, alpha = alpha) {
                onSkip(-10)
            }
        }

        // Bottom: pills, then the scrubber, then the times at its two ends.
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(text = "ترجمة", alpha = alpha)
                Pill(text = (if (videoHeight > 0) videoHeight else maxHeight).toString() + "p", alpha = alpha, onClick = onOpenQuality)
                Pill(text = "×" + trimmedSpeed(speed), alpha = alpha, onClick = onOpenSpeed)
            }
            Spacer(Modifier.height(12.dp))
            Scrubber(
                fraction = if (duration > 0) (shownPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f,
                startFraction = dragStartFraction,
                dragging = dragging,
                bubble = if (dragging && dragFraction != null) {
                    clock(shownPosition) + "  " + deltaText(shownPosition - position)
                } else null,
                onWidth = onBarWidth,
                onDragStart = onDragStart,
                onDrag = onDrag,
                onDragEnd = onDragEnd,
                barWidthPx = barWidthPx
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = clock(duration), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                Text(
                    text = if (failed) "تعذر التشغيل" else clock(shownPosition),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@Composable
private fun Scrubber(
    fraction: Float,
    startFraction: Float,
    dragging: Boolean,
    bubble: String?,
    onWidth: (Float) -> Unit,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    barWidthPx: Float
) {
    val colors = naghmaColors()
    val trackHeight by animateFloatAsState(
        targetValue = if (dragging) 8f else 4f,
        animationSpec = tween(durationMillis = 120),
        label = "track"
    )
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .onSizeChanged { onWidth(it.width.toFloat()) }
            .pointerInputScrub(
                barWidthPx = barWidthPx,
                onStart = onDragStart,
                onMove = onDrag,
                onEnd = onDragEnd
            )
    ) {
        val thumb = 18.dp
        val travel = if (maxWidth > thumb) maxWidth - thumb else 0.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight.dp)
                .align(Alignment.CenterStart)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.22f))
        )
        // The tick where the drag started.
        if (dragging) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(startFraction)
                    .height(2.dp)
                    .align(Alignment.CenterStart)
                    .background(Color.White.copy(alpha = 0.5f))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(trackHeight.dp)
                .align(Alignment.CenterStart)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.acc)
        )
        Box(
            modifier = Modifier
                .offset(x = travel * fraction)
                .size(if (dragging) thumb else 12.dp)
                .align(Alignment.CenterStart)
                .clip(CircleShape)
                .background(colors.acc.copy(alpha = if (dragging) 0.35f else 0f))
                .padding(if (dragging) 3.dp else 2.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
        if (bubble != null) {
            Text(
                text = bubble,
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-26).dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun Pill(text: String, alpha: Float, onClick: (() -> Unit)? = null) {
    val action = onClick
    Text(
        text = text,
        color = Color.White,
        fontSize = 12.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.14f * alpha))
            .then(if (action != null) Modifier.tapClickable { action() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

/** The fullscreen toggle's own mark: four brackets, out to fill and in to leave. */
@Composable
private fun FullscreenGlyph(leaving: Boolean) {
    androidx.compose.foundation.Canvas(modifier = Modifier.size(22.dp)) {
        val arm = size.minDimension * 0.32f
        val stroke = size.minDimension * 0.085f
        val inset = if (leaving) arm else 0f
        val corners = listOf(
            androidx.compose.ui.geometry.Offset(inset, inset),
            androidx.compose.ui.geometry.Offset(size.width - inset, inset),
            androidx.compose.ui.geometry.Offset(inset, size.height - inset),
            androidx.compose.ui.geometry.Offset(size.width - inset, size.height - inset)
        )
        for (corner in corners) {
            val dx = if (corner.x < size.width / 2f) arm else -arm
            val dy = if (corner.y < size.height / 2f) arm else -arm
            drawLine(
                color = Color.White,
                start = corner,
                end = androidx.compose.ui.geometry.Offset(corner.x + dx, corner.y),
                strokeWidth = stroke,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
            drawLine(
                color = Color.White,
                start = corner,
                end = androidx.compose.ui.geometry.Offset(corner.x, corner.y + dy),
                strokeWidth = stroke,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        }
    }
}

@Composable
private fun CircleControl(
    size: Int,
    alpha: Float,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.35f * alpha))
            .tapClickable { onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun SkipControl(left: Boolean, accumulated: Int, alpha: Float, onClick: () -> Unit) {
    val size = if (accumulated > 0) 96 else 56
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.35f * alpha))
            .tapClickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (left) "‹‹" else "››",
                color = Color.White,
                fontSize = if (accumulated > 0) 26.sp else 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (accumulated > 0) "+" + accumulated else "10",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = if (accumulated > 0) 13.sp else 10.sp
            )
        }
    }
}

@Composable
private fun PanelColumn(
    panel: Panel,
    speed: Float,
    maxHeight: Int,
    videoHeight: Int,
    onSpeed: (Float) -> Unit,
    onQuality: (Int) -> Unit,
    width: androidx.compose.ui.unit.Dp
) {
    val colors = naghmaColors()
    Column(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .background(colors.card)
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        Text(
            text = if (panel == Panel.SPEED) "السرعة" else "الجودة",
            color = colors.ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(10.dp))
        if (panel == Panel.SPEED) {
            listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                PanelRow(
                    label = "×" + trimmedSpeed(value),
                    selected = kotlin.math.abs(value - speed) < 0.01f,
                    onClick = { onSpeed(value) }
                )
            }
        } else {
            PanelRow(label = "تلقائي", selected = maxHeight <= 0, onClick = { onQuality(0) })
            listOf(1080, 720, 480, 360).forEach { value ->
                PanelRow(
                    label = value.toString() + "p",
                    selected = maxHeight == value,
                    onClick = { onQuality(value) }
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "الدقة الحقيقية: " + (if (videoHeight > 0) videoHeight.toString() + "p" else "غير معروفة"),
                color = colors.mute,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun PanelRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = naghmaColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.acc.copy(alpha = 0.18f) else Color.Transparent)
            .tapClickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = if (selected) colors.acc else colors.ink, fontSize = 14.sp)
        if (selected) Text(text = "✓", color = colors.acc, fontSize = 14.sp)
    }
}

private fun Modifier.pointerInputToggle(onTap: () -> Unit): Modifier =
    this.pointerInput(Unit) { detectTapGestures { onTap() } }

private fun Modifier.pointerInputScrub(
    barWidthPx: Float,
    onStart: (Float) -> Unit,
    onMove: (Float) -> Unit,
    onEnd: () -> Unit
): Modifier = this.pointerInput(barWidthPx) {
    detectDragGestures(
        onDragStart = { start ->
            onStart((start.x / barWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f))
        },
        onDrag = { change, _ ->
            onMove((change.position.x / barWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f))
        },
        onDragEnd = { onEnd() },
        onDragCancel = { onEnd() }
    )
}

private fun clock(millis: Long): String {
    val total = (millis / 1000).coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) {
        hours.toString() + ":" + minutes.toString().padStart(2, '0') + ":" +
            seconds.toString().padStart(2, '0')
    } else {
        minutes.toString() + ":" + seconds.toString().padStart(2, '0')
    }
}

private fun deltaText(deltaMillis: Long): String {
    val seconds = (kotlin.math.abs(deltaMillis) / 1000).toInt()
    val sign = if (deltaMillis >= 0) "+" else "-"
    return sign + (seconds / 60) + ":" + (seconds % 60).toString().padStart(2, '0')
}

private fun trimmedSpeed(value: Float): String =
    if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
