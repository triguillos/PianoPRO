package com.pianopro.core

import com.pianopro.core.compose.Skill
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.eval.EvalKind
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.SightFeedback
import com.pianopro.core.curriculum.SightReading
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.notation.PopArranger
import com.pianopro.core.progress.DailyStudy
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.Placement
import com.pianopro.core.progress.PlacementTest
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.SessionKind
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Prueba de nivel, primera vista con canciones nuevas, repaso obligatorio y estudio a medida de la sesión. */
class PlacementTestTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 3600 * 1000
    private fun rec(piece: String, nota: Double, t: Long = now, item: String = "x") = EvalRecord(item, piece, piece, t, nota, false, 80.0, 80.0, "Ambas manos")

    @Test fun findsTheLevel() {
        for (c in UnitCourses.all) {
            val units = c.units.filter { it.isStudy && Placement.pieceOf(it) != null }
            for (known in listOf(0, 1, units.size / 2, units.size)) {
                var u = UserProfile("u", "Ana", 0); val test = PlacementTest(now - 1); var n = 0
                while (true) {
                    val s = Placement.state(u, c, test)
                    if (s is Placement.State.Done) {
                        val placed = u.copy(placedUnits = mapOf(c.id to s.units)); val calc = ProgressCalculator(placed)
                        assertEquals(if (known == 0) 0 else c.units.indexOf(units[known - 1]) + 1, s.units, "${c.id} sabe $known")
                        assertEquals(c.units.getOrNull(s.units)?.id, calc.currentUnit(c)?.id)
                        s.next?.let { assertNull(Locks(placed).lessonLock(it.step), "${c.id}: la siguiente está abierta") }
                        break
                    }
                    s as Placement.State.Ask; n++
                    u = u.copy(history = u.history + rec(s.piece.id, if (units.indexOf(s.unit) < known) 7.5 else 5.0))
                }
                assertTrue(n <= 14, "${c.id}: $n intentos")
            }
        }
    }

    @Test fun skippingAndOldRecordsDoNotPass() {
        val c = UnitCourses.course("pop")!!
        val a = Placement.state(UserProfile("u", "Ana", 0), c, PlacementTest(now)) as Placement.State.Ask
        val old = UserProfile("u", "Ana", 0, history = listOf(rec(a.piece.id, 9.0, now - day)))
        assertEquals(a.piece.id, (Placement.state(old, c, PlacementTest(now)) as Placement.State.Ask).piece.id)
        val b = Placement.state(old, c, PlacementTest(now, listOf(a.piece.id))) as Placement.State.Ask
        assertTrue(c.units.indexOf(b.unit) < c.units.indexOf(a.unit))
        assertFalse(Placement.passes(rec("x", 9.0).copy(manos = "Mano derecha"))); assertFalse(Placement.passes(rec("x", 9.0).copy(tempoTocado = 50.0)))
    }

    @Test fun sightSongsAreNew() {
        val c = UnitCourses.course("pop")!!
        val seen = HashSet<String>(); var n = 0
        for (u in c.units) for (i in u.step.items) for (p in i.options) {
            val id = (p.source as? PieceSource.Pop)?.spec?.songId ?: continue
            if (i.kind == ItemKind.PRIMERA_VISTA) { n++; assertFalse(id in seen, "${u.id}: $id ya había salido") }
            seen += id
        }
        assertEquals(25, n)
        // Quien ya leyó la canción de antes la conserva hecha
        val item = c.units[1].step.items.first { it.kind == ItemKind.PRIMERA_VISTA }
        val u = UserProfile("u", "Ana", 0, history = listOf(rec("pop-pm-campanas-acordes-negras", 8.0, item = item.id).copy(superado = true)))
        assertTrue(ProgressCalculator(u).itemState(item, c.units[1].step).done)
    }

    @Test fun sightReadingIsNotGraded() {
        val c = UnitCourses.course("pop")!!
        val p = c.units.flatMap { it.step.items }.filter { it.kind == com.pianopro.core.curriculum.ItemKind.PRIMERA_VISTA }.map { it.options.first() }
            .first { x -> (x.source as? PieceSource.Pop)?.let { PopArranger.build(it.spec, x.title) }?.let { it.notes.size > 60 && it.endBeat > 24 } == true }
        val s = PopArranger.build((p.source as PieceSource.Pop).spec, p.title)
        fun play(bad: Set<Int>, pauseAt: Double = 1e9) = Performance(s.notes.mapIndexed { i, x -> val on = 500 + s.beatToMs(x.startBeat) + if (x.startBeat >= pauseAt) 3000 else 0
            PlayedNote(x.pitch + if (i in bad) 1 else 0, on, on + x.durationBeats * 60000 / s.baseTempo * 0.95, 70) }.sortedBy { it.onsetMs })
        val bad = setOf(9, 30, 47)
        assertFalse(Evaluator.evaluate(s, play(bad)).superado)
        val r = Evaluator.evaluate(s, play(bad), EvalKind.PRIMERA_VISTA); assertTrue(r.motivosNoSuperado.isEmpty(), "${r.motivosNoSuperado}"); assertFalse(r.superado)
        // Pararse no suspende: se dice, y con eso basta
        val stop = Evaluator.evaluate(s, play(bad, 12.0), EvalKind.PRIMERA_VISTA); assertTrue(stop.motivosNoSuperado.isEmpty())
        assertTrue(stop.parones.isNotEmpty()); assertTrue("parado" in SightFeedback.of(stop, s).pulse)
    }

    @Test fun reviewComesFirstAndStudyIsStable() {
        val c = UnitCourses.course("pop")!!
        val hist = c.units.take(2).flatMap { u -> u.step.items.flatMap { i -> i.options.map { rec(it.id, 8.0, now - 3 * day, i.id).copy(superado = true) } } }
        val u = UserProfile("u", "Ana", 0, history = hist)
        val t = SessionPlanner.plan(u, c, now, now - 1000, study = DailyStudy("medida~SALTOS~1~5", "Estudio", "porque sí"))
        val first = SessionPlanner.current(t)!!
        assertEquals(SessionKind.REPASO, first.kind); assertTrue(t.any { it.kind == SessionKind.A_MEDIDA && !it.must })
        val reviews = t.filter { it.must }; assertTrue(reviews.size in 2..3)
        val t2 = SessionPlanner.plan(u.copy(history = hist + reviews.map { rec(it.pieceId!!, 5.0, now - 10, it.itemId!!) }), c, now, now - 1000)
        val new = assertNotNull(SessionPlanner.current(t2)); assertFalse(new.extra)
        // Con lo nuevo ya empezado no se vuelve al repaso hasta acabar el camino
        val t3 = t.map { if (it.extra) it else it.copy(done = it == t.first { x -> !x.extra && x.itemId != null }) }
        assertFalse(SessionPlanner.current(t3)!!.must)
        assertTrue(SessionPlanner.current(t.map { if (it.must) it else it.copy(done = true) })!!.must)
        for (k in Skill.entries) for (d in 1..5) {
            val a = PieceSource.AMedida(k.name, d, 77).build(); assertEquals(a.score.notes, PieceSource.AMedida(k.name, d, 77).build().score.notes)
            assertTrue(a.score.notes.isNotEmpty())
        }
    }
}
