package com.youssef.sukun.ui.watch

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.youssef.sukun.R
import com.youssef.sukun.ui.theme.naghmaColors
import kotlinx.coroutines.delay

/**
 * One surface on the player the ViewModel owns. Controls float over the video, fade out
 * while it plays and return on a tap. Rate and position live in [Playback], so leaving
 * this screen and coming back keeps both.
 */
@Composable
fun PlayerScreen(onClose: () -> Unit) {
    val colors = naghmaColors()
    val context = androidx.compose.ui.platform.LocalContext.current
    val playing by Playback.playing.collectAsState()
    val position by Playback.position.collectAsState()
    val duration by Playback.duration.collectAsState()
    val buffering by Playback.buffering.collectAsState()
    val failed by Playback.failed.collectAsState()
    val title by Playback.title.collectAsState()
    val speed by Playback.speed.collectAsState()
    val maxHeight by Playback.maxHeight.collectAsState()
    val videoHeight by Playback.videoHeight.collectAsState()
    var qualityOpen by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }
    var speedOpen by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var barWidth by remember { mutableStateOf(1f) }

    LaunchedEffect(Unit) {
        while (true) {
            Playback.tick()
            delay(400)
        }
    }

    LaunchedEffect(controls, playing, speedOpen) {
        if (controls && playing && !speedOpen) {
            delay(3200)
            controls = false
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        val videoWidth by Playback.videoWidth.collectAsState()
        val videoHeight by Playback.videoHeight.collectAsState()
        // The engine writes straight into this TextureView. A PlayerView used to sit in
        // between and owned the surface, the aspect and the detach path; a frame that never
        // arrived had three places to hide. Now the view that draws is the view the engine
        // holds, and its own surface callback is what tells Diagnostics whether it was ever
        // given a size.
        BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
                            com.youssef.sukun.data.net.NetLog.note(
                                "player: texture available " + width + "x" + height
                            )
                            Playback.attachSurface(this@apply)
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surface: android.graphics.SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            com.youssef.sukun.data.net.NetLog.note(
                                "player: texture sized " + width + "x" + height
                            )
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
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { texture },
                modifier = fitted.aspectRatio(ratio)
            )
        }

        AnimatedVisibility(visible = controls, modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.card.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            Playback.close()
                            onClose()
                        }
                        .padding(8.dp)
                )
                Text(
                    text = title.ifEmpty { "سكون" },
                    color = Color.White,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
            }
        }

        if (failed) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.card.copy(alpha = 0.94f))
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Text(text = "تعذر التشغيل", color = colors.ink, fontSize = 15.sp)
            }
        }

        AnimatedVisibility(
            visible = controls,
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.card.copy(alpha = 0.16f))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (qualityOpen) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0, 2160, 1080, 720, 480).forEach { height ->
                            val selected = height == maxHeight
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) colors.acc else Color.White.copy(alpha = 0.16f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        Playback.setMaxHeight(height)
                                        qualityOpen = false
                                        controls = true
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (height == 0) "تلقائي" else "${height}p",
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                if (speedOpen) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { rate ->
                            val selected = rate == speed
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) colors.acc else Color.White.copy(alpha = 0.16f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        Playback.setSpeed(rate)
                                        speedOpen = false
                                        controls = true
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (rate == 1f) "1x" else "${rate}x",
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                val fraction = dragFraction
                    ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .onSizeChanged { barWidth = it.width.toFloat().coerceAtLeast(1f) }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    dragFraction = (offset.x / barWidth).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    dragFraction?.let { Playback.seekTo(it) }
                                    dragFraction = null
                                    controls = true
                                },
                                onDragCancel = { dragFraction = null }
                            ) { change, _ ->
                                dragFraction = (change.position.x / barWidth).coerceIn(0f, 1f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                Playback.seekTo((offset.x / barWidth).coerceIn(0f, 1f))
                                controls = true
                            }
                        },
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.24f))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.acc)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (duration > 0) formatTime(position) else "",
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 12.sp
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PlayerControl(Icons.Rounded.FastRewind, "−10") { Playback.seekBy(-10) }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(colors.acc)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    Playback.toggle()
                                    controls = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        PlayerControl(Icons.Rounded.FastForward, "+10") { Playback.seekBy(10) }
                    }
                    Text(
                        text = listOfNotNull(
                            if (duration > 0) formatTime(duration) else null,
                            if (videoHeight > 0) "${videoHeight}p" else null
                        ).joinToString(" · "),
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 12.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { speedOpen = !speedOpen }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (speed == 1f) "السرعة 1x" else "السرعة ${speed}x",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                // On mobile data the first tap takes the top straight away.
                                if (videoHeight > 0 && videoHeight < maxHeight) {
                                    Playback.setMaxHeight(0)
                                } else {
                                    qualityOpen = !qualityOpen
                                }
                                controls = true
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = when {
                                maxHeight == 0 -> "أعلى جودة"
                                videoHeight > 0 && videoHeight < maxHeight -> "أعلى جودة"
                                else -> "الجودة ${maxHeight}p"
                            },
                            color = Color.White,
                            fontSize = 12.sp
                        )
                    }
                    if (buffering) {
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .height(3.dp)
                                .width(28.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.45f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    return String.format(java.util.Locale.US, "%d:%02d", total / 60, total % 60)
}
