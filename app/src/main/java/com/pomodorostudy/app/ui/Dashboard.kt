package com.pomodorostudy.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pomodorostudy.app.PomodoroApp
import com.pomodorostudy.app.core.Analytics
import com.pomodorostudy.app.core.Phase
import com.pomodorostudy.app.core.Status
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.ceil

private fun mmss(sec: Double): String { val s = ceil(sec - 1e-9).toInt().coerceAtLeast(0); return "%02d:%02d".format(s / 60, s % 60) }

@Composable
fun DashboardScreen(focus: Boolean, onFocus: () -> Unit, onNav: (Int) -> Unit, onSummary: () -> Unit) {
    val app = PomodoroApp.instance; val e = app.engine
    val cfg by app.settings.cfg.collectAsState(); val sessions by app.sessions.collectAsState(); val version by app.version.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { e.tick(); now = System.currentTimeMillis(); delay(250) } }
    var showCheck by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { app.celebrations.collect { showCheck = true; delay(2500); showCheck = false } }
    var confirm by remember { mutableStateOf<String?>(null) }
    @Suppress("UNUSED_VARIABLE") val recompose = version + now          // re-read engine state every tick / change

    val accent = MaterialTheme.colorScheme.primary; val color = phaseColor(e.phase, accent)
    val today = LocalDate.now()
    val ov = Analytics.todayOverview(sessions, today); val streak = Analytics.streaks(sessions, today)
    val study = ov.studySeconds + e.liveStudySeconds(); val goal = cfg.goalDailyHours * 3600.0
    val shown = if (cfg.countUp) e.elapsedSec() else e.remainingSec()
    val caption = when (e.phase) { Phase.STUDY -> "STUDY"; Phase.SHORT -> "SHORT BREAK"; Phase.LONG -> "LONG BREAK" }
    val sub = when (e.status) { Status.IDLE -> "Ready"; Status.PAUSED -> if (e.recovered) "Recovered · paused" else "Paused"; Status.RUNNING -> if (e.phase == Phase.STUDY) "Stay focused" else "Relax" }
    val n = e.interval
    val sessionText = when (e.phase) { Phase.STUDY -> "Session ${minOf(e.cycle + 1, n)} of $n"; Phase.SHORT -> "Session ${e.cycle} of $n complete"; Phase.LONG -> "Cycle complete: long break" }
    val filled = if (e.phase == Phase.LONG) n else e.cycle
    val track = MaterialTheme.colorScheme.surfaceVariant

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!focus) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { H1("Dashboard"); Sub(today.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() } + ", " + today.dayOfMonth + " " + today.month.name.lowercase().replaceFirstChar { it.uppercase() }) }
            OutlinedButton(onFocus) { Text("Focus mode") }
        } else Row(verticalAlignment = Alignment.CenterVertically) { H2("Focus mode"); Spacer(Modifier.weight(1f)); OutlinedButton(onFocus) { Text("Exit focus") } }

        Panel {
            AnimatedVisibility(showCheck) { Surface(color = GoodColor, shape = RoundedCornerShape(20.dp), modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("✓  Session complete", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.SemiBold) } }
            Box(Modifier.fillMaxWidth().aspectRatio(1f).padding(10.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val sw = size.minDimension * 0.045f; val s = Size(size.width - sw, size.height - sw); val tl = Offset(sw / 2, sw / 2)
                    drawArc(track, 0f, 360f, false, tl, s, style = Stroke(sw))
                    if (e.fraction() > 0.001) drawArc(color, -90f, (360 * e.fraction()).toFloat(), false, tl, s, style = Stroke(sw, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(caption, color = color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 3.sp)
                    Text(mmss(shown), fontSize = 64.sp, fontWeight = FontWeight.Bold)
                    Sub(sub)
                }
            }
            Text(sessionText, Modifier.align(Alignment.CenterHorizontally), fontWeight = FontWeight.SemiBold)
            Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0 until minOf(n, 12)) Box(Modifier.size(10.dp).let { m -> if (i < filled) m.then(Modifier.background(color, androidx.compose.foundation.shape.CircleShape)) else m.then(Modifier.background(track, androidx.compose.foundation.shape.CircleShape)) })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button({ e.toggle() }, Modifier.weight(1.5f).height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = color), shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(when (e.status) { Status.IDLE -> "Start"; Status.RUNNING -> "Pause"; Status.PAUSED -> "Resume" }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
                OutlinedButton({ if (e.status == Status.IDLE) e.skip() else confirm = "skip" }, Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("Skip", maxLines = 1, softWrap = false) }
                OutlinedButton({ confirm = "reset" }, Modifier.weight(1f).height(52.dp), enabled = e.canReset(), shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("Reset", maxLines = 1, softWrap = false) }
            }
            if (!focus) Sub(Analytics.motivation(study, goal, streak.current), Modifier.align(Alignment.CenterHorizontally))
        }

        if (!focus) {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { H2("Today's progress") }; TextButton(onSummary) { Text("Summary") } }
                Text(Analytics.fmtHm(study), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(progress = { if (goal > 0) (study / goal).toFloat().coerceIn(0f, 1f) else 0f }, Modifier.fillMaxWidth().height(10.dp), strokeCap = StrokeCap.Round)
                Sub("${if (goal > 0) (study / goal * 100).toInt() else 0}% of daily goal")
                for ((k, v) in listOf("Pomodoros" to "${ov.completed} / ${cfg.goalDailySessions}", "Breaks taken" to "${ov.breaks}", "Daily goal" to Analytics.fmtHm(goal),
                    "Remaining" to if (goal in 1.0..study) "Goal reached ✓" else Analytics.fmtHm(maxOf(0.0, goal - study)))) {
                    Row(Modifier.fillMaxWidth()) { Sub(k, Modifier.weight(1f)); Text(v, fontSize = 13.sp) }
                }
            }
            Panel {
                H2("Study streak")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for ((v, l) in listOf(streak.current to "Current", streak.longest to "Longest", streak.totalDays to "Study days"))
                        Column { Text("$v", fontSize = 26.sp, fontWeight = FontWeight.Bold); Sub(l) }
                }
            }
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ onNav(1) }, Modifier.weight(1f)) { Text("Analytics", maxLines = 1) }
                    OutlinedButton({ onNav(3) }, Modifier.weight(1f)) { Text("Goals", maxLines = 1) }
                    OutlinedButton({ onNav(4) }, Modifier.weight(1f)) { Text("Settings", maxLines = 1) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    confirm?.let { what ->
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text(if (what == "reset") "Reset timer?" else "Skip session?") },
            text = { Text(when {
                what == "skip" -> "The current session will not count as completed."
                e.status != Status.IDLE -> "Progress in this session will be discarded."
                else -> "Restart the Pomodoro cycle from session 1?" }) },
            confirmButton = { TextButton({ if (what == "reset") e.reset() else e.skip(); confirm = null }) { Text(if (what == "reset") "Reset" else "Skip") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } })
    }
}
