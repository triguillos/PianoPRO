package com.pianopro.core

import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.ModernCourse
import com.pianopro.core.curriculum.SchoolCourse
import com.pianopro.core.curriculum.Step
import com.pianopro.core.progress.DayEnd
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DayEndTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 3600 * 1000
    private val start = now - 3600_000
    private val c = SchoolCourse.course

    private fun pass(i: Item, pieceId: String, t: Long) = EvalRecord(i.id, pieceId, pieceId, t, 8.0, true, 80.0, 80.0, "Ambas manos")
    private fun passAll(i: Item, t: Long) = i.options.map { pass(i, it.id, t) }
    private fun required(s: Step) = s.items.filter { Lessons.counts(it) }

    @Test fun avisaAlTerminarLaUnidad() {
        val u1 = c.units[0].step
        val req = required(u1)
        // Todo superado ayer menos el último ejercicio; hoy se supera el último
        val before = UserProfile("u", "Ana", 0, history = req.dropLast(1).flatMap { passAll(it, now - day) })
        val last = req.last()
        val after = before.copy(history = before.history + passAll(last, now - 10))
        val d = DayEnd.check(before, after, last.id)
        assertNotNull(d)
        assertEquals(u1.id, d.unit.id)
        assertTrue(d.detail.startsWith("Unidad 1.1 completada"), d.detail)
        assertEquals(c.units[1].step.id, d.next?.first?.id)
        assertTrue(d.nextLabel!!.startsWith("Unidad 1.2, ejercicio 1"), d.nextLabel)
        // Una evaluación que no termina nada no avisa
        val mid = req[1]
        val b2 = UserProfile("u", "Ana", 0, history = passAll(req[0], now - day))
        assertNull(DayEnd.check(b2, b2.copy(history = b2.history + passAll(mid, now - 10)), mid.id))
        // Volver a tocar algo de una unidad ya terminada tampoco
        assertNull(DayEnd.check(after, after.copy(history = after.history + passAll(last, now - 5)), last.id))
    }

    /**
     * Unidad 1.2 de Piano moderno tocada entera en un día, paso a paso: el aviso sale solo con el último paso de la unidad (antes salía al
     * superar «Pasos» al 80 %, porque los minutos del día ya estaban llenos) y la sesión nunca acaba entre dos escalones.
     */
    @Test fun noAvisaConPasosPendientes() {
        val c = ModernCourse.course
        val u2 = c.units[1].step
        val seen = setOf(c.units[1].id)
        val steps = required(u2).flatMap { i -> if (Lessons.sequential(i)) i.options.map { i to it.id } else i.options.take(i.required).map { i to it.id } }
        val pasos80 = steps.indexOfFirst { (i, p) -> i.title.startsWith("Pasos") && p == i.options[1].id }
        assertTrue(pasos80 >= 0, "la unidad 1.2 tiene «Pasos» por escalones: " + steps.map { it.first.title })
        // Empezando el día en cualquier punto de la unidad (lo anterior, superado ayer)
        for (from in steps.indices) {
            var user = UserProfile("u", "Ana", 0, history = required(c.units[0].step).flatMap { passAll(it, now - 2 * day) } +
                steps.take(from).map { (i, p) -> pass(i, p, now - day) })
            for (k in from until steps.size) {
                val (item, pid) = steps[k]
                val after = user.copy(history = user.history + pass(item, pid, now - 100 + k))
                val d = DayEnd.check(user, after, item.id)
                if (k < steps.lastIndex) assertNull(d, "aviso antes de tiempo tras ${item.title} / $pid") else assertEquals(u2.id, d?.unit?.id)
                if (Lessons.sequential(item) && pid != item.options.last().id) {
                    val cur = SessionPlanner.current(SessionPlanner.plan(after, c, now, start, seen))
                    assertEquals(item.options[item.options.indexOfFirst { it.id == pid } + 1].id, cur?.pieceId, "desde $from, tras $pid")
                }
                user = after
            }
        }
    }

    @Test fun metodosAvisanAlTerminarLaLeccion() {
        val m = MethodsData.methods.first()
        val l1 = m.lessons[0]
        val req = required(l1)
        val before = UserProfile("u", "Ana", 0, history = req.dropLast(1).flatMap { passAll(it, now - day) })
        val after = before.copy(history = before.history + passAll(req.last(), now - 10))
        val d = DayEnd.check(before, after, req.last().id)
        assertNotNull(d)
        assertTrue(d.detail.startsWith("Lección 1 completada"), d.detail)
        assertEquals(m.lessons[1].id, d.next?.first?.id)
    }
}
