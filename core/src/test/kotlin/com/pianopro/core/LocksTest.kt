package com.pianopro.core

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.SchoolCourse
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.SessionKind
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.SessionTask
import com.pianopro.core.progress.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Bloqueo de ejercicios y lecciones, y la sesión de hoy como camino exacto. */
class LocksTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 3600 * 1000
    private val c = SchoolCourse.course

    private fun pass(item: Item, pieceId: String = item.options.first().id, t: Long = now - 3 * day) =
        EvalRecord(item.id, pieceId, item.options.first { it.id == pieceId }.title, t, 8.0, true, 80.0, 80.0, "Ambas manos")

    /** Todo lo obligatorio de una lección (todas sus piezas). */
    private fun passStep(s: Step, t: Long = now - 3 * day) = s.items.filter { Lessons.counts(it) }.flatMap { i ->
        if (i.kind == com.pianopro.core.curriculum.ItemKind.TU_CANCION) {
            // «Tu canción»: vale una canción propia superada en el estilo de la unidad
            val style = (i.options.first().source as com.pianopro.core.curriculum.PieceSource.Pop).spec.style.name
            listOf(EvalRecord("fun", "mysong~x~bloque~$style~0", "Mi canción", t, 8.0, true, 80.0, 80.0, "Ambas manos"))
        } else i.options.map { pass(i, it.id, t) }
    }

    /** Cada lección de cursos y métodos tiene algo obligatorio que tocar, y nada obligatorio sin piezas (si no, se atascaría). */
    @Test fun leccionesSinAtascos() {
        val steps = UnitCourses.allSteps + MethodsData.methods.flatMap { it.lessons }
        for (s in steps) {
            assertTrue(s.items.any { Lessons.counts(it) }, "${s.id} no tiene nada obligatorio")
            for (i in s.items) assertTrue(i.optional || i.options.isNotEmpty() || UnitCourses.isReview(s), "${i.id} obligatorio y sin piezas")
        }
        // Qué es opcional (para el informe)
        val opt = (UnitCourses.allSteps + MethodsData.methods.flatMap { it.lessons } + CurriculumData.courses.flatMap { it.steps }).flatMap { it.items }.filter { it.optional }
        println("opcionales: ${opt.size} · " + opt.groupBy { it.title.substringBefore(" (") }.map { (k, v) -> "$k ×${v.size}" }.joinToString("; "))
    }

    /** Una obra con un tramo reposando abre el ejercicio siguiente ese día, pero no la unidad siguiente. */
    @Test fun reposarAbreElSiguiente() {
        val today = java.time.LocalDate.now(); val d = today.toEpochDay()
        val start = today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val u = c.units.first { u -> u.step.items.filter { Lessons.counts(it) }.let { l -> l.size >= 4 && l.indexOfFirst { Lessons.sequential(it) } in 0 until l.lastIndex } }
        val req = u.step.items.filter { Lessons.counts(it) }; val i = req.indexOfFirst { Lessons.sequential(it) }
        val before = c.units.takeWhile { it != u }.flatMap { passStep(it.step, start - 3 * day) } + req.take(i).flatMap { x -> x.options.map { pass(x, it.id, start - 3 * day) } }
        val user = UserProfile("u", "Ana", 0, history = before)
        assertNotNull(Locks(user).itemLock(req[i + 1], u.step)); assertNull(Locks(user).openedByResting(req[i].id))
        val rest = user.copy(resting = mapOf(req[i].id to d)); val locks = Locks(rest)
        assertNull(locks.itemLock(req[i], u.step)); assertNull(locks.itemLock(req[i + 1], u.step)); assertEquals(req[i + 1].id, locks.openedByResting(req[i].id)?.id)
        req.getOrNull(i + 2)?.let { assertNotNull(locks.itemLock(it, u.step)) }                   // solo el siguiente
        assertFalse(locks.passable(u.step)); assertNotNull(locks.lessonLock(c.units[c.units.indexOf(u) + 1].step))
        assertNotNull(Locks(rest, d + 1).itemLock(req[i + 1], u.step))                     // solo hoy
        assertEquals(0, com.pianopro.core.progress.Postponing(rest).pending.size)            // no es aplazarlo
        // La sesión sigue por lo siguiente, sin dar la obra por hecha, y no enseña nada de la unidad siguiente
        val plan = SessionPlanner.plan(rest, c, start + day / 2, start)
        val t = plan.single { it.resting }; assertEquals(req[i].id, t.itemId); assertFalse(t.done)
        assertEquals(req[i + 1].id, SessionPlanner.current(plan)!!.itemId)
        assertTrue(plan.filter { !it.extra }.all { it.stepId == u.id })
        // Los días que piden los tramos cuentan en la previsión
        val id = req[i].options.first().id
        val base = SessionPlanner.unitDays(user, c, start, start, times = com.pianopro.core.progress.SessionTimes(u.step.items.flatMap { it.options }.associate { it.id to com.pianopro.core.progress.PieceMinutes(1.0, 0.1) }))!!
        val more = SessionPlanner.unitDays(user, c, start, start, times = com.pianopro.core.progress.SessionTimes(u.step.items.flatMap { it.options }.associate { it.id to com.pianopro.core.progress.PieceMinutes(1.0, 0.1) }, tramoDays = mapOf(id to 9)))!!
        assertEquals(base.day - 1 + 9, more.of); assertTrue(base.of!! < more.of!!)
    }

    @Test fun ejerciciosEnOrden() {
        val u1 = c.units[0].step
        val req = u1.items.filter { Lessons.counts(it) }
        var user = UserProfile("u", "Ana", 0)
        var locks = Locks(user)
        assertNull(locks.lessonLock(u1))
        assertNull(locks.itemLock(req[0], u1))
        val l = locks.itemLock(req[1], u1)
        assertNotNull(l); println(l.reason)
        assertTrue(l.reason.contains("ejercicio ${Lessons.exerciseNumber(u1, req[0])}"))
        // Los opcionales están abiertos en una lección abierta
        u1.items.filter { it.optional }.forEach { assertNull(locks.itemLock(it, u1), it.id) }
        // La lección siguiente, cerrada, y dice qué falta
        val l2 = locks.lessonLock(c.units[1].step)
        assertNotNull(l2); println(l2.reason)
        assertTrue(l2.reason.contains("unidad 1.1"))
        // Superado el primero, se abre el segundo y no el tercero
        user = user.copy(history = req[0].options.map { pass(req[0], it.id) })
        locks = Locks(user)
        assertNull(locks.itemLock(req[1], u1))
        if (req.size > 2) assertNotNull(locks.itemLock(req[2], u1))
        // Con todo lo obligatorio superado (sin los opcionales) se abre la lección siguiente
        user = user.copy(history = passStep(u1))
        locks = Locks(user)
        assertNull(locks.lessonLock(c.units[1].step))
        assertNotNull(locks.lessonLock(c.units[2].step))
    }

    @Test fun escalonesEnOrden() {
        // Una canción por escalones: el 80 % no se abre sin el 60 %
        val (step, item) = c.units.flatMap { u -> u.step.items.map { u.step to it } }.first { Lessons.sequential(it.second) && Lessons.counts(it.second) }
        val before = c.units.takeWhile { it.step.id != step.id }.flatMap { passStep(it.step) } +
            step.items.takeWhile { it.id != item.id }.filter { Lessons.counts(it) }.flatMap { i -> i.options.map { pass(i, it.id) } }
        val locks = Locks(UserProfile("u", "Ana", 0, history = before))
        assertNull(locks.pieceLock(item, step, item.options[0].id))
        assertNotNull(locks.pieceLock(item, step, item.options[1].id))
        val locks2 = Locks(UserProfile("u", "Ana", 0, history = before + pass(item, item.options[0].id)))
        assertNull(locks2.pieceLock(item, step, item.options[1].id))
        assertNotNull(locks2.pieceLock(item, step, item.options[2].id))
    }

    @Test fun loSuperadoSiempreSeAbre() {
        // Superado fuera de orden (historial antiguo): se puede volver a abrir aunque lo anterior falte
        val u1 = c.units[0].step
        val last = u1.items.last { Lessons.counts(it) }
        val locks = Locks(UserProfile("u", "Ana", 0, history = last.options.map { pass(last, it.id) }))
        assertNull(locks.itemLock(last, u1))
        assertNull(locks.pieceLock(last, u1, last.options.first().id))
    }

    @Test fun metodosYProgramaTambien() {
        val m = MethodsData.methods.first()
        val locks = Locks(UserProfile("u", "Ana", 0))
        assertNotNull(locks.lessonLock(m.lessons[1]))
        val req = m.lessons[0].items.filter { Lessons.counts(it) }
        if (req.size > 1) assertNotNull(locks.itemLock(req[1], m.lessons[0]))
        assertNotNull(locks.lessonLock(CurriculumData.courses.first().steps[1]))
        // Al siguiente no pasa por los opcionales, salvo la lectura a primera vista, que se propone sin cerrar nada
        for (s in UnitCourses.allSteps) for (i in s.items.filter { Lessons.counts(it) && it.options.isNotEmpty() }) {
            val nx = LessonNav.next(i.id, i.options.last().id)
            if (nx is LessonNav.Next.NextItem) assertTrue(!nx.item.optional || nx.item.kind == com.pianopro.core.curriculum.ItemKind.PRIMERA_VISTA, "${i.id} -> ${nx.item.id}")
        }
    }

    /** Lo que abre una tarea: la pieza o, si hay que elegir, el elemento. */
    private fun target(t: SessionTask) = t.itemId + "/" + (t.pieceId ?: "*")

    /** La sesión es el mismo camino que «Al siguiente», empezando por el primer ejercicio sin superar. */
    @Test fun sesionEsElCamino() {
        for (course in UnitCourses.all) for (k in listOf(0, 3)) {
            // Tres unidades hechas o, si la cuarta es un repaso (ver ReviewsTest), también él
            val done = course.units.take(if (k > 0 && course.units[k].isReview) k + 1 else k)
            val hist = done.flatMap { passStep(it.step) }
            val user = UserProfile("u", "Ana", 0, history = hist, reviews = doneReviews(done))
            val tasks = SessionPlanner.plan(user, course, now, now - 1000)
            val path = tasks.filter { !it.extra && it.kind != SessionKind.CLASE }
            assertTrue(path.isNotEmpty(), course.id)
            // Empieza por el primer ejercicio sin superar de la primera lección sin terminar
            val calc = ProgressCalculator(user)
            val (step, item) = calc.unitCourseNext(course)!!
            assertEquals(item.id, path[0].itemId, "${course.id} k=$k")
            assertEquals(SessionKind.CLASE, tasks[0].kind, "${course.id} k=$k: la lección nueva empieza por la clase: " + tasks.take(3).map { it.where + " " + it.title })
            assertEquals(step.id, tasks[0].stepId)
            assertTrue(path[0].where.startsWith("${Lessons.label(step).replaceFirstChar { it.uppercase() }}, ejercicio "), path[0].where)
            // Solo la primera está abierta; las demás se abren al superar la anterior
            val locks = Locks(user)
            assertNull(locks.pieceLock(path[0].itemId!!, path[0].pieceId ?: item.options.first().id))
            // Cada tarea es la que da «Al siguiente» desde la anterior
            // (lo ya superado, p. ej. una pieza que ya tocaste en otra lección, no sale en la sesión: se salta)
            fun passedTarget(itemId: String, pieceId: String?): Boolean {
                val i = CurriculumData.item(itemId); val s = LessonNav.stepOfItem(itemId)!!
                val st = locks.state(s).items.first { it.item.id == itemId }
                return if (pieceId != null && Lessons.sequential(i)) pieceId in st.passedPieces else st.done
            }
            for ((a, b) in path.zipWithNext()) {
                var nx = LessonNav.next(a.itemId!!, a.pieceId ?: CurriculumData.item(a.itemId!!).options.first().id)
                while (true) {
                    val (ni, np) = when (val n = nx) {
                        is LessonNav.Next.PieceInItem -> n.item.id to n.piece.id
                        is LessonNav.Next.NextItem -> n.item.id to n.item.options.first().id
                        else -> break
                    }
                    if (!passedTarget(ni, np)) break
                    nx = LessonNav.next(ni, CurriculumData.item(ni).options.last().id)
                }
                val expected = when (nx) {
                    is LessonNav.Next.PieceInItem -> nx.item.id + "/" + nx.piece.id
                    is LessonNav.Next.NextItem -> nx.item.id + "/" + (nx.item.options.singleOrNull()?.id ?: if (Lessons.sequential(nx.item)) nx.item.options.first().id else "*")
                    is LessonNav.Next.NextLesson -> nx.step.items.first { Lessons.counts(it) }.let { it.id + "/" + (it.options.singleOrNull()?.id ?: if (Lessons.sequential(it)) it.options.first().id else "*") }
                    else -> "fin"
                }
                assertEquals(expected, target(b), "${course.id}: después de ${target(a)}")
            }
            val total = tasks.sumOf { it.minutes }
            assertTrue(total in course.dailyMinutes / 2..course.dailyMinutes + 20, "${course.id}: $total min para ${course.dailyMinutes}")
            if (course.id == "esc" && k == 0) println(tasks.joinToString("\n") { "${it.where} · ${it.label}: ${it.title} (${it.minutes} min)${if (it.extra) " [aparte]" else ""}" })
        }
    }

    /** Lo superado hoy se queda en la lista como hecho, y la tarea actual pasa a la siguiente. */
    @Test fun sesionEstableDuranteElDia() {
        val start = now - 1000
        val u = UserProfile("u", "Ana", 0)
        val t0 = SessionPlanner.plan(u, c, now, start, classSeen = setOf(c.units[0].id))
        val first = SessionPlanner.current(t0)!!
        val item = CurriculumData.item(first.itemId!!)
        val t1 = SessionPlanner.plan(u.copy(history = item.options.map { pass(item, it.id, now - 10) }), c, now, start, classSeen = setOf(c.units[0].id))
        assertEquals(t0.map { target(it) }.take(3), t1.map { target(it) }.take(3))
        assertTrue(t1.first { it.itemId == first.itemId }.done)
        assertEquals(t0.filter { !it.extra && it.kind != SessionKind.CLASE }[1].itemId, SessionPlanner.current(t1)!!.itemId)
    }
}
