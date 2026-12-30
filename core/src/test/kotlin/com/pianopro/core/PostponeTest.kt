package com.pianopro.core

import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.SchoolCourse
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.StudyUnit
import com.pianopro.core.progress.AppData
import com.pianopro.core.progress.DayEnd
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.Postponed
import com.pianopro.core.progress.PostponeReason
import com.pianopro.core.progress.PostponeReason.EXPLICACION
import com.pianopro.core.progress.PostponeReason.FALLA
import com.pianopro.core.progress.PostponeReason.NO_SALE
import com.pianopro.core.progress.Postponing
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.ProgressJson
import com.pianopro.core.progress.SessionKind
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.teaching.StudentReport
import com.pianopro.core.teaching.StudentReports
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Aplazar ejercicios: qué se abre, qué sigue cerrado, los límites, la sesión de hoy y lo que le llega al profesor. */
class PostponeTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 3600 * 1000
    private val zone = ZoneOffset.UTC
    private val c = SchoolCourse.course
    /** Una unidad con al menos cuatro ejercicios obligatorios, y que no sea la última. */
    private val unit: StudyUnit = c.units.dropLast(1).first { u -> u.step.items.count { Lessons.counts(it) } >= 4 }
    private val next: StudyUnit = c.units[c.units.indexOf(unit) + 1]
    private val req: List<Item> = unit.step.items.filter { Lessons.counts(it) }

    private fun rec(item: Item, pieceId: String, t: Long, ok: Boolean) =
        EvalRecord(item.id, pieceId, pieceId, t, if (ok) 8.0 else 4.0, ok, 80.0, 80.0, "Ambas manos")
    private fun pass(item: Item, t: Long = now - 5 * day) = item.options.map { rec(item, it.id, t, true) }
    private fun passStep(s: Step) = s.items.filter { Lessons.counts(it) }.flatMap { pass(it) }
    private fun put(item: Item, why: PostponeReason, t: Long = now, comment: String = "") =
        Postponed("${item.id}-$t", item.id, item.options.singleOrNull()?.id, item.title, why.key, comment, t)

    /** Alumno que ha llegado a la unidad, con [done] ejercicios suyos superados. */
    private fun user(done: List<Item> = emptyList(), postponed: List<Postponed> = emptyList(), more: List<EvalRecord> = emptyList()) =
        UserProfile("u", "Ana", 0, history = c.units.takeWhile { it != unit }.flatMap { passStep(it.step) } + done.flatMap { pass(it) } + more, postponed = postponed)

    @Test fun aplazarAbreElSiguiente() {
        for (why in PostponeReason.entries) {
            assertNotNull(Locks(user()).itemLock(req[1], unit.step))
            val u = user(postponed = listOf(put(req[0], why)))
            val locks = Locks(u)
            assertNull(locks.itemLock(req[1], unit.step), why.key)
            assertNotNull(locks.itemLock(req[2], unit.step), "el tercero sigue esperando al segundo")
            assertNull(locks.itemLock(req[0], unit.step), "lo aplazado se puede abrir")
            assertTrue(!locks.state(unit.step).items.first { it.item.id == req[0].id }.done, "aplazado no es superado")
            assertEquals(req[1].id, ProgressCalculator(u).unitCourseNext(c)!!.second.id)
        }
    }

    @Test fun soloLoQueNoSaleCierraLaLeccion() {
        for (why in PostponeReason.entries) {
            val u = user(done = req.drop(1), postponed = listOf(put(req[0], why)))
            val lock = Locks(u).lessonLock(next.step)
            val going = ProgressCalculator(u).unitCourseNext(c)!!
            if (why == NO_SALE) {
                assertNotNull(lock); println(lock.reason)
                assertTrue("aplazaste" in lock.reason)
                assertEquals(req[0].id, going.second.id, "lo que queda es lo aplazado")
            } else {
                assertNull(lock, why.key)
                assertEquals(next.id, going.first.id)
            }
            // Al superarlo deja de estar pendiente y se abre todo
            val after = Locks(u.copy(history = u.history + pass(req[0], now)))
            assertNull(after.lessonLock(next.step))
            assertTrue(after.waitingIn(unit.step).isEmpty())
        }
    }

    private fun tries(item: Item, vararg at: Long) = at.map { rec(item, item.options.first().id, it, false) }

    @Test fun limitesDeNoMeSale() {
        fun why(u: UserProfile, i: Item) = Postponing(u, zone).cannotPostponeHard(i.id)
        assertNotNull(why(user(), req[0]))
        assertNotNull(why(user(more = tries(req[0], now - 3000, now - 2000, now - 1000)), req[0]), "tres intentos el mismo día no bastan")
        assertNotNull(why(user(more = tries(req[0], now - 2 * day, now)), req[0]), "dos intentos no bastan")
        assertNull(why(user(more = tries(req[0], now - 2 * day, now - 1000, now)), req[0]))
        // Dos a la vez, como mucho; los otros motivos no cuentan
        val three = tries(req[2], now - 2 * day, now - 1000, now)
        val two = listOf(put(req[0], NO_SALE), put(req[1], NO_SALE))
        assertTrue("Ya tienes 2" in why(user(postponed = two, more = three), req[2])!!)
        assertNull(why(user(postponed = listOf(put(req[0], FALLA), put(req[1], EXPLICACION)), more = three), req[2]))
        // Superado uno, se puede aplazar otro
        assertNull(why(user(done = listOf(req[0]), postponed = two, more = three), req[2]))
        // El último de la unidad no se aplaza: no serviría para pasar
        assertTrue("último" in why(user(done = req.dropLast(1), more = tries(req.last(), now - 2 * day, now - 1000, now)), req.last())!!)
    }

    @Test fun mandaElUltimoMotivo() {
        val u = user(done = req.drop(1), postponed = listOf(put(req[0], NO_SALE, now - day), put(req[0], FALLA, now, "No suena")))
        assertEquals(listOf(FALLA.key), Postponing(u, zone).pending.map { it.reason })
        assertNull(Locks(u).lessonLock(next.step))
    }

    @Test fun cuandoSaleElBoton() {
        val p = Postponing(user(done = listOf(req[0])), zone)
        assertTrue(!p.applies(req[0].id), "superado")
        assertTrue(p.applies(req[1].id))
        assertTrue(!p.applies(req[2].id), "bloqueado")
        unit.step.items.filter { it.optional }.forEach { assertTrue(!p.applies(it.id), "opcional") }
        assertTrue(!p.applies("fun"))
    }

    @Test fun sesionDeHoy() {
        val start = now - 1000
        fun plan(u: UserProfile) = SessionPlanner.plan(u, c, now, start)
        // Recién aplazado: el camino sigue por el siguiente y lo aplazado no se propone como opcional
        val hard = plan(user(postponed = listOf(put(req[0], NO_SALE))))
        assertEquals(req[1].id, hard.first { !it.extra && it.itemId != null }.itemId)
        assertTrue(hard.none { it.kind == SessionKind.APLAZADO })
        // Con el resto hecho, lo que no sale es lo que toca, y no se cuela nada de la unidad siguiente por delante
        val end = plan(user(done = req.drop(1), postponed = listOf(put(req[0], NO_SALE))))
        assertEquals(req[0].id, SessionPlanner.current(end.filter { !it.extra && it.itemId != null })!!.itemId)
        // Lo que falla no estorba: se sigue por la unidad siguiente, y a los tres días vuelve aparte
        for ((ago, back) in listOf(0L to false, 2L to false, 3L to true, 20L to true)) {
            val t = plan(user(done = req.drop(1), postponed = listOf(put(req[0], FALLA, now - ago * day))))
            assertEquals(next.id, t.first { !it.extra && it.itemId != null }.stepId)
            assertTrue(t.none { !it.extra && it.itemId == req[0].id })
            val extra = t.filter { it.kind == SessionKind.APLAZADO }
            assertEquals(back, extra.any { it.itemId == req[0].id }, "hace $ago días")
            assertTrue(extra.all { it.extra && !it.must })
            assertNull(Locks(user(done = req.drop(1), postponed = listOf(put(req[0], FALLA)))).pieceLock(req[0], unit.step, req[0].options.first().id))
        }
        // Probado hoy sin éxito, espera otros tres días
        val tried = plan(user(done = req.drop(1), postponed = listOf(put(req[0], FALLA, now - 9 * day)), more = tries(req[0], now - 10)))
        assertTrue(tried.none { it.kind == SessionKind.APLAZADO })
    }

    @Test fun finDelCursoConPendientes() {
        val all = UserProfile("u", "Ana", 0, history = c.units.filter { it != unit }.flatMap { passStep(it.step) } + req.drop(1).flatMap { pass(it) }, postponed = listOf(put(req[0], FALLA)),
            reviews = doneReviews(c.units))
        assertEquals(unit.id, ProgressCalculator(all).currentUnit(c)!!.id, "el curso no está terminado")
        assertEquals(req[0].id, SessionPlanner.plan(all, c, now, now - 1000).first { !it.extra && it.itemId != null }.itemId)
        val done = all.copy(history = all.history + pass(req[0]))
        assertNull(ProgressCalculator(done).currentUnit(c))
    }

    @Test fun avisoAlAcabarLaUnidad() {
        val last = req.last()
        val before = user(done = req.drop(1).dropLast(1), postponed = listOf(put(req[0], FALLA)))
        val end = DayEnd.check(before, before.copy(history = before.history + pass(last, now)), c, now - 1000, null) { SessionPlanner.plan(it, c, now, now - 1000) }
        assertNotNull(end); println(end.title + "\n" + end.lines.joinToString("\n"))
        assertEquals(1, end.pending)
        assertTrue(end.lines[0].contains("menos un ejercicio aplazado"))
        assertEquals(next.id, end.next!!.first.id)
    }

    @Test fun metodosTambien() {
        val m = MethodsData.methods.first { m -> m.lessons[0].items.count { Lessons.counts(it) } > 1 }
        val items = m.lessons[0].items.filter { Lessons.counts(it) }
        val u = UserProfile("u", "Ana", 0, postponed = listOf(put(items[0], NO_SALE)))
        assertNull(Locks(u).itemLock(items[1], m.lessons[0]))
        assertEquals(items[1].id, ProgressCalculator(u).methodNext(m)!!.second.id)
        val rest = u.copy(history = items.drop(1).flatMap { pass(it) })
        assertNotNull(Locks(rest).lessonLock(m.lessons[1]))
        assertEquals(items[0].id, ProgressCalculator(rest).methodNext(m)!!.second.id)
    }

    @Test fun loQueLeLlegaAlProfesor() {
        val u = user(done = listOf(req[1]), postponed = listOf(put(req[0], FALLA, now - day, "No suena el segundo acorde"), put(req[1], NO_SALE, now - 9 * day)))
        val r = StudentReport.decode(StudentReports.build(u, now, zone, { emptyList() }, { emptyList() }).encode())!!
        val (open, solved) = r.notices!!
        assertEquals("falla" to "No suena el segundo acorde", open.reason to open.comment)
        assertNull(open.resolvedAt)
        assertEquals(now - 5 * day, solved.resolvedAt)
        assertTrue(open.where.startsWith("Unidad ") && open.where.contains(", ejercicio "), open.where)
        assertNull(StudentReport.decode("""{"name":"Ana","at":1}""")!!.notices, "un resumen de una versión anterior")
    }

    @Test fun seGuardaYSeJunta() {
        val a = user(postponed = listOf(put(req[0], NO_SALE)))
        assertEquals(a.postponed, ProgressJson.decode(ProgressJson.encode(AppData(users = listOf(a)))).users[0].postponed)
        val b = user(postponed = a.postponed + put(req[1], FALLA, now + 1, "x"))
        assertEquals(2, ProgressJson.merge(a, b).postponed.size)
    }
}
