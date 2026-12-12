package com.youssef.sukun.ui.details

import android.util.Log
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.ui.PlayerView
import com.youssef.sukun.R
import com.youssef.sukun.data.api.TrailerStream
import com.youssef.sukun.data.api.TrailerStreamResolver
import com.youssef.sukun.ui.theme.IosFonts
import com.youssef.sukun.ui.theme.IosColors
import com.youssef.sukun.ui.theme.tapClickable
import kotlinx.coroutines.CancellationException

/**
 * In-app trailer player: resolves a direct stream (YouTube InnerTube /
 * Dailymotion metadata) and plays it inline with Media3/ExoPlayer.
 *
 * This replaces the WebView iframe player. Chromium's MSE video pipeline
 * inside WebView renders black frames (audio only) on MediaTek devices
 * such as the Tecno Spark 40 Pro — the decoder output never reaches the
 * screen — and no WebView setting can fix that from the app side.
 * ExoPlayer uses the platform MediaCodec path into this app's own
 * TextureView, which is the route every native player on those devices
 * uses, and it never leaves the app.
 */
@Composable
fun TrailerPlayer(
    videoId: String,
    site: String?,
    title: String? = null,
    modifier: Modifier = Modifier,
) {
    // Retry re-keys the state + effect below, starting a fresh resolve.
    var attempt by remember(videoId, site) { mutableIntStateOf(0) }

    val state by produceState<TrailerUiState>(
        initialValue = TrailerUiState.Loading,
        videoId, site, attempt,
    ) {
        value = try {
            val stream = TrailerStreamResolver.resolve(site, videoId, title)
            TrailerUiState.Ready(stream)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("TrailerPlayer", "stream resolve failed for $site:$videoId", e)
            TrailerUiState.Error
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        when (val current = state) {
            is TrailerUiState.Loading -> {
                CircularProgressIndicator(
                    color = IosColors.Accent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(34.dp),
                )
            }

            is TrailerUiState.Error -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 24.dp),
                ) {
                    Text(
                        text = stringResource(R.string.trailer_error),
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .tapClickable { attempt++ }
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.retry),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = IosFonts,
                        )
                    }
                }
            }

            is TrailerUiState.Ready -> {
                PlayerSurface(stream = current.stream, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

private sealed interface TrailerUiState {
    data object Loading : TrailerUiState
    data object Error : TrailerUiState
    data class Ready(val stream: TrailerStream) : TrailerUiState
}

/**
 * The ExoPlayer + PlayerView pair. The player is created with the media
 * already set and released when this composable leaves composition
 * (thumbnail swap, sheet dismissal, navigation).
 */
@OptIn(UnstableApi::class)
@Composable
private fun PlayerSurface(stream: TrailerStream, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            val playerView = LayoutInflater.from(ctx)
                .inflate(R.layout.view_trailer_player, null, false) as PlayerView
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            val player = ExoPlayer.Builder(ctx)
                // Ask for audio focus so the trailer ducks other apps'
                // media instead of fighting it.
                .setAudioAttributes(audioAttributes, true)
                .build()
                .apply {
                    val audioUrl = stream.audioUrl
                    if (audioUrl != null) {
                        // Adaptive pair: video-only + audio-only tracks
                        // merged into one playback.
                        val factory = ProgressiveMediaSource.Factory(
                            DefaultHttpDataSource.Factory()
                        )
                        val videoSource = factory.createMediaSource(
                            MediaItem.fromUri(stream.url)
                        )
                        val audioSource = factory.createMediaSource(
                            MediaItem.fromUri(audioUrl)
                        )
                        setMediaSource(MergingMediaSource(videoSource, audioSource))
                    } else {
                        setMediaItem(
                            MediaItem.Builder()
                                .setUri(stream.url)
                                .setMimeType(mimeTypeFor(stream))
                                .build()
                        )
                    }
                    playWhenReady = true
                    prepare()
                }
            playerView.player = player
            playerView
        },
        modifier = modifier,
        onRelease = { playerView ->
            val player = playerView.player
            playerView.player = null
            player?.release()
        },
    )
}

@OptIn(UnstableApi::class)
private fun mimeTypeFor(stream: TrailerStream): String = when (stream.kind) {
    TrailerStream.Kind.PROGRESSIVE -> MimeTypes.VIDEO_MP4
    TrailerStream.Kind.HLS -> MimeTypes.APPLICATION_M3U8
    TrailerStream.Kind.DASH -> MimeTypes.APPLICATION_MPD
}
