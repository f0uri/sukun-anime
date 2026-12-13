package com.youssef.sukun.ui.watch

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The one player of the app, held outside every screen. Navigation only attaches and
 * detaches its surface; the media and the position stay here, so leaving a screen can
 * never take the episode down with it.
 */
object Playback {

    private var engine: ExoPlayer? = null

    val player: ExoPlayer?
        get() = engine

    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open
    private val _title = MutableStateFlow("")
    val title: StateFlow<String> = _title
    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing
    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position
    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration
    private val _buffering = MutableStateFlow(false)
    val buffering: StateFlow<Boolean> = _buffering
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed
    private val _speed = MutableStateFlow(1f)
    val speed: StateFlow<Float> = _speed
    /** 0 means the best the source offers; anything else caps the video height. */
    private val _maxHeight = MutableStateFlow(0)
    val maxHeight: StateFlow<Int> = _maxHeight

    fun prepare(context: Context) {
        if (engine != null) return
        // Every stream goes through the same client, so the one host that omits its
        // intermediate certificate is validated rather than refused.
        val http = com.youssef.sukun.data.net.AkwamHttp.dataSource(context.applicationContext)
        val base = androidx.media3.datasource.DefaultDataSource.Factory(context.applicationContext, http)
        val created = ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(base))
            .build()
        created.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playing.value = isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _buffering.value = playbackState == Player.STATE_BUFFERING
                _duration.value = created.duration.coerceAtLeast(0L)
            }

            override fun onPlayerError(error: PlaybackException) {
                _failed.value = true
            }
        })
        engine = created
    }

    /** Hands a resolved MP4 to the player. No header is needed on the file itself. */
    fun play(mp4: String, name: String, quality: String = "") {
        val current = engine ?: return
        _failed.value = false
        _title.value = if (quality.isEmpty()) name else "$name · $quality"
        current.setMediaItem(MediaItem.fromUri(mp4))
        current.prepare()
        current.setPlaybackSpeed(_speed.value)
        setMaxHeight(_maxHeight.value)
        current.playWhenReady = true
        _open.value = true
    }

    fun close() {
        val current = engine ?: return
        current.pause()
        current.clearMediaItems()
        _open.value = false
        _playing.value = false
        _position.value = 0L
        _duration.value = 0L
        _failed.value = false
    }

    /** The rate belongs to the player, so it survives leaving the screen and coming back. */
    fun setSpeed(value: Float) {
        _speed.value = value
        engine?.setPlaybackSpeed(value)
    }

    /** Automatic is the default: the player takes the best the source actually has. */
    fun setMaxHeight(height: Int) {
        _maxHeight.value = height
        val current = engine ?: return
        val builder = current.trackSelectionParameters.buildUpon()
        if (height > 0) {
            builder.setMaxVideoSize(Int.MAX_VALUE, height)
        } else {
            builder.clearVideoSizeConstraints()
        }
        current.trackSelectionParameters = builder.build()
    }

    fun seekBy(seconds: Int) {
        val current = engine ?: return
        val target = (current.currentPosition + seconds * 1000L)
            .coerceIn(0L, current.duration.coerceAtLeast(0L))
        current.seekTo(target)
        _position.value = target
    }

    fun toggle() {
        val current = engine ?: return
        if (current.isPlaying) current.pause() else current.play()
    }

    fun seekTo(fraction: Float) {
        val current = engine ?: return
        val total = current.duration
        if (total > 0) current.seekTo((total * fraction.coerceIn(0f, 1f)).toLong())
    }

    fun tick() {
        val current = engine ?: return
        if (!_open.value) return
        _position.value = current.currentPosition.coerceAtLeast(0L)
        _duration.value = current.duration.coerceAtLeast(0L)
        _playing.value = current.isPlaying
    }
}
