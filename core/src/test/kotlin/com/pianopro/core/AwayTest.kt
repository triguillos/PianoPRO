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
        // Todas tienen su sitio en algún curso, y no hay ninguna colocada que no exista
        val placed = all.filter { TheoryLessons.at(it.id, false) != null || TheoryLessons.at(it.id, true) != null }
        assertEquals(emptyList(), (all - placed.toSet()).map { it.id })
        assertEquals(emptySet(), TheoryLessons.ids - all.map { it.id }.toSet())
    }

    @Test fun sesionesDeTodasLasUnidades() {
        for (c in UnitCourses.all) for (u in c.units) {
            val p = AwayProfiles.of(c, u.id)
            val reads = c.id != "pop" || u.step.number >= 31
            assertEquals(reads, p.treble.isNotEmpty(), u.id)
            for (seed in 0..3) {
                val s = AwayPlanner(p, AwayState(), 100, Random(seed)).session()
                assertTrue(s.count { it is AwayTask.Note } in (if (reads) 9..12 else 0..0), "${u.id}: notas ${s.count { it is AwayTask.Note }}")
                assertEquals(if (reads) 4 else 5, s.count { it is AwayTask.Rhythm }, u.id)
                assertEquals(if (reads) 6 else 10, s.count { it is AwayTask.Theory }, u.id)
                assertTrue(s.count { it is AwayTask.Ear } >= 3, u.id)
                for (t in s) when (t) {
                    is AwayTask.Rhythm -> assertEquals(0.0, RhythmTap.beats(t.pattern) % t.beats, "${u.id}: ${t.pattern}")
                    is AwayTask.Ear -> assertTrue(t.answer in t.options)
                    is AwayTask.Theory -> assertTrue(p.knows(t.question), "${u.id}: ${t.question.id}")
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

    /** Ninguna figura de una pregunta (dibujo o respuestas) puede llegar antes que la unidad que la enseña. */
    @Test fun nadaSeAdelantaALaClase() {
        fun from(c: String, u: String) = (if (c == "pop") TheoryLessons.modern else TheoryLessons.school).indexOf(u)
        val figs = mapOf("e" to ("esc-p25" to "pop-p23"), "s" to ("esc1-p32" to "pop-p44"), "h." to ("esc-p15" to "pop-p31"), "q." to ("esc-p35" to "pop-p31"), "#" to ("esc-p31" to "pop-p53"))
        val words = mapOf("corchea" to ("esc-p25" to "pop-p23"), "puntillo" to ("esc-p15" to "pop-p31"), "♯" to ("esc-p31" to "pop-p25"), "♭" to ("esc-p31" to "pop-p43"), "inversión" to ("esc-p34" to "pop-p16"))
        for (q in TheoryBank.all) for (modern in listOf(false, true)) {
            val at = TheoryLessons.at(q.id, modern) ?: continue
            fun unit(p: Pair<String, String>) = if (modern) from("pop", p.second) else from("esc", p.first)
            val text = (q.fig as? Fig.Staff)?.text.orEmpty()
            for (t in Regex("[A-Gr][#b]?\\d?([whqes]\\.?)").findAll(text)) figs[t.groupValues[1]]?.let { assertTrue(at >= unit(it), "${q.id}: ${t.value}") }
            for ((w, u) in words) if (q.id !in setOf("plica-que", "sincopa", "acento") && w in q.text + " " + q.options.first() + " " + q.explain) assertTrue(at >= unit(u), "${q.id} (${if (modern) "moderno" else "Escuela"}): $w")
        }
    }

    @Test fun elNivelLoMarcaElCursoQueSeEstudia() {
        val esc = UnitCourses.course("esc")!!
        fun ev(item: String, t: Long) = com.pianopro.core.progress.EvalRecord(item, "x", "x", t, 5.0, false, 60.0, 60.0, "")
        val u = UserProfile("x", "x", 0, history = (1L..5).map { ev("esc-p11-a", it) } + ev("esc2-p11-a", 9))
        assertEquals("esc", AwayProfiles.levelCourse(u, null)!!.id)
        assertEquals("esc", AwayProfiles.levelCourse(u, "esc4")!!.id)
        assertEquals("esc2", AwayProfiles.levelCourse(u.copy(history = u.history + ev("esc2-p11-a", 10) + ev("esc2-p11-b", 11)), "esc2")!!.id)
        assertEquals(null, AwayProfiles.levelCourse(UserProfile("x", "x", 0), "esc3"))
        // Una unidad sin empezar todavía no se ha visto
        val placed = UserProfile("x", "x", 0, placedUnits = mapOf("esc" to esc.units.indexOfFirst { it.id == "esc-p25" }))
        val before = AwayProfiles.of(placed, "esc")
        assertEquals(TheoryLessons.school.indexOf("esc-p24"), before.reached); assertFalse("e" in before.figures)
        assertTrue("e" in AwayProfiles.of(placed.copy(history = listOf(ev("esc-p25-a", 1))), "esc").figures)
    }

    @Test fun loQueAunNoSeHaVistoNoCuentaComoRepaso() {
        val p = AwayProfiles.of(UnitCourses.course("esc")!!, "esc-p13")
        var s = AwayState()
        for (id in listOf("arm-2", "clave-sol")) s = s.answered(AwayTask.Theory(TheoryBank.find(id)!!), false, 100)
        s = s.answered(AwayTask.Rhythm("e e q h", 4, 66.0), false, 100)
        assertEquals(1, AwayPlanner(p, s, 101).dueCount())
        for (seed in 0..10) assertTrue(AwayPlanner(p, s, 101, Random(seed)).session().none { it.key == "teoria:arm-2" || it.key == "ritmo:4:e e q h" })
    }

    @Test fun loFalladoVuelveAlDiaSiguiente() {
        val p = AwayProfiles.of(UnitCourses.course("esc")!!, "esc-p23")
        val t = AwayTask.Note("D5", 't')
        var s = AwayState().answered(t, false, 100)
        assertEquals(101, s.cards[t.key]!!.due)
        s = s.answered(t.repeated(), true, 100)
        assertEquals(0, s.cards[t.key]!!.box)
        val pd = p.copy(treble = p.treble + "D5")
        assertEquals(1, AwayPlanner(pd, s, 101).dueCount()); assertEquals(0, AwayPlanner(pd, s, 100).dueCount())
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
