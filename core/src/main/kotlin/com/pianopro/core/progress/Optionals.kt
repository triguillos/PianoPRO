package com.pianopro.core.progress

import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.Step

/**
 * Los ejercicios opcionales de una lección ya terminada: antes de pasar a la siguiente se pregunta si se quieren hacer y, si es que sí, se
 * recorren en orden. Solo cuentan los que se abren y se tocan en la app; las propuestas de texto («Para ir más allá») y los huecos
 * «próximamente» no llevan ejercicio dentro.
 */
class Optionals(private val user: UserProfile) {
    private val locks = Locks(user)

    /** Los opcionales de [step] sin hacer, en el orden de la lista de la lección. */
    fun pending(step: Step): List<Item> = locks.state(step).items.filter { it.item.optional && it.item.options.isNotEmpty() && !it.done }.map { it.item }

    /**
     * Lo que hay que preguntar al ir a pasar de [step] a la lección siguiente: sus opcionales sin hacer. Vacío si la lección aún no deja pasar,
     * si no le queda ninguno o si la siguiente ya está empezada (entonces ya se pasó, y no se vuelve a preguntar).
     */
    fun toOffer(step: Step): List<Item> {
        if (!locks.passable(step)) return emptyList()
        val next = LessonNav.nextLesson(step)
        // De una unidad de repaso no hay evaluaciones propias: está empezada si tiene algún día
        if (next != null && user.reviews.any { it.stepId == next.id }) return emptyList()
        if (next != null && next.items.map { it.id }.toSet().let { ids -> user.history.any { it.itemId in ids } }) return emptyList()
        return pending(step)
    }

    /** true si [item] es un opcional de una lección ya terminada: al acabarlo se sigue con los demás opcionales y no con lo obligatorio. */
    fun walking(item: Item, step: Step): Boolean = item.optional && locks.passable(step)

    /** El opcional sin hacer que sigue a [item] en la lista (null si era el último). No vuelve a los que se han dejado atrás. */
    fun after(item: Item, step: Step): Item? {
        val i = step.items.indexOfFirst { it.id == item.id }
        val later = step.items.drop(i + 1).map { it.id }.toSet()
        return pending(step).firstOrNull { it.id in later }
    }
}
