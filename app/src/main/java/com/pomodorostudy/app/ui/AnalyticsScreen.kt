package com.pomodorostudy.app.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val DAY_FMT = DateTimeFormatter.ofPattern("EEE d MMM")

@Composable
private fun StatCard(label: String, value: String, sub: String, modifier: Modifier) {
    Panel(modifier) { Sub(label); Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold); Sub(sub) }
}

@Composable
fun AnalyticsScreen() {
    val app = PomodoroApp.instance; val ctx = LocalContext.current
    val sessions by app.sessions.collectAsState(); val cfg by app.settings.cfg.collectAsState()
    val today = LocalDate.now()
    var key by remember { mutableStateOf("today") }
    var from by remember { mutableStateOf(today.minusDays(6)) }; var to by remember { mutableStateOf(today) }
    var menu by remember { mutableStateOf(false) }
    val goal = cfg.goalDailyHours * 3600.0
    val first = sessions.minByOrNull { it.date }?.date?.let { LocalDate.parse(it) }
    val (d1, d2) = Analytics.periodRange(key, today, first, from to to)
    val rows = remember(sessions, key, from, to) { Analytics.inRange(sessions, d1, d2) }
    val st = remember(rows, d1, d2, goal) { Analytics.computeStats(rows, d1, d2, today, goal) }
    val ref = if (d2 < today) d2 else today
    val accent = MaterialTheme.colorScheme.primary

    fun pick(initial: LocalDate, set: (LocalDate) -> Unit) =
        DatePickerDialog(ctx, { _, y, m, d -> set(LocalDate.of(y, m + 1, d)) }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { H1("Analytics"); Sub(if (d1 == d2) d1.toString() else "$d1 → $d2") }
                Box { OutlinedButton({ menu = true }) { Text(Analytics.PERIODS.first { it.first == key }.second) }
                    DropdownMenu(menu, { menu = false }) { for ((k, n) in Analytics.PERIODS) DropdownMenuItem({ Text(n) }, { key = k; menu = false }) } }
            }
            if (key == "custom") Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton({ pick(from) { from = it } }) { Text("From $from") }; OutlinedButton({ pick(to) { to = it } }) { Text("To $to") } }
        }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Total study hours", "%.1f".format(st.studyHours), "hours", Modifier.weight(1f))
            StatCard("Total study minutes", "%,d".format(st.studyMinutes), "minutes", Modifier.weight(1f)) } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Completed sessions", "${st.completed}", "Pomodoros finished", Modifier.weight(1f))
            StatCard("Average duration", Analytics.fmtHm(st.avgSession), "per study session", Modifier.weight(1f)) } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Average daily study", Analytics.fmtHm(st.avgDaily), "over ${st.days} day(s)", Modifier.weight(1f))
            StatCard("Longest session", Analytics.fmtHm(st.longest.toDouble()), "single session", Modifier.weight(1f)) } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Breaks taken", "${st.breaks}", "completed breaks", Modifier.weight(1f))
            StatCard("Goal completion", st.goalRate?.let { "${Math.round(it * 100)}%" } ?: "—", "${st.goalDays} of ${st.days} days", Modifier.weight(1f)) } }
        item { StatCard("Most productive day", st.bestDay?.first?.format(DAY_FMT) ?: "—", st.bestDay?.let { Analytics.fmtHm(it.second) } ?: "no data", Modifier.fillMaxWidth()) }
        item { Panel { H2("Insights"); for (s in remember(sessions) { Analytics.insights(sessions, today) }) Text("•  $s", fontSize = 14.sp) } }

        item { Panel {
            H2("Study by hour of day"); val h = Analytics.hourly(rows); val mx = h.max()
            BarChartView((0..23).map { "%02d".format(it) }, h.toList(), h.mapIndexed { i, v -> "%02d:00–%02d:00 · %s".format(i, (i + 1) % 24, Analytics.fmtHm(v)) },
                h.map { it == mx && it > 0 }, labelEvery = 3) } }
        item { Panel {
            val ws = Analytics.weekStart(ref); val t = Analytics.dailyTotals(sessions, ws, ws.plusDays(6)); val days = (0..6).map { ws.plusDays(it.toLong()) }
            H2("Weekly study · ${ws.format(DateTimeFormatter.ofPattern("d MMM"))} – ${ws.plusDays(6).format(DateTimeFormatter.ofPattern("d MMM"))}")
            BarChartView(days.map { it.dayOfWeek.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() } }, days.map { t[it] ?: 0.0 },
                days.map { "${it.format(DAY_FMT)} · ${Analytics.fmtHm(t[it] ?: 0.0)}" }, days.map { (t[it] ?: 0.0) >= goal && goal > 0 }, goal) } }
        item { Panel {
            val ms = ref.withDayOfMonth(1); val t = Analytics.dailyTotals(sessions, ms, Analytics.monthEnd(ms)); val days = (0 until ms.lengthOfMonth()).map { ms.plusDays(it.toLong()) }
            H2("Monthly study · ${MONTHS[ms.monthValue - 1]} ${ms.year}"); Sub("Green = daily goal met")
            BarChartView(days.map { "${it.dayOfMonth}" }, days.map { t[it] ?: 0.0 },
                days.map { "${it.format(DAY_FMT)} · ${Analytics.fmtHm(t[it] ?: 0.0)}" + if ((t[it] ?: 0.0) >= goal && goal > 0) "  ✓ goal met" else "" },
                days.map { (t[it] ?: 0.0) >= goal && goal > 0 }, goal, labelEvery = 5) } }
        item { Panel {
            val t = Analytics.dailyTotals(sessions, LocalDate.of(ref.year, 1, 1), LocalDate.of(ref.year, 12, 31)); val m = DoubleArray(12)
            t.forEach { (d, v) -> m[d.monthValue - 1] += v }
            H2("Yearly study · ${ref.year}")
            BarChartView(MONTHS, m.toList(), m.mapIndexed { i, v -> "${MONTHS[i]} ${ref.year} · ${"%.1f".format(v / 3600)} h" }, List(12) { false }) } }
        item { Panel { H2("Study activity"); Sub("Last 12 months")
            HeatmapView(remember(sessions) { Analytics.dailyTotals(sessions, today.minusDays(400), today) }, today, goal) } }
        item { Panel { H2("Study vs break time"); DonutView(st.studySeconds, st.breakSeconds) } }
        item { Panel {
            H2("Productivity trends"); Sub("Current period (top) vs previous")
            for ((name, cur, prev) in remember(sessions) { Analytics.trends(sessions, today) }) {
                val mx = maxOf(cur, prev, 1.0)
                Row(verticalAlignment = Alignment.CenterVertically) { Text(name, Modifier.weight(1f), fontSize = 14.sp)
                    val ch = if (prev > 0) (cur - prev) / prev * 100 else null
                    Text(ch?.let { "%+.0f%%".format(it) } ?: if (cur > 0) "new" else "—", fontWeight = FontWeight.Bold, color = if (ch == null) MaterialTheme.colorScheme.onSurfaceVariant else if (ch >= 0) GoodColor else BadColor) }
                LinearProgressIndicator(progress = { (cur / mx).toFloat() }, Modifier.fillMaxWidth().height(8.dp))
                LinearProgressIndicator(progress = { (prev / mx).toFloat() }, Modifier.fillMaxWidth().height(8.dp), color = MaterialTheme.colorScheme.outline)
                Sub("${Analytics.fmtHm(cur)} / ${Analytics.fmtHm(prev)}")
            }
        } }
    }
}
