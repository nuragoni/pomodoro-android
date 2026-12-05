package com.pomodorostudy.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pomodorostudy.app.PomodoroApp
import com.pomodorostudy.app.core.Status

/**
 * Foreground service that keeps the process alive while a timer runs and owns the ongoing notification.
 * Completion itself is driven by an exact alarm (AlarmReceiver) plus this 1-second loop while the phone is awake.
 */
class TimerService : Service() {
    companion object {
        const val ACTION_SYNC = "sync"; const val ACTION_TOGGLE = "toggle"; const val ACTION_SKIP = "skip"
        const val ACTION_START = "start"; const val ACTION_TICK = "tick"
        @Volatile var active = false

        fun sync(ctx: Context) {
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, TimerService::class.java).setAction(ACTION_SYNC)) }
            catch (e: Exception) { // background start not allowed: still show the notification, the alarm will complete the phase
                if (PomodoroApp.instance.engine.status != Status.IDLE) try {
                    androidx.core.app.NotificationManagerCompat.from(ctx).notify(Notifs.ID_TIMER, Notifs.timer(ctx)) } catch (ex: Exception) {}
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val loop = object : Runnable {
        override fun run() {
            val app = PomodoroApp.instance
            app.engine.tick()
            if (app.engine.status == Status.RUNNING) { app.saveState(); handler.postDelayed(this, 1000) }
        }
    }

    override fun onCreate() { super.onCreate(); active = true }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = PomodoroApp.instance; val e = app.engine
        when (intent?.action) {
            ACTION_TOGGLE -> e.toggle()
            ACTION_SKIP -> e.skip()
            ACTION_START -> e.start()
            ACTION_TICK -> e.tick()
        }
        // startForeground must always be called after startForegroundService(); then drop it again if nothing is running
        startFg()
        handler.removeCallbacks(loop)
        if (e.status == Status.IDLE) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else handler.postDelayed(loop, 1000)
        return START_STICKY
    }

    private fun startFg() {
        try {
            val n = Notifs.timer(this)
            if (Build.VERSION.SDK_INT >= 34) ServiceCompat.startForeground(this, Notifs.ID_TIMER, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(Notifs.ID_TIMER, n)
        } catch (e: Exception) { /* not allowed to be foreground right now; alarm still completes the phase */ }
    }

    override fun onDestroy() { active = false; handler.removeCallbacks(loop); super.onDestroy() }
}
