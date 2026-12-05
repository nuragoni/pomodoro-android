package com.pomodorostudy.app

import com.pomodorostudy.app.core.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Plain assertion-based checks so they run under JUnit (Gradle) and as a standalone JVM program. */
object CoreChecks {
    class Fake(var t: Long) : EngineHost {
        val rows = ArrayList<SessionRecord>(); val events = ArrayList<String>(); val finished = ArrayList<Triple<Phase, Phase, Boolean>>()
        override fun now() = t
        override fun record(r: SessionRecord): SessionRecord { val x = r.copy(id = rows.size + 1L); rows += x; return x }
        override fun event(name: String) { events += name }
        override fun phaseFinished(finished: Phase, next: Phase, auto: Boolean) { this.finished += Triple(finished, next, auto) }
        override fun changed() {}
        fun adv(sec: Long) { t += sec * 1000 }
    }
    private fun check(c: Boolean, msg: String) { if (!c) throw AssertionError(msg) }
    private fun <T> eq(a: T, b: T, msg: String) { if (a != b) throw AssertionError("$msg: expected $b but was $a") }
    private val zone = ZoneId.systemDefault()
    private fun base() = LocalDate.now().atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
    private fun setup(cfg: Config = Config()): Pair<Fake, Engine> { val f = Fake(base()); var c = cfg; return f to Engine(f, { c }, zone) }
    private fun Engine.run(f: Fake, sec: Int) { repeat(sec) { f.adv(1); tick() } }

    val all: List<Pair<String, () -> Unit>> = listOf(
        "defaults and auto transition" to {
            val (f, e) = setup(); eq(e.duration, 1500, "study duration"); e.start(); e.run(f, 1500)
            eq(e.phase to e.status, Phase.SHORT to Status.RUNNING, "break auto-started"); eq(e.duration, 300, "break duration")
            e.run(f, 300); eq(e.phase, Phase.STUDY, "back to study")
            eq(f.rows.map { Triple(it.type, it.status, it.actual) }, listOf(Triple("study", "completed", 1500), Triple("short_break", "completed", 300)), "rows")
            check("study_done" in f.events && "break_done" in f.events, "sounds")
        },
        "long break after four sessions" to {
            val (f, e) = setup(); e.start()
            for (i in 0 until 4) { e.run(f, 1500); if (i < 3) { eq(e.phase, Phase.SHORT, "short"); e.run(f, 300) } }
            eq(e.phase to e.duration, Phase.LONG to 900, "long break"); check("long_break_started" in f.events, "long sound")
            e.run(f, 900); eq(e.phase to e.cycle, Phase.STUDY to 0, "cycle reset")
            eq(f.rows.count { it.type == "study" && it.status == "completed" }, 4, "4 completed")
        },
        "manual mode waits" to {
            val (f, e) = setup(Config(auto = false)); e.start(); e.run(f, 1500)
            eq(e.phase to e.status, Phase.SHORT to Status.IDLE, "waiting"); eq(f.finished.last(), Triple(Phase.STUDY, Phase.SHORT, false), "finished")
            f.adv(600); e.tick(); eq(f.rows.size, 1, "nothing counted while waiting")
        },
        "pause excluded from study time" to {
            val (f, e) = setup(); e.start(); e.run(f, 600); e.pause(); f.adv(3600); e.tick()
            eq(Math.round(e.elapsedSec()).toInt(), 600, "paused time"); e.resume(); e.run(f, 900)
            eq(f.rows[0].status to f.rows[0].actual, "completed" to 1500, "actual"); check("paused" in f.events && "resumed" in f.events, "events")
        },
        "skip and reset are not completed" to {
            val (f, e) = setup(); e.start(); e.run(f, 300); e.skip()
            eq(f.rows[0].status, "skipped", "skipped"); eq(e.cycle, 0, "cycle"); eq(e.phase, Phase.SHORT, "phase")
            e.run(f, 120); e.reset(); eq(f.rows.last().status, "incomplete", "reset"); eq(f.rows.count { it.status == "completed" }, 0, "none completed")
        },
        "sleep gap uses wall clock" to {
            val (f, e) = setup(); e.start(); e.run(f, 60); f.adv(600); e.tick()
            eq(Math.round(e.elapsedSec()).toInt(), 660, "elapsed"); f.adv(5000); e.tick()
            eq(f.rows[0].actual, 1500, "capped"); check(f.rows[0].endTs <= f.t, "end in the past"); eq(e.phase, Phase.SHORT, "next")
        },
        "end time for alarm" to {
            val (f, e) = setup(); e.start(); f.adv(100); eq(e.endAtMs(), f.t + 1400_000, "end"); e.pause(); eq(e.endAtMs(), null, "no end when paused")
        },
        "process death keeps timer; reboot restores paused" to {
            val (f, e) = setup(); e.start(); e.run(f, 400); val saved = e.serialize()
            f.adv(200)
            val e2 = Engine(f, { Config() }, zone); e2.restore(saved, rebooted = false)
            eq(e2.status, Status.RUNNING, "still running"); eq(Math.round(e2.elapsedSec()).toInt(), 600, "wall clock continues")
            val e3 = Engine(f, { Config() }, zone); f.adv(7200); e3.restore(saved, rebooted = true)
            eq(e3.status to e3.recovered, Status.PAUSED to true, "paused after reboot"); check(Math.abs(e3.elapsedSec() - 400) < 1.5, "no phantom time")
            eq(f.rows.size, 0, "nothing recorded wrongly")
        },
        "shutdown records incomplete" to {
            val (f, e) = setup(); e.start(); e.run(f, 200); e.shutdown(); eq(f.rows.map { it.status to it.actual }, listOf("incomplete" to 200), "rows")
        },
        "stats and streaks" to {
            val today = LocalDate.now(); val f = Fake(0); val rows = ArrayList<SessionRecord>()
            fun add(d: LocalDate, h: Int, min: Int, status: String = "completed", type: String = "study") {
                val s = d.atTime(LocalTime.of(h, 0)).atZone(zone).toInstant().toEpochMilli()
                rows += SessionRecord(rows.size + 1L, d.toString(), s, s + min * 60000L, type, min * 60, min * 60, status) }
            for (i in 0..2) add(today.minusDays(i.toLong()), 9, 25)
            add(today, 14, 50); add(today, 14, 5, type = "short_break"); add(today, 16, 10, "skipped"); add(today.minusDays(10), 9, 25)
            val st = Analytics.computeStats(Analytics.inRange(rows, today, today), today, today, today, 3600.0)
            eq(listOf(st.completed, st.breaks, st.longest), listOf(2, 1, 3000), "counts"); eq(st.studyMinutes, 85, "minutes"); eq(st.goalRate, 1.0, "goal rate")
            val sk = Analytics.streaks(rows, today); eq(listOf(sk.current, sk.longest, sk.totalDays), listOf(3, 3, 4), "streaks")
            eq(Analytics.periodRange("this_week", today, null, null).first.dayOfWeek.value, 1, "week starts Monday")
            check(Analytics.insights(rows, today).isNotEmpty(), "insights")
            check(Analytics.trends(rows, today).size == 3, "trends")
            check(f.now() == 0L, "fake")
        },
        "hourly split across hours" to {
            val d = LocalDate.now(); val s = d.atTime(9, 30).atZone(zone).toInstant().toEpochMilli()
            val h = Analytics.hourly(listOf(SessionRecord(1, d.toString(), s, s + 3600_000, "study", 3600, 3600, "completed")), zone)
            check(Math.abs(h[9] - 1800) < 1 && Math.abs(h[10] - 1800) < 1, "split 50/50")
        },
        "sounds are valid wav files" to {
            for ((k, _) in Synth.LIBRARY) { val b = Synth.wavBytes(k); eq(String(b, 0, 4), "RIFF", "$k header"); check(b.size > 8000, "$k length"); check(Synth.lengthSeconds(k) < 2.5, "$k short") }
            eq(Synth.EVENTS.size, 6, "six events"); check(Synth.EVENTS.map { it.default }.toSet().size == 6, "distinct defaults")
        },
    )

    fun runAll(): Int { var failed = 0
        for ((name, fn) in all) try { fn(); println("PASS  $name") } catch (t: Throwable) { failed++; println("FAIL  $name -> ${t.message}") }
        return failed }
}
