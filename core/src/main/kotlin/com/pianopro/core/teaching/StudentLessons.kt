package com.pianopro.core.teaching

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.UserProfile
import kotlinx.serialization.Serializable

/**
 * Cómo lleva el alumno un ejercicio de su curso. Solo viajan los hechos o tocados y los de la lección por la que va; [open] = lo
 * puede abrir ya; [passed] = lo superado de un ejercicio con varias piezas que aún no está hecho.
 */
@Serializable
data class ItemLine(val id: String, val done: Boolean = false, val open: Boolean = false, val tries: Int = 0,
                    val best: Double? = null, val lastAt: Long? = null, val passed: List<String> = emptyList())

enum class ExerciseState { DONE, /** Dado por superado en la prueba de nivel. */ PLACED, OPEN, CLOSED, UNKNOWN }

/**
 * Vista de profesor: las lecciones del curso de un alumno, tal como las lleva él. Las lecciones salen de esta tablet y el estado, de
 * su resumen; el avance del profesor no interviene.
 */
class StudentLessons(private val line: CourseLine) {
    /** Las lecciones del curso, en orden; vacío si esta versión de la app no lo tiene. */
    val steps: List<Step> = steps(line.id)
    private val items = line.items?.associateBy { it.id }

    /** true si su versión de la app dice cómo lleva cada ejercicio. */
    val known get() = items != null

    /** La lección por la que va; null si ha terminado el curso o aquí no existe. Antes de la 0.34.0 solo viajaba su título. */
    val current: Step? = steps.firstOrNull { it.id == line.unitId } ?: if (line.unitId == null) steps.firstOrNull { heading(it) == line.unit } else null

    /** El curso está terminado (y no es que la lección falte en esta tablet). */
    val finished get() = known && line.unitId == null

    fun of(item: Item): ItemLine? = items?.get(item.id)

    fun state(step: Step, item: Item): ExerciseState {
        if (items == null) return ExerciseState.UNKNOWN
        val l = items[item.id]
        val i = steps.indexOfFirst { it.id == step.id }
        return when {
            l?.done == true -> ExerciseState.DONE
            i in 0 until line.placed -> ExerciseState.PLACED
            l != null -> if (l.open) ExerciseState.OPEN else ExerciseState.CLOSED
            // Una lección con todo lo obligatorio hecho no se cierra aunque quede algo pendiente antes
            finished || i in 0 until line.opened || step.items.all { !Lessons.counts(it) || items[it.id]?.done == true } -> ExerciseState.OPEN
            current == null || i < 0 -> ExerciseState.UNKNOWN
            else -> ExerciseState.CLOSED
        }
    }

    /** true si el alumno todavía no puede abrir esta pieza: el ejercicio está cerrado o le falta un escalón anterior. */
    fun closed(step: Step, item: Item, pieceId: String): Boolean = when (state(step, item)) {
        ExerciseState.CLOSED -> true
        ExerciseState.OPEN -> {
            val passed = of(item)?.passed.orEmpty()
            Lessons.sequential(item) && pieceId !in passed && item.options.takeWhile { it.id != pieceId }.any { it.id !in passed }
        }
        else -> false
    }

    /** Ejercicios obligatorios hechos y cuántos hay. */
    fun count(step: Step): Pair<Int, Int> {
        val must = step.items.filter { Lessons.counts(it) }
        return must.count { state(step, it).let { s -> s == ExerciseState.DONE || s == ExerciseState.PLACED } } to must.size
    }

    companion object {
        fun steps(courseId: String): List<Step> =
            UnitCourses.course(courseId)?.units?.map { it.step } ?: MethodsData.methods.firstOrNull { it.id == courseId }?.lessons.orEmpty()

        /** «1.3 · Leer el ritmo» o «Lección 3 · …», como en el resumen. */
        fun heading(step: Step): String =
            if (UnitCourses.courseOfStep(step.id) != null) UnitCourses.heading(step) else "Lección ${step.number} · ${step.title}"

        /** La lección de un ejercicio; null si no es de ninguna de esta versión. */
        fun stepOf(itemId: String): Step? = CurriculumData.allSteps.firstOrNull { s -> s.items.any { it.id == itemId } }

        /** Lecciones abiertas: hasta la primera que no deja pasar, incluida. */
        internal fun opened(steps: List<Step>, locks: Locks): Int = steps.indexOfFirst { !locks.passable(it) }.let { if (it < 0) steps.size else it + 1 }

        /** Lo que se manda de un curso empezado: lo hecho o tocado y, enteras, la lección por la que va y la última abierta. */
        internal fun lines(user: UserProfile, steps: List<Step>, current: Step?, placed: Int, locks: Locks): List<ItemLine> {
            val history = user.history.groupBy { it.itemId }
            val last = opened(steps, locks) - 1
            return steps.flatMapIndexed { i, step -> if (i < placed) emptyList() else locks.state(step).items.mapNotNull { s ->
                val recs = history[s.item.id].orEmpty()
                if (!s.done && recs.isEmpty() && s.passedPieces.isEmpty() && step.id != current?.id && i != last) return@mapNotNull null
                ItemLine(s.item.id, s.done, !s.done && locks.itemLock(s.item, step) == null, recs.size,
                    s.bestGrades.values.maxOrNull(), recs.maxOfOrNull { it.timestamp },
                    if (s.item.kind == com.pianopro.core.curriculum.ItemKind.REPASO_UNIDAD) s.passedPieces.toList() else if (s.done || s.item.options.size < 2) emptyList() else s.item.options.map { it.id }.filter { it in s.passedPieces })
            } }
        }
    }
}
