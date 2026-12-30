package com.pianopro.core.progress

import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.StudyUnit
import com.pianopro.core.curriculum.UnitCourse
import kotlinx.serialization.Serializable

/** Una prueba de nivel: cuándo empezó y qué piezas ha dicho el alumno que no le salen. */
@Serializable
data class PlacementTest(val startedAt: Long, val skipped: List<String> = emptyList())

/**
 * Prueba de nivel de un curso por unidades. Busca la última unidad que el alumno ya domina tocando pocas obras: empieza por una
 * del primer tercio y va saltando adelante o atrás por mitades (unas 4 a 6 obras en un curso de 26 unidades).
 * Para dar una obra por buena basta un 7 al 80 % del tempo con las dos manos: se toca casi sin preparar, así que no se piden
 * los demás requisitos de «superada». Hay [TRIES] intentos por obra. Los exámenes nunca se saltan salvo que se domine algo posterior.
 */
object Placement {
    const val TRIES = 2
    const val MIN_GRADE = 7.0
    const val MIN_TEMPO = 0.8

    sealed class State {
        /** Hay que tocar [piece], de la unidad [unit]; [tried] intentos gastados y [asked] obras ya respondidas. */
        data class Ask(val unit: StudyUnit, val piece: Piece, val tried: Int, val asked: Int) : State()
        /** Terminada: las [units] primeras unidades del curso quedan superadas ([next] = por dónde empezar). */
        data class Done(val units: Int, val next: StudyUnit?) : State()
    }

    private val NO = setOf(ItemKind.TU_CANCION, ItemKind.OIDO, ItemKind.PRIMERA_VISTA, ItemKind.EXAMEN, ItemKind.REPASO_UNIDAD)

    /** La obra que representa a una unidad: la última canción u obra obligatoria, a tempo (o el último ejercicio si no hay). */
    fun pieceOf(u: StudyUnit): Piece? {
        val items = u.step.items.filter { Lessons.counts(it) && it.kind !in NO && it.options.isNotEmpty() }
        val works = items.filter { it.kind != ItemKind.TECNICA && it.kind != ItemKind.ACORDES && it.kind != ItemKind.LECTURA }
        val it = works.lastOrNull() ?: items.lastOrNull() ?: return null
        return if (Lessons.sequential(it)) it.options.last() else it.options.first()
    }

    fun passes(r: EvalRecord) = r.nota >= MIN_GRADE && r.tempoTocado >= MIN_TEMPO * r.tempoObjetivo - 1e-6 &&
        r.manos != com.pianopro.core.model.HandSelection.LEFT.etiqueta && r.manos != com.pianopro.core.model.HandSelection.RIGHT.etiqueta

    /** El curso cuya prueba de nivel está pidiendo ahora mismo la pieza [pieceId] (null si ninguna). */
    fun courseAsking(user: UserProfile, pieceId: String): String? = user.placement.entries.firstOrNull { (id, test) ->
        com.pianopro.core.curriculum.UnitCourses.course(id)?.let { (state(user, it, test) as? State.Ask)?.piece?.id } == pieceId }?.key

    fun state(user: UserProfile, course: UnitCourse, test: PlacementTest): State {
        val units = course.units.filter { it.isStudy && pieceOf(it) != null }
        var lo = 0; var hi = units.size; var asked = 0
        while (lo < hi) {
            val mid = if (asked == 0) hi / 3 else (lo + hi) / 2
            val p = pieceOf(units[mid])!!
            val recs = user.history.filter { it.pieceId == p.id && it.timestamp >= test.startedAt }
            when {
                recs.any(::passes) -> lo = mid + 1
                p.id in test.skipped || recs.size >= TRIES -> hi = mid
                else -> return State.Ask(units[mid], p, recs.size, asked)
            }
            asked++
        }
        val n = if (lo == 0) 0 else course.units.indexOf(units[lo - 1]) + 1
        return State.Done(n, course.units.getOrNull(n))
    }
}
