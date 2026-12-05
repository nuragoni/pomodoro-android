package com.pomodorostudy.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pomodorostudy.app.PomodoroApp
import com.pomodorostudy.app.core.Synth
import com.pomodorostudy.app.data.ACCENTS
import java.time.LocalDate

@Composable
private fun DurationRow(label: String, value: Int, presets: List<Int>, onSet: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Stepper(label, "$value min", { onSet((value - 1).coerceAtLeast(1)) }, { onSet((value + 1).coerceAtMost(240)) })
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (p in presets) Pill("$p", value == p) { onSet(p) } }
    }
}

@Composable
fun SettingsScreen(onDataChanged: () -> Unit) {
    val app = PomodoroApp.instance; val ctx = LocalContext.current; val cfg by app.settings.cfg.collectAsState()
    fun upd(f: (com.pomodorostudy.app.data.Cfg) -> com.pomodorostudy.app.data.Cfg) = app.settings.update(f)
    var confirmReset by remember { mutableStateOf(false) }; var confirmRestore by remember { mutableStateOf<Uri?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }

    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) try {
            ctx.contentResolver.openOutputStream(uri)?.use { app.db.backupTo(it) }
            Toast.makeText(ctx, "Backup saved", Toast.LENGTH_LONG).show()
        } catch (e: Exception) { Toast.makeText(ctx, "Backup failed: ${e.message}", Toast.LENGTH_LONG).show() }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) confirmRestore = uri }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        H1("Settings")
        Panel {
            H2("Timer")
            DurationRow("Study", cfg.studyMin, listOf(25, 30, 45, 50, 60)) { v -> upd { it.copy(studyMin = v) } }
            DurationRow("Short break", cfg.shortMin, listOf(5, 10, 15)) { v -> upd { it.copy(shortMin = v) } }
            DurationRow("Long break", cfg.longMin, listOf(15, 20, 30)) { v -> upd { it.copy(longMin = v) } }
            Stepper("Long break after", "${cfg.interval} sessions", { upd { it.copy(interval = (it.interval - 1).coerceAtLeast(2)) } }, { upd { it.copy(interval = (it.interval + 1).coerceAtMost(12)) } })
            SwitchRow("Start next session automatically", cfg.auto, "When off, you are notified and the next session waits for you to press Start.") { v -> upd { it.copy(auto = v) } }
            SwitchRow("Count up instead of down", cfg.countUp, "Show elapsed time rather than time remaining.") { v -> upd { it.copy(countUp = v) } }
        }
        Panel {
            H2("Notifications & sound")
            SwitchRow("Notifications", cfg.notifications, "Alerts when sessions and breaks end, and goal notifications.") { v -> upd { it.copy(notifications = v) } }
            SwitchRow("Play sounds", cfg.soundOn) { v -> upd { it.copy(soundOn = v) } }
            SwitchRow("Mute everything", cfg.mute) { v -> upd { it.copy(mute = v) } }
            SwitchRow("Vibrate on session end", cfg.vibrate) { v -> upd { it.copy(vibrate = v) } }
            Text("Volume  ${cfg.volume}%")
            Slider(cfg.volume.toFloat(), { v -> upd { it.copy(volume = v.toInt()) } }, valueRange = 0f..100f)
            for (ev in Synth.EVENTS) {
                val current = cfg.sounds[ev.id] ?: ev.default
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ev.label, Modifier.weight(1f))
                    Box { OutlinedButton({ menuFor = ev.id }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(Synth.LIBRARY[current] ?: current) }
                        DropdownMenu(menuFor == ev.id, { menuFor = null }) { for ((k, n) in Synth.LIBRARY) DropdownMenuItem({ Text(n) }, { upd { it.copy(sounds = it.sounds + (ev.id to k)) }; menuFor = null }) } }
                    TextButton({ if (!app.sounds.preview(current)) Toast.makeText(ctx, "Sounds are muted", Toast.LENGTH_SHORT).show() }) { Text("▶") }
                }
            }
            OutlinedButton({ ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName)) }) { Text("System notification settings") }
            OutlinedButton({ try { ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (ex: Exception) {} }) { Text("Battery optimisation settings") }
            Sub("Tip: set the app to “Unrestricted” battery use so the timer always completes on time.")
        }
        Panel {
            H2("Appearance")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for ((k, n) in listOf("system" to "System", "light" to "Light", "dark" to "Dark")) Pill(n, cfg.theme == k) { upd { it.copy(theme = k) } } }
            Text("Accent colour")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((name, c) in ACCENTS) Box(Modifier.size(36.dp).background(Color(c), CircleShape)
                    .then(if (cfg.accent == c) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                    .clickable { upd { it.copy(accent = c) } })
            }
        }
        Panel {
            H2("Study goals")
            Stepper("Daily study target", "%.2f h".format(cfg.goalDailyHours), { upd { it.copy(goalDailyHours = maxOf(0.5f, it.goalDailyHours - 0.25f)) } }, { upd { it.copy(goalDailyHours = minOf(16f, it.goalDailyHours + 0.25f)) } })
            Stepper("Daily Pomodoro target", "${cfg.goalDailySessions}", { upd { it.copy(goalDailySessions = maxOf(1, it.goalDailySessions - 1)) } }, { upd { it.copy(goalDailySessions = minOf(30, it.goalDailySessions + 1)) } })
            Stepper("Weekly study target", "%.1f h".format(cfg.goalWeeklyHours), { upd { it.copy(goalWeeklyHours = maxOf(1f, it.goalWeeklyHours - 0.5f)) } }, { upd { it.copy(goalWeeklyHours = minOf(100f, it.goalWeeklyHours + 0.5f)) } })
        }
        Panel {
            H2("Data")
            Sub("History is stored on this phone and survives restarts. Back it up to keep it safe.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ backup.launch("pomodoro_backup_${LocalDate.now()}.db") }) { Text("Back up") }
                OutlinedButton({ restore.launch(arrayOf("*/*")) }) { Text("Restore") }
            }
            OutlinedButton({ confirmReset = true }, colors = ButtonDefaults.outlinedButtonColors(contentColor = BadColor)) { Text("Reset statistics…") }
        }
        Panel { H2("About"); Sub("Pomodoro Study 1.0 · works offline · all data stays on your device") }
    }

    if (confirmReset) AlertDialog({ confirmReset = false }, title = { Text("Reset statistics?") },
        text = { Text("This permanently deletes ALL study history. Settings are kept. Tip: back up first.") },
        confirmButton = { TextButton({ app.db.resetStats(); app.reloadFromDb(); confirmReset = false; onDataChanged() }) { Text("Delete everything", color = BadColor) } },
        dismissButton = { TextButton({ confirmReset = false }) { Text("Cancel") } })
    confirmRestore?.let { uri ->
        AlertDialog({ confirmRestore = null }, title = { Text("Restore backup?") }, text = { Text("This replaces ALL current history with the backup.") },
            confirmButton = { TextButton({
                try { ctx.contentResolver.openInputStream(uri)?.use { app.db.restoreFrom(it) }; app.reloadFromDb(); onDataChanged(); Toast.makeText(ctx, "Backup restored", Toast.LENGTH_LONG).show() }
                catch (e: Exception) { Toast.makeText(ctx, "Restore failed: ${e.message}", Toast.LENGTH_LONG).show() }
                confirmRestore = null }) { Text("Restore") } },
            dismissButton = { TextButton({ confirmRestore = null }) { Text("Cancel") } })
    }
}
