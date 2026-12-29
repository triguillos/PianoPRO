package com.pianopro.core.eval

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.teaching.Bars
import kotlin.math.abs

/**
 * Lo que se dice al acabar una lectura a primera vista: qué tal se ha llevado el pulso y una o dos cosas que mirar mejor la próxima vez.
 * Sin nota y sin «superada»: es práctica.
 */
data class SightFeedback(val pulse: String, val tips: List<String>) {
    /** Lo mismo, para decirlo en voz alta: el pulso y el consejo principal. */
    val spoken get() = pulse + (tips.firstOrNull()?.let { " $it" } ?: "")

    companion object {
        private const val BARS = 3
        const val FULL = 0.9

        /** [score] = la partitura leída (con las manos que se han tocado). */
        fun of(r: EvaluationResult, score: Score): SightFeedback {
            if (r.criterios.isEmpty()) return SightFeedback(r.problemas.firstOrNull() ?: "No he oído lo suficiente para decirte nada.", emptyList())
            val pulse = r.criterios.firstOrNull { it.id == "pulso" }?.nota
            val stops = r.parones.distinct().sorted()
            val ratio = if (r.tempoObjetivo > 0) r.tempoTocado / r.tempoObjetivo else 1.0
            val text = when {
                stops.isNotEmpty() -> "Te has parado en ${bars(stops)}. Al leer algo nuevo es mejor dejarse una nota que pararse."
                pulse == null -> "Has tocado muy pocas notas para saber cómo llevas el pulso."
                pulse >= 8 && ratio > 1.15 -> "Has llevado el pulso regular, aunque más rápido de lo que marcaba el metrónomo."
                pulse >= 8 && ratio < 0.85 -> "Has llevado el pulso regular, aunque más despacio de lo que marcaba el metrónomo."
                pulse >= 8 -> "Has llevado el pulso muy regular."
                pulse >= 6 -> "Has llevado bastante bien el pulso, con algún momento menos regular."
                else -> "El pulso se ha movido bastante, y al leer algo nuevo es normal."
            }
            return SightFeedback(text, tips(r, score, pulse, stops, ratio))
        }

        private fun tips(r: EvaluationResult, score: Score, pulse: Double?, stops: List<Int>, ratio: Double): List<String> {
            val out = mutableListOf<String>()
            if (r.cobertura < FULL) out += "La próxima vez llega hasta el final: si te pierdes, espera al compás siguiente y entra ahí."
            val failed = r.sitiosFallo.map { maxOf(1, score.measureOf(it)) }.groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }.take(BARS).map { it.key }.sorted()
            // Con acordes escritos encima, lo que hay que ver venir son los cambios
            val changes = score.chords.map { maxOf(1, score.measureOf(it.beat)) }.drop(1).toSet()
            val chordal = score.chords.isNotEmpty() && score.notes.groupBy { it.startBeat to it.hand }.values.any { it.size > 2 }
            val leaps = leapBars(score)
            // Uno o dos roces no merecen consejo
            if (r.fallos > maxOf(1, r.notasEsperadas / 20) && failed.isNotEmpty()) out += when {
                chordal && failed.any { it in changes } -> "Antes de empezar, busca dónde cambia el acorde: ${bars(failed.filter { it in changes })} se te ${if (failed.count { it in changes } == 1) "ha" else "han"} resistido."
                failed.any { it in leaps } -> "Antes de empezar, busca los saltos: hay uno en ${bars(failed.filter { it in leaps }.take(1))}."
                (score.keyFifths ?: 0) != 0 -> "Antes de empezar, recuerda ${if (abs(score.keyFifths ?: 0) == 1) "la alteración" else "las alteraciones"} de la armadura y mira despacio ${bars(failed)}."
                else -> "Antes de empezar, mira más despacio ${bars(failed)}: ahí se han escapado notas."
            }
            val late = r.tocadas.filter { it.estado == PlayedStatus.CORRECTA && abs(it.desfase) > 0.3 }
                .groupingBy { maxOf(1, score.measureOf(it.beat - it.desfase)) }.eachCount().filter { it.value >= 2 }.entries.sortedByDescending { it.value }.take(2).map { it.key }.sorted()
            if (stops.isNotEmpty()) out += "Mientras tocas un compás, ve mirando ya el siguiente."
            else if (late.isNotEmpty() && (pulse ?: 10.0) < 8) out += "Antes de tocar, marca con palmas el ritmo de ${bars(late)}."
            if ((stops.size > 1 || (pulse ?: 10.0) < 6) && out.size < 2) out += "Baja un poco la velocidad: leer despacio no resta."
            if (out.isEmpty()) out += if (ratio > 1.15) "La próxima vez deja que mande el metrónomo: así te da tiempo a mirar por delante."
                else "Si te ha resultado cómodo, la próxima vez puedes subir un poco la velocidad."
            return out.take(2)
        }

        /** Compases a los que se llega de un salto de una quinta o más en la melodía. */
        private fun leapBars(score: Score): Set<Int> {
            val hand = if (score.notes.any { it.hand == Hand.RIGHT }) Hand.RIGHT else Hand.LEFT
            return score.notes.filter { it.hand == hand }.groupBy { it.startBeat }.toSortedMap().values.map { l -> l.maxBy { it.pitch } }
                .zipWithNext().filter { (a, b) -> abs(a.pitch - b.pitch) >= 7 }.map { maxOf(1, score.measureOf(it.second.startBeat)) }.toSet()
        }

        private fun bars(l: List<Int>) = (if (l.distinct().size == 1) "el " else "los ") + Bars.text(l.take(BARS))
    }
}
