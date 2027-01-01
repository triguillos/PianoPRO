package com.pianopro.core.game

import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * El sonido de las consolas antiguas para los juegos: ondas cuadradas, un bajo triangular y ruido para la batería.
 * Las notas se piden con la hora a la que tienen que sonar y entran clavadas en su muestra, vaya como vaya la pantalla.
 */
class ChipSynth(private val rate: Int) {
    private class Voice(val part: GameNote.Part, val pitch: Int, val vol: Float, val start: Long, val end: Long, val inc: Double) { var phase = 0.0; var env = 0f; var killed = false; var age = 0 }
    private class Asked(val part: GameNote.Part, val pitch: Int, val vol: Float, val at: Long, val len: Long)

    private val asked = ConcurrentLinkedQueue<Asked>()
    @Volatile private var clearAsked = false
    private val voices = ArrayList<Voice>()
    private var pos = 0L; private var anchorPos = 0L; private var anchorNanos = 0L
    private var noise = 0x4567; private var hiss = 0f
    /** Lo que se calcula por delante del reloj, en nanos: la salida de audio llena su reserva antes de empezar. */
    @Volatile var lead = 0L; private set
    @Volatile var volume = 1f
    val active get() = voices.isNotEmpty() || asked.isNotEmpty() || clearAsked
    /** Queda algo por sonar, sin contar lo que se está callando. Solo para el hilo de audio. */
    val pending get() = asked.isNotEmpty() || (!clearAsked && voices.any { !it.killed })

    /** [atNanos] y [lengthNanos] van con System.nanoTime(). */
    fun play(part: GameNote.Part, pitch: Int, vol: Float, atNanos: Long, lengthNanos: Long) { asked += Asked(part, pitch, vol, atNanos, lengthNanos) }
    /** Calla todo, sin chasquido, y olvida lo que estaba por sonar. */
    fun clear() { asked.clear(); clearAsked = true }

    /** Suma [n] muestras a los dos canales. */
    fun render(left: FloatArray, right: FloatArray, n: Int, nowNanos: Long) {
        fun frames(nanos: Long) = nanos * rate / 1_000_000_000
        if (anchorNanos == 0L) { anchorNanos = nowNanos; anchorPos = pos }
        var expected = anchorPos + frames(nowNanos - anchorNanos)
        // La salida se ha parado un rato (o ha cambiado): se vuelve a poner en hora
        if (expected - pos > rate / 10 || pos - expected > rate / 2) { anchorNanos = nowNanos; anchorPos = pos; expected = pos }
        lead = (pos - expected) * 1_000_000_000 / rate
        if (clearAsked) { clearAsked = false; voices.removeAll { it.start > pos }; voices.forEach { it.killed = true } }
        while (true) {
            val a = asked.poll() ?: break
            val s = max(pos, anchorPos + frames(a.at - anchorNanos))
            voices += Voice(a.part, a.pitch, a.vol, s, s + max(1L, frames(a.len)), 440.0 * 2.0.pow((a.pitch - 69) / 12.0) / rate)
        }
        val attack = 1f / (0.002f * rate); val release = exp(-1.0 / (0.02 * rate)).toFloat(); val kill = exp(-1.0 / (0.005 * rate)).toFloat()
        for (v in voices) {
            if (v.start >= pos + n) continue
            val fall = exp(-1.0 / (when (v.part) { GameNote.Part.BATERIA -> DRUM_TIME[v.pitch]; GameNote.Part.BAJO -> 0.9; GameNote.Part.ARPEGIO -> 0.18; else -> 0.35 } * rate)).toFloat()
            val gain = volume * v.vol * when (v.part) { GameNote.Part.BAJO -> 0.30f; GameNote.Part.ARPEGIO -> 0.055f; GameNote.Part.MELODIA -> 0.09f; GameNote.Part.EFECTO -> 0.12f; GameNote.Part.BATERIA -> DRUM_GAIN[v.pitch] }
            val pan = when (v.part) { GameNote.Part.ARPEGIO -> -0.35f; GameNote.Part.MELODIA -> 0.25f; else -> 0f }
            for (i in max(0L, v.start - pos).toInt() until n) {
                if (v.age * attack < 1f && !v.killed) v.env = min(1f, (v.age + 1) * attack)
                else v.env *= if (v.killed) kill else if (pos + i >= v.end && v.part != GameNote.Part.BATERIA) release else fall
                val w = when (v.part) {
                    GameNote.Part.BATERIA -> drum(v)
                    GameNote.Part.BAJO -> { val p = v.phase.toFloat(); if (p < 0.5f) 4 * p - 1 else 3 - 4 * p }
                    GameNote.Part.MELODIA -> pulse(v, 0.25)
                    GameNote.Part.EFECTO -> pulse(v, 0.125) * 1.3f
                    GameNote.Part.ARPEGIO -> pulse(v, 0.5)
                }
                v.phase += v.inc; if (v.phase >= 1) v.phase -= 1.0
                v.age++
                val s = w * v.env * gain
                left[i] += s * (1 - pan); right[i] += s * (1 + pan)
            }
        }
        pos += n
        voices.removeAll { it.start < pos && it.env < 0.0005f && it.age > 100 }
    }

    /** Onda cuadrada con las esquinas suavizadas, para que en los agudos no chirríe. */
    private fun pulse(v: Voice, duty: Double): Float {
        fun blep(p: Double): Double = when { p < v.inc -> { val t = p / v.inc; t + t - t * t - 1 }; p > 1 - v.inc -> { val t = (p - 1) / v.inc; t * t + t + t + 1 }; else -> 0.0 }
        var s = if (v.phase < duty) 1.0 else -1.0
        s += blep(v.phase); s -= blep((v.phase - duty + 1) % 1.0)
        return (s - (2 * duty - 1)).toFloat()
    }

    private fun drum(v: Voice): Float {
        noise = (noise shr 1) xor (if (noise and 1 == 1) 0xB400 else 0)
        val h = (noise and 0xFFFF) / 32768f - 1f
        val high = h - hiss; hiss += (h - hiss) * 0.25f
        return when (v.pitch) {
            GameNote.BOMBO -> { val t = v.age.toDouble() / rate; sin(2 * PI * (48 * t + 5.5 * (1 - exp(-t * 28)))).toFloat() }
            GameNote.CAJA -> h * 0.7f + sin(2 * PI * 190 * v.age / rate).toFloat() * 0.4f
            else -> high
        }
    }

    private companion object {
        val DRUM_TIME = doubleArrayOf(0.13, 0.07, 0.025); val DRUM_GAIN = floatArrayOf(0.42f, 0.13f, 0.09f)
    }
}
