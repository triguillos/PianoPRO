package com.pianopro.core.fingering

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote

/**
 * Lleva los dedos corregidos a mano a los compases iguales de la misma mano (mismas notas, mismo ritmo y mismas
 * duraciones). Son dedos fijos para [AutoFingering], que adapta a ellos el resto del compás.
 */
object FingerRepeats {
    /**
     * Dedos añadidos por repetición, por posición de la nota en [Score.notes]. [mine] son los corregidos a mano, con la
     * misma clave. No se tocan las notas con dedo propio ni las que lo traen escrito. Si la misma nota se corrigió de
     * forma distinta en dos compases iguales, vale la del último de antes (y si no hay, la del primero de después).
     */
    fun extend(score: Score, mine: Map<Int, Int>): Map<Int, Int> {
        if (mine.isEmpty()) return emptyMap()
        val out = HashMap<Int, Int>()
        for (hand in Hand.entries) {
            if (mine.keys.none { score.notes[it].hand == hand }) continue
            val bars = score.notes.indices.filter { score.notes[it].hand == hand }
                .groupBy { score.measureOf(score.notes[it].startBeat) }.toSortedMap()
                .map { (bar, idx) -> val t0 = score.measureStart(bar); idx.sortedWith(compareBy({ key(score.notes[it], t0).first }, { score.notes[it].pitch })) to t0 }
            for (same in bars.groupBy { (idx, t0) -> idx.map { key(score.notes[it], t0) } }.values) {
                if (same.size < 2) continue
                for (k in same[0].first.indices) {
                    val fingers = same.map { (idx, _) -> mine[idx[k]] }
                    if (fingers.all { it == null }) continue
                    for (b in same.indices) {
                        val i = same[b].first[k]
                        if (fingers[b] != null || score.notes[i].finger != null) continue
                        out[i] = fingers.take(b).lastOrNull { it != null } ?: fingers.drop(b).first { it != null }!!
                    }
                }
            }
        }
        return out
    }

    /** La nota dentro de su compás: dónde empieza, cuánto dura y qué tecla es. */
    private fun key(n: ScoreNote, barStart: Double) =
        Triple(Math.round((n.startBeat - barStart) * 48), Math.round(n.durationBeats * 48), n.pitch)
}
