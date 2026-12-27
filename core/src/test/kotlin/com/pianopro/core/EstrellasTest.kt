package com.pianopro.core

import com.pianopro.core.arrange.ArrangePreset
import com.pianopro.core.arrange.Arranger
import com.pianopro.core.curriculum.ModernCourse
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.curriculum.isSlowStage
import com.pianopro.core.eval.Estrellas
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Estrellas de dificultad: de 1 a 10, una por curso de conservatorio. */
class EstrellasTest {
    private val school = UnitCourses.all.filter { it.id != ModernCourse.ID }
    private val pieces = school.flatMap { c -> c.units.flatMap { u -> u.step.items.flatMap { it.options } } }.filter { Estrellas.aplica(it) }

    /** Obras enteras incluidas en la app, a dos manos y a su tempo. */
    private val works: List<Pair<Piece, Score>> by lazy {
        pieces.filter { p -> !isSlowStage(p.id) && (p.source as? PieceSource.Repertorio)?.let { it.from == null && it.hand == null } == true }
            .distinctBy { (it.source as PieceSource.Repertorio).file }.map { p ->
                val src = p.source as PieceSource.Repertorio
                p to src.apply(MidiFileReader.read(File("../app/src/main/assets/${src.assetPath}").readBytes(), p.title))
            }
    }
    private fun faster(s: Score, by: Double) = s.copy(tempos = s.tempos.map { it.copy(bpm = it.bpm * by) })

    @Test fun oneStarPerCourse() {
        assertEquals(11, school.size)
        assertEquals("1.º de Enseñanzas Básicas", Estrellas.curso(1)); assertEquals("3.º de Enseñanzas Básicas", Estrellas.curso(3))
        assertEquals("5.º de Enseñanzas Profesionales", Estrellas.curso(9)); assertEquals("6.º de Enseñanzas Profesionales", Estrellas.curso(10))
        for (p in pieces) assertTrue(Estrellas.deLaEscuela(p) in 1..10, p.id)
        val last = school.last().units.flatMap { it.step.items }.flatMap { it.options }.filter { Estrellas.aplica(it) }
        assertTrue(last.any { Estrellas.deLaEscuela(it) == 10 })
        assertNull(Estrellas.deLaEscuela(Piece("fun-x", "x", "", PieceSource.Importada("x.mid"))))
    }

    @Test fun calculationIsCloseToTheCourse() {
        val gaps = works.map { (p, s) ->
            val t = p.maxTempo?.let { minOf(it, s.baseTempo) } ?: s.baseTempo
            abs(Estrellas.de(faster(s, t / s.baseTempo)) - Estrellas.deLaEscuela(p)!!)
        }
        println("estrellas: ${gaps.size} obras, exacto ${gaps.count { it == 0 }}, a uno ${gaps.count { it <= 1 }}, a dos ${gaps.count { it <= 2 }}")
        assertTrue(gaps.size > 120)
        assertTrue(gaps.count { it <= 1 } >= gaps.size * 0.72)
        assertTrue(gaps.count { it <= 2 } >= gaps.size * 0.92)
    }

    @Test fun fasterIsNeverEasier() {
        for ((p, s) in works.take(60)) assertTrue(Estrellas.valor(faster(s, 1.5)) >= Estrellas.valor(s) - 1e-6, p.title)
    }

    @Test fun arrangementNeverAddsStars() {
        for ((p, s) in works.take(40)) {
            val c = Estrellas.deLaEscuela(p)!!
            assertTrue(Estrellas.conArreglo(c, Estrellas.valor(s), Estrellas.valor(Arranger.arrange(s, ArrangePreset.DEEP.arrangement))) in 1..c, p.title)
        }
    }

    @Test fun shortOrOddScoresDoNotFail() {
        val t = listOf(TempoChange(0.0, 100.0))
        assertEquals(1, Estrellas.de(Score("vacía", emptyList(), t)))
        assertTrue(Estrellas.motivos(Score("vacía", emptyList(), t)).isNotEmpty())
        val chord = Score("un acorde", listOf(60, 64, 67).map { ScoreNote(it, 0.0, 4.0) }, t)
        assertEquals(1, Estrellas.de(chord)); assertTrue(Estrellas.motivos(chord).isNotEmpty())
        for ((_, s) in works.take(40)) assertTrue(Estrellas.motivos(s).size in 1..3)
    }
}
