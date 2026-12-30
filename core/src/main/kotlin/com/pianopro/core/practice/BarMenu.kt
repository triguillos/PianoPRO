package com.pianopro.core.practice

import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.teaching.Bars
import com.pianopro.core.teaching.HomeworkCheck

/** Compases seguidos de una obra de [total] compases, elegidos en el menú de la partitura. Siempre hay al menos uno. */
data class BarPick(val from: Int, val to: Int, val total: Int) {
    val bars: IntRange get() = from..to
    val size: Int get() = to - from + 1
    /** Los topes: la obra por fuera y un compás por dentro. */
    val canStartEarlier get() = from > 1
    val canStartLater get() = from < to
    val canEndEarlier get() = to > from
    val canEndLater get() = to < total

    fun startEarlier() = if (canStartEarlier) copy(from = from - 1) else this
    fun startLater() = if (canStartLater) copy(from = from + 1) else this
    fun endEarlier() = if (canEndEarlier) copy(to = to - 1) else this
    fun endLater() = if (canEndLater) copy(to = to + 1) else this

    fun all() = copy(from = 1, to = total)

    /** «Compás 5», «Compases 5 a 8». */
    val text: String get() = Bars.text(bars.toList()).replaceFirstChar { it.uppercase() }

    companion object {
        fun of(bars: IntRange, total: Int): BarPick {
            val t = maxOf(1, total); val f = bars.first.coerceIn(1, t)
            return BarPick(f, bars.last.coerceIn(f, t), t)
        }

        /** Arrastrando el dedo desde el compás [start] hasta [at]: todos los de en medio, hacia delante o hacia atrás. */
        fun dragged(start: Int, at: Int, total: Int): BarPick = of(minOf(start, at)..maxOf(start, at), total)
    }
}

/** Lo que se puede hacer con los compases elegidos, en el orden en que sale en el menú. */
enum class BarAction { EDITAR_DIGITOS, ENSAYAR, TUTOR, DEBERES }

/** El menú que sale al dejar pulsado un compás de la partitura. */
object BarMenu {
    /**
     * Compás de un sitio de la partitura dibujada: [index] cuenta los compases dibujados desde 0. La anacrusa, si la hay ([pickup]),
     * es el primero y va con el compás 1.
     */
    fun barAt(index: Int, pickup: Boolean): Int = if (pickup) maxOf(1, index) else maxOf(0, index) + 1

    /** Al revés: los compases dibujados que corresponden a [bars]. */
    fun drawn(bars: IntRange, pickup: Boolean): List<Int> =
        bars.flatMap { b -> if (pickup) (if (b == 1) listOf(0, 1) else listOf(b)) else listOf(b - 1) }

    /**
     * Los compases de la partitura que se ve que corresponden a [bars] de la obra. La que se ve puede ser un trozo: empieza en el compás
     * [first] de la obra y tiene [shown] compases. null si no se ve ninguno.
     */
    fun visible(bars: IntRange, first: Int, shown: Int): IntRange? {
        val f = maxOf(1, bars.first - first + 1); val t = minOf(shown, bars.last - first + 1)
        return if (f <= t) f..t else null
    }

    /**
     * Las opciones. [practice] = la pieza se puede ensayar ahora (una lectura a primera vista, no); [students] = alumnos que tiene
     * quien usa la app.
     */
    fun options(pieceId: String, practice: Boolean, students: Int): List<BarAction> = listOfNotNull(
        BarAction.EDITAR_DIGITOS,
        BarAction.ENSAYAR.takeIf { practice },
        BarAction.TUTOR.takeIf { practice },
        BarAction.DEBERES.takeIf { practice && students > 0 && sendable(pieceId) })

    /** Lo que solo existe en esta tablet (un arreglo moderno de una canción mía, un ejercicio de «Consejos») no lo podría abrir el alumno. */
    fun sendable(pieceId: String): Boolean = !pieceId.startsWith("mysong~") && !pieceId.startsWith("tec-profesor-")

    /**
     * Cuánto avanza la pantalla en cada fotograma al arrastrar el dedo hasta el borde: [y] = dónde está; [top] y [bottom] = lo que se ve de la
     * partitura. 0 lejos de los bordes (a más de [edge]); más deprisa cuanto más cerca, hasta [max].
     */
    fun edgeStep(y: Float, top: Float, bottom: Float, edge: Float, max: Float): Float {
        // Con poca partitura a la vista, los dos bordes no se pisan
        val e = minOf(edge, (bottom - top) / 3)
        if (e <= 0) return 0f
        return if (y < top + e) -max * ((top + e - y) / e).coerceAtMost(1f) else if (y > bottom - e) max * ((y - bottom + e) / e).coerceAtMost(1f) else 0f
    }

    /** Un trozo de la obra para corregir sus dedos: [score] es lo que se dibuja y [notes], por orden, la nota de la obra que es cada una. */
    class FingerPassage(val score: Score, val notes: List<ScoreNote>)

    /** Los compases [bars] de [full] con los dedos [fingers] escritos (los que lleva ahora cada nota de la obra). */
    fun fingerPassage(full: Score, bars: IntRange, fingers: Map<ScoreNote, Int>): FingerPassage {
        val cut = HomeworkCheck.passage(full, bars)
        val from = if (bars.first <= 1) Double.NEGATIVE_INFINITY else full.measureStart(bars.first)
        val to = if (bars.last >= full.totalMeasures()) Double.POSITIVE_INFINITY else full.measureStart(bars.last + 1)
        val notes = full.notes.filter { it.startBeat >= from - 1e-6 && it.startBeat < to - 1e-6 }
        check(notes.size == cut.notes.size) { "el trozo no cuadra con la obra" }
        return FingerPassage(cut.copy(notes = cut.notes.mapIndexed { i, n -> n.copy(finger = fingers[notes[i]] ?: n.finger) }), notes)
    }
}
