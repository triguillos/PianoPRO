package com.pianopro.core

import com.pianopro.core.away.*
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.model.Hand
import com.pianopro.core.notation.WrittenPiece
import com.pianopro.core.notation.WrittenSpec
import com.pianopro.core.progress.UserProfile
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AwayTest {
    private val beat = 800.0
    private fun exp(p: String) = RhythmTap.onsets(p).map { it * beat }

    @Test fun ritmoBienAunqueElAltavozSueneTarde() {
        val e = exp("q e e h | q rq q q")
        assertEquals(7, e.size)
        assertTrue(RhythmTap.grade(e, e.map { it + 110 }, beat).ok)
        assertTrue(RhythmTap.grade(e, e.mapIndexed { i, t -> t + if (i % 2 == 0) 40 else -40 }, beat).ok)
    }

    @Test fun ritmoDiceSiSeAdelantaOSeAtrasa() {
        val e = exp("q q q q")
        val early = RhythmTap.grade(e, listOf(0.0, 800.0, 1400.0, 2400.0), beat)
        assertFalse(early.ok); assertEquals(TapStatus.ANTES, early.notes[2].status)
        assertEquals(TapStatus.TARDE, RhythmTap.grade(e, listOf(0.0, 1000.0, 1600.0, 2400.0), beat).notes[1].status)
        assertTrue("acelerando" in RhythmTap.grade(exp("q q q q | q q q q"), (0..7).map { it * 720.0 }, beat).message)
        // Muy retrasada en todo: no se perdona como si fuera el altavoz
        assertFalse(RhythmTap.grade(e, e.map { it + 330 }, beat).ok)
    }

    @Test fun ritmoGolpesDeMasYDeMenos() {
        val e = exp("q rq q q")
        assertEquals(1, RhythmTap.grade(e, listOf(0.0, 800.0, 1600.0, 2400.0), beat).extra)
        val miss = RhythmTap.grade(e, listOf(0.0, 2400.0), beat)
        assertEquals(TapStatus.FALTA, miss.notes[1].status); assertEquals(TapStatus.BIEN, miss.notes[2].status)
        assertFalse(RhythmTap.grade(e, emptyList(), beat).ok)
    }

    @Test fun preguntasBienFormadas() {
        val all = TheoryBank.all
        assertEquals(all.size, all.map { it.id }.toSet().size, "ids repetidos")
        val pics = setOf("partes-nota", "figuras", "silencios", "pentagrama", "clave-sol", "clave-fa", "sistema", "compas", "compases", "compas-compuesto", "pulso", "corcheas", "semicorcheas", "puntillo",
            "sincopa", "anacrusa", "teclado-do", "dedos", "acorde-do", "acordes-basicos", "mayor-menor", "semitono-tono", "alteraciones", "escala-mayor", "armadura", "cifrado", "dinamicas", "ligaduras",
            "articulacion", "ornamentos", "pedal", "octavas", "inversiones", "septima", "grados", "intervalos", "arpegio", "alberti", "cromatica")
        for (q in all) {
            assertTrue(q.options.size in 2..4, q.id); assertEquals(q.options.size, q.options.toSet().size, "opciones repetidas en ${q.id}")
            q.picture?.let { assertTrue(it in pics, "${q.id}: $it") }
            (q.fig as? Fig.Staff)?.symbols
        }
        assertTrue(all.count { it.level == 1 } >= 25)
        println("PREGUNTAS ${all.size} " + all.groupingBy { it.level }.eachCount())
        println(AwayPlanner(AwayProfiles.of(UnitCourses.course("esc")!!, "esc-p25"), AwayState(), 100, Random(5)).session().joinToString("\n") { it.key })
    }

    @Test fun sesionesDeTodasLasUnidades() {
        for (c in UnitCourses.all) for (u in c.units) {
            val p = AwayProfiles.of(c, u.id)
            assertTrue(p.treble.isNotEmpty(), u.id)
            for (seed in 0..3) {
                val s = AwayPlanner(p, AwayState(), 100, Random(seed)).session()
                assertTrue(s.count { it is AwayTask.Note } in 9..12, "${u.id}: notas ${s.count { it is AwayTask.Note }}")
                assertEquals(4, s.count { it is AwayTask.Rhythm }, u.id)
                assertEquals(6, s.count { it is AwayTask.Theory }, u.id)
                assertTrue(s.count { it is AwayTask.Ear } >= 3, u.id)
                for (t in s) when (t) {
                    is AwayTask.Rhythm -> assertEquals(0.0, RhythmTap.beats(t.pattern) % t.beats, "${u.id}: ${t.pattern}")
                    is AwayTask.Ear -> assertTrue(t.answer in t.options)
                    is AwayTask.Theory -> assertTrue(t.question.level <= p.level)
                    is AwayTask.Note -> assertTrue(NoteNames.step(t.name) in (if (t.clef == 't') NoteNames.step("F3")..NoteNames.step("E6") else NoteNames.step("A1")..NoteNames.step("G4")), "${u.id} ${t.key}")
                }
                assertTrue(s.zipWithNext().none { (a, b) -> a is AwayTask.Note && a == b })
            }
        }
    }

    @Test fun laLeccionMandaLoQueSale() {
        val esc = UnitCourses.course("esc")!!
        val sol = AwayProfiles.of(esc, "esc-p12")
        assertTrue(sol.bass.isEmpty() || sol.bass.all { it.endsWith("3") })
        assertFalse("e" in sol.figures)
        assertTrue("e" in AwayProfiles.of(esc, "esc-p25").figures)
        assertTrue(AwayPlanner(sol, AwayState(), 1, Random(1)).block(AwayBlock.TEORIA).none { (it as AwayTask.Theory).question.topic == TheoryBank.CIFRADO })
        assertEquals(AwayProfiles.beginner, AwayProfiles.of(UserProfile("x", "x", 0)))
    }

    @Test fun loFalladoVuelveAlDiaSiguiente() {
        val p = AwayProfiles.of(UnitCourses.course("esc")!!, "esc-p23")
        val t = AwayTask.Note("D5", 't')
        var s = AwayState().answered(t, false, 100)
        assertEquals(101, s.cards[t.key]!!.due)
        s = s.answered(t.repeated(), true, 100)
        assertEquals(0, s.cards[t.key]!!.box)
        assertEquals(1, s.dueCount(101)); assertEquals(0, s.dueCount(100))
        for (seed in 0..10) assertTrue(t in AwayPlanner(p.copy(treble = p.treble + "D5"), s, 101, Random(seed)).session())
        // Un ritmo fallado vuelve tal cual, aunque los ritmos se sorteen
        val r = AwayTask.Rhythm("q q h | h q q", 4, 72.0)
        val s2 = s.answered(r, false, 100)
        assertTrue(AwayPlanner(p, s2, 101, Random(3)).session().any { it.key == r.key })
        var g = AwayState(); var day = 100L
        repeat(4) { g = g.answered(t, true, day); day = g.cards[t.key]!!.due }
        assertEquals(4, g.cards[t.key]!!.box); assertEquals(g, AwayState.decode(g.encode()))
        assertEquals(AwayState(), AwayState.decode("roto"))
    }

    @Test fun racha() {
        var s = AwayState().sessionDone(10).sessionDone(11)
        assertEquals(2, s.streak(11)); assertEquals(2, s.streak(12)); assertEquals(0, s.streak(13))
        s = s.sessionDone(12); assertEquals(3, s.streak(12))
    }

    @Test fun prepararUnaObra() {
        val sc = WrittenPiece.build(WrittenSpec("C4q D4e E4e F4h | G4q. A4e G4h | C5w", "C3w | G2h G2h | C3w"), "x")
        val st = AwayProfiles.ofPiece(sc)
        assertTrue("q e e h" in st.rhythms && "q. e h" in st.rhythms && "w" !in st.rhythms)
        assertEquals(1, st.right["C5"]); assertEquals(2, st.left["G2"])
        val pl = AwayPlanner(AwayProfiles.beginner, AwayState(), 1, Random(2))
        assertTrue(pl.pieceNotes(st).any { it is AwayTask.Note && it.clef == 'b' }); assertTrue(pl.pieceRhythms(st, 120.0).isNotEmpty())
    }
}
