package com.pomodorostudy.app.data

import android.content.Context
import com.pomodorostudy.app.core.Config
import com.pomodorostudy.app.core.Synth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

val ACCENTS = listOf("Indigo" to 0xFF6C7CF0.toInt(), "Teal" to 0xFF2FB5A5.toInt(), "Rose" to 0xFFE5657A.toInt(),
    "Amber" to 0xFFE0A03A.toInt(), "Green" to 0xFF5FAD6B.toInt(), "Sky" to 0xFF4D9DE0.toInt())

data class Cfg(
    val studyMin: Int = 25, val shortMin: Int = 5, val longMin: Int = 15, val interval: Int = 4,
    val auto: Boolean = true, val countUp: Boolean = false,
    val notifications: Boolean = true, val soundOn: Boolean = true, val volume: Int = 70, val mute: Boolean = false, val vibrate: Boolean = true,
    val sounds: Map<String, String> = Synth.EVENTS.associate { it.id to it.default },
    val theme: String = "system", val accent: Int = ACCENTS[0].second,
    val goalDailyHours: Float = 4f, val goalDailySessions: Int = 8, val goalWeeklyHours: Float = 20f,
) {
    fun toConfig() = Config(studyMin, shortMin, longMin, interval, auto)
}

/** Persisted preferences exposed as a StateFlow so Compose and the engine always see current values. */
class Settings(ctx: Context) {
    private val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _cfg = MutableStateFlow(load())
    val cfg: StateFlow<Cfg> = _cfg
    var onChange: ((Cfg) -> Unit)? = null

    private fun load(): Cfg {
        val d = Cfg()
        return Cfg(
            p.getInt("studyMin", d.studyMin), p.getInt("shortMin", d.shortMin), p.getInt("longMin", d.longMin), p.getInt("interval", d.interval),
            p.getBoolean("auto", d.auto), p.getBoolean("countUp", d.countUp), p.getBoolean("notifications", d.notifications),
            p.getBoolean("soundOn", d.soundOn), p.getInt("volume", d.volume), p.getBoolean("mute", d.mute), p.getBoolean("vibrate", d.vibrate),
            Synth.EVENTS.associate { it.id to (p.getString("snd_" + it.id, it.default) ?: it.default) },
            p.getString("theme", d.theme) ?: d.theme, p.getInt("accent", d.accent),
            p.getFloat("goalDailyHours", d.goalDailyHours), p.getInt("goalDailySessions", d.goalDailySessions), p.getFloat("goalWeeklyHours", d.goalWeeklyHours))
    }

    fun update(f: (Cfg) -> Cfg) {
        val c = f(_cfg.value)
        val e = p.edit()
        e.putInt("studyMin", c.studyMin).putInt("shortMin", c.shortMin).putInt("longMin", c.longMin).putInt("interval", c.interval)
            .putBoolean("auto", c.auto).putBoolean("countUp", c.countUp).putBoolean("notifications", c.notifications)
            .putBoolean("soundOn", c.soundOn).putInt("volume", c.volume).putBoolean("mute", c.mute).putBoolean("vibrate", c.vibrate)
            .putString("theme", c.theme).putInt("accent", c.accent)
            .putFloat("goalDailyHours", c.goalDailyHours).putInt("goalDailySessions", c.goalDailySessions).putFloat("goalWeeklyHours", c.goalWeeklyHours)
        c.sounds.forEach { (k, v) -> e.putString("snd_$k", v) }
        e.apply()
        _cfg.value = c
        onChange?.invoke(c)
    }

    fun reload() { _cfg.value = load(); onChange?.invoke(_cfg.value) }
}
