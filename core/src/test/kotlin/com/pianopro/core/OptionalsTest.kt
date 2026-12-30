package com.pianopro.core

import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.ModernCourse
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.DayEnd
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Optionals
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OptionalsTest {
    private val now = 1_800_000_000_000L
    private val u3 = ModernCourse.course.unit("pop-p13")!!.step
    private fun pass(i: Item, id: String) = EvalRecord(i.id, id, id, now, 8.0, true, 80.0, 80.0, "Ambas manos")
    private fun user(vararg l: List<EvalRecord>) = UserProfile("u", "Ana", 0, history = l.toList().flatten())
    private fun required(s: Step) = s.items.filter { Lessons.counts(it) }.flatMap { i -> i.options.map { pass(i, it.id) } }
    private val before2 = ModernCourse.course.units.takeWhile { it.step != u3 }.flatMap { required(it.step) }

    @Test fun preguntaAlTerminarLaUnidad() {
        val all = before2 + required(u3)
        val was = user(all.dropLast(1)); val after = user(all)
        assertTrue(Optionals(was).toOffer(u3).isEmpty(), "aún falta algo obligatorio")
        val opt = u3.items.filter { it.optional }
        assertTrue(opt.size >= 3)
        assertEquals(opt, Optionals(after).toOffer(u3))
        val d = DayEnd.check(was, after, ModernCourse.course, now - 1000, null) { SessionPlanner.plan(it, ModernCourse.course, now, now - 1000) }
        assertNotNull(d); assertEquals(u3, d.unit); assertEquals(opt, d.optionals)
        // Lo que ya ha hecho no se le vuelve a ofrecer
        assertEquals(opt.dropLast(1), Optionals(user(all, listOf(pass(opt.last(), opt.last().options.first().id)))).toOffer(u3))
        // Con la unidad siguiente empezada, ya se pasó: no se pregunta más
        val next = LessonNav.nextLesson(u3)!!.items.first()
        assertTrue(Optionals(user(all, listOf(pass(next, next.options.first().id)))).toOffer(u3).isEmpty())
    }

    @Test fun losRecorreEnOrden() {
        val o = Optionals(user(before2, required(u3))); val opt = u3.items.filter { it.optional }
        assertTrue(o.walking(opt.first(), u3)); assertFalse(o.walking(u3.items.first(), u3))
        assertEquals(opt, generateSequence(opt.first()) { o.after(it, u3) }.toList())
        assertNull(o.after(opt.last(), u3))
        // A media unidad manda el camino de siempre
        assertFalse(Optionals(user(before2)).walking(opt.first(), u3))
    }

    @Test fun metodosSinOpcionalesNoPreguntan() {
        val l = MethodsData.methods.first().lessons.first()
        if (l.items.none { it.optional }) assertTrue(Optionals(user(required(l))).toOffer(l).isEmpty())
    }

    /** Las unidades no llevan propuestas de solo texto y todas acaban con un opcional que se practica en la app, distinto de lo obligatorio. */
    @Test fun todoSePuedePracticar() {
        for (c in UnitCourses.all) for (u in c.units) {
            if (!u.isStudy) { assertTrue(u.step.items.none { it.optional }, u.id); continue }
            assertNull(u.lesson.after, u.id)
            assertTrue(u.step.items.all { it.options.isNotEmpty() }, u.id)
            val last = u.step.items.last()
            assertTrue(last.optional && last.kind != ItemKind.TU_CANCION && last.kind != ItemKind.PRIMERA_VISTA, "${u.id}: ${last.title}")
            assertTrue(last.options.size == 1 && last.options.single().id.contains("mas"), "${u.id}: ${last.options.map { it.id }}")
            fun what(i: Item) = (i.options.first().source as? PieceSource.Tecnica)?.spec?.copy(tempo = 0.0)
            assertTrue(what(last) == null || u.step.items.dropLast(1).none { what(it) == what(last) }, u.id)
        }
        val pieces = UnitCourses.allSteps.flatMap { it.items }.flatMap { it.options }.filter { "-mas-" in it.id || it.id.endsWith("-mas") }
        assertEquals(pieces.size, pieces.map { it.id }.distinct().size)
    }
}
