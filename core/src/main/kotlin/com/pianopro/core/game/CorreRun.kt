package com.pianopro.core.game

import kotlin.random.Random

/**
 * Una partida de «Corre, Hathor». Hathor corre por los tejados al compás de la música: cada plataforma es una nota, y hay que tocarla justo
 * cuando llega a ella. Las notas seguidas son escalones; los saltos, huecos entre tejados, más anchos cuanto más grande el salto.
 * Va por carreras cortas (ver [BeatRun]).
 */
class CorreRun(level: CorreLevel, calm: Double = 1.0, hand: ScaleHand = ScaleHand.DERECHA, rnd: Random = Random.Default) :
    BeatRun<CorreRun.Pad>(level, calm, hand, level.place.right, level.place.left, pads(level, rnd)) {

    /** Una plataforma. [from] es de qué nota se viene (la misma, si empieza la carrera). */
    class Pad(index: Int, phrase: Int, val note: Int, val from: Int, at: Double, first: Boolean, last: Boolean, rel: Int) : Beat(index, phrase, at, first, last, listOf(rel))

    val place = level.place
    val pads get() = beats
    override fun keys(b: Pad) = place.keys(b.note, hand)
    override fun missName(b: Pad) = if (b.first) place.names[b.note] else "${RunPlace.INTERVALS[place.interval(b.from, b.note)]} ${place.names[b.from]}–${place.names[b.note]}"

    private companion object {
        fun pads(level: CorreLevel, rnd: Random): List<Pad> { val place = level.place; return buildList {
            var last = -1
            for (f in 0 until level.phrases) {
                val notes = ArrayList<Int>()
                while (notes.size < level.notesPerPhrase) {
                    // La primera carrera empieza por lo que se acaba de explicar
                    val opts = place.cells.filter { it[0] != (notes.lastOrNull() ?: last) && (notes.isEmpty() || place.interval(notes.last(), it[0]) <= place.widest) }
                    notes += if (isEmpty() && notes.isEmpty()) place.cells[0] else opts.random(rnd)
                }
                while (notes.size > level.notesPerPhrase) notes.removeAt(notes.lastIndex)
                // La última acaba en casa
                if (f == level.phrases - 1 && notes[notes.size - 2] != 0 && place.interval(notes[notes.size - 2], 0) <= place.widest) notes[notes.lastIndex] = 0
                for ((i, n) in notes.withIndex()) add(Pad(size, f, n, if (i == 0) n else notes[i - 1], BeatRun.INTRO + f * BeatRun.PHRASE + i * level.step, i == 0, i == notes.lastIndex, place.rel[n]))
                last = notes.last()
            }
        } }
    }
}
