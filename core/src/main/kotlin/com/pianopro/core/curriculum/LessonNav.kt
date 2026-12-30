package com.pianopro.core.curriculum

/**
 * «Al siguiente»: qué viene después de una pieza o ejercicio dentro de su lección (unidad, lección de un método o trimestre).
 * Siempre hay respuesta para cualquier elemento de una lección, esté superado o no:
 *  1. la siguiente pieza del mismo elemento si hay que tocarlas todas en orden (p. ej. una canción al 60, 80 y 100 %);
 *  2. si no, el siguiente elemento obligatorio de la lección (el mismo camino que la sesión de hoy);
 *  3. si era el último, la lección siguiente del mismo curso o método;
 *  4. y si no hay más, volver a la lección.
 */
object LessonNav {
    sealed class Next {
        abstract val label: String
        /** Otra pieza del mismo elemento. */
        data class PieceInItem(val piece: Piece, val item: Item) : Next() { override val label get() = "Al siguiente: ${piece.title}" }
        /** El siguiente elemento de la lección. */
        data class NextItem(val item: Item) : Next() { override val label get() = if (item.kind == ItemKind.PRIMERA_VISTA) "Al siguiente: lectura a primera vista (opcional)" else "Al siguiente: ${item.title}" }
        /** La lección (unidad, trimestre) siguiente. */
        data class NextLesson(val step: Step, val isUnit: Boolean) : Next() {
            override val label get() = (if (isUnit) "Siguiente unidad: " else "Siguiente lección: ") + step.title
        }
        /** No hay nada después: volver a la lección. */
        data class BackToLesson(val step: Step, val isUnit: Boolean) : Next() {
            override val label get() = if (isUnit) "Volver a la unidad" else "Volver a la lección"
        }
    }

    /** Lección (unidad, lección de método o trimestre) a la que pertenece un elemento. */
    fun stepOfItem(itemId: String): Step? = CurriculumData.allSteps.firstOrNull { s -> s.items.any { it.id == itemId } }

    /** true si la lección es una unidad de un curso por unidades (Piano moderno, Escuela). */
    fun isUnit(step: Step) = UnitCourses.courseOfStep(step.id) != null

    /** Un elemento que se puede abrir (los huecos «próximamente» sin piezas no). */
    private fun playable(item: Item) = item.options.isNotEmpty() || item.kind == ItemKind.REPASO || item.kind == ItemKind.REPASO_UNIDAD

    /** Lección siguiente dentro del mismo curso o método (null si es la última). */
    fun nextLesson(step: Step): Step? {
        UnitCourses.courseOfStep(step.id)?.let { c ->
            val i = c.units.indexOfFirst { it.id == step.id }
            return c.units.drop(i + 1).firstOrNull { u -> u.step.items.any(::playable) }?.step
        }
        MethodsData.methods.firstOrNull { m -> m.lessons.any { it.id == step.id } }?.let { m ->
            val i = m.lessons.indexOfFirst { it.id == step.id }
            return m.lessons.drop(i + 1).firstOrNull { l -> l.items.any(::playable) }
        }
        val program = CurriculumData.courses.filter { it.available }.flatMap { it.steps }
        val i = program.indexOfFirst { it.id == step.id }
        if (i < 0) return null
        return program.drop(i + 1).firstOrNull { s -> s.items.any(::playable) }
    }

    /** Lo que sigue a la pieza [pieceId] del elemento [itemId] (null si el elemento no es de ninguna lección). */
    fun next(itemId: String, pieceId: String): Next? {
        val step = stepOfItem(itemId) ?: return null
        val unit = isUnit(step)
        val item = step.items.first { it.id == itemId }
        // 1. Piezas en orden dentro del elemento (todas obligatorias: escalones de tempo, series)
        if (item.options.size > 1 && item.required >= item.options.size) {
            val i = item.options.indexOfFirst { it.id == pieceId }
            if (i >= 0 && i < item.options.lastIndex) return Next.PieceInItem(item.options[i + 1], item)
        }
        // 2. Siguiente elemento obligatorio de la lección (los opcionales se abren desde la lista de la lección, no en el
        // camino, salvo la lectura a primera vista: es corta y se propone, pero no cierra nada)
        val idx = step.items.indexOf(item)
        step.items.drop(idx + 1).firstOrNull { playable(it) && (!it.optional || it.kind == ItemKind.PRIMERA_VISTA) }?.let { return Next.NextItem(it) }
        // 3. Siguiente lección; 4. volver a la lección
        nextLesson(step)?.let { return Next.NextLesson(it, isUnit(it)) }
        return Next.BackToLesson(step, unit)
    }
}
