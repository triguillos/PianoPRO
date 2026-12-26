package com.pianopro.core.away

import com.pianopro.core.notation.SimpleNotation
import kotlin.math.abs

enum class TapStatus { BIEN, ANTES, TARDE, FALTA }

/** Cómo salió cada nota del ritmo: [devMs] = desviación (negativa = antes de tiempo). */
data class TapNote(val status: TapStatus, val devMs: Double)

data class TapResult(val notes: List<TapNote>, val extra: Int, val ok: Boolean, val message: String)

/** Leer un ritmo y marcarlo con golpecitos: qué golpes se esperan y cómo se corrigen. */
object RhythmTap {
    /** Ataques (en pulsos) de un ritmo como «q e e h | w» (los silencios no se tocan). */
    fun onsets(pattern: String): List<Double> {
        val out = mutableListOf<Double>()
        var t = 0.0
        for (tok in pattern.split(' ').filter { it.isNotEmpty() && it != "|" }) {
            val rest = tok.startsWith("r")
            val body = tok.removePrefix("r")
            if (!rest) out += t
            t += SimpleNotation.durationOf(body[0], body.endsWith("."))
        }
        return out
    }

    fun beats(pattern: String): Double = pattern.split(' ').filter { it.isNotEmpty() && it != "|" }
        .sumOf { val b = it.removePrefix("r"); SimpleNotation.durationOf(b[0], b.endsWith(".")) }

    /**
     * Retraso constante que se perdona: el altavoz suena algo después de la orden, así que quien toca justo con el clic
     * que oye sale siempre un poco tarde. Se descuenta la desviación común, pero solo dentro de este margen.
     */
    private const val LAG_MIN = -50.0
    private const val LAG_MAX = 170.0

    /** [expected] y [taps] en ms desde el mismo origen (el primer pulso del ritmo). [outputMs] = retraso medido del altavoz, si se sabe. */
    fun grade(expected: List<Double>, taps: List<Double>, beatMs: Double, outputMs: Double = 0.0): TapResult {
        if (taps.isEmpty()) return TapResult(expected.map { TapNote(TapStatus.FALTA, 0.0) }, 0, false, "No he oído ningún golpe. Espera la entrada y toca una vez por cada nota.")
        val sorted = taps.sorted()
        // Mismos golpes que notas y con las proporciones del ritmo: es ese ritmo, aunque se haya ido corriendo o frenando
        val sameShape = sorted.size == expected.size && abs(sorted[0] - expected[0]) < 0.5 * beatMs && expected.indices.drop(1).all { i ->
            val e = expected[i] - expected[i - 1]; abs(sorted[i] - sorted[i - 1] - e) <= 0.25 * e }
        val match = if (sameShape) Array<Int?>(expected.size) { it } else align(expected, sorted, beatMs)
        val devs = expected.indices.mapNotNull { i -> match[i]?.let { sorted[it] - expected[i] } }
        val lag = if (devs.isEmpty()) 0.0 else devs.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }.coerceIn(LAG_MIN, maxOf(LAG_MAX, minOf(outputMs, 370.0) + 30))
        val minGap = expected.zipWithNext { a, b -> b - a }.minOrNull() ?: beatMs
        val tol = minOf(maxOf(0.17 * beatMs, 80.0), 0.42 * minGap)
        val notes = expected.indices.map { i ->
            val t = match[i] ?: return@map TapNote(TapStatus.FALTA, 0.0)
            val d = sorted[t] - expected[i] - lag
            TapNote(if (d < -tol) TapStatus.ANTES else if (d > tol) TapStatus.TARDE else TapStatus.BIEN, d)
        }
        val extra = sorted.size - match.count { it != null }
        val ok = extra == 0 && notes.all { it.status == TapStatus.BIEN }
        return TapResult(notes, extra, ok, message(notes, extra, tol))
    }

    private fun message(notes: List<TapNote>, extra: Int, tol: Double): String {
        val miss = notes.indices.filter { notes[it].status == TapStatus.FALTA }.map { it + 1 }
        val early = notes.count { it.status == TapStatus.ANTES }
        val late = notes.count { it.status == TapStatus.TARDE }
        val drift = notes.filter { it.status != TapStatus.FALTA }.let { if (it.size < 4) 0.0 else it.takeLast(2).sumOf { n -> n.devMs } / 2 - it.take(2).sumOf { n -> n.devMs } / 2 }
        return when {
            miss.isEmpty() && extra == 0 && early == 0 && late == 0 -> "¡Muy bien! Todos los golpes en su sitio."
            miss.isNotEmpty() && extra > 0 -> "No coincide con lo escrito: faltan golpes en unas notas y sobran en otras. Cuenta en voz alta antes de tocar."
            miss.isNotEmpty() -> if (miss.size == 1) "Faltó el golpe de la nota ${miss[0]}." else "Faltaron los golpes de las notas ${miss.joinToString(", ")}."
            extra > 0 -> if (extra == 1) "Sobró un golpe. En los silencios y en las notas largas no se toca, pero se sigue contando." else "Sobraron $extra golpes. En los silencios y en las notas largas no se toca, pero se sigue contando."
            drift < -tol -> "Vas acelerando: los últimos golpes llegan antes de tiempo. Cuenta en voz alta y no corras."
            drift > tol -> "Te vas quedando atrás: los últimos golpes llegan tarde."
            early > 0 && late > 0 -> "Hay golpes que se adelantan y otros que se atrasan. Sigue el pulso con el pie."
            early > 0 -> if (early == 1) "Casi: un golpe se adelantó." else "Te adelantas: $early golpes llegaron antes de tiempo."
            else -> if (late == 1) "Casi: un golpe llegó tarde." else "Te atrasas: $late golpes llegaron tarde."
        }
    }

    /** Empareja golpes y notas en orden, con el menor desajuste total (una nota sin golpe o un golpe de más cuestan medio pulso). */
    private fun align(exp: List<Double>, taps: List<Double>, beatMs: Double): Array<Int?> {
        val gap = 0.5 * beatMs
        val n = exp.size; val m = taps.size
        val c = Array(n + 1) { DoubleArray(m + 1) }
        for (i in 0..n) for (j in 0..m) c[i][j] = when {
            i == 0 -> j * gap
            j == 0 -> i * gap
            else -> minOf(c[i - 1][j - 1] + abs(taps[j - 1] - exp[i - 1]), c[i - 1][j] + gap, c[i][j - 1] + gap)
        }
        val out = arrayOfNulls<Int>(n)
        var i = n; var j = m
        while (i > 0 && j > 0) when {
            abs(c[i][j] - (c[i - 1][j - 1] + abs(taps[j - 1] - exp[i - 1]))) < 1e-9 -> { out[i - 1] = j - 1; i--; j-- }
            abs(c[i][j] - (c[i - 1][j] + gap)) < 1e-9 -> i--
            else -> j--
        }
        return out
    }
}
