package com.pomodorostudy.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import com.pomodorostudy.app.PomodoroApp
import com.pomodorostudy.app.core.Analytics
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object Alarms {
    private fun pi(ctx: Context, cls: Class<*>, code: Int) =
        PendingIntent.getBroadcast(ctx, code, Intent(ctx, cls), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Exact alarm at the moment the running phase ends (works in Doze). Null cancels it. */
    fun updateTimer(ctx: Context, endAtMs: Long?) {
        val am = ctx.getSystemService(AlarmManager::class.java); val p = pi(ctx, TimerAlarmReceiver::class.java, 100)
        if (endAtMs == null) { am.cancel(p); return }
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAtMs, p)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAtMs, p)
        } catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAtMs, p) }
    }

    /** Daily summary at 21:00 local time. */
    fun scheduleSummary(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        var t = LocalDate.now().atTime(21, 0); if (t.isBefore(LocalDateTime.now())) t = t.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi(ctx, SummaryReceiver::class.java, 101))
    }

    fun withWakeLock(ctx: Context, ms: Long = 8000, block: () -> Unit) {
        val wl = ctx.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pomodoro:alarm")
        wl.acquire(ms); block()
    }
}

class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Alarms.withWakeLock(ctx) { PomodoroApp.instance.engine.tick(); PomodoroApp.instance.saveState() }
    }
}

class SummaryReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = PomodoroApp.instance
        val today = LocalDate.now()
        val ov = Analytics.todayOverview(app.sessions.value, today)
        if (ov.studySeconds > 0 && !app.summaryFlag()) {
            app.markSummary()
            val goal = app.settings.cfg.value.goalDailyHours * 3600.0
            val s = Analytics.dailySummary(app.sessions.value, today, goal)
            Notifs.info(ctx, Notifs.ID_SUMMARY, "Today: ${Analytics.fmtHm(ov.studySeconds)} studied",
                "${ov.completed} sessions · goal " + (if (s.goalMet) "achieved ✓" else "not reached") + " · best period ${s.bestPeriod}")
        }
        Alarms.scheduleSummary(ctx)
    }
}
