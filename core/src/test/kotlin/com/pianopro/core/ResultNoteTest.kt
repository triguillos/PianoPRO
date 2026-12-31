package com.pianopro.core

import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.eval.ResultNote
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Lo que se ve primero en el resultado: lo bueno y una sola cosa que mejorar. */
class ResultNoteTest {
    /** 16 compases de 4/4 a dos manos. */
    private val score = Score("obra", (0 until 64).map { i -> ScoreNote(60 + (i * 2 + i / 8 * 3) % 11, i.toDouble(), 1.0) } +
        (0 until 32).map { i -> ScoreNote(43 + (i * 3 + i / 4) % 8, i * 2.0, 2.0, hand = Hand.LEFT) }, listOf(TempoChange(0.0, 80.0)))

    private fun eval(bad: Set<Double> = emptySet(), until: Double = 999.0, pauseAt: Double? = null, speed: Double = 1.0) =
        Evaluator.evaluate(score, Performance(score.notes.filter { it.startBeat < until }.map { n ->
            val on = 500 + score.beatToMs(n.startBeat) / speed + if (pauseAt != null && n.startBeat >= pauseAt) 3000.0 else 0.0
            PlayedNote(n.pitch + if (n.hand == Hand.RIGHT && n.startBeat in bad) 1 else 0, on, on + n.durationBeats * 700 / speed, 74)
        }.sortedBy { it.onsetMs }), targetTempo = 80.0)

    @Test fun offersTheBarsItTalksAbout() {
        // Compás 3 (dos fallos), 6 y 9: se nombra el peor, con los de al lado
        val r = eval(setOf(8.0, 9.0, 21.0, 34.0)); val n = ResultNote.of(r, score)
        assertTrue("los compases 3, 6 y 9" in n.improve!!, n.improve)
        assertEquals(2..4, n.bars)
        assertTrue(n.good.isNotEmpty() && n.good.size <= 3, n.good.toString())
        if (!r.superado) assertFalse(n.good.any { it.startsWith("Lectura") }, n.good.toString())
    }

    @Test fun cleanHasNoPassage() = ResultNote.of(eval(), score).let { n ->
        assertEquals("La has tocado sin un solo fallo.", n.good.first()); assertEquals(null, n.bars) }

    @Test fun stoppingOffersThatBar() = ResultNote.of(eval(pauseAt = 24.0), score).let { n ->
        assertEquals(6..8, n.bars); assertFalse(n.good.any { it.startsWith("Pulso") }, n.good.toString()) }

    @Test fun edgesStayInsideThePiece() {
        assertEquals(1..2, ResultNote.of(eval(setOf(0.0, 1.0, 2.0)), score).bars)
        assertEquals(15..16, ResultNote.of(eval(setOf(60.0, 61.0, 62.0)), score).bars)
    }

    /** Un consejo general (tempo, llegar al final) no ofrece un trozo, aunque lleve números. */
    @Test fun generalAdviceHasNoPassage() {
        assertEquals(null, ResultNote.of(eval(speed = 0.7), score).bars)
        assertEquals(null, ResultNote.of(eval(until = 32.0), score).bars)
    }

    @Test fun withoutScoreItNeverPoints() = assertEquals(null, ResultNote.of(eval(pauseAt = 24.0), null).bars)

    @Test fun nothingPlayedPraisesNothing() = ResultNote.of(Evaluator.evaluate(score, Performance(emptyList())), score).let { n ->
        assertTrue(n.good.isEmpty()); assertTrue(n.improve!!.startsWith("No se ha detectado"), n.improve); assertEquals(null, n.bars) }
}
