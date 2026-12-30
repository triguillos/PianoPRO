package com.pianopro.core.progress

import com.pianopro.core.curriculum.stageTitle

/** Una línea de la tarjeta «Sesión de hoy» de Inicio: una tarea, o los pasos (60, 80 y 100 %) de una misma canción juntos. */
data class TodayRow(val title: String, val minutes: Int, val state: State) {
    enum class State { AHORA, DESPUES, HECHA, REPOSA, NO_SALIO }
}

/**
 * Lo que enseña Inicio de la sesión de hoy, para que haya un solo botón de estudiar: qué toca, cuánto queda y qué dice el botón.
 * [review] y [fresh] son las líneas del repaso y de lo nuevo; [now] = lo que abre el botón (null = sesión terminada).
 * [skipTo] = lo primero de lo nuevo, si toca un repaso y el alumno prefiere dejarlo para el final.
 */
data class HomeToday(
    val review: List<TodayRow>,
    val fresh: List<TodayRow>,
    val now: SessionTask?,
    val skipTo: SessionTask?,
    /** true si hoy ya ha hecho algo de la lista o la ha dejado a medias. */
    val begun: Boolean,
    val minutes: Int,
    val minutesLeft: Int,
) {
    /** El repaso va detrás cuando se ha empezado por lo nuevo y aún falta por hacer. */
    val reviewLast get() = now != null && !now.must && review.any { it.state == TodayRow.State.DESPUES }

    /** Título del repaso, el mismo en Inicio y en «Sesión de hoy». */
    val reviewTitle get() = if (reviewLast) "Repaso corto, para el final" else "Primero, un repaso corto"

    val button get() = when {
        now == null -> "Seguir avanzando"
        !begun -> "Empezar"
        now.kind == SessionKind.CLASE -> "Seguir con la clase"
        else -> "Seguir con ${stageTitle(now.title)}"
    }

    companion object {
        /** [at] = ejercicio que el alumno tenía abierto hoy la última vez (null si ninguno). */
        fun of(tasks: List<SessionTask>, at: String? = null): HomeToday {
            val now = SessionPlanner.current(tasks, at)
            val steps = tasks.filter { !it.extra || it.must }
            val path = tasks.filter { !it.extra }
            return HomeToday(rows(tasks.filter { it.must }, now), rows(path, now), now,
                skipTo = if (now?.must == true) path.firstOrNull { !it.done && !it.resting } else null,
                begun = steps.any { it.done || it.resting } || now != null && now.itemId != null && now.itemId == at,
                minutes = SessionPlanner.minutes(tasks),
                minutesLeft = steps.filter { !it.done && !it.resting }.sumOf { it.minutes })
        }

        private fun rows(tasks: List<SessionTask>, now: SessionTask?): List<TodayRow> {
            val groups = mutableListOf<MutableList<SessionTask>>()
            for (t in tasks) {
                val last = groups.lastOrNull()
                if (last != null && t.itemId != null && !t.once && last[0].itemId == t.itemId) last += t else groups += mutableListOf(t)
            }
            return groups.map { g ->
                val left = g.filter { !it.done && !it.resting }
                TodayRow(stageTitle(g[0].title), (left.ifEmpty { g }).sumOf { it.minutes }, when {
                    now != null && now in g -> TodayRow.State.AHORA
                    left.isNotEmpty() -> TodayRow.State.DESPUES
                    g.any { it.failed } -> TodayRow.State.NO_SALIO
                    g.any { it.resting } -> TodayRow.State.REPOSA
                    else -> TodayRow.State.HECHA
                })
            }
        }
    }
}
