package com.pianopro.core.tutor

/** Busca sitios dentro de una lección del tutor. */
object LessonPlace {
    /** [bars] = los compases en los que se aprende: otros si los pedidos son una repetición de ellos. */
    data class Place(val step: TutorStep, val bars: IntRange, val repeated: Boolean)

    /** El paso que enseña los compases [bars] de la obra, o null si ninguno los trata. */
    fun of(lesson: Lesson, bars: IntRange): Place? {
        val here = best(lesson, bars)
        if (here != null && overlap(here, bars) == bars.count()) return Place(here, bars, false)
        // En una frase que se repite solo hay pasos para lo que cambia: el resto se aprende donde salió la primera vez
        lesson.repeats.firstOrNull { bars.first >= it.bars.first && bars.last <= it.bars.last }?.let { r ->
            val first = r.model + bars.first - r.bars.first
            val moved = first..(first + bars.last - bars.first)
            best(lesson, moved)?.takeIf { overlap(it, moved) == moved.count() }?.let { return Place(it, moved, true) }
        }
        return here?.let { Place(it, bars, false) }
    }

    /** El que más compases cubre; si empatan, el que menos se sale de ellos, y si no, el primero. */
    private fun best(lesson: Lesson, bars: IntRange): TutorStep? = lesson.steps.filter { overlap(it, bars) > 0 }
        .minWithOrNull(compareBy({ -overlap(it, bars) }, { it.toOrFrom - it.fromBar!! }))

    private val TutorStep.toOrFrom get() = toBar ?: fromBar!!
    private fun overlap(s: TutorStep, bars: IntRange): Int {
        val f = s.fromBar ?: return 0
        return maxOf(0, minOf(s.toOrFrom, bars.last) - maxOf(f, bars.first) + 1)
    }

    /**
     * El mismo sitio en la lección rehecha (al cambiar un dedo pueden aparecer o desaparecer pasos): el paso igual, el mismo
     * con otros compases, el que enseñe esos compases o, si no queda nada parecido, el que ocupe su lugar.
     */
    fun same(old: Lesson, new: Lesson, stepId: String): String? {
        val i = old.steps.indexOfFirst { it.id == stepId }
        val s = old.steps.getOrNull(i) ?: return new.steps.firstOrNull { it.id == stepId }?.id
        fun alike(x: TutorStep) = x.title == s.title && x.fromBar == s.fromBar
        return (new.steps.firstOrNull { it.id == s.id && alike(it) } ?: new.steps.firstOrNull(::alike) ?: new.steps.firstOrNull { it.id == s.id }
            ?: s.fromBar?.let { f -> of(new, f..(s.toBar ?: f))?.step } ?: new.steps.getOrNull(minOf(i, new.steps.lastIndex)))?.id
    }
}
