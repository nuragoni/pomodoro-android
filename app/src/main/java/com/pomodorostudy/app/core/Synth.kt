package com.pomodorostudy.app.core

import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Pleasant synthesised notification sounds (no audio assets needed). Mirrors the desktop app. */
object Synth {
    const val SR = 22050
    val LIBRARY = linkedMapOf("bell" to "Glass Bell", "chime" to "Soft Chime", "marimba" to "Marimba", "pluck" to "Soft Pluck",
        "rise" to "Rising Tones", "fall" to "Falling Tones", "drop" to "Water Drop", "gong" to "Warm Gong")
    /** event id, label, spec letter, default sound */
    val EVENTS = listOf(
        Quad("study_done", "Study session completed", "A", "bell"), Quad("break_done", "Break time completed", "B", "chime"),
        Quad("paused", "Timer paused", "C", "drop"), Quad("resumed", "Timer resumed", "D", "pluck"),
        Quad("long_break_started", "Long break started", "E", "gong"), Quad("goal_achieved", "Daily study goal achieved", "F", "marimba"))
    data class Quad(val id: String, val label: String, val letter: String, val default: String)

    private fun tone(buf: MutableList<Double>, start: Double, freq: Double, dur: Double, amp: Double = 0.5,
                     partials: List<Pair<Double, Double>> = listOf(1.0 to 1.0, 2.0 to 0.25, 3.0 to 0.08), decay: Double = 3.0) {
        val n0 = (start * SR).toInt(); val n = (dur * SR).toInt()
        while (buf.size < n0 + n) buf.add(0.0)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val env = min(1.0, t / 0.006) * exp(-decay * t) * min(1.0, (dur - t) / 0.03)
            var v = 0.0; for ((m, a) in partials) v += a * sin(2 * PI * freq * m * t)
            buf[n0 + i] = buf[n0 + i] + amp * env * v
        }
    }

    fun synth(name: String): DoubleArray {
        val b = ArrayList<Double>()
        when (name) {
            "bell" -> tone(b, 0.0, 1046.5, 1.6, 0.45, listOf(1.0 to 1.0, 2.76 to .4, 5.4 to .15), 3.2)
            "chime" -> { tone(b, 0.0, 659.25, 1.0, .4, decay = 4.0); tone(b, .18, 880.0, 1.2, .4, decay = 3.5) }
            "marimba" -> listOf(523.25, 659.25, 784.0).forEachIndexed { i, f -> tone(b, i * .14, f, .6, .42, listOf(1.0 to 1.0, 4.0 to .3), 7.0) }
            "pluck" -> tone(b, 0.0, 392.0, .7, .5, listOf(1.0 to 1.0, 2.0 to .4, 3.0 to .2), 8.0)
            "rise" -> listOf(440.0, 554.37, 659.25).forEachIndexed { i, f -> tone(b, i * .16, f, if (i == 2) .7 else .45, .38, decay = 4.5) }
            "fall" -> listOf(659.25, 554.37, 440.0).forEachIndexed { i, f -> tone(b, i * .16, f, if (i == 2) .7 else .45, .38, decay = 4.5) }
            "drop" -> { val n = (.45 * SR).toInt(); var ph = 0.0
                for (i in 0 until n) { val t = i.toDouble() / SR; ph += 2 * PI * (1100 * exp(-t * 9) + 380) / SR
                    b.add(.5 * sin(ph) * exp(-t * 7) * min(1.0, t / .004)) } }
            "gong" -> tone(b, 0.0, 196.0, 2.0, .5, listOf(1.0 to 1.0, 2.01 to .5, 2.99 to .3, 4.2 to .15), 2.2)
        }
        val peak = (b.maxOfOrNull { abs(it) } ?: 1.0).let { if (it == 0.0) 1.0 else it }
        return DoubleArray(b.size) { b[it] / peak * 0.8 }
    }

    fun wavBytes(name: String): ByteArray {
        val s = synth(name); val data = s.size * 2
        val o = ByteArrayOutputStream()
        fun i32(v: Int) { o.write(v and 255); o.write(v shr 8 and 255); o.write(v shr 16 and 255); o.write(v shr 24 and 255) }
        fun i16(v: Int) { o.write(v and 255); o.write(v shr 8 and 255) }
        o.write("RIFF".toByteArray()); i32(36 + data); o.write("WAVEfmt ".toByteArray()); i32(16); i16(1); i16(1); i32(SR); i32(SR * 2); i16(2); i16(16)
        o.write("data".toByteArray()); i32(data)
        for (x in s) i16((x.coerceIn(-1.0, 1.0) * 32767).toInt())
        return o.toByteArray()
    }

    fun lengthSeconds(name: String) = synth(name).size.toDouble() / SR
}
