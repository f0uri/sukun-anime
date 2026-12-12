package com.youssef.sukun.util

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

/**
 * Bundled tap click sound.
 *
 * The system click (View.playSoundEffect) stays silent when the phone's
 * "touch sounds" setting is off, so the app sounded like nothing on the
 * user's phone. This plays a short click asset through SoundPool at a
 * fixed volume, independent of that setting. The "صوت النقر" switch in
 * Settings (tap_sound_enabled) still turns it off.
 */
object ClickSound {
    private var soundPool: SoundPool? = null
    private var soundId: Int = 0
    private var loaded: Boolean = false
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        if (soundPool != null) return
        val pool = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        pool.setOnLoadCompleteListener { _, _, status ->
            loaded = status == 0
        }
        soundId = pool.load(context.applicationContext, com.youssef.sukun.R.raw.tap_click, 1)
        soundPool = pool
    }

    fun play() {
        val ctx = appContext ?: return
        val enabled = ctx.getSharedPreferences("anime_radar_settings", Context.MODE_PRIVATE)
            .getBoolean("tap_sound_enabled", true)
        if (!enabled) return
        val pool = soundPool ?: return
        if (!loaded || soundId == 0) return
        // 0.7f: slightly below full volume so taps stay subtle.
        pool.play(soundId, 0.7f, 0.7f, 1, 0, 1f)
    }
}
