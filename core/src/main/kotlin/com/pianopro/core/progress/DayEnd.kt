package com.pianopro.core.progress

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourses

/**
 * Fin de la práctica de hoy: tras una evaluación, si con ella se ha terminado la unidad (o lección) en curso o todo el
 * camino de la «Sesión de hoy», la app lo avisa y pregunta si quieres seguir avanzando.
 * [unit] = la unidad terminada con esta evaluación (null si solo se ha acabado la sesión); [next] = lo siguiente del
 * recorrido (null si el curso o método está terminado).
 */
data class DayEnd(
    val unit: Step?,
    val sessionDone: Boolean,
    val next: Pair<Step, Item>?,
) {
    /** «Unidad 1.2 completada.», «Has hecho todo lo de la sesión de hoy.»… */
    val title get() = "¡Has terminado la práctica de hoy!"
    val detail: String get() = buildString {
        if (unit != null) append("${Lessons.label(unit).replaceFirstChar { it.uppercase() }} ${if (Lessons.article(unit) == "el") "completado" else "completada"}: «${unit.title}».")
        else append("Has hecho todo lo de la sesión de hoy.")
        if (next == null) append(" ¡Y con esto has terminado todo el curso!")
    }
    /** «Unidad 1.3, ejercicio 1 · Cinco dedos en Sol». */
    val nextLabel: String? get() = next?.let { (s, i) ->
        "${Lessons.label(s).replaceFirstChar { it.uppercase() }}, ejercicio ${Lessons.exerciseNumber(s, i)} · ${i.title}"
    }

    companion object {
        /**
         * Compara el alumno antes ([before]) y después ([after]) de evaluar [itemId]. Devuelve el aviso si esta evaluación ha
         * terminado la unidad de ese ejercicio o, en los cursos por unidades, el último paso de la sesión de hoy.
         */
        fun check(before: UserProfile, after: UserProfile, itemId: String, now: Long, startOfDay: Long, classSeen: Set<String> = emptySet()): DayEnd? {
            val step = CurriculumData.allSteps.firstOrNull { s -> s.items.any { it.id == itemId } } ?: return null
            val unitDone = !Locks(before).complete(step) && Locks(after).complete(step)
            val course = UnitCourses.courseOfStep(step.id)
            val sessionDone = course != null && run {
                val b = SessionPlanner.plan(before, course, now, startOfDay, classSeen)
                val a = SessionPlanner.plan(after, course, now, startOfDay, classSeen)
                SessionPlanner.current(b) != null && SessionPlanner.current(a) == null && a.any { !it.extra }
            }
            if (!unitDone && !sessionDone) return null
            val calc = ProgressCalculator(after)
            val next = when {
                course != null -> calc.unitCourseNext(course)
                else -> MethodsData.methods.firstOrNull { m -> m.lessons.any { it.id == step.id } }?.let { calc.methodNext(it) } ?: calc.nextItem()
            }
            return DayEnd(if (unitDone) step else null, sessionDone, next)
        }
    }
}
