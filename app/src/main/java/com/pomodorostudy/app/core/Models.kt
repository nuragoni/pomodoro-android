package com.pomodorostudy.app.core

enum class Phase(val key: String) { STUDY("study"), SHORT("short_break"), LONG("long_break") }
enum class Status { IDLE, RUNNING, PAUSED }

/** One stored timer phase. Times are epoch milliseconds, durations are seconds of *active* time. */
data class SessionRecord(
    val id: Long = 0, val date: String, val startTs: Long, val endTs: Long,
    val type: String, val planned: Int, val actual: Int, val status: String,   // completed | skipped | incomplete
)

data class Config(
    val studyMin: Int = 25, val shortMin: Int = 5, val longMin: Int = 15,
    val interval: Int = 4, val auto: Boolean = true,
)

/** Everything the engine needs from the outside world (Android implements it; tests fake it). */
interface EngineHost {
    fun now(): Long
    fun record(r: SessionRecord): SessionRecord
    /** study_done, break_done, paused, resumed, long_break_started */
    fun event(name: String)
    fun phaseFinished(finished: Phase, next: Phase, auto: Boolean)
    fun changed()
}
