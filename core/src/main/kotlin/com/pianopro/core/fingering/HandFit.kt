package com.pianopro.core.fingering

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote

/** Compara los acordes de una partitura con lo que abarca la mano del alumno. */
object HandFit {
    enum class Fit { WIDE, UNREACHABLE }

    /** Acorde (o dos notas a la vez) que pasa de lo cómodo ([Fit.WIDE]) o de lo que la mano alcanza ([Fit.UNREACHABLE]). */
    data class Chord(val bar: Int, val beat: Double, val hand: Hand, val notes: List<ScoreNote>, val fit: Fit) {
        val semitones: Int get() = notes.maxOf { it.pitch } - notes.minOf { it.pitch }
    }

    fun check(score: Score, hands: HandProfile): List<Chord> =
        score.notes.groupBy { it.hand to Math.round(it.startBeat * 480) }.values.mapNotNull { notes ->
            val size = if (notes[0].hand == Hand.LEFT) hands.left else hands.right
            val span = notes.maxOf { it.pitch } - notes.minOf { it.pitch }
            val fit = when { span > size.max15 -> Fit.UNREACHABLE; span > size.comfort15 -> Fit.WIDE; else -> return@mapNotNull null }
            val beat = notes[0].startBeat
            Chord(score.measureOf(beat + 1e-6), beat, notes[0].hand, notes.sortedBy { it.pitch }, fit)
        }.sortedBy { it.beat }
}
