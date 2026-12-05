package com.pomodorostudy.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.pomodorostudy.app.core.Synth
import com.pomodorostudy.app.data.Settings
import java.io.File
import kotlin.math.max

/** Generates the WAV files once, then plays event sounds (queued so simultaneous events never overlap). */
class Sounds(ctx: Context, private val settings: Settings) {
    private val dir = File(ctx.filesDir, "sounds").apply { mkdirs() }
    private val handler = Handler(Looper.getMainLooper())
    private var busyUntil = 0L

    init {
        Thread {
            for (k in Synth.LIBRARY.keys) {
                val f = File(dir, "$k.wav")
                if (!f.exists() || f.length() < 1000) f.writeBytes(Synth.wavBytes(k))
            }
        }.start()
    }

    private fun lengthMs(key: String): Long { val f = File(dir, "$key.wav"); return if (f.exists()) (f.length() - 44) / 2 * 1000 / Synth.SR else 1000 }

    fun playEvent(event: String) {
        val c = settings.cfg.value
        if (c.mute || !c.soundOn) return
        schedule(c.sounds[event] ?: return)
    }

    /** @return false if muted */
    fun preview(key: String): Boolean { if (settings.cfg.value.mute) return false; playNow(key); return true }

    private fun schedule(key: String) {
        val now = SystemClock.uptimeMillis(); val delay = max(0L, busyUntil - now)
        busyUntil = now + delay + (lengthMs(key) * 0.85).toLong()
        if (delay <= 10) playNow(key) else handler.postDelayed({ playNow(key) }, delay)
    }

    private fun playNow(key: String) {
        val f = File(dir, "$key.wav"); if (!f.exists()) return
        try {
            val v = settings.cfg.value.volume.coerceIn(0, 100) / 100f
            val mp = MediaPlayer()
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            mp.setDataSource(f.path); mp.setVolume(v, v)
            mp.setOnPreparedListener { it.start() }
            mp.setOnCompletionListener { it.release() }
            mp.setOnErrorListener { p, _, _ -> p.release(); true }
            mp.prepareAsync()
        } catch (e: Exception) { /* audio is best-effort */ }
    }
}
