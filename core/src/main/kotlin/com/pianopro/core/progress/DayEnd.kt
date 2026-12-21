package com.pianopro.core.progress

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourses

/**
 * Fin de la práctica de hoy: tras una evaluación, si con ella se ha terminado la unidad (o lección) en curso, la app lo
 * avisa y pregunta si quieres seguir avanzando. Llenar los minutos del día no basta: mientras quede algún paso o ejercicio
 * obligatorio de la unidad no se avisa.
 * [unit] = la unidad terminada con esta evaluación; [next] = lo siguiente del recorrido (null si el curso o método está terminado).
 */
data class DayEnd(
    val unit: Step,
    val next: Pair<Step, Item>?,
) {
    /** «Unidad 1.2 completada: «…».» */
    val title get() = "¡Has terminado la práctica de hoy!"
    val detail: String get() = buildString {
        append("${Lessons.label(unit).replaceFirstChar { it.uppercase() }} ${if (Lessons.article(unit) == "el") "completado" else "completada"}: «${unit.title}».")
        if (next == null) append(" ¡Y con esto has terminado todo el curso!")
    }
    /** «Unidad 1.3, ejercicio 1 · Cinco dedos en Sol». */
    val nextLabel: String? get() = next?.let { (s, i) ->
        "${Lessons.label(s).replaceFirstChar { it.uppercase() }}, ejercicio ${Lessons.exerciseNumber(s, i)} · ${i.title}"
    }

    companion object {
        /**
         * Compara el alumno antes ([before]) y después ([after]) de evaluar [itemId]. Devuelve el aviso si esta evaluación ha
         * terminado la unidad de ese ejercicio (todo lo obligatorio, con todos sus pasos).
         */
        fun check(before: UserProfile, after: UserProfile, itemId: String): DayEnd? {
            val step = CurriculumData.allSteps.firstOrNull { s -> s.items.any { it.id == itemId } } ?: return null
            if (Locks(before).complete(step) || !Locks(after).complete(step)) return null
            val course = UnitCourses.courseOfStep(step.id)
            val calc = ProgressCalculator(after)
            val next = when {
                course != null -> calc.unitCourseNext(course)
                else -> MethodsData.methods.firstOrNull { m -> m.lessons.any { it.id == step.id } }?.let { calc.methodNext(it) } ?: calc.nextItem()
            }
            return DayEnd(step, next)
        }
    }
}
