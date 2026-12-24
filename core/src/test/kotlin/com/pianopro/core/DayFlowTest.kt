package com.pianopro.core

import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.notation.PopArranger
import com.pianopro.core.notation.PopSongs
import com.pianopro.core.notation.PopStyle
import com.pianopro.core.progress.AppSongs
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Placement
import com.pianopro.core.progress.PlacementTest
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.Retention
import com.pianopro.core.progress.SessionKind
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Lo que la app dice y propone a lo largo del día: repasos que no salen, «Tu canción» y la prueba de nivel. */
class DayFlowTest {
    private val day = 24L * 3600 * 1000
    private val start = 1_800_000_000_000L
    private val esc = UnitCourses.course("esc")!!
    private val item = esc.units[0].step.items.first { Lessons.sequential(it) }
    private val full = item.options.last()
    private val pop = UnitCourses.all.first { c -> c.units.any { u -> u.step.items.any { it.kind == ItemKind.TU_CANCION } } }
    private val songs = pop.units.flatMap { u -> u.step.items.filter { it.kind == ItemKind.TU_CANCION }.map { u to it } }

    private fun rec(at: Long, ok: Boolean) = EvalRecord(item.id, full.id, full.title, at, if (ok) 9.0 else 5.0, ok, 80.0, 80.0, "Ambas manos")
    private fun user(r: List<EvalRecord>) = UserProfile("u", "Ana", 0, history = r)

    @Test fun comoVaHoyUnRepaso() {
        val old = rec(start - day, true)
        fun today(vararg r: EvalRecord) = Retention.today(r.toList(), start)
        assertEquals(Retention.Today.NEW, today())
        assertEquals(Retention.Today.NEW, today(rec(start + 1, true)))
        assertEquals(Retention.Today.PENDING, today(old))
        assertEquals(Retention.Today.HELD, today(old, rec(start + 1, true), rec(start + 2, false)))
        assertEquals(Retention.Today.FAILED, today(old, rec(start + 1, false)))
        assertEquals(Retention.Today.RECOVERED, today(old, rec(start + 1, false), rec(start + 2, true)))
        assertTrue(Retention.comesBack(item.id, full.id))
        assertFalse(Retention.comesBack("fun", full.id))
    }

    @Test fun elRepasoFalladoNoSaleComoHechoSinMas() {
        fun task(vararg r: EvalRecord) = SessionPlanner.plan(user(r.toList()), esc, start + 1000, start).first { it.pieceId == full.id && it.must }
        val old = rec(start - day, true)
        assertFalse(task(old).done || task(old).failed)
        task(old, rec(start + 1, false)).let { assertTrue(it.done && it.failed) }
        task(old, rec(start + 1, true)).let { assertTrue(it.done && !it.failed) }
    }

    @Test fun tuCancionNoCierraElPaso() {
        assertTrue(songs.isNotEmpty())
        for ((_, i) in songs) assertFalse(Lessons.counts(i), i.id)
    }

    @Test fun cancionesDeLaAppParaTuCancion() {
        for ((u, i) in songs) {
            val want = (i.options.first().source as PieceSource.Pop).spec
            val offered = AppSongs.suggestions(i)
            assertTrue(offered.isNotEmpty(), "${i.id}: ninguna canción de la app")
            for (p in offered) {
                val spec = (p.source as PieceSource.Pop).spec
                assertEquals(want.style, spec.style); assertEquals(want.texture, spec.texture)
                assertEquals(p, AppSongs.piece(p.id))
                assertTrue(PopArranger.build(spec, p.title).notes.isNotEmpty(), p.id)
                assertEquals(want.style == PopStyle.VALS, PopSongs.song(spec.songId!!).beatsPerMeasure == 3, p.id)
                val done = user(listOf(EvalRecord("fun", p.id, p.title, start, 8.0, true, 80.0, 80.0, "Ambas manos")))
                assertTrue(ProgressCalculator(done).itemState(i, u.step).done, p.id)
            }
        }
        assertNull(AppSongs.piece("cancionapp~nada~ACORDES~BLOQUES")); assertNull(AppSongs.piece("fun-1"))
    }

    @Test fun tuCancionSeProponeAlEmpezarLaUnidadSiguienteSinGastarMinutos() {
        val (u, i) = songs.first()
        val done = pop.units.takeWhile { it.id != u.id }.plus(u).flatMap { it.step.items }.filter { it.kind != ItemKind.TU_CANCION }
            .flatMap { x -> x.options.map { EvalRecord(x.id, it.id, it.title, start - 3 * day, 9.0, true, 80.0, 80.0, "Ambas manos") } }
        val with = SessionPlanner.plan(user(done), pop, start + 1000, start)
        val song = assertNotNull(with.firstOrNull { it.kind == SessionKind.TU_CANCION })
        assertEquals(i.id, song.itemId); assertFalse(song.must)
        // Con la canción ya tocada otro día, el resto de la sesión es el mismo
        val style = (i.options.first().source as PieceSource.Pop).spec.style.name
        val before = SessionPlanner.plan(user(done + EvalRecord("fun", "mysong~a~b~$style~f", "A", start - 3 * day, 9.0, true, 80.0, 80.0, "Ambas manos")), pop, start + 1000, start)
        assertEquals(before.map { it.itemId to it.pieceId }, with.filter { it.kind != SessionKind.TU_CANCION }.map { it.itemId to it.pieceId })
    }

    @Test fun losMinutosDeLaSesionNoCuentanLoOpcional() {
        val tasks = SessionPlanner.plan(user(songs.first().let { (u, _) -> pop.units.takeWhile { it.id != u.id }.plus(u).flatMap { it.step.items }.filter { it.kind != ItemKind.TU_CANCION }
            .flatMap { x -> x.options.map { EvalRecord(x.id, it.id, it.title, start - 3 * day, 9.0, true, 80.0, 80.0, "Ambas manos") } } }), pop, start + 1000, start)
        assertEquals(tasks.sumOf { it.minutes }, SessionPlanner.minutes(tasks) + SessionPlanner.optionalMinutes(tasks))
        assertTrue(SessionPlanner.optionalMinutes(tasks) > 0)
        assertTrue(tasks.filter { it.must }.sumOf { it.minutes } <= SessionPlanner.minutes(tasks))
    }

    @Test fun soloLaObraQuePideLaPruebaDeNivelEsDeLaPrueba() {
        val u = UserProfile("u", "Ana", 0, placement = mapOf(esc.id to PlacementTest(start)))
        val ask = Placement.state(u, esc, u.placement.getValue(esc.id)) as Placement.State.Ask
        assertEquals(esc.id, Placement.courseAsking(u, ask.piece.id))
        assertNull(Placement.courseAsking(u, full.id.takeIf { it != ask.piece.id } ?: "otra"))
    }
}
