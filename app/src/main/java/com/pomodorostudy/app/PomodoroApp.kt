package com.pomodorostudy.app

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import com.pomodorostudy.app.audio.Sounds
import com.pomodorostudy.app.core.*
import com.pomodorostudy.app.data.Db
import com.pomodorostudy.app.data.Settings
import com.pomodorostudy.app.service.Alarms
import com.pomodorostudy.app.service.Notifs
import com.pomodorostudy.app.service.TimerService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

/** Process-wide singletons + the Android side of the timer engine. */
class PomodoroApp : Application(), EngineHost {
    companion object { lateinit var instance: PomodoroApp; private set }

    lateinit var db: Db; lateinit var settings: Settings; lateinit var sounds: Sounds; lateinit var engine: Engine
    val sessions = MutableStateFlow<List<SessionRecord>>(emptyList())
    val version = MutableStateFlow(0)                       // bumped on every engine change (drives UI)
    val celebrations = MutableSharedFlow<String>(extraBufferCapacity = 4)
    private val flags by lazy { getSharedPreferences("flags", Context.MODE_PRIVATE) }
    private val state by lazy { getSharedPreferences("engine", Context.MODE_PRIVATE) }
    private var ready = false

    override fun onCreate() {
        super.onCreate()
        instance = this
        db = Db(this); settings = Settings(this); sounds = Sounds(this, settings)
        sessions.value = db.all()
        Notifs.createChannels(this)
        engine = Engine(this, { settings.cfg.value.toConfig() })
        settings.onChange = { engine.applyConfigChange() }
        // elapsedRealtime restarts at boot: if it went backwards the phone rebooted -> restore paused, no phantom time
        val rebooted = SystemClock.elapsedRealtime() < state.getLong("elapsed_at_save", 0L)
        engine.restore(state.getString("state", null), rebooted)
        ready = true
        saveState()
        if (engine.status != Status.IDLE) { Alarms.updateTimer(this, engine.endAtMs()); TimerService.sync(this) }
        Alarms.scheduleSummary(this)
    }

    fun saveState() { state.edit().putString("state", engine.serialize()).putLong("elapsed_at_save", SystemClock.elapsedRealtime()).apply() }

    fun reloadFromDb() { sessions.value = db.all(); version.value++ }

    // ---- EngineHost --------------------------------------------------------------
    override fun now() = System.currentTimeMillis()

    override fun record(r: SessionRecord): SessionRecord {
        val saved = db.add(r)
        sessions.value = sessions.value + saved
        if (saved.type == "study" && saved.status == "completed") { celebrations.tryEmit("session_complete"); checkGoals() }
        return saved
    }

    override fun event(name: String) {
        sounds.playEvent(name)
        if (settings.cfg.value.vibrate && name in listOf("study_done", "break_done", "goal_achieved")) vibrate()
    }

    override fun phaseFinished(finished: Phase, next: Phase, auto: Boolean) {
        if (settings.cfg.value.notifications) Notifs.phaseFinished(this, finished, next, auto)
    }

    override fun changed() {
        if (!ready) return
        saveState()
        Alarms.updateTimer(this, engine.endAtMs())
        if (engine.status == Status.IDLE) Notifs.cancelTimer(this)
        version.value++
        if (engine.status != Status.IDLE || TimerService.active) TimerService.sync(this)
    }

    @Suppress("DEPRECATION")
    private fun vibrate() {
        try {
            val v = getSystemService(Vibrator::class.java) ?: return
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE)) else v.vibrate(350)
        } catch (e: Exception) {}
    }

    // ---- goal notifications (once per day / week) ----------------------------------
    private fun checkGoals() {
        val today = LocalDate.now(); val iso = today.toString(); val c = settings.cfg.value
        val ov = Analytics.todayOverview(sessions.value, today)
        var hit = false
        val goalS = c.goalDailyHours * 3600.0
        if (goalS > 0 && ov.studySeconds >= goalS && flags.getString("daily", "") != iso) {
            flags.edit().putString("daily", iso).apply(); hit = true
            Notifs.info(this, 10, "Daily goal achieved", "You studied ${Analytics.fmtHm(ov.studySeconds)} today. Great work!")
        }
        if (ov.completed >= c.goalDailySessions && flags.getString("sessions", "") != iso) {
            flags.edit().putString("sessions", iso).apply(); hit = true
            Notifs.info(this, 11, "Pomodoro target reached", "${ov.completed} sessions completed today.")
        }
        val (ws, tot) = Analytics.weekTotals(sessions.value, today); val wg = c.goalWeeklyHours * 3600.0
        if (wg > 0 && tot >= wg && flags.getString("weekly", "") != ws.toString()) {
            flags.edit().putString("weekly", ws.toString()).apply(); hit = true
            Notifs.info(this, 12, "Weekly goal achieved", "${Analytics.fmtHm(tot)} studied this week.")
        }
        if (hit) { sounds.playEvent("goal_achieved") }
    }

    fun summaryFlag(): Boolean = flags.getString("summary", "") == LocalDate.now().toString()
    fun markSummary() { flags.edit().putString("summary", LocalDate.now().toString()).apply() }
}
