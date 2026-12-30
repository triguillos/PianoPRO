package com.pianopro.core.progress

import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.curriculum.isSlowStage

/**
 * Cómo está de asentada una obra superada. [level] = días en que ha vuelto a salir cuando tocaba; nunca baja. [due] = día en que toca volver
 * a tocarla (0 = hoy, -1 = ayer…); [rough] = cuántas veces seguidas, las últimas, ha costado (0 = la última salió).
 */
data class Settled(val piece: Piece, val item: Item, val unitId: String, val level: Int, val due: Int, val rough: Int) {
    /** Ha salido tres días distintos después de aprenderla. */
    val settled get() = level >= Retention.SETTLED

    /** Se resiste: lleva varios días costando. Se propone más despacio, si la obra tiene ese escalón, y se deja descansar más. */
    val struggling get() = rough >= Retention.STRUGGLING

    /** Lo que se toca al repasarla: la obra o, si se resiste, su escalón del 80 %. */
    val play: Piece get() = if (struggling) Retention.slower(item, piece) ?: piece else piece
}

/**
 * Maduración: que una obra salga el día que se aprende no quiere decir que se sepa. Vuelve al día siguiente, a los 3 días y a la semana; con
 * tres días buenos está asentada y después solo se toca de tarde en tarde. No es un examen: tocarla ya cuenta como hecho, vale el mejor
 * intento del día y un día malo no quita nada de lo ganado, solo hace que vuelva en unos días. Lo aprendido va y viene al principio.
 *
 * El espaciado sale de los estudios de reaprendizaje sucesivo (Rawson y Dunlosky); están hechos con memoria verbal, no con piano, y por eso
 * es una elección razonable, no un dato.
 */
object Retention {
    /** Días hasta la siguiente vez según los días buenos que lleva. */
    private val INTERVALS = intArrayOf(1, 3, 7, 21, 60)
    const val SETTLED = 3
    /** Desde cuántas veces seguidas costando se considera que una obra se resiste. */
    const val STRUGGLING = 2
    /** Días de descanso tras un día en que ha costado: cada vez más, para que no salga a diario. */
    private val RESTS = intArrayOf(2, 3, 5)
    private const val DAY = 24L * 3600 * 1000

    /** Obras: lo demás (técnica, lecturas, oído) tiene su propia rutina. */
    internal val WORKS = setOf(ItemKind.CANCION, ItemKind.METODO, ItemKind.ESTUDIO, ItemKind.BARROCA, ItemKind.CLASICA,
        ItemKind.ROMANTICA, ItemKind.MODERNA, ItemKind.ESPANOLA, ItemKind.EXAMEN)

    /** Basta con que siga saliendo: superada, o un 7 sin quedarse muy corto de tempo (un desliz suelto no es haberla olvidado). */
    fun holds(r: EvalRecord) = r.superado || r.nota >= 7.0 && r.tempoTocado >= 0.8 * r.tempoObjetivo

    /** Cómo va hoy una pieza que ya se había superado otro día. */
    enum class Today {
        /** No es un repaso: nunca se había superado antes de hoy. */
        NEW,
        /** Hoy aún no se ha tocado. */
        PENDING,
        /** Ha salido, en el intento que sea. */
        HELD,
        /** Tocada, y hoy ha costado. */
        ROUGH,
    }

    /** [history] = las evaluaciones de esa pieza. Vale el mejor intento del día, como en [of]. */
    fun today(history: List<EvalRecord>, startOfDay: Long): Today {
        if (history.none { it.superado && it.timestamp < startOfDay }) return Today.NEW
        val now = history.filter { it.timestamp >= startOfDay }
        return when {
            now.isEmpty() -> Today.PENDING
            now.any(::holds) -> Today.HELD
            else -> Today.ROUGH
        }
    }

    /** true si la app vuelve a pedir esta pieza en la sesión de otro día (las obras de los cursos por unidades). */
    fun comesBack(itemId: String, pieceId: String): Boolean =
        !isSlowStage(pieceId) && UnitCourses.courseOfItem(itemId)?.units?.any { u -> u.step.items.any { it.id == itemId && it.kind in WORKS } } == true

    /** El escalón del 80 % de esa obra en su ejercicio; null si no va por escalones. */
    fun slower(item: Item, piece: Piece): Piece? = item.options.firstOrNull { it.id == piece.id + SLOWER }
    private const val SLOWER = "-t80"

    /** La misma obra a otro tempo (en su unidad y en el examen) es una sola. */
    internal fun work(p: Piece): Any = (p.source as? PieceSource.Pop)?.let { PieceSource.Pop(it.spec.copy(tempo = 0.0)) } ?: p.source

    /** Estado de cada obra ya superada del curso. [startOfDay] = las 00:00 de hoy en la hora del alumno. */
    fun of(user: UserProfile, course: UnitCourse, startOfDay: Long): List<Settled> {
        fun day(t: Long) = Math.floorDiv(t - startOfDay, DAY).toInt()
        val places = LinkedHashMap<String, Triple<Piece, Item, String>>()
        for (c in upTo(course)) for (u in c.units) for (i in u.step.items) if (i.kind in WORKS) for (p in i.options)
            if (!isSlowStage(p.id)) places.putIfAbsent(p.id, Triple(p, i, u.id))
        val slow = user.history.filter { it.pieceId.endsWith(SLOWER) }.groupBy { it.pieceId.removeSuffix(SLOWER) }
        return user.history.filter { it.pieceId in places }.groupBy { work(places.getValue(it.pieceId).first) }.mapNotNull { (_, all) ->
            val recs = all.sortedBy { it.timestamp }
            val from = recs.indexOfFirst { it.superado }
            if (from < 0) return@mapNotNull null
            // Con qué versión se comprueba: la última superada
            val (piece, item, unit) = places.getValue(recs.last { it.superado }.pieceId)
            val since = recs[from].timestamp
            val full = recs.drop(from).groupBy { day(it.timestamp) }
            val slower = recs.map { it.pieceId }.distinct().flatMap { slow[it].orEmpty() }.filter { it.timestamp > since }.groupBy { day(it.timestamp) }
            val first = day(since)
            var level = 0; var rough = 0; var due = first + INTERVALS[0]
            for (d in (full.keys + slower.keys).toSortedSet()) {
                if (d == first) continue
                val rs = full[d]
                if (rs == null) {
                    // Solo más despacio: cuenta si es lo que se le había propuesto. Si sale, la próxima vez vuelve a su tempo
                    if (rough < STRUGGLING) continue
                    if (slower.getValue(d).any(::holds)) { rough = 0; due = d + RESTS[0]; continue }
                } else if (rs.any(::holds)) {
                    rough = 0
                    // Volver a tocarla antes de tiempo no adelanta la cuenta
                    if (d >= due) { level++; due = d + INTERVALS[minOf(level, INTERVALS.lastIndex)] }
                    continue
                }
                rough++
                val back = d + RESTS[minOf(rough - 1, RESTS.lastIndex)]
                // Un mal día antes de tiempo no la retrasa
                due = if (d < due) minOf(due, back) else back
            }
            Settled(piece, item, unit, level, due, rough)
        }
    }

    /**
     * Las que toca tocar hoy: primero las recién aprendidas y las que costaron, que son las que antes se olvidan. De las que se resisten, solo
     * una: las demás esperan. Se decide con lo que había al empezar el día, para que la lista no cambie a mitad de la sesión.
     */
    fun dueToday(user: UserProfile, course: UnitCourse, startOfDay: Long): List<Settled> =
        of(user.copy(history = user.history.filter { it.timestamp < startOfDay }), course, startOfDay).filter { it.due <= 0 }
            .sortedWith(compareBy({ it.rough == 0 }, { minOf(it.level, SETTLED) }, { it.due }))
            .let { l -> val hard = l.firstOrNull { it.struggling }; l.filter { !it.struggling || it === hard } }

    /** El curso y, en la Escuela, los anteriores: lo aprendido en 1.º se sigue repasando en 2.º. */
    private fun upTo(course: UnitCourse): List<UnitCourse> {
        val school = UnitCourses.all.filter { it.id.startsWith("esc") }
        val i = school.indexOfFirst { it.id == course.id }
        return if (i < 0) listOf(course) else school.take(i + 1)
    }
}
