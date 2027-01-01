package com.pianopro.core.game

import kotlin.random.Random

/**
 * Una partida de «Rebota, Zinna». La pelota de Hathor cae al compás en una de las cinco teclas; el dedo de esa tecla la hace rebotar, y al
 * subir rompe un ladrillo del muro. La mano no se mueve. En algunas pantallas hay que dejar un dedo apretado mientras tocan los demás: si
 * se suelta, la pelota no rebota. Cada tanda es un trozo de muro (ver [BeatRun]).
 */
class RebotaRun(level: RebotaLevel, calm: Double = 1.0, hand: ScaleHand = ScaleHand.DERECHA, rnd: Random = Random.Default) :
    BeatRun<RebotaRun.Bounce>(level, calm, hand, level.place.scale.right, level.place.scale.left, bounces(level, hand, rnd)) {

    /** Un rebote en las teclas [lanes] (de 0 a 4). */
    class Bounce(index: Int, phrase: Int, val lanes: List<Int>, at: Double, first: Boolean, last: Boolean, steps: List<Int>, hold: Int?) :
        Beat(index, phrase, at, first, last, lanes.map { steps[it] }, listOfNotNull(hold?.let { steps[it] })) {
        /** Dónde cae la pelota: en medio, si son dos. */ val x get() = lanes.average()
    }

    val place = level.place
    /** La tecla que se mantiene apretada. */
    val hold: Int? = place.hold?.let { place.lane(it, hand) }
    override fun keys(b: Bounce) = place.keys(b.lanes + listOfNotNull(hold), hand)
    override fun missName(b: Bounce) = if (b.lanes.size == 1) place.scale.noteNames[b.lanes[0]] else b.lanes.joinToString(" y ") { place.scale.noteNames[it] }

    private companion object {
        fun bounces(level: RebotaLevel, hand: ScaleHand, rnd: Random): List<Bounce> = buildList {
            val place = level.place
            for (f in 0 until level.phrases) {
                val notes = ArrayList<List<Int>>()
                while (notes.size < level.notesPerPhrase) notes += if (isEmpty() && notes.isEmpty()) place.cells[0] else place.cells.filter { it[0] != notes.lastOrNull() }.random(rnd)
                for (i in 0 until level.notesPerPhrase) add(Bounce(size, f, notes[i].map { place.lane(it, hand) }.sorted(), INTRO + f * PHRASE + i * level.step, i == 0, i == level.notesPerPhrase - 1, place.scale.steps, place.hold?.let { place.lane(it, hand) }))
            }
        }
    }
}
