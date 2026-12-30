package com.pianopro.core

import com.pianopro.core.curriculum.ModernCourse
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.HomeToday
import com.pianopro.core.progress.SessionKind
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.SessionTask
import com.pianopro.core.progress.TodayRow
import com.pianopro.core.progress.UserProfile
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La tarjeta «Sesión de hoy» de Inicio: qué enseña y qué abre su único botón en cada momento del día. */
class HomeTodayTest {
    private fun review(id: String, done: Boolean = false, failed: Boolean = false) =
        SessionTask(SessionKind.REPASO, id, "", 2, "u0", "i-$id", id, done = done, failed = failed, extra = true, must = true)
    private fun fresh(item: String, title: String, done: Boolean = false, resting: Boolean = false) =
        SessionTask(SessionKind.NUEVO, title, "", 4, "u1", item, title, done = done, resting = resting)
    private val steps = listOf(60, 80).map { fresh("song", "Estrellita · al $it %") } + fresh("song", "Estrellita · a tempo (100 %)")
    private val optional = SessionTask(SessionKind.RUTINA, "Escala", "", 3, "u0", "esc", "esc", extra = true)

    @Test fun alEmpezarElDiaTocaElRepasoYSePuedeSaltar() {
        val h = HomeToday.of(listOf(fresh("ear", "Oído")) + steps + optional + review("a") + review("b"))
        assertEquals("Empezar", h.button); assertFalse(h.begun); assertFalse(h.reviewLast)
        assertEquals("a", h.now?.pieceId); assertEquals("ear", h.skipTo?.itemId)
        assertEquals(listOf("a", "b"), h.review.map { it.title })
        // Los pasos de una canción van en una línea, y lo opcional no sale
        assertEquals(listOf("Oído" to 4, "Estrellita" to 12), h.fresh.map { it.title to it.minutes })
        assertEquals(20, h.minutes); assertEquals(20, h.minutesLeft)
    }

    @Test fun siEmpiezaPorLoNuevoElRepasoQuedaParaElFinal() {
        val tasks = listOf(fresh("ear", "Oído")) + review("a")
        val h = HomeToday.of(tasks, at = "ear")
        assertEquals("ear", h.now?.itemId); assertTrue(h.reviewLast); assertNull(h.skipTo)
        assertEquals("Seguir con Oído", h.button)
        val after = HomeToday.of(listOf(fresh("ear", "Oído", done = true)) + review("a"), at = "ear")
        assertEquals("a", after.now?.pieceId); assertEquals("Seguir con a", after.button)
    }

    @Test fun elRepasoSoloVaAlFinalSiFaltaPorHacer() {
        val ear = fresh("ear", "Oído")
        assertEquals("Primero, un repaso corto", HomeToday.of(listOf(ear) + review("a")).reviewTitle)
        assertEquals("Repaso corto, para el final", HomeToday.of(listOf(ear) + review("a"), at = "ear").reviewTitle)
        // Hecho antes que lo nuevo, que es lo normal: no queda nada para el final
        assertFalse(HomeToday.of(listOf(ear) + review("a", done = true), at = "ear").reviewLast)
        assertFalse(HomeToday.of(listOf(ear) + review("a", done = true, failed = true)).reviewLast)
        assertTrue(HomeToday.of(listOf(ear) + review("a", done = true) + review("b"), at = "ear").reviewLast)
    }

    @Test fun aMediasSigueLaMismaCancion() {
        val tasks = listOf(steps[0].copy(done = true)) + steps.drop(1) + review("a", done = true)
        val h = HomeToday.of(tasks, at = "song")
        assertEquals("Seguir con Estrellita", h.button); assertEquals(8, h.minutesLeft)
        assertEquals(TodayRow.State.AHORA, h.fresh.single().state); assertEquals(8, h.fresh.single().minutes)
        // Lo último abierto fue otra cosa, o algo ya hecho: manda la lista
        assertEquals(h.now, HomeToday.of(tasks, at = "otra").now); assertEquals(h.now, HomeToday.of(tasks, at = "i-a").now)
    }

    @Test fun terminadaDejaSeguirAvanzando() {
        val h = HomeToday.of(listOf(fresh("ear", "Oído", done = true), fresh("song", "Obra", resting = true), review("a", done = true, failed = true)))
        assertNull(h.now); assertEquals("Seguir avanzando", h.button); assertEquals(0, h.minutesLeft)
        assertEquals(listOf(TodayRow.State.HECHA, TodayRow.State.REPOSA), h.fresh.map { it.state })
        assertEquals(TodayRow.State.NO_SALIO, h.review.single().state)
    }

    @Test fun conUnCursoDeVerdad() {
        val start = 1_800_000_000_000L; val day = 24L * 3600 * 1000
        val c = ModernCourse.course
        val history = c.units[0].step.items.filter { !it.optional }.flatMap { i -> i.options.map { EvalRecord(i.id, it.id, it.title, start - day, 9.0, true, 90.0, 90.0, "Ambas manos") } }
        val tasks = SessionPlanner.plan(UserProfile("u", "Ana", 0, history = history), c, start + 1000, start)
        val h = HomeToday.of(tasks)
        assertTrue(h.review.isNotEmpty() && h.fresh.isNotEmpty())
        assertEquals(SessionPlanner.current(tasks), h.now)
        assertEquals(SessionPlanner.minutes(tasks), h.minutes)
        assertEquals(h.skipTo, HomeToday.of(tasks, at = assertNotNull(h.skipTo).itemId).let { if (h.skipTo!!.itemId == null) h.skipTo else it.now })
        assertTrue((h.review + h.fresh).none { "%" in it.title })
    }

    /** Lo que confundía: dos botones a la misma lección. En Inicio solo puede haber uno para el curso de hoy. */
    @Test fun inicioTieneUnSoloBotonDeEstudiar() {
        val ui = File("../app/src/main/java/com/pianopro/app/ui")
        val home = File(ui, "screens/ProgramScreens.kt").readText().substringAfter("fun HomeScreen(").substringBefore("\n@Composable")
        assertEquals(1, Regex("\\bTodayCard\\(vm\\)").findAll(home).count())
        assertTrue("it.id != main" in home, "El curso de la tarjeta de hoy no se repite entre los demás")
        assertTrue(ui.walk().filter { it.extension == "kt" && it.name != "HelpScreen.kt" }.none { "donde lo dejaste\"" in it.readText() })
    }
}
