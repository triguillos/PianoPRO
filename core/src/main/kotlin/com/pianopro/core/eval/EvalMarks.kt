package com.pianopro.core.eval

import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Prepara las partituras coloreadas de la pantalla de resultado:
 * la partitura original con los fallos marcados y la «partitura de lo que has tocado».
 */
object EvalMarks {
    const val ROJO = "#D32F2F"      // nota equivocada
    const val GRIS = "#A0A0A0"      // nota omitida
    const val NARANJA = "#EF6C00"   // nota a destiempo
    const val MORADO = "#8E24AA"    // nota de más

    private fun sorted(evaluated: Score) = evaluated.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))

    /** Colores para la partitura original (la evaluada, ya filtrada por manos). Las correctas quedan en negro. */
    fun expectedColors(evaluated: Score, r: EvaluationResult): Map<ScoreNote, String> {
        val exp = sorted(evaluated)
        if (r.estadoNotas.size != exp.size) return emptyMap()
        val out = HashMap<ScoreNote, String>()
        exp.forEachIndexed { i, n ->
            when (r.estadoNotas[i]) {
                NoteStatus.EQUIVOCADA -> out[n] = ROJO
                NoteStatus.OMITIDA -> if (i !in r.perdonadas) out[n] = GRIS
                NoteStatus.CORRECTA -> if (abs(r.desfases.getOrNull(i) ?: 0.0) > Evaluator.DESFASE_MARCADO) out[n] = NARANJA
            }
        }
        return out
    }

    /**
     * Partitura con lo que ha tocado el alumno. Las notas en su sitio se escriben con el ritmo de la partitura
     * (para que se lea limpia); las desplazadas y las de más se escriben donde cayeron, redondeadas a semicorchea.
     */
    fun playedScore(evaluated: Score, r: EvaluationResult): Pair<Score, Map<ScoreNote, String>> {
        val notes = ArrayList<ScoreNote>()
        val colors = HashMap<ScoreNote, String>()
        fun q(b: Double) = (b * 4).roundToInt() / 4.0
        for (m in r.tocadas) {
            val offTime = abs(m.desfase) > Evaluator.DESFASE_MARCADO
            val start = when {
                m.estado == PlayedStatus.DE_MAS || offTime -> q(m.beat)
                else -> m.beat - m.desfase
            }
            if (start < -1e-6) continue
            val dur = if (m.estado == PlayedStatus.DE_MAS) maxOf(0.25, q(m.durBeats)) else m.durBeats
            val n = ScoreNote(m.pitch, start, dur, 80, m.hand)
            notes += n
            when {
                m.estado == PlayedStatus.EQUIVOCADA -> colors[n] = ROJO
                m.estado == PlayedStatus.DE_MAS -> colors[n] = MORADO
                offTime -> colors[n] = NARANJA
            }
        }
        val s = evaluated.copy(title = "Lo que has tocado", notes = notes, pedal = emptyList(), marks = emptyList())
        return s to colors
    }
}
