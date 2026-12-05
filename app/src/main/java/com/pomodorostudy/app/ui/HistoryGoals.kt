package com.pomodorostudy.app.ui

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pomodorostudy.app.PomodoroApp
import com.pomodorostudy.app.core.Analytics
import com.pomodorostudy.app.core.SessionRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private fun clock(ts: Long) = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).format(TIME)
private fun typeLabel(t: String) = when (t) { "study" -> "Study"; "short_break" -> "Short break"; else -> "Long break" }
private fun statusLabel(s: String) = when (s) { "completed" -> "Completed"; "skipped" -> "Skipped"; else -> "Incomplete" }
private fun dur(r: SessionRecord) = if (r.actual >= 60) Analytics.fmtHm(r.actual.toDouble()) else "${r.actual}s"

fun buildCsv(rows: List<SessionRecord>): String {
    val sb = StringBuilder("Date,Start time,End time,Duration (min),Duration (s),Session type,Completion status\n")
    for (r in rows) sb.append("${r.date},${clock(r.startTs)},${clock(r.endTs)},${"%.2f".format(r.actual / 60.0)},${r.actual},${typeLabel(r.type)},${statusLabel(r.status)}\n")
    return sb.toString()
}

@Composable
fun HistoryScreen() {
    val app = PomodoroApp.instance; val ctx = LocalContext.current
    val sessions by app.sessions.collectAsState(); val cfg by app.settings.cfg.collectAsState()
    var view by remember { mutableIntStateOf(0) }; var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf<String?>(null) }; var status by remember { mutableStateOf<String?>(null) }
    var from by remember { mutableStateOf<LocalDate?>(null) }; var to by remember { mutableStateOf<LocalDate?>(null) }

    var rows = sessions
    if (from != null) rows = rows.filter { it.date >= from.toString() }
    if (to != null) rows = rows.filter { it.date <= to.toString() }
    val base = rows
    if (view == 0) {
        type?.let { t -> rows = rows.filter { it.type == t } }; status?.let { s -> rows = rows.filter { it.status == s } }
        val words = query.lowercase().split(" ").filter { it.isNotBlank() }
        if (words.isNotEmpty()) rows = rows.filter { r ->
            val d = LocalDate.parse(r.date)
            val hay = "${r.date} ${d.dayOfWeek} ${d.month} ${clock(r.startTs)} ${clock(r.endTs)} ${typeLabel(r.type)} ${statusLabel(r.status)} ${dur(r)}".lowercase()
            words.all { it in hay } }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) try {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(buildCsv(if (view == 0) rows else base).toByteArray()) }
            Toast.makeText(ctx, "Exported ${if (view == 0) rows.size else base.size} records", Toast.LENGTH_LONG).show()
        } catch (e: Exception) { Toast.makeText(ctx, "Export failed: ${e.message}", Toast.LENGTH_LONG).show() }
    }
    fun pick(initial: LocalDate?, set: (LocalDate) -> Unit) { val i = initial ?: LocalDate.now()
        DatePickerDialog(ctx, { _, y, m, d -> set(LocalDate.of(y, m + 1, d)) }, i.year, i.monthValue - 1, i.dayOfMonth).show() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { H1("Study History"); Sub("${rows.size} records") }
                OutlinedButton({ export.launch("study_history_${LocalDate.now()}.csv") }) { Text("Export CSV") } }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Sessions", view == 0) { view = 0 }; Pill("Daily", view == 1) { view = 1 }; Pill("Weekly", view == 2) { view = 2 } }
            if (view == 0) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, placeholder = { Text("Search date, type, status…") })
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("All", type == null) { type = null }; Pill("Study", type == "study") { type = "study" }; Pill("Breaks", type == "short_break") { type = "short_break" }; Pill("Long", type == "long_break") { type = "long_break" } }
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Any status", status == null) { status = null }; Pill("Completed", status == "completed") { status = "completed" }
                    Pill("Skipped", status == "skipped") { status = "skipped" }; Pill("Partial", status == "incomplete") { status = "incomplete" } }
            }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton({ pick(from) { from = it } }) { Text(from?.toString() ?: "From date") }
                OutlinedButton({ pick(to) { to = it } }) { Text(to?.toString() ?: "To date") }
                if (from != null || to != null) TextButton({ from = null; to = null }) { Text("Clear") }
            }
        }
        if (view == 0) {
            items(rows.asReversed().take(1500), key = { it.id }) { r ->
                Panel { Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("${r.date}  ${clock(r.startTs)}–${clock(r.endTs)}", fontSize = 14.sp); Sub("${typeLabel(r.type)} · ${statusLabel(r.status)}") }
                    Text(dur(r), fontWeight = FontWeight.SemiBold) } }
            }
        } else {
            val weekly = view == 2
            val goal = (if (weekly) cfg.goalWeeklyHours else cfg.goalDailyHours) * 3600.0
            val groups = base.groupBy { val d = LocalDate.parse(it.date); if (weekly) Analytics.weekStart(d) else d }.toSortedMap(compareByDescending<LocalDate> { it })
            items(groups.entries.toList(), key = { it.key.toString() }) { (k, list) ->
                val study = list.filter { it.type == "study" }
                val secs = study.sumOf { it.actual }.toDouble(); val met = goal > 0 && secs >= goal
                Panel { Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (weekly) "${k} → ${k.plusDays(6)}" else "$k  ${k.dayOfWeek.name.take(3)}", fontSize = 14.sp)
                        Sub("${study.count { it.status == "completed" }} sessions · ${list.count { it.type != "study" && it.status == "completed" }} breaks" + if (weekly) " · ${study.map { it.date }.toSet().size}/7 days" else "") }
                    Column(horizontalAlignment = Alignment.End) { Text(Analytics.fmtHm(secs), fontWeight = FontWeight.SemiBold); Sub(if (met) "goal ✓" else "goal –") } } }
            }
        }
    }
}

@Composable
fun GoalsScreen() {
    val app = PomodoroApp.instance; val sessions by app.sessions.collectAsState(); val cfg by app.settings.cfg.collectAsState()
    val today = LocalDate.now(); val ov = Analytics.todayOverview(sessions, today)
    val goal = cfg.goalDailyHours * 3600.0; val (ws, weekSec) = Analytics.weekTotals(sessions, today); val wg = cfg.goalWeeklyHours * 3600.0
    val daysLeft = 7 - (today.dayOfWeek.value - 1)
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }; val t = Analytics.dailyTotals(sessions, days.first(), today)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { H1("Goals"); Sub("Changes save automatically. You'll be notified when you reach a goal.") }
        item { Panel {
            H2("Daily goals")
            Stepper("Study target", "%.2f h".format(cfg.goalDailyHours), { app.settings.update { it.copy(goalDailyHours = maxOf(0.5f, it.goalDailyHours - 0.25f)) } }, { app.settings.update { it.copy(goalDailyHours = minOf(16f, it.goalDailyHours + 0.25f)) } })
            Stepper("Pomodoro target", "${cfg.goalDailySessions}", { app.settings.update { it.copy(goalDailySessions = maxOf(1, it.goalDailySessions - 1)) } }, { app.settings.update { it.copy(goalDailySessions = minOf(30, it.goalDailySessions + 1)) } })
            Sub("Study time today: ${Analytics.fmtHm(ov.studySeconds)} of ${Analytics.fmtHm(goal)}")
            LinearProgressIndicator(progress = { if (goal > 0) (ov.studySeconds / goal).toFloat().coerceIn(0f, 1f) else 0f }, Modifier.fillMaxWidth().height(10.dp))
            Sub("Pomodoros today: ${ov.completed} of ${cfg.goalDailySessions}")
            LinearProgressIndicator(progress = { (ov.completed.toFloat() / cfg.goalDailySessions).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(10.dp))
        } }
        item { Panel {
            H2("Weekly goal")
            Stepper("Study target", "%.1f h".format(cfg.goalWeeklyHours), { app.settings.update { it.copy(goalWeeklyHours = maxOf(1f, it.goalWeeklyHours - 0.5f)) } }, { app.settings.update { it.copy(goalWeeklyHours = minOf(100f, it.goalWeeklyHours + 0.5f)) } })
            Sub("This week (from $ws): ${Analytics.fmtHm(weekSec)} of ${Analytics.fmtHm(wg)}")
            LinearProgressIndicator(progress = { if (wg > 0) (weekSec / wg).toFloat().coerceIn(0f, 1f) else 0f }, Modifier.fillMaxWidth().height(10.dp))
            Text(if (weekSec >= wg) "Weekly goal achieved ✓" else "${Analytics.fmtHm(wg - weekSec)} remaining · about ${Analytics.fmtHm((wg - weekSec) / daysLeft)} per day for the remaining $daysLeft day(s)", fontSize = 14.sp)
        } }
        item { Panel { H2("Last 7 days"); Sub("Dashed line = daily goal · green = goal met")
            BarChartView(days.map { it.dayOfWeek.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() } }, days.map { t[it] ?: 0.0 },
                days.map { "$it · ${Analytics.fmtHm(t[it] ?: 0.0)}" }, days.map { (t[it] ?: 0.0) >= goal }, goal) } }
    }
}
