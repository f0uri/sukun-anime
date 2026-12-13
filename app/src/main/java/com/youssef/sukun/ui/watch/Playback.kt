package com.youssef.sukun.ui.watch

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow

/**
 * The one player of the app, held outside every screen. Navigation only attaches and
 * detaches its surface; the media and the position stay here, so leaving a screen can
 * never take the episode down with it.
 */
object Playback {

    private var engine: ExoPlayer? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    @Volatile private var firstFrame = false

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
    private val _maxHeight = MutableStateFlow(1080)
    val maxHeight: StateFlow<Int> = _maxHeight
    /** The height the player actually decodes. The only quality worth showing. */
    private val _videoHeight = MutableStateFlow(0)
    val videoHeight: StateFlow<Int> = _videoHeight
    private val _videoWidth = MutableStateFlow(0)
    val videoWidth: StateFlow<Int> = _videoWidth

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

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                _videoHeight.value = videoSize.height
                _videoWidth.value = videoSize.width
                // The evidence a black frame needs: the track was read, at this size.
                com.youssef.sukun.data.net.NetLog.note(
                    "player: video " + videoSize.width + "x" + videoSize.height
                )
            }

            override fun onSurfaceSizeChanged(width: Int, height: Int) {
                surfaceWidth = width
                surfaceHeight = height
                // Zero here means the surface never got a size, which is a black picture
                // even when the track decodes perfectly.
                com.youssef.sukun.data.net.NetLog.note("player: surface " + width + "x" + height)
            }

            override fun onRenderedFirstFrame() {
                firstFrame = true
                com.youssef.sukun.data.net.NetLog.note("player: first frame rendered")
            }
        })
        engine = created
    }

    /** Hands a resolved MP4 to the player. No header is needed on the file itself. */
    /**
     * The first look takes the top quality on Wi-Fi and 720p on mobile data. The switch in
     * the player raises it at once; this is a ceiling on what is fetched, not a guess.
     */
    fun applyNetworkDefault(context: Context) {
        val manager = context.getSystemService(android.net.ConnectivityManager::class.java)
        val network = manager?.activeNetwork
        val caps = network?.let { manager.getNetworkCapabilities(it) }
        val onWifi = caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        setMaxHeight(if (onWifi) 1080 else 720)
    }

    /** The show and episode on screen, so the player can offer to download what plays. */
    private val _showTitle = MutableStateFlow("")
    val showTitle: StateFlow<String> = _showTitle
    private val _episodeNumber = MutableStateFlow(0)
    val episodeNumber: StateFlow<Int> = _episodeNumber

    /**
     * Hands the picture to a plain TextureView. No PlayerView in between: it owns its own
     * surface, its own aspect logic and its own lifecycle, and every one of those is a
     * place a frame can go missing. The view that draws is the view the engine writes to.
     */
    fun attachSurface(view: android.view.TextureView) {
        engine?.setVideoTextureView(view)
    }

    fun detachSurface() {
        engine?.setVideoTextureView(null)
    }

    fun rememberEpisode(showTitle: String, episodeNumber: Int) {
        _showTitle.value = showTitle
        _episodeNumber.value = episodeNumber
    }

    /** Plays a file already on the device: no network, no resolution, nothing to fail. */
    fun playLocal(file: java.io.File, name: String) {
        val current = engine ?: return
        firstFrame = false
        _failed.value = false
        _title.value = name
        _videoHeight.value = 0
        current.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
        current.prepare()
        current.setPlaybackSpeed(_speed.value)
        current.playWhenReady = true
        _open.value = true
        armFrameWatchdog()
    }

    fun play(mp4: String, name: String, quality: String = "") {
        val current = engine ?: return
        firstFrame = false
        _failed.value = false
        // A name from the source is not a measurement, so it is not shown as one.
        _title.value = name
        _videoHeight.value = 0
        current.setMediaItem(MediaItem.fromUri(mp4))
        current.prepare()
        current.setPlaybackSpeed(_speed.value)
        setMaxHeight(_maxHeight.value)
        current.playWhenReady = true
        _open.value = true
        armFrameWatchdog()
    }

    /**
     * A black picture has three possible reasons and they are not the same bug: the surface
     * never got a size, the track was read but no frame was presented, or no video track was
     * read at all. After eight seconds this says which one it is, so the next report is
     * evidence rather than another guess.
     */
    private fun armFrameWatchdog() {
        scope.launch {
            delay(8000L)
            if (firstFrame || !_open.value) return@launch
            val reason = when {
                surfaceWidth <= 0 || surfaceHeight <= 0 ->
                    "no surface size (" + surfaceWidth + "x" + surfaceHeight + ")"
                _videoHeight.value > 0 ->
                    "decoder read " + _videoHeight.value + "p but no frame was presented"
                else -> "no video track was read"
            }
            com.youssef.sukun.data.net.NetLog.note("player: no frame after 8s - " + reason)
        }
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
    /**
     * The cap is a preference for which stream to fetch, never a reason to drop the only
     * video track a file has.
     *
     * It used to be applied with setMaxVideoSize, which EXCLUDES a track that exceeds it.
     * On mobile data the cap is 720, an akwam film is a single 1080p file, so the video
     * track was excluded while the audio track played on: the duration parsed, the bar
     * moved, and the picture stayed black with no error at all. That is the black frame.
     * The choice of quality now happens where the stream is chosen, by height, and the
     * player is never told to ignore a track.
     */
    fun setMaxHeight(height: Int) {
        _maxHeight.value = height
        val current = engine ?: return
        val builder = current.trackSelectionParameters.buildUpon()
        builder.clearVideoSizeConstraints()
        current.trackSelectionParameters = builder.build()
        com.youssef.sukun.data.net.NetLog.note(
            "player: cap " + height + "p is a fetch preference, no track is excluded"
        )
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
