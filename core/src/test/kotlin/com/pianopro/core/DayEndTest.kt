package com.pianopro.core

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.ModernCourse
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.SchoolCourse
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.DayEnd
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.PieceMinutes
import com.pianopro.core.progress.PracticeEntry
import com.pianopro.core.progress.SessionKind
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.SessionTask
import com.pianopro.core.progress.SessionTimes
import com.pianopro.core.progress.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

    /** Lo que avisa la app tras una evaluación, con la clase de cada unidad ya leída. */
    private fun end(before: UserProfile, after: UserProfile, c: UnitCourse, times: SessionTimes = SessionTimes()): DayEnd? {
        val seen = c.units.map { it.id }.toSet()
        return DayEnd.check(before, after, c, start, SessionPlanner.unitDays(after, c, now, start, null, times)) { SessionPlanner.plan(it, c, now, start, seen, null, times) }
    }

    @Test fun avisaAlTerminarLaUnidad() {
        val u1 = c.units[0].step
        val req = required(u1)
        // Todo superado ayer menos el último ejercicio; hoy se supera el último
        val before = UserProfile("u", "Ana", 0, history = req.dropLast(1).flatMap { passAll(it, now - day) })
        val last = req.last()
        val after = before.copy(history = before.history + passAll(last, now - 10))
        val d = end(before, after, c)
        assertNotNull(d)
        assertEquals(u1.id, d.unit?.id)
        assertEquals("¡Unidad 1.1 completada!", d.title)
        assertEquals(c.units[1].step.id, d.next?.first?.id)
        assertTrue(d.nextLabel!!.startsWith("Unidad 1.2, ejercicio 1"), d.nextLabel)
        // Una evaluación que no termina nada no avisa
        val mid = req[1]
        val b2 = UserProfile("u", "Ana", 0, history = passAll(req[0], now - day))
        assertNull(end(b2, b2.copy(history = b2.history + passAll(mid, now - 10)), c)?.unit)
        // Volver a tocar algo de una unidad ya terminada tampoco
        assertNull(end(after, after.copy(history = after.history + passAll(last, now - 5)), c)?.unit)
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
                val d = end(user, after, c)?.unit
                if (k < steps.lastIndex) assertNull(d, "aviso antes de tiempo tras ${item.title} / $pid") else assertEquals(u2.id, d?.id)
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
        assertEquals("¡Lección 1 completada!", d.title)
        assertEquals(m.lessons[1].id, d.next?.first?.id)
    }

    /** Todas las piezas a [m] minutos. */
    private fun times(c: UnitCourse, m: Double) =
        SessionTimes(c.units.flatMap { it.step.items }.flatMap { it.options }.associate { it.id to PieceMinutes(m, 0.0) })

    /** Tocando siempre lo que dice la sesión, «Sesión de hoy terminada» sale una vez al día, con lo último de la lista, y la unidad cuando toca. */
    @Test fun avisaUnaVezAlAcabarLoDelDia() {
        for (c in listOf(SchoolCourse.course, ModernCourse.course, UnitCourses.course("ep1")!!)) {
            val t = times(c, 6.0); val seen = c.units.map { it.id }.toSet()
            var user = UserProfile("u", "Ana", 0); var reviews = 0
            for (d in 0 until 12) {
                val s0 = start + d * day; var n = 0; var ends = 0; val label = SessionPlanner.unitDays(user, c, s0, s0, null, t)
                fun plan(u: UserProfile) = SessionPlanner.plan(u, c, s0 + 1000, s0, seen, null, t)
                val list = plan(user).map { it.kind to it.itemId to (it.pieceId ?: "") }
                while (true) {
                    val cur = SessionPlanner.current(plan(user)) ?: break
                    assertEquals(0, ends, "${c.id} día $d: siguió habiendo tareas tras el aviso")
                    val i = CurriculumData.item(cur.itemId!!)
                    val pid = if (i.kind == ItemKind.TU_CANCION) "mysong~a~b~${(i.options.first().source as PieceSource.Pop).spec.style.name}~f" else null
                    // Unos repasos salen y otros no: cuentan igual y no cambian la lista
                    val recs = (pid?.let { listOf(it) } ?: cur.pieceId?.let { listOf(it) } ?: i.options.take(i.required).map { it.id })
                        .map { pass(i, it, s0 + 1000L * ++n).let { r -> if (cur.must && ++reviews % 2 == 0) r.copy(superado = false, nota = 5.0) else r } }
                    val after = recs.fold(user) { x, r -> com.pianopro.core.progress.Reviews.settle(x, r, s0).let { it.copy(history = it.history + r) } }
                    val days = SessionPlanner.unitDays(after, c, s0, s0, null, t)
                    assertEquals(label?.copy(finished = false), days?.copy(finished = false), "${c.id} día $d: el día de la unidad cambia a mitad de la sesión")
                    val e = DayEnd.check(user, after, c, s0, days, ::plan)
                    assertEquals(list, plan(after).map { it.kind to it.itemId to (it.pieceId ?: "") }, "${c.id} día $d: la lista cambia tras ${cur.title}")
                    if (days?.finished == true && e != null) assertFalse(e.lines.any { "Aún te queda" in it }, "${e.lines}")
                    if (e?.today == true) { ends++; assertNotNull(e.advice); assertTrue(e.left.isEmpty()) }
                    else if (e != null) assertTrue(e.left.isNotEmpty())
                    user = after
                }
                assertEquals(1, ends, "${c.id} día $d")
            }
        }
    }

    @Test fun ultimoEjercicioDeOido() {
        val c = ModernCourse.course; val u1 = c.units[0].step
        val ear = required(u1).last { it.kind == ItemKind.OIDO }
        val before = UserProfile("u", "Ana", 0, history = required(u1).filter { it != ear }.flatMap { passAll(it, now - day) })
        assertEquals(u1.id, end(before, before.copy(history = before.history + passAll(ear, now - 10)), c)?.unit?.id)
    }

    @Test fun consejoAlTerminarAntes() {
        val c = SchoolCourse.course; val item = required(c.units[0].step).first { !Lessons.sequential(it) && it.kind != ItemKind.OIDO && it.options.size == 1 }
        val p = item.options.single()
        fun task(must: Boolean = false) = SessionTask(if (must) SessionKind.REPASO else SessionKind.NUEVO, p.title, "", 5, c.units[0].id, item.id, p.id, done = true, extra = must, must = must, rough = must)
        fun advice(min: Int, t: SessionTask, vararg r: EvalRecord) =
            DayEnd.advice(UserProfile("u", "Ana", 0, history = r.toList(), practice = listOf(PracticeEntry(p.id, start, min * 60))), c, listOf(t), start)
        val ok = pass(item, p.id, now)
        advice(8, task(), ok.copy(nota = 9.5)).let { assertNull(it.repeat); assertTrue("avanza" in it.text && "8 minutos" in it.text, it.text) }
        assertTrue("1 minuto," in advice(1, task(), ok.copy(nota = 9.5)).text)
        advice(8, task(), ok.copy(nota = 7.3)).let { assertEquals(p.id, it.repeat?.second); assertTrue("7,3" in it.text, it.text) }
        val bad = ok.copy(nota = 5.0, superado = false)
        advice(8, task(), bad, bad, ok.copy(nota = 9.0)).let { assertEquals(p.id, it.repeat?.second); assertTrue("al intento 3" in it.text, it.text) }
        // Ya la repitió bien: a otra cosa
        assertNull(advice(8, task(), bad, bad, ok.copy(nota = 9.0), ok.copy(nota = 9.0)).repeat)
        advice(8, task(true), bad).let { assertEquals(p.id, it.repeat?.second); assertTrue("en unos días" in it.text, it.text) }
        // Con los minutos cumplidos no se manda más trabajo, y sin tiempo medido no se inventa
        assertTrue("dejarlo aquí" in advice(25, task(), ok.copy(nota = 9.5)).text)
        assertFalse("minutos" in advice(0, task(), ok.copy(nota = 9.5)).text)
    }

    @Test fun diaDeLaUnidad() {
        val c = ModernCourse.course; val t = times(c, 5.0); val u = c.units[0]
        val d0 = SessionPlanner.unitDays(UserProfile("u", "Ana", 0), c, now, start, null, t)!!
        assertEquals(1, d0.day); assertTrue(d0.of!! > 1); assertEquals("Unidad 1.1 · día 1 de unos ${d0.of}", d0.label)
        val first = required(u.step).first()
        val d1 = SessionPlanner.unitDays(UserProfile("u", "Ana", 0, history = passAll(first, now - day)), c, now, start, null, t)!!
        assertEquals(2, d1.day)
        assertEquals("Unidad 1.1 · día 2", SessionPlanner.unitDays(UserProfile("u", "Ana", 0, history = passAll(first, now - day)), c, now, start)!!.label)
    }
}
