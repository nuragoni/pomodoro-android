package com.pomodorostudy.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

/**
 * Pomodoro state machine. Same rules as the desktop app:
 *  - wall-clock based (survives sleep/doze/process death), only RUNNING time counts
 *  - only phases that reach zero are "completed"; skip/reset/quit store partial time as skipped/incomplete
 */
class Engine(
    private val host: EngineHost,
    private val cfg: () -> Config,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    var phase = Phase.STUDY; private set
    var status = Status.IDLE; private set
    var cycle = 0; private set
    var duration = 0; private set            // seconds
    var recovered = false
    private var startedWall = 0L
    private var accMs = 0L
    private var runSince = 0L

    private class Snap(val phase: Phase, val started: Long, val duration: Int, val end: Long, val actual: Double)

    init { duration = durationFor(Phase.STUDY) }

    val interval get() = max(1, cfg().interval)
    fun durationFor(p: Phase) = max(1, when (p) { Phase.STUDY -> cfg().studyMin; Phase.SHORT -> cfg().shortMin; Phase.LONG -> cfg().longMin }) * 60

    fun elapsedMs(now: Long = host.now()): Long = if (status == Status.RUNNING) accMs + max(0L, now - runSince) else accMs
    fun elapsedSec() = elapsedMs() / 1000.0
    fun remainingSec() = max(0.0, duration - elapsedSec())
    fun fraction() = if (duration > 0) min(1.0, elapsedSec() / duration) else 0.0
    /** Wall-clock time the running phase ends (for AlarmManager / notification chronometer). */
    fun endAtMs(): Long? = if (status == Status.RUNNING) runSince + (duration * 1000L - accMs) else null
    fun liveStudySeconds() = if (phase == Phase.STUDY && status != Status.IDLE) elapsedSec() else 0.0
    fun nextPhaseAfter(p: Phase) = if (p == Phase.STUDY) (if (cycle >= interval) Phase.LONG else Phase.SHORT) else Phase.STUDY
    fun canReset() = status != Status.IDLE || cycle > 0 || phase != Phase.STUDY

    // ---- actions ---------------------------------------------------------
    fun toggle() = when (status) { Status.IDLE -> start(); Status.RUNNING -> pause(); Status.PAUSED -> resume() }

    fun start() {
        if (status != Status.IDLE) return
        val now = host.now()
        duration = durationFor(phase); startedWall = now; accMs = 0; runSince = now; status = Status.RUNNING
        if (phase == Phase.LONG) host.event("long_break_started")
        host.changed()
    }

    fun pause() {
        if (status != Status.RUNNING) return
        accMs = elapsedMs(); status = Status.PAUSED
        host.event("paused"); host.changed()
    }

    fun resume() {
        if (status != Status.PAUSED) return
        runSince = host.now(); status = Status.RUNNING
        host.event("resumed"); host.changed()
    }

    fun skip() {
        val now = host.now(); val finished = phase; val snap = snapshot(now)
        val nxt = if (finished == Phase.STUDY) nextPhaseAfter(Phase.STUDY) else { if (finished == Phase.LONG) cycle = 0; Phase.STUDY }
        resetPhase(nxt); record(snap, "skipped")
        if (cfg().auto) start() else host.changed()
    }

    /** Running/paused: discard this phase. Idle: restart the cycle at session 1. */
    fun reset() {
        if (status != Status.IDLE) { val s = snapshot(host.now()); resetPhase(phase); record(s, "incomplete") }
        else { cycle = 0; resetPhase(Phase.STUDY) }
        host.changed()
    }

    /** Call from a timer and from the AlarmManager receiver. Returns true if a phase completed. */
    fun tick(): Boolean {
        if (status == Status.RUNNING && elapsedMs() >= duration * 1000L) { complete(host.now()); return true }
        return false
    }

    private fun complete(now: Long) {
        val over = max(0L, elapsedMs(now) - duration * 1000L)       // time slept past the end
        val snap = Snap(phase, startedOrNow(now), duration, now - over, duration.toDouble())
        val finished = phase
        val nxt: Phase
        if (finished == Phase.STUDY) { cycle += 1; nxt = nextPhaseAfter(Phase.STUDY) }
        else { if (finished == Phase.LONG) cycle = 0; nxt = Phase.STUDY }
        resetPhase(nxt); record(snap, "completed")
        host.event(if (finished == Phase.STUDY) "study_done" else "break_done")
        val auto = cfg().auto
        host.phaseFinished(finished, nxt, auto)
        if (auto) start() else host.changed()
    }

    fun applyConfigChange() { if (status == Status.IDLE) { duration = durationFor(phase); host.changed() } }

    /** Normal exit/stop: store study progress as 'incomplete' (never completed). */
    fun shutdown() { if (status != Status.IDLE) { val s = snapshot(host.now()); resetPhase(phase); record(s, "incomplete"); host.changed() } }

    // ---- internals ---------------------------------------------------------
    private fun startedOrNow(now: Long) = if (startedWall == 0L) now else startedWall
    private fun snapshot(now: Long) = Snap(phase, startedOrNow(now), duration, now, elapsedMs(now) / 1000.0)
    private fun resetPhase(p: Phase) { phase = p; status = Status.IDLE; accMs = 0; runSince = 0; startedWall = 0; duration = durationFor(p) }
    private fun record(s: Snap, status: String) {
        val actual = Math.round(s.actual).toInt()
        if (status != "completed" && actual < 5) return
        val date = Instant.ofEpochMilli(s.started).atZone(zone).toLocalDate().toString()
        host.record(SessionRecord(0, date, s.started, s.end, s.phase.key, s.duration, actual, status))
    }

    // ---- persistence ----------------------------------------------------------
    fun serialize(): String = listOf("v1", phase.name, status.name, cycle, duration, startedWall, accMs, runSince, host.now(),
        LocalDate.now(zone)).joinToString("|")

    /**
     * @param rebooted true if the phone restarted / process lost its clock continuity: then a RUNNING timer is restored
     * PAUSED with only the time that was provably running (no phantom time).
     */
    fun restore(s: String?, rebooted: Boolean) {
        if (s.isNullOrBlank()) return
        try {
            val p = s.split("|"); if (p[0] != "v1") return
            val sameDay = p[9] == LocalDate.now(zone).toString()
            cycle = if (sameDay) p[3].toInt() else 0
            val ph = Phase.valueOf(p[1]); val st = Status.valueOf(p[2])
            if (st == Status.IDLE || !sameDay && st == Status.IDLE) { resetPhase(ph); host.changed(); return }
            phase = ph; duration = p[4].toInt(); startedWall = p[5].toLong(); accMs = p[6].toLong(); runSince = p[7].toLong()
            if (st == Status.RUNNING && rebooted) { accMs += max(0L, p[8].toLong() - runSince); status = Status.PAUSED; recovered = true }
            else status = st
            if (status == Status.PAUSED && accMs >= duration * 1000L) resetPhase(ph)
        } catch (e: Exception) { /* ignore corrupt state */ }
        host.changed()
    }
}
