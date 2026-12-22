package com.pianopro.core.eval

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Lo difícil que es tocar una pieza sin fallar ninguna nota y, según eso, cuántos fallos se admiten para superarla.
 *
 * No hay baremo oficial con porcentajes (ni ABRSM ni las programaciones de conservatorio los dan). De los estudios con
 * pianistas profesionales se toman dos ideas: fallan alrededor del 2,7 % de las notas (Repp, 1996) y fallan más cuantas
 * más notas por segundo hay (Flossmann y otros, 2010). Por eso lo sencillo se pide limpio y lo complejo admite algo.
 */
enum class Exigencia(val etiqueta: String, val porcentaje: Double) {
    /** Acordes y melodías sueltas, despacio: se pide sin fallos (con más de [NOTAS_LARGA] notas, uno). */
    MUY_SENCILLA("muy sencilla", 0.0),
    SENCILLA("sencilla", 0.01),
    INTERMEDIA("de dificultad media", 0.02),
    DIFICIL("difícil", 0.03);

    /** Notas que se pueden fallar (equivocadas, sin tocar o claramente de más) en una pieza de [notas] notas. */
    fun fallosAdmitidos(notas: Int): Int =
        if (this == MUY_SENCILLA) (if (notas > NOTAS_LARGA) 1 else 0) else Math.floor(notas * porcentaje + 0.5).toInt()

    /** «ningún fallo», «1 fallo» o «3 fallos». */
    fun textoFallos(notas: Int): String = when (val f = fallosAdmitidos(notas)) { 0 -> "ningún fallo"; 1 -> "1 fallo"; else -> "$f fallos" }

    companion object {
        const val NOTAS_LARGA = 60

        fun de(score: Score): Exigencia = indice(score).let { i ->
            when { i < 2.0 -> MUY_SENCILLA; i < 4.0 -> SENCILLA; i < 6.0 -> INTERMEDIA; else -> DIFICIL }
        }

        /**
         * Índice de dificultad de 0 a 10 a partir de lo que piden las notas a su tempo: ataques y notas por segundo,
         * independencia de las manos, desplazamientos y cuántas teclas distintas hay que controlar.
         */
        fun indice(score: Score): Double {
            val notes = score.notes
            if (notes.size < 2) return 0.0
            fun key(b: Double) = Math.round(b * 48)
            val onsets = notes.map { key(it.startBeat) }.distinct().sorted()
            val seconds = max(1.0, (score.beatToMs(onsets.last() / 48.0) - score.beatToMs(onsets.first() / 48.0)) / 1000.0)
            val attacks = (onsets.size - 1) / seconds
            val perSecond = notes.size / seconds
            // Ataques en los que una mano toca y la otra no, cuando las dos tienen parte
            val r = notes.filter { it.hand == Hand.RIGHT }.map { key(it.startBeat) }.toSet()
            val l = notes.filter { it.hand == Hand.LEFT }.map { key(it.startBeat) }.toSet()
            val independence = if (r.isEmpty() || l.isEmpty()) 0.0 else 2.0 * min(1.0, 2.0 * min((r - l).size, (l - r).size) / onsets.size) + 1.0
            // Semitonos por segundo que se desplaza cada mano más allá de una posición de cinco dedos
            var travel = 0.0
            for (h in Hand.entries) {
                val groups = notes.filter { it.hand == h }.groupBy { key(it.startBeat) }.toSortedMap().values.map { g -> g.map { it.pitch }.average() }
                for (i in 1 until groups.size) travel += max(0.0, abs(groups[i] - groups[i - 1]) - 4.0)
            }
            travel /= seconds
            val keys = notes.map { it.pitch }.distinct().size
            fun part(v: Double, from: Double, to: Double) = ((v - from) / (to - from)).coerceIn(0.0, 1.0)
            return 3.0 * part(attacks, 0.8, 7.0) + 1.5 * part(perSecond, 1.5, 12.0) + independence * 0.6 +
                1.5 * part(travel, 0.0, 12.0) + 2.2 * part(keys.toDouble(), 5.0, 40.0)
        }
    }
}
