package com.pomodorostudy.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pomodorostudy.app.PomodoroApp
import com.pomodorostudy.app.R
import com.pomodorostudy.app.core.Analytics
import com.pomodorostudy.app.core.Phase
import com.pomodorostudy.app.core.Status
import com.pomodorostudy.app.ui.MainActivity
import kotlin.math.ceil

object Notifs {
    const val CH_TIMER = "timer"; const val CH_ALERT = "alerts"
    const val ID_TIMER = 1; const val ID_ALERT = 2; const val ID_SUMMARY = 4

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        // Sounds are played by the app itself (per-event, user-selectable), so channels are silent.
        nm.createNotificationChannel(NotificationChannel(CH_TIMER, "Running timer", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Live countdown with Pause / Skip controls"; setShowBadge(false) })
        nm.createNotificationChannel(NotificationChannel(CH_ALERT, "Session alerts", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Study and break completed, goals and daily summary"; setSound(null, null); enableVibration(false) })
    }

    private fun openApp(ctx: Context) = PendingIntent.getActivity(ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun action(ctx: Context, name: String, code: Int): PendingIntent = PendingIntent.getForegroundService(ctx, code,
        Intent(ctx, TimerService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun phaseName(p: Phase) = when (p) { Phase.STUDY -> "Study"; Phase.SHORT -> "Short break"; Phase.LONG -> "Long break" }
    private fun mmss(sec: Double): String { val s = ceil(sec - 1e-9).toInt().coerceAtLeast(0); return "%02d:%02d".format(s / 60, s % 60) }

    /** The ongoing notification. While running it uses the system chronometer, so it ticks live without being re-posted. */
    fun timer(ctx: Context): Notification {
        val app = PomodoroApp.instance; val e = app.engine; val c = app.settings.cfg.value
        val session = if (e.phase == Phase.STUDY) "Session ${minOf(e.cycle + 1, e.interval)} of ${e.interval}" else if (e.phase == Phase.SHORT) "Session ${e.cycle} of ${e.interval} done" else "Cycle complete"
        val b = NotificationCompat.Builder(ctx, CH_TIMER).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${phaseName(e.phase)} · $session").setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(c.accent).setContentIntent(openApp(ctx)).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        when (e.status) {
            Status.RUNNING -> {
                val end = e.endAtMs() ?: System.currentTimeMillis()
                b.setUsesChronometer(true).setShowWhen(true)
                if (c.countUp) b.setWhen(System.currentTimeMillis() - e.elapsedMs()).setChronometerCountDown(false)
                else b.setWhen(end).setChronometerCountDown(true)
                b.setContentText(if (e.phase == Phase.STUDY) "Stay focused" else "Relax, you earned it")
                b.addAction(0, "Pause", action(ctx, TimerService.ACTION_TOGGLE, 1))
                b.addAction(0, "Skip", action(ctx, TimerService.ACTION_SKIP, 2))
            }
            Status.PAUSED -> {
                b.setShowWhen(false).setContentText("Paused · ${mmss(if (c.countUp) e.elapsedSec() else e.remainingSec())} ${if (c.countUp) "elapsed" else "left"}")
                b.addAction(0, "Resume", action(ctx, TimerService.ACTION_TOGGLE, 1))
                b.addAction(0, "Skip", action(ctx, TimerService.ACTION_SKIP, 2))
            }
            Status.IDLE -> b.setContentText("Ready")
        }
        return b.build()
    }

    fun cancelTimer(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(ID_TIMER)

    private fun post(ctx: Context, id: Int, n: Notification) {
        try { NotificationManagerCompat.from(ctx).notify(id, n) } catch (e: SecurityException) { /* POST_NOTIFICATIONS not granted */ }
    }

    fun info(ctx: Context, id: Int, title: String, text: String) {
        if (!PomodoroApp.instance.settings.cfg.value.notifications) return
        post(ctx, id, NotificationCompat.Builder(ctx, CH_ALERT).setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text)
            .setAutoCancel(true).setColor(PomodoroApp.instance.settings.cfg.value.accent).setContentIntent(openApp(ctx)).setSilent(true).build())
    }

    fun phaseFinished(ctx: Context, finished: Phase, next: Phase, auto: Boolean) {
        val app = PomodoroApp.instance; val e = app.engine; val n = e.interval; val cyc = e.cycle
        val nextName = phaseName(next).lowercase(); val mins = Analytics.fmtHm(e.durationFor(next).toDouble())
        val title: String; val body: String
        if (finished == Phase.STUDY) {
            title = "Study session complete"
            body = "Well done! Session $cyc of $n finished. " + if (auto) "Your $nextName ($mins) has started." else "Start your $nextName ($mins) when you're ready."
        } else {
            title = "Break is over"; val no = minOf(cyc + 1, n)
            body = if (auto) "Time to focus: session $no of $n has started." else "Start session $no of $n when you're ready."
        }
        val b = NotificationCompat.Builder(ctx, CH_ALERT).setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setAutoCancel(true).setSilent(true)
            .setColor(app.settings.cfg.value.accent).setContentIntent(openApp(ctx)).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        if (!auto) b.addAction(0, if (next == Phase.STUDY) "Start studying" else "Start break", action(ctx, TimerService.ACTION_START, 3))
        post(ctx, ID_ALERT, b.build())
    }
}
