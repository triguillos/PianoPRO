package com.pianopro.core

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.UnitCourses
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LessonNavTest {
    /** Toda pieza de toda lección (cursos, métodos y programa) tiene «Al siguiente». */
    @Test fun everyPieceHasNext() {
        var n = 0
        for (s in CurriculumData.allSteps) for (item in s.items) for (p in item.options) {
            assertNotNull(LessonNav.next(item.id, p.id), "${item.id} / ${p.id}")
            n++
        }
        assertTrue(n > 100, "piezas revisadas: $n")
    }

    /** Siguiendo «Al siguiente» desde el principio, cada curso por unidades se recorre entero y termina volviendo a la unidad. */
    @Test fun unitCoursesWalkToTheEnd() {
        for (c in UnitCourses.all) {
            val first = c.units.first { u -> u.step.items.any { it.options.isNotEmpty() } }
            var item = first.step.items.first { it.options.isNotEmpty() }
            var piece = item.options.first()
            val seen = HashSet<String>()
            val stepsSeen = HashSet<String>()
            while (true) {
                assertTrue(seen.add(item.id + "/" + piece.id), "ciclo en ${c.id} en ${item.id}")
                LessonNav.stepOfItem(item.id)?.let { stepsSeen += it.id }
                when (val nx = LessonNav.next(item.id, piece.id)!!) {
                    is LessonNav.Next.PieceInItem -> piece = nx.piece
                    is LessonNav.Next.NextItem -> { item = nx.item; piece = item.options.firstOrNull() ?: break }
                    is LessonNav.Next.NextLesson -> {
                        assertTrue(nx.isUnit)
                        // Un repaso no tiene piezas propias: lo siguiente es la lección que va detrás
                        var step = nx.step
                        while (UnitCourses.isReview(step)) { stepsSeen += step.id; assertTrue(LessonNav.next(step.items.single().id, "") != null); step = LessonNav.nextLesson(step) ?: break }
                        item = step.items.firstOrNull { it.options.isNotEmpty() } ?: break; piece = item.options.first()
                    }
                    is LessonNav.Next.BackToLesson -> break
                }
            }
            val playableUnits = c.units.count { u -> u.isReview || u.step.items.any { it.options.isNotEmpty() } }
            assertEquals(playableUnits, stepsSeen.size, "unidades recorridas en ${c.id}")
        }
    }

    /** Una canción por escalones (60, 80 y 100 %) pasa de un escalón al siguiente. */
    @Test fun stagedSongGoesToNextStage() {
        val item = UnitCourses.allSteps.flatMap { it.items }.first { it.options.size == 3 && it.options[0].id.endsWith("-t60") }
        val nx = LessonNav.next(item.id, item.options[0].id)
        assertTrue(nx is LessonNav.Next.PieceInItem && nx.piece.id == item.options[1].id, "$nx")
    }

    /** La última lección de un método vuelve a la lección. */
    @Test fun lastMethodLessonGoesBack() {
        val m = MethodsData.methods.first()
        val last = m.lessons.last { l -> l.items.any { it.options.isNotEmpty() } }
        val item = last.items.last { it.options.isNotEmpty() }
        val nx = LessonNav.next(item.id, item.options.last().id)
        assertTrue(nx is LessonNav.Next.BackToLesson, "$nx")
    }
}
