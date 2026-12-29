package com.pianopro.core

import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.SightReading
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.eval.EvalKind
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.eval.SightFeedback
import com.pianopro.core.away.RhythmTap
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.notation.PopArranger
import com.pianopro.core.notation.WrittenPiece
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.SessionKind
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.sight.SightGuide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La lectura a primera vista es práctica: fuera de los exámenes, sin cerrar el paso y con una pieza nueva cada vez. */
class SightReadingTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 3600 * 1000
    private val units = UnitCourses.all.flatMap { it.units }
    private val sights = units.flatMap { u -> u.step.items.filter { it.kind == ItemKind.PRIMERA_VISTA } }
    private fun score(p: Piece): Score = when (val s = p.source) {
        is PieceSource.Escrita -> WrittenPiece.build(s.spec, p.title)
        is PieceSource.Pop -> PopArranger.build(s.spec, p.title)
        else -> error("sin partitura")
    }
    private fun rec(item: String, piece: String, ok: Boolean, t: Long = now, nota: Double = if (ok) 8.0 else 4.0) = EvalRecord(item, piece, piece, t, nota, ok, 80.0, 80.0, "Ambas manos")

    @Test fun fueraDeLosExamenesYOpcionalEnLasUnidades() {
        assertEquals(144, sights.size); assertEquals(38, units.count { it.isExam })
        assertTrue(units.filter { it.isExam }.none { u -> u.step.items.any { it.kind == ItemKind.PRIMERA_VISTA } })
        assertTrue(sights.all { it.optional && !Lessons.counts(it) })
        for (u in units.filter { it.isExam }) { val l = u.lesson
            val t = (l.goals + l.practice + u.step.description).joinToString(" ") + if (u.id == "esc6-p39") "" else l.sections.joinToString(" ") { it.text }
            assertFalse("rimera vista" in t && "según el conservatorio" !in t, "${u.id}: $t") }
    }

    /** El oído va detrás de la primera vista: si su id cambiara, se perdería lo ya superado. */
    @Test fun losDemasEjerciciosConservanSuId() {
        fun ids(u: String) = units.first { it.id == u }.step.items.map { it.id.substringAfterLast('-') to it.kind }
        assertEquals(listOf("a" to ItemKind.EXAMEN, "c" to ItemKind.OIDO), ids("pop-p19"))
        for (u in units.filter { it.isExam }) { val l = ids(u.id).map { it.first[0] }
            // Falta justo una letra, la que ocupaba la primera vista, y es la de delante del oído
            assertEquals(ItemKind.OIDO, ids(u.id).last().second, u.id); assertEquals(l.size + 1, l.last() - 'a' + 1, u.id); assertEquals(l.last() - 2, l[l.lastIndex - 1], u.id) }
    }

    @Test fun lasPiezasDeLosExamenesDeAntesSeSiguenAbriendo() {
        for (id in listOf("esc-vista-39-1", "pop-pv-39-melodia-negras", "pop-luz-luna-acordes-negras")) {
            assertNotNull(SightReading.piece(id), id); assertTrue(SightReading.isSight(id)) }
        assertNull(SightReading.piece("esc-lec-11-1")); assertFalse(SightReading.isSight("pop-santos-acordes-negras-ex"))
    }

    @Test fun unMalIntentoLaDaPorHechaYNoCierraNada() {
        val u = units.first { it.id == "pop-p13" }; val sight = u.step.items.first { it.kind == ItemKind.PRIMERA_VISTA }
        assertEquals("pop-bollos-acordes-bloques", sight.options.single().id)
        val before = units.filter { it.id in listOf("pop-p11", "pop-p12") } + u
        val hist = before.flatMap { x -> x.step.items.filter { Lessons.counts(it) }.flatMap { i -> i.options.map { rec(i.id, it.id, true, now - 3 * day) } } }
        val user = UserProfile("u", "Ana", 0, history = hist)
        val next = units.first { it.id == "pop-p14" }.step
        assertNull(Locks(user).lessonLock(next)); assertFalse(ProgressCalculator(user).itemState(sight, u.step).done)
        val read = user.copy(history = hist + rec(sight.id, SightReading.next(sight, hist).id, false))
        val st = ProgressCalculator(read).itemState(sight, u.step)
        assertTrue(st.done); assertTrue(st.bestGrades.isEmpty()); assertNull(Locks(read).lessonLock(next))
        // Se propone al llegar a ella, y también al día siguiente, sin formar parte de lo que hay que hacer
        val item = u.step.items.last { Lessons.counts(it) }
        assertEquals(sight, (LessonNav.next(item.id, item.options.last().id) as LessonNav.Next.NextItem).item)
        val plan = SessionPlanner.plan(user, UnitCourses.course("pop")!!, now, now - 1000)
        val t = plan.single { it.kind == SessionKind.PRIMERA_VISTA }; assertTrue(t.extra && !t.must); assertEquals(sight.id, t.itemId)
        assertTrue(SessionPlanner.plan(read, UnitCourses.course("pop")!!, now, now - 1000).single { it.kind == SessionKind.PRIMERA_VISTA }.done)
    }

    @Test fun cadaVezOtraDelMismoNivel() {
        for (item in sights) {
            var hist = emptyList<EvalRecord>(); val b = item.options.single(); val orig = score(b)
            val seen = mutableListOf<Any>()
            repeat(4) { k ->
                val p = SightReading.next(item, hist)
                assertEquals(p, SightReading.piece(p.id)); if (k == 0) assertEquals(b, p)
                val s = score(p)
                val print = s.notes.map { Triple(it.pitch, it.startBeat, it.hand) } to s.backing.map { it.pitch to it.startBeat }
                assertFalse(print in seen, "${p.id} repite otra lectura"); seen += print
                assertEquals(orig.totalMeasures(), s.totalMeasures(), p.id); assertEquals(orig.beatsPerMeasureNum, s.beatsPerMeasureNum, p.id); assertEquals(orig.baseTempo, s.baseTempo, p.id)
                for (h in Hand.entries) { fun r(x: Score) = x.notes.filter { it.hand == h }.map { it.pitch }
                    assertEquals(r(orig).isEmpty(), r(s).isEmpty(), p.id)
                    if (r(orig).isNotEmpty()) assertTrue(r(s).min() >= r(orig).min() - 12 && r(s).max() <= r(orig).max() + 12, "${p.id} $h ${r(s).min()}-${r(s).max()} y era ${r(orig).min()}-${r(orig).max()}") }
                assertTrue(s.chords.map { it.text }.toSet() == orig.chords.map { it.text }.toSet(), p.id)
                hist = hist + rec(item.id, p.id, false, now + k)
            }
            assertEquals(4, SightReading.read(item, hist).size); assertEquals(hist.last().pieceId, SightReading.read(item, hist).first().id)
        }
    }

    @Test fun elTutorEnseñaConOtraPiezaCorta() {
        var rhythms = 0
        for (item in sights) for (n in 0..2) {
            val p = SightReading.piece(SightReading.guideId(item, n))!!; val s = score(p)
            assertTrue(SightReading.isGuide(p.id)); assertEquals(item.options.single().id, SightReading.baseOf(p.id))
            assertEquals(4, s.totalMeasures(), p.id); assertTrue(s.notes.isNotEmpty())
            val q = SightGuide.look(s); assertTrue(q.size in 2..4, "${p.id}: ${q.size}")
            for (x in q) { assertTrue(x.options.size in 2..3 && x.options.distinct().size == x.options.size, "$x"); assertTrue(x.answer in x.options.indices); x.bars?.let { assertTrue(it.first >= 1 && it.last <= 4, "${p.id} $x") } }
            val t = SightGuide.targets(s); assertTrue(t.isNotEmpty() && t.all { it.pitches.isNotEmpty() }, p.id)
            assertTrue(t.all { x -> x.pitches.max() - x.pitches.min() <= 14 }, "${p.id} $t")
            SightGuide.rhythm(s)?.let { r -> rhythms++; assertEquals(2.0 * r.beats, RhythmTap.beats(r.pattern), p.id); assertTrue(RhythmTap.onsets(r.pattern).size >= 2, "${p.id} $r") }
        }
        assertTrue(rhythms > sights.size * 3 * 0.8, "$rhythms")
        // En los primeros niveles de moderno se leen acordes, no notas sueltas
        val s = score(SightReading.piece(SightReading.guideId(sights.first { it.id.startsWith("pop-p13") }, 0))!!)
        assertTrue(SightGuide.chordal(s)); assertTrue(SightGuide.look(s).any { "acorde" in it.text }); assertTrue(SightGuide.targets(s).size > 1)
    }

    /** Tocada a la velocidad elegida, ir lento no resta: el pulso se mira contra esa. */
    @Test fun irDespacioNoResta() {
        val p = SightReading.piece("pop-bollos-acordes-bloques")!!; val s = score(p).let { it.copy(tempos = it.tempos.map { t -> t.copy(bpm = t.bpm * 0.6) }) }
        fun play(stop: Double = 1e9, k: Double = 1.0, wobble: (Int) -> Double = { 0.0 }) = Performance(s.notes.mapIndexed { i, n -> val on = 500 + s.beatToMs(n.startBeat) / k + wobble(s.measureOf(n.startBeat)) + if (n.startBeat >= stop) 4000 else 0
            PlayedNote(n.pitch, on, on + n.durationBeats * 60000 / s.baseTempo / k * 0.95, 70) }.sortedBy { it.onsetMs })
        fun of(x: Performance) = Evaluator.evaluate(s, x, EvalKind.PRIMERA_VISTA, s.baseTempo).let { it to SightFeedback.of(it, s) }
        val (r, f) = of(play()); assertFalse(r.superado); assertTrue(r.motivosNoSuperado.isEmpty()); assertEquals("Has llevado el pulso muy regular.", f.pulse); assertEquals(1, f.tips.size)
        assertTrue(of(play(k = 0.6)).let { it.first.motivosNoSuperado.isEmpty() && "más despacio" in it.second.pulse })
        assertTrue("parado" in of(play(stop = 16.0)).second.pulse)
        val (_, w) = of(play { b -> if (b % 2 == 0) 500.0 else 0.0 }); assertNotEquals(f.pulse, w.pulse); assertTrue(w.tips.size in 1..2)
        for (x in listOf(f, w)) for (t in x.tips + x.pulse) assertFalse("superar" in t || "nota de" in t, t)
    }
}
