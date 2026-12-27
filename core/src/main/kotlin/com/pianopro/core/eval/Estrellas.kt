package com.pianopro.core.eval

import com.pianopro.core.curriculum.ModernCourse
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.curriculum.stageBase
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dificultad de una obra en estrellas, de 1 a 10: cada una equivale, más o menos, a un curso de conservatorio (1 a 4, Enseñanzas
 * Básicas; 5 a 10, Profesionales). Las obras de la Escuela llevan las de su curso y las demás se calculan con sus notas.
 *
 * No es [Exigencia], que decide cuántos fallos se admiten: aquella mide lo fácil que es fallar una nota y esta, el nivel de la obra.
 */
object Estrellas {
    const val MAX = 10

    /** Lo que se mira de una partitura. Los pesos son los de [valor]. */
    class Rasgos(
        /** Semitonos que abarca la mano en sus posiciones más abiertas. */ val apertura: Double,
        /** Parte de los ataques de una mano que son acordes de tres o más notas. */ val acordes: Double,
        /** Semitonos por segundo que se desplazan las manos. */ val viaje: Double,
        /** Velocidad de los saltos más rápidos, en semitonos por segundo. */ val salto: Double,
        /** Parte de los ataques en los que una mano toca y la otra no. */ val independencia: Double,
        /** Parte de las notas en teclas negras. */ val negras: Double,
        /** Teclas distintas. */ val teclas: Int,
        /** Compases distintos entre sí. */ val compases: Int,
        /** Segundos entre ataques en los pasajes más rápidos. */ val hueco: Double,
        val notas: Int,
    )

    private fun percentil(v: List<Double>, p: Double) = if (v.isEmpty()) 0.0 else v.sorted()[((v.size - 1) * p).roundToInt()]

    fun rasgos(score: Score): Rasgos {
        val notes = score.notes.sortedBy { it.startBeat }
        fun key(b: Double) = Math.round(b * 48)
        fun sec(k: Long) = score.beatToMs(k / 48.0) / 1000.0
        val onsets = notes.map { key(it.startBeat) }.distinct().sorted()
        val seconds = max(1.0, sec(onsets.last()) - sec(onsets.first()))
        val spans = ArrayList<Double>(); val jumps = ArrayList<Double>()
        var chords = 0; var travel = 0.0
        for (h in Hand.entries) {
            val groups = notes.filter { it.hand == h }.groupBy { key(it.startBeat) }.toSortedMap().entries.toList()
            for ((_, g) in groups) { spans += (g.maxOf { it.pitch } - g.minOf { it.pitch }).toDouble(); if (g.size >= 3) chords++ }
            for (i in 1 until groups.size) {
                val moved = max(0.0, abs(groups[i].value.map { it.pitch }.average() - groups[i - 1].value.map { it.pitch }.average()) - 4.0)
                travel += moved
                jumps += moved / max(0.08, sec(groups[i].key) - sec(groups[i - 1].key))
            }
        }
        val r = notes.filter { it.hand == Hand.RIGHT }.map { key(it.startBeat) }.toSet()
        val l = notes.filter { it.hand == Hand.LEFT }.map { key(it.startBeat) }.toSet()
        val bar = score.beatsPerMeasureNum * 4.0 / score.beatUnit
        return Rasgos(
            apertura = percentil(spans, 0.9), acordes = chords.toDouble() / max(1, spans.size), viaje = travel / seconds, salto = percentil(jumps, 0.9),
            independencia = if (r.isEmpty() || l.isEmpty()) 0.0 else min((r - l).size, (l - r).size).toDouble() / onsets.size,
            negras = notes.count { it.pitch % 12 in BLACK }.toDouble() / notes.size,
            teclas = notes.map { it.pitch }.distinct().size,
            compases = notes.groupBy { floor(it.startBeat / bar + 1e-6) }.values.map { g -> g.map { it.pitch to key(it.startBeat % bar) }.toSet() }.toSet().size,
            hueco = percentil(onsets.zipWithNext { a, b -> sec(b) - sec(a) }.filter { it > 0.02 }, 0.1),
            notas = notes.size,
        )
    }

    private val BLACK = setOf(1, 3, 6, 8, 10)

    /**
     * Dificultad con decimales, sin limitar. Pesos ajustados con 162 obras de la Escuela y el curso en que están: en obras no vistas
     * se queda a un curso como mucho en el 78 %. Ningún peso es negativo: más deprisa, más saltos o más notas nunca dan menos.
     */
    fun valor(score: Score): Double {
        if (score.notes.size < 2) return 1.0
        val f = rasgos(score)
        return -7.9607 +
            0.0619 * f.apertura.coerceIn(0.0, 15.0) + 0.7379 * f.acordes.coerceIn(0.0, 0.425) +
            0.2085 * ln1p(f.viaje).coerceIn(0.245, 4.418) + 0.0985 * ln1p(f.salto).coerceIn(0.0, 4.623) +
            0.5991 * f.independencia.coerceIn(0.0, 0.405) + 2.4066 * f.negras.coerceIn(0.0, 0.804) +
            0.0535 * f.teclas.toDouble().coerceIn(7.0, 77.0) + 0.5922 * ln1p(f.compases.toDouble()).coerceIn(1.946, 6.006) +
            0.7261 * (if (f.hueco <= 0.0) 0.607 else -ln(max(0.04, f.hueco))).coerceIn(0.607, 3.016) +
            0.7764 * ln1p(f.notas.toDouble()).coerceIn(4.094, 8.814)
    }

    fun redondear(valor: Double): Int = valor.roundToInt().coerceIn(1, MAX)
    fun de(score: Score): Int = redondear(valor(score))

    /** Las estrellas de una obra con arreglo: las suyas, menos lo que el arreglo le quita según el cálculo. */
    fun conArreglo(curso: Int, original: Double, arreglada: Double): Int = redondear(curso - max(0.0, original - arreglada))

    /** «1.º de Enseñanzas Básicas» … «6.º de Enseñanzas Profesionales». */
    fun curso(estrellas: Int): String = if (estrellas <= 4) "$estrellas.º de Enseñanzas Básicas" else "${estrellas - 4}.º de Enseñanzas Profesionales"

    /** Los ejercicios técnicos, los de oído y los estudios a medida no son obras: no llevan estrellas. */
    fun aplica(p: Piece): Boolean = when (p.source) { is PieceSource.Tecnica, is PieceSource.Oido, is PieceSource.AMedida -> false; else -> true }

    /** La misma obra puede estar en varios cursos con ids distintos: se reconoce por su partitura, si está entera y a dos manos. */
    private fun obra(p: Piece): String? = when (val s = p.source) {
        is PieceSource.Mutopia -> "mutopia-${s.id}"
        is PieceSource.Repertorio -> if (s.from == null && s.hand == null) "repertorio-${s.file}" else null
        else -> null
    }

    private val cursos: Map<String, Int> by lazy {
        val m = HashMap<String, Int>()
        for ((i, c) in UnitCourses.all.filter { it.id != ModernCourse.ID }.withIndex()) for (u in c.units) for (item in u.step.items) for (p in item.options)
            if (aplica(p)) for (k in listOfNotNull(stageBase(p.id), obra(p))) m.merge(k, max(1, i), ::min)
        m
    }

    /** Curso de la Escuela en que se estudia la obra, en estrellas (el primero, si está en varios), o null si no es de la Escuela. */
    fun deLaEscuela(p: Piece): Int? = obra(p)?.let { cursos[it] } ?: cursos[stageBase(p.id)]

    /** Qué la hace difícil, de lo que más pesa a lo que menos (tres cosas como mucho). */
    fun motivos(score: Score): List<String> {
        if (score.notes.size < 2) return listOf("Tiene muy pocas notas.")
        val f = rasgos(score)
        val found = listOfNotNull(
            // Cada motivo sale cuando pasa de lo que tienen ocho de cada diez obras de la Escuela, o de lo que exige técnica propia
            (0.13 / max(0.04, f.hueco)).let { if (f.hueco > 0 && it >= 1) it to "Pasajes rápidos: unas ${(1 / max(0.04, f.hueco)).roundToInt()} notas por segundo." else null },
            (ln1p(f.salto) / 3.6).let { if (it >= 1) it to "Saltos rápidos de la mano por el teclado." else null },
            (f.apertura / 10).let { if (it >= 1) it to "Mano abierta: intervalos y acordes de ${if (f.apertura >= 12) "octava o más" else "séptima o más"}." else null },
            (f.acordes / 0.12).let { if (it >= 1) min(it, 1.8) to "Muchos acordes de tres o más notas." else null },
            (f.independencia / 0.24).let { if (it >= 1) it to "Las manos llevan ritmos distintos." else null },
            (f.negras / 0.43).let { if (it >= 1) it to "Muchas teclas negras." else null },
            (f.teclas / 58.0).let { if (it >= 1) it to "Recorre casi todo el teclado." else null },
            (f.compases / 75.0).let { if (it >= 1) min(it, 1.3) to "Es larga y se repite poco: hay mucho que aprender." else null },
        ).sortedByDescending { it.first }.take(3).map { it.second }
        return found.ifEmpty { listOf(if (de(score) <= 3) "Notas sin prisa, manos sin grandes saltos y pocos acordes." else "No destaca nada en concreto: es la suma de velocidad, extensión y longitud.") }
    }
}
