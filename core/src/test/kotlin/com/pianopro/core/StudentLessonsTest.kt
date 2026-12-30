package com.pianopro.core

import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.PostponeReason
import com.pianopro.core.progress.Postponed
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.teaching.CourseLine
import com.pianopro.core.teaching.ExerciseState
import com.pianopro.core.teaching.StudentLessons
import com.pianopro.core.teaching.StudentReport
import com.pianopro.core.teaching.StudentReports
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Vista de profesor: las lecciones de un alumno, como las lleva él. */
class StudentLessonsTest {
    private val c = UnitCourses.course("esc")!!
    private val steps = c.units.map { it.step }
    private fun rec(itemId: String, piece: String, ok: Boolean, at: Long = 1000, nota: Double = if (ok) 8.0 else 4.0) =
        EvalRecord(itemId, piece, piece, at, nota, ok, 80.0, 80.0, "Ambas manos")
    private fun pass(step: com.pianopro.core.curriculum.Step) =
        step.items.filter { Lessons.counts(it) }.flatMap { i -> i.options.take(i.required).map { rec(i.id, it.id, true) } }
    private fun line(u: UserProfile, id: String = "esc"): CourseLine {
        val r = StudentReports.build(u, 5000, ZoneId.of("Europe/Madrid"), { emptyList() }, { emptyList() })
        // Como llega al profesor: después de viajar
        return StudentReport.decode(r.encode())!!.courses.first { it.id == id }
    }

    @Test fun cadaEjercicioComoLoVeElAlumno() {
        val must = steps[1].items.filter { Lessons.counts(it) }
        val u = UserProfile("u", "Ana", 0, history = pass(steps[0]) + rec(must[0].id, must[0].options[0].id, false, 1500) + rec(must[0].id, must[0].options[0].id, false, 2000, 5.0))
        val v = StudentLessons(line(u))
        assertEquals(steps[1].id, v.current?.id)
        sameAsTablet(u, v)
        assertEquals(must.size.let { 0 to it }, v.count(steps[1]))
        assertEquals(v.count(steps[0]).second, v.count(steps[0]).first)
        assertEquals(2, v.of(must[0])!!.tries); assertEquals(5.0, v.of(must[0])!!.best); assertEquals(2000L, v.of(must[0])!!.lastAt)
    }

    /** Abierto o cerrado, lo mismo que dicen los bloqueos de su tablet, en todo el curso. */
    private fun sameAsTablet(u: UserProfile, v: StudentLessons) {
        val locks = Locks(u)
        for (s in steps) for (i in s.items) {
            val st = v.state(s, i)
            assertEquals(locks.itemLock(i, s) != null, st == ExerciseState.CLOSED, "${i.id}: $st")
            for (p in i.options) if (st != ExerciseState.DONE) assertEquals(locks.pieceLock(i, s, p.id) != null, v.closed(s, i, p.id), p.id)
        }
    }

    @Test fun loAplazadoAbreLoMismoQueEnSuTablet() {
        for (reason in PostponeReason.entries) for (n in 1..3) {
            // Con todo lo demás hecho hasta la lección n y su primer ejercicio aplazado
            val must = steps[n].items.filter { Lessons.counts(it) }
            val p = Postponed("p", must[0].id, null, must[0].title, reason.key, at = 1200)
            val before = steps.take(n).flatMap { pass(it) }
            for (h in listOf(before, before + pass(steps[n]).filter { it.itemId != must[0].id }, steps.flatMap { pass(it) }.filter { it.itemId != must[0].id })) {
                val u = UserProfile("u", "Ana", 0, history = h, postponed = listOf(p))
                val v = StudentLessons(line(u))
                sameAsTablet(u, v)
                assertFalse(v.finished)
            }
        }
    }

    @Test fun losEscalonesSeAbrenDeUnoEnUno() {
        val (s, i) = steps.flatMap { s -> s.items.map { s to it } }.first { (_, i) -> Lessons.sequential(i) && Lessons.counts(i) }
        val before = steps.takeWhile { it.id != s.id }.flatMap { pass(it) } +
            s.items.takeWhile { it.id != i.id }.filter { Lessons.counts(it) }.flatMap { x -> x.options.take(x.required).map { rec(x.id, it.id, true) } }
        val v = StudentLessons(line(UserProfile("u", "Ana", 0, history = before + rec(i.id, i.options[0].id, true))))
        assertEquals(listOf(i.options[0].id), v.of(i)!!.passed)
        assertEquals(listOf(false, false, true), i.options.map { v.closed(s, i, it.id) })
    }

    @Test fun laPruebaDeNivelYElCursoTerminado() {
        val placed = StudentLessons(line(UserProfile("u", "Ana", 0, history = listOf(rec(steps[3].items[0].id, "x", false)), placedUnits = mapOf("esc" to 3))))
        assertEquals(ExerciseState.PLACED, placed.state(steps[2], steps[2].items.first { Lessons.counts(it) }))
        assertEquals(steps[3].id, placed.current?.id)
        val end = StudentLessons(line(UserProfile("u", "Ana", 0, history = steps.flatMap { pass(it) }, reviews = doneReviews(com.pianopro.core.curriculum.UnitCourses.course("esc")!!.units))))
        assertTrue(end.finished); assertNull(end.current)
        assertTrue(steps.all { s -> s.items.none { end.state(s, it) == ExerciseState.CLOSED } })
    }

    @Test fun unaVersionAnteriorDiceSoloPorDondeVa() {
        val v = StudentLessons(CourseLine("esc", c.title, UnitCourses.heading(steps[2]), 0.2))
        assertEquals(steps[2].id, v.current?.id)
        assertFalse(v.known); assertFalse(v.finished)
        assertEquals(ExerciseState.UNKNOWN, v.state(steps[2], steps[2].items[0]))
        // Una lección que aquí no existe (la otra tablet está más al día) no se confunde con haber terminado
        val newer = StudentLessons(CourseLine("esc", c.title, "9.9 · Nueva", 0.2, unitId = "esc-p99", items = emptyList()))
        assertNull(newer.current); assertFalse(newer.finished)
        assertEquals(ExerciseState.UNKNOWN, newer.state(steps[2], steps[2].items[0]))
        assertTrue(StudentLessons(CourseLine("curso-nuevo", "", "", 0.0)).steps.isEmpty())
    }

    @Test fun tambienLosMetodos() {
        val m = MethodsData.methods.first { it.lessons.size > 1 }
        val i = m.lessons[0].items.first { it.options.isNotEmpty() }
        val v = StudentLessons(line(UserProfile("u", "Ana", 0, history = listOf(rec(i.id, i.options[0].id, false))), m.id))
        assertEquals(m.lessons[0].id, v.current?.id)
        assertEquals(1, v.of(i)!!.tries)
        assertEquals(m.lessons[0].id, StudentLessons.stepOf(i.id)?.id)
    }

    @Test fun todosLosCursosHechosCabenEnElResumen() {
        val all = UnitCourses.all.flatMap { it.units }.flatMap { pass(it.step) } + MethodsData.allLessons.flatMap { pass(it) }
        val r = StudentReports.build(UserProfile("u", "Ana", 0, history = all), 5000, ZoneId.of("Europe/Madrid"), { emptyList() }, { emptyList() })
        // Tiene que dejar sitio a los deberes (150 000) y a las grabaciones por debajo del límite de las reglas
        assertTrue(r.encode().length < 250_000, "ocupa ${r.encode().length}")
    }
}
