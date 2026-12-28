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

    private fun atTarget(p: Piece, s: Score) = faster(s, (p.maxTempo?.let { minOf(it, s.baseTempo) } ?: s.baseTempo) / s.baseTempo)

    @Test fun calculationIsCloseToThePrograms() {
        val gaps = works.mapNotNull { (p, s) -> Estrellas.delPrograma(p)?.let { Estrellas.valor(atTarget(p, s)).coerceIn(1.0, 10.0) - it } }
        println("estrellas: ${gaps.size} obras, a uno ${gaps.count { abs(it) <= 1.5 }}, a dos ${gaps.count { abs(it) <= 2.5 }}, media ${gaps.average()}")
        assertTrue(gaps.size >= 50)
        assertTrue(gaps.count { abs(it) <= 1.5 } >= gaps.size * 0.75)
        assertTrue(gaps.count { abs(it) <= 2.5 } >= gaps.size * 0.92)
        assertTrue(abs(gaps.average()) < 0.5, "sesgo ${gaps.average()}")
    }

    /** Antes las piezas cortas salían con una o dos estrellas solo por ser cortas. */
    @Test fun shortPiecesAreNotScoredLow() {
        val gaps = works.filter { (_, s) -> s.beatToMs(s.notes.maxOf { it.startBeat }) < 75_000 }
            .mapNotNull { (p, s) -> Estrellas.delPrograma(p)?.takeIf { it <= 5 }?.let { Estrellas.valor(atTarget(p, s)) - it } }
        assertTrue(gaps.size >= 8)
        assertTrue(gaps.average() > -0.4, "sesgo ${gaps.average()}")
    }

    @Test fun schoolPiecesNeverGoBelowTheirCourse() {
        for (c in 1..10) { assertEquals(c, Estrellas.conCurso(c, 0.0)); assertTrue(Estrellas.conCurso(c, c + 2.0) in c..minOf(10, c + 1)); assertEquals(c, Estrellas.conCurso(c, c + 1.2)) }
        val vals = pieces.first { (it.source as? PieceSource.Repertorio)?.file == "chopin-vals-la-menor.mid" }
        assertEquals(3, Estrellas.delPrograma(vals))
        val files = pieces.mapNotNull { (it.source as? PieceSource.Repertorio)?.file }.toSet()
        assertTrue("beethoven-claro-luna-3.mid" in files)
    }

    /** El minueto KV 1 va en 2.º, como en los programas, y su partitura, con un tempo que se puede tocar. */
    @Test fun mozartMinuetMatchesItsCourse() {
        val all = pieces.filter { (it.source as? PieceSource.Repertorio)?.file == "mozart-kv1.mid" }
        assertTrue(all.isNotEmpty())
        for (p in all) { assertEquals(2, Estrellas.delPrograma(p)); assertEquals(2, Estrellas.deLaEscuela(p), p.id) }
        assertEquals(104.0, works.first { (p, _) -> p in all }.second.baseTempo, 0.01)
    }

    /** En 1.º, 2.º y 3.º las obras llevan las estrellas de su curso: ninguna está ahí si los programas o el cálculo dicen otra cosa. */
    @Test fun firstCoursesHaveNoHarderPieces() {
        val bad = works.mapNotNull { (p, s) ->
            val course = Estrellas.deLaEscuela(p) ?: return@mapNotNull null
            val stars = Estrellas.delPrograma(p) ?: Estrellas.conCurso(course, Estrellas.valor(atTarget(p, s)))
            if (course <= 3 && stars > course && (p.source as PieceSource.Repertorio).file != "bertini-29-01.mid") "${p.id}: $course.º y $stars estrellas" else null
        }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    /** Una canción importada que es una obra de los programas se reconoce, también en otro tono; una versión más fácil, no. */
    @Test fun importedWorksAreRecognised() {
        val known = Estrellas.conocidas.keys.map { it to MidiFileReader.read(File("../app/src/main/assets/repertorio/$it").readBytes(), it) }
        for ((f, a) in known) for ((g, b) in known) assertEquals(f == g, Estrellas.firma(a).esLaMisma(Estrellas.firma(b)), "$f y $g")
        val waltz = known.first { it.first == "chopin-vals-la-menor.mid" }.second
        fun same(s: Score) = Estrellas.firma(waltz).esLaMisma(Estrellas.firma(s))
        assertTrue(same(waltz.copy(notes = waltz.notes.map { it.copy(pitch = it.pitch + 2) })))
        assertTrue(!same(Arranger.arrange(waltz, ArrangePreset.DEEP.arrangement)))
    }

    @Test fun modernExercisesHaveNoStars() {
        val modern = ModernCourse.course.units.flatMap { it.step.items }.flatMap { it.options }
        val drill = modern.first { it.title.startsWith("Cinco dedos en Do") }
        assertTrue(!Estrellas.aplica(drill))
        assertTrue(modern.any { it.source is PieceSource.Pop && Estrellas.aplica(it) }, "las canciones sí llevan")
    }

    /** Un trozo de pocas notas no llega a obra difícil. */
    @Test fun fragmentsStayLow() {
        for ((p, s) in works.filter { it.second.notes.size > 200 }.take(40)) {
            val first = s.copy(notes = s.notes.sortedBy { it.startBeat }.take(30))
            assertTrue(Estrellas.de(first) <= 2, p.title)
        }
    }

    @Test fun fasterIsNotEasier() {
        // Al correr cambian los pasajes que se miran: se admite una diferencia de una décima
        for ((p, s) in works.take(60)) assertTrue(Estrellas.valor(faster(s, 1.5)) >= Estrellas.valor(s) - 0.1, "${p.title}: ${Estrellas.valor(s)} → ${Estrellas.valor(faster(s, 1.5))}")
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
