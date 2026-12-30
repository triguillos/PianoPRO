package com.pianopro.core.progress

import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.curriculum.isSlowStage

/**
 * Cómo está de asentada una obra superada. [level] = veces seguidas que ha salido en frío otro día; [due] = día en que toca volver
 * a comprobarla (0 = hoy, -1 = ayer…); [slipped] = la última vez, en frío, no salió.
 */
data class Settled(val piece: Piece, val item: Item, val unitId: String, val level: Int, val due: Int, val slipped: Boolean) {
    /** Ha salido tres días distintos después de aprenderla, el último pasada más de una semana. */
    val settled get() = level >= Retention.SETTLED
}

/**
 * Maduración: que una obra salga el día que se aprende no quiere decir que se sepa. Se vuelve a tocar en frío (a la primera, sin
 * ensayarla antes) al día siguiente, a los 3 días y a la semana; si sale las tres veces, está asentada y después solo se repasa de tarde en
 * tarde. Si un día no sale, vuelve al día siguiente y empieza la cuenta. Nunca quita lo superado ni cierra nada.
 *
 * Tres comprobaciones espaciadas es lo que dan los estudios de reaprendizaje sucesivo (Rawson y Dunlosky); están hechos con memoria
 * verbal, no con piano, y por eso el espaciado concreto es una elección razonable, no un dato.
 */
object Retention {
    /** Días hasta la siguiente comprobación según las veces que ya ha salido en frío. */
    private val INTERVALS = intArrayOf(1, 3, 7, 21, 60)
    const val SETTLED = 3
    private const val DAY = 24L * 3600 * 1000

    /** Obras: lo demás (técnica, lecturas, oído) tiene su propia rutina. */
    internal val WORKS = setOf(ItemKind.CANCION, ItemKind.METODO, ItemKind.ESTUDIO, ItemKind.BARROCA, ItemKind.CLASICA,
        ItemKind.ROMANTICA, ItemKind.MODERNA, ItemKind.ESPANOLA, ItemKind.EXAMEN)

    /** En frío basta con que siga saliendo: superada, o un 7 sin quedarse muy corto de tempo (un desliz suelto no es haberla olvidado). */
    fun holds(r: EvalRecord) = r.superado || r.nota >= 7.0 && r.tempoTocado >= 0.8 * r.tempoObjetivo

    /** Cómo va hoy una pieza que ya se había superado otro día. */
    enum class Today {
        /** No es un repaso: nunca se había superado antes de hoy. */
        NEW,
        /** Hoy aún no se ha tocado. */
        PENDING,
        /** Ha salido a la primera. */
        HELD,
        /** No salió a la primera, pero en otro intento de hoy sí. */
        RECOVERED,
        /** Hoy no ha salido. */
        FAILED,
    }

    /** [history] = las evaluaciones de esa pieza. Cuenta el primer intento del día, como en [of]. */
    fun today(history: List<EvalRecord>, startOfDay: Long): Today {
        if (history.none { it.superado && it.timestamp < startOfDay }) return Today.NEW
        val now = history.filter { it.timestamp >= startOfDay }.sortedBy { it.timestamp }
        return when {
            now.isEmpty() -> Today.PENDING
            holds(now.first()) -> Today.HELD
            now.any(::holds) -> Today.RECOVERED
            else -> Today.FAILED
        }
    }

    /** true si la app vuelve a pedir esta pieza en la sesión de otro día (las obras de los cursos por unidades). */
    fun comesBack(itemId: String, pieceId: String): Boolean =
        !isSlowStage(pieceId) && UnitCourses.courseOfItem(itemId)?.units?.any { u -> u.step.items.any { it.id == itemId && it.kind in WORKS } } == true

    /** La misma obra a otro tempo (en su unidad y en el examen) es una sola. */
    internal fun work(p: Piece): Any = (p.source as? PieceSource.Pop)?.let { PieceSource.Pop(it.spec.copy(tempo = 0.0)) } ?: p.source

    /** Estado de cada obra ya superada del curso. [startOfDay] = las 00:00 de hoy en la hora del alumno. */
    fun of(user: UserProfile, course: UnitCourse, startOfDay: Long): List<Settled> {
        fun day(t: Long) = Math.floorDiv(t - startOfDay, DAY).toInt()
        val places = LinkedHashMap<String, Triple<Piece, Item, String>>()
        for (c in upTo(course)) for (u in c.units) for (i in u.step.items) if (i.kind in WORKS) for (p in i.options)
            if (!isSlowStage(p.id)) places.putIfAbsent(p.id, Triple(p, i, u.id))
        return user.history.filter { it.pieceId in places }.groupBy { work(places.getValue(it.pieceId).first) }.mapNotNull { (_, all) ->
            val recs = all.sortedBy { it.timestamp }
            val from = recs.indexOfFirst { it.superado }
            if (from < 0) return@mapNotNull null
            // Con qué versión se comprueba: la última superada
            val (piece, item, unit) = places.getValue(recs.last { it.superado }.pieceId)
            // De cada día cuenta el primer intento, que es el que se toca en frío
            val byDay = recs.drop(from).groupBy { day(it.timestamp) }.toSortedMap()
            var level = 0; var slipped = false; var due = 0
            byDay.entries.forEachIndexed { i, (d, rs) ->
                if (i > 0) {
                    val ok = holds(rs.first())
                    // Volver a tocarla antes de tiempo no adelanta la cuenta; que no salga, sí la empieza de nuevo
                    if (!ok) { level = 0; slipped = true } else { slipped = false; if (d >= due) level++ else return@forEachIndexed }
                }
                due = d + INTERVALS[minOf(level, INTERVALS.lastIndex)]
            }
            Settled(piece, item, unit, level, due, slipped)
        }
    }

    /**
     * Las que toca comprobar hoy: primero las que no salieron y las recién aprendidas, que son las que antes se olvidan. Se decide con lo que
     * había al empezar el día, para que la lista no cambie a mitad de la sesión.
     */
    fun dueToday(user: UserProfile, course: UnitCourse, startOfDay: Long): List<Settled> =
        of(user.copy(history = user.history.filter { it.timestamp < startOfDay }), course, startOfDay).filter { it.due <= 0 }
            .sortedWith(compareBy({ !it.slipped }, { minOf(it.level, SETTLED) }, { it.due }))

    /** El curso y, en la Escuela, los anteriores: lo aprendido en 1.º se sigue repasando en 2.º. */
    private fun upTo(course: UnitCourse): List<UnitCourse> {
        val school = UnitCourses.all.filter { it.id.startsWith("esc") }
        val i = school.indexOfFirst { it.id == course.id }
        return if (i < 0) listOf(course) else school.take(i + 1)
    }
}
