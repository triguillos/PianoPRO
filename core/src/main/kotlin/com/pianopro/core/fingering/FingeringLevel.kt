package com.pianopro.core.fingering

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.math.floor

/** Cuánta digitación se escribe en la partitura. */
enum class FingeringLevel(val etiqueta: String) {
    NONE("no"),
    /** Solo donde hace falta: comienzo, cambios de posición de la mano, pasos y cruces del pulgar y cambios de dedo
     *  en nota repetida, y cada pasaje solo la primera vez que aparece. */
    BASIC("básica"),
    /** Lo de la básica cada vez que ocurre, más la primera nota de cada compás y la que sigue a un silencio. */
    MEDIUM("media"),
    /** Todas las notas. */
    FULL("completa");

    fun next(): FingeringLevel = entries[(ordinal + 1) % entries.size]
}

/**
 * Elige qué dedos se escriben según el [FingeringLevel], como hacen las ediciones: un número donde la mano cambia
 * de posición (la "posición" es dónde quedaría el pulgar: tecla menos dedo), donde pasa o cruza el pulgar o donde
 * se cambia de dedo en una nota repetida. Los dedos escritos en la partitura original se muestran siempre.
 */
object FingeringSelector {

    private fun keyX(pitch: Int): Double {
        val pc = ((pitch % 12) + 12) % 12
        val white = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 3.0, 3.5, 4.0, 4.5, 5.0, 5.5, 6.0)
        return Math.floorDiv(pitch, 12) * 7 + white[pc]
    }

    fun select(score: Score, fingers: Map<ScoreNote, Int>, level: FingeringLevel): Map<ScoreNote, Int> {
        if (level == FingeringLevel.NONE) return emptyMap()
        if (level == FingeringLevel.FULL) return fingers
        val out = HashMap<ScoreNote, Int>()
        // Dígitos escritos en la partitura original: siempre
        for (n in score.notes) n.finger?.let { out[n] = it }
        val m = score.measureLengthBeats
        fun bar(b: Double) = if (score.pickupBeats > 0 && b < score.pickupBeats - 1e-6) 0 else floor((b - score.pickupBeats) / m + 1e-6).toInt() + 1
        for (hand in Hand.entries) {
            val sign = if (hand == Hand.RIGHT) 1 else -1
            val evs = score.notes.filter { it.hand == hand && it in fingers }
                .sortedWith(compareBy({ it.startBeat }, { it.pitch }))
                .fold(mutableListOf<MutableList<ScoreNote>>()) { acc, n ->
                    if (acc.isNotEmpty() && n.startBeat - acc.last().first().startBeat <= 0.06) acc.last() += n else acc += mutableListOf(n)
                    acc
                }
            val seen = HashSet<String>()
            var prev: List<ScoreNote>? = null
            var prevPos = Double.NaN
            var lastBar = -1
            for (ev in evs) {
                // Posición de la mano: dónde quedaría el pulgar según la nota más cercana al pulgar
                val low = ev.minBy { sign * it.pitch }
                val pos = sign * keyX(low.pitch) - (fingers.getValue(low) - 1)
                val p = prev
                val afterRest = p == null || ev.first().startBeat - p.maxOf { it.startBeat + it.durationBeats } >= 0.99
                val substitution = p != null && ev.any { n -> p.any { it.pitch == n.pitch && fingers[it] != fingers[n] } }
                val shift = prevPos.isNaN() || abs(pos - prevPos) >= 1.0
                val key = (p?.joinToString(",") { "${it.pitch}:${fingers[it]}" } ?: "-") + ">" + ev.joinToString(",") { "${it.pitch}:${fingers[it]}" }
                val important = p == null || shift || substitution
                val firstInBar = bar(ev.first().startBeat) != lastBar
                val show = when (level) {
                    FingeringLevel.BASIC -> important && key !in seen
                    else -> important || firstInBar || afterRest
                }
                if (show) for (n in ev) out.putIfAbsent(n, fingers.getValue(n))
                if (important) seen += key
                prev = ev; prevPos = pos; lastBar = bar(ev.first().startBeat)
            }
        }
        return out
    }
}
