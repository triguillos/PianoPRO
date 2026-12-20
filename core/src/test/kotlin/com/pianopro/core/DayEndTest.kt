package com.pianopro.core

import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.MethodsData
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
        val d = DayEnd.check(before, after, last.id, now, start)
        assertNotNull(d)
        assertEquals(u1.id, d.unit?.id)
        assertTrue(d.detail.startsWith("Unidad 1.1 completada"), d.detail)
        assertEquals(c.units[1].step.id, d.next?.first?.id)
        assertTrue(d.nextLabel!!.startsWith("Unidad 1.2, ejercicio 1"), d.nextLabel)
        // Una evaluación que no termina nada no avisa
        val mid = req[1]
        val b2 = UserProfile("u", "Ana", 0, history = passAll(req[0], now - day))
        assertNull(DayEnd.check(b2, b2.copy(history = b2.history + passAll(mid, now - 10)), mid.id, now, start))
        // Volver a tocar algo de una unidad ya terminada tampoco
        assertNull(DayEnd.check(after, after.copy(history = after.history + passAll(last, now - 5)), last.id, now, start))
    }

    @Test fun avisaAlTerminarLaSesionDeHoy() {
        // Sin historial, se van superando hoy los pasos de la sesión en orden hasta el último
        var user = UserProfile("u", "Ana", 0)
        val seen = setOf(c.units[0].id)
        val path = SessionPlanner.plan(user, c, now, start, seen).filter { !it.extra && it.itemId != null }
        var events = 0
        var last: DayEnd? = null
        for ((k, t) in path.withIndex()) {
            val item = com.pianopro.core.curriculum.CurriculumData.item(t.itemId!!)
            val pid = t.pieceId ?: item.options.first().id
            val after = user.copy(history = user.history + pass(item, pid, now - 100 + k))
            DayEnd.check(user, after, item.id, now, start, seen)?.let { events++; last = it }
            user = after
        }
        assertEquals(1, events, "un solo aviso al terminar la sesión")
        assertTrue(last!!.sessionDone)
        assertNotNull(last!!.next)
    }

    @Test fun metodosAvisanAlTerminarLaLeccion() {
        val m = MethodsData.methods.first()
        val l1 = m.lessons[0]
        val req = required(l1)
        val before = UserProfile("u", "Ana", 0, history = req.dropLast(1).flatMap { passAll(it, now - day) })
        val after = before.copy(history = before.history + passAll(req.last(), now - 10))
        val d = DayEnd.check(before, after, req.last().id, now, start)
        assertNotNull(d)
        assertTrue(d.detail.startsWith("Lección 1 completada"), d.detail)
        assertEquals(m.lessons[1].id, d.next?.first?.id)
    }
}
