package com.pianopro.core.fingering

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote

/** Acorde del que se puede dejar una nota: [chord] son todas las suyas e [inner], las que se pueden dejar. */
data class Droppable<T>(val chord: Set<T>, val inner: Set<T>) {
    /** La nota que falta, si es la única del acorde y es de las que se pueden dejar. */
    fun forgiven(missing: Set<T>): T? = chord.filter { it in missing }.singleOrNull()?.takeIf { it in inner }
}

/**
 * Lo que se le permite a un alumno en los acordes que su mano no abarca, como haría un profesor:
 *  - tocarlos arpegiados (los que pasan de lo que abarca con comodidad, [rollable]);
 *  - dejar una nota interior (solo los que no alcanza de ninguna manera y si ha medido su mano, [droppable]). No es un
 *    error suyo, sino el límite de su mano, y la obra tiene que seguir sonando bien: ni el bajo ni la melodía (la más grave
 *    y la más aguda de todo lo que suena) se dejan, y de las de dentro se elige la que menos se echa en falta ([leastMissed]).
 * Hay que prepararlo con la partitura entera, a dos manos, aunque luego se toque una sola.
 */
class HandEase private constructor(
    val rollable: List<Set<ScoreNote>>,
    /** Acordes que no alcanza: se escriben con el signo de arpegio. */
    val unreachable: List<HandFit.Chord>,
    val droppable: List<Droppable<ScoreNote>>,
) {
    val arpeggiated: Set<ScoreNote> = unreachable.flatMapTo(HashSet()) { it.notes }

    /** La partitura como la tocaría el alumno: los acordes que no alcanza, arpegiados de grave a agudo. */
    fun roll(score: Score): Score {
        if (unreachable.isEmpty()) return score
        val at = HashMap<ScoreNote, Double>()
        for (c in unreachable) {
            val msPerBeat = score.beatToMs(c.beat + 1) - score.beatToMs(c.beat)
            val step = ROLL_MS / maxOf(1.0, msPerBeat)
            val len = step * (c.notes.size - 1)
            // En la derecha la nota de arriba (la melodía) cae en el pulso; en la izquierda, el bajo
            val from = if (c.hand == Hand.RIGHT && c.beat >= len) c.beat - len else c.beat
            c.notes.forEachIndexed { i, n -> at[n] = from + i * step }
        }
        return score.copy(notes = score.notes.map { n ->
            val t = at[n] ?: return@map n
            n.copy(startBeat = t, durationBeats = maxOf(0.05, n.startBeat + n.durationBeats - t))
        })
    }

    companion object {
        /**
         * De las notas [inner] de un acorde, las que menos cambian cómo suena si faltan: una que ya suena en otra octava;
         * si no hay, la quinta; después las añadidas, la séptima y, lo último, la tercera, que es la que lo hace mayor o menor.
         */
        internal fun leastMissed(inner: List<ScoreNote>, sounding: List<ScoreNote>): Set<ScoreNote> {
            if (inner.isEmpty()) return emptySet()
            val root = rootOf(sounding)
            fun rank(n: ScoreNote): Int {
                if (sounding.any { it.pitch != n.pitch && (it.pitch - n.pitch) % 12 == 0 }) return 0
                return when (((n.pitch - root) % 12 + 12) % 12) { 7 -> 1; 3, 4 -> 5; 10, 11 -> 3; 0, 6, 8 -> 4; else -> 2 }
            }
            val best = inner.minOf { rank(it) }
            return inner.filterTo(HashSet()) { rank(it) == best }
        }

        /** Fundamental más probable de lo que suena (0 = Do). */
        private fun rootOf(sounding: List<ScoreNote>): Int {
            val pcs = sounding.map { it.pitch % 12 }.toSet()
            val bass = sounding.minOf { it.pitch } % 12
            fun has(r: Int, i: Int) = (r + i) % 12 in pcs
            return pcs.maxBy { r ->
                (if (has(r, 4) || has(r, 3)) 3.0 else 0.0) + (if (has(r, 7)) 3.0 else if (has(r, 6) && has(r, 3) || has(r, 8) && has(r, 4)) 2.0 else 0.0) +
                    (if (has(r, 10) || has(r, 11)) 1.0 else 0.0) + (if (r == bass) 1.5 else 0.0) -
                    pcs.count { p -> ((p - r) % 12 + 12) % 12 in listOf(1, 2, 5, 9) } * 0.5
            }
        }

        /** Entre nota y nota de un arpegio rápido. */
        private const val ROLL_MS = 55.0
        val NONE = HandEase(emptyList(), emptyList(), emptyList())

        /** [hands] = null: mano sin medir. Se admite arpegiar lo que pasa de una décima, pero no dejar notas. */
        fun of(score: Score, hands: HandProfile?): HandEase {
            val chords = HandFit.check(score, hands ?: HandProfile())
            val no = chords.filter { it.fit == HandFit.Fit.UNREACHABLE }
            if (chords.isEmpty()) return NONE
            val drop = if (hands == null) emptyList() else no.filter { it.notes.size >= 3 }.mapNotNull { c ->
                val sounding = score.notes.filter { it.startBeat <= c.beat + 0.02 && it.startBeat + it.durationBeats > c.beat + 0.02 }
                val lo = sounding.minOf { it.pitch }; val hi = sounding.maxOf { it.pitch }
                val inner = leastMissed(c.notes.filter { it.pitch != lo && it.pitch != hi }, sounding)
                if (inner.isEmpty()) null else Droppable(c.notes.toSet(), inner)
            }
            return HandEase((if (hands == null) no else chords).map { it.notes.toSet() }, no, drop)
        }
    }
}
