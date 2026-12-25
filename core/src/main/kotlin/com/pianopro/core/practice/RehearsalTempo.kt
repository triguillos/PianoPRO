package com.pianopro.core.practice

import com.pianopro.core.model.Hand
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** Tempo (proporción del real) al que se empieza a ensayar un pasaje y al que se da por bueno. */
data class TempoPlan(val start: Double, val goal: Double)

/** Metrónomo al cambiar el tempo recomendado de lo que se toca: lo sigue, salvo que el alumno lo haya puesto a mano en otro. */
fun metronomeAfter(current: Int, oldDefault: Int, newDefault: Int): Int = if (current == oldDefault) newDefault else current

/**
 * A qué velocidad conviene ensayar cada pasaje, según lo que pide a las manos.
 *
 * Se mira cuántos ataques por segundo tiene cada mano a su tempo en los momentos más exigentes; cuestan más los
 * acordes, los saltos y las manos que no van a la vez. La velocidad propuesta es la que deja ese trabajo en algo
 * cómodo para empezar ([START]) y para darlo por aprendido ([GOAL]). Lo sencillo sale casi a su tempo (ir muy lento
 * no ayuda, cuesta más llevar el pulso); lo que ya pide bastante empieza más despacio de lo que tocaría en proporción
 * ([START_CURVE]), para afianzar las notas antes de correr, y lo rapidísimo, en el mínimo.
 */
class RehearsalTempo(private val score: Score, targetBpm: Double = score.baseTempo) {
    companion object {
        /** Trabajo cómodo por segundo (un ataque de una sola nota, sin saltos, cuenta 1) al empezar y al dar la frase por buena. */
        const val START = 2.2
        const val GOAL = 3.3
        const val MIN_START = 0.2
        const val MIN_GOAL = 0.3
        /** Más de 1: al empezar, el tempo baja más de lo que sube el trabajo (una obra rápida se empieza sin prisa). */
        const val START_CURVE = 1.15
        /** Menos de 1: para darla por buena baja algo menos, porque a esas alturas las notas ya están aprendidas. */
        const val GOAL_CURVE = 0.9
        /** La de las versiones 0.19.0 a 0.25.0, para las dos velocidades (ver [previous]). */
        private const val OLD_CURVE = 0.8
        /** Intervalos entre ataques que se miran seguidos: un adorno suelto no convierte en rápida una frase tranquila. */
        private const val WINDOW = 6
        /** Mano quieta: hasta una quinta de desplazamiento no es un salto. */
        private const val STILL = 7
    }

    private class Attack(val ms: Double, val bar: Int, val cost: Double)

    private val scale = score.baseTempo / targetBpm
    private fun key(b: Double) = Math.round(b * 48)

    private val byHand: Map<Hand, List<Attack>> = Hand.entries.associateWith { h -> attacks(score.notes.filter { it.hand == h }) }
    private val cache = HashMap<Triple<Int, Int, HandSelection>, TempoPlan>()

    private fun attacks(notes: List<ScoreNote>): List<Attack> {
        val out = ArrayList<Attack>()
        var before: List<Int>? = null
        for ((k, g) in notes.groupBy { key(it.startBeat) }.toSortedMap()) {
            val p = g.map { it.pitch }.distinct().sorted()
            val move = before?.let { b -> minOf(abs(p.first() - b.first()), abs(p.last() - b.last())) } ?: 0
            val chord = 0.15 * minOf(p.size - 1, 4)
            val leap = 0.08 * (move - STILL).coerceIn(0, 12)
            // Repetir lo mismo cuesta menos: no hay que buscar teclas
            val same = if (p == before) 0.8 else 1.0
            out += Attack(score.beatToMs(k / 48.0) * scale, maxOf(1, score.measureOf(k / 48.0)), (1 + chord + leap) * same)
            before = p
        }
        return out
    }

    /** Trabajo por segundo de una mano en los momentos más exigentes del pasaje. */
    private fun effort(all: List<Attack>): Double {
        if (all.size < 2) return 0.0
        val w = minOf(WINDOW, all.size - 1)
        val rates = (0 until all.size - w).map { i ->
            (1..w).sumOf { all[i + it].cost } / ((all[i + w].ms - all[i].ms) / 1000.0).coerceAtLeast(0.05)
        }.sorted()
        return rates[((rates.size - 1) * 0.9).roundToInt()]
    }

    /** Trabajo por segundo del pasaje a su tempo. */
    fun effort(fromBar: Int, toBar: Int, hand: HandSelection): Double {
        val parts = Hand.entries.filter { hand.includes(it) }.map { h -> byHand.getValue(h).filter { it.bar in fromBar..toBar } }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return 0.0
        val hardest = parts.maxOf { effort(it) }
        if (parts.size < 2) return hardest
        // Ataques en los que toca una mano y la otra no: es lo que cuesta coordinar
        val a = parts[0].map { it.ms.roundToInt() }.toSet(); val b = parts[1].map { it.ms.roundToInt() }.toSet()
        val apart = minOf(1.0, 2.0 * minOf((a - b).size, (b - a).size) / (a + b).size)
        return hardest * (1.15 + 0.35 * apart)
    }

    fun plan(fromBar: Int, toBar: Int, hand: HandSelection): TempoPlan =
        cache.getOrPut(Triple(fromBar, toBar, hand)) { compute(fromBar, toBar, hand, START_CURVE, GOAL_CURVE) }

    /** Lo que se proponía hasta la 0.25.0: sirve para reconocer un ensayo guardado que aún está en esa velocidad. */
    fun previous(fromBar: Int, toBar: Int, hand: HandSelection): TempoPlan = compute(fromBar, toBar, hand, OLD_CURVE, OLD_CURVE)

    private fun compute(fromBar: Int, toBar: Int, hand: HandSelection, startCurve: Double, goalCurve: Double): TempoPlan {
        val e = effort(fromBar, toBar, hand).coerceAtLeast(0.01)
        fun step(x: Double) = Math.floor(x * 20 + 1e-6) / 20   // de 5 en 5 %
        val start = step((START / e).pow(startCurve)).coerceIn(MIN_START, 1.0)
        return TempoPlan(start, step((GOAL / e).pow(goalCurve)).coerceIn(maxOf(MIN_GOAL, start), 1.0))
    }
}
