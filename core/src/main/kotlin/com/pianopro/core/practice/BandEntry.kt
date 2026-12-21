package com.pianopro.core.practice

import com.pianopro.core.model.Score
import com.pianopro.core.model.TempoChange

/**
 * Entrada de la banda (acompañamiento) al evaluar: el metrónomo cuenta sin límite y la banda no entra hasta que el alumno
 * toca su primera nota. Esa nota se toma como su sitio en la partitura (el pulso de su primera nota), así que da igual
 * que no caiga justo en un clic: el pulso de la banda se cuenta desde tu entrada y no se te adelanta ni te arrastra.
 */
object BandEntry {
    /** Pulso de la partitura en que entra el alumno: el de su primera nota. */
    fun entryBeat(part: Score): Double = part.notes.minOfOrNull { it.startBeat } ?: 0.0

    /** Pulso (duración de un clic, en negras) y clics por compás de la cuenta. */
    fun clickBeats(score: Score): Double = score.measureLengthBeats / score.beatsPerMeasureNum

    /** Milisegundos entre clics de la cuenta, al tempo con que empieza el alumno. */
    fun clickMs(score: Score, entry: Double): Double = score.beatToMs(entry + clickBeats(score)) - score.beatToMs(entry)

    /** Un golpe del metrónomo mientras suena la banda: ms desde la entrada del alumno y si es el primero del compás. */
    data class Click(val ms: Double, val accent: Boolean)

    /** Golpes del metrónomo desde la entrada [entry] hasta el final, en los pulsos de la partitura (van con la banda). */
    fun clicksFrom(score: Score, entry: Double): List<Click> {
        val step = clickBeats(score)
        val end = (score.notes + score.backing).maxOfOrNull { it.startBeat + it.durationBeats } ?: return emptyList()
        if (step <= 1e-6) return emptyList()
        val eps = 1e-6
        val base = score.beatToMs(entry)
        val out = ArrayList<Click>()
        fun add(beat: Double, accent: Boolean) { if (beat >= entry - eps && beat < end - eps) out += Click(score.beatToMs(beat) - base, accent) }
        // Anacrusa: los pulsos que quedan antes del primer compás completo
        val first = score.measureStart(1)
        for (k in Math.floor(first / step + eps).toInt() downTo 1) add(first - k * step, false)
        var bar = 1
        while (true) {
            val b0 = score.measureStart(bar); val b1 = score.measureStart(bar + 1)
            if (b0 >= end - eps || b1 <= b0) break
            var k = 0
            while (b0 + k * step < b1 - eps) { add(b0 + k * step, k == 0); k++ }
            bar++
        }
        return out
    }

    /**
     * La banda a partir de la entrada del alumno, desplazada para que esa entrada sea el pulso 0 (la banda suena en ese mismo
     * instante). Lo que la banda tocaba antes de tu entrada no suena; lo que sigue sonando en ese momento se recorta.
     * El mapa de tempos se desplaza igual.
     */
    fun backingFrom(score: Score, entry: Double): Score {
        val eps = 1e-6
        val notes = score.backing.mapNotNull { n ->
            val end = n.startBeat + n.durationBeats
            when {
                n.startBeat >= entry - eps -> n.copy(startBeat = n.startBeat - entry)
                end > entry + 0.05 -> n.copy(startBeat = 0.0, durationBeats = end - entry)
                else -> null
            }
        }.sortedBy { it.startBeat }
        val ts = score.tempos.sortedBy { it.beat }
        val atEntry = ts.lastOrNull { it.beat <= entry + eps }?.bpm ?: ts.firstOrNull()?.bpm ?: score.baseTempo
        val tempos = listOf(TempoChange(0.0, atEntry)) + ts.filter { it.beat > entry + eps }.map { it.copy(beat = it.beat - entry) }
        return score.copy(notes = notes, backing = emptyList(), tempos = tempos, chords = emptyList())
    }
}
