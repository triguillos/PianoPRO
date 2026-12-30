package com.pianopro.core.progress

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourses

/** Por qué algo está bloqueado: [reason] dice qué falta; [step]/[item] señalan lo que hay que superar antes. */
data class Lock(val reason: String, val step: Step, val item: Item? = null)

/** Orden y nombres de las lecciones (unidades de un curso, lecciones de un método o trimestres del programa). */
object Lessons {
    /** Las lecciones del mismo curso o método que [step], en orden. */
    fun sequence(step: Step): List<Step> {
        UnitCourses.courseOfStep(step.id)?.let { c -> return c.units.map { it.step } }
        MethodsData.methods.firstOrNull { m -> m.lessons.any { it.id == step.id } }?.let { return it.lessons }
        return CurriculumData.courses.flatMap { it.steps }
    }

    /** «unidad 1.1» (cursos por unidades, como en el resto de la app), «lección 3» (métodos) o «trimestre 2» (programa). */
    fun label(step: Step): String = when {
        UnitCourses.courseOfStep(step.id) != null -> UnitCourses.displayNumber(step)?.let { "unidad $it" } ?: if (UnitCourses.isReview(step)) "repaso" else "examen"
        MethodsData.methodOrNull(step.courseId) != null -> "lección ${step.number}"
        else -> "trimestre ${step.number}"
    }

    /** «la» (unidad, lección) o «el» (trimestre, repaso, examen). */
    fun article(step: Step) = if (label(step).let { it.startsWith("trimestre") || it == "examen" || it == "repaso" }) "el" else "la"

    /** Número del ejercicio dentro de su lección (1, 2, 3…), el mismo que se ve en la lista de la lección. */
    fun exerciseNumber(step: Step, item: Item): Int = step.items.indexOfFirst { it.id == item.id } + 1

    /** true si las piezas del elemento se tocan todas y en orden (canción por escalones al 60, 80 y 100 %, series). */
    fun sequential(item: Item) = item.options.size > 1 && item.required >= item.options.size

    /** true si el elemento hay que superarlo para seguir: no es opcional y se puede tocar (los huecos «próximamente» no cuentan). */
    fun counts(item: Item) = !item.optional && (item.options.isNotEmpty() || item.kind == ItemKind.REPASO || item.kind == ItemKind.REPASO_UNIDAD)
}

/**
 * Bloqueos del recorrido: en todos los cursos y métodos hay que superar cada ejercicio para pasar al siguiente
 * y terminar cada lección para pasar a la siguiente. Los ejercicios opcionales no bloquean nada (y se pueden tocar
 * en cuanto su lección está abierta). Lo ya superado siempre se puede volver a abrir.
 * Un ejercicio aplazado (ver Postpone.kt) deja abrir los demás de su lección; si se aplazó porque no sale, la lección siguiente
 * sigue cerrada hasta superarlo.
 * Una obra con un tramo reposando también deja abrir el ejercicio siguiente, solo ese día ([day]); la lección no se pasa sin superarla.
 */
class Locks(private val user: UserProfile, private val day: Long = java.time.LocalDate.now().toEpochDay()) {
    private val calc = ProgressCalculator(user)
    private val states = HashMap<String, StepState>()
    private val passedAnywhere: Set<String> by lazy { user.passedPieceIds() }

    fun state(step: Step): StepState = states.getOrPut(step.id) { calc.stepState(step) }

    /** true si todo lo obligatorio de la lección está superado. */
    fun complete(step: Step): Boolean = state(step).items.all { !Lessons.counts(it.item) || it.done }

    /** El aplazamiento de un ejercicio que sigue sin superar (null = superado o sin aplazar). */
    fun waiting(s: ItemState): Postponed? = calc.waiting(s)

    /** true si hoy se ha aprendido un tramo de esta obra, que aún no está superada: lo que toca es dejarla reposar. */
    fun resting(s: ItemState): Boolean = !s.done && user.resting[s.item.id] == day

    /** El ejercicio que abre hoy [itemId] mientras reposa; null si no abre ninguno. */
    fun openedByResting(itemId: String): Item? {
        val step = stepOfItem(itemId) ?: return null
        val i = step.items.indexOfFirst { it.id == itemId }
        if (!resting(state(step).items[i])) return null
        return state(step).items.drop(i + 1).firstOrNull { Lessons.counts(it.item) && !it.done && waiting(it) == null }?.item?.takeIf { itemLock(it, step) == null }
    }

    /** true si la lección deja pasar a la siguiente: lo obligatorio, superado o aplazado por un motivo que no cierra el paso. */
    fun passable(step: Step): Boolean = firstMissing(step) == null

    /** Ejercicios de la lección aplazados y sin superar. */
    fun waitingIn(step: Step): List<ItemState> = state(step).items.filter { Lessons.counts(it.item) && waiting(it) != null }

    /** Lo primero que falta para pasar de lección: lo obligatorio sin superar ni aplazar y, si no, lo aplazado porque no sale (null si deja pasar). */
    fun firstMissing(step: Step): ItemState? {
        val left = state(step).items.filter { Lessons.counts(it.item) && !it.done }
        return left.firstOrNull { waiting(it) == null } ?: left.firstOrNull { waiting(it)!!.blocksLesson }
    }

    private fun missingText(step: Step): String {
        val m = firstMissing(step) ?: return ""
        if (m.item.kind == ItemKind.REPASO_UNIDAD) return m.missing.let { if (it == 1) ": te falta un día" else ": te faltan $it días" }
        if (waiting(m) != null) return ": tienes pendiente el ejercicio ${Lessons.exerciseNumber(step, m.item)}, «${m.item.title}», que aplazaste"
        return ": te falta el ejercicio ${Lessons.exerciseNumber(step, m.item)}, «${m.item.title}»"
    }

    /** Bloqueo de una lección: está cerrada si alguna lección anterior del mismo curso o método no deja pasar. */
    fun lessonLock(step: Step): Lock? {
        if (complete(step)) return null
        val seq = Lessons.sequence(step)
        val i = seq.indexOfFirst { it.id == step.id }
        if (i <= 0) return null
        val prev = seq.take(i).firstOrNull { !passable(it) } ?: return null
        return Lock("Antes termina ${Lessons.article(prev)} ${Lessons.label(prev)}, «${prev.title}»${missingText(prev)}.", prev, firstMissing(prev)?.item)
    }

    /** Bloqueo de un ejercicio: su lección cerrada o un ejercicio obligatorio anterior sin superar ni aplazar. */
    fun itemLock(item: Item, step: Step): Lock? {
        val st = state(step).items.firstOrNull { it.item.id == item.id } ?: return null
        if (st.done || waiting(st) != null) return null
        lessonLock(step)?.let { return it }
        if (!Lessons.counts(item)) return null
        val idx = step.items.indexOfFirst { it.id == item.id }
        val before = state(step).items.take(idx).firstOrNull { Lessons.counts(it.item) && !it.done && waiting(it) == null && !resting(it) } ?: return null
        return Lock("Antes supera el ejercicio ${Lessons.exerciseNumber(step, before.item)}, «${before.item.title}».", step, before.item)
    }

    /** Bloqueo de una pieza de un ejercicio: el del ejercicio y, en las piezas por escalones, el escalón anterior sin superar. */
    fun pieceLock(item: Item, step: Step, pieceId: String): Lock? {
        if (pieceId in passedAnywhere) return null
        itemLock(item, step)?.let { return it }
        // Una unidad que la prueba de nivel dio por superada se puede tocar entera, sin pasar por los escalones
        if (Lessons.sequential(item) && state(step).items.firstOrNull { it.item.id == item.id }?.convalidated != true) {
            val passed = state(step).items.firstOrNull { it.item.id == item.id }?.passedPieces.orEmpty()
            val i = item.options.indexOfFirst { it.id == pieceId }
            val prev = item.options.take(maxOf(0, i)).firstOrNull { it.id !in passed }
            if (prev != null) return Lock("Antes supera «${prev.title}».", step, item)
        }
        return null
    }

    // ---- por ids (lo que llega en las pantallas); null si no es de ninguna lección (modo diversión, ejercicios del profesor…)
    private fun stepOfItem(itemId: String): Step? = CurriculumData.allSteps.firstOrNull { s -> s.items.any { it.id == itemId } }

    fun lessonLock(stepId: String): Lock? = CurriculumData.allSteps.firstOrNull { it.id == stepId }?.let { lessonLock(it) }

    fun itemLock(itemId: String): Lock? {
        val step = stepOfItem(itemId) ?: return null
        return itemLock(step.items.first { it.id == itemId }, step)
    }

    fun pieceLock(itemId: String, pieceId: String): Lock? {
        val step = stepOfItem(itemId) ?: return null
        return pieceLock(step.items.first { it.id == itemId }, step, pieceId)
    }
}
