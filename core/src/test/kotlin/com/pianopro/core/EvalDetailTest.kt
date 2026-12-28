package com.pianopro.core

import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.ear.EarKind
import com.pianopro.core.ear.EarTraining
import com.pianopro.core.eval.EvalKind
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.PerformanceRecorder
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.teaching.EvalDetail
import com.pianopro.core.teaching.StudentReport
import com.pianopro.core.teaching.StudentReports
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Lo que el profesor lee de cada evaluación: en qué falla su alumno. */
class EvalDetailTest {
    private val score = Score(title = "Escala", notes = (0 until 16).map { ScoreNote(60 + it % 8, it.toDouble(), 1.0, 80) }, tempos = listOf(TempoChange(0.0, 80.0)))
    /** Toca la partitura a [bpm]; [change] cambia la nota (null = no la toca). */
    private fun play(bpm: Double = 80.0, stopAt: Int = -1, change: (Int, Int) -> Int? = { _, p -> p }): EvalDetail {
        val r = PerformanceRecorder(); val q = 60_000 / bpm; var pause = 0.0
        score.notes.forEachIndexed { i, n ->
            if (i == stopAt) pause = 4000.0
            change(i, n.pitch)?.let { r.noteOn(it, 80, i * q + pause); r.noteOff(it, i * q + pause + q * 0.95) }
        }
        return EvalDetail.of(Evaluator.evaluate(score, r.finish(16 * q + pause, false), EvalKind.PIEZA, 80.0))
    }

    @Test fun diceSiSonNotas() {
        val d = play { i, p -> when (i) { 5 -> p + 1; 9 -> null; else -> p } }
        assertTrue(d.fails.first().startsWith("notas: 2 fallos"), d.fails.toString())
        assertTrue("1 sin tocar" in d.fails.first(), d.fails.toString())
        assertTrue(d.why.isNotEmpty() && d.criteria.isNotEmpty())
    }

    @Test fun diceSiEsVelocidadOSeHaParado() {
        val slow = play(bpm = 45.0)
        assertTrue(slow.fails.any { it == "velocidad: a 45 negras/min, y la obra va a 80" }, slow.fails.toString())
        assertTrue(slow.fails.none { it.startsWith("notas") }, slow.fails.toString())
        val stop = play(stopAt = 5)
        assertTrue(stop.fails.any { it.startsWith("se para en el compás") }, stop.fails.toString())
    }

    @Test fun bienTocadaNoFallaEnNada() = assertEquals(emptyList(), play().fails)

    @Test fun viajaEnElResumenHastaDondeCabe() {
        val i = UnitCourses.course("esc")!!.units[0].step.items.first { it.options.isNotEmpty() }
        val h = (0 until 300).map { EvalRecord(i.id, i.options[0].id, "x", 1_000_000L + it, 5.0, false, 80.0, 80.0, "Ambas manos") }
        val big = EvalDetail(problems = List(6) { "a".repeat(500) })
        val r = StudentReports.build(UserProfile("u", "Ana", 0, history = h), 2_000_000, ZoneId.of("Europe/Madrid"), { emptyList() }, { emptyList() }, { big })
        val back = assertNotNull(StudentReport.decode(r.encode()))
        assertEquals(40, back.evals.size)
        // Las más recientes lo llevan; las demás van sin él, y el resumen sigue cabiendo
        assertEquals(big, back.evals.first().detail); assertNull(back.evals.last().detail)
        assertTrue(r.encode().length < 90_000, "ocupa ${r.encode().length}")
    }

    @Test fun enLosDeOidoQueConfundeConQue() {
        assertEquals("", EarTraining.confusions(EarKind.GRADOS, emptyList()))
        assertEquals("confunde V (G) con I (C) (2 veces)", EarTraining.confusions(EarKind.GRADOS, listOf("V" to "I", "V" to "I")))
        assertEquals("confunde Menor con Mayor (2 veces) y Mayor con Menor", EarTraining.confusions(EarKind.CALIDAD, listOf("m" to "", "" to "m", "m" to "")))
    }
}
