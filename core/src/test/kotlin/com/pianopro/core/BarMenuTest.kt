package com.pianopro.core

import com.pianopro.core.model.Hand
import com.pianopro.core.model.MeterChange
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.practice.BarAction
import com.pianopro.core.practice.BarMenu
import com.pianopro.core.practice.BarPick
import com.pianopro.core.tutor.LessonPlace
import com.pianopro.core.tutor.SongTutor
import com.pianopro.core.tutor.WrittenLessons
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BarMenuTest {
    private val R = Hand.RIGHT
    private val L = Hand.LEFT
    private fun score(notes: List<ScoreNote>, num: Int = 4) = Score("Prueba", notes.sortedWith(compareBy({ it.startBeat }, { it.pitch })), listOf(TempoChange(0.0, 90.0)), num, 4)
    /** Ocho frases de cuatro compases; la segunda y la cuarta repiten la primera. */
    private val song = run {
        val a = listOf(60, 64, 67, 64, 65, 69, 67, 62); val b = listOf(72, 71, 69, 67, 65, 64, 62, 60)
        fun four(p: List<Int>, at: Double) = (0 until 16).map { ScoreNote(p[it % 8] + (if (it > 11) 1 else 0), at + it, 1.0, 80, R) } + (0 until 4).map { ScoreNote(48, at + it * 4, 4.0, 60, L) }
        score(four(a, 0.0) + four(a, 16.0) + four(b, 32.0) + four(a, 48.0))
    }
    private val gym = score(WrittenLessons.GYM_ORDER.toList().flatMapIndexed { bar, k ->
        WrittenLessons.GYM_BARS[k].split(' ').map { t -> val (b, r) = t.split(':'); val i = r.indexOfFirst { it.isLetter() }
            ScoreNote(r.take(i).toInt(), bar * 3 + b.toDouble(), if (b == "0") 3.0 else 1.0, 70, if (r[i] == 'L' && b == "0") L else R) } }, 3)

    @Test fun seEligenCompasesSeguidosSinSalirseDeLaObra() {
        var p = BarPick.of(5..5, 6)
        assertEquals("Compás 5", p.text)
        assertFalse(p.canStartLater); assertFalse(p.canEndEarlier)
        assertEquals(p, p.startLater()); assertEquals(p, p.endEarlier())
        p = p.endLater().endLater().endLater()
        assertEquals(5..6, p.bars); assertFalse(p.canEndLater)
        repeat(9) { p = p.startEarlier() }
        assertEquals(1..6, p.bars); assertEquals("Compases 1 a 6", p.text); assertFalse(p.canStartEarlier)
        p = p.startLater().endEarlier()
        assertEquals(2..5, p.bars); assertEquals(4, p.size)
        assertEquals(1..1, BarPick.of(0..0, 0).bars)
        assertEquals(3..3, BarPick.of(8..9, 3).bars)
    }

    @Test fun laAnacrusaVaConElCompas1() {
        assertEquals(listOf(1, 1, 2, 3), (0..3).map { BarMenu.barAt(it, pickup = true) })
        assertEquals(listOf(1, 2, 3), (0..2).map { BarMenu.barAt(it, pickup = false) })
        assertEquals(listOf(0, 1, 2), BarMenu.drawn(1..2, pickup = true))
        assertEquals(listOf(4, 5), BarMenu.drawn(5..6, pickup = false))
        for (pick in listOf(true, false)) for (b in 1..9) assertTrue(BarMenu.drawn(b..b, pick).all { BarMenu.barAt(it, pick) == b })
    }

    @Test fun enUnTrozoSoloSeMarcaLoQueSeVe() {
        assertEquals(3..4, BarMenu.visible(3..4, 1, 20))
        assertEquals(2..4, BarMenu.visible(6..12, 5, 4))
        assertEquals(1..2, BarMenu.visible(3..6, 5, 4))
        assertNull(BarMenu.visible(1..4, 5, 4)); assertNull(BarMenu.visible(9..9, 5, 4))
    }

    @Test fun cadaCasoTraeSusOpciones() {
        val (edit, practice, tutor, send) = BarAction.entries
        assertEquals(listOf(edit, practice, tutor), BarMenu.options("p1", practice = true, students = 0))
        assertEquals(listOf(edit, practice, tutor, send), BarMenu.options("p1", practice = true, students = 2))
        // A primera vista no se ensaya antes de evaluar
        assertEquals(listOf(edit), BarMenu.options("p1", practice = false, students = 2))
        assertTrue(send in BarMenu.options("fun-3", practice = true, students = 1))
        for (id in listOf("mysong~3~A~B~s", "tec-profesor-x")) assertEquals(listOf(edit, practice, tutor), BarMenu.options(id, practice = true, students = 1))
    }

    @Test fun elTrozoParaCorregirApuntaALasNotasDeLaObra() {
        val pick = song.copy(pickupBeats = 1.0, notes = listOf(ScoreNote(59, 0.0, 1.0)) + song.notes.map { it.copy(startBeat = it.startBeat + 1) })
        val meters = song.copy(meters = listOf(MeterChange(16.0, 3, 4)))
        for (s in listOf(song, pick, meters, gym)) {
            val fingers = s.notes.withIndex().associate { (i, n) -> n to i % 5 + 1 }
            val t = s.totalMeasures()
            for (bars in listOf(1..1, 1..3, 5..5, 4..7, t..t, 1..t)) {
                val p = BarMenu.fingerPassage(s, bars, fingers)
                assertEquals(s.notes.filter { maxOf(1, s.measureOf(it.startBeat)) in bars }, p.notes, "$bars")
                assertEquals(p.notes.map { it.pitch to it.hand }, p.score.notes.map { it.pitch to it.hand })
                assertEquals(p.notes.map { fingers[it] }, p.score.notes.map { it.finger })
                assertEquals(bars.first, p.score.firstBar)
            }
        }
    }

    @Test fun cadaEjercicioDelTutorSabeDeQueCompasesSale() {
        for (s in listOf(song, gym)) {
            val l = SongTutor.lesson(s)
            val all = s.notes.map { it.pitch to (it.startBeat * 48).toInt() }.toSet()
            for (d in l.steps.flatMap { it.drills }) {
                if (d.originalBar != null) assertEquals(d.originalBar, d.sourceBar)
                val from = d.sourceBar ?: continue
                val t0 = if (from <= 1) 0.0 else s.measureStart(from)
                assertTrue(d.score.notes.all { n -> (n.pitch to ((n.startBeat + t0) * 48).toInt()) in all }, d.label)
            }
            assertTrue(l.steps.flatMap { it.drills }.filter { it.listenOnly }.all { it.sourceBar != null })
        }
    }

    @Test fun elTutorEmpiezaPorElPasoDeEsosCompases() {
        val l = SongTutor.lesson(gym)
        // Un compás suelto: el paso más corto que lo tiene; una frase: el que la enseña entera
        for (b in 1..gym.totalMeasures()) LessonPlace.of(l, b..b)?.let { p ->
            assertTrue(b in p.step.fromBar!!..p.step.toBar!!)
            assertTrue(l.steps.none { it.fromBar != null && b in it.fromBar!!..it.toBar!! && it.toBar!! - it.fromBar!! < p.step.toBar!! - p.step.fromBar!! })
        }
        assertEquals(5..12, assertNotNull(LessonPlace.of(l, 5..12)).step.let { it.fromBar!!..it.toBar!! })
        assertEquals("gym-escucha", LessonPlace.of(l, 1..12)?.step?.id)
        assertNull(LessonPlace.of(l.copy(chapters = emptyList()), 1..2))
    }

    @Test fun loRepetidoSeAprendeDondeSalioLaPrimeraVez() {
        val l = SongTutor.lesson(song)
        assertTrue(l.repeats.isNotEmpty())
        val r = l.repeats.last()
        assertEquals(r.model, 1)
        val p = assertNotNull(LessonPlace.of(l, r.bars.first + 1..r.bars.first + 2))
        assertTrue(p.repeated); assertEquals(2..3, p.bars)
        assertTrue(p.step.fromBar!! <= 2 && p.step.toBar!! >= 3)
        assertFalse(assertNotNull(LessonPlace.of(l, 2..3)).repeated)
    }

    @Test fun alCambiarUnDedoSeSigueEnElMismoPaso() {
        val a = SongTutor.lesson(song)
        for (s in a.steps) assertEquals(s.id, LessonPlace.same(a, a, s.id))
        // Desaparece el paso: se va al que enseña esos compases, nunca al principio porque sí
        val s = a.steps.first { it.id.endsWith("-juntar") && it.fromBar == 9 }
        val b = a.copy(chapters = a.chapters.map { c -> c.copy(steps = c.steps.filter { it.id != s.id }) })
        val at = b.steps.first { it.id == LessonPlace.same(a, b, s.id) }
        assertTrue(at.fromBar!! <= 9 && at.toBar!! >= 9, "$at")
        // Cambia de número pero es el mismo
        val c = a.copy(chapters = a.chapters.map { ch -> ch.copy(steps = ch.steps.map { if (it.id == s.id) it.copy(id = "otro") else it }) })
        assertEquals("otro", LessonPlace.same(a, c, s.id))
    }

    @Test fun elTutorUsaLosDedosDelAlumno() {
        val n = song.notes.first { it.startBeat == 33.0 && it.hand == R }
        fun fingerIn(own: Map<ScoreNote, Int>): Set<Int?> = SongTutor.lesson(song, own = own).steps.flatMap { it.drills }.filter { it.sourceBar != null }.flatMap { d ->
            val t0 = if (d.sourceBar!! <= 1) 0.0 else song.measureStart(d.sourceBar!!)
            d.score.notes.filter { it.pitch == n.pitch && it.hand == R && abs(it.startBeat + t0 - n.startBeat) < 1e-6 }.map { it.finger } }.toSet()
        for (f in 1..5) assertEquals(setOf<Int?>(f), fingerIn(mapOf(n to f)))
        // También en la lección escrita a mano, si la nota no pasa a la otra mano
        val g = gym.notes.first { it.hand == R && it.startBeat == 13.0 }
        val l = SongTutor.lesson(gym, own = mapOf(g to 5))
        assertTrue(l.written)
        val d = l.steps.first { it.id == "fin-tempo" }.drills.first()
        val drawn = d.score.notes.first { it.pitch == g.pitch && abs(it.startBeat - 13.0) < 1e-6 }
        if (drawn.hand == R) assertEquals(5, drawn.finger)
    }
}
