package com.pomodorostudy.app.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** All statistics are computed from stored session rows, never from live timer state. */
object Analytics {
    val PERIODS = listOf("today" to "Today", "yesterday" to "Yesterday", "this_week" to "This Week", "last_week" to "Last Week",
        "this_month" to "This Month", "last_month" to "Last Month", "this_year" to "This Year", "last_year" to "Last Year",
        "all_time" to "All Time", "custom" to "Custom Date Range")

    fun weekStart(d: LocalDate): LocalDate = d.minusDays((d.dayOfWeek.value - 1).toLong())   // Monday
    fun monthEnd(d: LocalDate): LocalDate = d.withDayOfMonth(d.lengthOfMonth())

    fun periodRange(key: String, today: LocalDate, firstDate: LocalDate?, custom: Pair<LocalDate, LocalDate>?): Pair<LocalDate, LocalDate> = when (key) {
        "today" -> today to today
        "yesterday" -> today.minusDays(1) to today.minusDays(1)
        "this_week" -> weekStart(today).let { it to it.plusDays(6) }
        "last_week" -> weekStart(today).minusDays(7).let { it to it.plusDays(6) }
        "this_month" -> today.withDayOfMonth(1).let { it to monthEnd(it) }
        "last_month" -> today.withDayOfMonth(1).minusDays(1).let { it.withDayOfMonth(1) to it }
        "this_year" -> LocalDate.of(today.year, 1, 1) to LocalDate.of(today.year, 12, 31)
        "last_year" -> LocalDate.of(today.year - 1, 1, 1) to LocalDate.of(today.year - 1, 12, 31)
        "all_time" -> (firstDate ?: today) to today
        "custom" -> custom?.let { if (it.first <= it.second) it else it.second to it.first } ?: (today to today)
        else -> today to today
    }

    fun inRange(rows: List<SessionRecord>, a: LocalDate, b: LocalDate): List<SessionRecord> {
        val x = a.toString(); val y = b.toString(); return rows.filter { it.date in x..y }
    }

    /** {date -> study seconds} (all active study time, whatever the status) */
    fun dailyTotals(rows: List<SessionRecord>, a: LocalDate, b: LocalDate): Map<LocalDate, Double> {
        val out = HashMap<LocalDate, Double>()
        for (r in inRange(rows, a, b)) if (r.type == "study") out.merge(LocalDate.parse(r.date), r.actual.toDouble(), Double::plus)
        return out
    }

    data class Stats(
        val studySeconds: Double, val studyMinutes: Int, val studyHours: Double, val completed: Int, val avgSession: Double,
        val avgDaily: Double, val longest: Int, val breaks: Int, val breakSeconds: Double, val goalRate: Double?, val goalDays: Int,
        val days: Int, val bestDay: Pair<LocalDate, Double>?, val activeDays: Int,
    )

    fun computeStats(rows: List<SessionRecord>, d1: LocalDate, d2: LocalDate, today: LocalDate, goalSeconds: Double): Stats {
        val perDay = HashMap<String, Double>()
        var study = 0.0; var nStudy = 0; var completed = 0; var longest = 0; var breaks = 0; var breakS = 0.0
        for (r in rows) {
            if (r.type == "study") {
                study += r.actual; nStudy++; perDay.merge(r.date, r.actual.toDouble(), Double::plus)
                longest = max(longest, r.actual); if (r.status == "completed") completed++
            } else { breakS += r.actual; if (r.status == "completed") breaks++ }
        }
        val endEff = if (d2 < today) d2 else today
        val days = if (endEff >= d1) (endEff.toEpochDay() - d1.toEpochDay() + 1).toInt() else 0
        val goalDays = perDay.values.count { goalSeconds > 0 && it >= goalSeconds }
        val best = perDay.maxByOrNull { it.value }
        return Stats(study, Math.round(study / 60.0).toInt(), study / 3600, completed, if (nStudy > 0) study / nStudy else 0.0,
            if (days > 0) study / days else 0.0, longest, breaks, breakS, if (days > 0 && goalSeconds > 0) goalDays.toDouble() / days else null,
            goalDays, days, best?.let { LocalDate.parse(it.key) to it.value }, perDay.size)
    }

    /** Spreads each study session's active seconds over the clock hours it spanned. */
    fun hourly(rows: List<SessionRecord>, zone: ZoneId = ZoneId.systemDefault()): DoubleArray {
        val out = DoubleArray(24)
        for (r in rows) {
            if (r.type != "study") continue
            val s = r.startTs; val e = r.endTs
            if (e - s <= 1000) { out[Instant.ofEpochMilli(s).atZone(zone).hour] += r.actual.toDouble(); continue }
            var t = s
            while (t < e) {
                val z = Instant.ofEpochMilli(t).atZone(zone)
                val nextHour = z.withMinute(0).withSecond(0).withNano(0).plusHours(1).toInstant().toEpochMilli()
                val nxt = min(e, nextHour)
                out[z.hour] += r.actual * (nxt - t).toDouble() / (e - s); t = nxt
            }
        }
        return out
    }

    data class Streaks(val current: Int, val longest: Int, val totalDays: Int)

    fun streaks(rows: List<SessionRecord>, today: LocalDate): Streaks {
        val days = rows.filter { it.type == "study" && it.status == "completed" }.map { LocalDate.parse(it.date) }.toSortedSet()
        var cur = 0; var d = if (today in days) today else today.minusDays(1)
        while (d in days) { cur++; d = d.minusDays(1) }
        var longest = 0; var run = 0; var prev: LocalDate? = null
        for (x in days) { run = if (prev != null && x == prev.plusDays(1)) run + 1 else 1; longest = max(longest, run); prev = x }
        return Streaks(cur, longest, days.size)
    }

    data class Overview(val studySeconds: Double, val completed: Int, val breaks: Int)
    fun todayOverview(rows: List<SessionRecord>, today: LocalDate): Overview {
        val s = computeStats(inRange(rows, today, today), today, today, today, 0.0); return Overview(s.studySeconds, s.completed, s.breaks)
    }

    fun weekTotals(rows: List<SessionRecord>, today: LocalDate): Pair<LocalDate, Double> {
        val s = weekStart(today); return s to dailyTotals(rows, s, s.plusDays(6)).values.sum()
    }

    fun trends(rows: List<SessionRecord>, today: LocalDate): List<Triple<String, Double, Double>> {
        fun sum(a: LocalDate, b: LocalDate) = dailyTotals(rows, a, b).values.sum()
        val ws = weekStart(today); val ms = today.withDayOfMonth(1); val pm = ms.minusDays(1)
        return listOf(
            Triple("This week vs last", sum(ws, ws.plusDays(6)), sum(ws.minusDays(7), ws.minusDays(1))),
            Triple("This month vs last", sum(ms, monthEnd(ms)), sum(pm.withDayOfMonth(1), pm)),
            Triple("This year vs last", sum(LocalDate.of(today.year, 1, 1), LocalDate.of(today.year, 12, 31)),
                sum(LocalDate.of(today.year - 1, 1, 1), LocalDate.of(today.year - 1, 12, 31))),
        )
    }

    fun bestWindow(h: DoubleArray): Int? {
        val best = (0 until 24).maxByOrNull { h[it] + h[(it + 1) % 24] }!!
        return if (h[best] + h[(best + 1) % 24] > 0) best else null
    }

    fun insights(rows: List<SessionRecord>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<String> {
        val study = rows.filter { it.type == "study" }
        if (study.isEmpty()) return listOf("Complete a few study sessions and personal insights will appear here.")
        val out = ArrayList<String>()
        val perDay = HashMap<String, Double>()
        study.forEach { perDay.merge(it.date, it.actual.toDouble(), Double::plus) }
        if (perDay.size >= 3) {
            val wk = HashMap<DayOfWeek, MutableList<Double>>()
            perDay.forEach { (d, v) -> wk.getOrPut(LocalDate.parse(d).dayOfWeek) { ArrayList() }.add(v) }
            val (dow, vals) = wk.maxByOrNull { it.value.average() }!!
            out += "Your most productive day is ${dow.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}, averaging ${"%.1f".format(vals.average() / 3600)} h."
            bestWindow(hourly(study, zone))?.let { out += "You focus best between %02d:00 and %02d:00.".format(it, (it + 2) % 24) }
        }
        out += "On days you study you average ${"%.1f".format(perDay.values.average() / 3600)} h."
        val last7 = dailyTotals(rows, today.minusDays(6), today).values.sum()
        val prev7 = dailyTotals(rows, today.minusDays(13), today.minusDays(7)).values.sum()
        if (prev7 == 0.0 && last7 > 0) out += "You've started building momentum this week."
        else if (prev7 > 0) { val r = last7 / prev7
            out += if (r > 1.1) "Consistency is improving: you studied more in the last 7 days than the 7 before."
            else if (r < 0.9) "Study time dipped compared with the previous 7 days." else "Your study time is steady compared with the previous 7 days." }
        val st = streaks(rows, today)
        out += "Best streak: ${st.longest} day${if (st.longest != 1) "s" else ""} (current: ${st.current})."
        return out
    }

    data class DaySummary(val stats: Stats, val prevSeconds: Double, val goalMet: Boolean, val bestPeriod: String)
    fun dailySummary(rows: List<SessionRecord>, day: LocalDate, goalSeconds: Double): DaySummary {
        val st = computeStats(inRange(rows, day, day), day, day, day, goalSeconds)
        val prev = dailyTotals(rows, day.minusDays(1), day.minusDays(1)).values.sum()
        val h = bestWindow(hourly(inRange(rows, day, day)))
        return DaySummary(st, prev, goalSeconds > 0 && st.studySeconds >= goalSeconds, h?.let { "%02d:00 – %02d:00".format(it, (it + 2) % 24) } ?: "—")
    }

    fun fmtHm(seconds: Double): String { val m = Math.round(max(0.0, seconds) / 60).toInt(); val h = m / 60; val mm = m % 60
        return if (h > 0) "${h}h %02dm".format(mm) else "${mm}m" }

    fun motivation(studyS: Double, goalS: Double, streakNow: Int): String {
        if (goalS > 0 && studyS >= goalS) return "Daily goal reached. Anything more is a bonus."
        if (studyS <= 0) return if (streakNow >= 2) "One focused session keeps your $streakNow-day streak alive." else "Ready when you are. A single focused session is a great start."
        val left = max(0.0, goalS - studyS)
        return if (goalS > 0 && studyS / goalS < 0.5) "Good start: ${fmtHm(left)} to reach today's goal." else "More than halfway there: ${fmtHm(left)} to go."
    }
}
