package com.pianopro.core

import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.Exigencia
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.notation.PopArranger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Los fallos que se admiten para superar una pieza dependen de su dificultad. */
class ExigenciaTest {
    /** Dos manos en corcheas y negras: dificultad media (compases distintos entre sí). */
    private val media = Score("media", (0 until 160).map { i -> ScoreNote(60 + (i * 2 + i / 8 * 3) % 11, i * 0.5, 0.5) } +
        (0 until 80).map { i -> ScoreNote(43 + (i * 3 + i / 4) % 8, i + 0.25, 0.75, hand = Hand.LEFT) },
        listOf(com.pianopro.core.model.TempoChange(0.0, 70.0)))

    private fun play(s: Score, bad: Set<Int> = emptySet(), pauseAt: Double? = null) = Performance(s.notes.mapIndexed { i, n ->
        val on = 500 + s.beatToMs(n.startBeat) + if (pauseAt != null && n.startBeat >= pauseAt) 2500.0 else 0.0
        PlayedNote(n.pitch + if (i in bad) 1 else 0, on, on + n.durationBeats * 60000 / s.baseTempo * 0.95, if (n.hand == Hand.RIGHT) 78 else 68)
    }.sortedBy { it.onsetMs })

    @Test fun firstUnitOfModernPianoIsAskedClean() {
        val unit = UnitCourses.course("pop")!!.units.first()
        val scores = unit.step.items.flatMap { it.options }.mapNotNull { p -> (p.source as? PieceSource.Pop)?.let { PopArranger.build(it.spec, p.title) } }
        assertTrue(scores.isNotEmpty())
        for (s in scores) {
            assertEquals(Exigencia.MUY_SENCILLA, Exigencia.de(s), s.title)
            if (s.notes.size <= Exigencia.NOTAS_LARGA) assertEquals(0, Exigencia.de(s).fallosAdmitidos(s.notes.size), s.title)
        }
    }

    @Test fun allowance() {
        assertEquals(1, Exigencia.MUY_SENCILLA.fallosAdmitidos(95))
        assertEquals(1, Exigencia.SENCILLA.fallosAdmitidos(137))
        assertEquals(6, Exigencia.INTERMEDIA.fallosAdmitidos(300))
        assertEquals(30, Exigencia.DIFICIL.fallosAdmitidos(1000))
    }

    @Test fun looseMistakesPassButTooManyDoNot() {
        val max = Exigencia.de(media).fallosAdmitidos(media.notes.size)
        println("media: ${Exigencia.indice(media)} ${Exigencia.de(media)} admite $max de ${media.notes.size}")
        assertTrue(max in 2..5)
        val clean = Evaluator.evaluate(media, play(media))
        assertTrue(clean.superado && clean.dominada, "${clean.motivosNoSuperado}")
        val ok = Evaluator.evaluate(media, play(media, setOf(13, 90)))
        assertTrue(ok.superado, "${ok.motivosNoSuperado}"); assertFalse(ok.dominada)
        val many = Evaluator.evaluate(media, play(media, (0..max + 1).map { 5 + it * 19 }.toSet()))
        assertFalse(many.superado)
    }

    @Test fun sameMistakeAsLastTimeDoesNotPass() {
        val first = Evaluator.evaluate(media, play(media, setOf(13)))
        assertEquals(listOf(6.5), first.sitiosFallo)
        assertFalse(Evaluator.evaluate(media, play(media, setOf(13)), fallosAnteriores = first.sitiosFallo).superado)
        assertTrue(Evaluator.evaluate(media, play(media, setOf(90)), fallosAnteriores = first.sitiosFallo).superado)
    }

    @Test fun sameMistakeInRepeatedBarsDoesNotPass() {
        val s = media.copy(notes = media.notes + media.notes.map { it.copy(startBeat = it.startBeat + 80.0) })
        val n = media.notes.size
        assertTrue(Evaluator.evaluate(s, play(s, setOf(13))).superado)
        val r = Evaluator.evaluate(s, play(s, setOf(13, n + 13)))
        assertFalse(r.superado); assertTrue(r.motivosNoSuperado.any { "mismo sitio" in it }, "${r.motivosNoSuperado}")
    }

    @Test fun stoppingDoesNotPass() {
        val r = Evaluator.evaluate(media, play(media, pauseAt = 40.0))
        assertFalse(r.superado); assertTrue(r.motivosNoSuperado.any { "parado" in it }, "${r.motivosNoSuperado}")
    }
}
